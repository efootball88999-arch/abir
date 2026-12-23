package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddTask
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MarkUnreadChatAlt
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.group.EditHistoryEntry
import com.example.group.GroupAnnouncement
import com.example.group.GroupCodecPrefixes
import com.example.group.GroupEvent
import com.example.group.GroupNoteItem
import com.example.group.GroupTaskItem
import com.example.group.RichPollConfig
import com.example.group.RsvpStatus
import com.example.group.ScheduledGroupMessage
import com.example.group.TaskPriority
import com.example.model.ChatMessage
import com.example.viewmodel.GroupAiUiResult
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PinnedGroupBanner(
    text: String,
    pinnedCount: Int,
    onClick: () -> Unit,
    onDismiss: (() -> Unit)? = null
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("group_pinned_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Filled.PushPin,
                contentDescription = "Pinned",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (pinnedCount > 1) "Pinned ($pinnedCount)" else "Pinned Message",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onDismiss != null) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Hide pin", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
fun SmartReplyChipBar(
    suggestions: List<String>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (suggestions.isEmpty()) return
    Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.AutoAwesome,
                contentDescription = "AI Replies",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            suggestions.forEach { chip ->
                AssistChip(
                    onClick = { onPick(chip) },
                    label = { Text(chip, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Filled.Close, contentDescription = "Dismiss suggestions", modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
fun MentionSuggestionBar(
    suggestions: List<Pair<String, String>>, // (insertToken, label)
    onSelect: (String) -> Unit
) {
    if (suggestions.isEmpty()) return
    Surface(
        tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            suggestions.forEach { (token, label) ->
                FilterChip(
                    selected = false,
                    onClick = { onSelect(token) },
                    label = { Text("@$label", maxLines = 1) }
                )
            }
        }
    }
}

/**
 * Renders structured group cards (Announcement, Event+RSVP, Task, Note) inline in chat.
 */
@Composable
fun GroupRichCardBubble(
    message: ChatMessage,
    currentUserId: String,
    rsvpMap: Map<String, RsvpStatus> = emptyMap(),
    taskCompletedOverride: Boolean? = null,
    onRsvp: (String, RsvpStatus) -> Unit = { _, _ -> },
    onToggleTask: (String, Boolean) -> Unit = { _, _ -> },
    onLongPress: () -> Unit = {}
) {
    val text = message.text
    when {
        text.startsWith(GroupCodecPrefixes.ANNOUNCEMENT) -> {
            val ann = remember(text) { GroupAnnouncement.decode(text, message) } ?: return
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clickable(onClick = onLongPress)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Text("ANNOUNCEMENT", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                    Text(ann.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (ann.body.isNotBlank()) {
                        Text(ann.body, style = MaterialTheme.typography.bodyMedium)
                    }
                    Text("By ${ann.authorName.ifBlank { "Admin" }}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        text.startsWith(GroupCodecPrefixes.EVENT) -> {
            val evt = remember(text) { GroupEvent.decode(text, message) } ?: return
            val dateStr = remember(evt.startAtMs) {
                SimpleDateFormat("EEE, MMM d • h:mm a", Locale.getDefault()).format(Date(evt.startAtMs))
            }
            val going = rsvpMap.values.count { it == RsvpStatus.GOING }
            val interested = rsvpMap.values.count { it == RsvpStatus.INTERESTED }
            val myRsvp = rsvpMap[currentUserId]
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clickable(onClick = onLongPress)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Event, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                        Text("GROUP EVENT", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                    }
                    Text(evt.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(dateStr, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    if (evt.location.isNotBlank()) Text("Location: ${evt.location}", style = MaterialTheme.typography.bodySmall)
                    if (evt.description.isNotBlank()) Text(evt.description, style = MaterialTheme.typography.bodySmall)
                    Text("$going Going • $interested Interested", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RsvpStatus.entries.forEach { st ->
                            FilterChip(
                                selected = myRsvp == st,
                                onClick = { onRsvp(evt.id, st) },
                                label = { Text(st.label, maxLines = 1) }
                            )
                        }
                    }
                }
            }
        }
        text.startsWith(GroupCodecPrefixes.TASK) -> {
            val task = remember(text) { GroupTaskItem.decode(text, message) } ?: return
            val done = taskCompletedOverride ?: task.completed
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clickable { onToggleTask(task.id, !done) }
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (done) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                        contentDescription = "Toggle task",
                        tint = if (done) Color(0xFF10B981) else MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SHARED TASK • ${task.priority.label.uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.bodyMedium,
                            textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None
                        )
                        if (task.assignedToName.isNotBlank()) {
                            Text("Assigned: ${task.assignedToName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        text.startsWith(GroupCodecPrefixes.NOTE) -> {
            val note = remember(text) { GroupNoteItem.decode(text, message) } ?: return
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.8f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clickable(onClick = onLongPress)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Description, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
                        Text("GROUP NOTE", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary)
                    }
                    Text(note.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(note.content, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupAiAssistantSheet(
    onDismiss: () -> Unit,
    onSummarizeAll: () -> Unit,
    onSummarizeUnread: () -> Unit,
    onExtractTasks: () -> Unit,
    onFindKeyInfo: () -> Unit,
    onSmartReplies: () -> Unit,
    onPolishDraft: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, shape = com.example.ui.theme.AppPopupShape.Sheet) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("AI Smart Group Tools", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(4.dp))
            AiToolRow(Icons.Filled.Summarize, "Summarize Conversation", "Overview, highlights & key decisions") {
                onDismiss(); onSummarizeAll()
            }
            AiToolRow(Icons.Filled.MarkUnreadChatAlt, "Summarize Unread Messages", "Quick catch-up of what you missed") {
                onDismiss(); onSummarizeUnread()
            }
            AiToolRow(Icons.Filled.AddTask, "Extract To-Do List", "Turn discussion into shared group tasks") {
                onDismiss(); onExtractTasks()
            }
            AiToolRow(Icons.Filled.FindInPage, "Find Key Info", "Dates, times, links, locations & deadlines") {
                onDismiss(); onFindKeyInfo()
            }
            AiToolRow(Icons.Filled.Forum, "Suggest Smart Replies", "Generate 3 quick reply chips above composer") {
                onDismiss(); onSmartReplies()
            }
            AiToolRow(Icons.Filled.AutoAwesome, "Polish My Draft", "Fix spelling, grammar & Banglish clarity") {
                onDismiss(); onPolishDraft()
            }
        }
    }
}

@Composable
private fun AiToolRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun GroupAiResultDialog(
    state: GroupAiUiResult,
    onAddTasksToGroup: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    if (state is GroupAiUiResult.Idle) return
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = com.example.ui.theme.AppPopupShape.Dialog,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = if (state is GroupAiUiResult.SpamResult) Icons.Filled.Security else Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = when (state) {
                        is GroupAiUiResult.Loading -> state.title
                        is GroupAiUiResult.TextResult -> state.title
                        is GroupAiUiResult.TasksResult -> state.title
                        is GroupAiUiResult.SpamResult -> "Security Scan: ${state.result.riskLevel}"
                        is GroupAiUiResult.Error -> state.title
                        GroupAiUiResult.Idle -> ""
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            when (state) {
                is GroupAiUiResult.Loading -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                    Text("Analyzing conversation with AI…")
                }
                is GroupAiUiResult.TextResult -> LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    item { Text(state.body, style = MaterialTheme.typography.bodyMedium) }
                }
                is GroupAiUiResult.TasksResult -> {
                    if (state.tasks.isEmpty()) {
                        Text("No clear action items found in recent messages.")
                    } else {
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 320.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(state.tasks) { item ->
                                Text("• $item", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                is GroupAiUiResult.SpamResult -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val color = when (state.result.riskLevel.uppercase()) {
                        "SUSPICIOUS" -> MaterialTheme.colorScheme.error
                        "CAUTION" -> Color(0xFFD97706)
                        else -> Color(0xFF10B981)
                    }
                    Text("Status: ${state.result.riskLevel}", color = color, fontWeight = FontWeight.Bold)
                    Text(state.result.reason, style = MaterialTheme.typography.bodyMedium)
                    Text("Advice: ${state.result.recommendation}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                is GroupAiUiResult.Error -> Text(state.message, color = MaterialTheme.colorScheme.error)
                GroupAiUiResult.Idle -> Unit
            }
        },
        confirmButton = {
            if (state is GroupAiUiResult.TasksResult && state.tasks.isNotEmpty()) {
                Button(onClick = { onAddTasksToGroup(state.tasks); onDismiss() }) {
                    Text("Add to Group Tasks")
                }
            } else {
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
        dismissButton = {
            if (state is GroupAiUiResult.TasksResult && state.tasks.isNotEmpty()) {
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadRepliesSheet(
    parentMessage: ChatMessage,
    replies: List<ChatMessage>,
    onSendReply: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var replyDraft by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, shape = com.example.ui.theme.AppPopupShape.Sheet) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Thread (${replies.size} replies)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(parentMessage.senderName, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Text(parentMessage.text.take(220), style = MaterialTheme.typography.bodySmall)
                }
            }
            HorizontalDivider()
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (replies.isEmpty()) {
                    item {
                        Text(
                            "No replies in this thread yet. Start the discussion!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(replies, key = { it.id }) { rep ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(rep.senderName, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Text(rep.text, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = replyDraft,
                    onValueChange = { replyDraft = it },
                    placeholder = { Text("Reply to thread…") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        val trimmed = replyDraft.trim()
                        if (trimmed.isNotBlank()) {
                            onSendReply(trimmed)
                            replyDraft = ""
                        }
                    },
                    enabled = replyDraft.isNotBlank()
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send thread reply", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
fun EditHistoryDialog(
    currentText: String,
    history: List<EditHistoryEntry>,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = com.example.ui.theme.AppPopupShape.Dialog,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.History, contentDescription = null)
                Text("Edit History", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Text("Current", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    Text(currentText, style = MaterialTheme.typography.bodyMedium)
                }
                items(history.reversed()) { entry ->
                    HorizontalDivider()
                    val t = if (entry.editedAtMs > 0L) {
                        SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(entry.editedAtMs))
                    } else "Previous version"
                    Text("Before ($t)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(entry.previousText, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun ReadByAndReactionsDialog(
    message: ChatMessage,
    memberNameLookup: (String) -> String,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = com.example.ui.theme.AppPopupShape.Dialog,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Visibility, contentDescription = null)
                Text("Message Info", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Text(
                        "Read By (${message.readByUids.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                items(message.readByUids) { uid ->
                    Text("• ${memberNameLookup(uid)}", style = MaterialTheme.typography.bodySmall)
                }
                if (message.reactions.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Reactions (${message.reactions.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    items(message.reactions.entries.toList()) { (uid, emoji) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(memberNameLookup(uid), style = MaterialTheme.typography.bodySmall)
                            Text(emoji, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun RichPollBuilderDialog(
    onDismiss: () -> Unit,
    onCreate: (RichPollConfig, List<String>) -> Unit
) {
    var question by remember { mutableStateOf("") }
    val options = remember { mutableStateListOf("", "") }
    var multiChoice by remember { mutableStateOf(false) }
    var anonymous by remember { mutableStateOf(false) }
    var allowChange by remember { mutableStateOf(true) }
    var showVoters by remember { mutableStateOf(true) }
    var expiryHours by remember { mutableIntStateOf(0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = com.example.ui.theme.AppPopupShape.Dialog,
        title = { Text("Create Smart Poll", fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = question,
                        onValueChange = { if (it.length <= 200) question = it },
                        label = { Text("Poll Question") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                items(options.size) { idx ->
                    OutlinedTextField(
                        value = options[idx],
                        onValueChange = { if (it.length <= 80) options[idx] = it },
                        label = { Text("Option ${idx + 1}") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (options.size < 6) {
                    item {
                        TextButton(onClick = { options.add("") }) { Text("+ Add Option") }
                    }
                }
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Anonymous Poll", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = anonymous, onCheckedChange = { anonymous = it; if (it) showVoters = false })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Allow Multiple Choice", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = multiChoice, onCheckedChange = { multiChoice = it })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Allow Vote Change", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = allowChange, onCheckedChange = { allowChange = it })
                    }
                    Text("Expires In:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0 to "Never", 1 to "1h", 24 to "24h", 168 to "7d").forEach { (h, label) ->
                            FilterChip(selected = expiryHours == h, onClick = { expiryHours = h }, label = { Text(label) })
                        }
                    }
                }
            }
        },
        confirmButton = {
            val cleanOpts = options.map { it.trim() }.filter { it.isNotBlank() }
            Button(
                enabled = question.isNotBlank() && cleanOpts.size >= 2,
                onClick = {
                    val exp = if (expiryHours > 0) System.currentTimeMillis() + expiryHours * 3_600_000L else 0L
                    onCreate(
                        RichPollConfig(
                            question = question.trim(),
                            multipleChoice = multiChoice,
                            anonymous = anonymous,
                            allowVoteChange = allowChange,
                            showVoters = !anonymous && showVoters,
                            expiresAtMs = exp
                        ),
                        cleanOpts
                    )
                }
            ) { Text("Post Poll") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun ScheduleMessageDialog(
    draftText: String,
    queued: List<ScheduledGroupMessage>,
    onSchedule: (String, Long) -> Unit,
    onCancelScheduled: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember(draftText) { mutableStateOf(draftText) }
    var delayMinutes by remember { mutableIntStateOf(5) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = com.example.ui.theme.AppPopupShape.Dialog,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Schedule, contentDescription = null)
                Text("Schedule Message", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { if (it.length <= 1500) text = it },
                        label = { Text("Message to send later") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Send after:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(1 to "1m", 5 to "5m", 30 to "30m", 60 to "1h", 720 to "12h").forEach { (m, label) ->
                            FilterChip(selected = delayMinutes == m, onClick = { delayMinutes = m }, label = { Text(label) })
                        }
                    }
                }
                if (queued.isNotEmpty()) {
                    item {
                        HorizontalDivider()
                        Text("Queued (${queued.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    items(queued, key = { it.id }) { item ->
                        val at = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(item.scheduledAtMs))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.text, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                Text(at, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { onCancelScheduled(item.id) }) { Text("Cancel") }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = text.isNotBlank(),
                onClick = {
                    onSchedule(text.trim(), System.currentTimeMillis() + delayMinutes * 60_000L)
                    onDismiss()
                }
            ) { Text("Schedule") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
