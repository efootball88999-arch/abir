package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BartaAccountRepository
import com.example.settings.DeviceSessionManager
import com.example.ui.components.BartaAvatar
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.theme.LocalBartaColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockedContactsScreen(
    currentUserId: String,
    accountRepository: BartaAccountRepository,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val colors = LocalBartaColors.current
    val blockedList by remember(currentUserId) {
        accountRepository.observeBlockedUsers(currentUserId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    LiquidGlassBackdrop(isDark = colors.isDark) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("blocked_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = { Text("Blocked Contacts", fontWeight = FontWeight.Bold) },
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
                if (blockedList.isEmpty()) {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Block, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("No blocked or restricted users", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("Users you block or restrict will appear here.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(blockedList, key = { it.blockedUid }) { record ->
                            SettingsGroupCard {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    BartaAvatar(
                                        name = record.displayName.ifBlank { "U" },
                                        colorHex = record.avatarColorHex.ifBlank { "#4F46E5" },
                                        size = 44.dp
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(record.displayName.ifBlank { "User" }, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = if (record.restricted) "Restricted • @${record.handle}" else "Blocked • @${record.handle}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (record.restricted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                accountRepository.blockOrRestrictUser(
                                                    targetUid = record.blockedUid,
                                                    displayName = record.displayName,
                                                    handle = record.handle,
                                                    avatarColorHex = record.avatarColorHex,
                                                    restrictedOnly = !record.restricted
                                                ).onSuccess {
                                                    snackbarHostState.showSnackbar(
                                                        if (!record.restricted) "Switched to Restricted" else "Switched to Blocked"
                                                    )
                                                }
                                            }
                                        }
                                    ) { Text(if (record.restricted) "Block" else "Restrict") }
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                accountRepository.unblockUser(record.blockedUid)
                                                    .onSuccess { snackbarHostState.showSnackbar("User removed from list") }
                                            }
                                        }
                                    ) { Text("Unblock") }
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
fun DevicesSessionsScreen(
    currentUserId: String,
    accountRepository: BartaAccountRepository,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val colors = LocalBartaColors.current
    val currentDeviceId = remember(context) { DeviceSessionManager.getDeviceId(context) }
    val sessions by remember(currentUserId) {
        accountRepository.observeSessions(currentUserId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val fmt = remember { SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.US) }

    LiquidGlassBackdrop(isDark = colors.isDark) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("devices_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = { Text("Devices & Active Sessions", fontWeight = FontWeight.Bold) },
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
                if (sessions.isEmpty()) {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Devices, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("No recorded sessions yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(sessions, key = { it.deviceId.ifBlank { it.id } }) { session ->
                            val isCurrent = session.deviceId == currentDeviceId
                            SettingsGroupCard {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isCurrent) Icons.Filled.VerifiedUser else Icons.Filled.PhoneAndroid,
                                        contentDescription = null,
                                        tint = when {
                                            session.revoked -> MaterialTheme.colorScheme.error
                                            isCurrent -> Color(0xFF10B981)
                                            else -> MaterialTheme.colorScheme.primary
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(session.deviceName.ifBlank { "Device" }, fontWeight = FontWeight.Bold)
                                            if (isCurrent) {
                                                Surface(color = Color(0xFF10B981).copy(alpha = 0.16f)) {
                                                    Text(
                                                        text = "This device",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Color(0xFF059669),
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            } else if (session.revoked) {
                                                Surface(color = MaterialTheme.colorScheme.errorContainer) {
                                                    Text(
                                                        text = "Revoked",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = "${session.osVersion} • PipVoice ${session.appVersion}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        val lastStr = session.lastActiveAt?.toDate()?.let { fmt.format(it) }.orEmpty()
                                        if (lastStr.isNotBlank()) {
                                            Text(
                                                text = "Last active: $lastStr",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (!isCurrent) {
                                        if (!session.revoked) {
                                            OutlinedButton(
                                                onClick = {
                                                    scope.launch {
                                                        accountRepository.revokeSession(session.id)
                                                            .onSuccess { snackbarHostState.showSnackbar("Device session revoked") }
                                                    }
                                                }
                                            ) { Text("Revoke") }
                                        }
                                        IconButton(
                                            onClick = {
                                                scope.launch {
                                                    accountRepository.removeSession(session.id)
                                                        .onSuccess { snackbarHostState.showSnackbar("Session removed") }
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Remove", tint = MaterialTheme.colorScheme.error)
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
