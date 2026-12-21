package com.example.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.example.model.ChatMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

sealed interface DownloadState {
    data object Idle : DownloadState
    data class Downloading(val percent: Int) : DownloadState
    data class Complete(
        val savedUri: Uri?,
        val localFilePath: String,
        val displayName: String,
        val mimeType: String,
        val savedLocation: String
    ) : DownloadState
    data class Failed(val message: String) : DownloadState
}

/**
 * Play-Policy-compliant helper for downloading Photos (Original), Videos, Voice notes,
 * PDFs, Word, Excel, ZIP, and arbitrary files via Scoped Storage (MediaStore) on Android 10+
 * and app-specific external directories on older API levels — zero broad storage permissions.
 *
 * Also exposes reactive per-message download state (progress %, complete, open & share).
 */
object MediaDownloadHelper {

    private val _downloadStates = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val downloadStates: StateFlow<Map<String, DownloadState>> = _downloadStates.asStateFlow()

    fun getState(messageId: String): DownloadState =
        _downloadStates.value[messageId] ?: DownloadState.Idle

    private fun setState(messageId: String, state: DownloadState) {
        if (messageId.isBlank()) return
        _downloadStates.update { it + (messageId to state) }
    }

    suspend fun resolveOriginalFile(
        context: Context,
        message: ChatMessage,
        onLoadChunks: (suspend (ChatMessage, (Int) -> Unit) -> Uri?)? = null,
        onProgress: (Int) -> Unit = {}
    ): File? = withContext(Dispatchers.IO) {
        // 1. Check already cached reassembled file
        MediaAttachmentHelper.getCachedFileIfPresent(context, message.id)?.let { return@withContext it }

        // 2. Check inline Base64 payload
        if (message.mediaBase64.isNotBlank()) {
            try {
                val ext = extForMessage(message)
                val safeName = safeSuffix(message.id)
                val dir = File(context.filesDir, "received_media").apply { mkdirs() }
                val outFile = File(dir, "pip_${safeName}.$ext")
                val bytes = Base64.decode(message.mediaBase64, Base64.DEFAULT)
                FileOutputStream(outFile).use { it.write(bytes) }
                if (outFile.exists() && outFile.length() > 0L) {
                    return@withContext outFile
                }
            } catch (_: Exception) {
            }
        }

        // 3. Check local sender file path/URI
        if (message.localMediaUri.isNotBlank()) {
            try {
                val parsed = Uri.parse(message.localMediaUri)
                if (parsed.scheme == "file" && !parsed.path.isNullOrBlank()) {
                    val existing = File(parsed.path!!)
                    if (existing.exists() && existing.length() > 0L) {
                        return@withContext existing
                    }
                } else {
                    resolveUriToTempFile(context, parsed, message.id, extForMessage(message))?.let {
                        return@withContext it
                    }
                }
            } catch (_: Exception) {
            }
        }

        // 4. Download & reassemble chunked original file from Firestore
        if (message.videoChunkCount > 0 && onLoadChunks != null) {
            onProgress(5)
            val reassembledUri = onLoadChunks(message) { pct -> onProgress(pct.coerceIn(5, 95)) }
            if (reassembledUri != null) {
                MediaAttachmentHelper.getCachedFileIfPresent(context, message.id)?.let { return@withContext it }
                return@withContext resolveUriToTempFile(context, reassembledUri, message.id, extForMessage(message))
            }
        }

        null
    }

    suspend fun saveVoiceMessage(
        context: Context,
        message: ChatMessage
    ): Result<String> = withContext(Dispatchers.IO) {
        setState(message.id, DownloadState.Downloading(10))
        val file = VoiceNoteRecorder.getPlayableVoiceFile(
            context = context,
            messageId = message.id,
            mediaBase64 = message.mediaBase64,
            mimeType = message.mediaMimeType,
            localMediaUri = message.localMediaUri
        ) ?: run {
            setState(message.id, DownloadState.Failed("Audio file not found"))
            return@withContext Result.failure(IllegalStateException("Audio file not found"))
        }

        val is3gp = message.mediaMimeType.contains("3gpp", ignoreCase = true) ||
            file.extension.equals("3gp", ignoreCase = true)
        val ext = if (is3gp) "3gp" else "m4a"
        val mime = if (is3gp) "audio/3gpp" else "audio/mp4"
        val fileName = "pip_audio_${safeSuffix(message.id)}_${System.currentTimeMillis()}.$ext"

        saveToMediaStore(
            context = context,
            messageId = message.id,
            sourceFile = file,
            displayName = fileName,
            mimeType = mime,
            bucket = StorageBucket.AUDIO,
            onProgress = { setState(message.id, DownloadState.Downloading(it)) }
        ).map { it.savedLocation }
    }

    suspend fun saveOriginalPhoto(
        context: Context,
        message: ChatMessage,
        onLoadChunks: (suspend (ChatMessage, (Int) -> Unit) -> Uri?)? = null,
        onProgress: (Int) -> Unit = {}
    ): Result<DownloadState.Complete> = withContext(Dispatchers.IO) {
        setState(message.id, DownloadState.Downloading(5))
        onProgress(5)
        val source = resolveOriginalFile(context, message, onLoadChunks) { pct ->
            setState(message.id, DownloadState.Downloading(pct))
            onProgress(pct)
        } ?: run {
            val err = "Photo file unavailable"
            setState(message.id, DownloadState.Failed(err))
            return@withContext Result.failure(IllegalStateException(err))
        }
        val mime = message.mediaMimeType.takeIf { it.startsWith("image/") } ?: "image/jpeg"
        val ext = extForMessage(message)
        val displayName = message.fileName.ifBlank {
            "pip_photo_${safeSuffix(message.id)}_${System.currentTimeMillis()}.$ext"
        }
        saveToMediaStore(
            context = context,
            messageId = message.id,
            sourceFile = source,
            displayName = displayName,
            mimeType = mime,
            bucket = StorageBucket.IMAGE,
            onProgress = {
                setState(message.id, DownloadState.Downloading(it))
                onProgress(it)
            }
        )
    }

    suspend fun saveVideoMessage(
        context: Context,
        message: ChatMessage,
        onLoadVideoChunks: (suspend (ChatMessage, (Int) -> Unit) -> Uri?)? = null,
        onProgress: (Int) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        setState(message.id, DownloadState.Downloading(5))
        onProgress(5)
        val source = resolveOriginalFile(context, message, onLoadVideoChunks) { pct ->
            setState(message.id, DownloadState.Downloading(pct))
            onProgress(pct)
        } ?: run {
            val err = "Video file not found"
            setState(message.id, DownloadState.Failed(err))
            return@withContext Result.failure(IllegalStateException(err))
        }

        val mime = message.mediaMimeType.takeIf { it.startsWith("video/") } ?: "video/mp4"
        val ext = extForMessage(message)
        val fileName = message.fileName.ifBlank {
            "pip_video_${safeSuffix(message.id)}_${System.currentTimeMillis()}.$ext"
        }

        saveToMediaStore(
            context = context,
            messageId = message.id,
            sourceFile = source,
            displayName = fileName,
            mimeType = mime,
            bucket = StorageBucket.VIDEO,
            onProgress = {
                setState(message.id, DownloadState.Downloading(it))
                onProgress(it)
            }
        ).map { it.savedLocation }
    }

    suspend fun saveDocumentOrFile(
        context: Context,
        message: ChatMessage,
        onLoadChunks: (suspend (ChatMessage, (Int) -> Unit) -> Uri?)? = null,
        onProgress: (Int) -> Unit = {}
    ): Result<DownloadState.Complete> = withContext(Dispatchers.IO) {
        setState(message.id, DownloadState.Downloading(5))
        onProgress(5)
        val source = resolveOriginalFile(context, message, onLoadChunks) { pct ->
            setState(message.id, DownloadState.Downloading(pct))
            onProgress(pct)
        } ?: run {
            val err = "File not available"
            setState(message.id, DownloadState.Failed(err))
            return@withContext Result.failure(IllegalStateException(err))
        }

        val mime = message.mediaMimeType.ifBlank { "application/octet-stream" }
        val ext = extForMessage(message)
        val displayName = message.fileName.ifBlank {
            "pip_file_${safeSuffix(message.id)}_${System.currentTimeMillis()}.$ext"
        }

        saveToMediaStore(
            context = context,
            messageId = message.id,
            sourceFile = source,
            displayName = displayName,
            mimeType = mime,
            bucket = StorageBucket.DOWNLOAD,
            onProgress = {
                setState(message.id, DownloadState.Downloading(it))
                onProgress(it)
            }
        )
    }

    suspend fun saveFileToDevice(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String
    ): Result<DownloadState.Complete> = withContext(Dispatchers.IO) {
        val bucket = when {
            mimeType.startsWith("image/") -> StorageBucket.IMAGE
            mimeType.startsWith("video/") -> StorageBucket.VIDEO
            mimeType.startsWith("audio/") -> StorageBucket.AUDIO
            else -> StorageBucket.DOWNLOAD
        }
        saveToMediaStore(
            context = context,
            messageId = "status_${displayName.hashCode()}",
            sourceFile = sourceFile,
            displayName = displayName,
            mimeType = mimeType.ifBlank { "application/octet-stream" },
            bucket = bucket,
            onProgress = {}
        )
    }

    fun openDownloadedFile(context: Context, complete: DownloadState.Complete): Result<Unit> {
        return try {
            val uri = resolveShareableUri(context, complete)
                ?: return Result.failure(IllegalStateException("File no longer accessible"))
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, complete.mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, complete.displayName))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun shareDownloadedFile(context: Context, complete: DownloadState.Complete): Result<Unit> {
        return try {
            val uri = resolveShareableUri(context, complete)
                ?: return Result.failure(IllegalStateException("File no longer accessible"))
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = complete.mimeType.ifBlank { "*/*" }
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Share ${complete.displayName}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun shareFileDirectly(context: Context, file: File, mimeType: String, title: String): Result<Unit> {
        return try {
            val safeDir = File(context.cacheDir, "shared_downloads").apply { mkdirs() }
            val ext = file.extension.ifBlank { "bin" }
            val target = File(safeDir, title.replace(Regex("[^a-zA-Z0-9._\\-]"), "_").ifBlank { "share.$ext" })
            file.copyTo(target, overwrite = true)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType.ifBlank { "*/*" }
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(intent, "Share $title").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun resolveShareableUri(context: Context, complete: DownloadState.Complete): Uri? {
        if (complete.savedUri != null) return complete.savedUri
        val file = File(complete.localFilePath)
        if (!file.exists()) return null
        val shareDir = File(context.cacheDir, "shared_downloads").apply { mkdirs() }
        val target = File(shareDir, complete.displayName.replace(Regex("[^a-zA-Z0-9._\\-]"), "_"))
        runCatching { file.copyTo(target, overwrite = true) }
        val chosen = if (target.exists() && target.length() > 0L) target else file
        return runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", chosen)
        }.getOrNull()
    }

    private enum class StorageBucket { IMAGE, VIDEO, AUDIO, DOWNLOAD }

    private fun saveToMediaStore(
        context: Context,
        messageId: String,
        sourceFile: File,
        displayName: String,
        mimeType: String,
        bucket: StorageBucket,
        onProgress: (Int) -> Unit
    ): Result<DownloadState.Complete> {
        return try {
            val totalBytes = sourceFile.length().coerceAtLeast(1L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val (collection, relativePath) = when (bucket) {
                    StorageBucket.IMAGE -> MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to "${Environment.DIRECTORY_PICTURES}/PipVoice"
                    StorageBucket.VIDEO -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to "${Environment.DIRECTORY_MOVIES}/PipVoice"
                    StorageBucket.AUDIO -> MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to "${Environment.DIRECTORY_MUSIC}/PipVoice"
                    StorageBucket.DOWNLOAD -> MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to "${Environment.DIRECTORY_DOWNLOADS}/PipVoice"
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val itemUri = resolver.insert(collection, values)
                    ?: return Result.failure(IllegalStateException("Could not create file in storage"))
                try {
                    resolver.openOutputStream(itemUri)?.use { out ->
                        FileInputStream(sourceFile).use { input ->
                            val buf = ByteArray(32 * 1024)
                            var copied = 0L
                            var read: Int
                            while (input.read(buf).also { read = it } != -1) {
                                out.write(buf, 0, read)
                                copied += read
                                val pct = 90 + ((copied * 10) / totalBytes).toInt()
                                onProgress(pct.coerceIn(10, 99))
                            }
                        }
                    } ?: throw IllegalStateException("Could not write to storage")
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(itemUri, values, null, null)
                    val done = DownloadState.Complete(
                        savedUri = itemUri,
                        localFilePath = sourceFile.absolutePath,
                        displayName = displayName,
                        mimeType = mimeType,
                        savedLocation = relativePath
                    )
                    setState(messageId, done)
                    onProgress(100)
                    Result.success(done)
                } catch (e: Exception) {
                    resolver.delete(itemUri, null, null)
                    throw e
                }
            } else {
                val baseDir = when (bucket) {
                    StorageBucket.IMAGE -> context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                    StorageBucket.VIDEO -> context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                    StorageBucket.AUDIO -> context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
                    StorageBucket.DOWNLOAD -> context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                } ?: context.filesDir
                val targetDir = File(baseDir, "PipVoice").apply { mkdirs() }
                val targetFile = File(targetDir, displayName)
                FileInputStream(sourceFile).use { input ->
                    FileOutputStream(targetFile).use { out ->
                        input.copyTo(out)
                    }
                }
                val done = DownloadState.Complete(
                    savedUri = runCatching {
                        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", targetFile)
                    }.getOrNull(),
                    localFilePath = targetFile.absolutePath,
                    displayName = displayName,
                    mimeType = mimeType,
                    savedLocation = targetFile.absolutePath
                )
                setState(messageId, done)
                onProgress(100)
                Result.success(done)
            }
        } catch (e: Exception) {
            setState(messageId, DownloadState.Failed(e.localizedMessage ?: "Download failed"))
            Result.failure(e)
        }
    }

    private fun resolveUriToTempFile(context: Context, uri: Uri, messageId: String, ext: String): File? {
        if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
            val existing = File(uri.path!!)
            if (existing.exists() && existing.length() > 0L) return existing
        }
        return try {
            val tmpDir = File(context.cacheDir, "download_tmp").apply { mkdirs() }
            val outFile = File(tmpDir, "tmp_${safeSuffix(messageId)}_${System.currentTimeMillis()}.$ext")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output -> input.copyTo(output) }
            } ?: return null
            if (outFile.exists() && outFile.length() > 0L) outFile else null
        } catch (_: Exception) {
            null
        }
    }

    private fun extForMessage(msg: ChatMessage): String {
        val nameExt = msg.fileName.substringAfterLast('.', "").lowercase()
        if (nameExt.matches(Regex("[a-z0-9]{1,8}"))) return nameExt
        val mimeExt = MimeTypeMap.getSingleton().getExtensionFromMimeType(msg.mediaMimeType.lowercase())
        if (!mimeExt.isNullOrBlank()) return mimeExt
        return when (msg.messageType) {
            "image" -> "jpg"
            "video" -> "mp4"
            "voice" -> "m4a"
            else -> when {
                msg.mediaMimeType.contains("pdf", true) -> "pdf"
                msg.mediaMimeType.contains("word", true) -> "docx"
                msg.mediaMimeType.contains("excel", true) || msg.mediaMimeType.contains("spreadsheet", true) -> "xlsx"
                msg.mediaMimeType.contains("zip", true) -> "zip"
                else -> "bin"
            }
        }
    }

    private fun safeSuffix(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_]"), "").take(12).ifBlank { "media" }
}
