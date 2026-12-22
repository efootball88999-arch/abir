package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BartaAccountRepository
import com.example.model.Contact
import com.example.model.UserHandle
import com.example.settings.DeviceSessionManager
import com.example.ui.components.BartaAvatar
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.LiquidGlassDialog
import com.example.ui.theme.LocalBartaColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockedContactsScreen(
    currentUserId: String,
    accountRepository: BartaAccountRepository,
    allContacts: List<Contact> = emptyList(),
    onFindByHandle: (suspend (String) -> Result<UserHandle?>)? = null,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val colors = LocalBartaColors.current
    val blockedList by remember(currentUserId) {
        accountRepository.observeBlockedUsers(currentUserId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    var isRefreshing by remember { mutableStateOf(false) }
    var showAddBlockDialog by remember { mutableStateOf(false) }
    var busyUid by remember { mutableStateOf<String?>(null) }

    val triggerRefresh: () -> Unit = {
        if (!isRefreshing) {
            isRefreshing = true
            scope.launch {
                val res = accountRepository.refreshBlockedUsersOnce(currentUserId)
                delay(350L)
                isRefreshing = false
                res.onFailure { err ->
                    snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to refresh blocked list")
                }
            }
        }
    }

    val blockedUids = remember(blockedList) { blockedList.map { it.blockedUid }.toSet() }
    val blockableContacts = remember(allContacts, blockedUids, currentUserId) {
        allContacts.filter { it.contactUid.isNotBlank() && it.contactUid != currentUserId && it.contactUid !in blockedUids }
    }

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
                    actions = {
                        IconButton(
                            onClick = { showAddBlockDialog = true },
                            modifier = Modifier.testTag("blocked_add_user_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Block user")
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
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = triggerRefresh,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (blockedList.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Filled.Block,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("No blocked or restricted users", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Users you block or restrict will appear here. Pull down to refresh.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { showAddBlockDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.testTag("blocked_empty_add_button")
                        ) {
                            Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Block a User")
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 640.dp),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(blockedList, key = { it.blockedUid }) { record ->
                                val isRowBusy = busyUid == record.blockedUid
                                SettingsGroupCard {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        BartaAvatar(
                                            name = record.displayName.ifBlank { "U" },
                                            colorHex = record.avatarColorHex.ifBlank { "#4F46E5" },
                                            size = 44.dp
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(record.displayName.ifBlank { "User" }, fontWeight = FontWeight.Bold)
                                            val handlePart = if (record.handle.isNotBlank()) " • @${record.handle}" else ""
                                            Text(
                                                text = (if (record.restricted) "Restricted" else "Blocked") + handlePart,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (record.restricted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                            )
                                        }
                                        TextButton(
                                            enabled = !isRowBusy,
                                            onClick = {
                                                busyUid = record.blockedUid
                                                scope.launch {
                                                    val res = accountRepository.blockOrRestrictUser(
                                                        targetUid = record.blockedUid,
                                                        displayName = record.displayName,
                                                        handle = record.handle,
                                                        avatarColorHex = record.avatarColorHex,
                                                        restrictedOnly = !record.restricted
                                                    )
                                                    busyUid = null
                                                    res.onSuccess {
                                                        snackbarHostState.showSnackbar(
                                                            if (!record.restricted) "Switched to Restricted" else "Switched to Blocked"
                                                        )
                                                    }.onFailure { err ->
                                                        snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to update status")
                                                    }
                                                }
                                            },
                                            modifier = Modifier.testTag("blocked_toggle_${record.blockedUid}")
                                        ) { Text(if (record.restricted) "Block" else "Restrict") }
                                        OutlinedButton(
                                            enabled = !isRowBusy,
                                            onClick = {
                                                busyUid = record.blockedUid
                                                scope.launch {
                                                    val res = accountRepository.unblockUser(record.blockedUid)
                                                    busyUid = null
                                                    res.onSuccess {
                                                        snackbarHostState.showSnackbar("User unblocked")
                                                    }.onFailure { err ->
                                                        snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to unblock user")
                                                    }
                                                }
                                            },
                                            modifier = Modifier.testTag("blocked_unblock_${record.blockedUid}")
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

    if (showAddBlockDialog) {
        BlockUserPickerDialog(
            contacts = blockableContacts,
            onFindByHandle = onFindByHandle,
            onDismiss = { showAddBlockDialog = false },
            onBlock = { uid, name, handle, colorHex ->
                showAddBlockDialog = false
                scope.launch {
                    accountRepository.blockOrRestrictUser(
                        targetUid = uid,
                        displayName = name,
                        handle = handle,
                        avatarColorHex = colorHex,
                        restrictedOnly = false
                    ).onSuccess {
                        snackbarHostState.showSnackbar("$name has been blocked")
                    }.onFailure { err ->
                        snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to block user")
                    }
                }
            }
        )
    }
}

@Composable
private fun BlockUserPickerDialog(
    contacts: List<Contact>,
    onFindByHandle: (suspend (String) -> Result<UserHandle?>)?,
    onDismiss: () -> Unit,
    onBlock: (uid: String, name: String, handle: String, colorHex: String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var handleInput by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val closeSafely = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        onDismiss()
    }

    LiquidGlassDialog(
        onDismissRequest = closeSafely,
        icon = { Icon(Icons.Filled.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text("Block a User", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (onFindByHandle != null) {
                    OutlinedTextField(
                        value = handleInput,
                        onValueChange = {
                            handleInput = it
                            errorMsg = null
                        },
                        label = { Text("Enter @handle") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("block_handle_input")
                    )
                    Button(
                        enabled = !searching && handleInput.trim().removePrefix("@").length >= 3,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        onClick = {
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                            searching = true
                            errorMsg = null
                            scope.launch {
                                val res = onFindByHandle(handleInput.trim())
                                searching = false
                                val found = res.getOrNull()
                                if (found != null && found.userId.isNotBlank()) {
                                    onBlock(found.userId, found.displayName, found.handle, found.avatarColorHex)
                                } else {
                                    errorMsg = res.exceptionOrNull()?.localizedMessage ?: "No user found with that handle."
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("block_by_handle_button")
                    ) {
                        if (searching) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onError)
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text("Block by Handle")
                    }
                }
                if (!errorMsg.isNullOrBlank()) {
                    Text(errorMsg.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                if (contacts.isNotEmpty()) {
                    Text("Or select from your contacts:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(contacts, key = { it.contactUid }) { contact ->
                            Surface(
                                onClick = {
                                    focusManager.clearFocus(force = true)
                                    keyboardController?.hide()
                                    onBlock(contact.contactUid, contact.displayName, contact.contactHandle, contact.avatarColorHex)
                                },
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("block_contact_pick_${contact.contactUid}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    BartaAvatar(name = contact.displayName, colorHex = contact.avatarColorHex, size = 36.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(contact.displayName, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        Text("@${contact.contactHandle}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Icon(Icons.Filled.Block, contentDescription = "Block", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                } else if (onFindByHandle == null) {
                    Text("No contacts available to block.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = closeSafely) { Text("Close") }
        }
    )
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
    var isRefreshing by remember { mutableStateOf(false) }

    val fmt = remember { SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.US) }

    val triggerRefresh: () -> Unit = {
        if (!isRefreshing) {
            isRefreshing = true
            scope.launch {
                val res = accountRepository.refreshSessionsOnce(currentUserId)
                delay(350L)
                isRefreshing = false
                res.onFailure { err ->
                    snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to refresh sessions")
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
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = triggerRefresh,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (sessions.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Filled.Devices, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(48.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("No recorded sessions yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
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
                                                                .onFailure { err -> snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to revoke session") }
                                                        }
                                                    }
                                                ) { Text("Revoke") }
                                            }
                                            IconButton(
                                                onClick = {
                                                    scope.launch {
                                                        accountRepository.removeSession(session.id)
                                                            .onSuccess { snackbarHostState.showSnackbar("Session removed") }
                                                            .onFailure { err -> snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to remove session") }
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
}
