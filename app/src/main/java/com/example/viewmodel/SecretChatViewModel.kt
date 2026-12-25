package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.media.PreparedMedia
import com.example.secret.DecryptedSecretMessage
import com.example.secret.SecretChatRepository
import com.example.secret.SecretCrypto
import com.example.secret.SecretMessageDoc
import com.example.secret.SecretSessionManager
import com.example.secret.UnlockedSecretSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class SecretChatViewModel(
    private val repository: SecretChatRepository,
    private val secretChatId: String,
    private val currentUserId: String,
    private val currentUserName: String,
    private val callRepository: com.example.data.BartaRepository? = null
) : ViewModel() {

    private var activeSession: UnlockedSecretSession? = SecretSessionManager.getSession(secretChatId)

    private val _isLocked = MutableStateFlow(activeSession == null)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _peerTitle = MutableStateFlow(activeSession?.peerTitle.orEmpty().ifBlank { "Secret Chat" })
    val peerTitle: StateFlow<String> = _peerTitle.asStateFlow()

    private val _isOwner = MutableStateFlow(false)
    val isOwner: StateFlow<Boolean> = _isOwner.asStateFlow()

    private val _memberUids = MutableStateFlow<List<String>>(listOf(currentUserId))

    private val _messages = MutableStateFlow<List<DecryptedSecretMessage>>(emptyList())
    val messages: StateFlow<List<DecryptedSecretMessage>> = _messages.asStateFlow()

    private val _isLoading = MutableStateFlow(activeSession != null)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _draftText = MutableStateFlow("")
    val draftText: StateFlow<String> = _draftText.asStateFlow()

    private val _replyingTo = MutableStateFlow<DecryptedSecretMessage?>(null)
    val replyingTo: StateFlow<DecryptedSecretMessage?> = _replyingTo.asStateFlow()

    private val _isStartingCall = MutableStateFlow(false)
    val isStartingCall: StateFlow<Boolean> = _isStartingCall.asStateFlow()

    private val _events = MutableSharedFlow<SecretVaultEvent>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    private val thumbCache = ConcurrentHashMap<String, Bitmap>()

    init {
        val session = activeSession
        if (session != null) {
            observeSessionAndMessages(session)
        } else {
            viewModelScope.launch {
                _events.emit(SecretVaultEvent.ForceLocked)
            }
        }
    }

    private fun observeSessionAndMessages(session: UnlockedSecretSession) {
        viewModelScope.launch {
            var sawSecretChatDoc = false
            repository.observeSecretChat(secretChatId).collect { doc ->
                if (doc == null) {
                    if (sawSecretChatDoc) {
                        forceLockInternal(null)
                    }
                    return@collect
                }
                sawSecretChatDoc = true
                _isOwner.value = doc.createdBy == currentUserId
                _memberUids.value = doc.memberUids.ifEmpty { listOf(currentUserId) }
                val expectedKeyVersion = activeSession?.keyVersion ?: session.keyVersion
                if (doc.keyVersion != expectedKeyVersion) {
                    forceLockInternal(null)
                }
            }
        }

        viewModelScope.launch {
            var sawVault = false
            repository.observeVault(secretChatId, currentUserId).collect { vault ->
                if (vault != null) {
                    sawVault = true
                    val currentEpoch = activeSession?.sessionEpoch ?: session.sessionEpoch
                    if (vault.sessionEpoch != currentEpoch) {
                        forceLockInternal(null)
                    }
                } else if (sawVault) {
                    forceLockInternal(null)
                }
            }
        }

        viewModelScope.launch {
            repository.observeMessages(secretChatId, currentUserId).collect { rawList ->
                val current = activeSession ?: return@collect
                val decrypted = withContext(Dispatchers.Default) {
                    decryptMessageList(current, rawList)
                }
                _messages.value = decrypted
                _isLoading.value = false
                viewModelScope.launch {
                    repository.markMessagesRead(secretChatId, rawList, currentUserId)
                }
            }
        }
    }

    private fun decryptMessageList(
        session: UnlockedSecretSession,
        docs: List<SecretMessageDoc>
    ): List<DecryptedSecretMessage> {
        val key = session.copyKey() ?: return emptyList()
        return try {
            docs.map { doc ->
                val plainJson = SecretCrypto.decryptText(doc.ciphertextBase64, key)
                if (plainJson == null) {
                    DecryptedSecretMessage(
                        id = doc.id,
                        senderId = doc.senderId,
                        senderName = doc.senderName,
                        mediaType = doc.mediaType,
                        text = "",
                        fileName = "",
                        fileSizeBytes = 0L,
                        mimeType = "",
                        durationMs = 0L,
                        mediaCipherBase64 = "",
                        thumbBitmap = null,
                        chunkCount = doc.chunkCount,
                        readByUids = doc.readByUids,
                        deleted = doc.deleted,
                        createdAt = doc.createdAt,
                        decryptionFailed = true
                    )
                } else {
                    val payload = SecretCrypto.decodeEncryptedPayload(plainJson)
                    val thumb = thumbCache[doc.id] ?: if (doc.thumbCipherBase64.isNotBlank()) {
                        val bytes = SecretCrypto.decryptFromBase64(doc.thumbCipherBase64, key)
                        if (bytes != null) {
                            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
                                .getOrNull()
                                ?.also { thumbCache[doc.id] = it }
                        } else null
                    } else null

                    DecryptedSecretMessage(
                        id = doc.id,
                        senderId = doc.senderId,
                        senderName = doc.senderName,
                        mediaType = doc.mediaType,
                        text = payload.text,
                        fileName = payload.fileName,
                        fileSizeBytes = payload.fileSizeBytes,
                        mimeType = payload.mimeType,
                        durationMs = payload.durationMs,
                        mediaCipherBase64 = doc.mediaCipherBase64,
                        thumbBitmap = thumb,
                        chunkCount = doc.chunkCount,
                        readByUids = doc.readByUids,
                        deleted = doc.deleted,
                        createdAt = doc.createdAt,
                        decryptionFailed = false
                    )
                }
            }
        } finally {
            SecretCrypto.wipeKey(key)
        }
    }

    fun updateDraft(text: String) {
        _draftText.value = text
    }

    fun setReplyTarget(message: DecryptedSecretMessage?) {
        _replyingTo.value = message
    }

    fun sendText() {
        val session = activeSession ?: return
        val rawText = _draftText.value.trim()
        if (rawText.isBlank() || _isSending.value) return
        val reply = _replyingTo.value
        val textToSend = if (reply != null) {
            val preview = when (reply.mediaType) {
                "voice" -> com.example.ai.VoiceTranslationPayload.displayPreview(reply.text, "🎤 Voice")
                "image" -> "📷 Photo"
                "video" -> "🎥 Video"
                "file" -> "📎 ${reply.fileName.ifBlank { "File" }}"
                else -> reply.text.substringAfter("» ", reply.text).take(80)
            }
            "↩ ${reply.senderName}: $preview\n» $rawText"
        } else {
            rawText
        }
        _draftText.value = ""
        _replyingTo.value = null
        viewModelScope.launch {
            _isSending.value = true
            try {
                repository.sendEncryptedText(
                    session = session,
                    senderName = currentUserName,
                    memberUids = _memberUids.value,
                    text = textToSend
                ).onFailure { err ->
                    _draftText.value = rawText
                    _replyingTo.value = reply
                    _events.emit(SecretVaultEvent.Toast(err.localizedMessage ?: "Failed to send message"))
                }
            } finally {
                _isSending.value = false
            }
        }
    }

    fun startSecretCall(
        callKind: com.example.model.CallKind,
        onCallReady: (String) -> Unit
    ) {
        val repo = callRepository ?: run {
            viewModelScope.launch {
                _events.emit(SecretVaultEvent.Toast("Private calling is unavailable right now."))
            }
            return
        }
        if (_isStartingCall.value) return
        viewModelScope.launch {
            _isStartingCall.value = true
            try {
                val result = repo.startSecretCall(
                    secretChatId = secretChatId,
                    memberUids = _memberUids.value,
                    callKind = callKind
                )
                result
                    .onSuccess { callId -> onCallReady(callId) }
                    .onFailure { err ->
                        _events.emit(SecretVaultEvent.Toast(err.localizedMessage ?: "Failed to start private call"))
                    }
            } finally {
                _isStartingCall.value = false
            }
        }
    }

    suspend fun translateVoiceNoteForReview(
        voiceMedia: PreparedMedia,
        targetLang: com.example.settings.ChatTranslateLanguage,
        context: Context? = null
    ): Result<com.example.ai.VoiceTranslationPayload> {
        val file = File(voiceMedia.localFilePath)
        return com.example.ai.VoiceAiTranslator.translateAudioFile(
            audioFile = file,
            mimeType = voiceMedia.mimeType,
            targetLang = targetLang,
            context = context?.applicationContext
        )
    }

    fun sendImageUri(context: Context, uri: Uri) {
        val session = activeSession ?: return
        if (_isSending.value) return
        viewModelScope.launch {
            _isSending.value = true
            try {
                val prepared = withContext(Dispatchers.IO) {
                    val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                    val name = queryDisplayName(context, uri) ?: "secret_photo.jpg"
                    val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Could not read image")
                    val compressed = compressImageForSecretChat(raw, maxDim = 1280, quality = 78)
                    val thumb = compressImageForSecretChat(raw, maxDim = 360, quality = 62)
                    Triple(compressed, thumb, Pair(mime, name))
                }
                repository.sendEncryptedMedia(
                    session = session,
                    senderName = currentUserName,
                    memberUids = _memberUids.value,
                    mediaType = "image",
                    plainBytes = prepared.first,
                    mimeType = "image/jpeg",
                    fileName = prepared.third.second.substringBeforeLast('.').ifBlank { "secret_photo" } + ".jpg",
                    thumbPlainBytes = prepared.second
                ).onFailure { err ->
                    _events.emit(SecretVaultEvent.Toast(err.localizedMessage ?: "Failed to send image"))
                }
            } catch (t: Throwable) {
                _events.emit(SecretVaultEvent.Toast(t.localizedMessage ?: "Failed to process image"))
            } finally {
                _isSending.value = false
            }
        }
    }

    fun sendVideoUri(context: Context, uri: Uri) {
        val session = activeSession ?: return
        if (_isSending.value) return
        viewModelScope.launch {
            _isSending.value = true
            try {
                val result = withContext(Dispatchers.IO) {
                    val mime = context.contentResolver.getType(uri) ?: "video/mp4"
                    val name = queryDisplayName(context, uri) ?: "secret_video.mp4"
                    val size = queryFileSize(context, uri)
                    if (size > SecretChatRepository.MAX_UPLOAD_BYTES) {
                        error("Video is too large (max 4.5 MB)")
                    }
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Could not read video")
                    if (bytes.size > SecretChatRepository.MAX_UPLOAD_BYTES) {
                        error("Video is too large (max 4.5 MB)")
                    }
                    var durationMs = 0L
                    var thumbBytes: ByteArray? = null
                    runCatching {
                        val retriever = MediaMetadataRetriever()
                        retriever.setDataSource(context, uri)
                        durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                            ?.toLongOrNull() ?: 0L
                        val frame = retriever.getFrameAtTime(0)
                        if (frame != null) {
                            thumbBytes = bitmapToJpeg(frame, maxDim = 360, quality = 60)
                        }
                        retriever.release()
                    }
                    Triple(bytes, thumbBytes, Triple(mime, name, durationMs))
                }
                repository.sendEncryptedMedia(
                    session = session,
                    senderName = currentUserName,
                    memberUids = _memberUids.value,
                    mediaType = "video",
                    plainBytes = result.first,
                    mimeType = result.third.first,
                    fileName = result.third.second,
                    durationMs = result.third.third,
                    thumbPlainBytes = result.second
                ).onFailure { err ->
                    _events.emit(SecretVaultEvent.Toast(err.localizedMessage ?: "Failed to send video"))
                }
            } catch (t: Throwable) {
                _events.emit(SecretVaultEvent.Toast(t.localizedMessage ?: "Failed to process video"))
            } finally {
                _isSending.value = false
            }
        }
    }

    fun sendVoicePrepared(media: PreparedMedia) {
        val session = activeSession ?: return
        if (_isSending.value) return
        viewModelScope.launch {
            _isSending.value = true
            try {
                val bytes = withContext(Dispatchers.IO) {
                    val path = media.localFilePath
                    val f = if (path.isNotBlank()) File(path) else null
                    val raw = if (f != null && f.exists()) {
                        f.readBytes().also { runCatching { f.delete() } }
                    } else {
                        android.util.Base64.decode(media.mediaBase64, android.util.Base64.DEFAULT)
                    }
                    raw
                }
                val ext = if (media.mimeType.contains("3gpp")) "3gp" else "m4a"
                repository.sendEncryptedMedia(
                    session = session,
                    senderName = currentUserName,
                    memberUids = _memberUids.value,
                    mediaType = "voice",
                    plainBytes = bytes,
                    mimeType = media.mimeType,
                    fileName = "voice_${System.currentTimeMillis()}.$ext",
                    durationMs = media.durationMs
                ).onFailure { err ->
                    _events.emit(SecretVaultEvent.Toast(err.localizedMessage ?: "Failed to send voice message"))
                }
            } catch (t: Throwable) {
                _events.emit(SecretVaultEvent.Toast(t.localizedMessage ?: "Failed to process voice message"))
            } finally {
                _isSending.value = false
            }
        }
    }

    fun sendFileUri(context: Context, uri: Uri) {
        val session = activeSession ?: return
        if (_isSending.value) return
        viewModelScope.launch {
            _isSending.value = true
            try {
                val data = withContext(Dispatchers.IO) {
                    val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
                    val name = queryDisplayName(context, uri) ?: "secret_file"
                    val size = queryFileSize(context, uri)
                    if (size > SecretChatRepository.MAX_UPLOAD_BYTES) {
                        error("File is too large (max 4.5 MB)")
                    }
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Could not read file")
                    if (bytes.size > SecretChatRepository.MAX_UPLOAD_BYTES) {
                        error("File is too large (max 4.5 MB)")
                    }
                    Triple(bytes, mime, name)
                }
                repository.sendEncryptedMedia(
                    session = session,
                    senderName = currentUserName,
                    memberUids = _memberUids.value,
                    mediaType = "file",
                    plainBytes = data.first,
                    mimeType = data.second,
                    fileName = data.third
                ).onFailure { err ->
                    _events.emit(SecretVaultEvent.Toast(err.localizedMessage ?: "Failed to send file"))
                }
            } catch (t: Throwable) {
                _events.emit(SecretVaultEvent.Toast(t.localizedMessage ?: "Failed to process file"))
            } finally {
                _isSending.value = false
            }
        }
    }

    suspend fun decryptMediaFile(context: Context, message: DecryptedSecretMessage): File? {
        val session = activeSession ?: return null
        return repository.decryptMediaToTempFile(context.applicationContext, session, message)
    }

    fun deleteMessage(message: DecryptedSecretMessage) {
        viewModelScope.launch {
            repository.deleteMessage(secretChatId, message)
                .onSuccess { thumbCache.remove(message.id) }
                .onFailure { err ->
                    _events.emit(SecretVaultEvent.Toast(err.localizedMessage ?: "Failed to delete message"))
                }
        }
    }

    fun changePassword(
        context: Context,
        currentPin: String,
        newPin: String,
        onDone: (Boolean, String) -> Unit
    ) {
        val session = activeSession ?: return onDone(false, "Secret Chat is locked")
        viewModelScope.launch {
            repository.changeOwnPassword(context.applicationContext, session, currentPin, newPin)
                .onSuccess { updated ->
                    activeSession = updated
                    onDone(true, "Password updated. Old sessions invalidated.")
                }
                .onFailure { err ->
                    onDone(false, err.localizedMessage ?: "Failed to change password")
                }
        }
    }

    fun resetPassword(
        context: Context,
        newPin: String,
        onDone: (Boolean, String) -> Unit
    ) {
        val session = activeSession ?: return onDone(false, "Secret Chat is locked")
        viewModelScope.launch {
            repository.resetOwnPasswordAndInvalidateSessions(context.applicationContext, session, newPin)
                .onSuccess {
                    clearMemoryAndLock(context)
                    onDone(true, "Password reset. Please unlock again with your new password.")
                }
                .onFailure { err ->
                    onDone(false, err.localizedMessage ?: "Failed to reset password")
                }
        }
    }

    fun lockNow(context: Context) {
        clearMemoryAndLock(context)
    }

    private fun forceLockInternal(context: Context?) {
        clearMemoryAndLock(context)
        viewModelScope.launch {
            _events.emit(SecretVaultEvent.ForceLocked)
        }
    }

    private fun clearMemoryAndLock(context: Context?) {
        val oldSession = activeSession
        activeSession = null
        if (oldSession != null) {
            SecretSessionManager.lockAndWipe(
                secretChatId = secretChatId,
                context = context?.applicationContext,
                expectedSession = oldSession
            )
        } else if (context != null) {
            SecretSessionManager.clearTempDecryptedFiles(context.applicationContext)
        }
        _messages.value = emptyList()
        _draftText.value = ""
        thumbCache.clear()
        _isLocked.value = true
    }

    override fun onCleared() {
        clearMemoryAndLock(null)
        super.onCleared()
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }

    private fun queryFileSize(context: Context, uri: Uri): Long {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getLong(0) else 0L
                } ?: 0L
        }.getOrDefault(0L)
    }

    private fun compressImageForSecretChat(raw: ByteArray, maxDim: Int, quality: Int): ByteArray {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, opts)
        var sample = 1
        while (opts.outWidth / sample > maxDim * 2 || opts.outHeight / sample > maxDim * 2) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size, decodeOpts) ?: return raw
        return bitmapToJpeg(bmp, maxDim, quality)
    }

    private fun bitmapToJpeg(source: Bitmap, maxDim: Int, quality: Int): ByteArray {
        val w = source.width
        val h = source.height
        val scale = if (maxOf(w, h) > maxDim) maxDim.toFloat() / maxOf(w, h).toFloat() else 1f
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(source, (w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1), true)
        } else source
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        if (scaled !== source) scaled.recycle()
        return out.toByteArray()
    }
}

sealed interface SecretVaultEvent {
    data object ForceLocked : SecretVaultEvent
    data class Toast(val message: String) : SecretVaultEvent
}
