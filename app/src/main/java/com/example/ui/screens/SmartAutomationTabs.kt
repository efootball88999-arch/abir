package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.automation.AutoReplyConfig
import com.example.automation.AutoReplyHistoryItem
import com.example.automation.AutoReplyMatchResult
import com.example.automation.AutoReplyPresetMode
import com.example.automation.AutoReplyRule
import com.example.automation.CloudflareDashboard
import com.example.automation.ScheduledMessageRecord
import com.example.automation.ScheduledMessageStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun AutomationDashboardTab(
    scheduled: List<ScheduledMessageRecord>,
    rules: List<AutoReplyRule>,
    history: List<AutoReplyHistoryItem>,
    config: AutoReplyConfig,
    engineRunning: Boolean,
    lastSyncAtMs: Long,
    cloudflareUrl: String,
    cloudflareDashboard: CloudflareDashboard,
    cloudflareRefreshing: Boolean,
    onSaveCloudflareUrl: (String) -> Unit,
    onRefreshCloudflare: () -> Unit,
    onSyncNow: () -> Unit,
    onOpenNewSchedule: () -> Unit,
    onOpenNewRule: () -> Unit,
    onLoadExampleRules: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val cfConnected = cloudflareDashboard.serverStatus in listOf("online", "idle", "degraded")
    val totalScheduled = if (cfConnected) cloudflareDashboard.scheduledMessages else scheduled.size
    val pendingCount = if (cfConnected) cloudflareDashboard.pendingMessages else scheduled.count { it.statusEnum() == ScheduledMessageStatus.PENDING }
    val sentSchedulesCount = scheduled.sumOf { it.sentCount }
    val sentRecordsCount = if (cfConnected) cloudflareDashboard.sentMessages else scheduled.count { it.statusEnum() == ScheduledMessageStatus.SENT }
    val failedCount = if (cfConnected) cloudflareDashboard.failedMessages else scheduled.count { it.statusEnum() == ScheduledMessageStatus.FAILED }
    val activeRulesCount = if (cfConnected) cloudflareDashboard.activeAutoReplyRules else rules.count { it.enabled }
    val sentRepliesCount = if (cfConnected) cloudflareDashboard.autoRepliesSent else history.count { it.status == "sent" }
    val totalAutoSent = (if (cfConnected) cloudflareDashboard.sentMessages else sentSchedulesCount) +
        maxOf(sentRepliesCount, rules.sumOf { it.hitCount })
    val nextScheduled = scheduled
        .filter { it.statusEnum() == ScheduledMessageStatus.PENDING && it.scheduledAtMs > 0L }
        .minByOrNull { it.scheduledAtMs }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.CloudDone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = if (engineRunning) "Engine Active • Cloud Synced" else "Cloud Synced",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        IconButton(onClick = onSyncNow, modifier = Modifier.testTag("dashboard_sync_button")) {
                            Icon(Icons.Filled.Sync, contentDescription = "Sync now")
                        }
                    }
                    Text(
                        text = "Auto Reply: ${if (config.isCurrentlyActive()) "ON (${config.presetEnum().emoji} ${config.presetEnum().label})" else "OFF"} • Scheduled Send: ${if (config.scheduledSendPermissionGranted) "Allowed" else "Blocked"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    if (lastSyncAtMs > 0L) {
                        val fmt = SimpleDateFormat("hh:mm:ss a", Locale.getDefault()).format(Date(lastSyncAtMs))
                        Text(
                            text = "Last synced: $fmt",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        }

        // Cloudflare Workers + D1 Server Card (No Firebase Blaze required)
        item {
            CloudflareServerCard(
                savedUrl = cloudflareUrl,
                dashboard = cloudflareDashboard,
                isRefreshing = cloudflareRefreshing,
                onSaveUrl = onSaveCloudflareUrl,
                onRefresh = onRefreshCloudflare
            )
        }

        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Connect your Cloudflare Workers + D1 URL above to run Scheduled Messages & Auto Replies 24/7 on the Free Plan (no Firebase Blaze needed), even when your phone is powered off. Secret Chats always remain End-to-End Encrypted on device.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Next Scheduled Highlight
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "NEXT SCHEDULED MESSAGE",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    val cfNextText = if (cfConnected) cloudflareDashboard.nextScheduledText else ""
                    if (cfNextText.isNotBlank()) {
                        Text(
                            text = cfNextText,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${cloudflareDashboard.nextScheduledFormatted} • Cloudflare D1 Queue",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else if (nextScheduled == null) {
                        Text(
                            text = "No upcoming messages scheduled",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = nextScheduled.text.ifBlank { nextScheduled.fileName }.ifBlank { "Scheduled attachment" },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "To: ${nextScheduled.targetChatTitles.joinToString(", ").ifBlank { "Chat" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${nextScheduled.formattedScheduleTime()} • ${nextScheduled.recurrenceEnum().label}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // 8 Dashboard Metrics in 2-column grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DashboardStatCard("Scheduled", "$totalScheduled", "Total records", Modifier.weight(1f))
                    DashboardStatCard("Pending", "$pendingCount", "Waiting in queue", Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DashboardStatCard("Sent", "$sentRecordsCount", "$sentSchedulesCount total cycles", Modifier.weight(1f))
                    DashboardStatCard("Failed", "$failedCount", "Auto-retry enabled", Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DashboardStatCard("Active Rules", "$activeRulesCount", "${rules.size} total rules", Modifier.weight(1f))
                    DashboardStatCard("History Logs", "${history.size}", "Recent replies", Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DashboardStatCard(
                        "Total Auto Sent",
                        "$totalAutoSent",
                        "Scheduled + Auto Reply",
                        Modifier.weight(1f)
                    )
                    DashboardStatCard(
                        "AI Matching",
                        if (config.aiSemanticEnabled) "ON" else "OFF",
                        "Gemini semantic",
                        Modifier.weight(1f)
                    )
                }
            }
        }

        // Quick Actions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onOpenNewSchedule,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("dashboard_schedule_button")
                    ) {
                        Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Schedule", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onOpenNewRule,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("dashboard_add_rule_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Rule", maxLines = 1)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onLoadExampleRules,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Load 6 Examples", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Settings", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun CloudflareServerCard(
    savedUrl: String,
    dashboard: CloudflareDashboard,
    isRefreshing: Boolean,
    onSaveUrl: (String) -> Unit,
    onRefresh: () -> Unit
) {
    var draftUrl by remember(savedUrl) { mutableStateOf(savedUrl) }
    val (statusLabel, statusColor, statusIcon) = when (dashboard.serverStatus) {
        "online" -> Triple("Online", Color(0xFF16A34A), Icons.Filled.CloudDone)
        "idle" -> Triple("Idle (Cron Ready)", MaterialTheme.colorScheme.primary, Icons.Filled.CloudQueue)
        "degraded" -> Triple("Degraded", Color(0xFFD97706), Icons.Filled.ErrorOutline)
        "error" -> Triple("Error", MaterialTheme.colorScheme.error, Icons.Filled.CloudOff)
        else -> Triple("Not Configured", MaterialTheme.colorScheme.onSurfaceVariant, Icons.Filled.CloudOff)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cloudflare_server_card")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(statusIcon, contentDescription = null, tint = statusColor, modifier = Modifier.size(20.dp))
                    Column {
                        Text(
                            text = "Cloudflare Workers + D1",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Serverless • No Firebase Blaze",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    enabled = !isRefreshing && savedUrl.isNotBlank(),
                    modifier = Modifier.testTag("cloudflare_refresh_button")
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.Sync, contentDescription = "Refresh Cloudflare status")
                    }
                }
            }

            if (dashboard.serverStatus in listOf("online", "idle", "degraded")) {
                Text(
                    text = "Last successful run: ${dashboard.formattedLastExecution("Asia/Dhaka")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (dashboard.errorMessage.isNotBlank()) {
                Text(
                    text = dashboard.errorMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedTextField(
                value = draftUrl,
                onValueChange = { draftUrl = it },
                label = { Text("Worker HTTPS URL") },
                placeholder = { Text("https://pipchat-automation-worker.xxx.workers.dev") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cloudflare_url_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (savedUrl.isNotBlank()) {
                    TextButton(
                        onClick = {
                            draftUrl = ""
                            onSaveUrl("")
                        },
                        modifier = Modifier.testTag("cloudflare_clear_button")
                    ) {
                        Text("Disconnect")
                    }
                    Spacer(Modifier.width(4.dp))
                }
                Button(
                    onClick = { onSaveUrl(draftUrl) },
                    enabled = !isRefreshing,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("cloudflare_save_button")
                ) {
                    Text(if (savedUrl.isBlank()) "Save & Connect" else "Update URL")
                }
            }
        }
    }
}

@Composable
private fun DashboardStatCard(
    label: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScheduledMessagesTab(
    scheduled: List<ScheduledMessageRecord>,
    onPreview: (ScheduledMessageRecord) -> Unit,
    onEdit: (ScheduledMessageRecord) -> Unit,
    onTogglePause: (ScheduledMessageRecord) -> Unit,
    onDuplicate: (ScheduledMessageRecord) -> Unit,
    onSendNow: (ScheduledMessageRecord) -> Unit,
    onDelete: (ScheduledMessageRecord) -> Unit
) {
    var filter by remember { mutableStateOf("all") }
    val filtered = remember(scheduled, filter) {
        when (filter) {
            "all" -> scheduled
            else -> scheduled.filter { it.status.equals(filter, ignoreCase = true) }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("all" to "All", "pending" to "Pending", "sent" to "Sent", "paused" to "Paused", "failed" to "Failed")
                    .forEach { (raw, label) ->
                        FilterChip(
                            selected = filter == raw,
                            onClick = { filter = raw },
                            label = { Text(label) }
                        )
                    }
            }
        }
        if (filtered.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("No scheduled messages here", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Tap + to schedule a text, photo, video, PDF, or recurring message.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.id.ifBlank { it.uniqueMessageId } }) { rec ->
                ScheduledMessageCard(
                    record = rec,
                    onPreview = { onPreview(rec) },
                    onEdit = { onEdit(rec) },
                    onTogglePause = { onTogglePause(rec) },
                    onDuplicate = { onDuplicate(rec) },
                    onSendNow = { onSendNow(rec) },
                    onDelete = { onDelete(rec) }
                )
            }
        }
        item { Spacer(modifier = Modifier.height(72.dp)) }
    }
}

@Composable
private fun ScheduledMessageCard(
    record: ScheduledMessageRecord,
    onPreview: () -> Unit,
    onEdit: () -> Unit,
    onTogglePause: () -> Unit,
    onDuplicate: () -> Unit,
    onSendNow: () -> Unit,
    onDelete: () -> Unit
) {
    val st = record.statusEnum()
    val statusColor = when (st) {
        ScheduledMessageStatus.SENT -> Color(0xFF16A34A)
        ScheduledMessageStatus.FAILED -> MaterialTheme.colorScheme.error
        ScheduledMessageStatus.PAUSED -> Color(0xFFD97706)
        ScheduledMessageStatus.SENDING -> MaterialTheme.colorScheme.tertiary
        ScheduledMessageStatus.PENDING -> MaterialTheme.colorScheme.primary
    }

    Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = st.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = record.recurrenceEnum().label + if (record.sentCount > 0) " • Sent ${record.sentCount}x" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = "To: ${record.targetChatTitles.joinToString(", ").ifBlank { "Chat" }}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = record.text.ifBlank { "📎 ${record.fileName}" }.ifBlank { "Scheduled message" },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            if (record.fileName.isNotBlank() && record.text.isNotBlank()) {
                Text(
                    text = "📎 ${record.messageType.uppercase()}: ${record.fileName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = record.formattedScheduleTime(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (record.lastError.isNotBlank()) {
                Text(
                    text = "Error: ${record.lastError}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPreview) {
                    Icon(Icons.Filled.Visibility, contentDescription = "Preview")
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Filled.Edit, contentDescription = "Edit")
                }
                IconButton(onClick = onTogglePause) {
                    Icon(
                        if (st == ScheduledMessageStatus.PAUSED) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                        contentDescription = if (st == ScheduledMessageStatus.PAUSED) "Resume" else "Pause"
                    )
                }
                IconButton(onClick = onDuplicate) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Duplicate")
                }
                IconButton(onClick = onSendNow) {
                    Icon(Icons.Filled.Send, contentDescription = "Send now", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AutoReplyRulesTab(
    config: AutoReplyConfig,
    rules: List<AutoReplyRule>,
    isTesting: Boolean,
    testInput: String,
    testResult: AutoReplyMatchResult?,
    testAttempted: Boolean,
    onTestInputChange: (String) -> Unit,
    onRunTest: () -> Unit,
    onToggleMaster: (Boolean) -> Unit,
    onSelectPreset: (AutoReplyPresetMode) -> Unit,
    onOpenSettings: () -> Unit,
    onLoadExamples: () -> Unit,
    onToggleRule: (AutoReplyRule, Boolean) -> Unit,
    onEditRule: (AutoReplyRule) -> Unit,
    onDeleteRule: (AutoReplyRule) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Master toggle & Preset Card
        item {
            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Smart Auto Reply", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (config.isCurrentlyActive()) "Active • Scope: ${config.scopeEnum().label}" else "Currently paused",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("auto_reply_settings_button")) {
                            Icon(Icons.Filled.Settings, contentDescription = "Auto reply settings")
                        }
                        Switch(
                            checked = config.enabled,
                            onCheckedChange = onToggleMaster,
                            modifier = Modifier.testTag("auto_reply_master_switch")
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AutoReplyPresetMode.entries.forEach { mode ->
                            FilterChip(
                                selected = config.presetEnum() == mode,
                                onClick = { onSelectPreset(mode) },
                                label = { Text("${mode.emoji} ${mode.label}") }
                            )
                        }
                    }
                }
            }
        }

        // Live Preview & Test Box
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.SmartToy, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Live Preview & Test", fontWeight = FontWeight.Bold)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = testInput,
                            onValueChange = onTestInputChange,
                            placeholder = { Text("Try: kemon aso? / কোথায় আছো / wyd") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("auto_reply_test_input")
                        )
                        Button(
                            onClick = onRunTest,
                            enabled = !isTesting && testInput.isNotBlank(),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("auto_reply_test_button")
                        ) {
                            if (isTesting) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Text("Test")
                            }
                        }
                    }
                    if (testResult != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Matched: ${testResult.matchedLabel} (${testResult.method}, ${(testResult.confidence * 100).toInt()}%)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Reply: ${testResult.replyText}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    } else if (testAttempted && !isTesting) {
                        Text(
                            text = "No matching rule (and default fallback is off).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Rules (${rules.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                TextButton(onClick = onLoadExamples, modifier = Modifier.testTag("load_example_rules_button")) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Load 6 Examples")
                }
            }
        }

        if (rules.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("No auto reply rules yet", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Load the 6 Bengali/English starter rules or tap + to add your own.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = onLoadExamples) {
                            Text("Load 6 Starter Rules")
                        }
                    }
                }
            }
        } else {
            items(rules, key = { it.id.ifBlank { it.title } }) { rule ->
                Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rule.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${rule.matchModeEnum().label} • Priority ${rule.priority} • Cooldown ${rule.cooldownSeconds}s • ${rule.hitCount} hits",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Switch(
                                checked = rule.enabled,
                                onCheckedChange = { onToggleRule(rule, it) }
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            rule.triggers.take(6).forEach { t ->
                                AssistChip(onClick = {}, label = { Text(t, style = MaterialTheme.typography.labelSmall) })
                            }
                            if (rule.triggers.size > 6) {
                                AssistChip(onClick = {}, label = { Text("+${rule.triggers.size - 6}", style = MaterialTheme.typography.labelSmall) })
                            }
                        }
                        Text(
                            text = "↳ ${rule.replyText}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { onEditRule(rule) }) {
                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Edit")
                            }
                            TextButton(onClick = { onDeleteRule(rule) }) {
                                Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                                Spacer(Modifier.width(4.dp))
                                Text("Delete", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(72.dp)) }
    }
}

@Composable
internal fun AutoReplyHistoryTab(
    history: List<AutoReplyHistoryItem>,
    onClearHistory: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (history.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Recent Activity (${history.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    TextButton(onClick = onClearHistory) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear")
                    }
                }
            }
        }
        if (history.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("No auto replies sent yet", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Incoming matches, matched rules, and sent replies will appear here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(history, key = { it.id.ifBlank { "${it.incomingMessageId}_${it.createdAt}" } }) { item ->
                val timeText = item.createdAt?.toDate()?.let {
                    SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(it)
                } ?: "Just now"
                Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = item.chatTitle.ifBlank { item.senderName.ifBlank { "Chat" } },
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(
                                    imageVector = if (item.status == "failed") Icons.Filled.ErrorOutline else Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = if (item.status == "failed") MaterialTheme.colorScheme.error else Color(0xFF16A34A),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(item.status.replace("_", " "), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Text("Incoming: ${item.incomingText}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = "Matched: ${item.matchedRuleTitle.ifBlank { "Rule" }} (${item.matchMethod})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text("Reply: ${item.sentReplyText}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(timeText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
