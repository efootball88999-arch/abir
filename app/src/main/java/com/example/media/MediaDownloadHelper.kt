package com.example.media

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.model.ChatMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Play-Policy-compliant helper for downloading sent audio (voice notes) and video
 * attachments to the user's device using scoped MediaStore on Android 10+ and
 * app-specific external media directories on older API levels (zero storage permissions).
 */
object MediaDownloadHelper {

    suspend fun saveVoiceMessage(
        context: Context,
        message: ChatMessage
    ): Result<String> = withContext(Dispatchers.IO) {
        val file = VoiceNoteRecorder.getPlayableVoiceFile(
            context = context,
            messageId = message.id,
            mediaBase64 = message.mediaBase64,
            mimeType = message.mediaMimeType,
            localMediaUri = message.localMediaUri
        ) ?: return@withContext Result.failure(IllegalStateException("Audio file not found"))

        val is3gp = message.mediaMimeType.contains("3gpp", ignoreCase = true) ||
            file.extension.equals("3gp", ignoreCase = true)
        val ext = if (is3gp) "3gp" else "m4a"
        val mime = if (is3gp) "audio/3gpp" else "audio/mp4"
        val fileName = "pip_audio_${safeSuffix(message.id)}_${System.currentTimeMillis()}.$ext"

        saveFileToDevice(
            context = context,
            sourceFile = file,
            displayName = fileName,
            mimeType = mime,
            isVideo = false
        )
    }

    suspend fun saveVideoMessage(
        context: Context,
        message: ChatMessage,
        onLoadVideoChunks: (suspend (ChatMessage, (Int) -> Unit) -> Uri?)? = null,
        onProgress: (Int) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        var resolvedUri: Uri? = MediaAttachmentHelper.getCachedVideoUriIfPresent(context, message.id)
        if (resolvedUri == null) {
            resolvedUri = MediaAttachmentHelper.getPlayableVideoUri(
                context = context,
                messageId = message.id,
                mediaBase64 = message.mediaBase64,
                localMediaUri = message.localMediaUri
            )
        }
        if (resolvedUri == null && message.videoChunkCount > 0 && onLoadVideoChunks != null) {
            onProgress(5)
            resolvedUri = onLoadVideoChunks(message) { pct -> onProgress(pct.coerceIn(0, 100)) }
        }
        val uri = resolvedUri
            ?: return@withContext Result.failure(IllegalStateException("Video file not found"))

        val tempFile = resolveUriToTempFile(context, uri, message.id)
            ?: return@withContext Result.failure(IllegalStateException("Could not read video file"))
        val shouldDeleteTemp = tempFile.parentFile?.name == "download_tmp"

        val mime = message.mediaMimeType.takeIf { it.startsWith("video/") } ?: "video/mp4"
        val ext = when {
            mime.contains("webm", ignoreCase = true) -> "webm"
            mime.contains("3gpp", ignoreCase = true) -> "3gp"
            mime.contains("quicktime", ignoreCase = true) -> "mov"
            else -> "mp4"
        }
        val fileName = "pip_video_${safeSuffix(message.id)}_${System.currentTimeMillis()}.$ext"

        try {
            saveFileToDevice(
                context = context,
                sourceFile = tempFile,
                displayName = fileName,
                mimeType = mime,
                isVideo = true
            )
        } finally {
            if (shouldDeleteTemp) {
                try {
                    tempFile.delete()
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun resolveUriToTempFile(context: Context, uri: Uri, messageId: String): File? {
        if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
            val existing = File(uri.path!!)
            if (existing.exists() && existing.length() > 0L) return existing
        }
        return try {
            val tmpDir = File(context.cacheDir, "download_tmp").apply { mkdirs() }
            val outFile = File(tmpDir, "tmp_${safeSuffix(messageId)}_${System.currentTimeMillis()}.mp4")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            if (outFile.exists() && outFile.length() > 0L) outFile else null
        } catch (_: Exception) {
            null
        }
    }

    private fun saveFileToDevice(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String,
        isVideo: Boolean
    ): Result<String> {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val collection = if (isVideo) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                }
                val relativePath = if (isVideo) {
                    "${Environment.DIRECTORY_MOVIES}/PipChat"
                } else {
                    "${Environment.DIRECTORY_MUSIC}/PipChat"
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val itemUri = resolver.insert(collection, values)
                    ?: return Result.failure(IllegalStateException("Could not create file in media store"))
                try {
                    resolver.openOutputStream(itemUri)?.use { out ->
                        FileInputStream(sourceFile).use { input ->
                            input.copyTo(out)
                        }
                    } ?: throw IllegalStateException("Could not write to file")
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(itemUri, values, null, null)
                    Result.success(relativePath)
                } catch (e: Exception) {
                    resolver.delete(itemUri, null, null)
                    throw e
                }
            } else {
                val baseDir = context.getExternalFilesDir(
                    if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_MUSIC
                ) ?: context.filesDir
                val targetDir = File(baseDir, "PipChat").apply { mkdirs() }
                val targetFile = File(targetDir, displayName)
                FileInputStream(sourceFile).use { input ->
                    FileOutputStream(targetFile).use { out ->
                        input.copyTo(out)
                    }
                }
                Result.success(targetFile.absolutePath)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun safeSuffix(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_]"), "").take(12).ifBlank { "media" }
}
