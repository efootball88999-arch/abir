package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BartaInstantCache
import com.example.data.BartaRepository
import com.example.model.CallKind
import com.example.model.CallSession
import com.example.model.CallStatus
import com.example.model.Chat
import com.example.model.ChatKind
import com.example.model.Contact
import com.example.model.UiState
import com.example.model.UserProfile
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class ChatFilter {
    ALL,
    PINNED,
    GROUPS,
    ARCHIVED
}

sealed interface MainEvent {
    data class OpenChat(val chatId: String) : MainEvent
    data class OpenCall(val callId: String) : MainEvent
    data class ShowMessage(val text: String) : MainEvent
}

class MainViewModel(
    private val repository: BartaRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _chatFilter = MutableStateFlow(ChatFilter.ALL)
    val chatFilter: StateFlow<ChatFilter> = _chatFilter.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _events = MutableSharedFlow<MainEvent>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    private val initialProfile: UserProfile? = BartaInstantCache.getProfile(currentUserId)
    private val initialChats: List<Chat>? = BartaInstantCache.getChats(currentUserId)
    private val initialContacts: List<Contact>? = BartaInstantCache.getContacts(currentUserId)
    private val initialCalls: List<CallSession>? = BartaInstantCache.getCalls(currentUserId)

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeMyProfile(currentUserId)
        .onEach { BartaInstantCache.putProfile(currentUserId, it) }
        .toUiStateFlow(
            fallbackMessage = "Failed to load profile",
            initialData = UiState.Success(initialProfile)
        )

    val allChatsState: StateFlow<UiState<List<Chat>>> = repository.observeChats(currentUserId)
        .onEach { BartaInstantCache.putChats(currentUserId, it) }
        .toUiStateFlow(
            fallbackMessage = "Failed to load chats",
            initialData = UiState.Success(initialChats.orEmpty())
        )

    private val _starredMessages = MutableStateFlow<List<com.example.model.ChatMessage>>(emptyList())
    val starredMessages: StateFlow<List<com.example.model.ChatMessage>> = _starredMessages.asStateFlow()

    val filteredChatsState: StateFlow<UiState<List<Chat>>> = combine(
        allChatsState,
        _searchQuery,
        _chatFilter
    ) { state, query, filter ->
        when (state) {
            is UiState.Loading -> UiState.Loading
            is UiState.Error -> state
            is UiState.Success -> {
                val q = query.trim().lowercase()
                val filtered = state.data.filter { chat ->
                    val archived = chat.isArchivedBy(currentUserId)
                    val filterMatches = when (filter) {
                        ChatFilter.ALL -> !archived
                        ChatFilter.PINNED -> !archived && chat.isPinnedBy(currentUserId)
                        ChatFilter.GROUPS -> !archived && chat.kind() == ChatKind.GROUP
                        ChatFilter.ARCHIVED -> archived
                    }
                    val queryMatches = q.isBlank() ||
                        chat.displayTitle(currentUserId, "Personal Notes (You)").lowercase().contains(q) ||
                        chat.lastMessageText.lowercase().contains(q)
                    filterMatches && queryMatches
                }
                UiState.Success(filtered)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UiState.Success(initialChats.orEmpty())
    )

    val contactsState: StateFlow<UiState<List<Contact>>> = repository.observeContacts(currentUserId)
        .onEach { BartaInstantCache.putContacts(currentUserId, it) }
        .toUiStateFlow(
            fallbackMessage = "Failed to load contacts",
            initialData = UiState.Success(initialContacts.orEmpty())
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val peerHandlesByUid: StateFlow<Map<String, com.example.model.UserHandle>> = contactsState
        .map { state ->
            (state as? UiState.Success)?.data
                ?.mapNotNull { c ->
                    val h = c.contactHandle.trim().lowercase()
                    if (h.length >= 3) c.contactUid to h else null
                }
                ?.distinctBy { it.first }
                ?.take(15)
                ?.sortedBy { it.first }
                .orEmpty()
        }
        .distinctUntilChanged()
        .flatMapLatest { pairs ->
            if (pairs.isEmpty()) {
                flowOf(emptyMap())
            } else {
                val flows = pairs.map { (uid, handle) ->
                    repository.observeHandlePresence(handle).map { userHandle -> uid to userHandle }
                }
                combine(flows) { entries ->
                    buildMap {
                        for ((uid, userHandle) in entries) {
                            if (userHandle != null) put(uid, userHandle)
                        }
                    }
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyMap()
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val unreadCountsByChatId: StateFlow<Map<String, Int>> = allChatsState
        .map { state ->
            (state as? UiState.Success)?.data
                ?.filter { it.lastMessageSenderId.isNotBlank() && it.lastMessageSenderId != currentUserId }
                ?.map { it.id }
                ?.distinct()
                ?.take(8)
                ?.sorted()
                .orEmpty()
        }
        .distinctUntilChanged()
        .flatMapLatest { chatIds ->
            if (chatIds.isEmpty()) {
                flowOf(emptyMap())
            } else {
                val flows = chatIds.map { chatId ->
                    repository.observeUnreadMessageCount(chatId, currentUserId)
                        .map { count -> chatId to count }
                }
                combine(flows) { entries ->
                    buildMap {
                        for ((chatId, count) in entries) {
                            if (count > 0) put(chatId, count)
                        }
                    }
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyMap()
        )

    val callsState: StateFlow<UiState<List<CallSession>>> = repository.observeCalls(currentUserId)
        .onEach { BartaInstantCache.putCalls(currentUserId, it) }
        .toUiStateFlow(
            fallbackMessage = "Failed to load calls",
            initialData = UiState.Success(initialCalls.orEmpty())
        )

    val incomingCall: StateFlow<CallSession?> = callsState
        .map { state ->
            (state as? UiState.Success)?.data?.firstOrNull { call ->
                call.isIncomingFor(currentUserId)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    fun ensureInitialized(
        user: FirebaseUser,
        selfTitle: String,
        selfWelcomeMessage: String
    ) {
        viewModelScope.launch {
            repository.ensureUserInitialized(user, selfTitle, selfWelcomeMessage)
                .onFailure { error ->
                    _events.emit(MainEvent.ShowMessage(error.localizedMessage ?: "Profile setup failed"))
                }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateChatFilter(filter: ChatFilter) {
        _chatFilter.value = filter
    }

    fun startChatByHandle(rawHandle: String, selfTitle: String) {
        val profile = (profileState.value as? UiState.Success)?.data ?: UserProfile(userId = currentUserId)
        viewModelScope.launch {
            _isBusy.value = true
            repository.startDirectChatByHandle(profile, rawHandle, selfTitle)
                .onSuccess { chatId ->
                    _events.emit(MainEvent.OpenChat(chatId))
                }
                .onFailure { error ->
                    _events.emit(MainEvent.ShowMessage(error.localizedMessage ?: "User not found"))
                }
            _isBusy.value = false
        }
    }

    fun startChatWithContact(contact: Contact, selfTitle: String) {
        val profile = (profileState.value as? UiState.Success)?.data ?: UserProfile(userId = currentUserId)
        val targetHandle = com.example.model.UserHandle(
            id = contact.contactHandle,
            userId = contact.contactUid,
            handle = contact.contactHandle,
            displayName = contact.displayName,
            about = contact.about,
            avatarColorHex = contact.avatarColorHex
        )
        viewModelScope.launch {
            _isBusy.value = true
            repository.startDirectChatWithUser(profile, targetHandle, selfTitle)
                .onSuccess { chatId ->
                    _events.emit(MainEvent.OpenChat(chatId))
                }
                .onFailure { error ->
                    _events.emit(MainEvent.ShowMessage(error.localizedMessage ?: "Failed to start chat"))
                }
            _isBusy.value = false
        }
    }

    fun createGroupChat(title: String, selectedContacts: List<Contact>) {
        val profile = (profileState.value as? UiState.Success)?.data ?: UserProfile(userId = currentUserId)
        viewModelScope.launch {
            _isBusy.value = true
            repository.createGroupChat(profile, title, selectedContacts)
                .onSuccess { chatId ->
                    _events.emit(MainEvent.OpenChat(chatId))
                }
                .onFailure { error ->
                    _events.emit(MainEvent.ShowMessage(error.localizedMessage ?: "Failed to create group"))
                }
            _isBusy.value = false
        }
    }

    fun togglePinChat(chat: Chat) {
        viewModelScope.launch {
            repository.togglePinChat(chat)
                .onFailure { error ->
                    _events.emit(MainEvent.ShowMessage(error.localizedMessage ?: "Failed to update pin"))
                }
        }
    }

    fun deleteChat(chatId: String) {
        viewModelScope.launch {
            repository.deleteChat(chatId)
                .onFailure { error ->
                    _events.emit(MainEvent.ShowMessage(error.localizedMessage ?: "Failed to delete chat"))
                }
        }
    }

    fun addContact(rawHandle: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.addContactByHandle(rawHandle)
                .onSuccess { contact ->
                    _events.emit(MainEvent.ShowMessage("${contact.displayName} added to contacts"))
                }
                .onFailure { error ->
                    _events.emit(MainEvent.ShowMessage(error.localizedMessage ?: "Failed to add contact"))
                }
            _isBusy.value = false
        }
    }

    fun toggleFavoriteContact(contact: Contact) {
        viewModelScope.launch {
            repository.toggleFavoriteContact(contact)
                .onFailure { error ->
                    _events.emit(MainEvent.ShowMessage(error.localizedMessage ?: "Update failed"))
                }
        }
    }

    fun deleteContact(contactId: String) {
        viewModelScope.launch {
            repository.deleteContact(contactId)
                .onFailure { error ->
                    _events.emit(MainEvent.ShowMessage(error.localizedMessage ?: "Failed to delete"))
                }
        }
    }

    fun updateProfile(
        name: String,
        about: String,
        successMsg: String,
        avatarColorHex: String? = null,
        photoBase64: String? = null,
        coverPhotoBase64: String? = null
    ) {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateProfile(
                currentProfile = profile,
                newName = name,
                newAbout = about,
                newAvatarColorHex = avatarColorHex,
                newPhotoBase64 = photoBase64,
                newCoverPhotoBase64 = coverPhotoBase64
            )
                .onSuccess {
                    _events.emit(MainEvent.ShowMessage(successMsg))
                }
                .onFailure { error ->
                    _events.emit(MainEvent.ShowMessage(error.localizedMessage ?: "Update failed"))
                }
            _isBusy.value = false
        }
    }

    fun updatePresence() {
        val handle = (profileState.value as? UiState.Success)?.data?.handle.orEmpty()
        if (handle.isBlank()) return
        viewModelScope.launch {
            repository.updatePresence(handle)
        }
    }

    fun refreshAll(onComplete: () -> Unit = {}) {
        if (_isRefreshing.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                val handle = (profileState.value as? UiState.Success)?.data?.handle.orEmpty()
                if (handle.isNotBlank()) {
                    runCatching { repository.updatePresence(handle) }
                }
                repository.refreshHomeDataFromServer(currentUserId)
                    .onFailure { err ->
                        _events.emit(MainEvent.ShowMessage(err.localizedMessage ?: "Refresh failed"))
                    }
                delay(420L)
            } finally {
                _isRefreshing.value = false
                onComplete()
            }
        }
    }

    fun loadStarredMessages() {
        val chatIds = (allChatsState.value as? UiState.Success)?.data?.map { it.id }.orEmpty()
        viewModelScope.launch {
            repository.fetchStarredMessages(chatIds)
                .onSuccess { _starredMessages.value = it }
        }
    }

    fun startCallByChatId(chatId: String, callKind: CallKind) {
        val profile = (profileState.value as? UiState.Success)?.data ?: UserProfile(userId = currentUserId)
        viewModelScope.launch {
            _isBusy.value = true
            repository.startCallByChatId(chatId, profile, callKind)
                .onSuccess { callId ->
                    _events.emit(MainEvent.OpenCall(callId))
                }
                .onFailure { error ->
                    _events.emit(MainEvent.ShowMessage(error.localizedMessage ?: "Failed to start call"))
                }
            _isBusy.value = false
        }
    }

    fun acceptIncomingCall(call: CallSession) {
        viewModelScope.launch {
            repository.updateCallState(callId = call.id, status = CallStatus.CONNECTED.raw)
                .onSuccess {
                    _events.emit(MainEvent.OpenCall(call.id))
                }
                .onFailure { error ->
                    _events.emit(MainEvent.ShowMessage(error.localizedMessage ?: "Failed to accept call"))
                }
        }
    }

    fun declineIncomingCall(call: CallSession) {
        val profile = (profileState.value as? UiState.Success)?.data ?: UserProfile(userId = currentUserId)
        viewModelScope.launch {
            repository.updateCallState(
                callId = call.id,
                status = CallStatus.DECLINED.raw,
                durationSeconds = 0
            )
            repository.logCallMessage(call, profile, 0, CallStatus.DECLINED.raw)
        }
    }

    private fun <T> Flow<T>.toUiStateFlow(
        fallbackMessage: String,
        initialData: UiState<T> = UiState.Loading
    ): StateFlow<UiState<T>> {
        var hasValue = initialData is UiState.Success
        return map<T, UiState<T>> {
            hasValue = true
            UiState.Success(it)
        }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, fallbackMessage, rootError)
                if (!hasValue) {
                    emit(UiState.Error(rootError.localizedMessage ?: fallbackMessage))
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = initialData
            )
    }

    private companion object {
        const val TAG = "MainVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
