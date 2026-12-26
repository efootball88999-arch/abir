package com.example.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.automation.AutoReplyMatchResult
import com.example.automation.AutoReplyMatcher
import com.example.automation.AutoReplyRule
import com.example.automation.AutomationDefaults
import com.example.automation.AutomationEngine
import com.example.automation.AutomationRepository
import com.example.automation.CloudflareWorkerClient
import com.example.automation.ScheduledMessageRecord
import com.example.automation.ScheduledMessageStatus
import com.example.model.Chat
import com.example.ui.components.AutoReplyRuleDialog
import com.example.ui.components.AutoReplySettingsSheet
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.ScheduledMessageComposerSheet
import com.example.ui.theme.LocalBartaColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartAutomationScreen(
    currentUserId: String,
    currentUserName: String,
    availableChats: List<Chat>,
    preselectedChatId: String = "",
    initialTab: Int = 0,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val bartaColors = LocalBartaColors.current
    val repo = remember(context) { AutomationRepository(context) }

    val scheduled by AutomationEngine.scheduledMessages.collectAsStateWithLifecycle()
    val rules by AutomationEngine.rules.collectAsStateWithLifecycle()
    val history by AutomationEngine.history.collectAsStateWithLifecycle()
    val config by AutomationEngine.config.collectAsStateWithLifecycle()
    val engineRunning by AutomationEngine.isRunning.collectAsStateWithLifecycle()
    val lastSyncAtMs by AutomationEngine.lastSyncAtMs.collectAsStateWithLifecycle()
    val cloudflareUrl by CloudflareWorkerClient.workerUrl.collectAsStateWithLifecycle()
    val cloudflareDashboard by CloudflareWorkerClient.dashboard.collectAsStateWithLifecycle()
    var cloudflareRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(currentUserId) {
        CloudflareWorkerClient.load(context)
        if (currentUserId.isNotBlank()) {
            AutomationEngine.start(context, currentUserId)
            if (CloudflareWorkerClient.isConfigured()) {
                cloudflareRefreshing = true
                CloudflareWorkerClient.refreshDashboard()
                cloudflareRefreshing = false
            }
        }
    }

    var selectedTab by remember(initialTab, preselectedChatId) {
        mutableIntStateOf(if (preselectedChatId.isNotBlank()) 1 else initialTab.coerceIn(0, 3))
    }
    var showScheduleComposer by remember(preselectedChatId) {
        mutableStateOf(preselectedChatId.isNotBlank())
    }
    var editingSchedule by remember { mutableStateOf<ScheduledMessageRecord?>(null) }
    var previewSchedule by remember { mutableStateOf<ScheduledMessageRecord?>(null) }

    var showRuleDialog by remember { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<AutoReplyRule?>(null) }
    var showSettingsSheet by remember { mutableStateOf(false) }

    var testInput by remember { mutableStateOf("") }
    var isTesting by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<AutoReplyMatchResult?>(null) }
    var testAttempted by remember { mutableStateOf(false) }

    fun toast(msg: String) {
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    fun refreshCfDashboard() {
        if (!CloudflareWorkerClient.isConfigured()) return
        scope.launch {
            cloudflareRefreshing = true
            CloudflareWorkerClient.refreshDashboard()
                .onFailure { toast("Cloudflare: ${it.localizedMessage ?: "Connection failed"}") }
            cloudflareRefreshing = false
        }
    }

    fun loadExamplesAndSync() {
        scope.launch {
            val examples = AutomationDefaults.exampleRules(currentUserId)
            var count = 0
            examples.forEach { rule ->
                repo.saveAutoReplyRule(rule, isNew = true)
                    .onSuccess { newId ->
                        count++
                        if (CloudflareWorkerClient.isConfigured()) {
                            CloudflareWorkerClient.syncAutoReplyRule(rule.copy(id = newId), isNew = true)
                        }
                    }
            }
            if (count > 0) {
                toast("Loaded $count Bengali/English starter rules!")
                refreshCfDashboard()
            } else {
                toast("Failed to load starter rules")
            }
        }
    }

    val tabs = listOf("Dashboard", "Scheduled", "Auto Reply", "History")

    LiquidGlassBackdrop(isDark = bartaColors.isDark) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = { Text("Smart Auto & Reply", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("automation_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showSettingsSheet = true },
                            modifier = Modifier.testTag("automation_top_settings_button")
                        ) {
                            Icon(Icons.Filled.Settings, contentDescription = "Automation settings")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = bartaColors.headerContainer,
                        titleContentColor = bartaColors.onHeaderContainer,
                        navigationIconContentColor = bartaColors.onHeaderContainer,
                        actionIconContentColor = bartaColors.onHeaderContainer
                    )
                )
            },
            floatingActionButton = {
                if (selectedTab == 1 || selectedTab == 2) {
                    FloatingActionButton(
                        onClick = {
                            if (selectedTab == 1) {
                                editingSchedule = null
                                showScheduleComposer = true
                            } else {
                                editingRule = null
                                showRuleDialog = true
                            }
                        },
                        modifier = Modifier.testTag("automation_fab")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = if (selectedTab == 1) "New schedule" else "New rule"
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                ) {
                    TabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = Color.Transparent
                    ) {
                        tabs.forEachIndexed { idx, label ->
                            Tab(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                text = { Text(label, maxLines = 1) },
                                modifier = Modifier.testTag("automation_tab_$idx")
                            )
                        }
                    }

                    when (selectedTab) {
                        0 -> AutomationDashboardTab(
                            scheduled = scheduled,
                            rules = rules,
                            history = history,
                            config = config,
                            engineRunning = engineRunning,
                            lastSyncAtMs = lastSyncAtMs,
                            cloudflareUrl = cloudflareUrl,
                            cloudflareDashboard = cloudflareDashboard,
                            cloudflareRefreshing = cloudflareRefreshing,
                            onSaveCloudflareUrl = { rawUrl ->
                                CloudflareWorkerClient.saveWorkerUrl(context, rawUrl)
                                    .onSuccess { cleaned ->
                                        if (cleaned.isBlank()) {
                                            toast("Cloudflare Worker disconnected")
                                        } else {
                                            scope.launch {
                                                cloudflareRefreshing = true
                                                CloudflareWorkerClient.refreshDashboard()
                                                    .onSuccess { toast("Connected to Cloudflare Worker!") }
                                                    .onFailure { toast("Saved URL, check connection: ${it.localizedMessage ?: "Error"}") }
                                                cloudflareRefreshing = false
                                            }
                                        }
                                    }
                                    .onFailure { toast(it.localizedMessage ?: "Invalid HTTPS URL") }
                            },
                            onRefreshCloudflare = { refreshCfDashboard() },
                            onSyncNow = {
                                AutomationEngine.syncNow(context)
                                refreshCfDashboard()
                                toast("Syncing scheduled queue...")
                            },
                            onOpenNewSchedule = {
                                editingSchedule = null
                                showScheduleComposer = true
                            },
                            onOpenNewRule = {
                                editingRule = null
                                showRuleDialog = true
                            },
                            onLoadExampleRules = { loadExamplesAndSync() },
                            onOpenSettings = { showSettingsSheet = true }
                        )

                        1 -> ScheduledMessagesTab(
                            scheduled = scheduled,
                            onPreview = { previewSchedule = it },
                            onEdit = {
                                editingSchedule = it
                                showScheduleComposer = true
                            },
                            onTogglePause = { rec ->
                                val nextStatus = if (rec.statusEnum() == ScheduledMessageStatus.PAUSED) {
                                    ScheduledMessageStatus.PENDING.raw
                                } else {
                                    ScheduledMessageStatus.PAUSED.raw
                                }
                                val updated = rec.copy(status = nextStatus)
                                scope.launch {
                                    repo.saveScheduledMessage(updated, isNew = false)
                                        .onSuccess {
                                            if (CloudflareWorkerClient.isConfigured()) {
                                                CloudflareWorkerClient.syncScheduledUpdate(updated)
                                                    .onFailure { toast("CF sync: ${it.localizedMessage ?: "Failed"}") }
                                                refreshCfDashboard()
                                            }
                                            toast(if (nextStatus == "paused") "Schedule paused" else "Schedule resumed")
                                        }
                                        .onFailure { toast(it.localizedMessage ?: "Update failed") }
                                }
                            },
                            onDuplicate = { rec ->
                                scope.launch {
                                    repo.duplicateScheduledMessage(rec)
                                        .onSuccess { newId ->
                                            if (CloudflareWorkerClient.isConfigured()) {
                                                val copy = rec.copy(
                                                    id = newId,
                                                    uniqueMessageId = java.util.UUID.randomUUID().toString().replace("-", "").take(24),
                                                    status = ScheduledMessageStatus.PENDING.raw,
                                                    scheduledAtMs = maxOf(rec.scheduledAtMs, System.currentTimeMillis() + 10 * 60 * 1000L),
                                                    retryCount = 0,
                                                    sentCount = 0,
                                                    lastSentAtMs = 0L,
                                                    lastError = ""
                                                )
                                                CloudflareWorkerClient.syncScheduledCreate(copy)
                                                    .onFailure { toast("CF sync: ${it.localizedMessage ?: "Failed"}") }
                                                refreshCfDashboard()
                                            }
                                            toast("Duplicated scheduled message")
                                        }
                                        .onFailure { toast(it.localizedMessage ?: "Duplicate failed") }
                                }
                            },
                            onSendNow = { rec ->
                                scope.launch {
                                    if (CloudflareWorkerClient.isConfigured() &&
                                        rec.targetChatIds.none { it.startsWith("secret_") || it.startsWith("sc_") }
                                    ) {
                                        CloudflareWorkerClient.syncScheduledSendNow(rec.id)
                                            .onSuccess {
                                                toast("Triggered send via Cloudflare Worker!")
                                                refreshCfDashboard()
                                            }
                                            .onFailure {
                                                repo.executeScheduledMessageNow(rec, currentUserName)
                                                    .onSuccess { cnt ->
                                                        toast(if (cnt > 0) "Sent to $cnt chat(s)!" else "Already sending or paused")
                                                    }
                                                    .onFailure { e -> toast(e.localizedMessage ?: "Send failed") }
                                            }
                                    } else {
                                        repo.executeScheduledMessageNow(rec, currentUserName)
                                            .onSuccess { cnt ->
                                                toast(if (cnt > 0) "Sent to $cnt chat(s)!" else "Already sending or paused")
                                            }
                                            .onFailure { toast(it.localizedMessage ?: "Send failed") }
                                    }
                                }
                            },
                            onDelete = { rec ->
                                scope.launch {
                                    repo.deleteScheduledMessage(rec.id)
                                        .onSuccess {
                                            if (CloudflareWorkerClient.isConfigured()) {
                                                CloudflareWorkerClient.syncScheduledDelete(rec.id)
                                                refreshCfDashboard()
                                            }
                                            toast("Schedule deleted")
                                        }
                                        .onFailure { toast(it.localizedMessage ?: "Delete failed") }
                                }
                            }
                        )

                        2 -> AutoReplyRulesTab(
                            config = config,
                            rules = rules,
                            isTesting = isTesting,
                            testInput = testInput,
                            testResult = testResult,
                            testAttempted = testAttempted,
                            onTestInputChange = {
                                testInput = it
                                testAttempted = false
                            },
                            onRunTest = {
                                scope.launch {
                                    isTesting = true
                                    testAttempted = true
                                    testResult = AutoReplyMatcher.match(
                                        incomingText = testInput,
                                        rules = rules,
                                        config = config,
                                        allowAiSemantic = config.aiSemanticEnabled
                                    )
                                    isTesting = false
                                }
                            },
                            onToggleMaster = { enabled ->
                                val updated = config.copy(ownerId = currentUserId, enabled = enabled)
                                scope.launch {
                                    repo.saveAutoReplyConfig(updated)
                                        .onSuccess {
                                            if (CloudflareWorkerClient.isConfigured()) {
                                                CloudflareWorkerClient.syncAutoReplySettings(updated)
                                                    .onFailure { toast("CF sync: ${it.localizedMessage ?: "Failed"}") }
                                            }
                                            toast(if (enabled) "Smart Auto Reply enabled" else "Smart Auto Reply paused")
                                        }
                                        .onFailure { toast(it.localizedMessage ?: "Failed to update") }
                                }
                            },
                            onSelectPreset = { mode ->
                                val updated = config.copy(ownerId = currentUserId, presetMode = mode.raw)
                                scope.launch {
                                    repo.saveAutoReplyConfig(updated)
                                        .onSuccess {
                                            if (CloudflareWorkerClient.isConfigured()) {
                                                CloudflareWorkerClient.syncAutoReplySettings(updated)
                                            }
                                            toast("Preset set to ${mode.emoji} ${mode.label}")
                                        }
                                }
                            },
                            onOpenSettings = { showSettingsSheet = true },
                            onLoadExamples = { loadExamplesAndSync() },
                            onToggleRule = { rule, enabled ->
                                val updated = rule.copy(enabled = enabled)
                                scope.launch {
                                    repo.saveAutoReplyRule(updated, isNew = false)
                                        .onSuccess {
                                            if (CloudflareWorkerClient.isConfigured()) {
                                                CloudflareWorkerClient.syncAutoReplyRule(updated, isNew = false)
                                                refreshCfDashboard()
                                            }
                                        }
                                }
                            },
                            onEditRule = { rule ->
                                editingRule = rule
                                showRuleDialog = true
                            },
                            onDeleteRule = { rule ->
                                scope.launch {
                                    repo.deleteAutoReplyRule(rule.id)
                                        .onSuccess {
                                            if (CloudflareWorkerClient.isConfigured()) {
                                                CloudflareWorkerClient.syncAutoReplyRuleDelete(rule.id)
                                                refreshCfDashboard()
                                            }
                                            toast("Rule deleted")
                                        }
                                }
                            }
                        )

                        3 -> AutoReplyHistoryTab(
                            history = history,
                            onClearHistory = {
                                scope.launch {
                                    repo.clearHistory()
                                        .onSuccess { toast("History cleared") }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showScheduleComposer) {
        ScheduledMessageComposerSheet(
            initialRecord = editingSchedule,
            preselectedChatId = if (editingSchedule == null) preselectedChatId else "",
            currentUserId = currentUserId,
            currentUserName = currentUserName,
            availableChats = availableChats,
            onDismiss = {
                showScheduleComposer = false
                editingSchedule = null
            },
            onSaveRecords = { records, isEdit ->
                showScheduleComposer = false
                editingSchedule = null
                scope.launch {
                    var ok = 0
                    var failMsg: String? = null
                    var cfWarn: String? = null
                    records.forEach { rec ->
                        repo.saveScheduledMessage(rec, isNew = !isEdit)
                            .onSuccess { savedId ->
                                ok++
                                if (CloudflareWorkerClient.isConfigured()) {
                                    val savedRec = rec.copy(id = savedId)
                                    val cfRes = if (isEdit) {
                                        CloudflareWorkerClient.syncScheduledUpdate(savedRec)
                                    } else {
                                        CloudflareWorkerClient.syncScheduledCreate(savedRec)
                                    }
                                    cfRes.onFailure { cfWarn = it.localizedMessage }
                                }
                            }
                            .onFailure { failMsg = it.localizedMessage }
                    }
                    if (ok > 0) {
                        if (CloudflareWorkerClient.isConfigured()) refreshCfDashboard()
                        val base = if (isEdit) "Schedule updated" else "Saved $ok scheduled message(s)"
                        toast(if (cfWarn != null) "$base (Cloudflare: $cfWarn)" else base)
                        selectedTab = 1
                    } else {
                        toast(failMsg ?: "Could not save schedule")
                    }
                }
            }
        )
    }

    previewSchedule?.let { rec ->
        AlertDialog(
            onDismissRequest = { previewSchedule = null },
            shape = RoundedCornerShape(12.dp),
            title = { Text("Scheduled Message Preview", fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text("Status: ${rec.statusEnum().label}", fontWeight = FontWeight.SemiBold)
                    Text("When: ${rec.formattedScheduleTime()}")
                    Text("Repeat: ${rec.recurrenceEnum().label}")
                    Text("To: ${rec.targetChatTitles.joinToString(", ").ifBlank { "Chat" }}")
                    if (rec.fileName.isNotBlank()) {
                        Text("Attachment: [${rec.messageType}] ${rec.fileName}")
                    }
                    Text(
                        text = rec.text.ifBlank { "(No text caption)" },
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { previewSchedule = null }) { Text("Close") }
            }
        )
    }

    if (showRuleDialog) {
        AutoReplyRuleDialog(
            initialRule = editingRule,
            currentUserId = currentUserId,
            availableChats = availableChats,
            onDismiss = {
                showRuleDialog = false
                editingRule = null
            },
            onSave = { rule, isNew ->
                showRuleDialog = false
                editingRule = null
                scope.launch {
                    repo.saveAutoReplyRule(rule, isNew = isNew)
                        .onSuccess { savedId ->
                            if (CloudflareWorkerClient.isConfigured()) {
                                CloudflareWorkerClient.syncAutoReplyRule(rule.copy(id = savedId), isNew = isNew)
                                    .onFailure { toast("CF sync: ${it.localizedMessage ?: "Failed"}") }
                                refreshCfDashboard()
                            }
                            toast(if (isNew) "Rule added" else "Rule updated")
                        }
                        .onFailure { toast(it.localizedMessage ?: "Failed to save rule") }
                }
            }
        )
    }

    if (showSettingsSheet) {
        AutoReplySettingsSheet(
            config = config,
            currentUserId = currentUserId,
            availableChats = availableChats,
            onDismiss = { showSettingsSheet = false },
            onSave = { updated ->
                showSettingsSheet = false
                scope.launch {
                    repo.saveAutoReplyConfig(updated)
                        .onSuccess {
                            if (CloudflareWorkerClient.isConfigured()) {
                                CloudflareWorkerClient.syncAutoReplySettings(updated)
                                    .onFailure { toast("CF sync: ${it.localizedMessage ?: "Failed"}") }
                            }
                            toast("Automation settings saved")
                        }
                        .onFailure { toast(it.localizedMessage ?: "Failed to save settings") }
                }
            }
        )
    }
}
