package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.automation.AutoReplyConfig
import com.example.automation.AutoReplyMatchMode
import com.example.automation.AutoReplyPresetMode
import com.example.automation.AutoReplyRule
import com.example.automation.AutoReplyScope
import com.example.model.Chat
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutoReplyRuleDialog(
    initialRule: AutoReplyRule?,
    currentUserId: String,
    availableChats: List<Chat>,
    onDismiss: () -> Unit,
    onSave: (AutoReplyRule, isNew: Boolean) -> Unit
) {
    val isNew = initialRule == null || initialRule.id.isBlank()
    var title by remember(initialRule) { mutableStateOf(initialRule?.title.orEmpty()) }
    var triggerDraft by remember { mutableStateOf("") }
    val triggers = remember(initialRule) {
        mutableStateListOf<String>().apply {
            addAll(initialRule?.triggers.orEmpty())
        }
    }
    var replyText by remember(initialRule) { mutableStateOf(initialRule?.replyText.orEmpty()) }
    var matchMode by remember(initialRule) {
        mutableStateOf(initialRule?.matchModeEnum() ?: AutoReplyMatchMode.SMART_AI)
    }
    var priority by remember(initialRule) { mutableIntStateOf(initialRule?.priority ?: 70) }
    var cooldownText by remember(initialRule) {
        mutableStateOf((initialRule?.cooldownSeconds ?: 60).toString())
    }
    var enabled by remember(initialRule) { mutableStateOf(initialRule?.enabled ?: true) }
    var scope by remember(initialRule) {
        mutableStateOf(initialRule?.scopeEnum() ?: AutoReplyScope.EVERYONE)
    }
    val selectedChatIds = remember(initialRule) {
        mutableStateListOf<String>().apply {
            addAll(initialRule?.targetChatIds.orEmpty())
        }
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun addDraftTriggers() {
        val parts = triggerDraft.split(",", "\n")
            .map { it.trim() }
            .filter { it.isNotBlank() }
        parts.forEach { p ->
            if (triggers.none { it.equals(p, ignoreCase = true) }) {
                triggers.add(p)
            }
        }
        triggerDraft = ""
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(12.dp),
        title = {
            Text(
                text = if (isNew) "New Auto Reply Rule" else "Edit Auto Reply Rule",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Rule Title") },
                    placeholder = { Text("e.g. Greeting, Where are you?") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rule_title_input")
                )

                Text(
                    text = "Trigger Messages (add multiple Bangla / English / Banglish phrases)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = triggerDraft,
                        onValueChange = { triggerDraft = it },
                        placeholder = { Text("Hi, hlw, হাই...") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("rule_trigger_input")
                    )
                    IconButton(
                        onClick = { addDraftTriggers() },
                        modifier = Modifier.testTag("rule_add_trigger_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Add trigger")
                    }
                }
                if (triggers.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        triggers.forEach { t ->
                            InputChip(
                                selected = true,
                                onClick = { triggers.remove(t) },
                                label = { Text(t) },
                                trailingIcon = {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = "Remove trigger",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = replyText,
                    onValueChange = { replyText = it },
                    label = { Text("Auto Reply Message") },
                    placeholder = { Text("Write the automatic response...") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rule_reply_input")
                )

                Text(
                    text = "Match Mode",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AutoReplyMatchMode.entries.forEach { mode ->
                        FilterChip(
                            selected = matchMode == mode,
                            onClick = { matchMode = mode },
                            label = {
                                Text(
                                    when (mode) {
                                        AutoReplyMatchMode.EXACT -> "Exact"
                                        AutoReplyMatchMode.KEYWORD -> "Keyword"
                                        AutoReplyMatchMode.SMART_AI -> "Smart AI ✨"
                                    }
                                )
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Priority: $priority",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (priority >= 80) "High" else if (priority >= 45) "Normal" else "Low",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = priority.toFloat(),
                    onValueChange = { priority = it.roundToInt() },
                    valueRange = 1f..100f
                )

                OutlinedTextField(
                    value = cooldownText,
                    onValueChange = { cooldownText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Cooldown (seconds per chat)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Apply To",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = scope == AutoReplyScope.EVERYONE,
                        onClick = {
                            scope = AutoReplyScope.EVERYONE
                            selectedChatIds.clear()
                        },
                        label = { Text("All Chats") }
                    )
                    FilterChip(
                        selected = scope == AutoReplyScope.SELECTED_CHATS,
                        onClick = { scope = AutoReplyScope.SELECTED_CHATS },
                        label = { Text("Selected People/Groups") }
                    )
                }
                if (scope == AutoReplyScope.SELECTED_CHATS) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        availableChats.take(15).forEach { chat ->
                            val titleLabel = chat.displayTitle(currentUserId, "Chat")
                            val checked = chat.id in selectedChatIds
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { isChecked ->
                                        if (isChecked) {
                                            if (!checked) selectedChatIds.add(chat.id)
                                        } else {
                                            selectedChatIds.remove(chat.id)
                                        }
                                    }
                                )
                                Text(
                                    text = if (chat.chatType == "group") "👥 $titleLabel" else titleLabel,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Rule Enabled", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }

                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (triggerDraft.isNotBlank()) addDraftTriggers()
                    when {
                        title.isBlank() -> errorMsg = "Enter a rule title."
                        triggers.isEmpty() -> errorMsg = "Add at least one trigger phrase."
                        replyText.isBlank() -> errorMsg = "Enter an auto reply message."
                        else -> {
                            val updated = (initialRule ?: AutoReplyRule()).copy(
                                ownerId = currentUserId,
                                title = title.trim(),
                                triggers = triggers.toList(),
                                replyText = replyText.trim(),
                                matchMode = matchMode.raw,
                                priority = priority.coerceIn(1, 100),
                                enabled = enabled,
                                cooldownSeconds = cooldownText.toIntOrNull()?.coerceIn(0, 86400) ?: 60,
                                targetChatIds = if (scope == AutoReplyScope.SELECTED_CHATS) selectedChatIds.toList() else emptyList(),
                                scope = scope.raw
                            )
                            onSave(updated, isNew)
                        }
                    }
                },
                modifier = Modifier.testTag("rule_save_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AutoReplySettingsSheet(
    config: AutoReplyConfig,
    currentUserId: String,
    availableChats: List<Chat>,
    onDismiss: () -> Unit,
    onSave: (AutoReplyConfig) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var enabled by remember(config) { mutableStateOf(config.enabled) }
    var activeUntilMs by remember(config) { mutableStateOf(config.activeUntilMs) }
    var presetMode by remember(config) { mutableStateOf(config.presetEnum()) }
    var busyReply by remember(config) { mutableStateOf(config.busyReplyText) }
    var sleepingReply by remember(config) { mutableStateOf(config.sleepingReplyText) }
    var meetingReply by remember(config) { mutableStateOf(config.meetingReplyText) }
    var defaultReplyEnabled by remember(config) { mutableStateOf(config.defaultReplyEnabled) }
    var defaultReplyText by remember(config) { mutableStateOf(config.defaultReplyText) }
    var scope by remember(config) { mutableStateOf(config.scopeEnum()) }
    val allowedChats = remember(config) {
        mutableStateListOf<String>().apply { addAll(config.allowedContactUids) }
    }
    var globalCooldownText by remember(config) { mutableStateOf(config.globalCooldownSeconds.toString()) }
    var aiSemanticEnabled by remember(config) { mutableStateOf(config.aiSemanticEnabled) }
    var scheduledPerm by remember(config) { mutableStateOf(config.scheduledSendPermissionGranted) }
    var autoReplyPerm by remember(config) { mutableStateOf(config.autoReplyPermissionGranted) }
    var allowInSecretChats by remember(config) { mutableStateOf(config.allowInSecretChats) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Smart Auto Reply Settings",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Enable Smart Auto Reply", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Automatically replies when matching messages arrive",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = { enabled = it },
                    modifier = Modifier.testTag("settings_auto_reply_master_switch")
                )
            }

            HorizontalDivider()

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Active Time Window", fontWeight = FontWeight.SemiBold)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val now = System.currentTimeMillis()
                val options = listOf(
                    "Always On" to 0L,
                    "30 min" to (now + 30 * 60_000L),
                    "1 hour" to (now + 60 * 60_000L),
                    "2 hours" to (now + 2 * 60 * 60_000L),
                    "8 hours" to (now + 8 * 60 * 60_000L)
                )
                options.forEach { (label, targetMs) ->
                    val isSelected = if (targetMs == 0L) activeUntilMs <= 0L else activeUntilMs > now &&
                        kotlin.math.abs(activeUntilMs - targetMs) < 15 * 60_000L
                    FilterChip(
                        selected = isSelected,
                        onClick = { activeUntilMs = targetMs },
                        label = { Text(label) }
                    )
                }
            }

            HorizontalDivider()

            Text("Status Preset Mode", fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AutoReplyPresetMode.entries.forEach { mode ->
                    FilterChip(
                        selected = presetMode == mode,
                        onClick = { presetMode = mode },
                        label = { Text("${mode.emoji} ${mode.label}") }
                    )
                }
            }
            if (presetMode == AutoReplyPresetMode.BUSY) {
                OutlinedTextField(
                    value = busyReply,
                    onValueChange = { busyReply = it },
                    label = { Text("Busy Mode Reply") },
                    modifier = Modifier.fillMaxWidth()
                )
            } else if (presetMode == AutoReplyPresetMode.SLEEPING) {
                OutlinedTextField(
                    value = sleepingReply,
                    onValueChange = { sleepingReply = it },
                    label = { Text("Sleeping Mode Reply") },
                    modifier = Modifier.fillMaxWidth()
                )
            } else if (presetMode == AutoReplyPresetMode.MEETING) {
                OutlinedTextField(
                    value = meetingReply,
                    onValueChange = { meetingReply = it },
                    label = { Text("In Meeting Reply") },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Default Fallback Reply", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Reply when no rule or preset matches (off = stay silent)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = defaultReplyEnabled, onCheckedChange = { defaultReplyEnabled = it })
            }
            if (defaultReplyEnabled) {
                OutlinedTextField(
                    value = defaultReplyText,
                    onValueChange = { defaultReplyText = it },
                    label = { Text("Default Reply Text") },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            HorizontalDivider()

            Text("Who Receives Auto Replies", fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AutoReplyScope.entries.forEach { sc ->
                    FilterChip(
                        selected = scope == sc,
                        onClick = { scope = sc },
                        label = { Text(sc.label) }
                    )
                }
            }
            if (scope == AutoReplyScope.SELECTED_CHATS) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    availableChats.take(15).forEach { chat ->
                        val title = chat.displayTitle(currentUserId, "Chat")
                        val checked = chat.id in allowedChats
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    if (isChecked) {
                                        if (!checked) allowedChats.add(chat.id)
                                    } else {
                                        allowedChats.remove(chat.id)
                                    }
                                }
                            )
                            Text(if (chat.chatType == "group") "👥 $title" else title)
                        }
                    }
                }
            }

            OutlinedTextField(
                value = globalCooldownText,
                onValueChange = { globalCooldownText = it.filter { c -> c.isDigit() } },
                label = { Text("Global Cooldown per Chat (seconds)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("AI Semantic Matching (Gemini)", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Understands Bangla, English & Banglish meaning and typos",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(checked = aiSemanticEnabled, onCheckedChange = { aiSemanticEnabled = it })
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Security & Permissions", fontWeight = FontWeight.Bold)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Allow Scheduled Auto Send", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = scheduledPerm, onCheckedChange = { scheduledPerm = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Allow Smart Auto Reply", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = autoReplyPerm, onCheckedChange = { autoReplyPerm = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Column {
                                Text("Allow in Secret Chats", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "Off by default to keep E2E Secret Chats untouched by servers.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(checked = allowInSecretChats, onCheckedChange = { allowInSecretChats = it })
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = {
                    onSave(
                        config.copy(
                            ownerId = currentUserId,
                            enabled = enabled,
                            activeUntilMs = activeUntilMs,
                            presetMode = presetMode.raw,
                            busyReplyText = busyReply.trim(),
                            sleepingReplyText = sleepingReply.trim(),
                            meetingReplyText = meetingReply.trim(),
                            defaultReplyEnabled = defaultReplyEnabled,
                            defaultReplyText = defaultReplyText.trim(),
                            scope = scope.raw,
                            allowedContactUids = allowedChats.toList(),
                            globalCooldownSeconds = globalCooldownText.toIntOrNull()?.coerceIn(0, 86400) ?: 45,
                            aiSemanticEnabled = aiSemanticEnabled,
                            scheduledSendPermissionGranted = scheduledPerm,
                            autoReplyPermissionGranted = autoReplyPerm,
                            allowInSecretChats = allowInSecretChats
                        )
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("auto_reply_settings_save_button")
            ) {
                Text("Save Settings", fontWeight = FontWeight.Bold)
            }
        }
    }
}
