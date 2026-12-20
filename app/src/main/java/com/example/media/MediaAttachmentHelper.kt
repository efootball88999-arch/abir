package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
import android.util.LruCache
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

enum class MediaHint {
    AUTO,
    PHOTO,
    VIDEO
}

data class PreparedMedia(
    val messageType: String, // "image", "video", or "voice"
    val mimeType: String,
    val mediaBase64: String,
    val thumbBase64: String,
    val durationMs: Long,
    val localUri: String,
    val previewLabel: String,
    val localFilePath: String = "",
    val rawFileSizeBytes: Long = 0L,
    val requiresChunkUpload: Boolean = false,
    val isVideoTooLarge: Boolean = false
)

object MediaAttachmentHelper {
    private const val MAX_IMAGE_DIM = 900
    private const val MAX_THUMB_DIM = 560
    private const val MAX_PROFILE_PHOTO_DIM = 256
    private const val MAX_PROFILE_PHOTO_BASE64 = 90_000
    private const val MAX_MEDIA_BASE64_CHARS = 480_000
    private const val MAX_THUMB_BASE64_CHARS = 120_000
    private const val MAX_RAW_VIDEO_INLINE_BYTES = 340_000L
    const val VIDEO_CHUNK_RAW_BYTES = 360_000 // ~480 KB Base64 (< 560 KB rule limit)
    const val MAX_CHUNKED_VIDEO_BYTES = 4_500_000L // ~4.5 MB (~13 chunks)
    private const val MAX_LOCAL_VIDEO_COPY_BYTES = 30L * 1024L * 1024L

    private val bitmapCache = object : LruCache<String, Bitmap>(24) {}

    fun createTempCameraFileUri(context: Context, isVideo: Boolean): Uri {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val ext = if (isVideo) "mp4" else "jpg"
        val prefix = if (isVideo) "vid_" else "img_"
        val file = File(dir, "$prefix${System.currentTimeMillis()}.$ext")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    suspend fun prepareFromUri(
        context: Context,
        uri: Uri,
        hint: MediaHint = MediaHint.AUTO
    ): Result<PreparedMedia> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri)?.lowercase().orEmpty()

            val isVideo = when (hint) {
                MediaHint.VIDEO -> true
                MediaHint.PHOTO -> false
                MediaHint.AUTO -> detectIsVideo(context, uri, mimeType)
            }

            if (isVideo) {
                prepareVideo(context, uri, mimeType.ifBlank { "video/mp4" })
            } else {
                prepareImage(context, uri)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun detectIsVideo(context: Context, uri: Uri, mimeType: String): Boolean {
        if (mimeType.startsWith("video/")) return true
        if (mimeType.startsWith("image/")) return false

        val name = queryDisplayName(context, uri)?.lowercase()
            ?: uri.lastPathSegment?.lowercase().orEmpty()
        val videoExts = listOf(".mp4", ".mov", ".mkv", ".webm", ".3gp", ".avi", ".m4v")
        if (videoExts.any { name.endsWith(it) }) return true

        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
            hasVideo.equals("yes", ignoreCase = true)
        } catch (_: Exception) {
            false
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun prepareImage(context: Context, uri: Uri): Result<PreparedMedia> {
        val rawBitmap = decodeBitmapFromUri(context, uri)
            ?: return Result.failure(IllegalStateException("Could not read or decode image"))

        val oriented = rotateBitmapIfNeeded(context, uri, rawBitmap)
        val scaled = scaleBitmapDown(oriented, MAX_IMAGE_DIM)
        if (oriented !== rawBitmap && !rawBitmap.isRecycled) rawBitmap.recycle()
        if (scaled !== oriented && !oriented.isRecycled) oriented.recycle()

        val encoded = compressBitmapToBase64(scaled, MAX_MEDIA_BASE64_CHARS)
        if (!scaled.isRecycled) scaled.recycle()

        return Result.success(
            PreparedMedia(
                messageType = "image",
                mimeType = "image/jpeg",
                mediaBase64 = encoded,
                thumbBase64 = "",
                durationMs = 0L,
                localUri = uri.toString().take(500),
                previewLabel = "📷 Photo"
            )
        )
    }

    private fun decodeBitmapFromUri(context: Context, uri: Uri): Bitmap? {
        val resolver = context.contentResolver
        try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, boundsOpts)
            }
            val sampleSize = if (boundsOpts.outWidth > 0 && boundsOpts.outHeight > 0) {
                calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, MAX_IMAGE_DIM, MAX_IMAGE_DIM)
            } else {
                2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, decodeOpts)
            }
            if (decoded != null) return decoded
        } catch (_: OutOfMemoryError) {
            try {
                val fallbackOpts = BitmapFactory.Options().apply { inSampleSize = 4 }
                val decoded = resolver.openInputStream(uri)?.use { input ->
                    BitmapFactory.decodeStream(input, null, fallbackOpts)
                }
                if (decoded != null) return decoded
            } catch (_: Exception) {
            }
        } catch (_: Exception) {
        }

        // Fallback via ImageDecoder (API 28+) for HEIC / AVIF / WebP / content URIs
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val source = ImageDecoder.createSource(resolver, uri)
                return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    val w = info.size.width
                    val h = info.size.height
                    val largest = max(w, h)
                    if (largest > MAX_IMAGE_DIM && largest > 0) {
                        val ratio = MAX_IMAGE_DIM.toFloat() / largest.toFloat()
                        decoder.setTargetSize(
                            (w * ratio).roundToInt().coerceAtLeast(1),
                            (h * ratio).roundToInt().coerceAtLeast(1)
                        )
                    }
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun prepareVideo(context: Context, uri: Uri, mimeType: String): Result<PreparedMedia> {
        val resolver = context.contentResolver
        val sentDir = File(context.filesDir, "sent_media").apply { mkdirs() }
        val localCopyFile = File(sentDir, "vid_${System.currentTimeMillis()}.mp4")
        var copiedBytes = 0L

        try {
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(localCopyFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        copiedBytes += read
                        if (copiedBytes > MAX_LOCAL_VIDEO_COPY_BYTES) {
                            break
                        }
                        output.write(buffer, 0, read)
                    }
                }
            }
        } catch (_: Exception) {
        }

        val hasLocalFile = localCopyFile.exists() && localCopyFile.length() > 0L
        if (!hasLocalFile) {
            return Result.failure(IllegalStateException("Could not read video file"))
        }

        val retriever = MediaMetadataRetriever()
        var durationMs = 0L
        var frameBitmap: Bitmap? = null
        try {
            retriever.setDataSource(localCopyFile.absolutePath)
            val durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            durationMs = durationStr?.toLongOrNull()?.coerceIn(0L, 36_000_000L) ?: 0L
            frameBitmap = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
        } catch (_: Exception) {
            try {
                retriever.setDataSource(context, uri)
                val durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                durationMs = durationStr?.toLongOrNull()?.coerceIn(0L, 36_000_000L) ?: 0L
                frameBitmap = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.frameAtTime
            } catch (_: Exception) {
            }
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }

        val thumbBase64 = if (frameBitmap != null) {
            val scaledThumb = scaleBitmapDown(frameBitmap, MAX_THUMB_DIM)
            if (scaledThumb !== frameBitmap && !frameBitmap.isRecycled) frameBitmap.recycle()
            val encodedThumb = compressBitmapToBase64(scaledThumb, MAX_THUMB_BASE64_CHARS)
            if (!scaledThumb.isRecycled) scaledThumb.recycle()
            encodedThumb
        } else {
            ""
        }

        var videoBase64 = ""
        val fileLength = localCopyFile.length()
        if (fileLength in 1L..MAX_RAW_VIDEO_INLINE_BYTES) {
            try {
                val rawBytes = localCopyFile.readBytes()
                val encoded = Base64.encodeToString(rawBytes, Base64.NO_WRAP)
                if (encoded.length <= MAX_MEDIA_BASE64_CHARS) {
                    videoBase64 = encoded
                }
            } catch (_: Exception) {
            }
        }

        val needsChunking = videoBase64.isBlank() && fileLength in 1L..MAX_CHUNKED_VIDEO_BYTES
        val tooLarge = videoBase64.isBlank() && fileLength > MAX_CHUNKED_VIDEO_BYTES

        val localUriStr = Uri.fromFile(localCopyFile).toString().take(500)
        return Result.success(
            PreparedMedia(
                messageType = "video",
                mimeType = mimeType.ifBlank { "video/mp4" }.take(64),
                mediaBase64 = videoBase64,
                thumbBase64 = thumbBase64,
                durationMs = durationMs,
                localUri = localUriStr,
                previewLabel = "🎥 Video",
                localFilePath = localCopyFile.absolutePath,
                rawFileSizeBytes = fileLength,
                requiresChunkUpload = needsChunking,
                isVideoTooLarge = tooLarge
            )
        )
    }

    suspend fun prepareProfilePhotoFromUri(context: Context, uri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val rawBitmap = decodeBitmapFromUri(context, uri)
                    ?: return@withContext Result.failure(IllegalStateException("Could not read image"))
                val oriented = rotateBitmapIfNeeded(context, uri, rawBitmap)
                val scaled = scaleBitmapDown(oriented, MAX_PROFILE_PHOTO_DIM)
                if (oriented !== rawBitmap && !rawBitmap.isRecycled) rawBitmap.recycle()
                if (scaled !== oriented && !oriented.isRecycled) oriented.recycle()
                val encoded = compressBitmapToBase64(scaled, MAX_PROFILE_PHOTO_BASE64)
                if (!scaled.isRecycled) scaled.recycle()
                Result.success(encoded)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun splitFileToBase64Chunks(file: File, chunkSizeBytes: Int = VIDEO_CHUNK_RAW_BYTES): List<String> {
        if (!file.exists() || file.length() <= 0L) return emptyList()
        val chunks = mutableListOf<String>()
        val buffer = ByteArray(chunkSizeBytes)
        file.inputStream().use { input ->
            while (true) {
                var offset = 0
                while (offset < chunkSizeBytes) {
                    val read = input.read(buffer, offset, chunkSizeBytes - offset)
                    if (read == -1) break
                    offset += read
                }
                if (offset <= 0) break
                val encoded = Base64.encodeToString(buffer, 0, offset, Base64.NO_WRAP)
                chunks.add(encoded)
            }
        }
        return chunks
    }

    suspend fun reassembleChunksToVideoFile(
        context: Context,
        messageId: String,
        orderedBase64Chunks: List<String>
    ): Uri? = withContext(Dispatchers.IO) {
        if (orderedBase64Chunks.isEmpty()) return@withContext null
        try {
            val safeName = messageId.replace(Regex("[^a-zA-Z0-9_]"), "_").ifBlank { "clip" }
            val outFile = File(context.cacheDir, "alaap_vid_$safeName.mp4")
            FileOutputStream(outFile).use { out ->
                for (chunk in orderedBase64Chunks) {
                    val decoded = Base64.decode(chunk, Base64.DEFAULT)
                    out.write(decoded)
                }
            }
            if (outFile.exists() && outFile.length() > 0L) Uri.fromFile(outFile) else null
        } catch (_: Exception) {
            null
        }
    }

    fun getCachedVideoUriIfPresent(context: Context, messageId: String): Uri? {
        val safeName = messageId.replace(Regex("[^a-zA-Z0-9_]"), "_").ifBlank { "clip" }
        val file = File(context.cacheDir, "alaap_vid_$safeName.mp4")
        return if (file.exists() && file.length() > 0L) Uri.fromFile(file) else null
    }

    fun decodeBase64Bitmap(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        val key = "${base64.length}_${base64.take(24)}_${base64.takeLast(16)}"
        bitmapCache.get(key)?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            if (bmp != null) {
                bitmapCache.put(key, bmp)
            }
            bmp
        } catch (_: Exception) {
            null
        }
    }

    suspend fun getPlayableVideoUri(
        context: Context,
        messageId: String,
        mediaBase64: String,
        localMediaUri: String
    ): Uri? = withContext(Dispatchers.IO) {
        if (mediaBase64.isNotBlank()) {
            try {
                val safeName = messageId.replace(Regex("[^a-zA-Z0-9_]"), "_").ifBlank { "clip" }
                val outFile = File(context.cacheDir, "barta_vid_$safeName.mp4")
                if (!outFile.exists() || outFile.length() == 0L) {
                    val bytes = Base64.decode(mediaBase64, Base64.DEFAULT)
                    FileOutputStream(outFile).use { it.write(bytes) }
                }
                return@withContext Uri.fromFile(outFile)
            } catch (_: Exception) {
            }
        }
        if (localMediaUri.isNotBlank()) {
            try {
                val parsed = Uri.parse(localMediaUri)
                if (parsed.scheme == "file") {
                    val path = parsed.path
                    if (!path.isNullOrBlank() && File(path).exists()) {
                        return@withContext parsed
                    }
                } else {
                    context.contentResolver.openInputStream(parsed)?.use { return@withContext parsed }
                }
            } catch (_: Exception) {
            }
        }
        null
    }

    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return "%d:%02d".format(minutes, seconds)
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqWidth: Int, reqHeight: Int): Int {
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun scaleBitmapDown(source: Bitmap, maxDimension: Int): Bitmap {
        val width = source.width
        val height = source.height
        val largest = max(width, height)
        if (largest <= maxDimension || largest <= 0) return source
        val ratio = maxDimension.toFloat() / largest.toFloat()
        val targetW = (width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    private fun rotateBitmapIfNeeded(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        return try {
            val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL

            val degrees = when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            if (degrees == 0f) {
                bitmap
            } else {
                val matrix = Matrix().apply { postRotate(degrees) }
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            }
        } catch (_: Exception) {
            bitmap
        }
    }

    private fun compressBitmapToBase64(bitmap: Bitmap, maxBase64Chars: Int): String {
        val dims = listOf(MAX_IMAGE_DIM, 640, 480, 320, 220)
        val qualities = listOf(78, 62, 46, 32, 22)
        val baos = ByteArrayOutputStream()

        for (dim in dims) {
            val candidate = scaleBitmapDown(bitmap, dim)
            for (quality in qualities) {
                baos.reset()
                candidate.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                if (encoded.length <= maxBase64Chars) {
                    if (candidate !== bitmap && !candidate.isRecycled) candidate.recycle()
                    return encoded
                }
            }
            if (candidate !== bitmap && !candidate.isRecycled) candidate.recycle()
        }

        val tiny = scaleBitmapDown(bitmap, 160)
        baos.reset()
        tiny.compress(Bitmap.CompressFormat.JPEG, 20, baos)
        if (tiny !== bitmap && !tiny.isRecycled) tiny.recycle()
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }
}
