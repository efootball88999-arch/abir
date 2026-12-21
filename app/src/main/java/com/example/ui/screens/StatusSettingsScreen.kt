package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.Contact
import com.example.model.UserProfile
import com.example.status.StatusExpiration
import com.example.status.StatusItem
import com.example.status.StatusPrivacy
import com.example.status.StatusRepository
import com.example.status.StatusSettingsStore
import com.example.ui.components.LiquidGlass
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.LiquidGlassDialog
import com.example.ui.components.LiquidGlassInsetBox
import com.example.ui.components.LiquidGlassOptionRow
import com.example.ui.components.liquidGlassSurface
import com.example.ui.theme.LocalBartaColors
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusSettingsScreen(
    currentUserId: String,
    myProfile: UserProfile?,
    contacts: List<Contact>,
    firestore: FirebaseFirestore,
    statusRepository: StatusRepository,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalBartaColors.current
    val isDark = colors.isDark
    val snackbarHostState = remember { SnackbarHostState() }
    val config by StatusSettingsStore.config.collectAsStateWithLifecycle()
    val allStatuses by remember(currentUserId, statusRepository) {
        statusRepository.observeStatuses(currentUserId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val archivedStatuses = remember(allStatuses, currentUserId) {
        allStatuses.filter { it.authorId == currentUserId && (it.isArchived || it.isExpired()) }
    }

    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showExpiryDialog by remember { mutableStateOf(false) }
    var showScreenshotDisclosure by remember { mutableStateOf(false) }
    var showNotifPermDisclosure by remember { mutableStateOf(false) }
    var showArchiveDialog by remember { mutableStateOf(false) }
    var showMutedDialog by remember { mutableStateOf(false) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        StatusSettingsStore.update(context, firestore, currentUserId) {
            it.copy(notificationsEnabled = granted)
        }
        scope.launch {
            snackbarHostState.showSnackbar(
                if (granted) "Status notifications enabled" else "Notification permission denied"
            )
        }
    }

    LiquidGlassBackdrop(isDark = isDark) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("status_settings_back")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = { Text("My Status Settings", fontWeight = FontWeight.Bold) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colors.headerContainer,
                        titleContentColor = colors.onHeaderContainer,
                        navigationIconContentColor = colors.onHeaderContainer
                    )
                )
            }
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                item {
                    StatusSettingsCard(title = "Privacy & Expiration", isDark = isDark) {
                        StatusSettingsActionRow(
                            icon = Icons.Filled.Lock,
                            title = "Default Privacy",
                            subtitle = config.defaultPrivacy.label,
                            testTag = "status_setting_privacy",
                            onClick = { showPrivacyDialog = true }
                        )
                        StatusSettingsActionRow(
                            icon = Icons.Filled.Schedule,
                            title = "Default Expiration",
                            subtitle = config.defaultExpiration.label,
                            testTag = "status_setting_expiry",
                            onClick = { showExpiryDialog = true }
                        )
                        StatusSettingsToggleRow(
                            icon = Icons.Filled.Visibility,
                            title = "Read Receipts",
                            subtitle = "Show when you view others' statuses and see your viewers",
                            checked = config.readReceiptsEnabled,
                            testTag = "status_setting_receipts",
                            onCheckedChange = { enabled ->
                                StatusSettingsStore.update(context, firestore, currentUserId) {
                                    it.copy(readReceiptsEnabled = enabled)
                                }
                            }
                        )
                        StatusSettingsToggleRow(
                            icon = Icons.Filled.Screenshot,
                            title = "Status Screenshot Protection",
                            subtitle = "Apply FLAG_SECURE while viewing statuses inside the app",
                            checked = config.screenshotProtectionEnabled,
                            testTag = "status_setting_screenshot",
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    showScreenshotDisclosure = true
                                } else {
                                    StatusSettingsStore.update(context, firestore, currentUserId) {
                                        it.copy(screenshotProtectionEnabled = false)
                                    }
                                }
                            }
                        )
                    }
                }

                item {
                    StatusSettingsCard(title = "Media & Quality", isDark = isDark) {
                        StatusSettingsToggleRow(
                            icon = Icons.Filled.HighQuality,
                            title = "Original Quality Default",
                            subtitle = "Upload sharper photos and videos instead of Data Saver",
                            checked = config.originalQualityDefault,
                            testTag = "status_setting_quality",
                            onCheckedChange = { enabled ->
                                StatusSettingsStore.update(context, firestore, currentUserId) {
                                    it.copy(originalQualityDefault = enabled, dataSaverEnabled = !enabled)
                                }
                            }
                        )
                        StatusSettingsToggleRow(
                            icon = Icons.Filled.Download,
                            title = "Auto Download Status Media",
                            subtitle = "Prefetch active media when viewing stories",
                            checked = config.autoDownloadEnabled,
                            testTag = "status_setting_autodownload",
                            onCheckedChange = { enabled ->
                                StatusSettingsStore.update(context, firestore, currentUserId) {
                                    it.copy(autoDownloadEnabled = enabled)
                                }
                            }
                        )
                        StatusSettingsToggleRow(
                            icon = Icons.Filled.Archive,
                            title = "Auto-Archive Expired",
                            subtitle = "Keep expired statuses private so you can re-share later",
                            checked = config.autoArchiveExpired,
                            testTag = "status_setting_autoarchive",
                            onCheckedChange = { enabled ->
                                StatusSettingsStore.update(context, firestore, currentUserId) {
                                    it.copy(autoArchiveExpired = enabled)
                                }
                            }
                        )
                    }
                }

                item {
                    StatusSettingsCard(title = "Notifications", isDark = isDark) {
                        StatusSettingsToggleRow(
                            icon = Icons.Filled.NotificationsActive,
                            title = "Status Notifications",
                            subtitle = "Alerts for new updates from friends",
                            checked = config.notificationsEnabled,
                            testTag = "status_setting_notifications",
                            onCheckedChange = { enabled ->
                                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    showNotifPermDisclosure = true
                                } else {
                                    StatusSettingsStore.update(context, firestore, currentUserId) {
                                        it.copy(notificationsEnabled = enabled)
                                    }
                                }
                            }
                        )
                        StatusSettingsToggleRow(
                            icon = Icons.Filled.NotificationsActive,
                            title = "Reaction Alerts",
                            subtitle = "Notify when someone reacts to your status",
                            checked = config.notifyReactionsEnabled,
                            testTag = "status_setting_notify_reactions",
                            onCheckedChange = { enabled ->
                                StatusSettingsStore.update(context, firestore, currentUserId) {
                                    it.copy(notifyReactionsEnabled = enabled)
                                }
                            }
                        )
                        StatusSettingsToggleRow(
                            icon = Icons.Filled.NotificationsActive,
                            title = "Reply Alerts",
                            subtitle = "Notify when someone replies to your status",
                            checked = config.notifyRepliesEnabled,
                            testTag = "status_setting_notify_replies",
                            onCheckedChange = { enabled ->
                                StatusSettingsStore.update(context, firestore, currentUserId) {
                                    it.copy(notifyRepliesEnabled = enabled)
                                }
                            }
                        )
                        StatusSettingsToggleRow(
                            icon = Icons.Filled.NotificationsActive,
                            title = "@Mention Alerts",
                            subtitle = "Notify when a friend mentions you in a status",
                            checked = config.notifyMentionsEnabled,
                            testTag = "status_setting_notify_mentions",
                            onCheckedChange = { enabled ->
                                StatusSettingsStore.update(context, firestore, currentUserId) {
                                    it.copy(notifyMentionsEnabled = enabled)
                                }
                            }
                        )
                    }
                }

                item {
                    StatusSettingsCard(title = "Archive & Muted Users", isDark = isDark) {
                        StatusSettingsActionRow(
                            icon = Icons.Filled.Archive,
                            title = "Archived Statuses",
                            subtitle = "${archivedStatuses.size} saved status(es) — view or re-share",
                            testTag = "status_setting_archive_open",
                            onClick = { showArchiveDialog = true }
                        )
                        StatusSettingsActionRow(
                            icon = Icons.Filled.VolumeOff,
                            title = "Muted Status Users",
                            subtitle = "${config.mutedUserIds.size} muted user(s)",
                            testTag = "status_setting_muted_open",
                            onClick = { showMutedDialog = true }
                        )
                    }
                }
            }
        }
    }

    if (showPrivacyDialog) {
        LiquidGlassDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Default Status Privacy", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPrivacy.entries.forEach { privacy ->
                        LiquidGlassOptionRow<StatusPrivacy>(
                            label = "${privacy.label}\n${privacy.description}",
                            selected = config.defaultPrivacy == privacy,
                            onClick = {
                                StatusSettingsStore.update(context, firestore, currentUserId) {
                                    it.copy(defaultPrivacy = privacy)
                                }
                                showPrivacyDialog = false
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) { Text("Close") }
            }
        )
    }

    if (showExpiryDialog) {
        LiquidGlassDialog(
            onDismissRequest = { showExpiryDialog = false },
            title = { Text("Default Status Expiration", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusExpiration.entries.forEach { exp ->
                        LiquidGlassOptionRow<StatusExpiration>(
                            label = exp.label,
                            selected = config.defaultExpiration == exp,
                            onClick = {
                                StatusSettingsStore.update(context, firestore, currentUserId) {
                                    it.copy(defaultExpiration = exp)
                                }
                                showExpiryDialog = false
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExpiryDialog = false }) { Text("Close") }
            }
        )
    }

    if (showScreenshotDisclosure) {
        LiquidGlassDialog(
            onDismissRequest = { showScreenshotDisclosure = false },
            icon = { Icon(Icons.Filled.Screenshot, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Status Screenshot Protection", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Enabling this adds Android FLAG_SECURE while viewing statuses inside PipVoice, blocking standard screenshots and screen recordings. " +
                        "Please note that no app can guarantee 100% protection against external cameras or rooted devices."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        StatusSettingsStore.update(context, firestore, currentUserId) {
                            it.copy(screenshotProtectionEnabled = true)
                        }
                        showScreenshotDisclosure = false
                    }
                ) { Text("Enable") }
            },
            dismissButton = {
                TextButton(onClick = { showScreenshotDisclosure = false }) { Text("Cancel") }
            }
        )
    }

    if (showNotifPermDisclosure) {
        LiquidGlassDialog(
            onDismissRequest = { showNotifPermDisclosure = false },
            icon = { Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Notification Permission", fontWeight = FontWeight.Bold) },
            text = {
                Text("Allow PipVoice to send notifications when friends post statuses, react, reply, or mention you.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showNotifPermDisclosure = false
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                ) { Text("Allow") }
            },
            dismissButton = {
                TextButton(onClick = { showNotifPermDisclosure = false }) { Text("Cancel") }
            }
        )
    }

    if (showArchiveDialog) {
        LiquidGlassDialog(
            onDismissRequest = { showArchiveDialog = false },
            title = { Text("Archived Statuses", fontWeight = FontWeight.Bold) },
            text = {
                if (archivedStatuses.isEmpty()) {
                    Text("No archived or expired statuses yet.")
                } else {
                    LazyColumn(
                        modifier = Modifier.height(280.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(archivedStatuses, key = { it.id }) { st ->
                            LiquidGlassInsetBox {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = st.effectiveCaption().ifBlank { st.typeEnum().label },
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = st.typeEnum().label,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val prof = myProfile ?: return@IconButton
                                            scope.launch {
                                                statusRepository.reshareStatus(st, prof, contacts, config.defaultExpiration)
                                                    .onSuccess { snackbarHostState.showSnackbar("Status re-shared!") }
                                                    .onFailure { snackbarHostState.showSnackbar("Failed to re-share") }
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Filled.Replay, contentDescription = "Re-share")
                                    }
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                statusRepository.deleteStatus(st.id)
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showArchiveDialog = false }) { Text("Close") }
            }
        )
    }

    if (showMutedDialog) {
        LiquidGlassDialog(
            onDismissRequest = { showMutedDialog = false },
            title = { Text("Muted Status Users", fontWeight = FontWeight.Bold) },
            text = {
                if (config.mutedUserIds.isEmpty()) {
                    Text("You haven't muted anyone's status updates.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        config.mutedUserIds.forEach { mutedUid ->
                            val label = contacts.firstOrNull { it.contactUid == mutedUid }?.displayName ?: mutedUid.take(12)
                            LiquidGlassInsetBox {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(label, modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                                    TextButton(
                                        onClick = {
                                            StatusSettingsStore.update(context, firestore, currentUserId) {
                                                it.copy(mutedUserIds = it.mutedUserIds - mutedUid)
                                            }
                                        }
                                    ) { Text("Unmute") }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMutedDialog = false }) { Text("Done") }
            }
        )
    }
}

@Composable
private fun StatusSettingsCard(
    title: String,
    isDark: Boolean,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 640.dp)
            .liquidGlassSurface(
                shape = RoundedCornerShape(22.dp),
                isDark = isDark,
                shadowElevation = 6.dp
            )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = LiquidGlass.Violet,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
            content()
        }
    }
}

@Composable
private fun StatusSettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 4.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun StatusSettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
