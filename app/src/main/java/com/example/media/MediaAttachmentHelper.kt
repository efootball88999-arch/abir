package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
import android.util.LruCache
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.example.settings.MediaUploadQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.roundToInt

enum class MediaHint {
    AUTO,
    PHOTO,
    VIDEO,
    FILE
}

data class PreparedMedia(
    val messageType: String, // "image", "video", "voice", or "file"
    val mimeType: String,
    val mediaBase64: String,
    val thumbBase64: String,
    val durationMs: Long,
    val localUri: String,
    val previewLabel: String,
    val localFilePath: String = "",
    val rawFileSizeBytes: Long = 0L,
    val requiresChunkUpload: Boolean = false,
    val isVideoTooLarge: Boolean = false,
    val fileName: String = "",
    val mediaWidth: Int = 0,
    val mediaHeight: Int = 0,
    val mediaBitrate: Long = 0L,
    val mediaFps: Float = 0f,
    val sha256: String = "",
    val isOriginalQuality: Boolean = false,
    val sourceUri: String = ""
) {
    val isTooLarge: Boolean get() = isVideoTooLarge
}

object MediaAttachmentHelper {
    private const val MAX_IMAGE_DIM = 900
    private const val MAX_THUMB_DIM = 560
    private const val MAX_PROFILE_PHOTO_DIM = 256
    private const val MAX_PROFILE_PHOTO_BASE64 = 90_000
    private const val MAX_MEDIA_BASE64_CHARS = 480_000
    private const val MAX_THUMB_BASE64_CHARS = 120_000
    private const val MAX_RAW_INLINE_BYTES = 340_000L

    // 420 KB raw -> ~560 KB Base64 (safely under 600 KB Firestore rule cap per chunk).
    const val CHUNK_RAW_BYTES = 420_000
    const val VIDEO_CHUNK_RAW_BYTES = CHUNK_RAW_BYTES
    const val MAX_CHUNKS = 60
    const val MAX_CHUNKED_FILE_BYTES = 25_200_000L // ~25.2 MB max per Firestore chunked transfer
    const val MAX_CHUNKED_VIDEO_BYTES = MAX_CHUNKED_FILE_BYTES

    private val bitmapCache = object : LruCache<String, Bitmap>(48) {}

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
        hint: MediaHint = MediaHint.AUTO,
        quality: MediaUploadQuality = MediaUploadQuality.ORIGINAL
    ): Result<PreparedMedia> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val detectedMime = resolver.getType(uri)?.lowercase().orEmpty()
            val displayName = queryDisplayName(context, uri).orEmpty()

            val effectiveHint = when (hint) {
                MediaHint.PHOTO, MediaHint.VIDEO, MediaHint.FILE -> hint
                MediaHint.AUTO -> when {
                    detectedMime.startsWith("video/") -> MediaHint.VIDEO
                    detectedMime.startsWith("image/") -> MediaHint.PHOTO
                    detectIsVideo(context, uri, detectedMime) -> MediaHint.VIDEO
                    detectedMime.isNotBlank() && !detectedMime.startsWith("image/") -> MediaHint.FILE
                    else -> MediaHint.PHOTO
                }
            }

            when (effectiveHint) {
                MediaHint.VIDEO -> prepareVideo(
                    context = context,
                    uri = uri,
                    mimeType = detectedMime.ifBlank { guessMimeFromName(displayName, "video/mp4") },
                    displayName = displayName,
                    isOriginal = quality == MediaUploadQuality.ORIGINAL
                )
                MediaHint.FILE -> prepareGenericFile(
                    context = context,
                    uri = uri,
                    mimeType = detectedMime.ifBlank { guessMimeFromName(displayName, "application/octet-stream") },
                    displayName = displayName
                )
                else -> prepareImage(
                    context = context,
                    uri = uri,
                    mimeType = detectedMime.ifBlank { guessMimeFromName(displayName, "image/jpeg") },
                    displayName = displayName,
                    isOriginal = quality == MediaUploadQuality.ORIGINAL
                )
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
            runCatching { retriever.release() }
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

    private fun guessMimeFromName(fileName: String, fallback: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext.isBlank()) return fallback
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: fallback
    }

    private fun extensionForMime(mimeType: String, fallbackName: String, defaultExt: String): String {
        val nameExt = fallbackName.substringAfterLast('.', "").lowercase()
        if (nameExt.matches(Regex("[a-z0-9]{1,8}"))) return nameExt
        val mimeExt = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType.lowercase())
        if (!mimeExt.isNullOrBlank()) return mimeExt
        return when {
            mimeType.contains("pdf", ignoreCase = true) -> "pdf"
            mimeType.contains("wordprocessingml", ignoreCase = true) -> "docx"
            mimeType.contains("msword", ignoreCase = true) -> "doc"
            mimeType.contains("spreadsheetml", ignoreCase = true) -> "xlsx"
            mimeType.contains("ms-excel", ignoreCase = true) -> "xls"
            mimeType.contains("zip", ignoreCase = true) -> "zip"
            mimeType.contains("png", ignoreCase = true) -> "png"
            mimeType.contains("webp", ignoreCase = true) -> "webp"
            mimeType.contains("heic", ignoreCase = true) -> "heic"
            mimeType.contains("jpeg", ignoreCase = true) || mimeType.contains("jpg", ignoreCase = true) -> "jpg"
            mimeType.contains("webm", ignoreCase = true) -> "webm"
            mimeType.contains("quicktime", ignoreCase = true) -> "mov"
            mimeType.contains("x-matroska", ignoreCase = true) -> "mkv"
            else -> defaultExt
        }
    }

    private fun sanitizeFileName(raw: String, fallbackExt: String, prefix: String): String {
        val trimmed = raw.trim().replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
        if (trimmed.isNotBlank()) return trimmed.take(180)
        return "${prefix}_${System.currentTimeMillis()}.$fallbackExt"
    }

    private fun copyOriginalToSentDir(
        context: Context,
        uri: Uri,
        prefix: String,
        ext: String
    ): Pair<File, Long>? {
        val sentDir = File(context.filesDir, "sent_media").apply { mkdirs() }
        val localCopyFile = File(sentDir, "${prefix}_${System.currentTimeMillis()}.$ext")
        var copiedBytes = 0L
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(localCopyFile).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        copiedBytes += read
                        output.write(buffer, 0, read)
                    }
                }
            } ?: return null
            if (localCopyFile.exists() && copiedBytes > 0L) localCopyFile to copiedBytes else null
        } catch (_: Exception) {
            runCatching { localCopyFile.delete() }
            null
        }
    }

    fun computeSha256(file: File): String {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buf = ByteArray(32 * 1024)
                var read: Int
                while (input.read(buf).also { read = it } != -1) {
                    digest.update(buf, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            ""
        }
    }

    private fun prepareImage(
        context: Context,
        uri: Uri,
        mimeType: String,
        displayName: String,
        isOriginal: Boolean
    ): Result<PreparedMedia> {
        val ext = extensionForMime(mimeType, displayName, "jpg")
        val finalName = sanitizeFileName(displayName, ext, "photo")

        if (isOriginal) {
            // Preserve exact original bytes, resolution, format, and EXIF metadata without re-encoding.
            val copied = copyOriginalToSentDir(context, uri, "orig_img", ext)
                ?: return Result.failure(IllegalStateException("Could not read original image bytes"))
            val localFile = copied.first
            val fileLength = copied.second
            val sha256 = computeSha256(localFile)

            // Read dimensions without loading full bitmap into RAM
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            FileInputStream(localFile).use { BitmapFactory.decodeStream(it, null, bounds) }
            val origW = bounds.outWidth.coerceAtLeast(0)
            val origH = bounds.outHeight.coerceAtLeast(0)

            // Generate a separate lightweight preview thumbnail (never alters original file!)
            val rawThumb = decodeBitmapFromUri(context, uri, MAX_THUMB_DIM)
            val thumbBase64 = if (rawThumb != null) {
                val oriented = rotateBitmapIfNeeded(context, uri, rawThumb)
                val scaled = scaleBitmapDown(oriented, MAX_THUMB_DIM)
                if (oriented !== rawThumb && !rawThumb.isRecycled) rawThumb.recycle()
                if (scaled !== oriented && !oriented.isRecycled) oriented.recycle()
                val encoded = compressBitmapToBase64(scaled, MAX_THUMB_BASE64_CHARS)
                if (!scaled.isRecycled) scaled.recycle()
                encoded
            } else {
                ""
            }

            var inlineBase64 = ""
            if (fileLength in 1L..MAX_RAW_INLINE_BYTES) {
                val rawBytes = localFile.readBytes()
                val b64 = Base64.encodeToString(rawBytes, Base64.NO_WRAP)
                if (b64.length <= MAX_MEDIA_BASE64_CHARS) {
                    inlineBase64 = b64
                }
            }
            val needsChunking = inlineBase64.isBlank() && fileLength in 1L..MAX_CHUNKED_FILE_BYTES
            val tooLarge = inlineBase64.isBlank() && fileLength > MAX_CHUNKED_FILE_BYTES

            return Result.success(
                PreparedMedia(
                    messageType = "image",
                    mimeType = mimeType.ifBlank { "image/jpeg" }.take(128),
                    mediaBase64 = inlineBase64,
                    thumbBase64 = thumbBase64,
                    durationMs = 0L,
                    localUri = Uri.fromFile(localFile).toString().take(500),
                    previewLabel = "📷 Photo",
                    localFilePath = localFile.absolutePath,
                    rawFileSizeBytes = fileLength,
                    requiresChunkUpload = needsChunking,
                    isVideoTooLarge = tooLarge,
                    fileName = finalName,
                    mediaWidth = origW,
                    mediaHeight = origH,
                    sha256 = sha256,
                    isOriginalQuality = true,
                    sourceUri = uri.toString()
                )
            )
        }

        // Compressed data-saver path (fast inline JPEG)
        val rawBitmap = decodeBitmapFromUri(context, uri, MAX_IMAGE_DIM)
            ?: return Result.failure(IllegalStateException("Could not read or decode image"))
        val oriented = rotateBitmapIfNeeded(context, uri, rawBitmap)
        val scaled = scaleBitmapDown(oriented, MAX_IMAGE_DIM)
        val outW = scaled.width
        val outH = scaled.height
        if (oriented !== rawBitmap && !rawBitmap.isRecycled) rawBitmap.recycle()
        if (scaled !== oriented && !oriented.isRecycled) oriented.recycle()

        val encoded = compressBitmapToBase64(scaled, MAX_MEDIA_BASE64_CHARS)
        val estBytes = ((encoded.length * 3L) / 4L).coerceAtLeast(0L)
        if (!scaled.isRecycled) scaled.recycle()

        return Result.success(
            PreparedMedia(
                messageType = "image",
                mimeType = "image/jpeg",
                mediaBase64 = encoded,
                thumbBase64 = "",
                durationMs = 0L,
                localUri = uri.toString().take(500),
                previewLabel = "📷 Photo",
                rawFileSizeBytes = estBytes,
                fileName = finalName,
                mediaWidth = outW,
                mediaHeight = outH,
                isOriginalQuality = false,
                sourceUri = uri.toString()
            )
        )
    }

    private fun prepareVideo(
        context: Context,
        uri: Uri,
        mimeType: String,
        displayName: String,
        isOriginal: Boolean
    ): Result<PreparedMedia> {
        val ext = extensionForMime(mimeType, displayName, "mp4")
        val finalName = sanitizeFileName(displayName, ext, "video")
        val copied = copyOriginalToSentDir(context, uri, "vid", ext)
            ?: return Result.failure(IllegalStateException("Could not read video file"))
        val localCopyFile = copied.first
        val fileLength = copied.second
        val sha256 = computeSha256(localCopyFile)

        val retriever = MediaMetadataRetriever()
        var durationMs = 0L
        var width = 0
        var height = 0
        var bitrate = 0L
        var fps = 0f
        var frameBitmap: Bitmap? = null

        try {
            retriever.setDataSource(localCopyFile.absolutePath)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceIn(0L, 36_000_000L) ?: 0L
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rot == 90 || rot == 270) {
                width = rawH
                height = rawW
            } else {
                width = rawW
                height = rawH
            }
            bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull() ?: 0L
            frameBitmap = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
        } catch (_: Exception) {
            try {
                retriever.setDataSource(context, uri)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()?.coerceIn(0L, 36_000_000L) ?: 0L
                frameBitmap = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.frameAtTime
            } catch (_: Exception) {
            }
        } finally {
            runCatching { retriever.release() }
        }

        // Extract frame rate via MediaExtractor
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(localCopyFile.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val trackMime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (trackMime.startsWith("video/")) {
                    if (fmt.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        fps = runCatching { fmt.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }
                            .getOrElse {
                                runCatching { fmt.getFloat(MediaFormat.KEY_FRAME_RATE) }.getOrDefault(0f)
                            }
                    }
                    if (width == 0 && fmt.containsKey(MediaFormat.KEY_WIDTH)) {
                        width = fmt.getInteger(MediaFormat.KEY_WIDTH)
                    }
                    if (height == 0 && fmt.containsKey(MediaFormat.KEY_HEIGHT)) {
                        height = fmt.getInteger(MediaFormat.KEY_HEIGHT)
                    }
                    break
                }
            }
        } catch (_: Exception) {
        } finally {
            runCatching { extractor.release() }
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
        if (fileLength in 1L..MAX_RAW_INLINE_BYTES) {
            try {
                val rawBytes = localCopyFile.readBytes()
                val encoded = Base64.encodeToString(rawBytes, Base64.NO_WRAP)
                if (encoded.length <= MAX_MEDIA_BASE64_CHARS) {
                    videoBase64 = encoded
                }
            } catch (_: Exception) {
            }
        }

        val needsChunking = videoBase64.isBlank() && fileLength in 1L..MAX_CHUNKED_FILE_BYTES
        val tooLarge = videoBase64.isBlank() && fileLength > MAX_CHUNKED_FILE_BYTES

        return Result.success(
            PreparedMedia(
                messageType = "video",
                mimeType = mimeType.ifBlank { "video/mp4" }.take(128),
                mediaBase64 = videoBase64,
                thumbBase64 = thumbBase64,
                durationMs = durationMs,
                localUri = Uri.fromFile(localCopyFile).toString().take(500),
                previewLabel = "🎥 Video",
                localFilePath = localCopyFile.absolutePath,
                rawFileSizeBytes = fileLength,
                requiresChunkUpload = needsChunking,
                isVideoTooLarge = tooLarge,
                fileName = finalName,
                mediaWidth = width,
                mediaHeight = height,
                mediaBitrate = bitrate,
                mediaFps = fps,
                sha256 = sha256,
                isOriginalQuality = isOriginal,
                sourceUri = uri.toString()
            )
        )
    }

    private fun prepareGenericFile(
        context: Context,
        uri: Uri,
        mimeType: String,
        displayName: String
    ): Result<PreparedMedia> {
        val ext = extensionForMime(mimeType, displayName, "bin")
        val finalName = sanitizeFileName(displayName, ext, "file")
        val copied = copyOriginalToSentDir(context, uri, "file", ext)
            ?: return Result.failure(IllegalStateException("Could not read selected file"))
        val localFile = copied.first
        val fileLength = copied.second
        val sha256 = computeSha256(localFile)

        var inlineBase64 = ""
        if (fileLength in 1L..MAX_RAW_INLINE_BYTES) {
            try {
                val rawBytes = localFile.readBytes()
                val encoded = Base64.encodeToString(rawBytes, Base64.NO_WRAP)
                if (encoded.length <= MAX_MEDIA_BASE64_CHARS) {
                    inlineBase64 = encoded
                }
            } catch (_: Exception) {
            }
        }
        val needsChunking = inlineBase64.isBlank() && fileLength in 1L..MAX_CHUNKED_FILE_BYTES
        val tooLarge = inlineBase64.isBlank() && fileLength > MAX_CHUNKED_FILE_BYTES

        return Result.success(
            PreparedMedia(
                messageType = "file",
                mimeType = mimeType.ifBlank { "application/octet-stream" }.take(128),
                mediaBase64 = inlineBase64,
                thumbBase64 = "",
                durationMs = 0L,
                localUri = Uri.fromFile(localFile).toString().take(500),
                previewLabel = "📎 $finalName".take(120),
                localFilePath = localFile.absolutePath,
                rawFileSizeBytes = fileLength,
                requiresChunkUpload = needsChunking,
                isVideoTooLarge = tooLarge,
                fileName = finalName,
                sha256 = sha256,
                isOriginalQuality = true,
                sourceUri = uri.toString()
            )
        )
    }

    private fun decodeBitmapFromUri(context: Context, uri: Uri, targetMaxDim: Int): Bitmap? {
        val resolver = context.contentResolver
        try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, boundsOpts)
            }
            val sampleSize = if (boundsOpts.outWidth > 0 && boundsOpts.outHeight > 0) {
                calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, targetMaxDim, targetMaxDim)
            } else {
                2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, decodeOpts)
            }
            if (decoded != null) return decoded
        } catch (_: OutOfMemoryError) {
            runCatching {
                val fallbackOpts = BitmapFactory.Options().apply { inSampleSize = 4 }
                resolver.openInputStream(uri)?.use { input ->
                    BitmapFactory.decodeStream(input, null, fallbackOpts)
                }
            }.getOrNull()?.let { return it }
        } catch (_: Exception) {
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val source = ImageDecoder.createSource(resolver, uri)
                return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    val w = info.size.width
                    val h = info.size.height
                    val largest = max(w, h)
                    if (largest > targetMaxDim && largest > 0) {
                        val ratio = targetMaxDim.toFloat() / largest.toFloat()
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

    suspend fun prepareProfilePhotoFromUri(context: Context, uri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val rawBitmap = decodeBitmapFromUri(context, uri, MAX_PROFILE_PHOTO_DIM)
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

    fun splitFileToBase64Chunks(file: File, chunkSizeBytes: Int = CHUNK_RAW_BYTES): List<String> {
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

    suspend fun reassembleChunksToFile(
        context: Context,
        messageId: String,
        orderedBase64Chunks: List<String>,
        fileName: String = "",
        mimeType: String = "",
        expectedSha256: String = ""
    ): File? = withContext(Dispatchers.IO) {
        if (orderedBase64Chunks.isEmpty()) return@withContext null
        try {
            val safeName = messageId.replace(Regex("[^a-zA-Z0-9_]"), "_").ifBlank { "media" }
            val ext = extensionForMime(mimeType, fileName, "bin")
            val dir = File(context.filesDir, "received_media").apply { mkdirs() }
            val outFile = File(dir, "pip_${safeName}.$ext")
            FileOutputStream(outFile).use { out ->
                for (chunk in orderedBase64Chunks) {
                    val decoded = Base64.decode(chunk, Base64.DEFAULT)
                    out.write(decoded)
                }
            }
            if (!outFile.exists() || outFile.length() <= 0L) return@withContext null
            if (expectedSha256.isNotBlank()) {
                val actualHash = computeSha256(outFile)
                if (actualHash.isNotBlank() && !actualHash.equals(expectedSha256, ignoreCase = true)) {
                    runCatching { outFile.delete() }
                    return@withContext null
                }
            }
            outFile
        } catch (_: Exception) {
            null
        }
    }

    suspend fun reassembleChunksToVideoFile(
        context: Context,
        messageId: String,
        orderedBase64Chunks: List<String>
    ): Uri? {
        val file = reassembleChunksToFile(
            context = context,
            messageId = messageId,
            orderedBase64Chunks = orderedBase64Chunks,
            mimeType = "video/mp4"
        )
        return file?.let { Uri.fromFile(it) }
    }

    fun getCachedFileIfPresent(context: Context, messageId: String): File? {
        val safeName = messageId.replace(Regex("[^a-zA-Z0-9_]"), "_").ifBlank { "media" }
        val recvDir = File(context.filesDir, "received_media")
        if (recvDir.exists()) {
            val match = recvDir.listFiles()?.firstOrNull {
                it.isFile && it.length() > 0L && it.name.startsWith("pip_${safeName}.")
            }
            if (match != null) return match
        }
        val legacy = File(context.cacheDir, "alaap_vid_$safeName.mp4")
        if (legacy.exists() && legacy.length() > 0L) return legacy
        val legacyInline = File(context.cacheDir, "barta_vid_$safeName.mp4")
        if (legacyInline.exists() && legacyInline.length() > 0L) return legacyInline
        return null
    }

    fun getCachedVideoUriIfPresent(context: Context, messageId: String): Uri? =
        getCachedFileIfPresent(context, messageId)?.let { Uri.fromFile(it) }

    private fun base64CacheKey(base64: String): String =
        "${base64.length}_${base64.take(24)}_${base64.takeLast(16)}"

    fun getCachedBase64Bitmap(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        val cached = bitmapCache.get(base64CacheKey(base64)) ?: return null
        return if (!cached.isRecycled) cached else null
    }

    fun decodeBase64Bitmap(base64: String, maxDim: Int = 1024): Bitmap? {
        if (base64.isBlank()) return null
        val key = base64CacheKey(base64)
        bitmapCache.get(key)?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val sample = if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim, maxDim)
            } else 1
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            if (bmp != null) {
                bitmapCache.put(key, bmp)
            }
            bmp
        } catch (_: Exception) {
            null
        }
    }

    fun decodeFileBitmapSafe(file: File, maxDim: Int = 2400): Bitmap? {
        if (!file.exists() || file.length() <= 0L) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            FileInputStream(file).use { BitmapFactory.decodeStream(it, null, bounds) }
            val sample = if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim, maxDim)
            } else 1
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            FileInputStream(file).use { BitmapFactory.decodeStream(it, null, opts) }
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
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> "%.2f GB".format(gb)
            mb >= 1.0 -> "%.2f MB".format(mb)
            kb >= 1.0 -> "%.1f KB".format(kb)
            else -> "$bytes B"
        }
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
