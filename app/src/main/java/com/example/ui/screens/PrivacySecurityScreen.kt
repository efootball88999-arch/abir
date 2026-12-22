package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BartaAccountRepository
import com.example.model.PrivacyVisibility
import com.example.model.UiState
import com.example.settings.AppSettingsStore
import com.example.settings.PrivacySecurityConfig
import com.example.settings.PrivacySecurityStore
import com.example.ui.components.LiquidGlass
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.LiquidGlassDialog
import com.example.ui.theme.LocalBartaColors
import com.example.viewmodel.MainViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacySecurityScreen(
    mainViewModel: MainViewModel,
    accountRepository: BartaAccountRepository,
    onBack: () -> Unit,
    onOpenBlockedUsers: () -> Unit,
    onOpenDevices: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val colors = LocalBartaColors.current

    val profileState by mainViewModel.profileState.collectAsStateWithLifecycle()
    val profile = (profileState as? UiState.Success)?.data
    val appSettings by AppSettingsStore.settings.collectAsStateWithLifecycle()
    val privacy by PrivacySecurityStore.config.collectAsStateWithLifecycle()

    var pickingField by remember { mutableStateOf<String?>(null) }
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var showPinDisableDialog by remember { mutableStateOf(false) }
    var pinDraft by remember { mutableStateOf("") }
    var pinConfirm by remember { mutableStateOf("") }
    var pinDisableError by remember { mutableStateOf<String?>(null) }
    var pendingSecurityConfirm by remember { mutableStateOf<Triple<String, String, () -> Unit>?>(null) }

    fun savePrivacy(transform: (PrivacySecurityConfig) -> PrivacySecurityConfig) {
        PrivacySecurityStore.update(context, transform)
        val next = PrivacySecurityStore.config.value
        if (profile != null) {
            scope.launch {
                accountRepository.syncPrivacySettings(
                    profile = profile,
                    lastSeen = next.lastSeenPrivacy,
                    online = next.onlinePrivacy,
                    photo = next.photoPrivacy,
                    bio = next.bioPrivacy,
                    messagePermission = next.messagePermission,
                    twoStepEnabled = next.twoStepEnabled
                ).onFailure {
                    snackbarHostState.showSnackbar("Saved locally; cloud sync will retry.")
                }
            }
        }
    }

    LiquidGlassBackdrop(isDark = colors.isDark) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("privacy_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = { Text("Privacy & Security", fontWeight = FontWeight.Bold) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colors.headerContainer,
                        titleContentColor = colors.onHeaderContainer,
                        navigationIconContentColor = colors.onHeaderContainer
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
                        .widthIn(max = 640.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        SettingsSectionHeader("Who Can See My Info")
                        SettingsGroupCard {
                            SettingsActionRow(
                                icon = Icons.Filled.Schedule,
                                title = "Last Seen Privacy",
                                subtitle = privacy.lastSeenPrivacy.label,
                                onClick = { pickingField = "lastSeen" },
                                testTag = "privacy_last_seen_row"
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SettingsActionRow(
                                icon = Icons.Filled.Visibility,
                                title = "Online Status Privacy",
                                subtitle = privacy.onlinePrivacy.label,
                                onClick = { pickingField = "online" },
                                testTag = "privacy_online_row"
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SettingsActionRow(
                                icon = Icons.Filled.Photo,
                                title = "Profile Photo Privacy",
                                subtitle = privacy.photoPrivacy.label,
                                onClick = { pickingField = "photo" },
                                testTag = "privacy_photo_row"
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SettingsActionRow(
                                icon = Icons.Filled.Person,
                                title = "Bio Privacy",
                                subtitle = privacy.bioPrivacy.label,
                                onClick = { pickingField = "bio" },
                                testTag = "privacy_bio_row"
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SettingsActionRow(
                                icon = Icons.Filled.Message,
                                title = "Message Permission",
                                subtitle = privacy.messagePermission.label,
                                onClick = { pickingField = "message" },
                                testTag = "privacy_message_perm_row"
                            )
                        }
                    }

                    item {
                        SettingsSectionHeader("Activity & Receipts")
                        SettingsGroupCard {
                            SettingsSwitchRow(
                                icon = Icons.Filled.DoneAll,
                                title = "Read Receipts",
                                subtitle = "Show seen status to other users",
                                checked = appSettings.readReceiptsEnabled,
                                onCheckedChange = { checked ->
                                    AppSettingsStore.update(context) { it.copy(readReceiptsEnabled = checked) }
                                },
                                testTag = "privacy_read_receipts_switch"
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SettingsSwitchRow(
                                icon = Icons.Filled.Person,
                                title = "Typing Indicator",
                                subtitle = "Share when you are typing in chat",
                                checked = appSettings.typingIndicatorEnabled,
                                onCheckedChange = { checked ->
                                    AppSettingsStore.update(context) { it.copy(typingIndicatorEnabled = checked) }
                                },
                                testTag = "privacy_typing_switch"
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SettingsSwitchRow(
                                icon = Icons.Filled.Shield,
                                title = "Screenshot Notification & Protection",
                                subtitle = "Block screenshots & detect captures (Android 14+)",
                                checked = privacy.screenshotProtectionEnabled,
                                onCheckedChange = { checked ->
                                    if (checked) {
                                        pendingSecurityConfirm = Triple(
                                            "Enable Screenshot Protection?",
                                            "Uses Android FLAG_SECURE to block screenshots and screen recording inside protected screens. Note: external cameras or rooted devices cannot be 100% blocked.",
                                            { savePrivacy { it.copy(screenshotProtectionEnabled = true) } }
                                        )
                                    } else {
                                        savePrivacy { it.copy(screenshotProtectionEnabled = false) }
                                    }
                                },
                                testTag = "privacy_screenshot_switch"
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SettingsSwitchRow(
                                icon = Icons.Filled.Shield,
                                title = "Video Call Screenshot Protection",
                                subtitle = "Block screenshots/recording during video calls (FLAG_SECURE) & alert peer where OS allows. External cameras cannot be blocked.",
                                checked = privacy.videoCallScreenshotProtectionEnabled,
                                onCheckedChange = { checked ->
                                    if (checked) {
                                        pendingSecurityConfirm = Triple(
                                            "Protect Video Calls?",
                                            "Enabling this applies FLAG_SECURE during video calls and shows protection status to both users. External cameras or modified devices cannot be 100% blocked.",
                                            { savePrivacy { it.copy(videoCallScreenshotProtectionEnabled = true) } }
                                        )
                                    } else {
                                        savePrivacy { it.copy(videoCallScreenshotProtectionEnabled = false) }
                                    }
                                },
                                testTag = "privacy_video_call_screenshot_switch"
                            )
                        }
                    }

                    item {
                        SettingsSectionHeader("Security & Access")
                        SettingsGroupCard {
                            SettingsSwitchRow(
                                icon = Icons.Filled.Lock,
                                title = "Two-Step Verification",
                                subtitle = if (privacy.twoStepEnabled) "PIN protection enabled" else "Add a 6-digit PIN for extra security",
                                checked = privacy.twoStepEnabled,
                                onCheckedChange = { checked ->
                                    if (checked) {
                                        pinDraft = ""
                                        pinConfirm = ""
                                        showPinSetupDialog = true
                                    } else if (privacy.twoStepPinHash.isNotBlank()) {
                                        pinDraft = ""
                                        pinDisableError = null
                                        showPinDisableDialog = true
                                    } else {
                                        savePrivacy { it.copy(twoStepEnabled = false, twoStepPinHash = "") }
                                        scope.launch { snackbarHostState.showSnackbar("Two-Step Verification disabled") }
                                    }
                                },
                                testTag = "privacy_two_step_switch"
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SettingsActionRow(
                                icon = Icons.Filled.Devices,
                                title = "Devices & Active Sessions",
                                subtitle = "Inspect logged-in devices and revoke access",
                                onClick = onOpenDevices,
                                testTag = "privacy_devices_row"
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SettingsActionRow(
                                icon = Icons.Filled.Block,
                                title = "Blocked & Restricted Users",
                                subtitle = "Manage blocked contacts and restrictions",
                                onClick = onOpenBlockedUsers,
                                testTag = "privacy_blocked_row"
                            )
                        }
                    }
                }
            }
        }
    }

    pickingField?.let { field ->
        val (title, current) = when (field) {
            "lastSeen" -> "Last Seen Privacy" to privacy.lastSeenPrivacy
            "online" -> "Online Status Privacy" to privacy.onlinePrivacy
            "photo" -> "Profile Photo Privacy" to privacy.photoPrivacy
            "bio" -> "Bio Privacy" to privacy.bioPrivacy
            else -> "Message Permission" to privacy.messagePermission
        }
        OptionSelectionDialog(
            title = title,
            options = PrivacyVisibility.entries.map { it to it.label },
            selected = current,
            onSelect = { chosen ->
                pickingField = null
                savePrivacy { c ->
                    when (field) {
                        "lastSeen" -> c.copy(lastSeenPrivacy = chosen)
                        "online" -> {
                            AppSettingsStore.update(context) {
                                it.copy(showOnlineStatus = chosen != PrivacyVisibility.NOBODY)
                            }
                            c.copy(onlinePrivacy = chosen)
                        }
                        "photo" -> c.copy(photoPrivacy = chosen)
                        "bio" -> c.copy(bioPrivacy = chosen)
                        else -> c.copy(messagePermission = chosen)
                    }
                }
            },
            onDismiss = { pickingField = null }
        )
    }

    if (showPinSetupDialog) {
        LiquidGlassDialog(
            onDismissRequest = { showPinSetupDialog = false },
            icon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = LiquidGlass.Violet) },
            title = { Text("Enable Two-Step Verification", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Set a 4 to 6 digit security PIN (stored securely as a salted SHA-256 hash).", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = pinDraft,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pinDraft = it },
                        label = { Text("New PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pinConfirm,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pinConfirm = it },
                        label = { Text("Confirm PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = pinDraft.length in 4..6 && pinDraft == pinConfirm,
                    onClick = {
                        val hash = PrivacySecurityStore.hashTwoStepPin(pinDraft)
                        showPinSetupDialog = false
                        savePrivacy { it.copy(twoStepEnabled = true, twoStepPinHash = hash) }
                        scope.launch { snackbarHostState.showSnackbar("Two-Step Verification enabled!") }
                    }
                ) { Text("Enable") }
            },
            dismissButton = {
                TextButton(onClick = { showPinSetupDialog = false }) { Text("Cancel") }
            }
        )
    }

    pendingSecurityConfirm?.let { (cTitle, cBody, onConfirm) ->
        LiquidGlassDialog(
            onDismissRequest = { pendingSecurityConfirm = null },
            icon = { Icon(Icons.Filled.Shield, contentDescription = null, tint = LiquidGlass.Violet) },
            title = { Text(cTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
            text = { Text(cBody, style = MaterialTheme.typography.bodySmall) },
            confirmButton = {
                Button(onClick = {
                    pendingSecurityConfirm = null
                    onConfirm()
                }) { Text("Enable") }
            },
            dismissButton = {
                TextButton(onClick = { pendingSecurityConfirm = null }) { Text("Cancel") }
            }
        )
    }

    if (showPinDisableDialog) {
        LiquidGlassDialog(
            onDismissRequest = { showPinDisableDialog = false },
            icon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = LiquidGlass.Violet) },
            title = { Text("Disable Two-Step Verification", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter your current PIN to turn off Two-Step Verification.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = pinDraft,
                        onValueChange = {
                            if (it.length <= 6 && it.all(Char::isDigit)) {
                                pinDraft = it
                                pinDisableError = null
                            }
                        },
                        label = { Text("Current PIN") },
                        isError = pinDisableError != null,
                        supportingText = pinDisableError?.let { msg -> { Text(msg) } },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = pinDraft.length in 4..6,
                    onClick = {
                        if (PrivacySecurityStore.verifyTwoStepPin(pinDraft)) {
                            showPinDisableDialog = false
                            savePrivacy { it.copy(twoStepEnabled = false, twoStepPinHash = "") }
                            scope.launch { snackbarHostState.showSnackbar("Two-Step Verification disabled") }
                        } else {
                            pinDisableError = "Incorrect PIN. Please try again."
                        }
                    }
                ) { Text("Disable") }
            },
            dismissButton = {
                TextButton(onClick = { showPinDisableDialog = false }) { Text("Cancel") }
            }
        )
    }
}
