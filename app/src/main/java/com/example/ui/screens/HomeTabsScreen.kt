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
import androidx.compose.material.icons.filled.SwitchAccount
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import com.example.model.BlockedUserRecord
import com.example.model.CallKind
import com.example.model.CallSession
import com.example.model.CallStatus
import com.example.model.Chat
import com.example.model.ChatKind
import com.example.model.Contact
import com.example.model.UiState
import com.example.model.UserHandle
import com.example.model.UserProfile
import com.example.settings.ChatAlertAnimationStore
import com.example.settings.ChatCardAnimationMode
import com.example.settings.ChatUnreadFlagStore
import com.example.ui.components.AddContactDialog
import com.example.ui.components.BartaAvatar
import com.example.ui.components.ChatHeadController
import com.example.ui.components.ChatListContextBottomSheet
import com.example.ui.components.CreateGroupBottomSheet
import com.example.ui.components.FloatingChatHead
import com.example.ui.components.NewChatBottomSheet
import com.example.ui.components.LiquidGlass
import com.example.ui.components.PipBlue
import com.example.ui.components.PipChatBackdrop
import com.example.ui.components.PipChatLogoMark
import com.example.ui.components.PipFloatingBottomBar
import com.example.ui.components.PipFloatingChatCard
import com.example.ui.components.PipGlowingChatFab
import com.example.ui.components.PipHeaderCircleButton
import com.example.ui.components.PipInk
import com.example.ui.components.PipMuted
import com.example.ui.components.PipSearchPill
import com.example.ui.components.iridescentGlassBrush
import com.example.ui.components.liquidGlassSurface
import com.example.ui.components.LiquidGlassDialog
import com.example.ui.components.StarredMessagesDialog
import com.example.ui.components.formatTimestampClock
import com.example.ui.theme.LocalBartaColors
import com.example.viewmodel.ChatFilter
import com.example.viewmodel.MainEvent
import com.example.viewmodel.MainViewModel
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
    onOpenAccountSwitcher: () -> Unit = {},
    blockedUsers: List<BlockedUserRecord> = emptyList(),
    onToggleArchiveChat: (Chat) -> Unit = {},
    onToggleMuteChat: (Chat) -> Unit = {},
    onRestrictPeer: (targetUid: String, displayName: String, handle: String, colorHex: String) -> Unit = { _, _, _, _ -> },
    onBlockPeer: (targetUid: String, displayName: String, handle: String, colorHex: String) -> Unit = { _, _, _, _ -> },
    onUnblockPeer: (targetUid: String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val bartaColors = LocalBartaColors.current
    val isDark = bartaColors.isDark

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val allChatsRawState by viewModel.allChatsState.collectAsStateWithLifecycle()
    val chatsState by viewModel.filteredChatsState.collectAsStateWithLifecycle()
    val contactsState by viewModel.contactsState.collectAsStateWithLifecycle()
    val callsState by viewModel.callsState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val chatFilter by viewModel.chatFilter.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val starredMessages by viewModel.starredMessages.collectAsStateWithLifecycle()
    val peerHandlesByUid by viewModel.peerHandlesByUid.collectAsStateWithLifecycle()
    val unreadCountsByChatId by viewModel.unreadCountsByChatId.collectAsStateWithLifecycle()
    val manualUnreadIds by ChatUnreadFlagStore.unreadIds.collectAsStateWithLifecycle()
    LaunchedEffect(currentUserId) {
        ChatUnreadFlagStore.load(context, currentUserId)
    }
    var presenceNowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    val handlePullRefresh: () -> Unit = {
        viewModel.refreshAll {
            presenceNowMs = System.currentTimeMillis()
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            presenceNowMs = System.currentTimeMillis()
        }
    }

    // 0 = Chats, 1 = People, 2 = Menu
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showCallsSubScreen by rememberSaveable { mutableStateOf(false) }
    var showNewChatSheet by remember { mutableStateOf(false) }
    var showCreateGroupSheet by remember { mutableStateOf(false) }
    var preselectedGroupPeer by remember { mutableStateOf<Contact?>(null) }
    var showAddContactDialog by remember { mutableStateOf(false) }
    var showStarredSheet by remember { mutableStateOf(false) }
    var chatContextTarget by remember { mutableStateOf<Chat?>(null) }
    var deleteConfirmTarget by remember { mutableStateOf<Chat?>(null) }
    var blockConfirmTarget by remember { mutableStateOf<Pair<Chat, String>?>(null) }
    val archivedCount = remember(allChatsRawState, currentUserId) {
        (allChatsRawState as? UiState.Success)?.data?.count { it.isArchivedBy(currentUserId) } ?: 0
    }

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
                    snackbarHostState.showSnackbar(event.text)
                }
            }
        }
    }

    val myProfile = (profileState as? UiState.Success)?.data
    val contactsList = (contactsState as? UiState.Success)?.data.orEmpty()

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
                            selectedTab == 2 -> "Menu"
                            else -> "PipVoice"
                        },
                        isBrandHome = selectedTab == 0 && !showCallsSubScreen,
                        showBack = showCallsSubScreen,
                        isDark = isDark,
                        onBack = { showCallsSubScreen = false },
                        onComposeClick = {
                            if (selectedTab == 1) showAddContactDialog = true
                            else showNewChatSheet = true
                        },
                        onMenuClick = {
                            showCallsSubScreen = false
                            selectedTab = 2
                        }
                    )

                    Box(modifier = Modifier.weight(1f)) {
                        when {
                            showCallsSubScreen -> CallsTabContent(
                                currentUserId = currentUserId,
                                callsState = callsState,
                                isDark = isDark,
                                isRefreshing = isRefreshing,
                                onRefresh = handlePullRefresh,
                                onRedial = { call, kind ->
                                    viewModel.startCallByChatId(call.chatId, kind)
                                }
                            )
                            selectedTab == 0 -> ChatsTabContent(
                                currentUserId = currentUserId,
                                chatsState = chatsState,
                                peerHandlesByUid = peerHandlesByUid,
                                unreadCountsByChatId = unreadCountsByChatId,
                                manualUnreadIds = manualUnreadIds,
                                archivedCount = archivedCount,
                                nowMillis = presenceNowMs,
                                searchQuery = searchQuery,
                                onSearchChange = viewModel::updateSearchQuery,
                                chatFilter = chatFilter,
                                onFilterChange = viewModel::updateChatFilter,
                                isDark = isDark,
                                isRefreshing = isRefreshing,
                                onRefresh = handlePullRefresh,
                                onAiClick = { showNewChatSheet = true },
                                onOpenChat = { chatId ->
                                    ChatUnreadFlagStore.clearUnread(context, currentUserId, chatId)
                                    onOpenChat(chatId)
                                },
                                onLongPressChat = { chatContextTarget = it }
                            )
                            selectedTab == 1 -> ContactsTabContent(
                                contactsState = contactsState,
                                peerHandlesByUid = peerHandlesByUid,
                                nowMillis = presenceNowMs,
                                isDark = isDark,
                                isRefreshing = isRefreshing,
                                onRefresh = handlePullRefresh,
                                onContactClick = { contact -> viewModel.startChatWithContact(contact, selfTitle) },
                                onToggleFavorite = viewModel::toggleFavoriteContact,
                                onDeleteContact = viewModel::deleteContact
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
                                onOpenAccountSwitcher = onOpenAccountSwitcher,
                                onSignOut = { signOutUser(CredentialManager.create(context), scope) }
                            )
                        }
                    }
                }

                // Glowing Floating Action Button
                if (!showCallsSubScreen && selectedTab != 2) {
                    PipGlowingChatFab(
                        icon = if (selectedTab == 1) Icons.Filled.PersonAdd else Icons.Rounded.AddComment,
                        contentDescription = if (selectedTab == 1) {
                            stringResource(R.string.contacts_add_button)
                        } else {
                            stringResource(R.string.action_new_chat)
                        },
                        onClick = {
                            if (selectedTab == 1) showAddContactDialog = true
                            else showNewChatSheet = true
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 12.dp, bottom = 92.dp)
                    )
                }

                // Floating Frosted Pill Bottom Navigation Bar
                PipFloatingBottomBar(
                    selectedTab = if (showCallsSubScreen) 2 else selectedTab,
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
        val mergedContacts = remember(contactsList, preselectedGroupPeer) {
            val extra = preselectedGroupPeer
            if (extra != null && contactsList.none { it.contactUid == extra.contactUid }) {
                listOf(extra) + contactsList
            } else {
                contactsList
            }
        }
        CreateGroupBottomSheet(
            contacts = mergedContacts,
            isBusy = isBusy,
            initialSelectedUids = preselectedGroupPeer?.let { listOf(it.contactUid) }.orEmpty(),
            onDismiss = {
                showCreateGroupSheet = false
                preselectedGroupPeer = null
            },
            onCreateGroup = { title, selected ->
                showCreateGroupSheet = false
                preselectedGroupPeer = null
                viewModel.createGroupChat(title, selected)
            }
        )
    }

    if (showAddContactDialog) {
        AddContactDialog(
            isBusy = isBusy,
            onDismiss = { showAddContactDialog = false },
            onConfirm = viewModel::addContact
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
        val peerUid = targetChat.peerUidFor(currentUserId)
        val peerHandle = peerUid?.let { peerHandlesByUid[it] }
        val targetTitle = targetChat.displayTitle(currentUserId, selfTitle)
        val isDirect = targetChat.kind() == ChatKind.DIRECT && !peerUid.isNullOrBlank()
        val isSelf = targetChat.kind() == ChatKind.SELF
        val isPinned = targetChat.isPinnedBy(currentUserId)
        val isArchived = targetChat.isArchivedBy(currentUserId)
        val isMuted = targetChat.isMutedBy(currentUserId)
        val isMarkedUnread = targetChat.id in manualUnreadIds
        val existingBlockRecord = peerUid?.let { uid -> blockedUsers.firstOrNull { it.blockedUid == uid } }
        val isRestricted = existingBlockRecord?.restricted == true
        val isBlocked = existingBlockRecord != null && !existingBlockRecord.restricted

        ChatListContextBottomSheet(
            chatTitle = targetTitle,
            isDirectChat = isDirect,
            isSelfChat = isSelf,
            isPinned = isPinned,
            isArchived = isArchived,
            isMuted = isMuted,
            isMarkedUnread = isMarkedUnread,
            isRestricted = isRestricted,
            isBlocked = isBlocked,
            onDismiss = { chatContextTarget = null },
            onPin = {
                viewModel.togglePinChat(targetChat)
                scope.launch {
                    snackbarHostState.showSnackbar(if (isPinned) "Chat unpinned" else "Chat pinned")
                }
            },
            onArchive = {
                onToggleArchiveChat(targetChat)
                scope.launch {
                    snackbarHostState.showSnackbar(if (isArchived) "Chat unarchived" else "Chat archived")
                }
            },
            onMute = {
                onToggleMuteChat(targetChat)
                scope.launch {
                    snackbarHostState.showSnackbar(if (isMuted) "Notifications unmuted" else "Notifications muted")
                }
            },
            onCreateGroupWithPeer = {
                if (peerUid != null) {
                    val existing = contactsList.firstOrNull { it.contactUid == peerUid }
                    preselectedGroupPeer = existing ?: Contact(
                        id = peerUid,
                        ownerId = currentUserId,
                        contactUid = peerUid,
                        contactHandle = peerHandle?.handle.orEmpty(),
                        displayName = targetTitle,
                        about = peerHandle?.about.orEmpty(),
                        avatarColorHex = targetChat.displayColorHex(currentUserId)
                    )
                    showCreateGroupSheet = true
                }
            },
            onOpenChatHead = {
                val isContact = peerUid != null && peerUid in peerHandlesByUid
                ChatHeadController.open(
                    FloatingChatHead(
                        chatId = targetChat.id,
                        title = targetTitle,
                        avatarColorHex = targetChat.displayColorHex(currentUserId),
                        avatarPhotoBase64 = peerHandle?.visiblePhotoBase64(isContact).orEmpty(),
                        chatKind = targetChat.kind(),
                        preview = targetChat.lastMessageText
                    )
                )
                scope.launch {
                    snackbarHostState.showSnackbar("Chat head opened for $targetTitle")
                }
            },
            onToggleUnread = {
                val nowUnread = ChatUnreadFlagStore.toggleUnread(context, currentUserId, targetChat.id)
                scope.launch {
                    snackbarHostState.showSnackbar(if (nowUnread) "Marked as unread" else "Marked as read")
                }
            },
            onRestrict = {
                if (peerUid != null) {
                    if (isRestricted) {
                        onUnblockPeer(peerUid)
                        scope.launch { snackbarHostState.showSnackbar("$targetTitle unrestricted") }
                    } else {
                        onRestrictPeer(
                            peerUid,
                            targetTitle,
                            peerHandle?.handle.orEmpty(),
                            targetChat.displayColorHex(currentUserId)
                        )
                        if (!isMuted) onToggleMuteChat(targetChat)
                        scope.launch { snackbarHostState.showSnackbar("$targetTitle restricted & muted") }
                    }
                }
            },
            onBlock = {
                if (peerUid != null) {
                    if (isBlocked) {
                        onUnblockPeer(peerUid)
                        scope.launch { snackbarHostState.showSnackbar("$targetTitle unblocked") }
                    } else {
                        blockConfirmTarget = targetChat to peerUid
                    }
                }
            },
            onDelete = {
                deleteConfirmTarget = targetChat
            }
        )
    }

    deleteConfirmTarget?.let { target ->
        val name = target.displayTitle(currentUserId, selfTitle)
        LiquidGlassDialog(
            onDismissRequest = { deleteConfirmTarget = null },
            title = { Text("Delete chat?", fontWeight = FontWeight.Bold) },
            text = { Text("Remove \"$name\" from your chats? This action cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteChat(target.id)
                        ChatHeadController.close(target.id)
                        ChatUnreadFlagStore.clearUnread(context, currentUserId, target.id)
                        deleteConfirmTarget = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmTarget = null }) {
                    Text(stringResource(R.string.cancel_button))
                }
            }
        )
    }

    blockConfirmTarget?.let { (target, peerUid) ->
        val name = target.displayTitle(currentUserId, selfTitle)
        val peerHandle = peerHandlesByUid[peerUid]
        LiquidGlassDialog(
            onDismissRequest = { blockConfirmTarget = null },
            title = { Text("Block $name?", fontWeight = FontWeight.Bold) },
            text = { Text("Blocked users can't message or call you. You can unblock them anytime in Privacy & Security.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onBlockPeer(
                            peerUid,
                            name,
                            peerHandle?.handle.orEmpty(),
                            target.displayColorHex(currentUserId)
                        )
                        blockConfirmTarget = null
                        scope.launch { snackbarHostState.showSnackbar("$name blocked") }
                    }
                ) {
                    Text("Block", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { blockConfirmTarget = null }) {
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
                val appName = stringResource(R.string.app_name)
                val brandPrefix = if (appName.startsWith("Pip", ignoreCase = true) && appName.length > 3) {
                    appName.substring(0, 3)
                } else appName
                val brandSuffix = if (brandPrefix.length < appName.length) {
                    appName.substring(brandPrefix.length)
                } else ""
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = primaryText, fontWeight = FontWeight.ExtraBold)) {
                            append(brandPrefix)
                        }
                        if (brandSuffix.isNotEmpty()) {
                            withStyle(SpanStyle(color = PipBlue, fontWeight = FontWeight.ExtraBold)) {
                                append(brandSuffix)
                            }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatsTabContent(
    currentUserId: String,
    chatsState: UiState<List<Chat>>,
    peerHandlesByUid: Map<String, UserHandle>,
    unreadCountsByChatId: Map<String, Int>,
    manualUnreadIds: Set<String> = emptySet(),
    archivedCount: Int = 0,
    nowMillis: Long,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    chatFilter: ChatFilter,
    onFilterChange: (ChatFilter) -> Unit,
    isDark: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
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

    // Sleep precisely until the next alert expires instead of polling every 500ms
    val nextExpiryMs = timedAlertExpiryByChat.values.filter { it > alertTickMs }.minOrNull()
    LaunchedEffect(nextExpiryMs) {
        val target = nextExpiryMs ?: return@LaunchedEffect
        val waitMs = (target - System.currentTimeMillis()).coerceAtLeast(16L)
        delay(waitMs + 24L)
        val now = System.currentTimeMillis()
        alertTickMs = now
        val expired = timedAlertExpiryByChat.entries.filter { it.value <= now }.map { it.key }
        expired.forEach { timedAlertExpiryByChat.remove(it) }
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier
            .fillMaxSize()
            .testTag("chats_pull_to_refresh")
    ) {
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

        // Subtle icy filter pills (All / Pinned / Groups)
        item(key = "filter_pills") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val filters = buildList {
                    add(ChatFilter.ALL to "All")
                    add(ChatFilter.PINNED to "Pinned")
                    add(ChatFilter.GROUPS to "Groups")
                    if (archivedCount > 0 || chatFilter == ChatFilter.ARCHIVED) {
                        add(ChatFilter.ARCHIVED to if (archivedCount > 0) "Archived ($archivedCount)" else "Archived")
                    }
                }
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
                Spacer(modifier = Modifier.height(1.dp))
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

                        val isMarkedUnread = chat.id in manualUnreadIds
                        val isMutedChat = chat.isMutedBy(currentUserId)
                        PipFloatingChatCard(
                            title = title,
                            preview = preview,
                            timeLabel = timeLabel,
                            avatarColorHex = colorHex,
                            avatarPhotoBase64 = peerHandle?.visiblePhotoBase64(isContact = peerUid != null && peerUid in peerHandlesByUid).orEmpty(),
                            chatKind = chat.kind(),
                            isOnline = peerHandle?.isOnlineNow(nowMillis, isContact = peerUid != null && peerUid in peerHandlesByUid) == true,
                            isHighlighted = isHighlighted,
                            isPinned = chat.isPinnedBy(currentUserId),
                            isMuted = isMutedChat,
                            isMarkedUnread = isMarkedUnread,
                            isTyping = isPeerTyping,
                            isSentByMe = isSentByMe,
                            unreadCount = unreadCount,
                            isAlertAnimating = shouldAnimateCard && !isMutedChat,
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
    onOpenAccountSwitcher: () -> Unit,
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
                        name = profile?.displayName.orEmpty().ifBlank { stringResource(R.string.app_name) },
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
                            text = if (!profile?.handle.isNullOrBlank()) "@${profile?.handle} • Tap to edit profile" else "Tap to edit profile",
                            color = subColor,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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
            PipMenuRowCard(Icons.Filled.Settings, "Settings", "Themes, language, AI translate, privacy & about", isDark, onOpenSettings, "menu_settings")
        }
        item {
            PipMenuRowCard(
                icon = Icons.Filled.SwitchAccount,
                title = "Switch / Add Account",
                subtitle = "Add multiple accounts and switch anytime",
                isDark = isDark,
                onClick = onOpenAccountSwitcher,
                testTag = "menu_switch_account"
            )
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContactsTabContent(
    contactsState: UiState<List<Contact>>,
    peerHandlesByUid: Map<String, UserHandle>,
    nowMillis: Long,
    isDark: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onContactClick: (Contact) -> Unit,
    onToggleFavorite: (Contact) -> Unit,
    onDeleteContact: (String) -> Unit
) {
    val cardBg = if (isDark) Color(0xFF131D33).copy(alpha = 0.94f) else Color.White.copy(alpha = 0.94f)
    val border = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFE0EAFC)

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier
            .fillMaxSize()
            .testTag("contacts_pull_to_refresh")
    ) {
    when (contactsState) {
        is UiState.Loading -> Box(modifier = Modifier.fillMaxSize())
        is UiState.Error -> Box(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), contentAlignment = Alignment.Center) {
            Text(text = contactsState.message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
        is UiState.Success -> {
            if (contactsState.data.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CallsTabContent(
    currentUserId: String,
    callsState: UiState<List<CallSession>>,
    isDark: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onRedial: (CallSession, CallKind) -> Unit
) {
    val colors = LocalBartaColors.current
    val cardBg = if (isDark) Color(0xFF131D33).copy(alpha = 0.94f) else Color.White.copy(alpha = 0.94f)
    val border = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFE0EAFC)

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier
            .fillMaxSize()
            .testTag("calls_pull_to_refresh")
    ) {
    when (callsState) {
        is UiState.Loading -> Box(modifier = Modifier.fillMaxSize())
        is UiState.Error -> Box(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), contentAlignment = Alignment.Center) {
            Text(text = callsState.message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
        is UiState.Success -> {
            if (callsState.data.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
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
}
