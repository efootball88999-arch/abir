package com.example

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Brush
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ai.configureAppCheck
import com.example.auth.authStateFlow
import com.example.data.BartaAccountRepository
import com.example.data.BartaRepository
import com.example.model.CallKind
import com.example.model.CallSession
import com.example.model.CallStatus
import com.example.model.UiState
import com.example.notifications.ActiveCallService
import com.example.notifications.AppForegroundTracker
import com.example.notifications.PipChatMonitorService
import com.example.notifications.PipNotificationHelper
import com.example.secret.SecretChatRepository
import com.example.secret.SecretSessionManager
import com.example.settings.AppLanguage
import com.example.settings.AppSettingsStore
import com.example.settings.ChatAlertAnimationStore
import com.example.settings.ChatCustomizationStore
import com.example.settings.PrivacySecurityStore
import com.example.settings.ReactionSettingsStore
import com.example.status.StatusItem
import com.example.status.StatusMediaType
import com.example.status.StatusRepository
import com.example.status.StatusSettingsStore
import com.example.ui.screens.FullScreenStatusViewerScreen
import com.example.ui.screens.StatusCreatorScreen
import com.example.ui.screens.StatusSettingsScreen
import com.example.ui.components.BartaAvatar
import com.example.ui.components.LiquidGlass
import com.example.ui.components.LiquidGlassNotificationController
import com.example.ui.components.LiquidGlassNotificationHost
import com.example.ui.components.MinimizedCallBanner
import com.example.ui.components.UpdateAvailableDialog
import com.example.ui.components.liquidGlassSurface
import com.example.update.AppRelease
import com.example.update.AppUpdatePreferences
import com.example.update.AppUpdateRepository
import com.example.update.isAppOwner
import com.example.update.isUpdateAvailable
import com.example.update.isUpdateMandatory
import com.example.update.openUpdateDownload
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BlockedContactsScreen
import com.example.ui.screens.CallScreen
import com.example.ui.screens.ChatAlertAnimationSettingsScreen
import com.example.ui.screens.ChatAppearanceScreen
import com.example.ui.screens.ChatMediaGalleryScreen
import com.example.ui.screens.ChatRoomScreen
import com.example.ui.screens.DevicesSessionsScreen
import com.example.ui.screens.HomeTabsScreen
import com.example.ui.screens.PrivacySecurityScreen
import com.example.ui.screens.ProfileChatInfoScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ReactionSettingsScreen
import com.example.ui.screens.SecretChatScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AppAppearanceStore
import com.example.ui.theme.BartaTheme
import com.example.ui.theme.LocalBartaColors
import com.example.viewmodel.CallViewModel
import com.example.viewmodel.ChatViewModel
import com.example.viewmodel.MainEvent
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.SecretChatViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private object BartaRoutes {
    const val HOME = "home"
    const val CHAT = "chat/{chatId}?search={search}"
    const val CHAT_INFO = "chat_info/{chatId}"
    const val CHAT_MEDIA_GALLERY = "chat_media_gallery/{chatId}"
    const val SECRET_CHAT = "secret_chat/{secretChatId}"
    const val PROFILE = "profile"
    const val SETTINGS = "settings"
    const val REACTION_SETTINGS = "reaction_settings"
    const val CHAT_ALERT_ANIMATION = "chat_alert_animation"
    const val PRIVACY_SECURITY = "privacy_security"
    const val BLOCKED_USERS = "blocked_users"
    const val DEVICES = "devices"
    const val CHAT_APPEARANCE = "chat_appearance"
    const val CHAT_APPEARANCE_CHAT = "chat_appearance/{chatId}"
    const val STATUS_CREATOR = "status_creator"
    const val STATUS_VIEWER = "status_viewer"
    const val STATUS_SETTINGS = "status_settings"

    fun chatRoute(chatId: String, openSearch: Boolean = false): String = "chat/$chatId?search=$openSearch"
    fun chatInfoRoute(chatId: String): String = "chat_info/$chatId"
    fun chatMediaGalleryRoute(chatId: String): String = "chat_media_gallery/$chatId"
    fun secretChatRoute(secretChatId: String): String = "secret_chat/$secretChatId"
    fun chatAppearanceChatRoute(chatId: String): String = "chat_appearance/$chatId"
}

data class PendingNotificationNav(
    val chatId: String? = null,
    val callId: String? = null,
    val callAction: String? = null
)

class MainActivity : ComponentActivity() {
    private val _pendingNav = MutableStateFlow<PendingNotificationNav?>(null)
    private val pendingNav: StateFlow<PendingNotificationNav?> = _pendingNav.asStateFlow()

    private val _isInPipMode = MutableStateFlow(false)
    private val isInPipMode: StateFlow<Boolean> = _isInPipMode.asStateFlow()

    @Volatile
    private var hasActiveCallForPip: Boolean = false

    @Volatile
    private var activeCallIsVideoForPip: Boolean = false

    @Volatile
    private var secureProtectionRequiredByCall: Boolean = false

    @Volatile
    private var onVideoCallScreenCaptureAttempt: (() -> Unit)? = null

    override fun attachBaseContext(newBase: Context) {
        val lang = AppSettingsStore.peekLanguageSync(newBase)
        super.attachBaseContext(AppSettingsStore.createLocalizedContext(newBase, lang))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must run before any Firebase AI Logic / ViewModel / Compose initialization.
        configureAppCheck(this, intent)
        AppAppearanceStore.load(this)
        AppSettingsStore.load(this)
        ChatCustomizationStore.load(this)
        ChatAlertAnimationStore.load(this)
        ReactionSettingsStore.load(this)
        PrivacySecurityStore.load(this)
        StatusSettingsStore.load(this)
        PipNotificationHelper.ensureChannels(this)
        PipNotificationHelper.cancelBackgroundNotification(this)
        PipChatMonitorService.stop(this)
        if (intent?.hasExtra(PipNotificationHelper.EXTRA_OPEN_CALL_ID) == true) {
            setCallWindowFlags(true)
        }
        consumeNotificationIntent(intent)
        enableEdgeToEdge()

        val initialLang = AppSettingsStore.peekLanguageSync(this)
        setContent {
            val appearance by AppAppearanceStore.settings.collectAsStateWithLifecycle()
            val appSettings by AppSettingsStore.settings.collectAsStateWithLifecycle()
            val privacyConfig by PrivacySecurityStore.config.collectAsStateWithLifecycle()
            val layoutDirection = if (appSettings.language == AppLanguage.AR) {
                LayoutDirection.Rtl
            } else {
                LayoutDirection.Ltr
            }

            var callRequiresSecure by remember { mutableStateOf(false) }
            val effectiveSecure = privacyConfig.screenshotProtectionEnabled || callRequiresSecure

            LaunchedEffect(effectiveSecure) {
                if (effectiveSecure) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            DisposableEffect(effectiveSecure) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && effectiveSecure) {
                    val callback = android.app.Activity.ScreenCaptureCallback {
                        val callAlert = onVideoCallScreenCaptureAttempt
                        if (callAlert != null && secureProtectionRequiredByCall) {
                            callAlert.invoke()
                            LiquidGlassNotificationController.showMessage(
                                title = "Screenshot Blocked",
                                message = "Video call protection is active. The other participant was notified.",
                                avatarColorHex = "#EF4444",
                                isAccentAqua = false
                            )
                        } else {
                            LiquidGlassNotificationController.showMessage(
                                title = "Screenshot Detected",
                                message = "Screenshot protection is enabled in PipVoice Privacy & Security.",
                                avatarColorHex = "#EF4444",
                                isAccentAqua = false
                            )
                        }
                    }
                    runCatching { registerScreenCaptureCallback(mainExecutor, callback) }
                    onDispose {
                        runCatching { unregisterScreenCaptureCallback(callback) }
                    }
                } else {
                    onDispose { }
                }
            }

            var appliedLang by remember { mutableStateOf(initialLang) }
            LaunchedEffect(appSettings.language) {
                if (appSettings.language != appliedLang) {
                    appliedLang = appSettings.language
                    this@MainActivity.recreate()
                }
            }

            CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                BartaTheme(
                    appearance = appearance,
                    fontScale = appSettings.fontSize.scale
                ) {
                    BartaAppNavigation(
                        pendingNav = pendingNav,
                        onConsumePendingNav = { _pendingNav.value = null },
                        isInPipMode = isInPipMode,
                        onUpdateActiveCallPipState = ::updateActiveCallPipState,
                        onUpdateCallSecureProtection = { required, onCapture ->
                            secureProtectionRequiredByCall = required
                            onVideoCallScreenCaptureAttempt = onCapture
                            callRequiresSecure = required
                        },
                        onRequestVideoPip = ::requestVideoPlayerPip
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        configureAppCheck(this, intent)
        if (intent.hasExtra(PipNotificationHelper.EXTRA_OPEN_CALL_ID)) {
            setCallWindowFlags(true)
        }
        consumeNotificationIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        AppForegroundTracker.isInForeground = true
    }

    override fun onStop() {
        AppForegroundTracker.isInForeground = false
        super.onStop()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (hasActiveCallForPip && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ratio = if (activeCallIsVideoForPip) Rational(9, 16) else Rational(4, 3)
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(ratio)
                .build()
            try {
                enterPictureInPictureMode(params)
            } catch (_: Throwable) {
                // Device may disallow PiP (e.g. disabled in system settings); ActiveCallService keeps call alive.
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        _isInPipMode.value = isInPictureInPictureMode
    }

    private fun updateActiveCallPipState(active: Boolean, isVideo: Boolean) {
        hasActiveCallForPip = active
        activeCallIsVideoForPip = isVideo
        runOnUiThread { setCallWindowFlags(active) }
    }

    private fun requestVideoPlayerPip() {
        if (hasActiveCallForPip) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            runCatching { enterPictureInPictureMode(params) }
        }
    }

    private fun setCallWindowFlags(active: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(active)
            setTurnScreenOn(active)
        } else {
            @Suppress("DEPRECATION")
            if (active) {
                window.addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            } else {
                window.clearFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            }
        }
        if (active) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun consumeNotificationIntent(intent: Intent?) {
        if (intent == null) return
        val chatId = intent.getStringExtra(PipNotificationHelper.EXTRA_OPEN_CHAT_ID)
        val callId = intent.getStringExtra(PipNotificationHelper.EXTRA_OPEN_CALL_ID)
        val callAction = intent.getStringExtra(PipNotificationHelper.EXTRA_CALL_ACTION)
        if (!chatId.isNullOrBlank() || !callId.isNullOrBlank()) {
            _pendingNav.value = PendingNotificationNav(
                chatId = chatId,
                callId = callId,
                callAction = callAction
            )
            intent.removeExtra(PipNotificationHelper.EXTRA_OPEN_CHAT_ID)
            intent.removeExtra(PipNotificationHelper.EXTRA_OPEN_CALL_ID)
            intent.removeExtra(PipNotificationHelper.EXTRA_CALL_ACTION)
        }
    }
}

@Composable
fun BartaAppNavigation(
    auth: FirebaseAuth = Firebase.auth,
    pendingNav: StateFlow<PendingNotificationNav?>? = null,
    onConsumePendingNav: () -> Unit = {},
    isInPipMode: StateFlow<Boolean>? = null,
    onUpdateActiveCallPipState: (active: Boolean, isVideo: Boolean) -> Unit = { _, _ -> },
    onUpdateCallSecureProtection: (required: Boolean, onCapture: (() -> Unit)?) -> Unit = { _, _ -> },
    onRequestVideoPip: () -> Unit = {}
) {
    val context = LocalContext.current
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        LaunchedEffect(Unit) {
            SecretSessionManager.lockAll(context)
            PipChatMonitorService.stop(context)
            ActiveCallService.stop(context)
            onUpdateActiveCallPipState(false, false)
            onUpdateCallSecureProtection(false, null)
        }
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedBartaApp(
                user = user,
                pendingNav = pendingNav,
                onConsumePendingNav = onConsumePendingNav,
                isInPipMode = isInPipMode,
                onUpdateActiveCallPipState = onUpdateActiveCallPipState,
                onUpdateCallSecureProtection = onUpdateCallSecureProtection,
                onRequestVideoPip = onRequestVideoPip
            )
        }
    }
}

@Composable
private fun AuthenticatedBartaApp(
    user: FirebaseUser,
    pendingNav: StateFlow<PendingNotificationNav?>?,
    onConsumePendingNav: () -> Unit,
    isInPipMode: StateFlow<Boolean>?,
    onUpdateActiveCallPipState: (active: Boolean, isVideo: Boolean) -> Unit,
    onUpdateCallSecureProtection: (required: Boolean, onCapture: (() -> Unit)?) -> Unit,
    onRequestVideoPip: () -> Unit
) {
    val context = LocalContext.current
    val uid = user.uid
    val mainViewModel: MainViewModel = viewModel(
        key = "main_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                MainViewModel(BartaRepository(db), uid)
            }
        }
    )

    val appSettings by AppSettingsStore.settings.collectAsStateWithLifecycle()
    val selfTitle = stringResource(R.string.chat_self_title)
    val selfWelcome = stringResource(R.string.chat_self_welcome)
    val incomingCall by mainViewModel.incomingCall.collectAsStateWithLifecycle()
    val allChatsState by mainViewModel.allChatsState.collectAsStateWithLifecycle()
    val profileState by mainViewModel.profileState.collectAsStateWithLifecycle()
    val peerHandlesByUid by mainViewModel.peerHandlesByUid.collectAsStateWithLifecycle()
    val currentProfile = (profileState as? UiState.Success)?.data
    val forwardTargetChats = (allChatsState as? UiState.Success)?.data.orEmpty()
    val lifecycleOwner = LocalLifecycleOwner.current

    var notifPermGranted by remember {
        mutableStateOf(PipNotificationHelper.hasNotificationPermission(context))
    }
    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifPermGranted = granted
        if (granted && appSettings.backgroundServiceEnabled) {
            PipChatMonitorService.startIfAllowed(context)
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifPermGranted) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(uid, appSettings.backgroundServiceEnabled, notifPermGranted) {
        if (appSettings.backgroundServiceEnabled && notifPermGranted) {
            PipChatMonitorService.startIfAllowed(context)
        } else {
            PipChatMonitorService.stop(context)
            PipNotificationHelper.cancelBackgroundNotification(context)
        }
    }

    val dbInstance = remember(context) {
        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
    }
    val accountRepository = remember(dbInstance) {
        BartaAccountRepository(dbInstance, Firebase.auth)
    }
    val statusRepository = remember(dbInstance) {
        StatusRepository(dbInstance, Firebase.auth)
    }
    val bartaRepository = remember(dbInstance) {
        BartaRepository(dbInstance)
    }
    val contactsState by mainViewModel.contactsState.collectAsStateWithLifecycle()
    val allContactsList = (contactsState as? UiState.Success)?.data.orEmpty()
    val myRichStatuses by remember(uid, statusRepository) {
        statusRepository.observeStatuses(uid)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val myHighlights = remember(myRichStatuses, uid) {
        myRichStatuses.filter { it.authorId == uid && it.isHighlighted }
    }
    var creatorInitialMode by remember { mutableStateOf(StatusMediaType.TEXT) }
    var viewerStatuses by remember { mutableStateOf<List<StatusItem>>(emptyList()) }
    var viewerStartIndex by remember { mutableStateOf(0) }

    LaunchedEffect(uid) {
        mainViewModel.ensureInitialized(user, selfTitle, selfWelcome)
        ReactionSettingsStore.syncFromRemote(context, dbInstance, uid)
        accountRepository.upsertCurrentDeviceSession(context)
    }

    LaunchedEffect(currentProfile?.handle, appSettings.showOnlineStatus, lifecycleOwner) {
        val handle = currentProfile?.handle.orEmpty()
        if (handle.isBlank() || !appSettings.showOnlineStatus) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                mainViewModel.updatePresence()
                delay(45_000L)
            }
        }
    }

    val navController = rememberNavController()
    val currentBackStack by navController.currentBackStackEntryAsState()
    val openChatId = remember(currentBackStack) {
        if (currentBackStack?.destination?.route == BartaRoutes.CHAT) {
            currentBackStack?.arguments?.getString("chatId")
        } else {
            null
        }
    }
    val inPip by (isInPipMode ?: remember { MutableStateFlow(false) })
        .collectAsStateWithLifecycle()
    val isDarkTheme = LocalBartaColors.current.isDark

    // Watch incoming messages across all chats and display the Liquid Glass animated notification banner
    val seenChatTimestamps = remember(uid) { mutableMapOf<String, Long>() }
    var chatsSeeded by remember(uid) { mutableStateOf(false) }
    LaunchedEffect(forwardTargetChats, appSettings.notificationsEnabled, openChatId, peerHandlesByUid) {
        if (forwardTargetChats.isEmpty()) return@LaunchedEffect
        if (!chatsSeeded) {
            forwardTargetChats.forEach { chat ->
                val ts = chat.lastMessageAt?.toDate()?.time ?: 0L
                seenChatTimestamps[chat.id] = ts
            }
            chatsSeeded = true
            return@LaunchedEffect
        }
        forwardTargetChats.forEach { chat ->
            val ts = chat.lastMessageAt?.toDate()?.time ?: 0L
            val prevTs = seenChatTimestamps[chat.id] ?: 0L
            if (ts > prevTs) {
                seenChatTimestamps[chat.id] = ts
                val isIncomingFromOther = chat.lastMessageSenderId.isNotBlank() &&
                    chat.lastMessageSenderId != uid
                val isNotViewingThisChat = chat.id != openChatId
                if (appSettings.notificationsEnabled && isIncomingFromOther && isNotViewingThisChat) {
                    val peerUid = chat.peerUidFor(uid)
                    val peerHandle = peerUid?.let { peerHandlesByUid[it] }
                    val title = chat.displayTitle(uid, selfTitle)
                    val preview = chat.lastMessageText.ifBlank { "New message" }
                    LiquidGlassNotificationController.showMessage(
                        title = title,
                        message = preview,
                        chatId = chat.id,
                        avatarColorHex = chat.displayColorHex(uid),
                        avatarPhotoBase64 = peerHandle?.photoBase64.orEmpty(),
                        isAccentAqua = false
                    )
                }
            }
        }
    }

    // Real-time OTA App Update System: detects newly published versions from Firestore /appReleases/latest
    val appUpdateRepo = remember(uid) {
        val databaseId = context.getString(R.string.firestore_database_id)
        AppUpdateRepository(FirebaseFirestore.getInstance(databaseId), Firebase.auth)
    }
    val latestRelease by remember(appUpdateRepo) {
        appUpdateRepo.observeLatestRelease()
    }.collectAsStateWithLifecycle(initialValue = null)
    val isOwnerUser = remember(user) { isAppOwner(user) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    val updateNotifDefaultTitle = stringResource(R.string.update_available_title)
    val updateOpenFailedToast = stringResource(R.string.update_open_url_failed_toast)

    LaunchedEffect(latestRelease?.versionCode, latestRelease?.downloadUrl, latestRelease?.mandatory) {
        val release = latestRelease ?: return@LaunchedEffect
        if (!isUpdateAvailable(release, BuildConfig.VERSION_CODE)) return@LaunchedEffect
        val mandatory = isUpdateMandatory(release, BuildConfig.VERSION_CODE)
        val dismissedVersion = AppUpdatePreferences.getDismissedVersionCode(context)
        val lastNotified = AppUpdatePreferences.getLastNotifiedVersionCode(context)

        if (lastNotified < release.versionCode) {
            AppUpdatePreferences.setLastNotifiedVersionCode(context, release.versionCode)
            val title = release.title.ifBlank { updateNotifDefaultTitle }
            LiquidGlassNotificationController.showUpdate(
                title = title,
                message = release.releaseNotes.ifBlank { "Version ${release.versionName} is ready to install." },
                versionLabel = "v${release.versionName}",
                onTap = { showUpdateDialog = true }
            )
            PipNotificationHelper.showUpdateAvailableNotification(
                context = context,
                title = title,
                versionName = release.versionName
            )
        }
        if (mandatory || dismissedVersion < release.versionCode) {
            showUpdateDialog = true
        }
    }

    // Active call state is hoisted above NavHost so minimizing keeps WebRTC/audio alive.
    var activeCallId by rememberSaveable { mutableStateOf<String?>(null) }
    var isCallMinimized by rememberSaveable { mutableStateOf(false) }

    val openCall: (String) -> Unit = { callId ->
        activeCallId = callId
        isCallMinimized = false
    }

    val activeCallViewModel: CallViewModel? = activeCallId?.let { callId ->
        viewModel(
            key = "call_${uid}_$callId",
            factory = viewModelFactory {
                initializer {
                    val app = checkNotNull(this[APPLICATION_KEY]) {
                        "APPLICATION_KEY missing from CreationExtras"
                    }
                    val databaseId = app.getString(R.string.firestore_database_id)
                    val db = FirebaseFirestore.getInstance(databaseId)
                    CallViewModel(BartaRepository(db), callId, uid)
                }
            }
        )
    }

    val activeCallState by (activeCallViewModel?.callState
        ?: remember { MutableStateFlow<UiState<CallSession?>>(UiState.Loading) })
        .collectAsStateWithLifecycle()
    val activeCallElapsedSeconds by (activeCallViewModel?.elapsedSeconds
        ?: remember { MutableStateFlow(0) })
        .collectAsStateWithLifecycle()

    val activeCallSession = (activeCallState as? UiState.Success)?.data
    val activeCallIsLive = activeCallSession != null &&
        activeCallSession.status in listOf(CallStatus.RINGING.raw, CallStatus.CONNECTED.raw)

    val availableContacts = remember(peerHandlesByUid, uid) {
        peerHandlesByUid.values
            .filter { it.userId.isNotBlank() && it.userId != uid }
            .map { handle ->
                val label = handle.displayName.ifBlank { "@${handle.handle}" }
                handle.userId to label
            }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
    }

    LaunchedEffect(
        activeCallId,
        activeCallIsLive,
        activeCallSession?.callType,
        activeCallSession?.callerName,
        activeCallSession?.calleeName
    ) {
        val session = activeCallSession
        if (activeCallId != null && activeCallIsLive && session != null) {
            ActiveCallService.start(
                context = context,
                callId = session.id,
                peerName = session.peerNameFor(uid),
                isVideo = session.kind() == CallKind.VIDEO
            )
        } else {
            ActiveCallService.stop(context)
        }
    }

    LaunchedEffect(activeCallIsLive, activeCallSession?.callType, incomingCall != null, incomingCall?.callType) {
        val hasCall = activeCallIsLive || incomingCall != null
        val isVideo = (activeCallIsLive && activeCallSession?.kind() == CallKind.VIDEO) ||
            incomingCall?.kind() == CallKind.VIDEO
        onUpdateActiveCallPipState(hasCall, isVideo)
    }

    val privacyConfig by PrivacySecurityStore.config.collectAsStateWithLifecycle()
    val isLiveVideoCall = activeCallIsLive && activeCallSession?.kind() == CallKind.VIDEO
    val callIsProtected = isLiveVideoCall && (
        privacyConfig.videoCallScreenshotProtectionEnabled ||
            activeCallSession?.isPrivacyProtected() == true
    )
    LaunchedEffect(callIsProtected, activeCallViewModel) {
        val vm = activeCallViewModel
        onUpdateCallSecureProtection(
            callIsProtected,
            if (callIsProtected && vm != null) ({ vm.reportScreenshotAttempt() }) else null
        )
    }

    var lastSeenScreenshotAlertMs by remember(activeCallId) { mutableStateOf(0L) }
    LaunchedEffect(activeCallSession?.lastScreenshotAlertAtMs, activeCallSession?.lastScreenshotAlertByUid) {
        val session = activeCallSession ?: return@LaunchedEffect
        val ts = session.lastScreenshotAlertAtMs
        if (ts > lastSeenScreenshotAlertMs) {
            lastSeenScreenshotAlertMs = ts
            if (session.lastScreenshotAlertByUid.isNotBlank() && session.lastScreenshotAlertByUid != uid) {
                val who = session.lastScreenshotAlertByName.ifBlank { session.peerNameFor(uid) }
                LiquidGlassNotificationController.showMessage(
                    title = "Screenshot Attempt Alert",
                    message = "$who may have taken a screenshot or recording during this video call.",
                    avatarColorHex = "#EF4444",
                    isAccentAqua = false
                )
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onUpdateActiveCallPipState(false, false)
            onUpdateCallSecureProtection(false, null)
        }
    }

    LaunchedEffect(mainViewModel) {
        mainViewModel.events.collect { event ->
            if (event is MainEvent.OpenCall && (activeCallId == null || isCallMinimized)) {
                openCall(event.callId)
            }
        }
    }

    val navTarget by (pendingNav ?: remember { MutableStateFlow<PendingNotificationNav?>(null) })
        .collectAsStateWithLifecycle()
    LaunchedEffect(navTarget, incomingCall, activeCallId, activeCallViewModel) {
        val target = navTarget ?: return@LaunchedEffect
        when {
            !target.callId.isNullOrBlank() -> {
                PipNotificationHelper.cancelCallNotification(context, target.callId)
                val matchingCall = incomingCall?.takeIf { it.id == target.callId }
                when (target.callAction) {
                    PipNotificationHelper.ACTION_END_CALL -> {
                        if (activeCallId == target.callId && activeCallViewModel != null) {
                            activeCallViewModel.endCall()
                        } else if (matchingCall != null) {
                            mainViewModel.declineIncomingCall(matchingCall)
                        }
                    }
                    PipNotificationHelper.ACTION_DECLINE_CALL -> {
                        if (matchingCall != null) {
                            mainViewModel.declineIncomingCall(matchingCall)
                        }
                    }
                    else -> {
                        if (target.callAction == PipNotificationHelper.ACTION_ANSWER_CALL && matchingCall != null) {
                            mainViewModel.acceptIncomingCall(matchingCall)
                        }
                        openCall(target.callId)
                    }
                }
                onConsumePendingNav()
            }
            !target.chatId.isNullOrBlank() -> {
                if (activeCallId != null) {
                    isCallMinimized = true
                }
                navController.navigate(BartaRoutes.chatRoute(target.chatId)) {
                    launchSingleTop = true
                }
                onConsumePendingNav()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = BartaRoutes.HOME,
            enterTransition = {
                slideInHorizontally(
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                    initialOffsetX = { fullWidth -> fullWidth / 4 }
                ) + fadeIn(animationSpec = tween(durationMillis = 260)) +
                    scaleIn(initialScale = 0.96f, animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing))
            },
            exitTransition = {
                slideOutHorizontally(
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                    targetOffsetX = { fullWidth -> -fullWidth / 6 }
                ) + fadeOut(animationSpec = tween(durationMillis = 200))
            },
            popEnterTransition = {
                slideInHorizontally(
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                    initialOffsetX = { fullWidth -> -fullWidth / 6 }
                ) + fadeIn(animationSpec = tween(durationMillis = 240))
            },
            popExitTransition = {
                slideOutHorizontally(
                    animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                    targetOffsetX = { fullWidth -> fullWidth / 4 }
                ) + fadeOut(animationSpec = tween(durationMillis = 220))
            }
        ) {
            composable(BartaRoutes.HOME) {
                HomeTabsScreen(
                    currentUserId = uid,
                    viewModel = mainViewModel,
                    onOpenChat = { chatId ->
                        navController.navigate(BartaRoutes.chatRoute(chatId))
                    },
                    onOpenCall = openCall,
                    onOpenProfile = {
                        navController.navigate(BartaRoutes.PROFILE)
                    },
                    onOpenSettings = {
                        navController.navigate(BartaRoutes.SETTINGS)
                    },
                    onOpenChatAppearance = {
                        navController.navigate(BartaRoutes.CHAT_APPEARANCE)
                    },
                    statusRepository = statusRepository,
                    onOpenStatusCreator = { mode ->
                        creatorInitialMode = mode
                        navController.navigate(BartaRoutes.STATUS_CREATOR)
                    },
                    onOpenStatusViewer = { list, idx ->
                        viewerStatuses = list
                        viewerStartIndex = idx
                        navController.navigate(BartaRoutes.STATUS_VIEWER)
                    },
                    onOpenStatusSettings = {
                        navController.navigate(BartaRoutes.STATUS_SETTINGS)
                    }
                )
            }

            composable(
                route = BartaRoutes.CHAT,
                arguments = listOf(
                    navArgument("chatId") { type = NavType.StringType },
                    navArgument("search") {
                        type = NavType.BoolType
                        defaultValue = false
                    }
                )
            ) { backStackEntry ->
                val chatId = backStackEntry.arguments?.getString("chatId").orEmpty()
                val openSearch = backStackEntry.arguments?.getBoolean("search") ?: false
                val chatViewModel: ChatViewModel = viewModel(
                    key = "chat_${uid}_$chatId",
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY]) {
                                "APPLICATION_KEY missing from CreationExtras"
                            }
                            val databaseId = app.getString(R.string.firestore_database_id)
                            val db = FirebaseFirestore.getInstance(databaseId)
                            ChatViewModel(BartaRepository(db), chatId, uid)
                        }
                    }
                )
                val chatMatch = forwardTargetChats.firstOrNull { it.id == chatId }
                val peerUid = chatMatch?.peerUidFor(uid)
                val peerHandle = peerUid?.let { peerHandlesByUid[it] }
                ChatRoomScreen(
                    currentUserId = uid,
                    viewModel = chatViewModel,
                    forwardTargetChats = forwardTargetChats,
                    isPeerOnline = peerHandle?.isOnlineNow() == true,
                    peerLastSeenMillis = peerHandle?.visibleLastSeenMillis() ?: 0L,
                    peerPhotoBase64 = peerHandle?.visiblePhotoBase64().orEmpty(),
                    peerHandlesByUid = peerHandlesByUid,
                    myDisplayName = currentProfile?.displayName?.ifBlank { user.displayName.orEmpty() }?.ifBlank { "You" } ?: "You",
                    myAvatarColorHex = currentProfile?.avatarColorHex.orEmpty().ifBlank { "#4F46E5" },
                    myPhotoBase64 = currentProfile?.photoBase64.orEmpty(),
                    onBack = { navController.popBackStack() },
                    onOpenCall = openCall,
                    onOpenSecretChat = { secretChatId ->
                        navController.navigate(BartaRoutes.secretChatRoute(secretChatId)) {
                            launchSingleTop = true
                        }
                    },
                    onOpenCustomizeChat = {
                        navController.navigate(BartaRoutes.chatAppearanceChatRoute(chatId))
                    },
                    onOpenProfileInfo = {
                        navController.navigate(BartaRoutes.chatInfoRoute(chatId))
                    },
                    onOpenMediaGallery = {
                        navController.navigate(BartaRoutes.chatMediaGalleryRoute(chatId))
                    },
                    onRequestVideoPip = onRequestVideoPip,
                    initialOpenSearch = openSearch
                )
            }

            composable(
                route = BartaRoutes.CHAT_INFO,
                arguments = listOf(navArgument("chatId") { type = NavType.StringType })
            ) { backStackEntry ->
                val chatId = backStackEntry.arguments?.getString("chatId").orEmpty()
                val chatViewModel: ChatViewModel = viewModel(
                    key = "chat_${uid}_$chatId",
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY]) {
                                "APPLICATION_KEY missing from CreationExtras"
                            }
                            val databaseId = app.getString(R.string.firestore_database_id)
                            val db = FirebaseFirestore.getInstance(databaseId)
                            ChatViewModel(BartaRepository(db), chatId, uid)
                        }
                    }
                )
                val chatMatch = forwardTargetChats.firstOrNull { it.id == chatId }
                val peerUid = chatMatch?.peerUidFor(uid)
                val peerHandle = peerUid?.let { peerHandlesByUid[it] }
                val contactsState by mainViewModel.contactsState.collectAsStateWithLifecycle()
                val allContacts = (contactsState as? UiState.Success)?.data.orEmpty()
                ProfileChatInfoScreen(
                    currentUserId = uid,
                    chatViewModel = chatViewModel,
                    accountRepository = accountRepository,
                    peerHandle = peerHandle,
                    allChats = forwardTargetChats,
                    allContacts = allContacts,
                    onBack = { navController.popBackStack() },
                    onOpenCall = openCall,
                    onOpenCustomizeChat = {
                        navController.navigate(BartaRoutes.chatAppearanceChatRoute(chatId))
                    },
                    onOpenReactionSettings = {
                        navController.navigate(BartaRoutes.REACTION_SETTINGS)
                    },
                    onOpenMediaGallery = {
                        navController.navigate(BartaRoutes.chatMediaGalleryRoute(chatId))
                    },
                    onSearchInConversation = {
                        navController.navigate(BartaRoutes.chatRoute(chatId, openSearch = true)) {
                            popUpTo(BartaRoutes.chatRoute(chatId, openSearch = false)) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(
                route = BartaRoutes.CHAT_MEDIA_GALLERY,
                arguments = listOf(navArgument("chatId") { type = NavType.StringType })
            ) { backStackEntry ->
                val chatId = backStackEntry.arguments?.getString("chatId").orEmpty()
                val chatViewModel: ChatViewModel = viewModel(
                    key = "chat_${uid}_$chatId",
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY]) {
                                "APPLICATION_KEY missing from CreationExtras"
                            }
                            val databaseId = app.getString(R.string.firestore_database_id)
                            val db = FirebaseFirestore.getInstance(databaseId)
                            ChatViewModel(BartaRepository(db), chatId, uid)
                        }
                    }
                )
                ChatMediaGalleryScreen(
                    viewModel = chatViewModel,
                    onBack = { navController.popBackStack() },
                    onRequestVideoPip = onRequestVideoPip
                )
            }

            composable(
                route = BartaRoutes.SECRET_CHAT,
                arguments = listOf(navArgument("secretChatId") { type = NavType.StringType })
            ) { backStackEntry ->
                val secretChatId = backStackEntry.arguments?.getString("secretChatId").orEmpty()
                val myDisplayName = currentProfile?.displayName?.ifBlank { user.displayName.orEmpty() }
                    ?.ifBlank { "Me" } ?: "Me"
                val secretViewModel: SecretChatViewModel = viewModel(
                    key = "secret_${uid}_$secretChatId",
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY]) {
                                "APPLICATION_KEY missing from CreationExtras"
                            }
                            val databaseId = app.getString(R.string.firestore_database_id)
                            val db = FirebaseFirestore.getInstance(databaseId)
                            SecretChatViewModel(
                                repository = SecretChatRepository(db),
                                secretChatId = secretChatId,
                                currentUserId = uid,
                                currentUserName = myDisplayName
                            )
                        }
                    }
                )
                SecretChatScreen(
                    currentUserId = uid,
                    viewModel = secretViewModel,
                    onExit = { navController.popBackStack() }
                )
            }

            composable(BartaRoutes.PROFILE) {
                ProfileScreen(
                    viewModel = mainViewModel,
                    onBack = { navController.popBackStack() },
                    highlightedStatuses = myHighlights,
                    onOpenHighlight = { list, idx ->
                        viewerStatuses = list
                        viewerStartIndex = idx
                        navController.navigate(BartaRoutes.STATUS_VIEWER)
                    }
                )
            }

            composable(BartaRoutes.SETTINGS) {
                SettingsScreen(
                    viewModel = mainViewModel,
                    currentUserId = uid,
                    firestore = dbInstance,
                    accountRepository = accountRepository,
                    latestRelease = latestRelease,
                    isAppOwner = isOwnerUser,
                    appUpdateRepository = appUpdateRepo,
                    onShowUpdateDialog = { showUpdateDialog = true },
                    onBack = { navController.popBackStack() },
                    onOpenProfile = { navController.navigate(BartaRoutes.PROFILE) },
                    onOpenChatAppearance = { navController.navigate(BartaRoutes.CHAT_APPEARANCE) },
                    onOpenReactionSettings = { navController.navigate(BartaRoutes.REACTION_SETTINGS) },
                    onOpenChatAlertAnimation = { navController.navigate(BartaRoutes.CHAT_ALERT_ANIMATION) },
                    onOpenPrivacySecurity = { navController.navigate(BartaRoutes.PRIVACY_SECURITY) },
                    onOpenBlockedUsers = { navController.navigate(BartaRoutes.BLOCKED_USERS) },
                    onOpenDevices = { navController.navigate(BartaRoutes.DEVICES) },
                    onOpenStatusSettings = { navController.navigate(BartaRoutes.STATUS_SETTINGS) }
                )
            }

            composable(BartaRoutes.STATUS_CREATOR) {
                StatusCreatorScreen(
                    myProfile = currentProfile,
                    contacts = allContactsList,
                    statusRepository = statusRepository,
                    initialMode = creatorInitialMode,
                    onBack = { navController.popBackStack() },
                    onPosted = { navController.popBackStack() }
                )
            }

            composable(BartaRoutes.STATUS_VIEWER) {
                FullScreenStatusViewerScreen(
                    currentUserId = uid,
                    myProfile = currentProfile,
                    statuses = viewerStatuses,
                    initialIndex = viewerStartIndex,
                    firestore = dbInstance,
                    statusRepository = statusRepository,
                    bartaRepository = bartaRepository,
                    accountRepository = accountRepository,
                    onDismiss = { navController.popBackStack() }
                )
            }

            composable(BartaRoutes.STATUS_SETTINGS) {
                StatusSettingsScreen(
                    currentUserId = uid,
                    myProfile = currentProfile,
                    contacts = allContactsList,
                    firestore = dbInstance,
                    statusRepository = statusRepository,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(BartaRoutes.REACTION_SETTINGS) {
                ReactionSettingsScreen(
                    firestore = dbInstance,
                    currentUserId = uid,
                    onBack = { navController.popBackStack() },
                    onOpenChatAlertAnimation = { navController.navigate(BartaRoutes.CHAT_ALERT_ANIMATION) }
                )
            }

            composable(BartaRoutes.CHAT_ALERT_ANIMATION) {
                ChatAlertAnimationSettingsScreen(
                    onBack = { navController.popBackStack() }
                )
            }

            composable(BartaRoutes.PRIVACY_SECURITY) {
                PrivacySecurityScreen(
                    mainViewModel = mainViewModel,
                    accountRepository = accountRepository,
                    onBack = { navController.popBackStack() },
                    onOpenBlockedUsers = { navController.navigate(BartaRoutes.BLOCKED_USERS) },
                    onOpenDevices = { navController.navigate(BartaRoutes.DEVICES) }
                )
            }

            composable(BartaRoutes.BLOCKED_USERS) {
                BlockedContactsScreen(
                    currentUserId = uid,
                    accountRepository = accountRepository,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(BartaRoutes.DEVICES) {
                DevicesSessionsScreen(
                    currentUserId = uid,
                    accountRepository = accountRepository,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(BartaRoutes.CHAT_APPEARANCE) {
                ChatAppearanceScreen(
                    chatId = null,
                    myName = currentProfile?.displayName?.ifBlank { user.displayName.orEmpty() }?.ifBlank { "You" } ?: "You",
                    myColorHex = currentProfile?.avatarColorHex.orEmpty().ifBlank { "#4F46E5" },
                    myPhotoBase64 = currentProfile?.photoBase64.orEmpty(),
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = BartaRoutes.CHAT_APPEARANCE_CHAT,
                arguments = listOf(navArgument("chatId") { type = NavType.StringType })
            ) { backStackEntry ->
                val targetChatId = backStackEntry.arguments?.getString("chatId").orEmpty()
                val chatMatch = forwardTargetChats.firstOrNull { it.id == targetChatId }
                val peerUid = chatMatch?.peerUidFor(uid)
                val peerHandle = peerUid?.let { peerHandlesByUid[it] }
                val chatDisplayTitle = chatMatch?.displayTitle(uid, selfTitle).orEmpty()
                ChatAppearanceScreen(
                    chatId = targetChatId,
                    chatTitle = chatDisplayTitle,
                    peerPhotoBase64 = peerHandle?.photoBase64.orEmpty(),
                    myName = currentProfile?.displayName?.ifBlank { user.displayName.orEmpty() }?.ifBlank { "You" } ?: "You",
                    myColorHex = currentProfile?.avatarColorHex.orEmpty().ifBlank { "#4F46E5" },
                    myPhotoBase64 = currentProfile?.photoBase64.orEmpty(),
                    onBack = { navController.popBackStack() }
                )
            }
        }

        // Keep CallScreen composed whenever a call is active so minimizing never drops media.
        if (activeCallId != null && activeCallViewModel != null) {
            CallScreen(
                currentUserId = uid,
                viewModel = activeCallViewModel,
                availableContacts = availableContacts,
                isInPipMode = inPip,
                isMinimized = isCallMinimized,
                onMinimize = { isCallMinimized = true },
                onCallFinished = {
                    activeCallId = null
                    isCallMinimized = false
                    ActiveCallService.stop(context)
                }
            )
        }

        // Draggable floating bar while talking and using other screens in the app.
        AnimatedVisibility(
            visible = activeCallIsLive && isCallMinimized && !inPip,
            enter = slideInVertically { -it },
            exit = slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            val session = activeCallSession
            if (session != null && activeCallViewModel != null) {
                MinimizedCallBanner(
                    call = session,
                    currentUserId = uid,
                    elapsedSeconds = activeCallElapsedSeconds,
                    onExpand = { isCallMinimized = false },
                    onToggleMute = activeCallViewModel::toggleMute,
                    onEndCall = activeCallViewModel::endCall
                )
            }
        }

        val showIncomingBanner = incomingCall != null &&
            (activeCallId != incomingCall?.id || isCallMinimized) &&
            !inPip
        AnimatedVisibility(
            visible = showIncomingBanner,
            enter = slideInVertically { -it },
            exit = slideOutVertically { -it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = if (activeCallIsLive && isCallMinimized) 78.dp else 0.dp)
        ) {
            incomingCall?.let { call ->
                IncomingCallOverlayBanner(
                    call = call,
                    onOpen = { openCall(call.id) },
                    onAccept = {
                        mainViewModel.acceptIncomingCall(call)
                        openCall(call.id)
                    },
                    onDecline = { mainViewModel.declineIncomingCall(call) }
                )
            }
        }

        // Animated Liquid Glass in-app notification overlay (above all screens)
        if (!inPip) {
            val topOffset = when {
                showIncomingBanner -> 88.dp
                activeCallIsLive && isCallMinimized -> 78.dp
                else -> 0.dp
            }
            LiquidGlassNotificationHost(
                isDark = isDarkTheme,
                topOffsetDp = topOffset,
                onOpenChat = { targetChatId ->
                    if (activeCallId != null) {
                        isCallMinimized = true
                    }
                    navController.navigate(BartaRoutes.chatRoute(targetChatId)) {
                        launchSingleTop = true
                    }
                },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }

        val activeUpdateRelease = latestRelease
        if (showUpdateDialog && activeUpdateRelease != null &&
            isUpdateAvailable(activeUpdateRelease, BuildConfig.VERSION_CODE)
        ) {
            val mandatory = isUpdateMandatory(activeUpdateRelease, BuildConfig.VERSION_CODE)
            UpdateAvailableDialog(
                release = activeUpdateRelease,
                mandatory = mandatory,
                onDownloadAndInstall = {
                    val launched = openUpdateDownload(context, activeUpdateRelease.downloadUrl)
                    if (!launched) {
                        android.widget.Toast.makeText(
                            context,
                            updateOpenFailedToast,
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                onLater = {
                    if (!mandatory) {
                        AppUpdatePreferences.setDismissedVersionCode(context, activeUpdateRelease.versionCode)
                        showUpdateDialog = false
                    }
                }
            )
        }
    }
}

@Composable
private fun IncomingCallOverlayBanner(
    call: CallSession,
    onOpen: () -> Unit,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .liquidGlassSurface(
                shape = LiquidGlass.CardShape,
                isDark = true,
                tintBrush = Brush.linearGradient(
                    listOf(
                        Color(0xFF1F223D).copy(alpha = 0.90f),
                        LiquidGlass.VioletDeep.copy(alpha = 0.58f),
                        Color(0xFF18363B).copy(alpha = 0.88f)
                    )
                ),
                borderWidth = 1.5.dp,
                shadowElevation = 14.dp,
                causticColor = LiquidGlass.Violet,
                iridescentBorder = true
            )
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("incoming_call_banner")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BartaAvatar(
                name = call.callerName,
                colorHex = call.callerColorHex,
                size = 46.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = call.callerName,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (call.kind() == CallKind.VIDEO) {
                        "↙ Incoming • Video Call"
                    } else {
                        "↙ Incoming • Audio Call"
                    },
                    color = Color(0xFF2CE0D5),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Surface(
                onClick = onDecline,
                shape = CircleShape,
                color = Color(0xFFE53935),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("banner_decline_call")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.CallEnd,
                        contentDescription = stringResource(R.string.call_decline_button),
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Surface(
                onClick = onAccept,
                shape = CircleShape,
                color = LiquidGlass.Aqua,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("banner_accept_call")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Call,
                        contentDescription = stringResource(R.string.call_accept_button),
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}
