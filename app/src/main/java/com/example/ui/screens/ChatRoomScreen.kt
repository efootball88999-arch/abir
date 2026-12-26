package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowRight
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.ai.ChatAiTranslator
import com.example.secretsubgroup.GroupCodeChangeResult
import com.example.secretsubgroup.GroupDeleteVerifyResult
import com.example.secretsubgroup.GroupSecretCommand
import com.example.secretsubgroup.SecretCodeValidator
import com.example.secretsubgroup.SecretGroupJoinOutcome
import com.example.secretsubgroup.SecretSubGroup
import com.example.secretsubgroup.SecretSubGroupRepository
import com.example.media.MediaAttachmentHelper
import com.example.media.MediaDownloadHelper
import com.example.media.MediaHint
import com.example.media.VoiceNoteRecorder
import com.example.model.CallKind
import com.example.model.Chat
import com.example.model.ChatKind
import com.example.model.ChatMessage
import com.example.model.UiState
import com.example.model.UserHandle
import com.example.model.formatLastActiveLabel
import com.example.reactions.ReactionSoundEngine
import com.example.model.Contact
import com.example.notifications.PipNotificationHelper
import com.example.settings.AppSettingsStore
import com.example.settings.ChatAppearanceConfig
import com.example.settings.ChatCustomizationStore
import com.example.settings.ChatListsStore
import com.example.settings.ChatTranslateLanguage
import com.example.settings.ChatWallpaperStore
import com.example.settings.ChatWallpaperTheme
import com.example.settings.ReactionSettingsStore
import com.example.ui.components.AddToListDialog
import com.example.ui.components.CreateGroupBottomSheet
import com.example.ui.components.DisappearingMessagesDialog
import com.example.ui.components.ReportChatDialog
import com.example.ui.components.BartaAvatar
import com.example.ui.components.BlinkingEyeSeenIcon
import com.example.ui.components.CreatePollDialog
import com.example.ui.components.EmojiReactionBar
import com.example.ui.components.ForwardMessageSheet
import com.example.ui.components.FullScreenMediaViewerDialog
import com.example.ui.components.MediaPreviewSendDialog
import com.example.ui.components.MessageReactionPills
import com.example.ui.components.MessageVoiceReader
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Share
import com.example.media.DownloadState
import com.example.settings.MediaUploadQuality
import com.example.ui.components.PollMessageBubble
import com.example.ui.components.ReactionAnimationOverlay
import com.example.ui.components.ReactionBurstEvent
import com.example.ui.components.StyledBubbleContainer
import com.example.ui.components.VoiceMessageBubble
import com.example.ui.components.fileIconForMimeOrName
import com.example.ui.components.formatMessageFullDateTime
import com.example.ui.components.formatMessageTimeOnly
import com.example.ui.components.resolveBubbleVisuals
import com.example.ui.components.SwipeToReplyBox
import com.example.ui.components.VoiceReviewTranslateDialog
import com.example.ui.components.toVerticalAlignment
import com.example.ui.components.EditHistoryDialog
import com.example.ui.components.GroupAiAssistantSheet
import com.example.ui.components.GroupAiResultDialog
import com.example.ui.components.GroupRichCardBubble
import com.example.ui.components.MentionSuggestionBar
import com.example.ui.components.PhotoEditorDialog
import com.example.ui.components.PinnedGroupBanner
import com.example.ui.components.ReadByAndReactionsDialog
import com.example.ui.components.RichPollBuilderDialog
import com.example.ui.components.ScheduleMessageDialog
import com.example.ui.components.SmartReplyChipBar
import com.example.ui.components.ThreadRepliesSheet
import com.example.group.GroupCodecPrefixes
import com.example.group.GroupStores
import com.example.group.MentionHelper
import com.example.group.readableGroupPreview
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.example.effects.MessageBubbleBoundsRegistry
import com.example.effects.MessageEffectCodec
import com.example.effects.MessageEffectEvent
import com.example.effects.MessageEffectOverlay
import com.example.effects.MessageEffectRevealState
import com.example.effects.MessageEffectSoundEngine
import com.example.effects.MessageEffectsStore
import com.example.ui.theme.LocalBartaColors
import com.example.viewmodel.ChatViewModel
import com.example.viewmodel.SecretUiPrompt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatRoomScreen(
    currentUserId: String,
    viewModel: ChatViewModel,
    forwardTargetChats: List<Chat> = emptyList(),
    isPeerOnline: Boolean = false,
    peerLastSeenMillis: Long = 0L,
    peerPhotoBase64: String = "",
    peerHandlesByUid: Map<String, UserHandle> = emptyMap(),
    myDisplayName: String = "You",
    myAvatarColorHex: String = "#4F46E5",
    myPhotoBase64: String = "",
    isPeerBlocked: Boolean = false,
    onUnblockPeer: () -> Unit = {},
    onBlockPeer: (targetUid: String, displayName: String, handle: String, avatarColorHex: String) -> Unit = { _, _, _, _ -> },
    onReportPeer: suspend (targetUid: String, chatId: String, reason: String, details: String, alsoBlock: Boolean) -> Result<Unit> = { _, _, _, _, _ ->
        Result.failure(IllegalStateException("Reporting unavailable"))
    },
    onClearChat: suspend (Chat) -> Result<Unit> = { Result.failure(IllegalStateException("Clear chat unavailable")) },
    onCreateGroup: suspend (title: String, selectedContacts: List<Contact>) -> Result<String> = { _, _ ->
        Result.failure(IllegalStateException("Group creation unavailable"))
    },
    onBack: () -> Unit,
    onOpenCall: (String) -> Unit,
    onOpenSecretChat: (String) -> Unit = {},
    onOpenSecretSubGroups: (String) -> Unit = {},
    onOpenSecretSubGroupChat: (String) -> Unit = {},
    secretSubGroupRepository: SecretSubGroupRepository? = null,
    onOpenCustomizeChat: () -> Unit = {},
    onOpenProfileInfo: () -> Unit = {},
    onOpenMediaGallery: () -> Unit = {},
    onOpenScheduleMessage: (String) -> Unit = {},
    onRequestVideoPip: (() -> Unit)? = null,
    initialOpenSearch: Boolean = false
) {
    val context = LocalContext.current
    val chatState by viewModel.chatState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val draftText by viewModel.draftText.collectAsStateWithLifecycle()
    val replyingTo by viewModel.replyingTo.collectAsStateWithLifecycle()
    val isSending by viewModel.isSending.collectAsStateWithLifecycle()
    val isTranslating by viewModel.isTranslating.collectAsStateWithLifecycle()
    val isPreparingMedia by viewModel.isPreparingMedia.collectAsStateWithLifecycle()
    val pendingMedia by viewModel.pendingMedia.collectAsStateWithLifecycle()
    val uploadProgressPercent by viewModel.uploadProgressPercent.collectAsStateWithLifecycle()
    val appSettings by AppSettingsStore.settings.collectAsStateWithLifecycle()
    val reactionSettings by ReactionSettingsStore.settings.collectAsStateWithLifecycle()
    val globalAppearance by ChatCustomizationStore.globalConfig.collectAsStateWithLifecycle()
    val chatOverrides by ChatCustomizationStore.perChatOverrides.collectAsStateWithLifecycle()
    val foldedGroupState by viewModel.foldedGroupState.collectAsStateWithLifecycle()
    val smartReplies by viewModel.smartReplies.collectAsStateWithLifecycle()
    val groupAiState by viewModel.groupAiState.collectAsStateWithLifecycle()
    val groupStoreRev by GroupStores.revision.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val colors = LocalBartaColors.current

    var showQuickEmojiStrip by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showCreatePollDialog by remember { mutableStateOf(false) }
    var showChatMoreMenu by remember { mutableStateOf(false) }
    var showChatSubMoreMenu by remember { mutableStateOf(false) }
    var showDisappearingDialog by remember { mutableStateOf(false) }
    var showCreateGroupSheet by remember { mutableStateOf(false) }
    var isCreatingGroup by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showBlockConfirmDialog by remember { mutableStateOf(false) }
    var showClearChatDialog by remember { mutableStateOf(false) }
    var showAddToListDialog by remember { mutableStateOf(false) }
    var showWallpaperSheet by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            ChatListsStore.ensureLoaded(context)
        }
    }
    val chatLists by ChatListsStore.lists.collectAsStateWithLifecycle()
    var wallpaperScopeForBoth by remember { mutableStateOf(false) }
    var pendingWallpaperPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var localWallpaperRevision by remember { mutableLongStateOf(0L) }
    var showAiLangPicker by remember { mutableStateOf(false) }
    var translatedDialogState by remember { mutableStateOf<Pair<String, String>?>(null) }
    var isTranslatingMessageDialog by remember { mutableStateOf(false) }
    var isSearchOpen by remember(initialOpenSearch) { mutableStateOf(initialOpenSearch) }
    var messageSearchQuery by remember { mutableStateOf("") }
    var activeReactionBurst by remember { mutableStateOf<ReactionBurstEvent?>(null) }
    var activeMessageEffect by remember { mutableStateOf<MessageEffectEvent?>(null) }
    val messageEffectsConfig by MessageEffectsStore.config.collectAsStateWithLifecycle()
    val fxSeededMessageIds = remember(viewModel) { mutableSetOf<String>() }
    val messageBubbleBoundsRegistry = remember(viewModel) { MessageBubbleBoundsRegistry() }
    val messageEffectRevealState = remember(viewModel) { MessageEffectRevealState() }
    var fxInitialLoadSeeded by remember(viewModel) { mutableStateOf(false) }
    var actionTargetMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var forwardTargetMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var editingDraft by remember { mutableStateOf("") }
    var viewingMediaMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraIsVideo by remember { mutableStateOf(false) }
    var secretUnlockPrompt by remember { mutableStateOf<SecretUiPrompt?>(null) }
    var secretDeleteConfirmPrompt by remember { mutableStateOf<SecretUiPrompt.ConfirmDelete?>(null) }
    var pendingGroupDeleteTarget by remember { mutableStateOf<SecretSubGroup?>(null) }

    val voiceReader = remember(context) { MessageVoiceReader(context) }
    val playingMessageId by voiceReader.playingMessageId.collectAsStateWithLifecycle()

    DisposableEffect(voiceReader) {
        onDispose { voiceReader.release() }
    }

    val voiceRecorder = remember(context) { VoiceNoteRecorder(context) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var recordingElapsedMs by remember { mutableLongStateOf(0L) }
    val liveWaveform = remember { mutableStateListOf<Float>() }
    var pendingVoiceReview by remember { mutableStateOf<com.example.media.PreparedMedia?>(null) }
    var perChatLangOverride by remember { mutableStateOf<ChatTranslateLanguage?>(null) }
    var perChatAutoOverride by remember { mutableStateOf<Boolean?>(null) }
    var showGroupAiSheet by remember { mutableStateOf(false) }
    var threadParentMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var editHistoryMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var readInfoMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var showPhotoEditor by remember { mutableStateOf(false) }
    var hidePinnedBanner by remember { mutableStateOf(false) }
    var showSmartReplies by remember { mutableStateOf(true) }
    var expandedSeenByMessageId by remember { mutableStateOf<String?>(null) }
    var expandedTimestampMessageId by remember { mutableStateOf<String?>(null) }

    DisposableEffect(voiceRecorder) {
        onDispose {
            voiceRecorder.stopAndDiscard()
        }
    }

    LaunchedEffect(isRecordingVoice) {
        while (isRecordingVoice) {
            recordingElapsedMs = voiceRecorder.elapsedMs()
            liveWaveform.add(voiceRecorder.getAmplitudeNormalized())
            if (liveWaveform.size > 20) liveWaveform.removeAt(0)
            delay(150L)
        }
    }

    val cameraPermissionMsg = stringResource(R.string.camera_permission_needed)
    val voicePermissionMsg = stringResource(R.string.voice_permission_needed)
    val voiceTooShortMsg = stringResource(R.string.voice_too_short)
    val forwardedMsgToast = stringResource(R.string.msg_forwarded_toast)
    val savedAudioToast = stringResource(R.string.media_saved_audio_toast)
    val savedVideoToast = stringResource(R.string.media_saved_video_toast)
    val downloadFailedToast = stringResource(R.string.media_download_failed_toast)
    val aiTranslateErrorMsg = stringResource(R.string.ai_chat_translate_error)
    val wallpaperAppliedMeMsg = stringResource(R.string.wallpaper_applied_me)
    val wallpaperAppliedBothMsg = stringResource(R.string.wallpaper_applied_both)

    val wallpaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingWallpaperPhotoUri = uri
        }
    }

    LaunchedEffect(appSettings.aiChatTranslateEnabled) {
        if (appSettings.aiChatTranslateEnabled) {
            ChatAiTranslator.warmUp()
        }
    }

    fun beginVoiceRecording() {
        liveWaveform.clear()
        recordingElapsedMs = 0L
        voiceRecorder.startRecording()
            .onSuccess { isRecordingVoice = true }
            .onFailure { err ->
                isRecordingVoice = false
                scope.launch {
                    snackbarHostState.showSnackbar(err.localizedMessage ?: voicePermissionMsg)
                }
            }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            beginVoiceRecording()
        } else {
            scope.launch { snackbarHostState.showSnackbar(voicePermissionMsg) }
        }
    }

    fun requestVoiceRecord() {
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            beginVoiceRecording()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.prepareMediaUri(context, uri, MediaHint.PHOTO)
        }
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.prepareMediaUri(context, uri, MediaHint.VIDEO)
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.prepareMediaUri(context, uri, MediaHint.FILE, MediaUploadQuality.ORIGINAL)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            viewModel.prepareMediaUri(context, uri, MediaHint.PHOTO)
        }
    }

    val captureVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo()
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            viewModel.prepareMediaUri(context, uri, MediaHint.VIDEO)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val outUri = MediaAttachmentHelper.createTempCameraFileUri(context, pendingCameraIsVideo)
            pendingCameraUri = outUri
            if (pendingCameraIsVideo) {
                captureVideoLauncher.launch(outUri)
            } else {
                takePictureLauncher.launch(outUri)
            }
        } else {
            scope.launch { snackbarHostState.showSnackbar(cameraPermissionMsg) }
        }
    }

    fun launchCameraCapture(isVideo: Boolean) {
        showAttachSheet = false
        pendingCameraIsVideo = isVideo
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            val outUri = MediaAttachmentHelper.createTempCameraFileUri(context, isVideo)
            pendingCameraUri = outUri
            if (isVideo) {
                captureVideoLauncher.launch(outUri)
            } else {
                takePictureLauncher.launch(outUri)
            }
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val selfTitle = stringResource(R.string.chat_self_title)
    val copiedMsgText = stringResource(R.string.msg_copied_toast)
    val deletedPlaceholder = stringResource(R.string.chat_deleted_placeholder)

    LaunchedEffect(viewModel) {
        viewModel.errors.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.callStarted.collect { callId ->
            onOpenCall(callId)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.secretPrompt.collect { prompt ->
            when (prompt) {
                is SecretUiPrompt.SetupSuccess -> secretUnlockPrompt = prompt
                is SecretUiPrompt.UnlockReady -> secretUnlockPrompt = prompt
                is SecretUiPrompt.ConfirmDelete -> secretDeleteConfirmPrompt = prompt
                is SecretUiPrompt.Notice -> snackbarHostState.showSnackbar(prompt.text)
                is SecretUiPrompt.Error -> snackbarHostState.showSnackbar(prompt.text)
            }
        }
    }

    val activeChatForFilter = (chatState as? UiState.Success)?.data
    val currentChatIdForTr = activeChatForFilter?.id.orEmpty()
    val effectiveTranslateLang = remember(currentChatIdForTr, appSettings.aiChatTargetLang, perChatLangOverride) {
        perChatLangOverride ?: com.example.settings.PerChatTranslateStore.getLanguage(
            context,
            currentChatIdForTr,
            appSettings.aiChatTargetLang
        )
    }
    val effectiveAutoTranslate = remember(currentChatIdForTr, appSettings.aiChatTranslateEnabled, perChatAutoOverride) {
        perChatAutoOverride ?: com.example.settings.PerChatTranslateStore.isAutoEnabled(
            context,
            currentChatIdForTr,
            appSettings.aiChatTranslateEnabled
        )
    }
    val clearedCutoffMs = activeChatForFilter?.clearedAtFor(currentUserId) ?: 0L
    val isGroupChatRoom = activeChatForFilter?.kind() == ChatKind.GROUP
    val rawMessages = (messagesState as? UiState.Success)?.data.orEmpty()
    val pendingEffectRevealMessageId = if (fxInitialLoadSeeded && messageEffectsConfig.enabled) {
        rawMessages.lastOrNull()?.takeIf {
            it.id !in fxSeededMessageIds &&
                !it.deleted &&
                it.messageType != "system" &&
                it.messageType != "call"
        }?.id
    } else null
    val visibleMessages = remember(rawMessages, clearedCutoffMs) {
        val base = rawMessages.filterNot { GroupCodecPrefixes.isHiddenControlMessage(it.text) }
        if (clearedCutoffMs <= 0L) base
        else base.filter { (it.createdAt?.toDate()?.time ?: Long.MAX_VALUE) > clearedCutoffMs }
    }
    val messageList = remember(visibleMessages, messageSearchQuery, isSearchOpen) {
        val q = messageSearchQuery.trim().lowercase()
        if (!isSearchOpen || q.isBlank()) visibleMessages
        else visibleMessages.filter {
            !it.deleted && (it.text.lowercase().contains(q) || it.senderName.lowercase().contains(q) || it.fileName.lowercase().contains(q))
        }
    }
    val reversedMessages = remember(messageList) { messageList.asReversed() }
    val groupMemberNamesByUid = remember(rawMessages, peerHandlesByUid, currentUserId, myDisplayName) {
        val map = mutableMapOf<String, String>()
        rawMessages.forEach { m ->
            if (m.senderId.isNotBlank() && m.senderName.isNotBlank()) {
                map[m.senderId] = m.senderName
            }
        }
        peerHandlesByUid.forEach { (uid, h) ->
            if (h.displayName.isNotBlank()) map[uid] = h.displayName
        }
        if (currentUserId.isNotBlank()) {
            map[currentUserId] = myDisplayName.ifBlank { "You" }
        }
        map
    }

    // Draft auto-save & restore
    val draftChatId = activeChatForFilter?.id.orEmpty()
    LaunchedEffect(draftChatId) {
        if (draftChatId.isNotBlank() && draftText.isBlank()) {
            val saved = GroupStores.getDraft(context, draftChatId)
            if (saved.isNotBlank()) viewModel.updateDraft(saved)
        }
    }
    LaunchedEffect(draftChatId, draftText) {
        if (draftChatId.isNotBlank()) {
            GroupStores.saveDraft(context, draftChatId, draftText)
        }
    }

    // Track last seen message timestamp for unread summary
    LaunchedEffect(draftChatId, visibleMessages.size) {
        val latestTs = visibleMessages.lastOrNull()?.createdAt?.toDate()?.time ?: 0L
        if (draftChatId.isNotBlank() && latestTs > 0L) {
            GroupStores.setLastSeenMessageTimeMs(context, draftChatId, latestTs)
        }
    }

    // Dispatch due scheduled messages while chat is open
    val scheduledQueue = remember(draftChatId, groupStoreRev) {
        if (draftChatId.isNotBlank()) GroupStores.getScheduledMessages(context, draftChatId) else emptyList()
    }
    LaunchedEffect(draftChatId, scheduledQueue.size) {
        if (draftChatId.isBlank() || scheduledQueue.isEmpty()) return@LaunchedEffect
        while (true) {
            val now = System.currentTimeMillis()
            val due = GroupStores.getScheduledMessages(context, draftChatId).filter { it.scheduledAtMs <= now }
            due.forEach { item ->
                viewModel.sendRawGroupText(item.text)
                GroupStores.removeScheduledMessage(context, draftChatId, item.id)
            }
            delay(5_000L)
        }
    }

    // Real-time reaction delta watcher: fires animation + sound ONLY for newly added/changed peer reactions
    // after the initial snapshot is seeded (never on initial load or recomposition).
    val reactionChatKey = activeChatForFilter?.id ?: currentUserId
    val seenReactionsByMsgId = remember(reactionChatKey) { mutableMapOf<String, Map<String, String>>() }
    var reactionsSeeded by remember(reactionChatKey) { mutableStateOf(false) }
    LaunchedEffect(rawMessages, reactionSettings, reactionChatKey) {
        if (rawMessages.isEmpty()) return@LaunchedEffect
        if (!reactionsSeeded) {
            rawMessages.forEach { m -> seenReactionsByMsgId[m.id] = m.effectiveReactions() }
            reactionsSeeded = true
            return@LaunchedEffect
        }
        val newlyAddedEmojis = mutableListOf<String>()
        rawMessages.forEach { m ->
            val currentMap = m.effectiveReactions()
            val prevMap = seenReactionsByMsgId[m.id].orEmpty()
            currentMap.forEach { (reactorUid, emoji) ->
                if (reactorUid != currentUserId) {
                    val prevEmoji = prevMap[reactorUid]
                    if (prevEmoji == null || prevEmoji.replace("\uFE0F", "") != emoji.replace("\uFE0F", "")) {
                        newlyAddedEmojis.add(emoji)
                    }
                }
            }
            seenReactionsByMsgId[m.id] = currentMap
        }
        val burstEmoji = newlyAddedEmojis.lastOrNull()
        if (burstEmoji != null) {
            if (reactionSettings.animationsEnabled && reactionSettings.isEmojiEnabled(burstEmoji)) {
                activeReactionBurst = ReactionBurstEvent(emoji = burstEmoji)
            }
            if (reactionSettings.isEmojiSoundEnabled(burstEmoji)) {
                ReactionSoundEngine.playReactionSound(burstEmoji, reactionSettings, context = context)
            }
        }
    }
    val newestMessage = reversedMessages.firstOrNull()
    val newestMessageId = newestMessage?.id
    var lastSeenNewestId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(newestMessageId, isSearchOpen) {
        if (isSearchOpen || newestMessageId == null) return@LaunchedEffect
        val isInitial = lastSeenNewestId == null
        val isNewMessage = newestMessageId != lastSeenNewestId
        lastSeenNewestId = newestMessageId
        val shouldPinToNewest = isInitial ||
            (isNewMessage && (newestMessage.senderId == currentUserId || listState.firstVisibleItemIndex <= 2))
        if (shouldPinToNewest) {
            listState.scrollToItem(0)
        }
    }

    val activeChat = (chatState as? UiState.Success)?.data
    val chatTitle = activeChat?.displayTitle(currentUserId, selfTitle) ?: stringResource(R.string.brand_title_bn)
    val chatColorHex = activeChat?.displayColorHex(currentUserId) ?: "#4F46E5"
    val isPeerTyping = activeChat?.isPeerTyping(currentUserId) == true
    var nowTickMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowTickMillis = System.currentTimeMillis()
        }
    }

    val isActiveNow = activeChat?.kind() == ChatKind.DIRECT &&
        (isPeerOnline || (peerLastSeenMillis > 0L && (nowTickMillis - peerLastSeenMillis) in 0L..120_000L))
    val lastActiveText = remember(peerLastSeenMillis, nowTickMillis, isActiveNow) {
        if (isActiveNow) "Active now"
        else formatLastActiveLabel(peerLastSeenMillis, nowTickMillis)
    }

    val subtitle = when {
        isPeerTyping -> stringResource(
            R.string.chat_typing_status,
            activeChat?.typingName?.ifBlank { chatTitle } ?: chatTitle
        )
        isActiveNow -> stringResource(R.string.chat_online_status)
        activeChat?.kind() == ChatKind.DIRECT && lastActiveText.isNotBlank() -> lastActiveText
        activeChat?.kind() == ChatKind.SELF -> stringResource(R.string.chat_self_subtitle)
        activeChat?.kind() == ChatKind.GROUP -> stringResource(R.string.chat_group_members_count, activeChat.memberUids.size)
        else -> stringResource(R.string.chat_direct_subtitle)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("chat_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back)
                            )
                        }
                    },
                    title = {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onOpenProfileInfo)
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("chat_header_profile_button"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BartaAvatar(
                                name = chatTitle,
                                colorHex = chatColorHex,
                                size = 38.dp,
                                chatKind = activeChat?.kind(),
                                photoBase64 = peerPhotoBase64,
                                isOnline = isPeerOnline
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = chatTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = when {
                                            isPeerTyping -> if (colors.isDark) Color(0xFF88E8DF) else Color(0xFF745AF6)
                                            isActiveNow -> if (colors.isDark) Color(0xFF5EE89A) else Color(0xFF15803D)
                                            else -> colors.onHeaderContainer.copy(alpha = 0.78f)
                                        },
                                        fontWeight = if (isPeerTyping || isActiveNow) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val timerHours = activeChat?.disappearingHours ?: 0
                                    if (timerHours > 0) {
                                        Icon(
                                            imageVector = Icons.Filled.Timer,
                                            contentDescription = null,
                                            tint = Color(0xFF4CCDC1),
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                        }
                    },
                    actions = {
                        if (isGroupChatRoom) {
                            IconButton(
                                onClick = { showGroupAiSheet = true },
                                modifier = Modifier.testTag("group_ai_tools_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = "AI Group Tools"
                                )
                            }
                        }
                        if (activeChat != null && activeChat.kind() != ChatKind.SELF && !isPeerBlocked) {
                            IconButton(
                                onClick = { viewModel.startCall(CallKind.VIDEO) },
                                modifier = Modifier.testTag("chat_video_call_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Videocam,
                                    contentDescription = stringResource(R.string.call_video_cd)
                                )
                            }
                            IconButton(
                                onClick = { viewModel.startCall(CallKind.AUDIO) },
                                modifier = Modifier.testTag("chat_audio_call_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Call,
                                    contentDescription = stringResource(R.string.call_audio_cd)
                                )
                            }
                        }
                        Box {
                            IconButton(
                                onClick = {
                                    showChatSubMoreMenu = false
                                    showChatMoreMenu = true
                                },
                                modifier = Modifier.testTag("chat_more_menu_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = stringResource(R.string.action_more_options)
                                )
                            }
                            // Primary 3-dot menu (exact order: New group, View contact, Search,
                            // Media, links and docs, Mute notifications, Disappearing messages,
                            // Chat theme, More ▸)
                            DropdownMenu(
                                expanded = showChatMoreMenu,
                                onDismissRequest = { showChatMoreMenu = false },
                                shape = com.example.ui.theme.AppPopupShape.Menu,
                                modifier = Modifier
                                    .widthIn(min = 216.dp)
                                    .testTag("chat_more_dropdown")
                            ) {
                                val isMuted = activeChat?.isMutedBy(currentUserId) == true
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "New group",
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    },
                                    onClick = {
                                        showChatMoreMenu = false
                                        showCreateGroupSheet = true
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("chat_menu_new_group")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "View contact",
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    },
                                    onClick = {
                                        showChatMoreMenu = false
                                        onOpenProfileInfo()
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("chat_menu_view_contact")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Search",
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    },
                                    onClick = {
                                        showChatMoreMenu = false
                                        isSearchOpen = !isSearchOpen
                                        if (!isSearchOpen) messageSearchQuery = ""
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("chat_menu_search")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Media, links and docs",
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    },
                                    onClick = {
                                        showChatMoreMenu = false
                                        onOpenMediaGallery()
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("chat_menu_media_links_docs")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (isMuted) "Unmute notifications" else "Mute notifications",
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    },
                                    onClick = {
                                        showChatMoreMenu = false
                                        val target = activeChat ?: return@DropdownMenuItem
                                        viewModel.toggleMuteChat(target)
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                if (isMuted) "Notifications unmuted" else "Notifications muted"
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("chat_menu_mute_notifications")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Disappearing messages",
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    },
                                    onClick = {
                                        showChatMoreMenu = false
                                        showDisappearingDialog = true
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("chat_menu_disappearing_messages")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Chat theme",
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    },
                                    onClick = {
                                        showChatMoreMenu = false
                                        onOpenCustomizeChat()
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("chat_menu_chat_theme")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "More",
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowRight,
                                            contentDescription = "Open more options"
                                        )
                                    },
                                    onClick = {
                                        showChatMoreMenu = false
                                        showChatSubMoreMenu = true
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("chat_menu_more")
                                )
                            }

                            // "More ▸" submenu (exact order: Report, Block, Clear chat,
                            // Export chat, Add shortcut, Add to list)
                            DropdownMenu(
                                expanded = showChatSubMoreMenu,
                                onDismissRequest = { showChatSubMoreMenu = false },
                                shape = com.example.ui.theme.AppPopupShape.Menu,
                                modifier = Modifier
                                    .widthIn(min = 196.dp)
                                    .testTag("chat_more_submenu_dropdown")
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Report",
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    },
                                    onClick = {
                                        showChatSubMoreMenu = false
                                        showReportDialog = true
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("chat_submenu_report")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (isPeerBlocked) "Unblock" else "Block",
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    },
                                    onClick = {
                                        showChatSubMoreMenu = false
                                        val peerId = activeChat?.peerUidFor(currentUserId).orEmpty()
                                        if (activeChat?.kind() == ChatKind.DIRECT && peerId.isNotBlank()) {
                                            if (isPeerBlocked) {
                                                onUnblockPeer()
                                                scope.launch {
                                                    snackbarHostState.showSnackbar("$chatTitle unblocked")
                                                }
                                            } else {
                                                showBlockConfirmDialog = true
                                            }
                                        } else {
                                            onOpenProfileInfo()
                                        }
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("chat_submenu_block")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Clear chat",
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    },
                                    onClick = {
                                        showChatSubMoreMenu = false
                                        showClearChatDialog = true
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("chat_submenu_clear_chat")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Export chat",
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    },
                                    onClick = {
                                        showChatSubMoreMenu = false
                                        val msgsToExport = visibleMessages
                                        val titleCopy = chatTitle
                                        scope.launch {
                                            val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                                            val transcript = buildString {
                                                appendLine("PipVoice Chat Export: $titleCopy")
                                                appendLine("Messages: ${msgsToExport.size}")
                                                appendLine("------------------------------")
                                                msgsToExport.forEach { m ->
                                                    val time = m.createdAt?.toDate()?.let { fmt.format(it) }.orEmpty()
                                                    appendLine("[$time] ${m.senderName}: ${readableGroupPreview(m.text)}")
                                                }
                                            }
                                            val shareUri = withContext(Dispatchers.IO) {
                                                runCatching {
                                                    val dir = File(context.cacheDir, "shared_downloads")
                                                    if (!dir.exists()) dir.mkdirs()
                                                    val safeName = titleCopy.replace(Regex("[^a-zA-Z0-9_-]+"), "_")
                                                        .trim('_').ifBlank { "chat" }.take(32)
                                                    val file = File(dir, "PipVoice_${safeName}.txt")
                                                    file.writeText(transcript, Charsets.UTF_8)
                                                    FileProvider.getUriForFile(
                                                        context,
                                                        "${context.packageName}.fileprovider",
                                                        file
                                                    )
                                                }.getOrNull()
                                            }
                                            val intent = Intent(Intent.ACTION_SEND).apply {
                                                if (shareUri != null) {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_STREAM, shareUri)
                                                    putExtra(Intent.EXTRA_SUBJECT, "Chat Export - $titleCopy")
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                } else {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_SUBJECT, "Chat Export - $titleCopy")
                                                    putExtra(Intent.EXTRA_TEXT, transcript)
                                                }
                                            }
                                            runCatching {
                                                context.startActivity(Intent.createChooser(intent, "Export chat"))
                                            }.onFailure {
                                                snackbarHostState.showSnackbar("No share app available.")
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("chat_submenu_export_chat")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Add shortcut",
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    },
                                    onClick = {
                                        showChatSubMoreMenu = false
                                        val cid = activeChat?.id.orEmpty()
                                        if (cid.isBlank()) return@DropdownMenuItem
                                        if (ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
                                            val launchIntent = Intent(context, com.example.MainActivity::class.java).apply {
                                                action = Intent.ACTION_VIEW
                                                putExtra(PipNotificationHelper.EXTRA_OPEN_CHAT_ID, cid)
                                                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                            }
                                            val shortcut = ShortcutInfoCompat.Builder(context, "pipvoice_chat_$cid")
                                                .setShortLabel(chatTitle.take(24).ifBlank { "Chat" })
                                                .setLongLabel(chatTitle.take(40).ifBlank { "PipVoice Chat" })
                                                .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
                                                .setIntent(launchIntent)
                                                .build()
                                            val pinned = runCatching {
                                                ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
                                            }.getOrDefault(false)
                                            scope.launch {
                                                snackbarHostState.showSnackbar(
                                                    if (pinned) "Shortcut requested for $chatTitle"
                                                    else "Could not add shortcut on this launcher"
                                                )
                                            }
                                        } else {
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Launcher does not support pinned shortcuts")
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("chat_submenu_add_shortcut")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Add to list",
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    },
                                    onClick = {
                                        showChatSubMoreMenu = false
                                        showAddToListDialog = true
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("chat_submenu_add_to_list")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Schedule message",
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    },
                                    onClick = {
                                        showChatSubMoreMenu = false
                                        val cid = activeChat?.id.orEmpty()
                                        if (cid.isNotBlank()) onOpenScheduleMessage(cid)
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("chat_submenu_schedule_message")
                                )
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

                AnimatedVisibility(visible = isSearchOpen) {
                    Surface(color = MaterialTheme.colorScheme.surface) {
                        OutlinedTextField(
                            value = messageSearchQuery,
                            onValueChange = { messageSearchQuery = it },
                            placeholder = { Text(stringResource(R.string.search_messages_hint)) },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        messageSearchQuery = ""
                                        isSearchOpen = false
                                    }
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cancel_button))
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                                .testTag("chat_search_input")
                        )
                    }
                }
                if (isGroupChatRoom && !hidePinnedBanner && foldedGroupState.pinnedMessageIds.isNotEmpty()) {
                    val topPinId = foldedGroupState.pinnedMessageIds.first()
                    val pinMsg = visibleMessages.firstOrNull { it.id == topPinId }
                    if (pinMsg != null) {
                        PinnedGroupBanner(
                            text = readableGroupPreview(pinMsg.text),
                            pinnedCount = foldedGroupState.pinnedMessageIds.size,
                            onClick = {
                                val idx = reversedMessages.indexOfFirst { it.id == topPinId }
                                if (idx >= 0) scope.launch { listState.animateScrollToItem(idx) }
                            },
                            onDismiss = { hidePinnedBanner = true }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        val currentChatId = activeChat?.id.orEmpty()
        val chatAppearance = remember(currentChatId, globalAppearance, chatOverrides) {
            chatOverrides[currentChatId] ?: globalAppearance
        }
        val localWp = remember(currentChatId, localWallpaperRevision) {
            if (currentChatId.isNotBlank()) ChatWallpaperStore.getLocalWallpaper(context, currentChatId)
            else com.example.settings.LocalChatWallpaper()
        }
        val localWpBitmap = remember(localWp.photoPath) {
            ChatWallpaperStore.loadLocalBitmap(localWp.photoPath)
        }
        val sharedWpBitmap = remember(activeChat?.wallpaperBase64) {
            val raw = activeChat?.wallpaperBase64.orEmpty()
            if (raw.isNotBlank()) ChatWallpaperStore.decodeBase64Bitmap(raw) else null
        }
        val effectiveThemeId = when {
            localWp.photoPath.isNotBlank() -> ""
            localWp.themeId.isNotBlank() -> localWp.themeId
            !activeChat?.wallpaperBase64.isNullOrBlank() -> ""
            !activeChat?.wallpaperTheme.isNullOrBlank() -> activeChat?.wallpaperTheme.orEmpty()
            else -> chatAppearance.globalWallpaperThemeId
        }
        val effectiveTheme = ChatWallpaperTheme.fromId(effectiveThemeId)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(colors.chatCanvas)
                .imePadding()
                .navigationBarsPadding()
        ) {
            when {
                localWpBitmap != null -> {
                    Image(
                        bitmap = localWpBitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = if (colors.isDark) 0.30f else 0.12f))
                    )
                }
                localWp.themeId.isNotBlank() && effectiveTheme != ChatWallpaperTheme.DEFAULT -> {
                    val scenicRes = effectiveTheme.imageRes
                    if (scenicRes != null) {
                        val previewPainter = if (LocalInspectionMode.current) painterResource(scenicRes) else null
                        AsyncImage(
                            model = scenicRes,
                            contentDescription = effectiveTheme.label,
                            placeholder = previewPainter,
                            error = previewPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Color.Black.copy(
                                        alpha = if (colors.isDark) effectiveTheme.scrimAlphaDark else effectiveTheme.scrimAlphaLight
                                    )
                                )
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Brush.verticalGradient(effectiveTheme.colors))
                        )
                    }
                }
                sharedWpBitmap != null -> {
                    Image(
                        bitmap = sharedWpBitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = if (colors.isDark) 0.30f else 0.12f))
                    )
                }
                effectiveTheme != ChatWallpaperTheme.DEFAULT -> {
                    val scenicRes = effectiveTheme.imageRes
                    if (scenicRes != null) {
                        val previewPainter = if (LocalInspectionMode.current) painterResource(scenicRes) else null
                        AsyncImage(
                            model = scenicRes,
                            contentDescription = effectiveTheme.label,
                            placeholder = previewPainter,
                            error = previewPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Color.Black.copy(
                                        alpha = if (colors.isDark) effectiveTheme.scrimAlphaDark else effectiveTheme.scrimAlphaLight
                                    )
                                )
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Brush.verticalGradient(effectiveTheme.colors))
                        )
                    }
                }
                else -> {
                    Image(
                        painter = painterResource(id = R.drawable.img_chat_wallpaper),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(if (colors.isDark) 0.08f else 0.78f)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
                    .align(Alignment.Center)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    when (messagesState) {
                        is UiState.Loading -> Box(modifier = Modifier.fillMaxSize())
                        is UiState.Error -> Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = (messagesState as UiState.Error).message,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        is UiState.Success -> {
                            if (isSearchOpen && messageList.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.search_no_matches),
                                        color = colors.mutedText
                                    )
                                }
                            } else {
                                LazyColumn(
                                    state = listState,
                                    reverseLayout = true,
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(
                                        chatAppearance.messageSpacingDp.coerceIn(2f, 18f).dp,
                                        Alignment.Bottom
                                    )
                                ) {
                                    items(
                                        items = reversedMessages,
                                        key = { it.id },
                                        contentType = { it.messageType }
                                    ) { msg ->
                                        val isMine = msg.senderId == currentUserId
                                        val senderHandle = if (!isMine) peerHandlesByUid[msg.senderId] else null
                                        val resolvedAvatarPhoto = when {
                                            isMine -> myPhotoBase64
                                            senderHandle != null && senderHandle.photoBase64.isNotBlank() -> senderHandle.photoBase64
                                            activeChat?.kind() == ChatKind.DIRECT -> peerPhotoBase64
                                            else -> ""
                                        }
                                        val resolvedAvatarColor = when {
                                            isMine -> myAvatarColorHex
                                            senderHandle != null && senderHandle.avatarColorHex.isNotBlank() -> senderHandle.avatarColorHex
                                            else -> chatColorHex
                                        }
                                        val resolvedAvatarName = if (isMine) myDisplayName else msg.senderName.ifBlank { chatTitle }
                                        val canSwipeReply = !msg.deleted && msg.messageType != "system" && msg.messageType != "call"

                                        if (isGroupChatRoom && !msg.deleted && GroupCodecPrefixes.isVisibleCardMessage(msg.text)) {
                                            val eventObj = remember(msg.text) { com.example.group.GroupEvent.decode(msg.text, msg) }
                                            val taskObj = remember(msg.text) { com.example.group.GroupTaskItem.decode(msg.text, msg) }
                                            val liveRsvp = eventObj?.let { ev -> foldedGroupState.events.firstOrNull { it.id == ev.id }?.rsvps }.orEmpty()
                                            val liveDone = taskObj?.let { tk -> foldedGroupState.tasks.firstOrNull { it.id == tk.id }?.completed }
                                            GroupRichCardBubble(
                                                message = msg,
                                                currentUserId = currentUserId,
                                                rsvpMap = liveRsvp,
                                                taskCompletedOverride = liveDone,
                                                onRsvp = { eid, st -> viewModel.rsvpToEvent(eid, st) },
                                                onToggleTask = { tid, done -> viewModel.toggleTaskCompleted(tid, done) },
                                                onLongPress = { actionTargetMessage = msg }
                                            )
                                        } else {
                                        SwipeToReplyBox(
                                            enabled = canSwipeReply,
                                            onReply = { viewModel.setReplyTarget(msg) }
                                        ) {
                                            Column {
                                            MessageBubbleItem(
                                                message = msg,
                                                isMine = isMine,
                                                currentUserId = currentUserId,
                                                isGroupChat = activeChat?.kind() == ChatKind.GROUP,
                                                appearance = chatAppearance,
                                                avatarName = resolvedAvatarName,
                                                avatarColorHex = resolvedAvatarColor,
                                                avatarPhotoBase64 = resolvedAvatarPhoto,
                                                isPlayingVoice = playingMessageId == msg.id,
                                                onTogglePlayVoice = {
                                                    val readable = com.example.ai.TextTranslationPair.readableText(msg.text)
                                                    voiceReader.toggle(
                                                        messageId = msg.id,
                                                        text = readable,
                                                        preferredLangCode = effectiveTranslateLang.code
                                                    )
                                                },
                                                isPlayingTranslatedVoice = playingMessageId == "${msg.id}_vtr",
                                                onTogglePlayTranslatedVoice = { trText, trLang ->
                                                    voiceReader.toggle(
                                                        messageId = "${msg.id}_vtr",
                                                        text = trText,
                                                        preferredLangCode = trLang
                                                    )
                                                },
                                                onTranslateVoiceOnDemand = {
                                                    viewModel.translateExistingVoiceMessage(context, msg, effectiveTranslateLang)
                                                },
                                                targetLangLabel = effectiveTranslateLang.shortLabel,
                                                showOriginalWithTranslation = appSettings.showOriginalWithTranslation,
                                                onVotePoll = { optionIdx -> viewModel.voteOnPoll(msg, optionIdx) },
                                                onVoiceDownloadResult = { _, text ->
                                                    scope.launch { snackbarHostState.showSnackbar(text) }
                                                },
                                                onMediaClick = {
                                                    if (!msg.deleted && (msg.messageType == "image" || msg.messageType == "video")) {
                                                        viewingMediaMessage = msg
                                                    }
                                                },
                                                onClick = {
                                                    if (!msg.deleted && msg.messageType != "system") {
                                                        actionTargetMessage = msg
                                                    }
                                                },
                                                onSingleTapSeenBy = {
                                                    if (!msg.deleted && msg.messageType != "system") {
                                                        expandedTimestampMessageId =
                                                            if (expandedTimestampMessageId == msg.id) null else msg.id
                                                        if (isGroupChatRoom) {
                                                            expandedSeenByMessageId =
                                                                if (expandedSeenByMessageId == msg.id) null else msg.id
                                                        }
                                                    }
                                                },
                                                showTimestampInline = expandedTimestampMessageId == msg.id,
                                                showSeenByInline = isGroupChatRoom && expandedSeenByMessageId == msg.id,
                                                onBubbleBoundsChanged = { rect ->
                                                    messageBubbleBoundsRegistry.update(msg.id, rect)
                                                },
                                                revealState = messageEffectRevealState,
                                                isAwaitingEffectReveal = (msg.id == pendingEffectRevealMessageId),
                                                memberNamesByUid = groupMemberNamesByUid,
                                                peerHandlesByUid = peerHandlesByUid,
                                                myDisplayName = myDisplayName,
                                                onLoadChunks = { targetMsg, onPct ->
                                                    viewModel.loadVideoChunks(context, targetMsg, onPct)
                                                },
                                                onToggleMyReaction = { emoji ->
                                                    val prev = msg.myReactionFor(currentUserId)
                                                    viewModel.toggleReaction(msg, emoji)
                                                    if (prev != emoji) {
                                                        if (reactionSettings.animationsEnabled && reactionSettings.isEmojiEnabled(emoji)) {
                                                            activeReactionBurst = ReactionBurstEvent(emoji = emoji)
                                                        }
                                                        ReactionSoundEngine.playReactionSound(emoji, reactionSettings, context = context)
                                                    }
                                                }
                                            )
                                            val threadCount = foldedGroupState.threadCountByParentId[msg.id] ?: 0
                                            if (isGroupChatRoom && threadCount > 0) {
                                                TextButton(
                                                    onClick = { threadParentMessage = msg },
                                                    modifier = Modifier.padding(start = 12.dp)
                                                ) {
                                                    Icon(Icons.Filled.Forum, contentDescription = null, modifier = Modifier.size(14.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("$threadCount thread ${if (threadCount == 1) "reply" else "replies"}", style = MaterialTheme.typography.labelSmall)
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
                }

                // Reply Banner
                AnimatedVisibility(visible = replyingTo != null) {
                    replyingTo?.let { reply ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(4.dp)
                                        .height(34.dp)
                                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${stringResource(R.string.chat_replying_to)} ${reply.senderName}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = when (reply.messageType) {
                                            "voice" -> com.example.ai.VoiceTranslationPayload.displayPreview(reply.text, "🎤 Voice message")
                                            "image" -> "📷 Photo"
                                            "video" -> "🎥 Video"
                                            "file" -> "📎 ${reply.fileName.ifBlank { "File" }}"
                                            else -> com.example.ai.TextTranslationPair.readableText(reply.text)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { viewModel.setReplyTarget(null) }) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.chat_cancel_reply_cd)
                                    )
                                }
                            }
                        }
                    }
                }

                // Quick Emoji Picker Row
                AnimatedVisibility(visible = showQuickEmojiStrip) {
                    val quickEmojis = listOf("😊", "😂", "❤️", "👍", "🙏", "🎉", "🔥", "✨", "🤝", "👏")
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(quickEmojis) { emoji ->
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable { viewModel.updateDraft(draftText + emoji) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = emoji, style = MaterialTheme.typography.titleLarge)
                                }
                            }
                        }
                    }
                }

                // Media preparing / AI translating progress bar
                AnimatedVisibility(visible = isPreparingMedia || isTranslating) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (isTranslating) {
                            Text(
                                text = stringResource(
                                    R.string.ai_chat_translate_sending,
                                    effectiveTranslateLang.nativeLabel
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }

                // Smart Reply Chips (Group Chat AI)
                if (isGroupChatRoom && showSmartReplies && smartReplies.isNotEmpty() && !isRecordingVoice) {
                    SmartReplyChipBar(
                        suggestions = smartReplies,
                        onPick = { reply ->
                            viewModel.sendRawGroupText(reply)
                            showSmartReplies = false
                        },
                        onDismiss = { showSmartReplies = false }
                    )
                }

                // @Mention Autocomplete Bar (Group Chat)
                val mentionQuery = if (isGroupChatRoom) MentionHelper.activeTokenAtEnd(draftText) else null
                if (isGroupChatRoom && mentionQuery != null) {
                    val q = mentionQuery.lowercase()
                    val baseMentions = buildList {
                        add("everyone" to "Everyone")
                        add("admins" to "Admins")
                        peerHandlesByUid.values.forEach { h ->
                            val token = h.handle.removePrefix("@").ifBlank { h.displayName.replace(" ", "") }
                            add(token to h.displayName.ifBlank { token })
                        }
                    }.filter { (tok, lbl) -> q.isBlank() || tok.lowercase().contains(q) || lbl.lowercase().contains(q) }.take(8)
                    MentionSuggestionBar(
                        suggestions = baseMentions,
                        onSelect = { token -> viewModel.updateDraft(MentionHelper.replaceActiveToken(draftText, token)) }
                    )
                }

                // AI Auto-Translate Quick Bar (above composer)
                if (!isRecordingVoice && !isPeerBlocked) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (effectiveAutoTranslate) {
                            Surface(
                                onClick = { showAiLangPicker = true },
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                                tonalElevation = 1.dp,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 36.dp)
                                    .testTag("ai_translate_lang_picker_chip")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.ai_chat_translate_auto_to,
                                            "${effectiveTranslateLang.nativeLabel} (${effectiveTranslateLang.shortLabel})"
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowDown,
                                        contentDescription = stringResource(R.string.ai_chat_translate_pick_lang),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Surface(
                                onClick = {
                                    AppSettingsStore.update(context) {
                                        it.copy(showOriginalWithTranslation = !it.showOriginalWithTranslation)
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = if (appSettings.showOriginalWithTranslation) {
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.9f)
                                } else {
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 32.dp)
                                    .testTag("ai_translate_dual_toggle_chip")
                            ) {
                                Text(
                                    text = if (appSettings.showOriginalWithTranslation) "Dual" else "Only",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            Surface(
                                onClick = {
                                    perChatAutoOverride = false
                                    com.example.settings.PerChatTranslateStore.setAutoEnabled(context, currentChatIdForTr, false)
                                },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(34.dp)
                                    .testTag("ai_translate_disable_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.ai_chat_translate_off),
                                        tint = colors.mutedText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        } else {
                            Surface(
                                onClick = {
                                    perChatAutoOverride = true
                                    com.example.settings.PerChatTranslateStore.setAutoEnabled(context, currentChatIdForTr, true)
                                },
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                tonalElevation = 1.dp,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 34.dp)
                                    .testTag("ai_translate_toggle_chip")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Translate,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "${stringResource(R.string.ai_chat_translate_off)} • ${effectiveTranslateLang.shortLabel}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                // Message Composer / Blocked Banner / Active Voice Recorder Row
                if (isPeerBlocked) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("chat_blocked_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "You blocked this user. Unblock to send messages or call.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = onUnblockPeer,
                                modifier = Modifier.testTag("chat_banner_unblock_button")
                            ) {
                                Text(
                                    text = "Unblock",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                } else if (isRecordingVoice) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFE53935))
                                )
                                Text(
                                    text = MediaAttachmentHelper.formatDuration(recordingElapsedMs),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(24.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    val bars = if (liveWaveform.isEmpty()) listOf(0.2f, 0.35f, 0.25f) else liveWaveform
                                    bars.forEach { frac ->
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height((22f * frac.coerceIn(0.15f, 1f)).dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(MaterialTheme.colorScheme.primary)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        voiceRecorder.stopAndDiscard()
                                        isRecordingVoice = false
                                        recordingElapsedMs = 0L
                                        liveWaveform.clear()
                                    },
                                    modifier = Modifier.testTag("cancel_voice_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.voice_cancel_cd),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                        Surface(
                            onClick = {
                                isRecordingVoice = false
                                voiceRecorder.stopAndPrepare()
                                    .onSuccess { voiceMedia ->
                                        pendingVoiceReview = voiceMedia
                                    }
                                    .onFailure {
                                        scope.launch { snackbarHostState.showSnackbar(voiceTooShortMsg) }
                                    }
                                recordingElapsedMs = 0L
                                liveWaveform.clear()
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(50.dp)
                                .testTag("send_voice_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = stringResource(R.string.voice_send_cd),
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            ) {
                                IconButton(
                                    onClick = { showQuickEmojiStrip = !showQuickEmojiStrip },
                                    modifier = Modifier.testTag("toggle_emoji_strip_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.EmojiEmotions,
                                        contentDescription = stringResource(R.string.chat_emoji_cd),
                                        tint = if (showQuickEmojiStrip) MaterialTheme.colorScheme.primary else colors.mutedText
                                    )
                                }
                                TextField(
                                    value = draftText,
                                    onValueChange = viewModel::updateDraft,
                                    placeholder = { Text(stringResource(R.string.chat_type_message_hint)) },
                                    maxLines = 4,
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("message_composer_input")
                                )
                                IconButton(
                                    onClick = { showAttachSheet = true },
                                    enabled = !isPreparingMedia && !isSending,
                                    modifier = Modifier.testTag("attach_media_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AttachFile,
                                        contentDescription = stringResource(R.string.chat_attach_media_cd),
                                        tint = colors.mutedText
                                    )
                                }
                            }
                        }

                        if (draftText.trim().isNotBlank() || isTranslating) {
                            Surface(
                                onClick = {
                                    val candidate = draftText.trim()
                                    val sgRepo = secretSubGroupRepository
                                    val groupCmd = if (isGroupChatRoom && sgRepo != null && currentChatIdForTr.isNotBlank()) {
                                        SecretCodeValidator.parseCommand(candidate)
                                    } else null
                                    if (groupCmd != null && sgRepo != null) {
                                        when (groupCmd) {
                                            is GroupSecretCommand.ChangeCode -> {
                                                // Never publish (OLD) Change (NEW) to normal group chat
                                                viewModel.updateDraft("")
                                                scope.launch {
                                                    when (val res = sgRepo.verifyAndChangeCodeByCommand(
                                                        context = context,
                                                        parentMainGroupId = currentChatIdForTr,
                                                        oldRawCode = groupCmd.oldCode,
                                                        newRawCode = groupCmd.newCode
                                                    )) {
                                                        is GroupCodeChangeResult.Changed ->
                                                            snackbarHostState.showSnackbar("Code updated. Old code is no longer valid.")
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
                                            }
                                            is GroupSecretCommand.Delete -> {
                                                // Never publish (CODE) DELETE to normal group chat
                                                viewModel.updateDraft("")
                                                scope.launch {
                                                    when (val res = sgRepo.verifyOwnerForDeleteByCommand(
                                                        context = context,
                                                        parentMainGroupId = currentChatIdForTr,
                                                        rawCode = groupCmd.code
                                                    )) {
                                                        is GroupDeleteVerifyResult.Verified ->
                                                            pendingGroupDeleteTarget = res.group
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
                                            }
                                            is GroupSecretCommand.Confirm,
                                            is GroupSecretCommand.CodeCandidate -> {
                                                val explicitConfirm = groupCmd is GroupSecretCommand.Confirm
                                                val codeToCheck = when (groupCmd) {
                                                    is GroupSecretCommand.Confirm -> groupCmd.code
                                                    is GroupSecretCommand.CodeCandidate -> groupCmd.code
                                                    else -> candidate
                                                }
                                                if (explicitConfirm) {
                                                    // Mirror single-chat rule: NEVER publish (CODE) CONFIRM to normal group chat
                                                    viewModel.updateDraft("")
                                                }
                                                scope.launch {
                                                    val outcome = sgRepo.joinBySecretCode(
                                                        context = context,
                                                        parentMainGroupId = currentChatIdForTr,
                                                        rawCode = codeToCheck,
                                                        requesterDisplayName = myDisplayName,
                                                        probeOnly = !explicitConfirm
                                                    )
                                                    when (outcome) {
                                                        SecretGroupJoinOutcome.NotFound -> {
                                                            if (explicitConfirm) {
                                                                // New unused code with (CODE) CONFIRM -> open private creator pre-filled
                                                                onOpenSecretSubGroups(codeToCheck)
                                                            } else {
                                                                // Regular group message (e.g. a year/price/word)
                                                                viewModel.sendMessage(
                                                                    autoTranslate = effectiveAutoTranslate,
                                                                    targetLang = effectiveTranslateLang,
                                                                    context = context,
                                                                    peerTitleOverride = chatTitle,
                                                                    includeOriginal = appSettings.showOriginalWithTranslation
                                                                )
                                                            }
                                                        }
                                                        is SecretGroupJoinOutcome.AlreadyMember,
                                                        is SecretGroupJoinOutcome.JoinedDirectly -> {
                                                            viewModel.updateDraft("")
                                                            val sgId = when (outcome) {
                                                                is SecretGroupJoinOutcome.AlreadyMember -> outcome.secretGroupId
                                                                is SecretGroupJoinOutcome.JoinedDirectly -> outcome.secretGroupId
                                                                else -> ""
                                                            }
                                                            if (sgId.isNotBlank()) onOpenSecretSubGroupChat(sgId)
                                                        }
                                                        is SecretGroupJoinOutcome.ApprovalRequested -> {
                                                            viewModel.updateDraft("")
                                                            snackbarHostState.showSnackbar(
                                                                "Request sent for approval. Details stay hidden until approved."
                                                            )
                                                        }
                                                        SecretGroupJoinOutcome.Banned -> {
                                                            viewModel.updateDraft("")
                                                            snackbarHostState.showSnackbar("Access denied.")
                                                        }
                                                        SecretGroupJoinOutcome.WrongCode -> {
                                                            viewModel.updateDraft("")
                                                            snackbarHostState.showSnackbar("Invalid code.")
                                                        }
                                                        is SecretGroupJoinOutcome.LockedOut -> {
                                                            viewModel.updateDraft("")
                                                            snackbarHostState.showSnackbar("Too many attempts. Locked for ${outcome.remainingSeconds}s.")
                                                        }
                                                        is SecretGroupJoinOutcome.Error -> {
                                                            viewModel.updateDraft("")
                                                            snackbarHostState.showSnackbar(outcome.message)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        viewModel.sendMessage(
                                            autoTranslate = effectiveAutoTranslate,
                                            targetLang = effectiveTranslateLang,
                                            context = context,
                                            peerTitleOverride = chatTitle,
                                            includeOriginal = appSettings.showOriginalWithTranslation
                                        )
                                    }
                                },
                                enabled = !isSending,
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .size(50.dp)
                                    .testTag("send_message_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (isTranslating) {
                                        CircularProgressIndicator(
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.5.dp,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (effectiveAutoTranslate) {
                                                Icons.Filled.AutoAwesome
                                            } else {
                                                Icons.AutoMirrored.Filled.Send
                                            },
                                            contentDescription = stringResource(R.string.chat_send_cd),
                                            tint = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                            }
                        } else {
                            Surface(
                                onClick = ::requestVoiceRecord,
                                enabled = !isSending && !isPreparingMedia,
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .size(50.dp)
                                    .testTag("record_voice_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Mic,
                                        contentDescription = stringResource(R.string.voice_record_cd),
                                        tint = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Full-chat synchronized animated emoji reaction overlay
            ReactionAnimationOverlay(
                event = activeReactionBurst,
                settings = reactionSettings,
                onFinished = { activeReactionBurst = null },
                modifier = Modifier.fillMaxSize()
            )

            // Real-time Advanced Message Effects overlay (non-blocking, auto-cleaned on finish)
            val currentMessagesList = (messagesState as? UiState.Success)?.data.orEmpty()
            LaunchedEffect(currentMessagesList.size, currentMessagesList.lastOrNull()?.id, messageEffectsConfig.enabled) {
                if (!fxInitialLoadSeeded) {
                    if (currentMessagesList.isNotEmpty() || messagesState is UiState.Success) {
                        currentMessagesList.forEach { fxSeededMessageIds.add(it.id) }
                        fxInitialLoadSeeded = true
                    }
                    return@LaunchedEffect
                }
                val newest = currentMessagesList.lastOrNull() ?: return@LaunchedEffect
                if (newest.id in fxSeededMessageIds) return@LaunchedEffect
                fxSeededMessageIds.add(newest.id)
                if (!messageEffectsConfig.enabled || newest.deleted || newest.messageType == "system" || newest.messageType == "call") {
                    return@LaunchedEffect
                }
                if (!MessageEffectsStore.markPlayedIfNew(newest.id)) return@LaunchedEffect
                val (embeddedEffect, _) = MessageEffectCodec.decode(newest.text)
                val isMineNew = newest.senderId == currentUserId
                val resolvedEffect = embeddedEffect ?: if (isMineNew) {
                    messageEffectsConfig.sentEffect
                } else {
                    messageEffectsConfig.receivedEffect
                }
                messageEffectRevealState.begin(newest.id, messageEffectsConfig.reduceMotion)
                activeMessageEffect = MessageEffectEvent(
                    id = System.nanoTime(),
                    effect = resolvedEffect,
                    isSentByMe = isMineNew,
                    durationMs = messageEffectsConfig.resolveDurationMs(resolvedEffect),
                    reduceMotion = messageEffectsConfig.reduceMotion,
                    targetMessageId = newest.id
                )
                MessageEffectSoundEngine.play(
                    context = context,
                    effect = resolvedEffect,
                    config = messageEffectsConfig
                )
            }

            MessageEffectOverlay(
                event = activeMessageEffect,
                onFinished = { activeMessageEffect = null },
                resolveTargetRectInRoot = { id -> messageBubbleBoundsRegistry.get(id) },
                revealState = messageEffectRevealState,
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    actionTargetMessage?.let { target ->
        val isMine = target.senderId == currentUserId
        val isStarred = currentUserId in target.starredByUids

        ModalBottomSheet(
            onDismissRequest = { actionTargetMessage = null },
            shape = com.example.ui.theme.AppPopupShape.Sheet
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EmojiReactionBar(
                    selectedEmoji = target.myReactionFor(currentUserId),
                    onSelectEmoji = { emoji ->
                        val prev = target.myReactionFor(currentUserId)
                        viewModel.toggleReaction(target, emoji)
                        if (prev != emoji) {
                            if (reactionSettings.animationsEnabled && reactionSettings.isEmojiEnabled(emoji)) {
                                activeReactionBurst = ReactionBurstEvent(emoji = emoji)
                            }
                            ReactionSoundEngine.playReactionSound(emoji, reactionSettings, context = context)
                        }
                        actionTargetMessage = null
                    }
                )

                Spacer(modifier = Modifier.height(4.dp))

                SheetActionRow(
                    icon = Icons.AutoMirrored.Filled.Reply,
                    label = stringResource(R.string.msg_action_reply),
                    onClick = {
                        viewModel.setReplyTarget(target)
                        actionTargetMessage = null
                    }
                )
                if (forwardTargetChats.isNotEmpty() && target.messageType != "poll") {
                    SheetActionRow(
                        icon = Icons.AutoMirrored.Filled.Forward,
                        label = stringResource(R.string.msg_action_forward),
                        onClick = {
                            forwardTargetMessage = target
                            actionTargetMessage = null
                        }
                    )
                }
                if (target.messageType in listOf("voice", "video", "image", "file", "document")) {
                    SheetActionRow(
                        icon = Icons.Filled.Download,
                        label = when (target.messageType) {
                            "video" -> "Download Original Video"
                            "image" -> "Download Original Photo"
                            "voice" -> stringResource(R.string.media_download_audio_action)
                            else -> "Download File"
                        },
                        tint = MaterialTheme.colorScheme.primary,
                        onClick = {
                            actionTargetMessage = null
                            scope.launch {
                                val feedback: Result<String> = when (target.messageType) {
                                    "video" -> MediaDownloadHelper.saveVideoMessage(
                                        context = context,
                                        message = target,
                                        onLoadVideoChunks = { msg, onPct ->
                                            viewModel.loadVideoChunks(context, msg, onPct)
                                        }
                                    ).map { savedVideoToast }
                                    "image" -> MediaDownloadHelper.saveOriginalPhoto(
                                        context = context,
                                        message = target,
                                        onLoadChunks = { msg, onPct ->
                                            viewModel.loadVideoChunks(context, msg, onPct)
                                        }
                                    ).map { "Saved original photo to ${it.savedLocation}" }
                                    "voice" -> MediaDownloadHelper.saveVoiceMessage(context, target).map { savedAudioToast }
                                    else -> MediaDownloadHelper.saveDocumentOrFile(
                                        context = context,
                                        message = target,
                                        onLoadChunks = { msg, onPct ->
                                            viewModel.loadVideoChunks(context, msg, onPct)
                                        }
                                    ).map { "Saved file to ${it.savedLocation}" }
                                }
                                feedback
                                    .onSuccess { msgText -> snackbarHostState.showSnackbar(msgText) }
                                    .onFailure { err ->
                                        snackbarHostState.showSnackbar(err.localizedMessage ?: downloadFailedToast)
                                    }
                            }
                        }
                    )
                }
                if (target.messageType == "text" && target.text.isNotBlank()) {
                    SheetActionRow(
                        icon = Icons.Filled.Translate,
                        label = stringResource(R.string.ai_chat_translate_message_action),
                        tint = MaterialTheme.colorScheme.primary,
                        onClick = {
                            val lang = effectiveTranslateLang
                            val original = com.example.ai.TextTranslationPair.readableText(target.text)
                            actionTargetMessage = null
                            isTranslatingMessageDialog = true
                            translatedDialogState = lang.nativeLabel to ""
                            viewModel.translateExistingMessage(original, lang) { res ->
                                isTranslatingMessageDialog = false
                                res.onSuccess { translated ->
                                    translatedDialogState = lang.nativeLabel to translated
                                }.onFailure { err ->
                                    translatedDialogState = null
                                    scope.launch {
                                        snackbarHostState.showSnackbar(err.localizedMessage ?: aiTranslateErrorMsg)
                                    }
                                }
                            }
                        }
                    )
                }
                SheetActionRow(
                    icon = Icons.Filled.ContentCopy,
                    label = stringResource(R.string.msg_action_copy),
                    onClick = {
                        clipboard.setText(AnnotatedString(com.example.ai.TextTranslationPair.readableText(target.text)))
                        actionTargetMessage = null
                        scope.launch { snackbarHostState.showSnackbar(copiedMsgText) }
                    }
                )
                SheetActionRow(
                    icon = if (isStarred) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    label = if (isStarred) stringResource(R.string.msg_action_unstar) else stringResource(R.string.msg_action_star),
                    onClick = {
                        viewModel.toggleStar(target)
                        actionTargetMessage = null
                    }
                )
                if (isGroupChatRoom) {
                    val isPinnedNow = target.id in foldedGroupState.pinnedMessageIds
                    SheetActionRow(
                        icon = Icons.Filled.PushPin,
                        label = if (isPinnedNow) "Unpin Message" else "Pin to Group",
                        onClick = {
                            viewModel.togglePinMessage(target.id, isPinnedNow)
                            hidePinnedBanner = false
                            actionTargetMessage = null
                        }
                    )
                    SheetActionRow(
                        icon = Icons.Filled.Forum,
                        label = "Open Thread Replies",
                        onClick = {
                            threadParentMessage = target
                            actionTargetMessage = null
                        }
                    )
                    SheetActionRow(
                        icon = Icons.Filled.Visibility,
                        label = "Message Info (Read By & Reactions)",
                        onClick = {
                            readInfoMessage = target
                            actionTargetMessage = null
                        }
                    )
                    if (target.edited || foldedGroupState.editHistoryByMessageId[target.id]?.isNotEmpty() == true) {
                        SheetActionRow(
                            icon = Icons.Filled.History,
                            label = "View Edit History",
                            onClick = {
                                editHistoryMessage = target
                                actionTargetMessage = null
                            }
                        )
                    }
                    val isBookmarked = target.id in GroupStores.getBookmarks(context, draftChatId)
                    SheetActionRow(
                        icon = if (isBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        label = if (isBookmarked) "Remove Bookmark" else "Bookmark Message",
                        onClick = {
                            val added = GroupStores.toggleBookmark(context, draftChatId, target.id)
                            actionTargetMessage = null
                            scope.launch { snackbarHostState.showSnackbar(if (added) "Bookmarked" else "Bookmark removed") }
                        }
                    )
                    if (target.messageType == "text" && target.text.isNotBlank()) {
                        SheetActionRow(
                            icon = Icons.Filled.Security,
                            label = "AI Spam & Link Safety Check",
                            onClick = {
                                viewModel.runSpamCheck(com.example.ai.TextTranslationPair.readableText(target.text))
                                actionTargetMessage = null
                            }
                        )
                    }
                }
                if (isMine) {
                    SheetActionRow(
                        icon = Icons.Filled.Edit,
                        label = stringResource(R.string.msg_action_edit),
                        onClick = {
                            editingMessage = target
                            editingDraft = com.example.ai.TextTranslationPair.readableText(target.text)
                            actionTargetMessage = null
                        }
                    )
                    SheetActionRow(
                        icon = Icons.Filled.Delete,
                        label = stringResource(R.string.msg_action_delete),
                        tint = MaterialTheme.colorScheme.error,
                        onClick = {
                            viewModel.deleteMessage(target.id, deletedPlaceholder)
                            actionTargetMessage = null
                        }
                    )
                }
            }
        }
    }

    editingMessage?.let { target ->
        AlertDialog(
            onDismissRequest = { editingMessage = null },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            title = { Text(stringResource(R.string.edit_message_title)) },
            text = {
                OutlinedTextField(
                    value = editingDraft,
                    onValueChange = { if (it.length <= 2000) editingDraft = it },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.editMessageWithHistory(target, editingDraft)
                        editingMessage = null
                    },
                    enabled = editingDraft.trim().isNotBlank()
                ) {
                    Text(stringResource(R.string.save_button))
                }
            },
            dismissButton = {
                TextButton(onClick = { editingMessage = null }) {
                    Text(stringResource(R.string.cancel_button))
                }
            }
        )
    }

    if (showAttachSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAttachSheet = false },
            shape = com.example.ui.theme.AppPopupShape.Sheet
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.attach_sheet_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
                SheetActionRow(
                    icon = Icons.Filled.PhotoLibrary,
                    label = stringResource(R.string.attach_gallery_photo),
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = {
                        showAttachSheet = false
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                )
                SheetActionRow(
                    icon = Icons.Filled.VideoLibrary,
                    label = stringResource(R.string.attach_gallery_video),
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = {
                        showAttachSheet = false
                        videoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    }
                )
                SheetActionRow(
                    icon = Icons.Filled.CameraAlt,
                    label = stringResource(R.string.attach_camera_photo),
                    tint = MaterialTheme.colorScheme.secondary,
                    onClick = { launchCameraCapture(isVideo = false) }
                )
                SheetActionRow(
                    icon = Icons.Filled.Videocam,
                    label = stringResource(R.string.attach_camera_video),
                    tint = MaterialTheme.colorScheme.secondary,
                    onClick = { launchCameraCapture(isVideo = true) }
                )
                SheetActionRow(
                    icon = Icons.Filled.AttachFile,
                    label = "Document / File (PDF, DOC, XLS, ZIP…)",
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = {
                        showAttachSheet = false
                        filePickerLauncher.launch(arrayOf("*/*"))
                    }
                )
                SheetActionRow(
                    icon = Icons.Filled.Poll,
                    label = stringResource(R.string.attach_create_poll),
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = {
                        showAttachSheet = false
                        showCreatePollDialog = true
                    }
                )
                if (isGroupChatRoom) {
                    SheetActionRow(
                        icon = Icons.Filled.Schedule,
                        label = "Schedule Message (${scheduledQueue.size} queued)",
                        tint = MaterialTheme.colorScheme.secondary,
                        onClick = {
                            showAttachSheet = false
                            showScheduleDialog = true
                        }
                    )
                }
            }
        }
    }

    if (showCreatePollDialog) {
        if (isGroupChatRoom) {
            RichPollBuilderDialog(
                onDismiss = { showCreatePollDialog = false },
                onCreate = { config, options ->
                    showCreatePollDialog = false
                    viewModel.sendRichPoll(config, options)
                }
            )
        } else {
            CreatePollDialog(
                onDismiss = { showCreatePollDialog = false },
                onCreatePoll = { question, options ->
                    showCreatePollDialog = false
                    viewModel.sendPoll(question, options)
                }
            )
        }
    }

    if (showGroupAiSheet) {
        GroupAiAssistantSheet(
            onDismiss = { showGroupAiSheet = false },
            onSummarizeAll = { viewModel.runGroupSummary(effectiveTranslateLang) },
            onSummarizeUnread = {
                viewModel.runUnreadSummary(GroupStores.getLastSeenMessageTimeMs(context, draftChatId), effectiveTranslateLang)
            },
            onExtractTasks = { viewModel.runExtractTasks(effectiveTranslateLang) },
            onFindKeyInfo = { viewModel.runFindKeyInfo(effectiveTranslateLang) },
            onSmartReplies = {
                showSmartReplies = true
                viewModel.refreshSmartReplies(effectiveTranslateLang)
            },
            onPolishDraft = {
                viewModel.polishCurrentDraft(effectiveTranslateLang) { res ->
                    scope.launch {
                        res.onSuccess { snackbarHostState.showSnackbar("Draft polished by AI") }
                            .onFailure { snackbarHostState.showSnackbar(it.localizedMessage ?: "Polish failed") }
                    }
                }
            }
        )
    }

    GroupAiResultDialog(
        state = groupAiState,
        onAddTasksToGroup = { tasks ->
            tasks.take(6).forEach { title -> viewModel.postTask(title = title) }
            scope.launch { snackbarHostState.showSnackbar("Added ${tasks.take(6).size} tasks to group") }
        },
        onDismiss = viewModel::clearGroupAiState
    )

    threadParentMessage?.let { parent ->
        val replies = visibleMessages.filter { it.replyToMessageId == parent.id }
        ThreadRepliesSheet(
            parentMessage = parent,
            replies = replies,
            onSendReply = { text ->
                viewModel.setReplyTarget(parent)
                viewModel.sendRawGroupText(text)
            },
            onDismiss = { threadParentMessage = null }
        )
    }

    editHistoryMessage?.let { target ->
        EditHistoryDialog(
            currentText = com.example.ai.TextTranslationPair.readableText(target.text),
            history = foldedGroupState.editHistoryByMessageId[target.id].orEmpty(),
            onDismiss = { editHistoryMessage = null }
        )
    }

    readInfoMessage?.let { target ->
        ReadByAndReactionsDialog(
            message = target,
            memberNameLookup = { uid ->
                when (uid) {
                    currentUserId -> "You"
                    else -> peerHandlesByUid[uid]?.displayName?.ifBlank { "Member" }
                        ?: visibleMessages.firstOrNull { it.senderId == uid }?.senderName
                        ?: "Member ${uid.take(4)}"
                }
            },
            onDismiss = { readInfoMessage = null }
        )
    }

    if (showScheduleDialog) {
        ScheduleMessageDialog(
            draftText = draftText,
            queued = scheduledQueue,
            onSchedule = { text, atMs ->
                GroupStores.scheduleMessage(context, draftChatId, text, atMs)
                viewModel.updateDraft("")
                scope.launch { snackbarHostState.showSnackbar("Message scheduled") }
            },
            onCancelScheduled = { sid ->
                GroupStores.removeScheduledMessage(context, draftChatId, sid)
            },
            onDismiss = { showScheduleDialog = false }
        )
    }

    if (showPhotoEditor && pendingMedia?.messageType == "image") {
        val rawB64 = pendingMedia!!.mediaBase64
        val bmp = remember(rawB64) { MediaAttachmentHelper.decodeBase64Bitmap(rawB64) }
        if (bmp != null) {
            PhotoEditorDialog(
                sourceBitmap = bmp,
                originalFileName = pendingMedia!!.fileName,
                onCancel = { showPhotoEditor = false },
                onDone = { edited ->
                    showPhotoEditor = false
                    viewModel.clearPendingMedia()
                    viewModel.sendPreparedMediaDirect(edited, caption = "")
                }
            )
        }
    }

    forwardTargetMessage?.let { sourceMsg ->
        ForwardMessageSheet(
            chats = forwardTargetChats,
            currentUserId = currentUserId,
            selfTitle = selfTitle,
            onDismiss = { forwardTargetMessage = null },
            onSelectTargetChat = { targetChat ->
                viewModel.forwardMessage(targetChat, sourceMsg) {
                    forwardTargetMessage = null
                    scope.launch { snackbarHostState.showSnackbar(forwardedMsgToast) }
                }
            }
        )
    }

    pendingMedia?.let { media ->
        MediaPreviewSendDialog(
            media = media,
            isSending = isSending,
            uploadProgressPercent = uploadProgressPercent,
            onSwitchQuality = { quality ->
                viewModel.switchPendingMediaQuality(context, quality)
            },
            onEditPhoto = if (media.messageType == "image") { { showPhotoEditor = true } } else null,
            onDismiss = viewModel::clearPendingMedia,
            onSend = { caption ->
                viewModel.sendPendingMedia(
                    caption = caption,
                    autoTranslate = appSettings.aiChatTranslateEnabled,
                    targetLang = appSettings.aiChatTargetLang,
                    context = context
                )
            }
        )
    }

    if (showAiLangPicker) {
        ChatLanguagePickerDialog(
            selected = effectiveTranslateLang,
            onSelect = { lang ->
                showAiLangPicker = false
                perChatLangOverride = lang
                perChatAutoOverride = true
                com.example.settings.PerChatTranslateStore.setLanguage(context, currentChatIdForTr, lang)
                com.example.settings.PerChatTranslateStore.setAutoEnabled(context, currentChatIdForTr, true)
                AppSettingsStore.update(context) {
                    it.copy(aiChatTargetLang = lang)
                }
            },
            onDismiss = { showAiLangPicker = false }
        )
    }

    pendingVoiceReview?.let { voiceMedia ->
        VoiceReviewTranslateDialog(
            voiceMedia = voiceMedia,
            initialTargetLang = effectiveTranslateLang,
            voiceReader = voiceReader,
            onTranslate = { lang ->
                perChatLangOverride = lang
                com.example.settings.PerChatTranslateStore.setLanguage(context, currentChatIdForTr, lang)
                viewModel.translateVoiceNoteForReview(context, voiceMedia, lang)
            },
            onSendOriginal = {
                pendingVoiceReview = null
                viewModel.sendVoiceMedia(voiceMedia)
            },
            onSendWithTranslation = { payload ->
                pendingVoiceReview = null
                viewModel.sendVoiceMedia(voiceMedia, payload)
            },
            onDismiss = {
                pendingVoiceReview = null
            }
        )
    }

    translatedDialogState?.let { (langLabel, translatedText) ->
        AlertDialog(
            onDismissRequest = { translatedDialogState = null },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            title = {
                Text(
                    text = stringResource(R.string.ai_chat_translate_result_title, langLabel),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                if (isTranslatingMessageDialog) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(vertical = 8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                        Text(text = stringResource(R.string.ai_chat_translate_sending, langLabel))
                    }
                } else {
                    Text(
                        text = translatedText,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            },
            confirmButton = {
                if (!isTranslatingMessageDialog && translatedText.isNotBlank()) {
                    Button(
                        onClick = {
                            clipboard.setText(AnnotatedString(translatedText))
                            translatedDialogState = null
                            scope.launch { snackbarHostState.showSnackbar(copiedMsgText) }
                        }
                    ) {
                        Text(stringResource(R.string.msg_action_copy))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { translatedDialogState = null }) {
                    Text(stringResource(R.string.cancel_button))
                }
            }
        )
    }

    if (showWallpaperSheet) {
        val chatIdForWp = activeChat?.id.orEmpty()
        ChatWallpaperSheet(
            applyToBoth = wallpaperScopeForBoth,
            onToggleApplyToBoth = { wallpaperScopeForBoth = it },
            onSelectTheme = { theme ->
                showWallpaperSheet = false
                if (chatIdForWp.isBlank()) return@ChatWallpaperSheet
                if (wallpaperScopeForBoth) {
                    viewModel.updateSharedWallpaper(theme.id, "") {
                        ChatWallpaperStore.clearLocalWallpaper(context, chatIdForWp)
                        localWallpaperRevision++
                        scope.launch { snackbarHostState.showSnackbar(wallpaperAppliedBothMsg) }
                    }
                } else {
                    ChatWallpaperStore.setLocalTheme(context, chatIdForWp, theme.id)
                    localWallpaperRevision++
                    scope.launch { snackbarHostState.showSnackbar(wallpaperAppliedMeMsg) }
                }
            },
            onPickPhoto = {
                showWallpaperSheet = false
                wallpaperPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onResetDefault = {
                showWallpaperSheet = false
                if (chatIdForWp.isBlank()) return@ChatWallpaperSheet
                ChatWallpaperStore.clearLocalWallpaper(context, chatIdForWp)
                localWallpaperRevision++
                if (wallpaperScopeForBoth) {
                    viewModel.updateSharedWallpaper("", "") {
                        scope.launch { snackbarHostState.showSnackbar(wallpaperAppliedBothMsg) }
                    }
                } else {
                    scope.launch { snackbarHostState.showSnackbar(wallpaperAppliedMeMsg) }
                }
            },
            onDismiss = { showWallpaperSheet = false }
        )
    }

    if (showDisappearingDialog) {
        DisappearingMessagesDialog(
            currentHours = activeChat?.disappearingHours ?: 0,
            onSelectHours = { hours ->
                viewModel.updateDisappearingHours(hours)
                val label = when (hours) {
                    24 -> "24 hours"
                    168 -> "7 days"
                    720 -> "30 days"
                    else -> "Off"
                }
                scope.launch {
                    snackbarHostState.showSnackbar("Disappearing messages: $label")
                }
            },
            onDismiss = { showDisappearingDialog = false }
        )
    }

    if (showCreateGroupSheet) {
        val availableContacts = remember(peerHandlesByUid, currentUserId) {
            peerHandlesByUid.values
                .filter { it.userId != currentUserId && it.userId.isNotBlank() }
                .sortedBy { it.displayName.lowercase() }
                .map { h ->
                    Contact(
                        id = h.userId,
                        ownerId = currentUserId,
                        contactUid = h.userId,
                        contactHandle = h.handle,
                        displayName = h.displayName.ifBlank { h.handle },
                        about = h.about,
                        avatarColorHex = h.avatarColorHex.ifBlank { "#4F46E5" }
                    )
                }
        }
        CreateGroupBottomSheet(
            contacts = availableContacts,
            isBusy = isCreatingGroup,
            onDismiss = { if (!isCreatingGroup) showCreateGroupSheet = false },
            onCreateGroup = { groupName, chosen ->
                if (isCreatingGroup) return@CreateGroupBottomSheet
                scope.launch {
                    isCreatingGroup = true
                    onCreateGroup(groupName, chosen)
                        .onSuccess {
                            showCreateGroupSheet = false
                            snackbarHostState.showSnackbar("Group \"$groupName\" created")
                        }
                        .onFailure { err ->
                            snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to create group")
                        }
                    isCreatingGroup = false
                }
            }
        )
    }

    if (showReportDialog) {
        val peerId = activeChat?.peerUidFor(currentUserId).orEmpty()
        val canAlsoBlock = activeChat?.kind() == ChatKind.DIRECT && peerId.isNotBlank() && !isPeerBlocked
        ReportChatDialog(
            targetName = chatTitle,
            canAlsoBlock = canAlsoBlock,
            onSubmit = { reason, details, alsoBlock ->
                showReportDialog = false
                val targetId = peerId.ifBlank { activeChat?.createdBy.orEmpty() }
                val cid = activeChat?.id.orEmpty()
                if (targetId.isBlank()) {
                    scope.launch { snackbarHostState.showSnackbar("Unable to report this chat.") }
                    return@ReportChatDialog
                }
                scope.launch {
                    onReportPeer(targetId, cid, reason, details, alsoBlock)
                        .onSuccess {
                            snackbarHostState.showSnackbar(
                                if (alsoBlock) "$chatTitle reported and blocked"
                                else "Report submitted. Thank you."
                            )
                        }
                        .onFailure { err ->
                            snackbarHostState.showSnackbar(err.localizedMessage ?: "Report failed")
                        }
                }
            },
            onDismiss = { showReportDialog = false }
        )
    }

    if (showBlockConfirmDialog) {
        val peerId = activeChat?.peerUidFor(currentUserId).orEmpty()
        val peerHandle = peerHandlesByUid[peerId]
        AlertDialog(
            onDismissRequest = { showBlockConfirmDialog = false },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            title = {
                Text(
                    text = "Block $chatTitle?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text("Blocked contacts won't be able to call you or send you messages until you unblock them.")
            },
            dismissButton = {
                TextButton(
                    onClick = { showBlockConfirmDialog = false },
                    modifier = Modifier.testTag("block_confirm_cancel")
                ) {
                    Text("Cancel")
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBlockConfirmDialog = false
                        if (peerId.isNotBlank()) {
                            onBlockPeer(
                                peerId,
                                chatTitle,
                                peerHandle?.handle.orEmpty(),
                                chatColorHex
                            )
                            scope.launch {
                                snackbarHostState.showSnackbar("$chatTitle blocked")
                            }
                        }
                    },
                    modifier = Modifier.testTag("block_confirm_btn")
                ) {
                    Text("Block")
                }
            }
        )
    }

    if (showClearChatDialog) {
        AlertDialog(
            onDismissRequest = { showClearChatDialog = false },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            title = {
                Text(
                    text = "Clear chat?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text("This clears previous messages from your view in this conversation.")
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearChatDialog = false },
                    modifier = Modifier.testTag("clear_chat_confirm_cancel")
                ) {
                    Text("Cancel")
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearChatDialog = false
                        val target = activeChat ?: return@Button
                        scope.launch {
                            onClearChat(target)
                                .onSuccess { snackbarHostState.showSnackbar("Chat cleared") }
                                .onFailure { err ->
                                    snackbarHostState.showSnackbar(err.localizedMessage ?: "Could not clear chat")
                                }
                        }
                    },
                    modifier = Modifier.testTag("clear_chat_confirm_btn")
                ) {
                    Text("Clear")
                }
            }
        )
    }

    if (showAddToListDialog) {
        val cid = activeChat?.id.orEmpty()
        AddToListDialog(
            chatId = cid,
            lists = chatLists,
            onToggleList = { listId ->
                if (cid.isNotBlank()) {
                    val added = ChatListsStore.toggleChatInList(context, listId, cid)
                    val listName = chatLists.firstOrNull { it.id == listId }?.name.orEmpty()
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            if (added) "Added to $listName" else "Removed from $listName"
                        )
                    }
                }
            },
            onCreateList = { name ->
                val created = ChatListsStore.createListAndAddChat(context, name, cid)
                if (created != null) {
                    scope.launch { snackbarHostState.showSnackbar("Added to ${created.name}") }
                }
            },
            onDismiss = { showAddToListDialog = false }
        )
    }

    pendingWallpaperPhotoUri?.let { photoUri ->
        val chatIdForWp = activeChat?.id.orEmpty()
        AlertDialog(
            onDismissRequest = { pendingWallpaperPhotoUri = null },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            title = {
                Text(
                    text = stringResource(R.string.wallpaper_photo_choice_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = { Text(stringResource(R.string.wallpaper_photo_choice_desc)) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingWallpaperPhotoUri = null
                        if (chatIdForWp.isNotBlank()) {
                            scope.launch {
                                ChatWallpaperStore.encodeSharedPhotoBase64(context, photoUri)
                                    .onSuccess { base64 ->
                                        viewModel.updateSharedWallpaper("", base64) {
                                            ChatWallpaperStore.clearLocalWallpaper(context, chatIdForWp)
                                            localWallpaperRevision++
                                            scope.launch { snackbarHostState.showSnackbar(wallpaperAppliedBothMsg) }
                                        }
                                    }
                                    .onFailure { err ->
                                        snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to load image")
                                    }
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.wallpaper_scope_both))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingWallpaperPhotoUri = null
                        if (chatIdForWp.isNotBlank()) {
                            scope.launch {
                                ChatWallpaperStore.saveLocalPhotoFromUri(context, chatIdForWp, photoUri)
                                    .onSuccess {
                                        localWallpaperRevision++
                                        snackbarHostState.showSnackbar(wallpaperAppliedMeMsg)
                                    }
                                    .onFailure { err ->
                                        snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to save image")
                                    }
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.wallpaper_scope_me))
                }
            }
        )
    }

    viewingMediaMessage?.let { mediaMsg ->
        val allPhotosInChat = (messagesState as? UiState.Success)?.data
            .orEmpty()
            .filter { it.messageType == "image" && !it.deleted }
        FullScreenMediaViewerDialog(
            message = mediaMsg,
            galleryMessages = if (mediaMsg.messageType == "image" && allPhotosInChat.isNotEmpty()) {
                allPhotosInChat
            } else {
                listOf(mediaMsg)
            },
            onLoadVideoChunks = { msg, onPct ->
                viewModel.loadVideoChunks(context, msg, onPct)
            },
            onRequestPip = onRequestVideoPip,
            onDismiss = { viewingMediaMessage = null }
        )
    }

    secretUnlockPrompt?.let { prompt ->
        val (targetSecretId, titleRes, bodyRes) = when (prompt) {
            is SecretUiPrompt.SetupSuccess -> Triple(
                prompt.secretChatId,
                if (prompt.joined) R.string.secret_joined_title else R.string.secret_created_title,
                if (prompt.joined) R.string.secret_joined_body else R.string.secret_created_body
            )
            is SecretUiPrompt.UnlockReady -> Triple(
                prompt.secretChatId,
                R.string.secret_unlock_ready_title,
                R.string.secret_unlock_ready_body
            )
            else -> Triple("", R.string.secret_unlock_ready_title, R.string.secret_unlock_ready_body)
        }
        if (targetSecretId.isNotBlank()) {
            AlertDialog(
                onDismissRequest = { secretUnlockPrompt = null },
                shape = com.example.ui.theme.AppPopupShape.Dialog,
                icon = {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = {
                    Text(
                        text = stringResource(titleRes),
                        fontWeight = FontWeight.Bold
                    )
                },
                text = { Text(stringResource(bodyRes)) },
                confirmButton = {
                    Button(
                        onClick = {
                            secretUnlockPrompt = null
                            onOpenSecretChat(targetSecretId)
                        },
                        modifier = Modifier.testTag("open_secret_chat_button")
                    ) {
                        Text(stringResource(R.string.secret_open_button))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { secretUnlockPrompt = null }) {
                        Text(stringResource(R.string.cancel_button))
                    }
                }
            )
        }
    }

    secretDeleteConfirmPrompt?.let { deletePrompt ->
        AlertDialog(
            onDismissRequest = { secretDeleteConfirmPrompt = null },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            icon = {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.secret_delete_all_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(stringResource(R.string.secret_delete_all_body))
            },
            confirmButton = {
                Button(
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    onClick = {
                        val pinToDelete = deletePrompt.pin
                        secretDeleteConfirmPrompt = null
                        viewModel.confirmDeleteSecretChat(context, pinToDelete)
                    },
                    modifier = Modifier.testTag("confirm_delete_secret_chat_button")
                ) {
                    Text(stringResource(R.string.secret_delete_all_confirm_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { secretDeleteConfirmPrompt = null }) {
                    Text(stringResource(R.string.cancel_button))
                }
            }
        )
    }

    pendingGroupDeleteTarget?.let { targetGroup ->
        AlertDialog(
            onDismissRequest = { pendingGroupDeleteTarget = null },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            title = { Text("Delete Permanently?") },
            text = {
                Text("This will permanently delete \"${targetGroup.groupName}\" and release its code. Members will lose access immediately.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingGroupDeleteTarget = null
                        val sgRepo = secretSubGroupRepository ?: return@Button
                        scope.launch {
                            sgRepo.deleteSecretSubGroup(targetGroup)
                                .onSuccess { snackbarHostState.showSnackbar("Deleted permanently.") }
                                .onFailure { snackbarHostState.showSnackbar(it.localizedMessage ?: "Delete failed.") }
                        }
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingGroupDeleteTarget = null }) {
                    Text(stringResource(R.string.cancel_button))
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatWallpaperSheet(
    applyToBoth: Boolean,
    onToggleApplyToBoth: (Boolean) -> Unit,
    onSelectTheme: (ChatWallpaperTheme) -> Unit,
    onPickPhoto: () -> Unit,
    onResetDefault: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = com.example.ui.theme.AppPopupShape.Sheet
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.wallpaper_sheet_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = !applyToBoth,
                    onClick = { onToggleApplyToBoth(false) },
                    label = { Text(stringResource(R.string.wallpaper_scope_me)) },
                    modifier = Modifier.testTag("wallpaper_scope_me_chip")
                )
                FilterChip(
                    selected = applyToBoth,
                    onClick = { onToggleApplyToBoth(true) },
                    label = { Text(stringResource(R.string.wallpaper_scope_both)) },
                    modifier = Modifier.testTag("wallpaper_scope_both_chip")
                )
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(ChatWallpaperTheme.entries, key = { it.id }) { theme ->
                    val imgRes = theme.imageRes
                    Surface(
                        onClick = { onSelectTheme(theme) },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .size(width = if (theme.isScenic) 86.dp else 76.dp, height = 114.dp)
                            .testTag("wallpaper_theme_${theme.id}")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Brush.verticalGradient(theme.colors))
                        ) {
                            if (imgRes != null) {
                                val previewPainter = if (LocalInspectionMode.current) painterResource(imgRes) else null
                                AsyncImage(
                                    model = imgRes,
                                    contentDescription = theme.label,
                                    placeholder = previewPainter,
                                    error = previewPainter,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Surface(
                                color = Color.Black.copy(alpha = 0.54f),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(6.dp)
                            ) {
                                Text(
                                    text = theme.label,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            SheetActionRow(
                icon = Icons.Filled.PhotoLibrary,
                label = stringResource(R.string.wallpaper_pick_photo),
                tint = MaterialTheme.colorScheme.primary,
                onClick = onPickPhoto
            )

            SheetActionRow(
                icon = Icons.Filled.Close,
                label = stringResource(R.string.wallpaper_reset_default),
                tint = MaterialTheme.colorScheme.error,
                onClick = onResetDefault
            )
        }
    }
}

@Composable
private fun ChatLanguagePickerDialog(
    selected: ChatTranslateLanguage,
    onSelect: (ChatTranslateLanguage) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = com.example.ui.theme.AppPopupShape.Dialog,
        title = {
            Text(
                text = stringResource(R.string.ai_chat_translate_pick_lang),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                ChatTranslateLanguage.entries.forEach { lang ->
                    val isSelected = lang == selected
                    Surface(
                        onClick = { onSelect(lang) },
                        shape = RectangleShape,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        } else {
                            Color.Transparent
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_lang_option_${lang.code}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            RadioButton(selected = isSelected, onClick = { onSelect(lang) })
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = lang.nativeLabel,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                                Text(
                                    text = "${lang.englishName} (${lang.shortLabel})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel_button))
            }
        }
    )
}

@Composable
private fun SheetActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RectangleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint)
        Spacer(modifier = Modifier.width(14.dp))
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = tint)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubbleItem(
    message: ChatMessage,
    isMine: Boolean,
    currentUserId: String,
    isGroupChat: Boolean,
    appearance: ChatAppearanceConfig,
    avatarName: String,
    avatarColorHex: String,
    avatarPhotoBase64: String,
    isPlayingVoice: Boolean,
    onTogglePlayVoice: () -> Unit,
    isPlayingTranslatedVoice: Boolean = false,
    onTogglePlayTranslatedVoice: (String, String) -> Unit = { _, _ -> },
    onTranslateVoiceOnDemand: (suspend () -> Result<com.example.ai.VoiceTranslationPayload>)? = null,
    targetLangLabel: String = "EN",
    showOriginalWithTranslation: Boolean = true,
    onVotePoll: (Int) -> Unit,
    onVoiceDownloadResult: (Boolean, String) -> Unit,
    onMediaClick: () -> Unit,
    onClick: () -> Unit,
    onSingleTapSeenBy: () -> Unit = {},
    showTimestampInline: Boolean = false,
    showSeenByInline: Boolean = false,
    memberNamesByUid: Map<String, String> = emptyMap(),
    peerHandlesByUid: Map<String, UserHandle> = emptyMap(),
    myDisplayName: String = "You",
    onLoadChunks: (suspend (ChatMessage, (Int) -> Unit) -> Uri?)? = null,
    onToggleMyReaction: (String) -> Unit = {},
    onBubbleBoundsChanged: ((Rect) -> Unit)? = null,
    revealState: MessageEffectRevealState? = null,
    isAwaitingEffectReveal: Boolean = false
) {
    val colors = LocalBartaColors.current
    val visuals = resolveBubbleVisuals(
        config = appearance,
        isMine = isMine,
        colors = colors,
        primaryColor = MaterialTheme.colorScheme.primary
    )

    if (message.messageType == "system" || message.messageType == "call") {
        val isCallMsg = message.messageType == "call"
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                shape = RoundedCornerShape(12.dp),
                tonalElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isCallMsg) {
                        Icon(
                            imageVector = if (message.text.contains("ভিডিও") || message.text.contains("Video", ignoreCase = true)) Icons.Filled.Videocam else Icons.Filled.Call,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isCallMsg) MaterialTheme.colorScheme.onSurface else colors.mutedText
                    )
                }
            }
        }
        return
    }

    val textColor = visuals.textColor
    val metaColor = visuals.metaColor
    val tickColor = visuals.tickColor
    val showAvatar = if (isMine) appearance.showOutgoingAvatar else appearance.showIncomingAvatar
    val avatarSize = appearance.avatarSizeDp.coerceIn(20f, 44f).dp
    val bubbleMaxWidth = if (showAvatar) (268f - (appearance.avatarSizeDp - 24f).coerceAtLeast(0f) * 0.6f).dp else 288.dp

    val isReadByOther = message.readByUids.any { it != message.senderId }
    val isStarred = currentUserId in message.starredByUids
    val isPhoto = message.messageType == "image" && !message.deleted
    val isVideo = message.messageType == "video" && !message.deleted
    val isVoice = message.messageType == "voice" && !message.deleted
    val isFile = (message.messageType == "file" || message.messageType == "document") && !message.deleted
    val isPoll = message.messageType == "poll" && !message.deleted
    val mediaBitmap = remember(message.id, message.mediaBase64, message.thumbBase64, message.deleted) {
        if (message.deleted) null
        else {
            val raw = when {
                isPhoto && message.mediaBase64.isNotBlank() -> message.mediaBase64
                message.thumbBase64.isNotBlank() -> message.thumbBase64
                else -> ""
            }
            if (raw.isNotBlank()) MediaAttachmentHelper.decodeBase64Bitmap(raw) else null
        }
    }

    val canPlayVoice = !message.deleted && message.text.isNotBlank() &&
        message.messageType != "voice" && message.messageType != "poll" &&
        !(isPhoto && (message.text == "📷 ছবি" || message.text == "📷 Photo")) &&
        !(isVideo && (message.text == "🎥 ভিডিও" || message.text == "🎥 Video"))

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        Row(
            modifier = if (revealState != null) {
                Modifier.graphicsLayer {
                    val a = revealState.alphaFor(message.id, isAwaitingEffectReveal)
                    val s = revealState.scaleFor(message.id, isAwaitingEffectReveal)
                    alpha = a
                    scaleX = s
                    scaleY = s
                }
            } else {
                Modifier
            },
            verticalAlignment = appearance.avatarPosition.toVerticalAlignment(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (!isMine && showAvatar) {
                BartaAvatar(
                    name = avatarName,
                    colorHex = avatarColorHex,
                    photoBase64 = avatarPhotoBase64,
                    size = avatarSize
                )
            }

            if (isMine && canPlayVoice) {
                IconButton(
                    onClick = onTogglePlayVoice,
                    modifier = Modifier.testTag("play_msg_voice_${message.id}")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isPlayingVoice) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                        },
                        shadowElevation = 1.dp,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlayingVoice) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                contentDescription = stringResource(
                                    if (isPlayingVoice) R.string.msg_stop_voice_cd else R.string.msg_play_voice_cd
                                ),
                                tint = if (isPlayingVoice) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }

            StyledBubbleContainer(
                visuals = visuals,
                modifier = Modifier
                    .widthIn(min = 80.dp, max = bubbleMaxWidth)
                    .onGloballyPositioned { coords ->
                        onBubbleBoundsChanged?.invoke(coords.boundsInRoot())
                    }
                    .combinedClickable(
                        onClick = {
                            if (isPhoto || isVideo) {
                                onMediaClick()
                            } else {
                                onSingleTapSeenBy()
                            }
                        },
                        onLongClick = onClick
                    )
                    .testTag("message_bubble_${message.id}")
            ) {
            Column(
                modifier = Modifier.padding(horizontal = visuals.paddingH, vertical = visuals.paddingV),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (!isMine && isGroupChat) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (message.replyToText.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(28.dp)
                                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = message.replyToSenderName,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = MessageEffectCodec.stripPrefix(message.replyToText),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = colors.mutedText
                                )
                            }
                        }
                    }
                }

                if (isPhoto || isVideo) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 230.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1F2C34)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (mediaBitmap != null) {
                            Image(
                                bitmap = mediaBitmap.asImageBitmap(),
                                contentDescription = message.text,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(190.dp)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isVideo) stringResource(R.string.media_video_label) else stringResource(R.string.media_photo_label),
                                    color = Color.White.copy(alpha = 0.7f),
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp)
                                )
                            }
                        }
                        if (isVideo) {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.62f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(R.string.media_video_label),
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            if (message.mediaDurationMs > 0L) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(6.dp)
                                ) {
                                    Text(
                                        text = MediaAttachmentHelper.formatDuration(message.mediaDurationMs),
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (isFile) {
                    FileAttachmentBubble(
                        message = message,
                        textColor = textColor,
                        metaColor = metaColor,
                        onLoadChunks = onLoadChunks
                    )
                }

                if (isVoice) {
                    VoiceMessageBubble(
                        message = message,
                        isMine = isMine,
                        textColor = textColor,
                        onDownloadResult = onVoiceDownloadResult,
                        isPlayingTranslated = isPlayingTranslatedVoice,
                        onTogglePlayTranslated = onTogglePlayTranslatedVoice,
                        onTranslateOnDemand = onTranslateVoiceOnDemand,
                        targetLangLabel = targetLangLabel
                    )
                }

                if (isPoll) {
                    PollMessageBubble(
                        message = message,
                        currentUserId = currentUserId,
                        textColor = textColor,
                        onVote = onVotePoll
                    )
                }

                val showText = message.deleted ||
                    (!isPhoto && !isVideo && !isVoice && !isPoll && !isFile) ||
                    ((isPhoto || isVideo) &&
                        message.text != "📷 ছবি" && message.text != "📷 Photo" &&
                        message.text != "🎥 ভিডিও" && message.text != "🎥 Video") ||
                    (isFile && message.text.isNotBlank() && message.text != message.fileName && !message.text.startsWith("📎 "))
                if (showText) {
                    val cleanMsgText = remember(message.text) {
                        MessageEffectCodec.stripPrefix(message.text)
                    }
                    val trPair = if (!message.deleted) {
                        remember(cleanMsgText) { com.example.ai.TextTranslationPair.decode(cleanMsgText) }
                    } else null
                    if (trPair != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = trPair.translatedText,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontFamily = visuals.fontFamily,
                                    fontSize = androidx.compose.ui.unit.TextUnit(visuals.fontSizeSp, androidx.compose.ui.unit.TextUnitType.Sp),
                                    lineHeight = androidx.compose.ui.unit.TextUnit(visuals.fontSizeSp * 1.32f, androidx.compose.ui.unit.TextUnitType.Sp)
                                ),
                                color = textColor
                            )
                            if (showOriginalWithTranslation && trPair.originalText.isNotBlank()) {
                                androidx.compose.material3.HorizontalDivider(
                                    color = textColor.copy(alpha = 0.16f),
                                    thickness = 0.5.dp
                                )
                                Text(
                                    text = trPair.originalText,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = visuals.fontFamily
                                    ),
                                    color = metaColor,
                                    fontStyle = FontStyle.Italic
                                )
                            }
                        }
                    } else {
                        Text(
                            text = cleanMsgText,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = visuals.fontFamily,
                                fontSize = androidx.compose.ui.unit.TextUnit(visuals.fontSizeSp, androidx.compose.ui.unit.TextUnitType.Sp),
                                lineHeight = androidx.compose.ui.unit.TextUnit(visuals.fontSizeSp * 1.32f, androidx.compose.ui.unit.TextUnitType.Sp)
                            ),
                            color = if (message.deleted) metaColor else textColor,
                            fontStyle = if (message.deleted) FontStyle.Italic else FontStyle.Normal
                        )
                    }
                }

                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isStarred) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = colors.starAccent,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    if (message.edited && !message.deleted) {
                        Text(
                            text = stringResource(R.string.chat_edited_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = metaColor
                        )
                    }
                    Text(
                        text = formatMessageTimeOnly(message.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = metaColor
                    )
                    if (isMine && !message.deleted) {
                        if (isReadByOther || message.memberUids.size <= 1) {
                            BlinkingEyeSeenIcon(
                                tint = tickColor,
                                contentDescription = stringResource(R.string.msg_seen_eye_cd),
                                size = 19.dp,
                                modifier = Modifier.testTag("seen_eye_${message.id}")
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Done,
                                contentDescription = null,
                                tint = metaColor,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }

            if (!isMine && canPlayVoice) {
                IconButton(
                    onClick = onTogglePlayVoice,
                    modifier = Modifier.testTag("play_msg_voice_${message.id}")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isPlayingVoice) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                        },
                        shadowElevation = 1.dp,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlayingVoice) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                contentDescription = stringResource(
                                    if (isPlayingVoice) R.string.msg_stop_voice_cd else R.string.msg_play_voice_cd
                                ),
                                tint = if (isPlayingVoice) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }

            if (isMine && showAvatar) {
                BartaAvatar(
                    name = avatarName,
                    colorHex = avatarColorHex,
                    photoBase64 = avatarPhotoBase64,
                    size = avatarSize
                )
            }
        }

        MessageReactionPills(
            message = message,
            currentUserId = currentUserId,
            peerHandlesByUid = peerHandlesByUid,
            myDisplayName = myDisplayName,
            onToggleMyReaction = onToggleMyReaction
        )

        AnimatedVisibility(visible = showTimestampInline && !message.deleted) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.88f),
                modifier = Modifier
                    .padding(top = 3.dp, start = 4.dp, end = 4.dp)
                    .clickable(onClick = onSingleTapSeenBy)
                    .testTag("message_full_timestamp_${message.id}")
            ) {
                Text(
                    text = formatMessageFullDateTime(message.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }

        AnimatedVisibility(visible = isGroupChat && showSeenByInline) {
            val readers = remember(message.readByUids, message.senderId, currentUserId, memberNamesByUid, peerHandlesByUid) {
                message.readByUids
                    .distinct()
                    .filter { it.isNotBlank() && it != message.senderId }
                    .map { uid ->
                        when (uid) {
                            currentUserId -> "You"
                            else -> memberNamesByUid[uid]
                                ?: peerHandlesByUid[uid]?.displayName?.takeIf { it.isNotBlank() }
                                ?: "Member ${uid.take(4)}"
                        }
                    }
            }
            val seenSummary = if (readers.isEmpty()) {
                "এখনো কেউ দেখেনি"
            } else {
                "দেখেছেন (${readers.size}): ${readers.joinToString(", ")}"
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.88f),
                modifier = Modifier
                    .padding(top = 3.dp, start = 4.dp, end = 4.dp)
                    .widthIn(max = 280.dp)
                    .clickable(onClick = onSingleTapSeenBy)
                    .testTag("seen_by_inline_${message.id}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Visibility,
                        contentDescription = null,
                        tint = if (readers.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = seenSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun FileAttachmentBubble(
    message: ChatMessage,
    textColor: Color,
    metaColor: Color,
    onLoadChunks: (suspend (ChatMessage, (Int) -> Unit) -> Uri?)?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val downloadMap by MediaDownloadHelper.downloadStates.collectAsStateWithLifecycle()
    val dlState = downloadMap[message.id] ?: DownloadState.Idle

    Surface(
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("file_bubble_${message.id}")
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = fileIconForMimeOrName(message.mediaMimeType, message.fileName),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = message.fileName.ifBlank { message.text.removePrefix("📎 ").ifBlank { "File" } },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = textColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildList {
                        if (message.fileSizeBytes > 0L) add(MediaAttachmentHelper.formatFileSize(message.fileSizeBytes))
                        val ext = message.fileName.substringAfterLast('.', "").uppercase()
                        if (ext.isNotBlank() && ext.length <= 6) add(ext)
                        if (message.isOriginalQuality) add("Original")
                    }.joinToString(" • ")
                    Text(
                        text = meta.ifBlank { message.mediaMimeType.ifBlank { "Document" } },
                        style = MaterialTheme.typography.labelSmall,
                        color = metaColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                when (dlState) {
                    is DownloadState.Downloading -> Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            progress = { (dlState.percent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.size(26.dp),
                            strokeWidth = 2.5.dp
                        )
                        Text(
                            text = "${dlState.percent}",
                            style = MaterialTheme.typography.labelSmall,
                            color = textColor
                        )
                    }
                    is DownloadState.Complete -> IconButton(
                        onClick = { MediaDownloadHelper.openDownloadedFile(context, dlState) },
                        modifier = Modifier.testTag("file_open_${message.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Open downloaded file",
                            tint = Color(0xFF10B981)
                        )
                    }
                    else -> IconButton(
                        onClick = {
                            scope.launch {
                                MediaDownloadHelper.saveDocumentOrFile(context, message, onLoadChunks)
                                    .onSuccess { done ->
                                        android.widget.Toast.makeText(
                                            context,
                                            "Saved to ${done.savedLocation}",
                                            android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    .onFailure { err ->
                                        android.widget.Toast.makeText(
                                            context,
                                            err.localizedMessage ?: "Download failed",
                                            android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                    }
                            }
                        },
                        modifier = Modifier.testTag("file_download_${message.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = "Download file",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            if (dlState is DownloadState.Downloading) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { (dlState.percent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
            } else if (dlState is DownloadState.Complete) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    TextButton(onClick = { MediaDownloadHelper.openDownloadedFile(context, dlState) }) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Open")
                    }
                    TextButton(onClick = { MediaDownloadHelper.shareDownloadedFile(context, dlState) }) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Share")
                    }
                }
            } else if (dlState is DownloadState.Failed) {
                Text(
                    text = dlState.message,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

