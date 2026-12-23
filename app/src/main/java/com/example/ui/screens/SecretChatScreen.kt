package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.net.Uri
import android.view.WindowManager
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Videocam
import com.example.R
import com.example.media.VoiceNoteRecorder
import com.example.model.CallKind
import com.example.secret.DecryptedSecretMessage
import com.example.ui.components.BlinkingEyeSeenIcon
import com.example.ui.components.SwipeToReplyBox
import com.example.ui.components.formatMessageTimeOnly
import com.example.viewmodel.SecretChatViewModel
import com.example.viewmodel.SecretVaultEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val VaultBgTop = Color(0xFF111C33)
private val VaultBgBottom = Color(0xFF192846)
private val VaultSurface = Color(0xFF1D3052)
private val VaultAccent = Color(0xFF2CE0D5)
private val VaultOwnBubble = Color(0xFF145E6E)
private val VaultPeerBubble = Color(0xFF243758)
private val VaultBorder = Color(0xFF314970)
private val VaultMutedText = Color(0xFFB4C6DF)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecretChatScreen(
    currentUserId: String,
    viewModel: SecretChatViewModel,
    onOpenSecretCall: (String) -> Unit = {},
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    val isLocked by viewModel.isLocked.collectAsStateWithLifecycle()
    val peerTitle by viewModel.peerTitle.collectAsStateWithLifecycle()
    val isOwner by viewModel.isOwner.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val isSending by viewModel.isSending.collectAsStateWithLifecycle()
    val draftText by viewModel.draftText.collectAsStateWithLifecycle()
    val replyingTo by viewModel.replyingTo.collectAsStateWithLifecycle()
    val isStartingCall by viewModel.isStartingCall.collectAsStateWithLifecycle()

    var showMoreMenu by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showResetPasswordDialog by remember { mutableStateOf(false) }
    var viewingImageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var viewingVideoFile by remember { mutableStateOf<File?>(null) }
    var playingVoiceId by remember { mutableStateOf<String?>(null) }
    var activeMediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isDecryptingMedia by remember { mutableStateOf(false) }
    var hasExited by remember { mutableStateOf(false) }
    var isExternalPickerActive by remember { mutableStateOf(false) }
    var showPrivacyVeil by remember { mutableStateOf(false) }

    val voiceRecorder = remember(context) { VoiceNoteRecorder(context) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var recordingElapsedMs by remember { mutableLongStateOf(0L) }

    fun exitOnce() {
        if (!hasExited) {
            hasExited = true
            onExit()
        }
    }

    fun stopVoicePlayback() {
        runCatching {
            activeMediaPlayer?.stop()
            activeMediaPlayer?.release()
        }
        activeMediaPlayer = null
        playingVoiceId = null
    }

    fun lockAndExit() {
        stopVoicePlayback()
        voiceRecorder.stopAndDiscard()
        viewModel.lockNow(context)
        exitOnce()
    }

    // Rule #8: Auto-lock on hardware/gesture Back press
    BackHandler { lockAndExit() }

    // FLAG_SECURE is managed centrally by MainActivity from PrivacySecurityStore to prevent desync.
    DisposableEffect(context) {
        onDispose {
            stopVoicePlayback()
            voiceRecorder.stopAndDiscard()
            viewModel.lockNow(context)
        }
    }

    // Auto-lock on backgrounding (skipping transient photo/video/file picker & mic prompts).
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    if (!isExternalPickerActive) {
                        showPrivacyVeil = true
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    showPrivacyVeil = false
                    isExternalPickerActive = false
                }
                Lifecycle.Event.ON_STOP -> {
                    if (!isExternalPickerActive) {
                        lockAndExit()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                SecretVaultEvent.ForceLocked -> {
                    stopVoicePlayback()
                    exitOnce()
                }
                is SecretVaultEvent.Toast -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    LaunchedEffect(isLocked) {
        if (isLocked) {
            exitOnce()
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    LaunchedEffect(isRecordingVoice) {
        while (isRecordingVoice) {
            recordingElapsedMs = voiceRecorder.elapsedMs()
            delay(200L)
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        isExternalPickerActive = false
        if (uri != null) viewModel.sendImageUri(context, uri)
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        isExternalPickerActive = false
        if (uri != null) viewModel.sendVideoUri(context, uri)
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        isExternalPickerActive = false
        if (uri != null) viewModel.sendFileUri(context, uri)
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        isExternalPickerActive = false
        if (granted) {
            voiceRecorder.startRecording()
                .onSuccess { isRecordingVoice = true }
                .onFailure { scope.launch { snackbarHostState.showSnackbar(it.localizedMessage ?: "Mic error") } }
        } else {
            scope.launch { snackbarHostState.showSnackbar("Microphone permission is needed for voice messages.") }
        }
    }

    fun startVoice() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            voiceRecorder.startRecording()
                .onSuccess { isRecordingVoice = true }
                .onFailure { scope.launch { snackbarHostState.showSnackbar(it.localizedMessage ?: "Mic error") } }
        } else {
            isExternalPickerActive = true
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun handleMediaOpen(msg: DecryptedSecretMessage) {
        if (isDecryptingMedia) return
        scope.launch {
            isDecryptingMedia = true
            val file = viewModel.decryptMediaFile(context, msg)
            isDecryptingMedia = false
            if (file == null) {
                snackbarHostState.showSnackbar("Could not decrypt media.")
                return@launch
            }
            when (msg.mediaType) {
                "image" -> {
                    val bmp = withContext(Dispatchers.IO) {
                        runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
                    }
                    if (bmp != null) {
                        viewingImageBitmap = bmp
                    } else {
                        snackbarHostState.showSnackbar("Could not open image.")
                    }
                }
                "video" -> viewingVideoFile = file
                "voice" -> {
                    if (playingVoiceId == msg.id) {
                        stopVoicePlayback()
                    } else {
                        stopVoicePlayback()
                        runCatching {
                            val mp = MediaPlayer().apply {
                                setDataSource(file.absolutePath)
                                setOnCompletionListener { stopVoicePlayback() }
                                prepare()
                                start()
                            }
                            activeMediaPlayer = mp
                            playingVoiceId = msg.id
                        }.onFailure {
                            snackbarHostState.showSnackbar("Could not play voice note.")
                        }
                    }
                }
                "file" -> {
                    isExternalPickerActive = true
                    openDecryptedFileExternally(context, file, msg.mimeType) { err ->
                        isExternalPickerActive = false
                        scope.launch { snackbarHostState.showSnackbar(err) }
                    }
                }
            }
        }
    }

    Scaffold(
        containerColor = VaultBgTop,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = VaultSurface,
                    titleContentColor = Color.White,
                    navigationIconContentColor = VaultAccent,
                    actionIconContentColor = Color.White
                ),
                navigationIcon = {
                    IconButton(
                        onClick = { lockAndExit() },
                        modifier = Modifier.testTag("secret_back_lock_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.secret_lock_exit_cd)
                        )
                    }
                },
                title = {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Security,
                                contentDescription = null,
                                tint = VaultAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = peerTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = stringResource(R.string.secret_chat_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = VaultAccent
                        )
                    }
                },
                actions = {
                    IconButton(
                        enabled = !isStartingCall,
                        onClick = {
                            isExternalPickerActive = true
                            viewModel.startSecretCall(CallKind.AUDIO) { callId ->
                                onOpenSecretCall(callId)
                            }
                        },
                        modifier = Modifier.testTag("secret_audio_call_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Call,
                            contentDescription = "Private audio call",
                            tint = VaultAccent
                        )
                    }
                    IconButton(
                        enabled = !isStartingCall,
                        onClick = {
                            isExternalPickerActive = true
                            viewModel.startSecretCall(CallKind.VIDEO) { callId ->
                                onOpenSecretCall(callId)
                            }
                        },
                        modifier = Modifier.testTag("secret_video_call_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Videocam,
                            contentDescription = "Private video call",
                            tint = VaultAccent
                        )
                    }
                    IconButton(
                        onClick = { lockAndExit() },
                        modifier = Modifier.testTag("secret_lock_now_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = stringResource(R.string.secret_lock_now_cd),
                            tint = VaultAccent
                        )
                    }
                    if (isOwner) {
                        Box {
                            IconButton(
                                onClick = { showMoreMenu = true },
                                modifier = Modifier.testTag("secret_more_menu_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = stringResource(R.string.secret_more_options_cd)
                                )
                            }
                            DropdownMenu(
                                expanded = showMoreMenu,
                                onDismissRequest = { showMoreMenu = false },
                                shape = com.example.ui.theme.AppPopupShape.Menu
                            ) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null) },
                                    text = { Text(stringResource(R.string.secret_change_password)) },
                                    onClick = {
                                        showMoreMenu = false
                                        showChangePasswordDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Filled.LockReset, contentDescription = null) },
                                    text = { Text(stringResource(R.string.secret_reset_password)) },
                                    onClick = {
                                        showMoreMenu = false
                                        showResetPasswordDialog = true
                                    }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(VaultBgTop, VaultBgBottom)))
                .padding(innerPadding)
                .imePadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (isDecryptingMedia) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(VaultSurface)
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = VaultAccent,
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = stringResource(R.string.secret_decrypting_media),
                            color = VaultMutedText,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        isLoading -> {
                            CircularProgressIndicator(
                                color = VaultAccent,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                        messages.isEmpty() -> {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(horizontal = 32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    color = VaultAccent.copy(alpha = 0.14f),
                                    shape = CircleShape,
                                    modifier = Modifier.size(64.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.Lock,
                                            contentDescription = null,
                                            tint = VaultAccent,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.secret_empty_title),
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = stringResource(R.string.secret_empty_body),
                                    color = VaultMutedText,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        else -> {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(
                                    items = messages,
                                    key = { it.id },
                                    contentType = { it.mediaType }
                                ) { msg ->
                                    val isMine = msg.senderId == currentUserId
                                    val isSeen = isMine && msg.readByUids.any { it != currentUserId }
                                    SwipeToReplyBox(
                                        enabled = !msg.deleted && !msg.decryptionFailed,
                                        iconTint = VaultBgTop,
                                        badgeColor = VaultAccent,
                                        onReply = { viewModel.setReplyTarget(msg) }
                                    ) {
                                        SecretMessageBubble(
                                            msg = msg,
                                            isMine = isMine,
                                            isSeen = isSeen,
                                            isPlayingVoice = playingVoiceId == msg.id,
                                            onOpenMedia = { handleMediaOpen(msg) },
                                            onDelete = if (isMine) { { viewModel.deleteMessage(msg) } } else null
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Private Reply Preview Banner
                replyingTo?.let { target ->
                    Surface(
                        color = VaultSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(30.dp)
                                    .background(VaultAccent, RoundedCornerShape(2.dp))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Replying to ${target.senderName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = VaultAccent,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = when (target.mediaType) {
                                        "image" -> "📷 Photo"
                                        "video" -> "🎥 Video"
                                        "voice" -> "🎤 Voice message"
                                        "file" -> "📎 ${target.fileName.ifBlank { "File" }}"
                                        else -> target.text.substringAfter("» ", target.text)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = VaultMutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { viewModel.setReplyTarget(null) },
                                modifier = Modifier.testTag("secret_cancel_reply_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Cancel reply",
                                    tint = VaultMutedText
                                )
                            }
                        }
                    }
                }

                // Composer bar
                Surface(
                    color = VaultSurface,
                    tonalElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    if (isRecordingVoice) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    voiceRecorder.stopAndDiscard()
                                    isRecordingVoice = false
                                },
                                modifier = Modifier.testTag("secret_voice_cancel")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Cancel", tint = Color(0xFFFF6B6B))
                            }
                            Text(
                                text = "● ${formatDurationMs(recordingElapsedMs)}",
                                color = Color(0xFFFF6B6B),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                onClick = {
                                    isRecordingVoice = false
                                    voiceRecorder.stopAndPrepare()
                                        .onSuccess { viewModel.sendVoicePrepared(it) }
                                        .onFailure {
                                            scope.launch { snackbarHostState.showSnackbar(it.localizedMessage ?: "Recording too short") }
                                        }
                                },
                                shape = CircleShape,
                                color = VaultAccent,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("secret_voice_send")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Send voice",
                                        tint = VaultBgTop
                                    )
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = { showAttachSheet = true },
                                enabled = !isSending,
                                modifier = Modifier.testTag("secret_attach_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AttachFile,
                                    contentDescription = stringResource(R.string.chat_attach_media_cd),
                                    tint = VaultAccent
                                )
                            }

                            TextField(
                                value = draftText,
                                onValueChange = viewModel::updateDraft,
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.secret_composer_hint),
                                        color = VaultMutedText
                                    )
                                },
                                maxLines = 4,
                                colors = TextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    cursorColor = VaultAccent,
                                    focusedContainerColor = VaultBgBottom,
                                    unfocusedContainerColor = VaultBgBottom,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent
                                ),
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("secret_composer_input")
                            )

                            if (draftText.trim().isNotBlank()) {
                                Surface(
                                    onClick = { viewModel.sendText() },
                                    enabled = !isSending,
                                    shape = CircleShape,
                                    color = VaultAccent,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("secret_send_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (isSending) {
                                            CircularProgressIndicator(
                                                color = VaultBgTop,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Send,
                                                contentDescription = stringResource(R.string.chat_send_cd),
                                                tint = VaultBgTop
                                            )
                                        }
                                    }
                                }
                            } else {
                                Surface(
                                    onClick = { startVoice() },
                                    enabled = !isSending,
                                    shape = CircleShape,
                                    color = VaultAccent.copy(alpha = 0.2f),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("secret_mic_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.Mic,
                                            contentDescription = "Record voice",
                                            tint = VaultAccent
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAttachSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAttachSheet = false },
            shape = com.example.ui.theme.AppPopupShape.Sheet,
            containerColor = VaultSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.secret_attach_title),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                VaultAttachRow(
                    icon = Icons.Filled.PhotoLibrary,
                    label = stringResource(R.string.secret_attach_image),
                    onClick = {
                        showAttachSheet = false
                        isExternalPickerActive = true
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                )
                VaultAttachRow(
                    icon = Icons.Filled.VideoLibrary,
                    label = stringResource(R.string.secret_attach_video),
                    onClick = {
                        showAttachSheet = false
                        isExternalPickerActive = true
                        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    }
                )
                VaultAttachRow(
                    icon = Icons.AutoMirrored.Filled.InsertDriveFile,
                    label = stringResource(R.string.secret_attach_file),
                    onClick = {
                        showAttachSheet = false
                        isExternalPickerActive = true
                        filePicker.launch(arrayOf("*/*"))
                    }
                )
            }
        }
    }

    if (showChangePasswordDialog) {
        SecretPinChangeDialog(
            title = stringResource(R.string.secret_change_password),
            requireCurrentPin = true,
            warningText = stringResource(R.string.secret_change_pw_hint),
            onDismiss = { showChangePasswordDialog = false },
            onSubmit = { currentPin, newPin ->
                viewModel.changePassword(context, currentPin, newPin) { ok, msg ->
                    showChangePasswordDialog = false
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                }
            }
        )
    }

    if (showResetPasswordDialog) {
        SecretPinChangeDialog(
            title = stringResource(R.string.secret_reset_password),
            requireCurrentPin = false,
            warningText = stringResource(R.string.secret_reset_pw_warning),
            onDismiss = { showResetPasswordDialog = false },
            onSubmit = { _, newPin ->
                viewModel.resetPassword(context, newPin) { ok, msg ->
                    showResetPasswordDialog = false
                    if (ok) {
                        exitOnce()
                    } else {
                        scope.launch { snackbarHostState.showSnackbar(msg) }
                    }
                }
            }
        )
    }

    viewingImageBitmap?.let { bmp ->
        Dialog(
            onDismissRequest = { viewingImageBitmap = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Secret Image",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                IconButton(
                    onClick = { viewingImageBitmap = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                }
            }
        }
    }

    viewingVideoFile?.let { file ->
        Dialog(
            onDismissRequest = { viewingVideoFile = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoPath(file.absolutePath)
                            setOnPreparedListener { mp ->
                                mp.isLooping = true
                                start()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
                IconButton(
                    onClick = { viewingVideoFile = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                }
            }
        }
    }

    if (showPrivacyVeil) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(VaultBgTop, VaultBgBottom))),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = VaultAccent,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = "Secret Chat Locked",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun SecretMessageBubble(
    msg: DecryptedSecretMessage,
    isMine: Boolean,
    isSeen: Boolean,
    isPlayingVoice: Boolean,
    onOpenMedia: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val bubbleColor = if (isMine) VaultOwnBubble else VaultPeerBubble
    val arrangement = if (isMine) Arrangement.End else Arrangement.Start
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = arrangement
    ) {
        Surface(
            color = bubbleColor,
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isMine) 18.dp else 4.dp,
                bottomEnd = if (isMine) 4.dp else 18.dp
            ),
            border = BorderStroke(1.dp, VaultBorder),
            modifier = Modifier.widthIn(max = 290.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (msg.decryptionFailed) {
                    Text(
                        text = stringResource(R.string.secret_decrypt_failed),
                        color = Color(0xFFFFB74D),
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    when (msg.mediaType) {
                        "image" -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(VaultBgBottom)
                                    .clickable(onClick = onOpenMedia),
                                contentAlignment = Alignment.Center
                            ) {
                                if (msg.thumbBitmap != null) {
                                    Image(
                                        bitmap = msg.thumbBitmap.asImageBitmap(),
                                        contentDescription = "Encrypted Image",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = VaultAccent)
                                }
                            }
                        }
                        "video" -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(VaultBgBottom)
                                    .clickable(onClick = onOpenMedia),
                                contentAlignment = Alignment.Center
                            ) {
                                if (msg.thumbBitmap != null) {
                                    Image(
                                        bitmap = msg.thumbBitmap.asImageBitmap(),
                                        contentDescription = "Encrypted Video",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Surface(color = Color.Black.copy(alpha = 0.6f), shape = CircleShape) {
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = "Play video",
                                        tint = Color.White,
                                        modifier = Modifier
                                            .padding(10.dp)
                                            .size(28.dp)
                                    )
                                }
                                if (msg.durationMs > 0L) {
                                    Text(
                                        text = formatDurationMs(msg.durationMs),
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(6.dp)
                                            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        "voice" -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.Black.copy(alpha = 0.2f))
                                    .clickable(onClick = onOpenMedia)
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPlayingVoice) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                    contentDescription = if (isPlayingVoice) "Stop" else "Play",
                                    tint = VaultAccent
                                )
                                Text(
                                    text = "Voice • ${formatDurationMs(msg.durationMs)}",
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        "file" -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.Black.copy(alpha = 0.25f))
                                    .clickable(onClick = onOpenMedia)
                                    .padding(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.InsertDriveFile,
                                    contentDescription = "File",
                                    tint = VaultAccent
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = msg.fileName.ifBlank { "Secret File" },
                                        color = Color.White,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatBytesLabel(msg.fileSizeBytes),
                                        color = VaultMutedText,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }

                    if (msg.text.isNotBlank()) {
                        Text(
                            text = msg.text,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (onDelete != null) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "Delete",
                            tint = VaultMutedText.copy(alpha = 0.7f),
                            modifier = Modifier
                                .size(14.dp)
                                .clickable { showDeleteConfirm = true }
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                    }
                    Text(
                        text = formatMessageTimeOnly(msg.createdAt),
                        color = VaultMutedText,
                        style = MaterialTheme.typography.labelSmall
                    )
                    if (isMine && isSeen) {
                        BlinkingEyeSeenIcon(tint = VaultAccent, size = 16.dp)
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            title = { Text(stringResource(R.string.secret_delete_title)) },
            text = { Text(stringResource(R.string.secret_delete_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDelete()
                }) {
                    Text(stringResource(R.string.secret_delete_label), color = Color(0xFFE53935))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.cancel_button))
                }
            }
        )
    }
}

@Composable
private fun VaultAttachRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = VaultBgBottom,
        shape = RectangleShape,
        border = BorderStroke(1.dp, VaultBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = VaultAccent)
            Text(text = label, color = Color.White, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun SecretPinChangeDialog(
    title: String,
    requireCurrentPin: Boolean,
    warningText: String,
    onDismiss: () -> Unit,
    onSubmit: (currentPin: String, newPin: String) -> Unit
) {
    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = com.example.ui.theme.AppPopupShape.Dialog,
        containerColor = VaultSurface,
        titleContentColor = Color.White,
        textContentColor = VaultMutedText,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text = warningText, style = MaterialTheme.typography.bodySmall, color = VaultMutedText)
                if (requireCurrentPin) {
                    OutlinedTextField(
                        value = currentPin,
                        onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) currentPin = it },
                        label = { Text("Current 4-digit PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = VaultAccent,
                            unfocusedBorderColor = VaultBorder
                        )
                    )
                }
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) newPin = it },
                    label = { Text("New 4-digit PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = VaultAccent,
                        unfocusedBorderColor = VaultBorder
                    )
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) confirmPin = it },
                    label = { Text("Confirm 4-digit PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = VaultAccent,
                        unfocusedBorderColor = VaultBorder
                    )
                )
                errorText?.let {
                    Text(it, color = Color(0xFFFF6B6B), style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = VaultAccent, contentColor = VaultBgTop),
                onClick = {
                    when {
                        requireCurrentPin && currentPin.length != 4 -> errorText = "Enter your current 4-digit PIN"
                        newPin.length != 4 -> errorText = "New PIN must be exactly 4 digits"
                        newPin != confirmPin -> errorText = "PINs do not match"
                        else -> onSubmit(currentPin, newPin)
                    }
                }
            ) {
                Text(stringResource(R.string.save_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel_button), color = VaultMutedText)
            }
        }
    )
}

private fun openDecryptedFileExternally(
    context: Context,
    file: File,
    mimeType: String,
    onError: (String) -> Unit
) {
    runCatching {
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, file.name))
    }.onFailure {
        onError("No app found to open this file.")
    }
}

private fun formatDurationMs(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%d:%02d".format(mins, secs)
}

private fun formatBytesLabel(bytes: Long): String = when {
    bytes >= 1_000_000L -> "%.1f MB".format(bytes / 1_000_000f)
    bytes >= 1_000L -> "${bytes / 1_000L} KB"
    else -> "$bytes B"
}
