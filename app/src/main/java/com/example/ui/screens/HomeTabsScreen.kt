package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.auth.signOutUser
import com.example.model.CallKind
import com.example.model.CallSession
import com.example.model.CallStatus
import com.example.model.Chat
import com.example.model.ChatKind
import com.example.model.Contact
import com.example.model.StatusUpdate
import com.example.model.UiState
import com.example.model.UserHandle
import com.example.model.UserProfile
import com.example.settings.ChatAlertAnimationStore
import com.example.settings.ChatCardAnimationMode
import com.example.ui.components.AddContactDialog
import com.example.ui.components.BartaAvatar
import com.example.ui.components.CreateGroupBottomSheet
import com.example.ui.components.CreateStatusDialog
import com.example.ui.components.NewChatBottomSheet
import com.example.ui.components.LiquidGlass
import com.example.ui.components.PipBlue
import com.example.ui.components.PipChatBackdrop
import com.example.ui.components.PipChatLogoMark
import com.example.ui.components.PipCreateStoryCard
import com.example.ui.components.PipFloatingBottomBar
import com.example.ui.components.PipFloatingChatCard
import com.example.ui.components.PipGlowingChatFab
import com.example.ui.components.PipHeaderCircleButton
import com.example.ui.components.PipInk
import com.example.ui.components.PipMuted
import com.example.ui.components.PipSearchPill
import com.example.ui.components.PipStoryAvatarItem
import com.example.ui.components.iridescentGlassBrush
import com.example.ui.components.liquidGlassSurface
import com.example.status.StatusItem
import com.example.status.StatusMediaType
import com.example.status.StatusRepository
import com.example.status.StatusSettingsStore
import com.example.ui.components.LiquidGlassDialog
import com.example.ui.components.StarredMessagesDialog
import com.example.ui.components.StatusViewerDialog
import com.example.ui.components.formatTimestampClock
import com.example.ui.theme.LocalBartaColors
import com.example.viewmodel.ChatFilter
import com.example.viewmodel.MainEvent
import com.example.viewmodel.MainViewModel
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.TextFields
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeTabsScreen(
    currentUserId: String,
    viewModel: MainViewModel,
    onOpenChat: (String) -> Unit,
    onOpenCall: (String) -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenChatAppearance: () -> Unit = {},
    statusRepository: StatusRepository? = null,
    onOpenStatusCreator: (StatusMediaType) -> Unit = {},
    onOpenStatusViewer: (List<StatusItem>, Int) -> Unit = { _, _ -> },
    onOpenStatusSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }
    val bartaColors = LocalBartaColors.current
    val isDark = bartaColors.isDark

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val chatsState by viewModel.filteredChatsState.collectAsStateWithLifecycle()
    val contactsState by viewModel.contactsState.collectAsStateWithLifecycle()
    val statusesState by viewModel.statusesState.collectAsStateWithLifecycle()
    val callsState by viewModel.callsState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val chatFilter by viewModel.chatFilter.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val starredMessages by viewModel.starredMessages.collectAsStateWithLifecycle()
    val peerHandlesByUid by viewModel.peerHandlesByUid.collectAsStateWithLifecycle()
    val unreadCountsByChatId by viewModel.unreadCountsByChatId.collectAsStateWithLifecycle()
    var presenceNowMs by remember { mutableStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            presenceNowMs = System.currentTimeMillis()
        }
    }

    // 0 = Chats, 1 = People, 2 = Stories, 3 = Menu
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showCallsSubScreen by rememberSaveable { mutableStateOf(false) }
    var showNewChatSheet by remember { mutableStateOf(false) }
    var showCreateGroupSheet by remember { mutableStateOf(false) }
    var showAddContactDialog by remember { mutableStateOf(false) }
    var showCreateStatusDialog by remember { mutableStateOf(false) }
    var showStarredSheet by remember { mutableStateOf(false) }
    var viewingStatus by remember { mutableStateOf<StatusUpdate?>(null) }
    var chatContextTarget by remember { mutableStateOf<Chat?>(null) }

    val selfTitle = stringResource(R.string.chat_self_title)
    val handleCopiedText = stringResource(R.string.handle_copied_toast)

    BackHandler(enabled = showCallsSubScreen || selectedTab != 0) {
        if (showCallsSubScreen) {
            showCallsSubScreen = false
        } else {
            selectedTab = 0
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is MainEvent.OpenChat -> {
                    showNewChatSheet = false
                    showCreateGroupSheet = false
                    onOpenChat(event.chatId)
                }
                is MainEvent.OpenCall -> onOpenCall(event.callId)
                is MainEvent.ShowMessage -> {
                    showAddContactDialog = false
                    showCreateStatusDialog = false
                    snackbarHostState.showSnackbar(event.text)
                }
            }
        }
    }

    val myProfile = (profileState as? UiState.Success)?.data
    val contactsList = (contactsState as? UiState.Success)?.data.orEmpty()
    val chatsList = (chatsState as? UiState.Success)?.data.orEmpty()
    val statusesList = (statusesState as? UiState.Success)?.data.orEmpty()
    val statusConfig by StatusSettingsStore.config.collectAsStateWithLifecycle()
    val richStatuses by remember(currentUserId, statusRepository) {
        statusRepository?.observeStatuses(currentUserId) ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeRichStatuses = remember(richStatuses) {
        richStatuses.filter { !it.isArchived && !it.isExpired() }
    }

    PipChatBackdrop(isDark = isDark) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = 84.dp)
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .align(Alignment.TopCenter)
                ) {
                    // Header bar styled directly like the airy PipChat mockup
                    PipHomeHeader(
                        title = when {
                            showCallsSubScreen -> "Calls"
                            selectedTab == 1 -> "People"
                            selectedTab == 2 -> "Stories"
                            selectedTab == 3 -> "Menu"
                            else -> "PipVoice"
                        },
                        isBrandHome = selectedTab == 0 && !showCallsSubScreen,
                        showBack = showCallsSubScreen,
                        isDark = isDark,
                        onBack = { showCallsSubScreen = false },
                        onCameraClick = {
                            if (statusRepository != null) onOpenStatusCreator(StatusMediaType.PHOTO)
                            else showCreateStatusDialog = true
                        },
                        onComposeClick = {
                            if (selectedTab == 1) showAddContactDialog = true
                            else showNewChatSheet = true
                        },
                        onMenuClick = {
                            showCallsSubScreen = false
                            selectedTab = 3
                        }
                    )

                    Box(modifier = Modifier.weight(1f)) {
                        when {
                            showCallsSubScreen -> CallsTabContent(
                                currentUserId = currentUserId,
                                callsState = callsState,
                                isDark = isDark,
                                onRedial = { call, kind ->
                                    viewModel.startCallByChatId(call.chatId, kind)
                                }
                            )
                            selectedTab == 0 -> ChatsTabContent(
                                currentUserId = currentUserId,
                                chatsState = chatsState,
                                contacts = contactsList,
                                statuses = statusesList,
                                peerHandlesByUid = peerHandlesByUid,
                                unreadCountsByChatId = unreadCountsByChatId,
                                nowMillis = presenceNowMs,
                                searchQuery = searchQuery,
                                onSearchChange = viewModel::updateSearchQuery,
                                chatFilter = chatFilter,
                                onFilterChange = viewModel::updateChatFilter,
                                isDark = isDark,
                                onCreateStory = {
                                    if (statusRepository != null) onOpenStatusCreator(StatusMediaType.TEXT)
                                    else showCreateStatusDialog = true
                                },
                                onViewStatus = { status ->
                                    val richIdx = activeRichStatuses.indexOfFirst { it.id == status.id }
                                    if (statusRepository != null && richIdx >= 0) {
                                        onOpenStatusViewer(activeRichStatuses, richIdx)
                                    } else {
                                        viewingStatus = status
                                        viewModel.markStatusViewed(status)
                                    }
                                },
                                onContactStoryClick = { contact ->
                                    viewModel.startChatWithContact(contact, selfTitle)
                                },
                                onAiClick = { showNewChatSheet = true },
                                onOpenChat = onOpenChat,
                                onLongPressChat = { chatContextTarget = it }
                            )
                            selectedTab == 1 -> ContactsTabContent(
                                contactsState = contactsState,
                                peerHandlesByUid = peerHandlesByUid,
                                nowMillis = presenceNowMs,
                                isDark = isDark,
                                onContactClick = { contact -> viewModel.startChatWithContact(contact, selfTitle) },
                                onToggleFavorite = viewModel::toggleFavoriteContact,
                                onDeleteContact = viewModel::deleteContact
                            )
                            selectedTab == 2 -> RichUpdatesTabContent(
                                currentUserId = currentUserId,
                                myProfile = myProfile,
                                richStatuses = activeRichStatuses,
                                mutedUserIds = statusConfig.mutedUserIds,
                                isDark = isDark,
                                onCreateWithMode = { mode ->
                                    if (statusRepository != null) onOpenStatusCreator(mode)
                                    else showCreateStatusDialog = true
                                },
                                onOpenStatusSettings = onOpenStatusSettings,
                                onViewStatusList = { list, idx ->
                                    onOpenStatusViewer(list, idx)
                                },
                                onBatchDelete = { ids ->
                                    val repo = statusRepository ?: return@RichUpdatesTabContent
                                    scope.launch {
                                        repo.batchDeleteStatuses(ids).onSuccess { count ->
                                            snackbarHostState.showSnackbar("Deleted $count status(es)")
                                        }
                                    }
                                }
                            )
                            else -> PipMenuHubContent(
                                profile = myProfile,
                                isDark = isDark,
                                onOpenProfile = onOpenProfile,
                                onOpenCalls = { showCallsSubScreen = true },
                                onNewGroup = { showCreateGroupSheet = true },
                                onStarredMessages = {
                                    viewModel.loadStarredMessages()
                                    showStarredSheet = true
                                },
                                onOpenChatAppearance = onOpenChatAppearance,
                                onOpenSettings = onOpenSettings,
                                onSignOut = { signOutUser(credentialManager, scope) }
                            )
                        }
                    }
                }

                // Glowing Floating Action Button matching the screenshot
                if (!showCallsSubScreen && selectedTab != 3) {
                    PipGlowingChatFab(
                        icon = when (selectedTab) {
                            1 -> Icons.Filled.PersonAdd
                            2 -> Icons.Filled.Edit
                            else -> Icons.Rounded.AddComment
                        },
                        contentDescription = when (selectedTab) {
                            1 -> stringResource(R.string.contacts_add_button)
                            2 -> stringResource(R.string.status_create_title)
                            else -> stringResource(R.string.action_new_chat)
                        },
                        onClick = {
                            when (selectedTab) {
                                1 -> showAddContactDialog = true
                                2 -> {
                                    if (statusRepository != null) onOpenStatusCreator(StatusMediaType.TEXT)
                                    else showCreateStatusDialog = true
                                }
                                else -> showNewChatSheet = true
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 12.dp, bottom = 92.dp)
                    )
                }

                // Floating Frosted Pill Bottom Navigation Bar
                PipFloatingBottomBar(
                    selectedTab = if (showCallsSubScreen) 3 else selectedTab,
                    onSelectTab = { index ->
                        showCallsSubScreen = false
                        selectedTab = index
                    },
                    badgeCount = unreadCountsByChatId.values.sum().coerceAtMost(99),
                    isDark = isDark,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .widthIn(max = 560.dp)
                )
            }
        }
    }

    if (showNewChatSheet) {
        NewChatBottomSheet(
            myHandle = myProfile?.handle.orEmpty(),
            isBusy = isBusy,
            contacts = contactsList,
            onDismiss = { showNewChatSheet = false },
            onStartChatByHandle = { handle -> viewModel.startChatByHandle(handle, selfTitle) },
            onSelectContact = { contact -> viewModel.startChatWithContact(contact, selfTitle) },
            onCopiedHandle = {
                scope.launch { snackbarHostState.showSnackbar(handleCopiedText) }
            }
        )
    }

    if (showCreateGroupSheet) {
        CreateGroupBottomSheet(
            contacts = contactsList,
            isBusy = isBusy,
            onDismiss = { showCreateGroupSheet = false },
            onCreateGroup = viewModel::createGroupChat
        )
    }

    if (showAddContactDialog) {
        AddContactDialog(
            isBusy = isBusy,
            onDismiss = { showAddContactDialog = false },
            onConfirm = viewModel::addContact
        )
    }

    if (showCreateStatusDialog) {
        CreateStatusDialog(
            isBusy = isBusy,
            onDismiss = { showCreateStatusDialog = false },
            onPost = viewModel::postStatus
        )
    }

    viewingStatus?.let { status ->
        StatusViewerDialog(
            status = status,
            onDismiss = { viewingStatus = null }
        )
    }

    if (showStarredSheet) {
        StarredMessagesDialog(
            starredMessages = starredMessages,
            onDismiss = { showStarredSheet = false },
            onOpenChat = onOpenChat
        )
    }

    chatContextTarget?.let { targetChat ->
        val pinned = targetChat.isPinnedBy(currentUserId)
        LiquidGlassDialog(
            onDismissRequest = { chatContextTarget = null },
            title = {
                Text(
                    text = targetChat.displayTitle(currentUserId, selfTitle),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    TextButton(
                        onClick = {
                            viewModel.togglePinChat(targetChat)
                            chatContextTarget = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.PushPin, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (pinned) stringResource(R.string.chat_unpin_action)
                            else stringResource(R.string.chat_pin_action)
                        )
                    }
                    if (targetChat.createdBy == currentUserId && targetChat.kind() != ChatKind.SELF) {
                        TextButton(
                            onClick = {
                                viewModel.deleteChat(targetChat.id)
                                chatContextTarget = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.chat_delete_action),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { chatContextTarget = null }) {
                    Text(stringResource(R.string.cancel_button))
                }
            }
        )
    }
}

@Composable
private fun PipHomeHeader(
    title: String,
    isBrandHome: Boolean,
    showBack: Boolean,
    isDark: Boolean,
    onBack: () -> Unit,
    onCameraClick: () -> Unit,
    onComposeClick: () -> Unit,
    onMenuClick: () -> Unit
) {
    val primaryText = if (isDark) Color(0xFFF1F5FF) else PipInk
    val secondaryText = if (isDark) Color(0xFF93A3C2) else PipMuted

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showBack) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = primaryText
                )
            }
        } else if (isBrandHome) {
            PipChatLogoMark(size = 42.dp)
            Spacer(modifier = Modifier.width(10.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            if (isBrandHome) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = primaryText, fontWeight = FontWeight.ExtraBold)) {
                            append("Pip")
                        }
                        withStyle(SpanStyle(color = PipBlue, fontWeight = FontWeight.ExtraBold)) {
                            append("Chat")
                        }
                    },
                    fontSize = 24.sp,
                    letterSpacing = (-0.5).sp,
                    maxLines = 1
                )
                Text(
                    text = "Connect • Chat • Share",
                    color = secondaryText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            } else {
                Text(
                    text = title,
                    color = primaryText,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
            }
        }

        if (!showBack) {
            PipHeaderCircleButton(
                icon = Icons.Outlined.PhotoCamera,
                contentDescription = "Camera",
                isDark = isDark,
                onClick = onCameraClick,
                testTag = "home_camera_button"
            )
            PipHeaderCircleButton(
                icon = Icons.Outlined.Edit,
                contentDescription = "New chat",
                isDark = isDark,
                onClick = onComposeClick,
                testTag = "home_compose_button"
            )
            PipHeaderCircleButton(
                icon = Icons.Rounded.Menu,
                contentDescription = "Menu",
                isDark = isDark,
                onClick = onMenuClick,
                testTag = "home_more_menu_button"
            )
        }
    }
}

@Composable
private fun ChatsTabContent(
    currentUserId: String,
    chatsState: UiState<List<Chat>>,
    contacts: List<Contact>,
    statuses: List<StatusUpdate>,
    peerHandlesByUid: Map<String, UserHandle>,
    unreadCountsByChatId: Map<String, Int>,
    nowMillis: Long,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    chatFilter: ChatFilter,
    onFilterChange: (ChatFilter) -> Unit,
    isDark: Boolean,
    onCreateStory: () -> Unit,
    onViewStatus: (StatusUpdate) -> Unit,
    onContactStoryClick: (Contact) -> Unit,
    onAiClick: () -> Unit,
    onOpenChat: (String) -> Unit,
    onLongPressChat: (Chat) -> Unit
) {
    val alertConfig by ChatAlertAnimationStore.config.collectAsStateWithLifecycle()
    val seenMsgTsByChat = remember(currentUserId) { mutableMapOf<String, Long>() }
    var chatsSeeded by remember(currentUserId) { mutableStateOf(false) }
    val timedAlertExpiryByChat = remember(currentUserId) { mutableStateMapOf<String, Long>() }
    var alertTickMs by remember { mutableStateOf(System.currentTimeMillis()) }

    val loadedChats = (chatsState as? UiState.Success)?.data.orEmpty()
    LaunchedEffect(loadedChats, unreadCountsByChatId, alertConfig.enabled, alertConfig.mode, alertConfig.durationSeconds) {
        if (loadedChats.isEmpty()) return@LaunchedEffect
        val now = System.currentTimeMillis()
        if (!chatsSeeded) {
            loadedChats.forEach { chat ->
                val ts = chat.lastMessageAt?.toDate()?.time ?: chat.updatedAt?.toDate()?.time ?: 0L
                seenMsgTsByChat[chat.id] = ts
                val unread = unreadCountsByChatId[chat.id] ?: 0
                if (unread > 0 && alertConfig.enabled && alertConfig.mode == ChatCardAnimationMode.FIXED_DURATION) {
                    timedAlertExpiryByChat[chat.id] = now + alertConfig.durationSeconds * 1000L
                }
            }
            chatsSeeded = true
            alertTickMs = now
            return@LaunchedEffect
        }
        loadedChats.forEach { chat ->
            val ts = chat.lastMessageAt?.toDate()?.time ?: 0L
            val prev = seenMsgTsByChat[chat.id] ?: 0L
            val isIncoming = chat.lastMessageSenderId.isNotBlank() && chat.lastMessageSenderId != currentUserId
            if (ts > prev) {
                seenMsgTsByChat[chat.id] = ts
                if (isIncoming && alertConfig.enabled && alertConfig.mode == ChatCardAnimationMode.FIXED_DURATION) {
                    timedAlertExpiryByChat[chat.id] = now + alertConfig.durationSeconds * 1000L
                    alertTickMs = now
                }
            }
            val unread = unreadCountsByChatId[chat.id] ?: 0
            if (unread == 0 && ts <= prev) {
                // Keep freshly arrived timed animation running if needed; otherwise clear when read
                if (alertConfig.mode == ChatCardAnimationMode.UNTIL_SEEN) {
                    timedAlertExpiryByChat.remove(chat.id)
                }
            }
        }
    }

    // Wake up once per second only while at least one fixed-duration alert is active
    val hasActiveTimedAlert = timedAlertExpiryByChat.values.any { it > alertTickMs }
    LaunchedEffect(hasActiveTimedAlert, timedAlertExpiryByChat.size) {
        if (!hasActiveTimedAlert) return@LaunchedEffect
        while (true) {
            delay(500L)
            val now = System.currentTimeMillis()
            alertTickMs = now
            val expired = timedAlertExpiryByChat.entries.filter { it.value <= now }.map { it.key }
            expired.forEach { timedAlertExpiryByChat.remove(it) }
            if (timedAlertExpiryByChat.isEmpty()) break
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 2.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        // Frosted Pill Search Bar
        item(key = "search_bar") {
            PipSearchPill(
                query = searchQuery,
                onQueryChange = onSearchChange,
                isDark = isDark,
                onAiClick = onAiClick,
                modifier = Modifier.padding(horizontal = 14.dp)
            )
        }

        // Stories Strip (Create Story card + active stories + online contacts)
        item(key = "stories_strip") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                item(key = "create_story") {
                    PipCreateStoryCard(isDark = isDark, onClick = onCreateStory)
                }

                // Active Statuses first
                items(statuses.take(8), key = { "st_${it.id}" }) { status ->
                    val handle = peerHandlesByUid[status.authorId]
                    PipStoryAvatarItem(
                        name = status.authorName,
                        colorHex = status.authorAvatarColor,
                        photoBase64 = handle?.photoBase64.orEmpty(),
                        isOnline = handle?.isOnlineNow(nowMillis) == true,
                        isViewed = currentUserId in status.viewedByUids,
                        isDark = isDark,
                        onClick = { onViewStatus(status) }
                    )
                }

                // Contacts / peers without an active status fill the story bar naturally
                val statusAuthors = statuses.map { it.authorId }.toSet()
                val storyContacts = contacts.filter { it.contactUid !in statusAuthors }.take(10)
                items(storyContacts, key = { "ct_${it.id}" }) { contact ->
                    val handle = peerHandlesByUid[contact.contactUid]
                    PipStoryAvatarItem(
                        name = contact.displayName,
                        colorHex = contact.avatarColorHex,
                        photoBase64 = handle?.photoBase64.orEmpty(),
                        isOnline = handle?.isOnlineNow(nowMillis) == true,
                        isViewed = false,
                        isDark = isDark,
                        onClick = { onContactStoryClick(contact) }
                    )
                }
            }
        }

        // Subtle icy filter pills (All / Pinned / Groups)
        item(key = "filter_pills") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val filters = listOf(
                    ChatFilter.ALL to "All",
                    ChatFilter.PINNED to "Pinned",
                    ChatFilter.GROUPS to "Groups"
                )
                items(filters, key = { it.first.name }) { (filter, label) ->
                    val selected = chatFilter == filter
                    Surface(
                        onClick = { onFilterChange(filter) },
                        shape = LiquidGlass.PillShape,
                        color = Color.Transparent,
                        modifier = Modifier
                            .height(36.dp)
                            .liquidGlassSurface(
                                shape = LiquidGlass.PillShape,
                                isDark = isDark,
                                tintBrush = if (selected) {
                                    androidx.compose.ui.graphics.Brush.verticalGradient(
                                        listOf(LiquidGlass.VioletSoft, LiquidGlass.Violet)
                                    )
                                } else null,
                                borderWidth = 1.2.dp,
                                shadowElevation = if (selected) 6.dp else 3.dp,
                                causticColor = if (selected) LiquidGlass.Violet else Color(0xFF758099),
                                iridescentBorder = selected
                            )
                            .testTag("filter_chip_${filter.name.lowercase()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        ) {
                            Text(
                                text = label,
                                color = when {
                                    selected -> Color.White
                                    isDark -> LiquidGlass.DarkInk
                                    else -> PipInk
                                },
                                fontSize = 12.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        when (chatsState) {
            is UiState.Loading -> item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = PipBlue)
                }
            }
            is UiState.Error -> item {
                Text(
                    text = chatsState.message,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp)
                )
            }
            is UiState.Success -> {
                if (chatsState.data.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 32.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_empty_chats),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(160.dp)
                                    .clip(RoundedCornerShape(24.dp))
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = stringResource(R.string.empty_chats_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.empty_chats_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    itemsIndexed(chatsState.data, key = { _, chat -> chat.id }) { index, chat ->
                        val peerUid = chat.peerUidFor(currentUserId)
                        val peerHandle = peerUid?.let { peerHandlesByUid[it] }
                        val selfTitle = stringResource(R.string.chat_self_title)
                        val title = chat.displayTitle(currentUserId, selfTitle)
                        val colorHex = chat.displayColorHex(currentUserId)
                        val timeLabel = formatTimestampClock(chat.lastMessageAt ?: chat.updatedAt ?: chat.createdAt)
                        val rawPreview = chat.lastMessageText.ifBlank { stringResource(R.string.chat_no_messages_yet) }
                        val isPeerTyping = chat.isPeerTyping(currentUserId)
                        val isSentByMe = chat.lastMessageSenderId == currentUserId && chat.lastMessageText.isNotBlank()
                        val preview = when {
                            isPeerTyping -> stringResource(R.string.chat_typing_status, chat.typingName.ifBlank { title })
                            isSentByMe -> "You: $rawPreview"
                            chat.kind() == ChatKind.GROUP && chat.lastMessageSenderName.isNotBlank() && chat.lastMessageType == "text" ->
                                "${chat.lastMessageSenderName}: $rawPreview"
                            else -> rawPreview
                        }
                        val isHighlighted = index == 0 && searchQuery.isBlank()
                        val unreadCount = unreadCountsByChatId[chat.id] ?: 0
                        val timedActive = (timedAlertExpiryByChat[chat.id] ?: 0L) > alertTickMs
                        val shouldAnimateCard = alertConfig.enabled && when (alertConfig.mode) {
                            ChatCardAnimationMode.UNTIL_SEEN -> unreadCount > 0 || timedActive
                            ChatCardAnimationMode.FIXED_DURATION -> timedActive
                        }

                        PipFloatingChatCard(
                            title = title,
                            preview = preview,
                            timeLabel = timeLabel,
                            avatarColorHex = colorHex,
                            avatarPhotoBase64 = peerHandle?.photoBase64.orEmpty(),
                            chatKind = chat.kind(),
                            isOnline = peerHandle?.isOnlineNow(nowMillis) == true,
                            isHighlighted = isHighlighted,
                            isPinned = chat.isPinnedBy(currentUserId),
                            isTyping = isPeerTyping,
                            isSentByMe = isSentByMe,
                            unreadCount = unreadCount,
                            isAlertAnimating = shouldAnimateCard,
                            alertConfig = alertConfig,
                            isDark = isDark,
                            onClick = {
                                timedAlertExpiryByChat.remove(chat.id)
                                onOpenChat(chat.id)
                            },
                            onLongClick = { onLongPressChat(chat) },
                            testTag = "chat_row_${chat.id}"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PipMenuHubContent(
    profile: UserProfile?,
    isDark: Boolean,
    onOpenProfile: () -> Unit,
    onOpenCalls: () -> Unit,
    onNewGroup: () -> Unit,
    onStarredMessages: () -> Unit,
    onOpenChatAppearance: () -> Unit,
    onOpenSettings: () -> Unit,
    onSignOut: () -> Unit
) {
    val textColor = if (isDark) LiquidGlass.DarkInk else PipInk
    val subColor = if (isDark) LiquidGlass.DarkMuted else PipMuted

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Surface(
                onClick = onOpenProfile,
                shape = LiquidGlass.CardShape,
                color = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassSurface(
                        shape = LiquidGlass.CardShape,
                        isDark = isDark,
                        tintBrush = iridescentGlassBrush(isDark),
                        borderWidth = 1.4.dp,
                        shadowElevation = 10.dp,
                        causticColor = LiquidGlass.Violet,
                        iridescentBorder = true
                    )
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BartaAvatar(
                        name = profile?.displayName.orEmpty().ifBlank { "PipChat" },
                        colorHex = profile?.avatarColorHex.orEmpty().ifBlank { "#0A66FF" },
                        photoBase64 = profile?.photoBase64.orEmpty(),
                        isOnline = true,
                        size = 54.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profile?.displayName.orEmpty().ifBlank { "My Profile" },
                            color = textColor,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Text(
                            text = if (!profile?.handle.isNullOrBlank()) "@${profile?.handle}" else "Tap to edit profile",
                            color = subColor,
                            fontSize = 13.sp
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = subColor
                    )
                }
            }
        }

        item {
            PipMenuRowCard(Icons.Filled.Call, "Calls History", "Audio & video call logs", isDark, onOpenCalls, "nav_tab_calls")
        }
        item {
            PipMenuRowCard(Icons.Filled.GroupAdd, "New Group", "Start a group conversation", isDark, onNewGroup, "menu_new_group")
        }
        item {
            PipMenuRowCard(Icons.Filled.Star, "Starred Messages", "Quick access to saved messages", isDark, onStarredMessages, "menu_starred")
        }
        item {
            PipMenuRowCard(Icons.Filled.Palette, "Chat Appearance & Themes", "10 bubble styles, avatars & colors", isDark, onOpenChatAppearance, "menu_chat_appearance")
        }
        item {
            PipMenuRowCard(Icons.Filled.Settings, "Settings", "Language, AI translate, notifications & about", isDark, onOpenSettings, "menu_settings")
        }
        item {
            PipMenuRowCard(Icons.Filled.Person, "Edit Profile", "Update name, photo & bio", isDark, onOpenProfile, "menu_profile")
        }
        item {
            PipMenuRowCard(
                icon = Icons.AutoMirrored.Filled.Logout,
                title = "Sign Out",
                subtitle = profile?.email.orEmpty(),
                isDark = isDark,
                onClick = onSignOut,
                testTag = "menu_sign_out",
                iconTint = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun PipMenuRowCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isDark: Boolean,
    onClick: () -> Unit,
    testTag: String,
    iconTint: Color = PipBlue
) {
    val textColor = if (isDark) LiquidGlass.DarkInk else PipInk
    val subColor = if (isDark) LiquidGlass.DarkMuted else PipMuted

    Surface(
        onClick = onClick,
        shape = LiquidGlass.CardShape,
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = LiquidGlass.CardShape,
                isDark = isDark,
                shadowElevation = 6.dp
            )
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(iconTint.copy(alpha = if (isDark) 0.2f else 0.11f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(21.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = if (iconTint == MaterialTheme.colorScheme.error) iconTint else textColor,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
                if (subtitle.isNotBlank()) {
                    Text(text = subtitle, color = subColor, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = subColor
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RichUpdatesTabContent(
    currentUserId: String,
    myProfile: UserProfile?,
    richStatuses: List<StatusItem>,
    mutedUserIds: Set<String>,
    isDark: Boolean,
    onCreateWithMode: (StatusMediaType) -> Unit,
    onOpenStatusSettings: () -> Unit,
    onViewStatusList: (List<StatusItem>, Int) -> Unit,
    onBatchDelete: (Set<String>) -> Unit
) {
    val myStatuses = remember(richStatuses, currentUserId) {
        richStatuses.filter { it.authorId == currentUserId }
    }
    val otherStatuses = remember(richStatuses, currentUserId) {
        richStatuses.filter { it.authorId != currentUserId }
    }
    val mutedStatuses = remember(otherStatuses, mutedUserIds) {
        otherStatuses.filter { it.authorId in mutedUserIds }
    }
    val unmutedStatuses = remember(otherStatuses, mutedUserIds) {
        otherStatuses.filter { it.authorId !in mutedUserIds }
    }
    val recentStatuses = remember(unmutedStatuses, currentUserId) {
        unmutedStatuses.filter { currentUserId !in it.viewedByUids }
    }
    val viewedStatuses = remember(unmutedStatuses, currentUserId) {
        unmutedStatuses.filter { currentUserId in it.viewedByUids }
    }

    var selectedForDelete by remember { mutableStateOf(setOf<String>()) }
    val multiSelectMode = selectedForDelete.isNotEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        if (multiSelectMode) {
            item {
                Surface(
                    shape = LiquidGlass.CardShape,
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassSurface(LiquidGlass.CardShape, isDark = isDark)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { selectedForDelete = emptySet() }) {
                            Icon(Icons.Filled.Close, contentDescription = "Cancel selection")
                        }
                        Text(
                            text = "${selectedForDelete.size} selected",
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                onBatchDelete(selectedForDelete)
                                selectedForDelete = emptySet()
                            }
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete selected", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        // My Status Header Card + Quick-Add Buttons
        item {
            Surface(
                onClick = {
                    if (myStatuses.isNotEmpty()) onViewStatusList(myStatuses, 0)
                    else onCreateWithMode(StatusMediaType.TEXT)
                },
                shape = LiquidGlass.CardShape,
                color = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassSurface(
                        shape = LiquidGlass.CardShape,
                        isDark = isDark,
                        tintBrush = iridescentGlassBrush(isDark),
                        shadowElevation = 8.dp,
                        iridescentBorder = true
                    )
                    .testTag("my_status_home_card")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            BartaAvatar(
                                name = myProfile?.displayName ?: "P",
                                colorHex = myProfile?.avatarColorHex ?: "#0A66FF",
                                size = 54.dp,
                                photoBase64 = myProfile?.photoBase64.orEmpty(),
                                hasStatusRing = myStatuses.isNotEmpty(),
                                isViewedStatus = false,
                                isOnline = true
                            )
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .align(Alignment.BottomEnd)
                                    .clip(CircleShape)
                                    .background(PipBlue),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.status_section_my_status),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (myStatuses.isEmpty()) "Tap to share text, photo, video, voice or music"
                                else "${myStatuses.size} active status(es) • Tap to view",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onOpenStatusSettings,
                            modifier = Modifier.testTag("status_home_settings_btn")
                        ) {
                            Icon(Icons.Filled.Settings, contentDescription = "Status settings", tint = PipBlue)
                        }
                    }

                    // Quick-add pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        StatusQuickAddChip(Icons.Filled.TextFields, "Text") { onCreateWithMode(StatusMediaType.TEXT) }
                        StatusQuickAddChip(Icons.Filled.PhotoLibrary, "Photo") { onCreateWithMode(StatusMediaType.PHOTO) }
                        StatusQuickAddChip(Icons.Filled.Videocam, "Video") { onCreateWithMode(StatusMediaType.VIDEO) }
                        StatusQuickAddChip(Icons.Filled.Mic, "Voice") { onCreateWithMode(StatusMediaType.VOICE) }
                        StatusQuickAddChip(Icons.Filled.MusicNote, "Music") { onCreateWithMode(StatusMediaType.MUSIC) }
                    }
                }
            }
        }

        // My active status items (long-press to multi-select & batch delete)
        if (myStatuses.isNotEmpty()) {
            item {
                Text(
                    text = "My Active Updates (long-press to select)",
                    style = MaterialTheme.typography.labelLarge,
                    color = PipBlue,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
            items(myStatuses, key = { "mine_${it.id}" }) { status ->
                val isSelected = status.id in selectedForDelete
                Surface(
                    shape = LiquidGlass.CardShape,
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassSurface(LiquidGlass.CardShape, isDark = isDark, shadowElevation = 4.dp)
                        .combinedClickable(
                            onClick = {
                                if (multiSelectMode) {
                                    selectedForDelete = if (isSelected) selectedForDelete - status.id else selectedForDelete + status.id
                                } else {
                                    onViewStatusList(myStatuses, myStatuses.indexOf(status))
                                }
                            },
                            onLongClick = {
                                selectedForDelete = if (isSelected) selectedForDelete - status.id else selectedForDelete + status.id
                            }
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isSelected) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = "Selected", tint = LiquidGlass.Violet, modifier = Modifier.size(32.dp))
                        } else {
                            BartaAvatar(name = status.authorName, colorHex = status.authorAvatarColor, photoBase64 = status.authorPhotoBase64, size = 44.dp, hasStatusRing = true, isViewedStatus = false)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(status.effectiveCaption().ifBlank { status.typeEnum().label }, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${status.typeEnum().label} • ${status.privacyEnum().label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(formatTimestampClock(status.createdAt), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Recent (Unseen) Updates
        if (recentStatuses.isNotEmpty()) {
            item {
                Text(
                    text = "Recent Updates",
                    style = MaterialTheme.typography.labelLarge,
                    color = PipBlue,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
            items(recentStatuses, key = { "rec_${it.id}" }) { status ->
                StatusFeedRow(status = status, viewed = false, isDark = isDark) {
                    onViewStatusList(recentStatuses, recentStatuses.indexOf(status))
                }
            }
        }

        // Viewed Updates
        if (viewedStatuses.isNotEmpty()) {
            item {
                Text(
                    text = "Viewed Updates",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
            items(viewedStatuses, key = { "seen_${it.id}" }) { status ->
                StatusFeedRow(status = status, viewed = true, isDark = isDark) {
                    onViewStatusList(viewedStatuses, viewedStatuses.indexOf(status))
                }
            }
        }

        // Muted Updates
        if (mutedStatuses.isNotEmpty()) {
            item {
                Text(
                    text = "Muted Updates",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
            items(mutedStatuses, key = { "mute_${it.id}" }) { status ->
                StatusFeedRow(status = status, viewed = true, isDark = isDark) {
                    onViewStatusList(mutedStatuses, mutedStatuses.indexOf(status))
                }
            }
        }

        if (recentStatuses.isEmpty() && viewedStatuses.isEmpty() && myStatuses.isEmpty()) {
            item {
                Text(
                    text = "No active statuses right now. Share your first Text, Photo, Video, Voice or Music status!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 20.dp)
                )
            }
        }
    }
}

@Composable
private fun StatusQuickAddChip(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = LiquidGlass.Violet, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun StatusFeedRow(
    status: StatusItem,
    viewed: Boolean,
    isDark: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = LiquidGlass.CardShape,
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(shape = LiquidGlass.CardShape, isDark = isDark, shadowElevation = 5.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BartaAvatar(
                name = status.authorName,
                colorHex = status.authorAvatarColor,
                photoBase64 = status.authorPhotoBase64,
                size = 52.dp,
                hasStatusRing = true,
                isViewedStatus = viewed
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = status.authorName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = status.effectiveCaption().ifBlank { status.typeEnum().label },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = formatTimestampClock(status.createdAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ContactsTabContent(
    contactsState: UiState<List<Contact>>,
    peerHandlesByUid: Map<String, UserHandle>,
    nowMillis: Long,
    isDark: Boolean,
    onContactClick: (Contact) -> Unit,
    onToggleFavorite: (Contact) -> Unit,
    onDeleteContact: (String) -> Unit
) {
    val cardBg = if (isDark) Color(0xFF131D33).copy(alpha = 0.94f) else Color.White.copy(alpha = 0.94f)
    val border = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFE0EAFC)

    when (contactsState) {
        is UiState.Loading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = PipBlue)
        }
        is UiState.Error -> Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(text = contactsState.message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
        is UiState.Success -> {
            if (contactsState.data.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Filled.PersonAdd, contentDescription = null, tint = PipBlue, modifier = Modifier.size(56.dp))
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(text = stringResource(R.string.contacts_empty_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(text = stringResource(R.string.contacts_empty_subtitle), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 108.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    items(contactsState.data, key = { it.id }) { contact ->
                        val peerHandle = peerHandlesByUid[contact.contactUid]
                        val isOnline = peerHandle?.isOnlineNow(nowMillis) == true
                        Surface(
                            onClick = { onContactClick(contact) },
                            shape = LiquidGlass.CardShape,
                            color = Color.Transparent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassSurface(
                                    shape = LiquidGlass.CardShape,
                                    isDark = isDark,
                                    shadowElevation = 5.dp
                                )
                                .testTag("contact_row_${contact.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BartaAvatar(
                                    name = contact.displayName,
                                    colorHex = contact.avatarColorHex,
                                    size = 50.dp,
                                    photoBase64 = peerHandle?.photoBase64.orEmpty(),
                                    isOnline = isOnline
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = contact.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "@${contact.contactHandle} • ${contact.about}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { onToggleFavorite(contact) }) {
                                    Icon(
                                        imageVector = if (contact.favorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                        contentDescription = stringResource(R.string.contacts_favorite_cd),
                                        tint = if (contact.favorite) LocalBartaColors.current.starAccent else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onDeleteContact(contact.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.contacts_remove_cd), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CallsTabContent(
    currentUserId: String,
    callsState: UiState<List<CallSession>>,
    isDark: Boolean,
    onRedial: (CallSession, CallKind) -> Unit
) {
    val colors = LocalBartaColors.current
    val cardBg = if (isDark) Color(0xFF131D33).copy(alpha = 0.94f) else Color.White.copy(alpha = 0.94f)
    val border = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFE0EAFC)

    when (callsState) {
        is UiState.Loading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = PipBlue)
        }
        is UiState.Error -> Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(text = callsState.message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
        is UiState.Success -> {
            if (callsState.data.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Filled.Call, contentDescription = null, tint = PipBlue, modifier = Modifier.size(56.dp))
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(text = stringResource(R.string.calls_empty_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(text = stringResource(R.string.calls_empty_subtitle), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 108.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    items(callsState.data, key = { it.id }) { call ->
                        val isOutgoing = call.callerId == currentUserId
                        val peerName = call.peerNameFor(currentUserId)
                        val peerColor = call.peerColorFor(currentUserId)
                        val isMissedOrDeclined = call.status in listOf(CallStatus.MISSED.raw, CallStatus.DECLINED.raw)
                        val timeText = formatTimestampClock(call.createdAt)
                        val durationText = if (call.durationSeconds > 0) {
                            " • %d:%02d".format(call.durationSeconds / 60, call.durationSeconds % 60)
                        } else ""

                        Surface(
                            onClick = { onRedial(call, call.kind()) },
                            shape = LiquidGlass.CardShape,
                            color = Color.Transparent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassSurface(
                                    shape = LiquidGlass.CardShape,
                                    isDark = isDark,
                                    shadowElevation = 5.dp
                                )
                                .testTag("call_row_${call.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BartaAvatar(name = peerName, colorHex = peerColor, size = 48.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = peerName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (!isOutgoing && isMissedOrDeclined) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isOutgoing) Icons.AutoMirrored.Filled.CallMade else Icons.AutoMirrored.Filled.CallReceived,
                                            contentDescription = null,
                                            tint = if (isMissedOrDeclined) MaterialTheme.colorScheme.error else PipBlue,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        val typeLabel = if (call.kind() == CallKind.VIDEO) "Video Call" else "Audio Call"
                                        val sideLabel = if (isOutgoing) "Outgoing" else "Incoming"
                                        val directionWho = if (isOutgoing) "→ ${call.calleeName}" else "← ${call.callerName}"
                                        Text(
                                            text = "$sideLabel • $typeLabel $directionWho • $timeText$durationText",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.mutedText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                IconButton(onClick = { onRedial(call, CallKind.AUDIO) }, modifier = Modifier.testTag("redial_audio_${call.id}")) {
                                    Icon(Icons.Filled.Call, contentDescription = stringResource(R.string.call_audio_cd), tint = PipBlue)
                                }
                                IconButton(onClick = { onRedial(call, CallKind.VIDEO) }, modifier = Modifier.testTag("redial_video_${call.id}")) {
                                    Icon(Icons.Filled.Videocam, contentDescription = stringResource(R.string.call_video_cd), tint = PipBlue)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
