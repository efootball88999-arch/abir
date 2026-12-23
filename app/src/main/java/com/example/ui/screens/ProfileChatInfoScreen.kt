package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BartaAccountRepository
import com.example.media.MediaAttachmentHelper
import com.example.media.MediaDownloadHelper
import com.example.model.BlockedUserRecord
import com.example.model.CallKind
import com.example.model.Chat
import com.example.model.ChatKind
import com.example.model.ChatMessage
import com.example.model.Contact
import com.example.model.UiState
import com.example.model.UserHandle
import com.example.model.formatLastActiveLabel
import com.example.settings.PrivacySecurityStore
import com.example.ui.components.BartaAvatar
import com.example.ui.components.FullScreenMediaViewerDialog
import com.example.ui.components.GroupInfoHubSection
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.ProfileQrCodeDialog
import com.example.ui.theme.LocalBartaColors
import com.example.viewmodel.ChatViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val URL_REGEX = Regex("""https?://[^\s]+""")

private enum class MediaDateFilter(val label: String, val maxAgeMs: Long) {
    ALL("All Time", Long.MAX_VALUE),
    TODAY("Today", 86_400_000L),
    WEEK("7 Days", 7L * 86_400_000L),
    MONTH("30 Days", 30L * 86_400_000L)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileChatInfoScreen(
    currentUserId: String,
    chatViewModel: ChatViewModel,
    accountRepository: BartaAccountRepository,
    peerHandle: UserHandle?,
    allChats: List<Chat>,
    allContacts: List<Contact>,
    onBack: () -> Unit,
    onOpenCall: (String) -> Unit,
    onOpenCustomizeChat: () -> Unit,
    onOpenReactionSettings: () -> Unit,
    onOpenMediaGallery: () -> Unit = {},
    onSearchInConversation: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val colors = LocalBartaColors.current

    val chatState by chatViewModel.chatState.collectAsStateWithLifecycle()
    val messagesState by chatViewModel.messagesState.collectAsStateWithLifecycle()
    val foldedGroupState by chatViewModel.foldedGroupState.collectAsStateWithLifecycle()
    val privacyConfig by PrivacySecurityStore.config.collectAsStateWithLifecycle()
    val blockedUsers by remember(currentUserId) {
        accountRepository.observeBlockedUsers(currentUserId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val chat = (chatState as? UiState.Success)?.data
    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
        .filter { !it.deleted && (it.createdAt?.toDate()?.time ?: Long.MAX_VALUE) > (chat?.clearedAtFor(currentUserId) ?: 0L) }

    val peerUid = chat?.peerUidFor(currentUserId)?.takeIf { it.isNotBlank() }
        ?: peerHandle?.userId.orEmpty()
    val blockedRecord: BlockedUserRecord? = blockedUsers.firstOrNull { it.blockedUid == peerUid }
    val isBlocked = blockedRecord != null && !blockedRecord.restricted
    val isRestricted = blockedRecord?.restricted == true
    var isUpdatingBlock by remember { mutableStateOf(false) }

    val title = chat?.displayTitle(currentUserId, "Personal Notes") ?: peerHandle?.displayName.orEmpty().ifBlank { "Chat Info" }
    val colorHex = chat?.displayColorHex(currentUserId) ?: peerHandle?.avatarColorHex.orEmpty().ifBlank { "#4F46E5" }
    val visiblePhoto = peerHandle?.visiblePhotoBase64().orEmpty()
    val visibleCover = peerHandle?.coverPhotoBase64.orEmpty()
    val visibleBio = peerHandle?.visibleBio().orEmpty()
    val isOnline = peerHandle?.isOnlineNow() == true
    val lastSeenMs = peerHandle?.visibleLastSeenMillis() ?: 0L
    val coverBitmap = remember(visibleCover) {
        if (visibleCover.isNotBlank()) MediaAttachmentHelper.decodeBase64Bitmap(visibleCover) else null
    }

    val sharedGroups = remember(allChats, peerUid, currentUserId) {
        if (peerUid.isBlank()) emptyList()
        else allChats.filter { it.kind() == ChatKind.GROUP && peerUid in it.memberUids && currentUserId in it.memberUids }
    }
    val mutualFriends = remember(allChats, allContacts, peerUid, currentUserId) {
        if (peerUid.isBlank()) emptyList()
        else {
            val sharedMemberUids = sharedGroups.flatMap { it.memberUids }
                .filter { it != currentUserId && it != peerUid }
                .toSet()
            allContacts.filter { it.contactUid in sharedMemberUids }
        }
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var mediaTab by remember { mutableIntStateOf(0) }
    var mediaSearch by remember { mutableStateOf("") }
    var dateFilter by remember { mutableStateOf(MediaDateFilter.ALL) }
    var showQrDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var showSoundDialog by remember { mutableStateOf(false) }
    var showDisappearingDialog by remember { mutableStateOf(false) }
    var viewingMedia by remember { mutableStateOf<ChatMessage?>(null) }
    var reportReason by remember { mutableStateOf("Spam or Harassment") }
    var reportDetails by remember { mutableStateOf("") }

    val now = System.currentTimeMillis()
    val filteredBySearchAndDate = remember(messages, mediaSearch, dateFilter) {
        val q = mediaSearch.trim().lowercase()
        messages.filter { msg ->
            val ts = msg.createdAt?.toDate()?.time ?: now
            val ageOk = dateFilter == MediaDateFilter.ALL || (now - ts) <= dateFilter.maxAgeMs
            val searchOk = q.isBlank() || msg.text.lowercase().contains(q) || msg.senderName.lowercase().contains(q)
            ageOk && searchOk
        }
    }
    val sharedPhotos = remember(filteredBySearchAndDate) { filteredBySearchAndDate.filter { it.messageType == "image" } }
    val sharedVideos = remember(filteredBySearchAndDate) { filteredBySearchAndDate.filter { it.messageType == "video" } }
    val sharedVoices = remember(filteredBySearchAndDate) { filteredBySearchAndDate.filter { it.messageType == "voice" } }
    val sharedDocs = remember(filteredBySearchAndDate) {
        filteredBySearchAndDate.filter {
            it.messageType == "file" || it.messageType == "document" ||
                (it.mediaMimeType.isNotBlank() && it.messageType !in listOf("image", "video", "voice"))
        }
    }
    val sharedLinks = remember(filteredBySearchAndDate) {
        filteredBySearchAndDate.flatMap { msg ->
            URL_REGEX.findAll(msg.text).map { match -> match.value to msg }.toList()
        }
    }

    LiquidGlassBackdrop(isDark = colors.isDark) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("info_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = { Text("Profile & Chat Info", fontWeight = FontWeight.Bold) },
                    actions = {
                        if (!peerHandle?.handle.isNullOrBlank()) {
                            IconButton(onClick = { showQrDialog = true }, modifier = Modifier.testTag("info_qr_button")) {
                                Icon(Icons.Filled.QrCode2, contentDescription = "Profile QR Code")
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colors.headerContainer,
                        titleContentColor = colors.onHeaderContainer,
                        navigationIconContentColor = colors.onHeaderContainer,
                        actionIconContentColor = colors.onHeaderContainer
                    )
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 680.dp),
                    contentPadding = PaddingValues(bottom = 32.dp)
                ) {
                    // Cover + Avatar Hero
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(168.dp)
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.72f)
                                        )
                                    )
                                )
                        ) {
                            if (coverBitmap != null) {
                                Image(
                                    bitmap = coverBitmap.asImageBitmap(),
                                    contentDescription = "Cover photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.25f))
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                BartaAvatar(
                                    name = title,
                                    colorHex = colorHex,
                                    photoBase64 = visiblePhoto,
                                    isOnline = isOnline,
                                    size = 76.dp
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (!peerHandle?.handle.isNullOrBlank()) {
                                Text(
                                    text = "@${peerHandle?.handle}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            val statusText = when {
                                isOnline -> "Active now"
                                lastSeenMs > 0L -> formatLastActiveLabel(lastSeenMs, now)
                                chat?.kind() == ChatKind.GROUP -> "${chat.memberUids.size} members"
                                else -> "Last seen hidden"
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(if (isOnline) Color(0xFF10B981) else MaterialTheme.colorScheme.outline)
                                )
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isOnline) Color(0xFF059669) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (isOnline) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                            if (visibleBio.isNotBlank()) {
                                Text(
                                    text = visibleBio,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }

                            // Quick action pills
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                InfoQuickActionButton(Icons.AutoMirrored.Filled.Message, "Message", Modifier.weight(1f)) { onBack() }
                                if (chat != null && chat.kind() != ChatKind.SELF) {
                                    InfoQuickActionButton(Icons.Filled.Call, "Audio", Modifier.weight(1f)) {
                                        chatViewModel.startCall(CallKind.AUDIO)
                                    }
                                    InfoQuickActionButton(Icons.Filled.Videocam, "Video", Modifier.weight(1f)) {
                                        chatViewModel.startCall(CallKind.VIDEO)
                                    }
                                }
                                InfoQuickActionButton(Icons.Filled.Search, "Search", Modifier.weight(1f)) {
                                    onSearchInConversation()
                                }
                            }
                        }
                    }

                    // Group Chats render the full upgraded 4-tab Group Info Hub
                    if (chat != null && chat.kind() == ChatKind.GROUP) {
                        item {
                            GroupInfoHubSection(
                                chat = chat,
                                currentUserId = currentUserId,
                                messages = messages,
                                contacts = allContacts,
                                folded = foldedGroupState,
                                chatViewModel = chatViewModel,
                                onOpenMediaGallery = onOpenMediaGallery,
                                onOpenCustomizeChat = onOpenCustomizeChat,
                                onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                            )
                        }
                    } else {
                    // Primary Section Tabs (1-on-1 Direct / Self Chats)
                    item {
                        TabRow(selectedTabIndex = selectedTab) {
                            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Overview") })
                            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Media") })
                            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Customize") })
                        }
                    }

                    when (selectedTab) {
                        0 -> {
                            // Mutual Friends & Shared Groups
                            item {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    SettingsGroupCard {
                                        SettingsActionRow(
                                            icon = Icons.Filled.Group,
                                            title = "Shared Groups",
                                            subtitle = if (sharedGroups.isEmpty()) "No shared groups yet" else sharedGroups.joinToString(", ") { it.title },
                                            onClick = {},
                                            testTag = "info_shared_groups_row"
                                        )
                                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                        SettingsActionRow(
                                            icon = Icons.Filled.Security,
                                            title = "Mutual Friends",
                                            subtitle = if (mutualFriends.isEmpty()) "0 mutual friends in shared groups" else "${mutualFriends.size} mutual: ${mutualFriends.joinToString(", ") { it.displayName }}",
                                            onClick = {},
                                            testTag = "info_mutual_friends_row"
                                        )
                                    }

                                    Text(
                                        text = "Privacy & Security",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    SettingsGroupCard {
                                        SettingsActionRow(
                                            icon = Icons.Filled.Timer,
                                            title = "Disappearing Messages",
                                            subtitle = when (chat?.disappearingHours ?: 0) {
                                                0 -> "Off"
                                                24 -> "24 Hours"
                                                168 -> "7 Days"
                                                else -> "${chat?.disappearingHours} Hours"
                                            },
                                            onClick = { showDisappearingDialog = true },
                                            testTag = "info_disappearing_row"
                                        )
                                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                        SettingsSwitchRow(
                                            icon = Icons.Filled.Shield,
                                            title = "Screenshot Protection",
                                            subtitle = "Prevent screenshots & alert on capture where supported",
                                            checked = privacyConfig.screenshotProtectionEnabled,
                                            onCheckedChange = { enabled ->
                                                PrivacySecurityStore.update(context) { it.copy(screenshotProtectionEnabled = enabled) }
                                            },
                                            testTag = "info_screenshot_switch"
                                        )
                                        if (peerUid.isNotBlank()) {
                                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                            SettingsActionRow(
                                                icon = Icons.Filled.Lock,
                                                title = if (isRestricted) "Remove Restriction" else "Restrict User",
                                                subtitle = if (isRestricted) "User is currently restricted" else "Limit notifications & interactions",
                                                onClick = {
                                                    if (isUpdatingBlock) return@SettingsActionRow
                                                    isUpdatingBlock = true
                                                    scope.launch {
                                                        val res = if (isRestricted) {
                                                            accountRepository.unblockUser(peerUid)
                                                        } else {
                                                            accountRepository.blockOrRestrictUser(
                                                                targetUid = peerUid,
                                                                displayName = title,
                                                                handle = peerHandle?.handle.orEmpty(),
                                                                avatarColorHex = colorHex,
                                                                restrictedOnly = true
                                                            )
                                                        }
                                                        isUpdatingBlock = false
                                                        res.onSuccess {
                                                            snackbarHostState.showSnackbar(
                                                                if (isRestricted) "Restriction removed" else "User restricted"
                                                            )
                                                        }.onFailure { err ->
                                                            snackbarHostState.showSnackbar(err.localizedMessage ?: "Action failed")
                                                        }
                                                    }
                                                },
                                                testTag = "info_restrict_row"
                                            )
                                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                            SettingsActionRow(
                                                icon = Icons.Filled.Block,
                                                title = if (isBlocked) "Unblock User" else "Block User",
                                                subtitle = if (isBlocked) "Blocked — tap to unblock" else "Stop receiving messages & calls",
                                                tint = MaterialTheme.colorScheme.error,
                                                onClick = {
                                                    if (isUpdatingBlock) return@SettingsActionRow
                                                    isUpdatingBlock = true
                                                    scope.launch {
                                                        val res = if (isBlocked) {
                                                            accountRepository.unblockUser(peerUid)
                                                        } else {
                                                            accountRepository.blockOrRestrictUser(
                                                                targetUid = peerUid,
                                                                displayName = title,
                                                                handle = peerHandle?.handle.orEmpty(),
                                                                avatarColorHex = colorHex,
                                                                restrictedOnly = false
                                                            )
                                                        }
                                                        isUpdatingBlock = false
                                                        res.onSuccess {
                                                            snackbarHostState.showSnackbar(
                                                                if (isBlocked) "User unblocked" else "User blocked"
                                                            )
                                                        }.onFailure { err ->
                                                            snackbarHostState.showSnackbar(err.localizedMessage ?: "Action failed")
                                                        }
                                                    }
                                                },
                                                testTag = "info_block_row"
                                            )
                                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                            SettingsActionRow(
                                                icon = Icons.Filled.Flag,
                                                title = "Report User",
                                                subtitle = "Submit a safety report for review",
                                                tint = MaterialTheme.colorScheme.error,
                                                onClick = { showReportDialog = true },
                                                testTag = "info_report_row"
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        1 -> {
                            // Media, Files & Links with Search + Date Filter
                            item {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onOpenMediaGallery,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("info_open_media_gallery_button")
                                    ) {
                                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Open Full Media & Files Gallery")
                                    }
                                    OutlinedTextField(
                                        value = mediaSearch,
                                        onValueChange = { mediaSearch = it },
                                        placeholder = { Text("Search media, files, or links...") },
                                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(24.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        MediaDateFilter.entries.forEach { f ->
                                            FilterChip(
                                                selected = dateFilter == f,
                                                onClick = { dateFilter = f },
                                                label = { Text(f.label) }
                                            )
                                        }
                                    }
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        val tabs = listOf(
                                            "Photos (${sharedPhotos.size})",
                                            "Videos (${sharedVideos.size})",
                                            "Voice (${sharedVoices.size})",
                                            "Docs (${sharedDocs.size})",
                                            "Links (${sharedLinks.size})"
                                        )
                                        tabs.forEachIndexed { idx, label ->
                                            FilterChip(
                                                selected = mediaTab == idx,
                                                onClick = { mediaTab = idx },
                                                label = { Text(label) }
                                            )
                                        }
                                    }

                                    when (mediaTab) {
                                        0 -> MediaGridSection(sharedPhotos, onClick = { viewingMedia = it }) { msg ->
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Tap photo to view full screen & save")
                                                viewingMedia = msg
                                            }
                                        }
                                        1 -> MediaGridSection(sharedVideos, onClick = { viewingMedia = it }) { msg ->
                                            scope.launch {
                                                MediaDownloadHelper.saveVideoMessage(
                                                    context = context,
                                                    message = msg,
                                                    onLoadVideoChunks = { m, onPct ->
                                                        chatViewModel.loadVideoChunks(context, m, onPct)
                                                    }
                                                ).onSuccess { snackbarHostState.showSnackbar("Video saved!") }
                                                    .onFailure { snackbarHostState.showSnackbar(it.localizedMessage ?: "Download failed") }
                                            }
                                        }
                                        2 -> {
                                            if (sharedVoices.isEmpty()) {
                                                EmptyMediaLabel("No shared voice messages found")
                                            } else {
                                                sharedVoices.forEach { msg ->
                                                    SettingsGroupCard {
                                                        SettingsActionRow(
                                                            icon = Icons.Filled.Mic,
                                                            title = "Voice • ${MediaAttachmentHelper.formatDuration(msg.mediaDurationMs)}",
                                                            subtitle = formatSimpleDate(msg.createdAt?.toDate()?.time ?: 0L),
                                                            onClick = {
                                                                scope.launch {
                                                                    MediaDownloadHelper.saveVoiceMessage(context, msg)
                                                                        .onSuccess { snackbarHostState.showSnackbar("Audio saved!") }
                                                                        .onFailure { snackbarHostState.showSnackbar(it.localizedMessage ?: "Download failed") }
                                                                }
                                                            },
                                                            testTag = "chat_info_voice_${msg.id}"
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        3 -> {
                                            if (sharedDocs.isEmpty()) {
                                                EmptyMediaLabel("No shared documents found")
                                            } else {
                                                sharedDocs.forEach { msg ->
                                                    SettingsGroupCard {
                                                        SettingsActionRow(
                                                            icon = Icons.Filled.Description,
                                                            title = msg.fileName.ifBlank { msg.text.ifBlank { "Document" } },
                                                            subtitle = listOfNotNull(
                                                                msg.fileSizeBytes.takeIf { it > 0L }?.let { MediaAttachmentHelper.formatFileSize(it) },
                                                                msg.mediaMimeType.ifBlank { "File" }
                                                            ).joinToString(" • "),
                                                            onClick = {
                                                                scope.launch {
                                                                    MediaDownloadHelper.saveDocumentOrFile(
                                                                        context = context,
                                                                        message = msg,
                                                                        onLoadChunks = { m, pct ->
                                                                            chatViewModel.loadVideoChunks(context, m, pct)
                                                                        }
                                                                    ).onSuccess { done ->
                                                                        snackbarHostState.showSnackbar("Saved to ${done.savedLocation}")
                                                                        MediaDownloadHelper.openDownloadedFile(context, done)
                                                                    }.onFailure { err ->
                                                                        snackbarHostState.showSnackbar(err.localizedMessage ?: "Download failed")
                                                                    }
                                                                }
                                                            },
                                                            testTag = "chat_info_doc_${msg.id}"
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        4 -> {
                                            if (sharedLinks.isEmpty()) {
                                                EmptyMediaLabel("No shared links found")
                                            } else {
                                                sharedLinks.forEach { (url, msg) ->
                                                    SettingsGroupCard {
                                                        SettingsActionRow(
                                                            icon = Icons.Filled.Link,
                                                            title = url,
                                                            subtitle = "${msg.senderName} • ${formatSimpleDate(msg.createdAt?.toDate()?.time ?: 0L)}",
                                                            onClick = {
                                                                val safe = url.trim()
                                                                if (safe.startsWith("https://") || safe.startsWith("http://")) {
                                                                    runCatching {
                                                                        context.startActivity(
                                                                            Intent(Intent.ACTION_VIEW, android.net.Uri.parse(safe))
                                                                        )
                                                                    }
                                                                }
                                                            },
                                                            testTag = "chat_info_link_${msg.id}"
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        2 -> {
                            // Chat Customization
                            item {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    SettingsGroupCard {
                                        SettingsActionRow(
                                            icon = Icons.Filled.Palette,
                                            title = "Wallpaper, Theme & Bubble Style",
                                            subtitle = "Customize colors, shapes, fonts & live preview",
                                            onClick = onOpenCustomizeChat,
                                            testTag = "info_customize_chat_row"
                                        )
                                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                        SettingsActionRow(
                                            icon = Icons.Filled.AutoAwesome,
                                            title = "Reaction Animation Settings",
                                            subtitle = "Control sounds, duration, size & per-emoji effects",
                                            onClick = onOpenReactionSettings,
                                            testTag = "info_reaction_settings_row"
                                        )
                                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                        SettingsActionRow(
                                            icon = Icons.Filled.Notifications,
                                            title = "Notification Sound",
                                            subtitle = chat?.customNotifSound?.ifBlank { privacyConfig.customNotificationSound }
                                                ?: privacyConfig.customNotificationSound,
                                            onClick = { showSoundDialog = true },
                                            testTag = "info_notif_sound_row"
                                        )
                                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                        SettingsSwitchRow(
                                            icon = Icons.Filled.NotificationsOff,
                                            title = "Mute Notifications",
                                            subtitle = "Silence alerts for this conversation",
                                            checked = chat?.isMutedBy(currentUserId) == true,
                                            onCheckedChange = {
                                                val targetChat = chat ?: return@SettingsSwitchRow
                                                scope.launch {
                                                    accountRepository.toggleMuteChat(targetChat)
                                                        .onSuccess { snackbarHostState.showSnackbar("Mute preference updated") }
                                                        .onFailure { snackbarHostState.showSnackbar(it.localizedMessage ?: "Update failed") }
                                                }
                                            },
                                            testTag = "info_mute_switch"
                                        )
                                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                        SettingsSwitchRow(
                                            icon = Icons.Filled.PushPin,
                                            title = "Pin Chat",
                                            subtitle = "Keep this chat at the top of your inbox",
                                            checked = chat?.isPinnedBy(currentUserId) == true,
                                            onCheckedChange = {
                                                val targetChat = chat ?: return@SettingsSwitchRow
                                                scope.launch {
                                                    chatViewModel.togglePinChat(targetChat)
                                                }
                                            },
                                            testTag = "info_pin_switch"
                                        )
                                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                        SettingsSwitchRow(
                                            icon = Icons.Filled.Archive,
                                            title = "Archive Chat",
                                            subtitle = "Move out of your main inbox",
                                            checked = chat?.isArchivedBy(currentUserId) == true,
                                            onCheckedChange = {
                                                val targetChat = chat ?: return@SettingsSwitchRow
                                                scope.launch {
                                                    accountRepository.toggleArchiveChat(targetChat)
                                                        .onSuccess { snackbarHostState.showSnackbar("Archive updated") }
                                                        .onFailure { snackbarHostState.showSnackbar(it.localizedMessage ?: "Update failed") }
                                                }
                                            },
                                            testTag = "info_archive_switch"
                                        )
                                    }

                                    SettingsGroupCard {
                                        SettingsActionRow(
                                            icon = Icons.Filled.Share,
                                            title = "Export Chat",
                                            subtitle = "Share conversation transcript as plain text",
                                            onClick = {
                                                val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                                                val transcript = buildString {
                                                    appendLine("PipVoice Chat Export: $title")
                                                    appendLine("Messages: ${messages.size}")
                                                    appendLine("------------------------------")
                                                    messages.forEach { m ->
                                                        val time = m.createdAt?.toDate()?.let { fmt.format(it) }.orEmpty()
                                                        appendLine("[$time] ${m.senderName}: ${m.text}")
                                                    }
                                                }
                                                val intent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_SUBJECT, "Chat Export - $title")
                                                    putExtra(Intent.EXTRA_TEXT, transcript)
                                                }
                                                runCatching {
                                                    context.startActivity(Intent.createChooser(intent, "Export Chat"))
                                                }
                                            },
                                            testTag = "info_export_chat_row"
                                        )
                                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                        SettingsActionRow(
                                            icon = Icons.Filled.DeleteSweep,
                                            title = "Clear Chat",
                                            subtitle = "Hide previous messages from your view",
                                            tint = MaterialTheme.colorScheme.error,
                                            onClick = { showClearDialog = true },
                                            testTag = "info_clear_chat_row"
                                        )
                                    }
                                }
                            }
                        }
                    }
                    } // end else (non-group chats)
                }
            }
        }
    }

    if (showQrDialog && !peerHandle?.handle.isNullOrBlank()) {
        ProfileQrCodeDialog(
            displayName = title,
            handle = peerHandle?.handle.orEmpty(),
            avatarColorHex = colorHex,
            photoBase64 = visiblePhoto,
            onCopied = { scope.launch { snackbarHostState.showSnackbar("Handle copied!") } },
            onDismiss = { showQrDialog = false }
        )
    }

    if (showReportDialog) {
        val reasons = listOf("Spam or Harassment", "Impersonation", "Inappropriate Content", "Scam or Fraud")
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            title = { Text("Report $title", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        reasons.forEach { r ->
                            FilterChip(
                                selected = reportReason == r,
                                onClick = { reportReason = r },
                                label = { Text(r) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = reportDetails,
                        onValueChange = { if (it.length <= 500) reportDetails = it },
                        label = { Text("Additional details (optional)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showReportDialog = false
                        scope.launch {
                            accountRepository.submitReport(
                                targetUid = peerUid,
                                chatId = chat?.id.orEmpty(),
                                reason = reportReason,
                                details = reportDetails
                            ).onSuccess {
                                reportDetails = ""
                                snackbarHostState.showSnackbar("Report submitted. Thank you.")
                            }.onFailure {
                                snackbarHostState.showSnackbar(it.localizedMessage ?: "Report failed")
                            }
                        }
                    }
                ) { Text("Submit Report") }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showClearDialog && chat != null) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            title = { Text("Clear Chat?", fontWeight = FontWeight.Bold) },
            text = { Text("All messages before right now will be cleared from your view.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showClearDialog = false
                        scope.launch {
                            accountRepository.clearChatForMe(chat)
                                .onSuccess { snackbarHostState.showSnackbar("Chat cleared") }
                                .onFailure { snackbarHostState.showSnackbar(it.localizedMessage ?: "Failed to clear chat") }
                        }
                    }
                ) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showSoundDialog && chat != null) {
        OptionSelectionDialog(
            title = "Chat Notification Sound",
            options = PrivacySecurityStore.NOTIFICATION_SOUNDS.map { it to it },
            selected = chat.customNotifSound.ifBlank { privacyConfig.customNotificationSound },
            onSelect = { sound ->
                showSoundDialog = false
                scope.launch {
                    accountRepository.updateChatStylePrefs(chat.id, customNotifSound = sound)
                        .onSuccess { snackbarHostState.showSnackbar("Sound updated: $sound") }
                }
            },
            onDismiss = { showSoundDialog = false }
        )
    }

    if (showDisappearingDialog && chat != null) {
        OptionSelectionDialog(
            title = "Disappearing Messages",
            options = listOf(0 to "Off", 24 to "24 Hours", 168 to "7 Days", 720 to "30 Days"),
            selected = chat.disappearingHours,
            onSelect = { hrs ->
                showDisappearingDialog = false
                chatViewModel.updateDisappearingHours(hrs)
            },
            onDismiss = { showDisappearingDialog = false }
        )
    }

    viewingMedia?.let { mediaMsg ->
        FullScreenMediaViewerDialog(
            message = mediaMsg,
            galleryMessages = if (mediaMsg.messageType == "image" && sharedPhotos.isNotEmpty()) sharedPhotos else listOf(mediaMsg),
            onLoadVideoChunks = { m, pct -> chatViewModel.loadVideoChunks(context, m, pct) },
            onDismiss = { viewingMedia = null }
        )
    }
}

@Composable
private fun InfoQuickActionButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MediaGridSection(
    items: List<ChatMessage>,
    onClick: (ChatMessage) -> Unit,
    onDownload: (ChatMessage) -> Unit
) {
    if (items.isEmpty()) {
        EmptyMediaLabel("No shared media found")
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(3).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowItems.forEach { msg ->
                    val bmp = remember(msg.id, msg.thumbBase64, msg.mediaBase64) {
                        val raw = msg.thumbBase64.ifBlank { msg.mediaBase64 }
                        if (raw.isNotBlank()) MediaAttachmentHelper.decodeBase64Bitmap(raw) else null
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(104.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { onClick(msg) }
                    ) {
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = msg.text,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.PhotoLibrary,
                                contentDescription = null,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                        IconButton(
                            onClick = { onDownload(msg) },
                            modifier = Modifier.align(Alignment.BottomEnd)
                        ) {
                            Surface(color = Color.Black.copy(alpha = 0.55f), shape = CircleShape) {
                                Icon(
                                    imageVector = Icons.Filled.Download,
                                    contentDescription = "Download",
                                    tint = Color.White,
                                    modifier = Modifier.padding(4.dp).size(16.dp)
                                )
                            }
                        }
                    }
                }
                repeat(3 - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun EmptyMediaLabel(text: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp)
        )
    }
}

private fun formatSimpleDate(ms: Long): String {
    if (ms <= 0L) return ""
    return SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.US).format(Date(ms))
}
