package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ChatAiTranslator
import com.example.data.BartaRepository
import com.example.media.MediaAttachmentHelper
import com.example.media.MediaHint
import com.example.media.PreparedMedia
import com.example.model.CallKind
import com.example.model.Chat
import com.example.model.ChatMessage
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.secret.SecretChatRepository
import com.example.secret.SecretCommand
import com.example.secret.SecretCommandParser
import com.example.secret.SecretDeleteResult
import com.example.secret.SecretDeleteVerifyResult
import com.example.secret.SecretPasswordChangeResult
import com.example.secret.SecretSetupResult
import com.example.secret.SecretUnlockResult
import com.example.settings.ChatTranslateLanguage
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface SecretUiPrompt {
    data class SetupSuccess(val secretChatId: String, val peerTitle: String, val joined: Boolean) : SecretUiPrompt
    data class UnlockReady(val secretChatId: String, val peerTitle: String) : SecretUiPrompt
    data class ConfirmDelete(val secretChatId: String, val peerTitle: String, val pin: String) : SecretUiPrompt
    data class Notice(val text: String) : SecretUiPrompt
    data class Error(val text: String) : SecretUiPrompt
}

class ChatViewModel(
    private val repository: BartaRepository,
    private val chatId: String,
    private val currentUserId: String
) : ViewModel() {

    val chatState: StateFlow<UiState<Chat?>> = repository.observeChat(chatId, currentUserId)
        .map<Chat?, UiState<Chat?>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing chat", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load chat"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = UiState.Loading
        )

    val messagesState: StateFlow<UiState<List<ChatMessage>>> = repository.observeMessages(chatId, currentUserId)
        .map<List<ChatMessage>, UiState<List<ChatMessage>>> { list ->
            markUnreadMessages(list)
            UiState.Success(list)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing messages", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load messages"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = UiState.Loading
        )

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeMyProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(UiState.Success(null))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = UiState.Loading
        )

    private val _draftText = MutableStateFlow("")
    val draftText: StateFlow<String> = _draftText.asStateFlow()

    private val _replyingTo = MutableStateFlow<ChatMessage?>(null)
    val replyingTo: StateFlow<ChatMessage?> = _replyingTo.asStateFlow()

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _isTranslating = MutableStateFlow(false)
    val isTranslating: StateFlow<Boolean> = _isTranslating.asStateFlow()

    private val _isPreparingMedia = MutableStateFlow(false)
    val isPreparingMedia: StateFlow<Boolean> = _isPreparingMedia.asStateFlow()

    private val _pendingMedia = MutableStateFlow<PreparedMedia?>(null)
    val pendingMedia: StateFlow<PreparedMedia?> = _pendingMedia.asStateFlow()

    private val _uploadProgressPercent = MutableStateFlow(0)
    val uploadProgressPercent: StateFlow<Int> = _uploadProgressPercent.asStateFlow()

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val errors = _errors.asSharedFlow()

    private val _callStarted = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val callStarted = _callStarted.asSharedFlow()

    private val secretRepository = SecretChatRepository(repository.firestore)

    private val _secretPrompt = MutableSharedFlow<SecretUiPrompt>(extraBufferCapacity = 4)
    val secretPrompt = _secretPrompt.asSharedFlow()

    private var lastTypingSentAtMs = 0L

    fun updateDraft(text: String) {
        val wasBlank = _draftText.value.isBlank()
        _draftText.value = text
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        val typingAllowed = com.example.settings.AppSettingsStore.settings.value.typingIndicatorEnabled
        if (!typingAllowed) {
            if (!wasBlank) {
                viewModelScope.launch {
                    repository.updateTypingStatus(chatId, profile, isTyping = false)
                }
            }
            return
        }
        val now = System.currentTimeMillis()
        if (text.isNotBlank() && (wasBlank || now - lastTypingSentAtMs > 4000L)) {
            lastTypingSentAtMs = now
            viewModelScope.launch {
                repository.updateTypingStatus(chatId, profile, isTyping = true)
            }
        } else if (text.isBlank() && !wasBlank) {
            lastTypingSentAtMs = now
            viewModelScope.launch {
                repository.updateTypingStatus(chatId, profile, isTyping = false)
            }
        }
    }

    fun setReplyTarget(message: ChatMessage?) {
        _replyingTo.value = message
    }

    fun sendMessage(
        autoTranslate: Boolean = false,
        targetLang: ChatTranslateLanguage = ChatTranslateLanguage.EN,
        context: Context? = null,
        peerTitleOverride: String = ""
    ) {
        val chat = (chatState.value as? UiState.Success)?.data ?: return
        val profile = (profileState.value as? UiState.Success)?.data
            ?: UserProfile(userId = currentUserId, displayName = "Me")
        val text = _draftText.value.trim()
        if (text.isBlank() || _isSending.value) return

        // Always intercept Secret Chat commands BEFORE touching normal chat messages.
        val command = SecretCommandParser.parse(text)
        if (command != null) {
            val resolvedPeerTitle = peerTitleOverride.ifBlank { chat.displayTitle(currentUserId, "Secret Chat") }
            val secretChatId = SecretChatRepository.secretChatIdFor(chat.id)
            if (command is SecretCommand.Setup) {
                // Rule #12: Never publish setup command to normal chat.
                _draftText.value = ""
                _replyingTo.value = null
                val appCtx = context?.applicationContext ?: return
                viewModelScope.launch {
                    _isSending.value = true
                    try {
                        when (val result = secretRepository.setupPassword(appCtx, chat, resolvedPeerTitle, command.pin)) {
                            is SecretSetupResult.Created -> {
                                _secretPrompt.emit(
                                    SecretUiPrompt.SetupSuccess(result.session.secretChatId, resolvedPeerTitle, joined = false)
                                )
                            }
                            is SecretSetupResult.Joined -> {
                                _secretPrompt.emit(
                                    SecretUiPrompt.SetupSuccess(result.session.secretChatId, resolvedPeerTitle, joined = true)
                                )
                            }
                            SecretSetupResult.AlreadyHasVault -> {
                                _secretPrompt.emit(
                                    SecretUiPrompt.Notice("Secret Chat already set up. Enter your 4-digit password to unlock.")
                                )
                            }
                            SecretSetupResult.AlreadyExistsNeedPeerCode -> {
                                _secretPrompt.emit(
                                    SecretUiPrompt.Error("Secret Chat already exists. Enter the existing 4-digit password first.")
                                )
                            }
                            is SecretSetupResult.Blocked -> {
                                _secretPrompt.emit(
                                    SecretUiPrompt.Error(formatLockoutMessage(result.remainingMs))
                                )
                            }
                            is SecretSetupResult.Error -> {
                                _secretPrompt.emit(SecretUiPrompt.Error(result.message))
                            }
                        }
                    } finally {
                        _isSending.value = false
                    }
                }
                return
            } else if (command is SecretCommand.Unlock) {
                val appCtx = context?.applicationContext
                if (appCtx != null) {
                    val replyBackup = _replyingTo.value
                    _draftText.value = ""
                    _replyingTo.value = null
                    viewModelScope.launch {
                        _isSending.value = true
                        try {
                            if (secretRepository.exists(secretChatId)) {
                                // Rule #12: Never publish unlock password to normal chat.
                                when (val res = secretRepository.unlock(appCtx, chat.id, resolvedPeerTitle, command.pin)) {
                                    is SecretUnlockResult.Unlocked -> {
                                        _secretPrompt.emit(
                                            SecretUiPrompt.UnlockReady(res.session.secretChatId, resolvedPeerTitle)
                                        )
                                    }
                                    is SecretUnlockResult.WrongPassword -> {
                                        val now = System.currentTimeMillis()
                                        val msg = if (res.blockedUntilMs > now) {
                                            formatLockoutMessage(res.blockedUntilMs - now)
                                        } else {
                                            val left = (5L - res.attempts).coerceAtLeast(0L)
                                            "Wrong Secret Password ($left tries left before temporary block)."
                                        }
                                        _secretPrompt.emit(SecretUiPrompt.Error(msg))
                                    }
                                    is SecretUnlockResult.Blocked -> {
                                        _secretPrompt.emit(SecretUiPrompt.Error(formatLockoutMessage(res.remainingMs)))
                                    }
                                    SecretUnlockResult.NotFound -> {
                                        sendNormalMessageInternal(chat, profile, text, replyBackup, autoTranslate, targetLang)
                                    }
                                    is SecretUnlockResult.Error -> {
                                        _secretPrompt.emit(SecretUiPrompt.Error(res.message))
                                    }
                                }
                            } else {
                                // No Secret Chat exists yet: allow normal 4-digit messages (e.g. years/prices).
                                sendNormalMessageInternal(chat, profile, text, replyBackup, autoTranslate, targetLang)
                            }
                        } finally {
                            _isSending.value = false
                        }
                    }
                    return
                }
            } else if (command is SecretCommand.ChangePassword) {
                // Rule #12: Never publish password-change command to normal chat.
                _draftText.value = ""
                _replyingTo.value = null
                val appCtx = context?.applicationContext ?: return
                viewModelScope.launch {
                    _isSending.value = true
                    try {
                        when (val res = secretRepository.changePasswordForBothByCommand(appCtx, chat.id, command.oldPin, command.newPin)) {
                            is SecretPasswordChangeResult.Changed -> {
                                _secretPrompt.emit(
                                    SecretUiPrompt.Notice("Secret Password changed for both users. Old password is no longer valid.")
                                )
                            }
                            SecretPasswordChangeResult.NotOwner -> {
                                _secretPrompt.emit(
                                    SecretUiPrompt.Error("Only the Secret Chat owner can change the password.")
                                )
                            }
                            SecretPasswordChangeResult.NotFound -> {
                                _secretPrompt.emit(
                                    SecretUiPrompt.Error("No Secret Chat found for this conversation.")
                                )
                            }
                            SecretPasswordChangeResult.SamePassword -> {
                                _secretPrompt.emit(
                                    SecretUiPrompt.Error("New password must be different from the old password.")
                                )
                            }
                            is SecretPasswordChangeResult.WrongPassword -> {
                                val now = System.currentTimeMillis()
                                val msg = if (res.blockedUntilMs > now) {
                                    formatLockoutMessage(res.blockedUntilMs - now)
                                } else {
                                    val left = (5L - res.attempts).coerceAtLeast(0L)
                                    "Wrong old password ($left tries left before temporary block)."
                                }
                                _secretPrompt.emit(SecretUiPrompt.Error(msg))
                            }
                            is SecretPasswordChangeResult.Blocked -> {
                                _secretPrompt.emit(SecretUiPrompt.Error(formatLockoutMessage(res.remainingMs)))
                            }
                            is SecretPasswordChangeResult.Error -> {
                                _secretPrompt.emit(SecretUiPrompt.Error(res.message))
                            }
                        }
                    } finally {
                        _isSending.value = false
                    }
                }
                return
            } else if (command is SecretCommand.Delete) {
                // Rule #12: Never publish delete command to normal chat.
                _draftText.value = ""
                _replyingTo.value = null
                val appCtx = context?.applicationContext ?: return
                viewModelScope.launch {
                    _isSending.value = true
                    try {
                        when (val res = secretRepository.verifyOwnerForDelete(appCtx, chat.id, resolvedPeerTitle, command.pin)) {
                            is SecretDeleteVerifyResult.Verified -> {
                                _secretPrompt.emit(
                                    SecretUiPrompt.ConfirmDelete(res.secretChatId, res.peerTitle, command.pin)
                                )
                            }
                            SecretDeleteVerifyResult.NotOwner -> {
                                _secretPrompt.emit(
                                    SecretUiPrompt.Error("Only the Secret Chat owner can delete Secret Chat.")
                                )
                            }
                            SecretDeleteVerifyResult.NotFound -> {
                                _secretPrompt.emit(
                                    SecretUiPrompt.Error("No Secret Chat found to delete.")
                                )
                            }
                            is SecretDeleteVerifyResult.WrongPassword -> {
                                val now = System.currentTimeMillis()
                                val msg = if (res.blockedUntilMs > now) {
                                    formatLockoutMessage(res.blockedUntilMs - now)
                                } else {
                                    val left = (5L - res.attempts).coerceAtLeast(0L)
                                    "Wrong Secret Password ($left tries left before temporary block)."
                                }
                                _secretPrompt.emit(SecretUiPrompt.Error(msg))
                            }
                            is SecretDeleteVerifyResult.Blocked -> {
                                _secretPrompt.emit(SecretUiPrompt.Error(formatLockoutMessage(res.remainingMs)))
                            }
                            is SecretDeleteVerifyResult.Error -> {
                                _secretPrompt.emit(SecretUiPrompt.Error(res.message))
                            }
                        }
                    } finally {
                        _isSending.value = false
                    }
                }
                return
            }
        }

        val reply = _replyingTo.value
        _draftText.value = ""
        _replyingTo.value = null

        viewModelScope.launch {
            _isSending.value = true
            try {
                sendNormalMessageInternal(chat, profile, text, reply, autoTranslate, targetLang)
            } finally {
                _isTranslating.value = false
                _isSending.value = false
            }
        }
    }

    private suspend fun sendNormalMessageInternal(
        chat: Chat,
        profile: UserProfile,
        text: String,
        reply: ChatMessage?,
        autoTranslate: Boolean,
        targetLang: ChatTranslateLanguage
    ) {
        val finalText = if (autoTranslate) {
            _isTranslating.value = true
            val translated = ChatAiTranslator.translateForChat(text, targetLang)
            _isTranslating.value = false
            translated.getOrElse { error ->
                _draftText.value = text
                _replyingTo.value = reply
                _errors.emit(error.localizedMessage ?: "AI translation failed. Please try again.")
                return
            }
        } else {
            text
        }
        repository.sendMessage(chat, profile, finalText, reply)
            .onFailure { error ->
                _draftText.value = text
                _replyingTo.value = reply
                _errors.emit(error.localizedMessage ?: "Failed to send message")
            }
    }

    private fun formatLockoutMessage(remainingMs: Long): String {
        val secs = ((remainingMs + 999L) / 1000L).coerceAtLeast(1L)
        return if (secs >= 60L) {
            val mins = (secs + 59L) / 60L
            "Too many wrong passwords. Access blocked for ~$mins min."
        } else {
            "Too many wrong passwords. Access blocked for ${secs}s."
        }
    }

    fun confirmDeleteSecretChat(context: Context, pin: String) {
        val appCtx = context.applicationContext
        viewModelScope.launch {
            _isSending.value = true
            try {
                when (val res = secretRepository.deleteEntireSecretChat(appCtx, chatId, pin)) {
                    SecretDeleteResult.Deleted -> {
                        _secretPrompt.emit(
                            SecretUiPrompt.Notice("Secret Chat and all its encrypted messages/files have been permanently deleted.")
                        )
                    }
                    SecretDeleteResult.NotOwner -> {
                        _secretPrompt.emit(
                            SecretUiPrompt.Error("Only the Secret Chat owner can delete Secret Chat.")
                        )
                    }
                    SecretDeleteResult.NotFound -> {
                        _secretPrompt.emit(SecretUiPrompt.Error("Secret Chat was already deleted."))
                    }
                    is SecretDeleteResult.WrongPassword -> {
                        val now = System.currentTimeMillis()
                        val msg = if (res.blockedUntilMs > now) {
                            formatLockoutMessage(res.blockedUntilMs - now)
                        } else {
                            "Wrong Secret Password."
                        }
                        _secretPrompt.emit(SecretUiPrompt.Error(msg))
                    }
                    is SecretDeleteResult.Blocked -> {
                        _secretPrompt.emit(SecretUiPrompt.Error(formatLockoutMessage(res.remainingMs)))
                    }
                    is SecretDeleteResult.Error -> {
                        _secretPrompt.emit(SecretUiPrompt.Error(res.message))
                    }
                }
            } finally {
                _isSending.value = false
            }
        }
    }

    fun translateExistingMessage(
        text: String,
        targetLang: ChatTranslateLanguage,
        onResult: (Result<String>) -> Unit
    ) {
        viewModelScope.launch {
            val result = ChatAiTranslator.translateForChat(text, targetLang)
            onResult(result)
        }
    }

    fun editMessage(messageId: String, newText: String) {
        viewModelScope.launch {
            repository.editMessage(chatId, messageId, newText)
                .onFailure { error ->
                    _errors.emit(error.localizedMessage ?: "Edit failed")
                }
        }
    }

    fun deleteMessage(messageId: String, deletedPlaceholder: String) {
        viewModelScope.launch {
            repository.softDeleteMessage(chatId, messageId, deletedPlaceholder)
                .onFailure { error ->
                    _errors.emit(error.localizedMessage ?: "Failed to delete message")
                }
        }
    }

    fun toggleReaction(message: ChatMessage, emoji: String) {
        viewModelScope.launch {
            repository.toggleReaction(chatId, message, emoji)
                .onFailure { error ->
                    _errors.emit(error.localizedMessage ?: "Failed to add reaction")
                }
        }
    }

    fun toggleStar(message: ChatMessage) {
        viewModelScope.launch {
            repository.toggleStarMessage(chatId, message)
                .onFailure { error ->
                    _errors.emit(error.localizedMessage ?: "Failed to update star")
                }
        }
    }

    fun prepareMediaUri(
        context: Context,
        uri: Uri,
        hint: MediaHint = MediaHint.AUTO,
        quality: com.example.settings.MediaUploadQuality = com.example.settings.AppSettingsStore.settings.value.defaultUploadQuality
    ) {
        viewModelScope.launch {
            _isPreparingMedia.value = true
            MediaAttachmentHelper.prepareFromUri(context.applicationContext, uri, hint, quality)
                .onSuccess { prepared ->
                    _pendingMedia.value = prepared
                }
                .onFailure { error ->
                    _errors.emit(error.localizedMessage ?: "Failed to process media")
                }
            _isPreparingMedia.value = false
        }
    }

    fun switchPendingMediaQuality(
        context: Context,
        quality: com.example.settings.MediaUploadQuality
    ) {
        val current = _pendingMedia.value ?: return
        if (current.messageType != "image" || current.sourceUri.isBlank()) return
        val uri = runCatching { Uri.parse(current.sourceUri) }.getOrNull() ?: return
        prepareMediaUri(context, uri, MediaHint.PHOTO, quality)
    }

    fun clearPendingMedia() {
        if (!_isSending.value) {
            _pendingMedia.value = null
        }
    }

    fun sendPendingMedia(
        caption: String,
        autoTranslate: Boolean = false,
        targetLang: ChatTranslateLanguage = ChatTranslateLanguage.EN,
        context: Context? = null
    ) {
        val media = _pendingMedia.value ?: return
        if (_isSending.value) return
        if (media.isVideoTooLarge) {
            viewModelScope.launch {
                _errors.emit("File exceeds the 25 MB cloud transfer limit")
            }
            return
        }
        val chat = (chatState.value as? UiState.Success)?.data
        val profile = (profileState.value as? UiState.Success)?.data
            ?: UserProfile(userId = currentUserId, displayName = "Me")
        val reply = _replyingTo.value

        viewModelScope.launch {
            _isSending.value = true
            val finalCaption = if (autoTranslate && caption.trim().isNotBlank()) {
                _isTranslating.value = true
                val translated = ChatAiTranslator.translateForChat(caption.trim(), targetLang)
                _isTranslating.value = false
                translated.getOrElse { error ->
                    _errors.emit(error.localizedMessage ?: "AI translation failed. Please try again.")
                    _isSending.value = false
                    return@launch
                }
            } else {
                caption
            }
            _uploadProgressPercent.value = if (media.requiresChunkUpload) 5 else 0
            val result = if (media.requiresChunkUpload) {
                repository.sendChunkedMediaMessage(
                    chatId = chatId,
                    chatSnapshot = chat,
                    senderProfile = profile,
                    media = media,
                    rawCaption = finalCaption,
                    replyTo = reply,
                    context = context?.applicationContext,
                    onProgress = { pct -> _uploadProgressPercent.value = pct }
                )
            } else {
                repository.sendMediaMessageByChatId(chatId, chat, profile, media, finalCaption, reply)
            }
            result
                .onSuccess {
                    _pendingMedia.value = null
                    _replyingTo.value = null
                }
                .onFailure { error ->
                    // Keep pending media on chunked failure so user can tap Send to resume/retry!
                    if (!media.requiresChunkUpload) {
                        _pendingMedia.value = null
                    }
                    _errors.emit(error.localizedMessage ?: "Failed to send media. Tap Send to retry.")
                }
            _uploadProgressPercent.value = 0
            _isTranslating.value = false
            _isSending.value = false
        }
    }

    fun sendVoiceMedia(voiceMedia: PreparedMedia) {
        if (_isSending.value) return
        val chat = (chatState.value as? UiState.Success)?.data
        val profile = (profileState.value as? UiState.Success)?.data
            ?: UserProfile(userId = currentUserId, displayName = "Me")
        val reply = _replyingTo.value
        viewModelScope.launch {
            _isSending.value = true
            repository.sendMediaMessageByChatId(chatId, chat, profile, voiceMedia, "", reply)
                .onSuccess { _replyingTo.value = null }
                .onFailure { error ->
                    _errors.emit(error.localizedMessage ?: "Failed to send voice message")
                }
            _isSending.value = false
        }
    }

    suspend fun loadVideoChunks(
        context: Context,
        message: ChatMessage,
        onProgress: (Int) -> Unit
    ): Uri? {
        val fetched = repository.fetchVideoChunks(
            chatId = message.chatId.ifBlank { chatId },
            messageId = message.id,
            chunkCount = message.videoChunkCount,
            onProgress = onProgress
        ).getOrElse { return null }
        val file = MediaAttachmentHelper.reassembleChunksToFile(
            context = context.applicationContext,
            messageId = message.id,
            orderedBase64Chunks = fetched,
            fileName = message.fileName,
            mimeType = message.mediaMimeType,
            expectedSha256 = message.mediaChecksumSha256
        )
        return file?.let { Uri.fromFile(it) }
    }

    fun sendPoll(question: String, options: List<String>) {
        val chat = (chatState.value as? UiState.Success)?.data ?: return
        val profile = (profileState.value as? UiState.Success)?.data
            ?: UserProfile(userId = currentUserId, displayName = "Me")
        viewModelScope.launch {
            repository.sendPollMessage(chat, profile, question, options)
                .onFailure { error ->
                    _errors.emit(error.localizedMessage ?: "Failed to send poll")
                }
        }
    }

    fun voteOnPoll(message: ChatMessage, optionIndex: Int) {
        viewModelScope.launch {
            repository.voteOnPoll(chatId, message, optionIndex)
                .onFailure { error ->
                    _errors.emit(error.localizedMessage ?: "Failed to vote")
                }
        }
    }

    fun forwardMessage(targetChat: Chat, sourceMessage: ChatMessage, onDone: () -> Unit) {
        val profile = (profileState.value as? UiState.Success)?.data
            ?: UserProfile(userId = currentUserId, displayName = "Me")
        viewModelScope.launch {
            repository.forwardMessage(targetChat, profile, sourceMessage)
                .onSuccess { onDone() }
                .onFailure { error ->
                    _errors.emit(error.localizedMessage ?: "Failed to forward message")
                }
        }
    }

    fun updateDisappearingHours(hours: Int) {
        viewModelScope.launch {
            repository.updateDisappearingHours(chatId, hours)
                .onFailure { error ->
                    _errors.emit(error.localizedMessage ?: "Failed to update settings")
                }
        }
    }

    fun togglePinChat(chat: Chat) {
        viewModelScope.launch {
            repository.togglePinChat(chat)
                .onFailure { error ->
                    _errors.emit(error.localizedMessage ?: "Failed to update pin")
                }
        }
    }

    fun updateSharedWallpaper(themeId: String, wallpaperBase64: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repository.updateChatWallpaper(chatId, themeId, wallpaperBase64)
                .onSuccess { onSuccess() }
                .onFailure { error ->
                    _errors.emit(error.localizedMessage ?: "Failed to update wallpaper")
                }
        }
    }

    fun startCall(callKind: CallKind) {
        val chat = (chatState.value as? UiState.Success)?.data ?: return
        val profile = (profileState.value as? UiState.Success)?.data
            ?: UserProfile(userId = currentUserId, displayName = "Me")
        viewModelScope.launch {
            repository.startCall(chat, profile, callKind)
                .onSuccess { callId ->
                    _callStarted.emit(callId)
                }
                .onFailure { error ->
                    _errors.emit(error.localizedMessage ?: "Failed to start call")
                }
        }
    }

    private val inFlightReadIds = mutableSetOf<String>()

    private fun markUnreadMessages(messages: List<ChatMessage>) {
        if (!com.example.settings.AppSettingsStore.settings.value.readReceiptsEnabled) return
        val unread = messages.filter { msg ->
            !msg.deleted &&
                msg.messageType != "system" &&
                msg.senderId.isNotBlank() &&
                msg.senderId != currentUserId &&
                currentUserId !in msg.readByUids &&
                msg.id !in inFlightReadIds
        }
        if (unread.isEmpty()) return
        val ids = unread.map { it.id }
        inFlightReadIds.addAll(ids)
        viewModelScope.launch {
            try {
                repository.markMessagesAsRead(chatId, unread)
            } finally {
                inFlightReadIds.removeAll(ids.toSet())
            }
        }
    }

    private companion object {
        const val TAG = "ChatVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
