package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardReturn
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.auth.PendingRegistrationStore
import com.example.auth.SavedAccountsStore
import com.example.auth.getGoogleIdTokenForReauth
import com.example.auth.signOutUser
import com.example.data.AccountAuthProviderKind
import com.example.data.BartaAccountRepository
import com.example.data.DeleteAccountOutcome
import com.example.model.UiState
import com.example.notifications.ActiveCallService
import com.example.notifications.PipChatMonitorService
import com.example.notifications.PipNotificationHelper
import com.example.secret.SecretSessionManager
import com.example.settings.AppFontSize
import com.example.settings.AppLanguage
import com.example.settings.AppSettingsStore
import com.example.settings.ChatAlertAnimationStore
import com.example.settings.ChatCustomizationStore
import com.example.settings.ChatTranslateLanguage
import com.example.settings.PrivacySecurityStore
import com.example.settings.ReactionSettingsStore
import com.example.settings.TranslateLanguage
import com.example.settings.VideoCallResolution
import com.example.ui.components.BartaAvatar
import com.example.BuildConfig
import com.google.firebase.firestore.FirebaseFirestore
import androidx.compose.ui.graphics.RectangleShape
import com.example.ui.components.LiquidGlass
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.LiquidGlassDialog
import com.example.ui.components.LiquidGlassInsetBox
import com.example.ui.components.LiquidGlassNotificationController
import com.example.ui.components.LiquidGlassOptionRow
import com.example.ui.components.PublishUpdateDialog
import com.example.ui.components.liquidGlassSurface
import com.example.ui.theme.AppAccentStyle
import com.example.ui.theme.AppAppearanceStore
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalBartaColors
import com.example.update.AppRelease
import com.example.update.AppUpdateRepository
import com.example.update.isUpdateAvailable
import com.example.viewmodel.MainViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    currentUserId: String = "",
    firestore: FirebaseFirestore? = null,
    accountRepository: BartaAccountRepository? = null,
    latestRelease: AppRelease? = null,
    isAppOwner: Boolean = false,
    appUpdateRepository: AppUpdateRepository? = null,
    onShowUpdateDialog: () -> Unit = {},
    onBack: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenChatAppearance: () -> Unit = {},
    onOpenReactionSettings: () -> Unit = {},
    onOpenChatAlertAnimation: () -> Unit = {},
    onOpenPrivacySecurity: () -> Unit = {},
    onOpenBlockedUsers: () -> Unit = {},
    onOpenDevices: () -> Unit = {},
    onOpenAccountSwitcher: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val bartaColors = LocalBartaColors.current
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val settings by AppSettingsStore.settings.collectAsStateWithLifecycle()
    val appearance by AppAppearanceStore.settings.collectAsStateWithLifecycle()
    val chatCustom by ChatCustomizationStore.globalConfig.collectAsStateWithLifecycle()
    val reactionSettings by ReactionSettingsStore.settings.collectAsStateWithLifecycle()
    val chatAlertConfig by ChatAlertAnimationStore.config.collectAsStateWithLifecycle()
    val privacyConfig by PrivacySecurityStore.config.collectAsStateWithLifecycle()
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val profile = (profileState as? UiState.Success)?.data

    var hasNotifPermission by remember {
        mutableStateOf(PipNotificationHelper.hasNotificationPermission(context))
    }
    var cacheBytes by remember {
        mutableLongStateOf(AppSettingsStore.computeCacheSizeBytes(context))
    }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showResolutionDialog by remember { mutableStateOf(false) }
    var showSpeakLangDialog by remember { mutableStateOf(false) }
    var showHearLangDialog by remember { mutableStateOf(false) }
    var showChatTargetLangDialog by remember { mutableStateOf(false) }
    var showNotifSoundDialog by remember { mutableStateOf(false) }
    var showDisappearingDialog by remember { mutableStateOf(false) }
    var showSecretGuideDialog by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var showPrivacyPolicyDialog by remember { mutableStateOf(false) }
    var showTermsDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var isDeletingAccount by remember { mutableStateOf(false) }
    var deleteReauthProvider by remember { mutableStateOf<AccountAuthProviderKind?>(null) }
    var deleteAccountError by remember { mutableStateOf<String?>(null) }
    var showPublishUpdateDialog by remember { mutableStateOf(false) }
    var isCheckingUpdates by remember { mutableStateOf(false) }
    var isPublishingUpdate by remember { mutableStateOf(false) }
    var publishUpdateError by remember { mutableStateOf<String?>(null) }

    val testNotifSentMsg = stringResource(R.string.settings_test_notification_sent)
    val cacheClearedMsg = stringResource(R.string.settings_cache_cleared)
    val upToDateMsg = stringResource(R.string.update_up_to_date_toast, BuildConfig.VERSION_NAME)
    val updateCheckFailedMsg = stringResource(R.string.update_check_failed_toast)
    val updateCheckingMsg = stringResource(R.string.update_checking_msg)

    var pendingPermAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var permissionPromptInfo by remember { mutableStateOf<Triple<String, String, String>?>(null) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
        if (granted) {
            pendingPermAction?.invoke()
            if (settings.backgroundServiceEnabled) {
                PipChatMonitorService.startIfAllowed(context)
            }
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Notification permission is needed to enable this alert.")
            }
        }
        pendingPermAction = null
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            pendingPermAction?.invoke()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Microphone permission is required for Live Voice Translate.")
            }
        }
        pendingPermAction = null
    }

    fun requestOrEnableNotifPermission(title: String, reason: String, onAllowed: () -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || hasNotifPermission) {
            onAllowed()
        } else {
            pendingPermAction = onAllowed
            permissionPromptInfo = Triple(title, reason, Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun requestOrEnableMicPermission(title: String, reason: String, onAllowed: () -> Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            onAllowed()
        } else {
            pendingPermAction = onAllowed
            permissionPromptInfo = Triple(title, reason, Manifest.permission.RECORD_AUDIO)
        }
    }

    LiquidGlassBackdrop(isDark = bartaColors.isDark) {
    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = bartaColors.headerContainer,
                    titleContentColor = bartaColors.onHeaderContainer,
                    navigationIconContentColor = bartaColors.onHeaderContainer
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
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Account & 2. Profile Settings
            item {
                SettingsSectionHeader("1. Account & 2. Profile Settings")
                SettingsGroupCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenProfile)
                            .padding(14.dp)
                            .testTag("settings_open_profile_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        BartaAvatar(
                            name = profile?.displayName.orEmpty().ifBlank { "PipVoice" },
                            colorHex = profile?.avatarColorHex.orEmpty().ifBlank { "#4F46E5" },
                            photoBase64 = profile?.photoBase64.orEmpty(),
                            isOnline = settings.showOnlineStatus,
                            size = 52.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile?.displayName.orEmpty().ifBlank { stringResource(R.string.profile_title) },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "@${profile?.handle.orEmpty()} • ${profile?.email.orEmpty().ifBlank { stringResource(R.string.settings_profile_subtitle) }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.Filled.ManageAccounts,
                        title = "Account Settings",
                        subtitle = profile?.email?.ifBlank { "Manage Google account & profile identity" }
                            ?: "Manage Google account & profile identity",
                        onClick = onOpenProfile,
                        testTag = "settings_account_row"
                    )
                }
            }

            // 3. Privacy & Security, 11. Blocked Contacts, 12. Devices & Active Sessions
            item {
                SettingsSectionHeader("3. Privacy, Security & Access")
                SettingsGroupCard {
                    SettingsActionRow(
                        icon = Icons.Filled.Security,
                        title = "Privacy & Security",
                        subtitle = "Last seen, photo, bio, 2-step verification & screenshot guard",
                        onClick = onOpenPrivacySecurity,
                        testTag = "settings_privacy_security_row"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.Filled.Block,
                        title = "Blocked Contacts",
                        subtitle = "Manage restricted and blocked users",
                        onClick = onOpenBlockedUsers,
                        testTag = "settings_blocked_users_row"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.Filled.Devices,
                        title = "Devices & Active Sessions",
                        subtitle = "View active logins & sign out remote sessions",
                        onClick = onOpenDevices,
                        testTag = "settings_devices_row"
                    )
                }
            }

            // 6. Reaction & Animation Settings
            item {
                SettingsSectionHeader("6. Reaction & Animation Settings")
                SettingsGroupCard {
                    val animSummary = buildString {
                        append(if (reactionSettings.animationsEnabled) "Animations ON" else "Animations OFF")
                        append(" • ")
                        append(if (reactionSettings.soundEnabled) "Sound ON" else "Sound OFF")
                        append(" • ${reactionSettings.durationSeconds}s • ${reactionSettings.size.label}")
                    }
                    SettingsActionRow(
                        icon = Icons.Filled.EmojiEmotions,
                        title = "Reaction & Animation Settings",
                        subtitle = animSummary,
                        onClick = onOpenReactionSettings,
                        testTag = "settings_reaction_animation_row"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    val chatAnimSummary = buildString {
                        if (!chatAlertConfig.enabled) {
                            append("Off")
                        } else {
                            append(chatAlertConfig.style.title)
                            append(" • ")
                            append(
                                if (chatAlertConfig.mode == com.example.settings.ChatCardAnimationMode.UNTIL_SEEN) {
                                    "Until seen"
                                } else {
                                    "${chatAlertConfig.durationSeconds}s"
                                }
                            )
                        }
                    }
                    SettingsActionRow(
                        icon = Icons.Filled.AutoAwesome,
                        title = "Chat Card Message Animation",
                        subtitle = chatAnimSummary,
                        onClick = onOpenChatAlertAnimation,
                        testTag = "settings_chat_alert_animation_row"
                    )
                }
            }

            // 9. Appearance & Themes + 10. Language Settings
            item {
                SettingsSectionHeader("9. Appearance & 10. Language")
                SettingsGroupCard {
                    SettingsActionRow(
                        icon = Icons.Filled.Palette,
                        title = "Chat Appearance & Themes",
                        subtitle = "${chatCustom.bubbleStyle.displayName} • Avatars, colors, fonts & live preview",
                        onClick = onOpenChatAppearance,
                        testTag = "settings_chat_appearance_row"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.Filled.Language,
                        title = stringResource(R.string.settings_language),
                        subtitle = settings.language.nativeName,
                        onClick = { showLanguageDialog = true },
                        testTag = "settings_language_row"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                    // Theme mode chips
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Filled.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = stringResource(R.string.settings_theme),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val labels = mapOf(
                                AppThemeMode.SYSTEM to stringResource(R.string.settings_theme_system),
                                AppThemeMode.LIGHT to stringResource(R.string.settings_theme_light),
                                AppThemeMode.DARK to stringResource(R.string.settings_theme_dark)
                            )
                            AppThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = appearance.themeMode == mode,
                                    onClick = { AppAppearanceStore.setThemeMode(context, mode) },
                                    label = { Text(labels[mode].orEmpty()) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.settings_accent),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            AppAccentStyle.entries.forEach { accent ->
                                val selected = appearance.accentStyle == accent
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(accent.primaryLight)
                                        .border(
                                            width = if (selected) 3.dp else 1.dp,
                                            color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                            shape = CircleShape
                                        )
                                        .clickable { AppAppearanceStore.setAccentStyle(context, accent) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                    // Font size chips
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Filled.FormatSize, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = stringResource(R.string.settings_font_size),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val fontLabels = mapOf(
                                AppFontSize.SMALL to stringResource(R.string.settings_font_small),
                                AppFontSize.NORMAL to stringResource(R.string.settings_font_normal),
                                AppFontSize.LARGE to stringResource(R.string.settings_font_large)
                            )
                            AppFontSize.entries.forEach { size ->
                                FilterChip(
                                    selected = settings.fontSize == size,
                                    onClick = { AppSettingsStore.update(context) { it.copy(fontSize = size) } },
                                    label = { Text(fontLabels[size].orEmpty()) }
                                )
                            }
                        }
                    }
                }
            }

            // 3. Notifications & Background Call Alerts
            item {
                SettingsSectionHeader(stringResource(R.string.settings_section_notifications))
                SettingsGroupCard {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        SettingsActionRow(
                            icon = Icons.Filled.NotificationsActive,
                            title = stringResource(R.string.settings_notification_perm),
                            subtitle = if (hasNotifPermission) {
                                stringResource(R.string.settings_notification_perm_granted)
                            } else {
                                stringResource(R.string.settings_notification_perm_needed)
                            },
                            onClick = {
                                if (!hasNotifPermission) {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            testTag = "settings_notif_perm_row"
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    }
                    SettingsSwitchRow(
                        icon = Icons.Filled.Notifications,
                        title = stringResource(R.string.settings_msg_notifications),
                        subtitle = stringResource(R.string.settings_msg_notifications_desc),
                        checked = settings.notificationsEnabled,
                        onCheckedChange = { checked ->
                            if (checked) {
                                requestOrEnableNotifPermission(
                                    title = "Enable Message Notifications",
                                    reason = "Allow notification permission so PipVoice can alert you when new messages arrive."
                                ) {
                                    AppSettingsStore.update(context) { it.copy(notificationsEnabled = true) }
                                }
                            } else {
                                AppSettingsStore.update(context) { it.copy(notificationsEnabled = false) }
                            }
                        },
                        testTag = "settings_msg_notif_switch"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsSwitchRow(
                        icon = Icons.Filled.Call,
                        title = stringResource(R.string.settings_call_notifications),
                        subtitle = stringResource(R.string.settings_call_notifications_desc),
                        checked = settings.callAlertsEnabled,
                        onCheckedChange = { checked ->
                            if (checked) {
                                requestOrEnableNotifPermission(
                                    title = "Enable Call Alerts",
                                    reason = "Allow notification permission so incoming audio and video calls can ring properly."
                                ) {
                                    AppSettingsStore.update(context) { it.copy(callAlertsEnabled = true) }
                                }
                            } else {
                                AppSettingsStore.update(context) { it.copy(callAlertsEnabled = false) }
                            }
                        },
                        testTag = "settings_call_notif_switch"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsSwitchRow(
                        icon = Icons.Filled.Vibration,
                        title = stringResource(R.string.settings_vibration),
                        subtitle = null,
                        checked = settings.vibrationEnabled,
                        onCheckedChange = { checked ->
                            AppSettingsStore.update(context) { it.copy(vibrationEnabled = checked) }
                        },
                        testTag = "settings_vibration_switch"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsSwitchRow(
                        icon = Icons.Filled.Sync,
                        title = stringResource(R.string.settings_bg_service),
                        subtitle = "Off by default so 'PipVoice is active' does not stay in your notification bar",
                        checked = settings.backgroundServiceEnabled,
                        onCheckedChange = { checked ->
                            if (checked) {
                                requestOrEnableNotifPermission(
                                    title = "Enable Background Alerts",
                                    reason = "Enabling this shows a persistent status indicator and needs notification permission."
                                ) {
                                    AppSettingsStore.update(context) { it.copy(backgroundServiceEnabled = true) }
                                    PipChatMonitorService.startIfAllowed(context)
                                }
                            } else {
                                AppSettingsStore.update(context) { it.copy(backgroundServiceEnabled = false) }
                                PipChatMonitorService.stop(context)
                                PipNotificationHelper.cancelBackgroundNotification(context)
                            }
                        },
                        testTag = "settings_bg_service_switch"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.Filled.NotificationsActive,
                        title = stringResource(R.string.settings_test_notification),
                        subtitle = null,
                        onClick = {
                            LiquidGlassNotificationController.showMessage(
                                title = "PipVoice",
                                message = "✨ Liquid Glass notification animation is active!",
                                avatarColorHex = "#745AF6",
                                isAccentAqua = false
                            )
                            if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                PipNotificationHelper.showTestNotification(context)
                                scope.launch { snackbarHostState.showSnackbar(testNotifSentMsg) }
                            }
                        },
                        testTag = "settings_test_notif_row"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.Filled.AutoAwesome,
                        title = "Preview Liquid Glass Notification",
                        subtitle = "See the animated glass banner, shimmer & glow",
                        onClick = {
                            LiquidGlassNotificationController.showMessage(
                                title = profile?.displayName?.ifBlank { "PipVoice" } ?: "PipVoice",
                                message = "Hey! This is your new Liquid Glass animated notification.",
                                avatarColorHex = profile?.avatarColorHex?.ifBlank { "#4CCDC1" } ?: "#4CCDC1",
                                avatarPhotoBase64 = profile?.photoBase64.orEmpty(),
                                isAccentAqua = true
                            )
                        },
                        testTag = "settings_preview_liquid_notif_row"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.Filled.MusicNote,
                        title = "Notification Sound",
                        subtitle = privacyConfig.customNotificationSound,
                        onClick = { showNotifSoundDialog = true },
                        testTag = "settings_notif_sound_row"
                    )
                }
            }

            // 4. Calls & Video Resolution
            item {
                SettingsSectionHeader(stringResource(R.string.settings_section_calls))
                SettingsGroupCard {
                    SettingsActionRow(
                        icon = Icons.Filled.HighQuality,
                        title = stringResource(R.string.settings_video_resolution),
                        subtitle = settings.videoResolution.label,
                        onClick = { showResolutionDialog = true },
                        testTag = "settings_video_resolution_row"
                    )
                }
            }

            // 5. Live Voice Translate
            item {
                SettingsSectionHeader(stringResource(R.string.settings_section_translation))
                SettingsGroupCard {
                    SettingsSwitchRow(
                        icon = Icons.Filled.Translate,
                        title = stringResource(R.string.settings_live_translate),
                        subtitle = stringResource(R.string.settings_live_translate_desc),
                        checked = settings.liveTranslateEnabled,
                        onCheckedChange = { checked ->
                            if (checked) {
                                requestOrEnableMicPermission(
                                    title = "Microphone Permission",
                                    reason = "Live Voice Translate needs microphone access to recognize speech during calls."
                                ) {
                                    AppSettingsStore.update(context) { it.copy(liveTranslateEnabled = true) }
                                }
                            } else {
                                AppSettingsStore.update(context) { it.copy(liveTranslateEnabled = false) }
                            }
                        },
                        testTag = "settings_live_translate_switch"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.Filled.Language,
                        title = stringResource(R.string.settings_speak_language),
                        subtitle = settings.translateSpeakLang.nativeLabel,
                        onClick = { showSpeakLangDialog = true },
                        testTag = "settings_speak_lang_row"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.Filled.Translate,
                        title = stringResource(R.string.settings_hear_language),
                        subtitle = settings.translateHearLang.nativeLabel,
                        onClick = { showHearLangDialog = true },
                        testTag = "settings_hear_lang_row"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsSwitchRow(
                        icon = Icons.Filled.AutoAwesome,
                        title = stringResource(R.string.ai_chat_translate_title),
                        subtitle = stringResource(R.string.ai_chat_translate_desc),
                        checked = settings.aiChatTranslateEnabled,
                        onCheckedChange = { checked ->
                            AppSettingsStore.update(context) { it.copy(aiChatTranslateEnabled = checked) }
                        },
                        testTag = "settings_ai_chat_translate_switch"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.Filled.Language,
                        title = stringResource(R.string.ai_chat_translate_target_lang),
                        subtitle = "${settings.aiChatTargetLang.nativeLabel} (${settings.aiChatTargetLang.englishName})",
                        onClick = { showChatTargetLangDialog = true },
                        testTag = "settings_ai_chat_target_lang_row"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsSwitchRow(
                        icon = Icons.Filled.Visibility,
                        title = "Show Original & Translated Text",
                        subtitle = "Display both the original Banglish/Bengali message and AI translation inside bubbles",
                        checked = settings.showOriginalWithTranslation,
                        onCheckedChange = { checked ->
                            AppSettingsStore.update(context) { it.copy(showOriginalWithTranslation = checked) }
                        },
                        testTag = "settings_show_original_translation_switch"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsSwitchRow(
                        icon = Icons.Filled.Timer,
                        title = "Video Call Data Usage Monitor",
                        subtitle = "Show real-time MB upload/download HUD during video calls and post-call summary",
                        checked = settings.showCallDataUsage,
                        onCheckedChange = { checked ->
                            AppSettingsStore.update(context) { it.copy(showCallDataUsage = checked) }
                        },
                        testTag = "settings_call_data_usage_switch"
                    )
                }
            }

            // 6. Privacy
            item {
                SettingsSectionHeader(stringResource(R.string.settings_section_privacy))
                SettingsGroupCard {
                    SettingsSwitchRow(
                        icon = Icons.Filled.Visibility,
                        title = stringResource(R.string.settings_online_status),
                        subtitle = stringResource(R.string.settings_online_status_desc),
                        checked = settings.showOnlineStatus,
                        onCheckedChange = { checked ->
                            AppSettingsStore.update(context) { it.copy(showOnlineStatus = checked) }
                        },
                        testTag = "settings_online_switch"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsSwitchRow(
                        icon = Icons.Filled.DoneAll,
                        title = stringResource(R.string.settings_read_receipts),
                        subtitle = stringResource(R.string.settings_read_receipts_desc),
                        checked = settings.readReceiptsEnabled,
                        onCheckedChange = { checked ->
                            AppSettingsStore.update(context) { it.copy(readReceiptsEnabled = checked) }
                        },
                        testTag = "settings_read_receipts_switch"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsSwitchRow(
                        icon = Icons.Filled.Person,
                        title = stringResource(R.string.settings_typing_indicator),
                        subtitle = stringResource(R.string.settings_typing_indicator_desc),
                        checked = settings.typingIndicatorEnabled,
                        onCheckedChange = { checked ->
                            AppSettingsStore.update(context) { it.copy(typingIndicatorEnabled = checked) }
                        },
                        testTag = "settings_typing_switch"
                    )
                }
            }

            // 5. Chat Settings
            item {
                SettingsSectionHeader("5. Chat Settings")
                SettingsGroupCard {
                    SettingsSwitchRow(
                        icon = Icons.Filled.KeyboardReturn,
                        title = stringResource(R.string.settings_enter_to_send),
                        subtitle = null,
                        checked = settings.enterToSend,
                        onCheckedChange = { checked ->
                            AppSettingsStore.update(context) { it.copy(enterToSend = checked) }
                        },
                        testTag = "settings_enter_to_send_switch"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    val dispLabel = when (privacyConfig.defaultDisappearingHours) {
                        24 -> "24 hours"
                        168 -> "7 days"
                        720 -> "30 days"
                        else -> "Off"
                    }
                    SettingsActionRow(
                        icon = Icons.Filled.Timer,
                        title = "Default Disappearing Messages",
                        subtitle = dispLabel,
                        onClick = { showDisappearingDialog = true },
                        testTag = "settings_default_disappearing_row"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsSwitchRow(
                        icon = Icons.Filled.Download,
                        title = stringResource(R.string.settings_auto_download),
                        subtitle = stringResource(R.string.settings_auto_download_desc),
                        checked = settings.autoDownloadMedia,
                        onCheckedChange = { checked ->
                            AppSettingsStore.update(context) { it.copy(autoDownloadMedia = checked) }
                        },
                        testTag = "settings_auto_download_switch"
                    )
                }
            }

            // 7. Media & Storage + 8. Data Usage
            item {
                SettingsSectionHeader("7. Media & Storage • 8. Data Usage")
                SettingsGroupCard {
                    val formattedSize = remember(cacheBytes) {
                        Formatter.formatShortFileSize(context, cacheBytes)
                    }
                    SettingsActionRow(
                        icon = Icons.Filled.DeleteSweep,
                        title = stringResource(R.string.settings_clear_cache),
                        subtitle = stringResource(R.string.settings_cache_size, formattedSize),
                        onClick = {
                            cacheBytes = AppSettingsStore.clearAppCache(context)
                            scope.launch { snackbarHostState.showSnackbar(cacheClearedMsg) }
                        },
                        testTag = "settings_clear_cache_row"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    val sentFmt = remember(privacyConfig.dataSentBytes) {
                        Formatter.formatShortFileSize(context, privacyConfig.dataSentBytes)
                    }
                    val recvFmt = remember(privacyConfig.dataReceivedBytes) {
                        Formatter.formatShortFileSize(context, privacyConfig.dataReceivedBytes)
                    }
                    SettingsActionRow(
                        icon = Icons.Filled.DataUsage,
                        title = "Data Usage (Tap to Reset)",
                        subtitle = "Sent: $sentFmt • Received: $recvFmt",
                        onClick = {
                            PrivacySecurityStore.resetDataCounters(context)
                            scope.launch { snackbarHostState.showSnackbar("Data usage counters reset") }
                        },
                        testTag = "settings_data_usage_row"
                    )
                }
            }

            // 8b. App Updates (OTA)
            item {
                val hasUpdate = isUpdateAvailable(latestRelease, BuildConfig.VERSION_CODE)
                SettingsSectionHeader(stringResource(R.string.settings_section_updates))
                SettingsGroupCard {
                    val statusSubtitle = when {
                        isCheckingUpdates -> updateCheckingMsg
                        hasUpdate && latestRelease != null -> stringResource(
                            R.string.update_status_available,
                            latestRelease.versionName
                        )
                        else -> stringResource(R.string.update_status_up_to_date)
                    }
                    SettingsActionRow(
                        icon = Icons.Filled.SystemUpdate,
                        title = stringResource(R.string.update_check_now_title),
                        subtitle = "${stringResource(R.string.update_current_version_label, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)} • $statusSubtitle",
                        tint = if (hasUpdate) LiquidGlass.Violet else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = {
                            if (hasUpdate) {
                                onShowUpdateDialog()
                            } else if (appUpdateRepository != null && !isCheckingUpdates) {
                                isCheckingUpdates = true
                                scope.launch {
                                    val result = appUpdateRepository.fetchLatestRelease()
                                    isCheckingUpdates = false
                                    result.onSuccess { fetched ->
                                        if (isUpdateAvailable(fetched, BuildConfig.VERSION_CODE)) {
                                            onShowUpdateDialog()
                                        } else {
                                            snackbarHostState.showSnackbar(upToDateMsg)
                                        }
                                    }.onFailure {
                                        snackbarHostState.showSnackbar(updateCheckFailedMsg)
                                    }
                                }
                            }
                        },
                        testTag = "settings_check_updates_row"
                    )
                    if (isAppOwner && appUpdateRepository != null) {
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        SettingsActionRow(
                            icon = Icons.Filled.CloudUpload,
                            title = stringResource(R.string.update_publish_row_title),
                            subtitle = stringResource(R.string.update_publish_row_subtitle),
                            tint = LiquidGlass.Aqua,
                            onClick = {
                                publishUpdateError = null
                                showPublishUpdateDialog = true
                            },
                            testTag = "settings_publish_update_row"
                        )
                    }
                }
            }

            // 13–18. Support, Legal, About, Backup & Account Deletion
            item {
                SettingsSectionHeader("13–18. Support, Legal & Backup")
                SettingsGroupCard {
                    SettingsActionRow(
                        icon = Icons.Filled.SupportAgent,
                        title = "Help & Support",
                        subtitle = "FAQs, troubleshooting & copy device diagnostics",
                        onClick = { showHelpDialog = true },
                        testTag = "settings_help_row"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.Filled.Lock,
                        title = stringResource(R.string.about_secret_guide_title),
                        subtitle = stringResource(R.string.about_secret_guide_subtitle),
                        onClick = { showSecretGuideDialog = true },
                        testTag = "settings_secret_guide_row"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.Filled.Policy,
                        title = "Privacy Policy",
                        subtitle = "How PipVoice protects your data and messages",
                        onClick = { showPrivacyPolicyDialog = true },
                        testTag = "settings_privacy_policy_row"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.Filled.Description,
                        title = "Terms & Conditions",
                        subtitle = "Usage guidelines and service terms",
                        onClick = { showTermsDialog = true },
                        testTag = "settings_terms_row"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.Filled.Info,
                        title = "About PipVoice",
                        subtitle = "Version ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                        onClick = { showAboutDialog = true },
                        testTag = "settings_about_row"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.Filled.CloudUpload,
                        title = "Account Backup & Restore",
                        subtitle = "Export or restore settings, privacy & reaction rules",
                        onClick = { showBackupDialog = true },
                        testTag = "settings_backup_restore_row"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.Filled.SwitchAccount,
                        title = "Switch / Add Account",
                        subtitle = "Manage multiple accounts and switch anytime",
                        onClick = onOpenAccountSwitcher,
                        testTag = "settings_switch_account_row"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.AutoMirrored.Filled.Logout,
                        title = stringResource(R.string.action_sign_out),
                        subtitle = profile?.email,
                        onClick = {
                            PipChatMonitorService.stop(context)
                            signOutUser(credentialManager, scope)
                        },
                        tint = MaterialTheme.colorScheme.error,
                        testTag = "settings_sign_out_row"
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.Filled.DeleteForever,
                        title = "Delete Account",
                        subtitle = "Permanently remove your profile, handle & synced settings",
                        onClick = { showDeleteAccountDialog = true },
                        tint = MaterialTheme.colorScheme.error,
                        testTag = "settings_delete_account_row"
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
        }
    }
    }

    if (showPublishUpdateDialog && appUpdateRepository != null) {
        PublishUpdateDialog(
            currentRelease = latestRelease,
            isPublishing = isPublishingUpdate,
            errorMessage = publishUpdateError,
            onDismiss = {
                if (!isPublishingUpdate) showPublishUpdateDialog = false
            },
            onPublish = { vCode, vName, vTitle, notes, url, mandatory ->
                isPublishingUpdate = true
                publishUpdateError = null
                scope.launch {
                    val result = appUpdateRepository.publishRelease(
                        versionCode = vCode,
                        versionName = vName,
                        title = vTitle,
                        releaseNotes = notes,
                        downloadUrl = url,
                        mandatory = mandatory,
                        minSupportedVersionCode = if (mandatory) vCode else 0
                    )
                    isPublishingUpdate = false
                    result.onSuccess {
                        showPublishUpdateDialog = false
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.update_published_toast, vName)
                        )
                    }.onFailure { err ->
                        publishUpdateError = err.localizedMessage ?: "Failed to publish update."
                    }
                }
            }
        )
    }

    if (showLanguageDialog) {
        OptionSelectionDialog(
            title = stringResource(R.string.settings_language),
            options = AppLanguage.entries.map { it to it.nativeName },
            selected = settings.language,
            onSelect = { lang ->
                showLanguageDialog = false
                AppSettingsStore.update(context) { it.copy(language = lang) }
            },
            onDismiss = { showLanguageDialog = false }
        )
    }

    if (showResolutionDialog) {
        OptionSelectionDialog(
            title = stringResource(R.string.settings_video_resolution),
            options = VideoCallResolution.entries.map { it to it.label },
            selected = settings.videoResolution,
            onSelect = { res ->
                showResolutionDialog = false
                AppSettingsStore.update(context) { it.copy(videoResolution = res) }
            },
            onDismiss = { showResolutionDialog = false }
        )
    }

    if (showSpeakLangDialog) {
        OptionSelectionDialog(
            title = stringResource(R.string.settings_speak_language),
            options = TranslateLanguage.entries.map { it to it.nativeLabel },
            selected = settings.translateSpeakLang,
            onSelect = { lang ->
                showSpeakLangDialog = false
                AppSettingsStore.update(context) { it.copy(translateSpeakLang = lang) }
            },
            onDismiss = { showSpeakLangDialog = false }
        )
    }

    if (showHearLangDialog) {
        OptionSelectionDialog(
            title = stringResource(R.string.settings_hear_language),
            options = TranslateLanguage.entries.map { it to it.nativeLabel },
            selected = settings.translateHearLang,
            onSelect = { lang ->
                showHearLangDialog = false
                AppSettingsStore.update(context) { it.copy(translateHearLang = lang) }
            },
            onDismiss = { showHearLangDialog = false }
        )
    }

    if (showChatTargetLangDialog) {
        OptionSelectionDialog(
            title = stringResource(R.string.ai_chat_translate_pick_lang),
            options = ChatTranslateLanguage.entries.map { it to "${it.nativeLabel} • ${it.englishName}" },
            selected = settings.aiChatTargetLang,
            onSelect = { lang ->
                showChatTargetLangDialog = false
                AppSettingsStore.update(context) { it.copy(aiChatTargetLang = lang) }
            },
            onDismiss = { showChatTargetLangDialog = false }
        )
    }

    if (showSecretGuideDialog) {
        SecretChatGuideDialog(onDismiss = { showSecretGuideDialog = false })
    }

    if (showNotifSoundDialog) {
        OptionSelectionDialog(
            title = "Notification Sound",
            options = PrivacySecurityStore.NOTIFICATION_SOUNDS.map { it to it },
            selected = privacyConfig.customNotificationSound,
            onSelect = { sound ->
                showNotifSoundDialog = false
                PrivacySecurityStore.update(context) { it.copy(customNotificationSound = sound) }
                scope.launch { snackbarHostState.showSnackbar("Notification sound set to $sound") }
            },
            onDismiss = { showNotifSoundDialog = false }
        )
    }

    if (showDisappearingDialog) {
        OptionSelectionDialog(
            title = "Default Disappearing Messages",
            options = listOf(0 to "Off", 24 to "24 hours", 168 to "7 days", 720 to "30 days"),
            selected = privacyConfig.defaultDisappearingHours,
            onSelect = { hours ->
                showDisappearingDialog = false
                PrivacySecurityStore.update(context) { it.copy(defaultDisappearingHours = hours) }
            },
            onDismiss = { showDisappearingDialog = false }
        )
    }

    if (showHelpDialog) {
        HelpSupportDialog(
            onCopied = { scope.launch { snackbarHostState.showSnackbar("Diagnostics copied") } },
            onDismiss = { showHelpDialog = false }
        )
    }

    if (showPrivacyPolicyDialog) {
        LegalInfoDialog(
            title = "Privacy Policy",
            bodyParagraphs = listOf(
                "PipVoice uses Google Sign-In and Firebase Firestore security rules so only authorized participants can read or send messages inside a chat.",
                "Your privacy preferences (Last Seen, Online Status, Profile Photo, Bio visibility, and Message Permissions) are stored under your account and enforced across chats.",
                "Secret Chats use PIN-protected encryption. Reaction animation settings, volume, and backup exports remain under your direct control.",
                "We do not request broad external storage permissions; photo selection uses the Android Photo Picker and backups use the system Share Sheet and Document Picker."
            ),
            onDismiss = { showPrivacyPolicyDialog = false }
        )
    }

    if (showTermsDialog) {
        LegalInfoDialog(
            title = "Terms & Conditions",
            bodyParagraphs = listOf(
                "By using PipVoice, you agree to communicate respectfully and avoid sending spam, abuse, harassment, or unlawful content.",
                "Users can block, restrict, or report accounts at any time from Profile & Chat Information or Settings.",
                "Deleting your account permanently removes your profile, handle, contacts, sessions, blocked list, and synced settings from Firebase."
            ),
            onDismiss = { showTermsDialog = false }
        )
    }

    if (showAboutDialog) {
        AboutPipVoiceDialog(
            onCheckUpdates = {
                if (isUpdateAvailable(latestRelease, BuildConfig.VERSION_CODE)) {
                    onShowUpdateDialog()
                } else if (appUpdateRepository != null && !isCheckingUpdates) {
                    isCheckingUpdates = true
                    scope.launch {
                        val result = appUpdateRepository.fetchLatestRelease()
                        isCheckingUpdates = false
                        result.onSuccess { fetched ->
                            if (isUpdateAvailable(fetched, BuildConfig.VERSION_CODE)) {
                                onShowUpdateDialog()
                            } else {
                                snackbarHostState.showSnackbar(upToDateMsg)
                            }
                        }.onFailure {
                            snackbarHostState.showSnackbar(updateCheckFailedMsg)
                        }
                    }
                }
            },
            onDismiss = { showAboutDialog = false }
        )
    }

    if (showBackupDialog && firestore != null) {
        BackupRestoreDialog(
            firestore = firestore,
            currentUserId = currentUserId,
            userEmail = profile?.email.orEmpty(),
            onResultMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
            onDismiss = { showBackupDialog = false }
        )
    }

    if (showDeleteAccountDialog) {
        val cleanupAfterDelete: () -> Unit = {
            showDeleteAccountDialog = false
            deleteReauthProvider = null
            deleteAccountError = null
            PendingRegistrationStore.clear()
            SavedAccountsStore.removeAccount(context, currentUserId)
            SecretSessionManager.lockAll(context)
            ActiveCallService.stop(context)
            PipChatMonitorService.stop(context)
            signOutUser(credentialManager, scope)
        }
        DeleteAccountConfirmDialog(
            isDeleting = isDeletingAccount,
            reauthRequiredProvider = deleteReauthProvider,
            errorMessage = deleteAccountError,
            onConfirmDelete = { passwordInput ->
                if (accountRepository == null) {
                    showDeleteAccountDialog = false
                    return@DeleteAccountConfirmDialog
                }
                isDeletingAccount = true
                deleteAccountError = null
                scope.launch {
                    val outcome = accountRepository.deleteMyAccount(
                        handle = profile?.handle.orEmpty(),
                        passwordForReauth = passwordInput
                    )
                    isDeletingAccount = false
                    when (outcome) {
                        DeleteAccountOutcome.Deleted -> cleanupAfterDelete()
                        is DeleteAccountOutcome.ReauthRequired -> {
                            deleteReauthProvider = outcome.providerKind
                            deleteAccountError = outcome.message
                        }
                        is DeleteAccountOutcome.Failed -> {
                            deleteAccountError = outcome.message
                        }
                    }
                }
            },
            onVerifyWithGoogle = {
                if (accountRepository == null) {
                    showDeleteAccountDialog = false
                    return@DeleteAccountConfirmDialog
                }
                isDeletingAccount = true
                deleteAccountError = null
                scope.launch {
                    val tokenRes = getGoogleIdTokenForReauth(context, credentialManager)
                    val idToken = tokenRes.getOrElse { err ->
                        isDeletingAccount = false
                        deleteAccountError = err.localizedMessage ?: "Google verification failed."
                        return@launch
                    }
                    val outcome = accountRepository.deleteMyAccount(
                        handle = profile?.handle.orEmpty(),
                        googleIdTokenForReauth = idToken
                    )
                    isDeletingAccount = false
                    when (outcome) {
                        DeleteAccountOutcome.Deleted -> cleanupAfterDelete()
                        is DeleteAccountOutcome.ReauthRequired -> {
                            deleteReauthProvider = outcome.providerKind
                            deleteAccountError = outcome.message
                        }
                        is DeleteAccountOutcome.Failed -> {
                            deleteAccountError = outcome.message
                        }
                    }
                }
            },
            onDismiss = {
                showDeleteAccountDialog = false
                deleteReauthProvider = null
                deleteAccountError = null
            }
        )
    }

    permissionPromptInfo?.let { (pTitle, pReason, pManifest) ->
        LiquidGlassDialog(
            onDismissRequest = {
                permissionPromptInfo = null
                pendingPermAction = null
            },
            icon = {
                Icon(
                    imageVector = Icons.Filled.Security,
                    contentDescription = null,
                    tint = LiquidGlass.Violet
                )
            },
            title = { Text(pTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
            text = {
                Text(text = pReason, style = MaterialTheme.typography.bodyMedium)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        permissionPromptInfo = null
                        if (pManifest == Manifest.permission.POST_NOTIFICATIONS) {
                            notifPermissionLauncher.launch(pManifest)
                        } else if (pManifest == Manifest.permission.RECORD_AUDIO) {
                            micPermissionLauncher.launch(pManifest)
                        }
                    }
                ) {
                    Text("Allow Permission", fontWeight = FontWeight.Bold, color = LiquidGlass.Violet)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        permissionPromptInfo = null
                        pendingPermAction = null
                    }
                ) {
                    Text(stringResource(R.string.cancel_button))
                }
            }
        )
    }
}

@Composable
private fun SecretChatGuideDialog(onDismiss: () -> Unit) {
    LiquidGlassDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = stringResource(R.string.about_secret_guide_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.about_secret_intro),
                    style = MaterialTheme.typography.bodySmall
                )
                SecretCommandGuideCard(
                    title = stringResource(R.string.about_cmd_setup_title),
                    example = "(4826) CONFIRM",
                    description = stringResource(R.string.about_cmd_setup_desc)
                )
                SecretCommandGuideCard(
                    title = stringResource(R.string.about_cmd_unlock_title),
                    example = "4826",
                    description = stringResource(R.string.about_cmd_unlock_desc)
                )
                SecretCommandGuideCard(
                    title = stringResource(R.string.about_cmd_change_title),
                    example = "(4826) Change (7391)",
                    description = stringResource(R.string.about_cmd_change_desc)
                )
                SecretCommandGuideCard(
                    title = stringResource(R.string.about_cmd_delete_title),
                    example = "(4826) DELETE",
                    description = stringResource(R.string.about_cmd_delete_desc)
                )
                LiquidGlassInsetBox {
                    Text(
                        text = stringResource(R.string.about_secret_security_title),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.about_secret_security_body),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.about_secret_close_btn), fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun SecretCommandGuideCard(
    title: String,
    example: String,
    description: String
) {
    LiquidGlassInsetBox {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Surface(
                shape = LiquidGlass.SmallShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
            ) {
                Text(
                    text = example,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
internal fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
    )
}

@Composable
internal fun SettingsGroupCard(content: @Composable ColumnScope.() -> Unit) {
    val isDark = LocalBartaColors.current.isDark
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = LiquidGlass.CardShape,
                isDark = isDark,
                shadowElevation = 6.dp
            )
    ) {
        Column(content = content)
    }
}

@Composable
internal fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.primary,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (tint == MaterialTheme.colorScheme.error) tint else MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
internal fun <T> OptionSelectionDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    LiquidGlassDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                options.forEach { (value, label) ->
                    LiquidGlassOptionRow<T>(
                        label = label,
                        selected = value == selected,
                        onClick = { onSelect(value) }
                    )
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
