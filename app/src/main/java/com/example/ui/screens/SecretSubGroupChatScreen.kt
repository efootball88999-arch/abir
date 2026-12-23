package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.ChatAiTranslator
import com.example.media.MediaAttachmentHelper
import com.example.media.MediaHint
import com.example.media.VoiceNoteRecorder
import com.example.model.UserHandle
import com.example.secretsubgroup.GroupCodeChangeResult
import com.example.secretsubgroup.GroupDeleteVerifyResult
import com.example.secretsubgroup.GroupSecretCommand
import com.example.secretsubgroup.SecretCodeValidator
import com.example.secretsubgroup.SecretGroupJoinRequest
import com.example.secretsubgroup.SecretSubGroup
import com.example.secretsubgroup.SecretSubGroupMessage
import com.example.secretsubgroup.SecretSubGroupRepository
import com.example.settings.AppSettingsStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SecretSubGroupChatScreen(
    secretGroupId: String,
    currentUserId: String,
    currentUserName: String,
    peerHandlesByUid: Map<String, UserHandle>,
    repository: SecretSubGroupRepository,
    onBack: () -> Unit,
    onOpenVaultHub: () -> Unit = {}
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val appSettings by AppSettingsStore.settings.collectAsStateWithLifecycle()

    val group by remember(secretGroupId) {
        repository.observeSecretSubGroup(secretGroupId)
    }.collectAsStateWithLifecycle(initialValue = null)

    var accessDenied by remember(secretGroupId) { mutableStateOf(false) }
    var messages by remember(secretGroupId) { mutableStateOf<List<SecretSubGroupMessage>>(emptyList()) }
    var loadedOnce by remember(secretGroupId) { mutableStateOf(false) }

    LaunchedEffect(secretGroupId) {
        repository.observeMessages(secretGroupId)
            .catch { err ->
                if (err.localizedMessage?.contains("PERMISSION_DENIED", ignoreCase = true) == true) {
                    accessDenied = true
                }
            }
            .collect { list ->
                messages = list
                loadedOnce = true
            }
    }

    // Immediate exit if removed or banned
    LaunchedEffect(group, loadedOnce) {
        val g = group
        if (g != null && !g.isMember(currentUserId)) {
            accessDenied = true
        }
    }

    val isAdmin = group?.isAdmin(currentUserId) == true
    val pendingRequests by remember(secretGroupId, isAdmin) {
        if (isAdmin) repository.observePendingJoinRequests(secretGroupId)
        else kotlinx.coroutines.flow.flowOf(emptyList<SecretGroupJoinRequest>())
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    // Mark unread messages as read
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty() && !accessDenied) {
            repository.markRead(secretGroupId, messages)
        }
    }

    val memberNamesByUid = remember(peerHandlesByUid, messages, currentUserId, currentUserName) {
        val m = mutableMapOf<String, String>()
        messages.forEach { if (it.senderId.isNotBlank() && it.senderName.isNotBlank()) m[it.senderId] = it.senderName }
        peerHandlesByUid.forEach { (u, h) -> if (h.displayName.isNotBlank()) m[u] = h.displayName }
        if (currentUserId.isNotBlank()) m[currentUserId] = currentUserName.ifBlank { "You" }
        m
    }
    val memberPhotosByUid = remember(peerHandlesByUid) {
        peerHandlesByUid.mapValues { it.value.photoBase64 }
    }

    var draft by remember { mutableStateOf("") }
    var replyingTo by remember { mutableStateOf<SecretSubGroupMessage?>(null) }
    var editingMessage by remember { mutableStateOf<SecretSubGroupMessage?>(null) }
    var actionMenuMessage by remember { mutableStateOf<SecretSubGroupMessage?>(null) }
    var expandedSeenById by remember { mutableStateOf<String?>(null) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showManageDialog by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var previewImageB64 by remember { mutableStateOf<String?>(null) }
    var pendingDeleteGroup by remember { mutableStateOf<SecretSubGroup?>(null) }
    var isSending by remember { mutableStateOf(false) }
    val translatedTexts = remember { mutableStateMapOf<String, String>() }

    // Voice recorder
    val voiceRecorder = remember { VoiceNoteRecorder(context) }
    var isRecording by remember { mutableStateOf(false) }
    var recordElapsedSec by remember { mutableLongStateOf(0L) }

    DisposableEffect(Unit) {
        onDispose { voiceRecorder.stopAndDiscard() }
    }

    LaunchedEffect(isRecording) {
        while (isRecording) {
            recordElapsedSec = voiceRecorder.elapsedMs() / 1000L
            delay(250L)
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceRecorder.startRecording()
                .onSuccess { isRecording = true }
                .onFailure { scope.launch { snackbarHostState.showSnackbar("Could not start recording.") } }
        } else {
            scope.launch { snackbarHostState.showSnackbar("Microphone permission required for voice messages.") }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isSending = true
                MediaAttachmentHelper.prepareFromUri(context, uri, MediaHint.PHOTO)
                    .onSuccess { media ->
                        repository.sendMessage(
                            secretGroupId = secretGroupId,
                            senderName = currentUserName,
                            text = media.previewLabel.ifBlank { "Photo" },
                            messageType = media.messageType,
                            mediaBase64 = media.mediaBase64,
                            thumbBase64 = media.thumbBase64,
                            mediaMimeType = media.mimeType,
                            fileName = media.fileName,
                            fileSizeBytes = media.rawFileSizeBytes,
                            replyTo = replyingTo
                        ).onSuccess { replyingTo = null }
                            .onFailure { snackbarHostState.showSnackbar(it.localizedMessage ?: "Failed to send.") }
                    }
                    .onFailure { snackbarHostState.showSnackbar(it.localizedMessage ?: "Could not process photo.") }
                isSending = false
            }
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isSending = true
                MediaAttachmentHelper.prepareFromUri(context, uri, MediaHint.AUTO)
                    .onSuccess { media ->
                        repository.sendMessage(
                            secretGroupId = secretGroupId,
                            senderName = currentUserName,
                            text = media.fileName.ifBlank { media.previewLabel },
                            messageType = if (media.messageType == "image") "image" else "file",
                            mediaBase64 = media.mediaBase64,
                            thumbBase64 = media.thumbBase64,
                            mediaMimeType = media.mimeType,
                            fileName = media.fileName,
                            fileSizeBytes = media.rawFileSizeBytes,
                            replyTo = replyingTo
                        ).onSuccess { replyingTo = null }
                            .onFailure { snackbarHostState.showSnackbar(it.localizedMessage ?: "Failed to send file.") }
                    }
                    .onFailure { snackbarHostState.showSnackbar(it.localizedMessage ?: "File too large or unreadable.") }
                isSending = false
            }
        }
    }

    // Typing indicator heartbeat
    LaunchedEffect(draft.isNotBlank()) {
        if (!accessDenied && draft.isNotBlank()) {
            repository.updateTyping(secretGroupId, currentUserName, true)
            delay(3500L)
            repository.updateTyping(secretGroupId, currentUserName, false)
        } else if (!accessDenied) {
            repository.updateTyping(secretGroupId, currentUserName, false)
        }
    }

    val filteredMessages = remember(messages, searchOpen, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.US)
        if (!searchOpen || q.isBlank()) messages
        else messages.filter {
            !it.deleted && (it.text.lowercase(Locale.US).contains(q) ||
                it.senderName.lowercase(Locale.US).contains(q) ||
                it.fileName.lowercase(Locale.US).contains(q))
        }
    }
    val reversedMessages = remember(filteredMessages) { filteredMessages.asReversed() }
    val pinnedMessages = remember(messages) { messages.filter { it.pinnedByUids.isNotEmpty() && !it.deleted } }
    val listState = rememberLazyListState()

    // Mention suggestion logic
    val activeMentionToken = remember(draft) {
        val idx = draft.lastIndexOf('@')
        if (idx >= 0 && (idx == 0 || draft[idx - 1].isWhitespace())) {
            val sub = draft.substring(idx + 1)
            if (!sub.contains(' ')) sub.lowercase(Locale.US) else null
        } else null
    }
    val mentionCandidates = remember(activeMentionToken, group, memberNamesByUid) {
        if (activeMentionToken == null) emptyList()
        else group?.memberIds.orEmpty()
            .filter { it != currentUserId }
            .mapNotNull { uid -> memberNamesByUid[uid]?.let { uid to it } }
            .filter { (_, name) -> name.lowercase(Locale.US).contains(activeMentionToken) }
            .take(4)
    }

    if (accessDenied) {
        Scaffold(containerColor = SecretVaultColors.Bg) { pad ->
            Column(
                modifier = Modifier.fillMaxSize().padding(pad).padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Filled.Lock, contentDescription = null, tint = SecretVaultColors.Danger, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(12.dp))
                Text("Access Unavailable", color = SecretVaultColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                Spacer(Modifier.height(6.dp))
                Text(
                    "You are no longer an authorized member of this Secret Group.",
                    color = SecretVaultColors.TextSecondary,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = onBack,
                    colors = ButtonDefaults.buttonColors(containerColor = SecretVaultColors.Emerald, contentColor = Color(0xFF04261B))
                ) {
                    Text("Go Back", fontWeight = FontWeight.Bold)
                }
            }
        }
        return
    }

    val typingLabel = remember(group?.typingUid, group?.typingName, group?.typingAt) {
        val tUid = group?.typingUid.orEmpty()
        val at = group?.typingAt?.toDate()?.time ?: 0L
        if (tUid.isNotBlank() && tUid != currentUserId && System.currentTimeMillis() - at < 8000L) {
            "${group?.typingName?.ifBlank { "Someone" }} is typing..."
        } else null
    }

    Scaffold(
        containerColor = SecretVaultColors.Bg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column(modifier = Modifier.background(SecretVaultColors.Header)) {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("secret_chat_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = SecretVaultColors.TextPrimary)
                        }
                    },
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { showManageDialog = true }
                        ) {
                            SecretAvatarCircle(
                                name = group?.groupName.orEmpty().ifBlank { "SG" },
                                imageBase64 = group?.groupImageBase64.orEmpty(),
                                sizeDp = 38
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.Lock, contentDescription = null, tint = SecretVaultColors.EmeraldBright, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = group?.groupName.orEmpty().ifBlank { "Secret Group" },
                                        color = SecretVaultColors.TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = typingLabel
                                        ?: "${group?.memberIds?.size ?: 0} members • Private Vault",
                                    color = if (typingLabel != null) SecretVaultColors.EmeraldBright else SecretVaultColors.TextSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    },
                    actions = {
                        if ((group?.disappearingHours ?: 0) > 0) {
                            Icon(
                                Icons.Filled.Timer,
                                contentDescription = "Disappearing timer active",
                                tint = SecretVaultColors.EmeraldBright,
                                modifier = Modifier.padding(end = 4.dp).size(18.dp)
                            )
                        }
                        IconButton(onClick = { searchOpen = !searchOpen; if (!searchOpen) searchQuery = "" }) {
                            Icon(Icons.Filled.Search, contentDescription = "Search", tint = SecretVaultColors.TextPrimary)
                        }
                        Box {
                            IconButton(
                                onClick = { showManageDialog = true },
                                modifier = Modifier.testTag("secret_chat_settings_button")
                            ) {
                                Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = SecretVaultColors.TextPrimary)
                            }
                            if (pendingRequests.isNotEmpty() && isAdmin) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 8.dp, end = 8.dp)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(SecretVaultColors.Amber),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "${pendingRequests.size}",
                                        color = Color.Black,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = SecretVaultColors.Header)
                )

                AnimatedVisibility(visible = searchOpen) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search Secret Group messages...", color = SecretVaultColors.TextSecondary, fontSize = 13.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(20.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SecretVaultColors.Emerald,
                            unfocusedBorderColor = SecretVaultColors.CardBorder,
                            focusedTextColor = SecretVaultColors.TextPrimary,
                            unfocusedTextColor = SecretVaultColors.TextPrimary,
                            focusedContainerColor = SecretVaultColors.Surface,
                            unfocusedContainerColor = SecretVaultColors.Surface
                        ),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                if (pinnedMessages.isNotEmpty()) {
                    val topPin = pinnedMessages.last()
                    Surface(
                        color = SecretVaultColors.Surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val idx = reversedMessages.indexOfFirst { it.id == topPin.id }
                                if (idx >= 0) scope.launch { listState.animateScrollToItem(idx) }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.PushPin, contentDescription = null, tint = SecretVaultColors.EmeraldBright, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Pinned: ${topPin.text}",
                                color = SecretVaultColors.TextPrimary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${pinnedMessages.size}",
                                color = SecretVaultColors.EmeraldBright,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF0A1412), Color(0xFF060E0C))
                    )
                )
        ) {
            LazyColumn(
                state = listState,
                reverseLayout = true,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                items(reversedMessages, key = { it.id }) { msg ->
                    if (msg.messageType == "system") {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SecretVaultColors.Surface.copy(alpha = 0.85f),
                                border = BorderStroke(1.dp, SecretVaultColors.CardBorder)
                            ) {
                                Text(
                                    text = msg.text,
                                    color = SecretVaultColors.EmeraldBright.copy(alpha = 0.9f),
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        }
                    } else {
                        val isMine = msg.senderId == currentUserId
                        val seenByNames = remember(msg.readByUids, memberNamesByUid) {
                            msg.readByUids
                                .filter { it != msg.senderId }
                                .map { uid -> memberNamesByUid[uid] ?: "Member" }
                                .distinct()
                        }
                        SecretMessageBubble(
                            message = msg,
                            isMine = isMine,
                            translatedText = translatedTexts[msg.id],
                            showSeenByInline = expandedSeenById == msg.id,
                            seenByNames = seenByNames,
                            onTap = {
                                if (msg.messageType == "image" && msg.mediaBase64.isNotBlank()) {
                                    previewImageB64 = msg.mediaBase64
                                } else {
                                    expandedSeenById = if (expandedSeenById == msg.id) null else msg.id
                                }
                            },
                            onLongPress = { actionMenuMessage = msg },
                            onReact = { emoji ->
                                scope.launch { repository.toggleReaction(secretGroupId, msg, emoji) }
                            },
                            onHideTranslation = { translatedTexts.remove(msg.id) }
                        )
                    }
                }
            }

            // Mention suggestions
            if (mentionCandidates.isNotEmpty()) {
                Surface(
                    color = SecretVaultColors.Header,
                    border = BorderStroke(1.dp, SecretVaultColors.CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        mentionCandidates.forEach { (_, name) ->
                            Surface(
                                onClick = {
                                    val idx = draft.lastIndexOf('@')
                                    if (idx >= 0) draft = draft.substring(0, idx) + "@$name "
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = SecretVaultColors.EmeraldSoft
                            ) {
                                Text("@$name", color = SecretVaultColors.EmeraldBright, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                            }
                        }
                    }
                }
            }

            // Reply/Edit bar
            val activeReply = replyingTo
            val activeEdit = editingMessage
            if (activeReply != null || activeEdit != null) {
                Surface(
                    color = SecretVaultColors.Header,
                    border = BorderStroke(1.dp, SecretVaultColors.CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (activeEdit != null) Icons.Filled.Edit else Icons.AutoMirrored.Filled.Reply,
                            contentDescription = null,
                            tint = SecretVaultColors.EmeraldBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (activeEdit != null) "Editing message" else "Replying to ${activeReply?.senderName}",
                                color = SecretVaultColors.EmeraldBright,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = activeEdit?.text ?: activeReply?.text.orEmpty(),
                                color = SecretVaultColors.TextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = {
                            replyingTo = null
                            editingMessage = null
                            if (activeEdit != null) draft = ""
                        }) {
                            Icon(Icons.Filled.Close, contentDescription = "Cancel", tint = SecretVaultColors.TextSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Composer bar
            Surface(
                color = SecretVaultColors.Header,
                border = BorderStroke(1.dp, SecretVaultColors.CardBorder.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box {
                        IconButton(
                            onClick = { showAttachMenu = true },
                            enabled = !isSending && !isRecording
                        ) {
                            Icon(Icons.Filled.AttachFile, contentDescription = "Attach", tint = SecretVaultColors.EmeraldBright)
                        }
                        DropdownMenu(
                            expanded = showAttachMenu,
                            onDismissRequest = { showAttachMenu = false },
                            shape = com.example.ui.theme.AppPopupShape.Menu,
                            modifier = Modifier.background(SecretVaultColors.Surface)
                        ) {
                            DropdownMenuItem(
                                text = { Text("Photo", color = SecretVaultColors.TextPrimary) },
                                leadingIcon = { Icon(Icons.Filled.Image, contentDescription = null, tint = SecretVaultColors.EmeraldBright) },
                                onClick = {
                                    showAttachMenu = false
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("File / PDF / Video", color = SecretVaultColors.TextPrimary) },
                                leadingIcon = { Icon(Icons.Filled.Description, contentDescription = null, tint = SecretVaultColors.EmeraldBright) },
                                onClick = {
                                    showAttachMenu = false
                                    filePicker.launch(arrayOf("*/*"))
                                }
                            )
                        }
                    }

                    if (isRecording) {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = SecretVaultColors.Danger.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, SecretVaultColors.Danger.copy(alpha = 0.6f)),
                            modifier = Modifier.weight(1f).height(46.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Mic, contentDescription = null, tint = SecretVaultColors.Danger, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Recording ${recordElapsedSec}s...",
                                    color = SecretVaultColors.TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { voiceRecorder.stopAndDiscard(); isRecording = false }) {
                                    Text("Cancel", color = SecretVaultColors.TextSecondary, fontSize = 12.sp)
                                }
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            placeholder = { Text("Encrypted message...", color = SecretVaultColors.TextSecondary, fontSize = 14.sp) },
                            maxLines = 4,
                            shape = RoundedCornerShape(24.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = SecretVaultColors.Emerald,
                                unfocusedBorderColor = SecretVaultColors.CardBorder,
                                focusedTextColor = SecretVaultColors.TextPrimary,
                                unfocusedTextColor = SecretVaultColors.TextPrimary,
                                focusedContainerColor = SecretVaultColors.Surface,
                                unfocusedContainerColor = SecretVaultColors.Surface,
                                cursorColor = SecretVaultColors.EmeraldBright
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("secret_chat_composer_input")
                        )
                    }

                    if (isRecording) {
                        Surface(
                            onClick = {
                                isRecording = false
                                scope.launch {
                                    isSending = true
                                    voiceRecorder.stopAndPrepare()
                                        .onSuccess { media ->
                                            repository.sendMessage(
                                                secretGroupId = secretGroupId,
                                                senderName = currentUserName,
                                                text = "Voice message",
                                                messageType = "voice",
                                                mediaBase64 = media.mediaBase64,
                                                mediaMimeType = media.mimeType,
                                                mediaDurationMs = media.durationMs,
                                                replyTo = replyingTo
                                            ).onSuccess { replyingTo = null }
                                        }
                                        .onFailure { snackbarHostState.showSnackbar(it.localizedMessage ?: "Recording too short.") }
                                    isSending = false
                                }
                            },
                            shape = CircleShape,
                            color = SecretVaultColors.Emerald,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Stop, contentDescription = "Send voice", tint = Color(0xFF04261B))
                            }
                        }
                    } else if (draft.isNotBlank()) {
                        Surface(
                            onClick = {
                                val text = draft.trim()
                                val editTarget = editingMessage
                                draft = ""
                                editingMessage = null
                                scope.launch {
                                    isSending = true
                                    if (editTarget != null) {
                                        repository.editMessage(secretGroupId, editTarget.id, text)
                                            .onFailure { snackbarHostState.showSnackbar(it.localizedMessage ?: "Edit failed.") }
                                    } else {
                                        val cmd = SecretCodeValidator.parseCommand(text)
                                        val parentId = group?.parentMainGroupId.orEmpty()
                                        when (cmd) {
                                            is GroupSecretCommand.ChangeCode -> {
                                                when (val res = repository.verifyAndChangeCodeByCommand(
                                                    context = context,
                                                    parentMainGroupId = parentId,
                                                    oldRawCode = cmd.oldCode,
                                                    newRawCode = cmd.newCode
                                                )) {
                                                    is GroupCodeChangeResult.Changed ->
                                                        snackbarHostState.showSnackbar("Code updated! Old code is no longer valid.")
                                                    GroupCodeChangeResult.SameCode ->
                                                        snackbarHostState.showSnackbar("New code must be different from the old code.")
                                                    GroupCodeChangeResult.NewCodeInUse ->
                                                        snackbarHostState.showSnackbar("This Secret Code is already in use. Please choose another code.")
                                                    GroupCodeChangeResult.NotFound ->
                                                        snackbarHostState.showSnackbar("No matching room found for this code.")
                                                    GroupCodeChangeResult.NotAdmin ->
                                                        snackbarHostState.showSnackbar("Only the owner or admin can change the code.")
                                                    GroupCodeChangeResult.WrongCode ->
                                                        snackbarHostState.showSnackbar("Incorrect old code.")
                                                    is GroupCodeChangeResult.LockedOut ->
                                                        snackbarHostState.showSnackbar("Too many attempts. Locked for ${res.remainingSeconds}s.")
                                                    is GroupCodeChangeResult.Error ->
                                                        snackbarHostState.showSnackbar(res.message)
                                                }
                                            }
                                            is GroupSecretCommand.Delete -> {
                                                when (val res = repository.verifyOwnerForDeleteByCommand(
                                                    context = context,
                                                    parentMainGroupId = parentId,
                                                    rawCode = cmd.code
                                                )) {
                                                    is GroupDeleteVerifyResult.Verified ->
                                                        pendingDeleteGroup = res.group
                                                    GroupDeleteVerifyResult.NotFound ->
                                                        snackbarHostState.showSnackbar("No matching room found to delete.")
                                                    GroupDeleteVerifyResult.NotOwner ->
                                                        snackbarHostState.showSnackbar("Only the owner can delete this room.")
                                                    GroupDeleteVerifyResult.WrongCode ->
                                                        snackbarHostState.showSnackbar("Incorrect code.")
                                                    is GroupDeleteVerifyResult.LockedOut ->
                                                        snackbarHostState.showSnackbar("Too many attempts. Locked for ${res.remainingSeconds}s.")
                                                    is GroupDeleteVerifyResult.Error ->
                                                        snackbarHostState.showSnackbar(res.message)
                                                }
                                            }
                                            else -> {
                                                val reply = replyingTo
                                                replyingTo = null
                                                repository.sendMessage(
                                                    secretGroupId = secretGroupId,
                                                    senderName = currentUserName,
                                                    text = text,
                                                    replyTo = reply
                                                ).onFailure { snackbarHostState.showSnackbar(it.localizedMessage ?: "Send failed.") }
                                            }
                                        }
                                    }
                                    isSending = false
                                }
                            },
                            enabled = !isSending,
                            shape = CircleShape,
                            color = SecretVaultColors.Emerald,
                            modifier = Modifier.size(48.dp).testTag("secret_chat_send_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isSending) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color(0xFF04261B))
                                else Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color(0xFF04261B))
                            }
                        }
                    } else {
                        Surface(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    voiceRecorder.startRecording()
                                        .onSuccess { isRecording = true }
                                        .onFailure { scope.launch { snackbarHostState.showSnackbar("Could not record audio.") } }
                                } else {
                                    micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            shape = CircleShape,
                            color = SecretVaultColors.EmeraldSoft,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Mic, contentDescription = "Record Voice", tint = SecretVaultColors.EmeraldBright)
                            }
                        }
                    }
                }
            }
        }
    }

    // Long-press action menu
    actionMenuMessage?.let { msg ->
        val isMine = msg.senderId == currentUserId
        val isPinned = currentUserId in msg.pinnedByUids
        AlertDialog(
            onDismissRequest = { actionMenuMessage = null },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            containerColor = SecretVaultColors.Surface,
            title = {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf("❤️", "👍", "😂", "🔥", "😮").forEach { em ->
                        Text(
                            text = em,
                            fontSize = 22.sp,
                            modifier = Modifier.clickable {
                                actionMenuMessage = null
                                scope.launch { repository.toggleReaction(secretGroupId, msg, em) }
                            }
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ActionRow("Reply", Icons.AutoMirrored.Filled.Reply) {
                        replyingTo = msg; actionMenuMessage = null
                    }
                    if (!msg.deleted && msg.messageType == "text") {
                        ActionRow("AI Translate", Icons.Filled.Translate) {
                            actionMenuMessage = null
                            scope.launch {
                                ChatAiTranslator.translateForChat(msg.text, appSettings.aiChatTargetLang)
                                    .onSuccess { tr -> translatedTexts[msg.id] = tr }
                                    .onFailure { snackbarHostState.showSnackbar("Translation failed.") }
                            }
                        }
                        ActionRow("Copy Text", Icons.Filled.ContentCopy) {
                            clipboard.setText(AnnotatedString(msg.text))
                            actionMenuMessage = null
                            scope.launch { snackbarHostState.showSnackbar("Copied.") }
                        }
                    }
                    ActionRow(if (isPinned) "Unpin Message" else "Pin Message", Icons.Filled.PushPin) {
                        actionMenuMessage = null
                        scope.launch { repository.togglePinMessage(secretGroupId, msg) }
                    }
                    if (isMine && !msg.deleted && msg.messageType == "text") {
                        ActionRow("Edit Message", Icons.Filled.Edit) {
                            editingMessage = msg
                            draft = msg.text
                            actionMenuMessage = null
                        }
                    }
                    if ((isMine || isAdmin) && !msg.deleted) {
                        ActionRow("Delete Message", Icons.Filled.Delete, tint = SecretVaultColors.Danger) {
                            actionMenuMessage = null
                            scope.launch { repository.softDeleteMessage(secretGroupId, msg.id) }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { actionMenuMessage = null }) {
                    Text("Close", color = SecretVaultColors.TextSecondary)
                }
            }
        )
    }

    // Full-screen image preview
    previewImageB64?.let { b64 ->
        val bmp = remember(b64) {
            runCatching {
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()
        }
        Dialog(onDismissRequest = { previewImageB64 = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black).clickable { previewImageB64 = null },
                contentAlignment = Alignment.Center
            ) {
                if (bmp != null) {
                    Image(bitmap = bmp.asImageBitmap(), contentDescription = "Photo preview", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                }
                IconButton(
                    onClick = { previewImageB64 = null },
                    modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                }
            }
        }
    }

    if (showManageDialog && group != null) {
        SecretSubGroupManageDialog(
            group = group!!,
            currentUserId = currentUserId,
            memberNamesByUid = memberNamesByUid,
            memberPhotosByUid = memberPhotosByUid,
            pendingRequests = pendingRequests,
            messages = messages,
            repository = repository,
            onDismiss = { showManageDialog = false },
            onShowMessage = { msgText -> scope.launch { snackbarHostState.showSnackbar(msgText) } },
            onGroupExitedOrDeleted = {
                showManageDialog = false
                onBack()
            },
            onOpenVaultHub = {
                showManageDialog = false
                onOpenVaultHub()
            }
        )
    }

    pendingDeleteGroup?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteGroup = null },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            containerColor = SecretVaultColors.Surface,
            title = { Text("Delete Permanently?", color = SecretVaultColors.TextPrimary) },
            text = {
                Text(
                    "This permanently deletes \"${target.groupName}\" and releases its code.",
                    color = SecretVaultColors.TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteGroup = null
                        scope.launch {
                            repository.deleteSecretSubGroup(target)
                                .onSuccess { onBack() }
                                .onFailure { snackbarHostState.showSnackbar(it.localizedMessage ?: "Delete failed.") }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SecretVaultColors.Danger)
                ) { Text("Delete", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteGroup = null }) {
                    Text("Cancel", color = SecretVaultColors.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun ActionRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color = SecretVaultColors.TextPrimary,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, color = tint, fontSize = 14.sp)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SecretMessageBubble(
    message: SecretSubGroupMessage,
    isMine: Boolean,
    translatedText: String?,
    showSeenByInline: Boolean,
    seenByNames: List<String>,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onReact: (String) -> Unit,
    onHideTranslation: () -> Unit
) {
    val timeText = remember(message.createdAt) {
        val d = message.createdAt?.toDate() ?: return@remember ""
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(d)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isMine) 16.dp else 4.dp,
                bottomEnd = if (isMine) 4.dp else 16.dp
            ),
            color = if (isMine) SecretVaultColors.MyBubble else SecretVaultColors.OtherBubble,
            border = BorderStroke(
                1.dp,
                if (isMine) SecretVaultColors.Emerald.copy(alpha = 0.45f) else SecretVaultColors.CardBorder
            ),
            modifier = Modifier
                .widthIn(max = 300.dp)
                .combinedClickable(onClick = onTap, onLongClick = onLongPress)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (!isMine) {
                    Text(
                        text = message.senderName.ifBlank { "Member" },
                        color = SecretVaultColors.EmeraldBright,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                    Spacer(Modifier.height(2.dp))
                }

                if (message.replyToText.isNotBlank() && !message.deleted) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.25f),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 5.dp)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                            Text(message.replyToSenderName, color = SecretVaultColors.EmeraldBright, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text(message.replyToText, color = SecretVaultColors.TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                if (message.deleted) {
                    Text(
                        text = "This message was deleted",
                        color = SecretVaultColors.TextSecondary,
                        fontStyle = FontStyle.Italic,
                        fontSize = 13.sp
                    )
                } else {
                    when (message.messageType) {
                        "image" -> {
                            val bmp = remember(message.id, message.thumbBase64, message.mediaBase64) {
                                runCatching {
                                    val src = message.thumbBase64.ifBlank { message.mediaBase64 }
                                    val bytes = Base64.decode(src, Base64.DEFAULT)
                                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                }.getOrNull()
                            }
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(170.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                            } else {
                                Text(message.text, color = SecretVaultColors.TextPrimary, fontSize = 13.sp)
                            }
                        }
                        "voice" -> {
                            SecretVoicePlayerRow(message = message)
                        }
                        "file", "document" -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Description, contentDescription = null, tint = SecretVaultColors.EmeraldBright, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = message.fileName.ifBlank { message.text },
                                    color = SecretVaultColors.TextPrimary,
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        else -> {
                            Text(
                                text = message.text,
                                color = SecretVaultColors.TextPrimary,
                                fontSize = 14.sp,
                                lineHeight = 19.sp
                            )
                        }
                    }

                    if (!translatedText.isNullOrBlank()) {
                        Spacer(Modifier.height(5.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.Black.copy(alpha = 0.25f)
                        ) {
                            Column(modifier = Modifier.padding(7.dp)) {
                                Text("AI Translation: $translatedText", color = SecretVaultColors.EmeraldBright, fontSize = 12.sp)
                                Text(
                                    "Hide",
                                    color = SecretVaultColors.TextSecondary,
                                    fontSize = 10.sp,
                                    modifier = Modifier.clickable(onClick = onHideTranslation).padding(top = 2.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(3.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (message.pinnedByUids.isNotEmpty()) {
                        Icon(Icons.Filled.PushPin, contentDescription = "Pinned", tint = SecretVaultColors.EmeraldBright, modifier = Modifier.size(11.dp))
                    }
                    if (message.edited && !message.deleted) {
                        Text("edited", color = SecretVaultColors.TextSecondary, fontSize = 9.sp, fontStyle = FontStyle.Italic)
                    }
                    Text(timeText, color = SecretVaultColors.TextSecondary, fontSize = 10.sp)
                }
            }
        }

        // Reaction pills
        if (message.reactions.isNotEmpty() && !message.deleted) {
            val grouped = message.reactions.values.groupingBy { it }.eachCount()
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 3.dp)
            ) {
                grouped.forEach { (emoji, count) ->
                    Surface(
                        onClick = { onReact(emoji) },
                        shape = RoundedCornerShape(10.dp),
                        color = SecretVaultColors.Surface,
                        border = BorderStroke(1.dp, SecretVaultColors.CardBorder)
                    ) {
                        Text(
                            text = if (count > 1) "$emoji $count" else emoji,
                            color = SecretVaultColors.TextPrimary,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        // Single-tap inline Read Receipt pill
        AnimatedVisibility(visible = showSeenByInline && !message.deleted) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = SecretVaultColors.Surface,
                border = BorderStroke(1.dp, SecretVaultColors.Emerald.copy(alpha = 0.4f)),
                modifier = Modifier.padding(top = 3.dp)
            ) {
                Text(
                    text = if (seenByNames.isNotEmpty()) {
                        "Seen by (${seenByNames.size}): ${seenByNames.joinToString(", ")}"
                    } else {
                        "Not seen yet"
                    },
                    color = SecretVaultColors.EmeraldBright,
                    fontSize = 10.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun SecretVoicePlayerRow(message: SecretSubGroupMessage) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isPlaying by remember(message.id) { mutableStateOf(false) }
    var speed by remember(message.id) { mutableFloatStateOf(1f) }
    var player by remember(message.id) { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(message.id) {
        onDispose {
            runCatching { player?.stop(); player?.release() }
            player = null
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IconButton(
            onClick = {
                if (isPlaying) {
                    runCatching { player?.pause() }
                    isPlaying = false
                } else {
                    scope.launch {
                        val existing = player
                        if (existing != null) {
                            runCatching { existing.start(); isPlaying = true }
                            return@launch
                        }
                        val file = VoiceNoteRecorder.getPlayableVoiceFile(
                            context = context,
                            messageId = message.id,
                            mediaBase64 = message.mediaBase64,
                            mimeType = message.mediaMimeType,
                            localMediaUri = ""
                        ) ?: return@launch
                        runCatching {
                            val mp = MediaPlayer().apply {
                                setDataSource(file.absolutePath)
                                prepare()
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                    playbackParams = PlaybackParams().setSpeed(speed)
                                }
                                setOnCompletionListener { isPlaying = false }
                                start()
                            }
                            player = mp
                            isPlaying = true
                        }
                    }
                }
            }
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(SecretVaultColors.Emerald),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = Color(0xFF04261B)
                )
            }
        }
        val secs = (message.mediaDurationMs / 1000L).coerceAtLeast(1L)
        Text("Voice • ${secs}s", color = SecretVaultColors.TextPrimary, fontSize = 13.sp)
        Surface(
            onClick = {
                speed = when (speed) {
                    1f -> 1.5f
                    1.5f -> 2f
                    else -> 1f
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    runCatching {
                        player?.let { if (it.isPlaying) it.playbackParams = PlaybackParams().setSpeed(speed) }
                    }
                }
            },
            shape = RoundedCornerShape(8.dp),
            color = SecretVaultColors.EmeraldSoft
        ) {
            Text(
                text = if (speed == 1.5f) "1.5x" else "${speed.toInt()}x",
                color = SecretVaultColors.EmeraldBright,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
            )
        }
    }
}
