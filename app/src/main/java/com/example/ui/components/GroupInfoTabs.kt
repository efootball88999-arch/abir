package com.example.ui.components

import android.content.Intent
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.group.FoldedGroupState
import com.example.group.GroupBubblePreset
import com.example.group.GroupMetaState
import com.example.group.GroupNotifMode
import com.example.group.GroupRole
import com.example.group.GroupStores
import com.example.group.RsvpStatus
import com.example.group.TaskPriority
import com.example.media.MediaAttachmentHelper
import com.example.model.Chat
import com.example.model.ChatMessage
import com.example.model.Contact
import com.example.viewmodel.ChatViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Organized 4-tab Group Info, Members/Admin, Announcements/Events/Tasks/Stats,
 * and Privacy/Notifications/Personalization hub shown inside ProfileChatInfoScreen
 * for existing Group Chats.
 */
@Composable
fun GroupInfoHubSection(
    chat: Chat,
    currentUserId: String,
    messages: List<ChatMessage>,
    contacts: List<Contact>,
    folded: FoldedGroupState,
    chatViewModel: ChatViewModel,
    onOpenMediaGallery: () -> Unit,
    onOpenCustomizeChat: () -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val storeRev by GroupStores.revision.collectAsStateWithLifecycle()
    val localPrefs = remember(chat.id, storeRev) { GroupStores.getPrefs(context, chat.id) }
    val meta = folded.meta
    val myRole = meta.roleOf(currentUserId, chat)
    val isOwner = myRole == GroupRole.OWNER
    val isAdmin = meta.isAdminOrOwner(currentUserId, chat)
    val isStaff = meta.isStaff(currentUserId, chat)

    var tabIndex by remember { mutableIntStateOf(0) }
    var showEditGroupDialog by remember { mutableStateOf(false) }
    var showAnnouncementDialog by remember { mutableStateOf(false) }
    var showEventDialog by remember { mutableStateOf(false) }
    var showTaskDialog by remember { mutableStateOf(false) }
    var showNoteDialog by remember { mutableStateOf(false) }
    var memberSearch by remember { mutableStateOf("") }
    var selectedMemberForActions by remember { mutableStateOf<String?>(null) }

    val nameForUid: (String) -> String = remember(contacts, messages, currentUserId) {
        { uid ->
            when {
                uid == currentUserId -> "You"
                else -> contacts.firstOrNull { it.contactUid == uid }?.displayName
                    ?: messages.firstOrNull { it.senderId == uid && it.senderName.isNotBlank() }?.senderName
                    ?: "Member ${uid.take(4)}"
            }
        }
    }

    val cacheBytes = remember(storeRev) { GroupStores.calculateCacheSizeBytes(context) }

    Column(modifier = Modifier.fillMaxWidth()) {
        TabRow(selectedTabIndex = tabIndex) {
            listOf("Overview", "Members", "Activity", "Settings").forEachIndexed { idx, label ->
                Tab(selected = tabIndex == idx, onClick = { tabIndex = idx }, text = { Text(label, maxLines = 1) })
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (tabIndex) {
            0 -> {
                // OVERVIEW
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("About Group", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                if (isAdmin) {
                                    TextButton(onClick = { showEditGroupDialog = true }) {
                                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Edit")
                                    }
                                }
                            }
                            Text(
                                text = meta.description.ifBlank { "No group description set yet." },
                                style = MaterialTheme.typography.bodyMedium
                            )
                            val created = chat.createdAt?.toDate()?.let {
                                SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(it)
                            } ?: "Recently"
                            Text(
                                text = "Created $created • ${chat.memberUids.size}/${meta.maxMembers} members • Your Role: ${myRole.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Group Rules
                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Text("Group Rules", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                text = meta.rules.ifBlank { "Be respectful, stay on topic, and avoid spam." },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    // Quick Metrics
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniStatCard("Messages", folded.stats.totalMessages.toString(), Modifier.weight(1f))
                        MiniStatCard("Media", folded.stats.mediaCount.toString(), Modifier.weight(1f))
                        MiniStatCard("Pinned", folded.pinnedMessageIds.size.toString(), Modifier.weight(1f))
                    }

                    // Pinned Messages Preview
                    if (folded.pinnedMessageIds.isNotEmpty()) {
                        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Filled.PushPin, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                    Text("Pinned Messages (${folded.pinnedMessageIds.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                }
                                folded.pinnedMessageIds.take(4).forEach { pid ->
                                    val msg = messages.firstOrNull { it.id == pid }
                                    if (msg != null) {
                                        Text("• ${msg.senderName}: ${msg.text.take(90)}", style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }

                    // Gallery & Storage Actions
                    OutlinedButton(onClick = onOpenMediaGallery, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Full Media, Docs & Audio Gallery")
                    }
                    OutlinedButton(onClick = onOpenCustomizeChat, modifier = Modifier.fillMaxWidth()) {
                        Text("Customize Wallpaper & Theme")
                    }
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Local Media Cache", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(MediaAttachmentHelper.formatFileSize(cacheBytes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = {
                                val freed = GroupStores.clearMediaCache(context)
                                onNotify("Cleared ${MediaAttachmentHelper.formatFileSize(freed)} cache")
                            }) {
                                Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Clear")
                            }
                        }
                    }
                }
            }

            1 -> {
                // MEMBERS & ADMIN ROLES
                val query = memberSearch.trim().lowercase()
                val sortedMembers = chat.memberUids
                    .filter { uid -> query.isBlank() || nameForUid(uid).lowercase().contains(query) }
                    .sortedBy { meta.roleOf(it, chat).ordinal }
                val activeRecently = folded.lastSentAtByUid.count { System.currentTimeMillis() - it.value < 3_600_000L }

                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "${chat.memberUids.size} Members • $activeRecently active in last hour",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = memberSearch,
                        onValueChange = { memberSearch = it },
                        placeholder = { Text("Search members…") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    sortedMembers.forEach { uid ->
                        val role = meta.roleOf(uid, chat)
                        val name = nameForUid(uid)
                        val isBanned = uid in meta.bannedUids
                        val isMuted = uid in localPrefs.mutedMemberUids
                        val isRestricted = meta.isRestrictedNow(uid)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { if (uid != currentUserId) selectedMemberForActions = uid }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(name.take(1).uppercase(), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val status = buildList {
                                        add(role.label)
                                        if (isBanned) add("Banned")
                                        if (isRestricted) add("Restricted")
                                        if (isMuted) add("Muted locally")
                                    }.joinToString(" • ")
                                    Text(status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (role in listOf(GroupRole.OWNER, GroupRole.ADMIN, GroupRole.MODERATOR)) {
                                    Icon(Icons.Filled.AdminPanelSettings, contentDescription = role.label, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    if (meta.bannedUids.isNotEmpty() && isAdmin) {
                        HorizontalDivider()
                        Text("Banned Users (${meta.bannedUids.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                        meta.bannedUids.forEach { buid ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(nameForUid(buid), style = MaterialTheme.typography.bodySmall)
                                TextButton(onClick = {
                                    chatViewModel.updateGroupMeta(meta.copy(bannedUids = meta.bannedUids - buid), "Unbanned member", nameForUid(buid))
                                }) { Text("Unban") }
                            }
                        }
                    }
                }
            }

            2 -> {
                // ACTIVITY: ANNOUNCEMENTS, EVENTS, TASKS, NOTES, ANALYTICS, AUDIT LOG
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isStaff) {
                            FilterChip(selected = false, onClick = { showAnnouncementDialog = true }, label = { Text("+ Announcement") })
                        }
                        FilterChip(selected = false, onClick = { showEventDialog = true }, label = { Text("+ Event") })
                        FilterChip(selected = false, onClick = { showTaskDialog = true }, label = { Text("+ Task") })
                        FilterChip(selected = false, onClick = { showNoteDialog = true }, label = { Text("+ Note") })
                    }

                    // Announcements
                    SectionTitle(Icons.Filled.Campaign, "Announcements (${folded.announcements.size})")
                    if (folded.announcements.isEmpty()) {
                        EmptySmallText("No announcements posted yet.")
                    } else {
                        folded.announcements.take(5).forEach { ann ->
                            Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(ann.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                    Text(ann.body, style = MaterialTheme.typography.bodySmall)
                                    Text("By ${ann.authorName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    // Events + RSVP
                    SectionTitle(Icons.Filled.Event, "Upcoming Events (${folded.events.size})")
                    if (folded.events.isEmpty()) {
                        EmptySmallText("No scheduled events yet.")
                    } else {
                        folded.events.forEach { evt ->
                            val dateStr = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(evt.startAtMs))
                            val diffH = ((evt.startAtMs - System.currentTimeMillis()) / 3_600_000L).coerceAtLeast(0L)
                            val myRsvp = evt.rsvps[currentUserId]
                            Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(evt.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                    Text("$dateStr • ${if (diffH > 0) "In ${diffH}h" else "Soon"}", style = MaterialTheme.typography.labelSmall)
                                    if (evt.location.isNotBlank()) Text("Location: ${evt.location}", style = MaterialTheme.typography.bodySmall)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        RsvpStatus.entries.forEach { st ->
                                            FilterChip(selected = myRsvp == st, onClick = { chatViewModel.rsvpToEvent(evt.id, st) }, label = { Text(st.label) })
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Shared To-Do Tasks
                    val doneTasks = folded.tasks.count { it.completed }
                    SectionTitle(Icons.Filled.CheckCircle, "Shared To-Do ($doneTasks/${folded.tasks.size})")
                    if (folded.tasks.isNotEmpty()) {
                        LinearProgressIndicator(
                            progress = { doneTasks.toFloat() / folded.tasks.size.toFloat() },
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))
                        )
                    }
                    if (folded.tasks.isEmpty()) {
                        EmptySmallText("Add a task or extract tasks with AI.")
                    } else {
                        folded.tasks.forEach { task ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { chatViewModel.toggleTaskCompleted(task.id, !task.completed) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    if (task.completed) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                    contentDescription = "Toggle task",
                                    tint = if (task.completed) Color(0xFF10B981) else MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(task.title, style = MaterialTheme.typography.bodySmall, textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None)
                                    if (task.assignedToName.isNotBlank()) {
                                        Text("Assigned: ${task.assignedToName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }

                    // Notes
                    SectionTitle(Icons.Filled.Description, "Shared Notes (${folded.notes.size})")
                    if (folded.notes.isEmpty()) {
                        EmptySmallText("No shared group notes yet.")
                    } else {
                        folded.notes.take(5).forEach { note ->
                            Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(note.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                    Text(note.content, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }

                    // Group Activity Stats
                    HorizontalDivider()
                    Text("Activity Analytics", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniStatCard("Today", folded.stats.messagesToday.toString(), Modifier.weight(1f))
                        MiniStatCard("7 Days", folded.stats.messagesLast7Days.toString(), Modifier.weight(1f))
                        MiniStatCard("Polls", folded.stats.pollCount.toString(), Modifier.weight(1f))
                    }
                    if (folded.stats.topMembers.isNotEmpty()) {
                        val maxCount = folded.stats.topMembers.maxOf { it.second }.coerceAtLeast(1)
                        Text("Most Active Members", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        folded.stats.topMembers.forEach { (name, count) ->
                            Column {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(name, style = MaterialTheme.typography.bodySmall)
                                    Text("$count msgs", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                LinearProgressIndicator(
                                    progress = { count.toFloat() / maxCount.toFloat() },
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp))
                                )
                            }
                        }
                    }

                    // Admin Audit Log
                    if (folded.auditLogs.isNotEmpty() && isStaff) {
                        HorizontalDivider()
                        Text("Admin Action Log", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        folded.auditLogs.take(10).forEach { entry ->
                            val t = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(entry.timestampMs))
                            Text("• ${entry.actorName}: ${entry.action} ${entry.targetName} ($t)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            3 -> {
                // SETTINGS: ADMIN CONTROLS, INVITE, PRIVACY, NOTIFICATIONS, PERSONALIZATION, DATA SAVER
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (isAdmin) {
                        SectionTitle(Icons.Filled.AdminPanelSettings, "Admin Controls")
                        ToggleRow("Admin-Only Messaging", meta.adminOnlyMessaging) {
                            chatViewModel.updateGroupMeta(meta.copy(adminOnlyMessaging = it), if (it) "Enabled admin-only chat" else "Disabled admin-only chat")
                        }
                        ToggleRow("Require Approval for New Members", meta.requireMemberApproval) {
                            chatViewModel.updateGroupMeta(meta.copy(requireMemberApproval = it), "Updated member approval")
                        }
                        Text("Slow Mode", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0 to "Off", 10 to "10s", 30 to "30s", 60 to "1m", 300 to "5m").forEach { (sec, label) ->
                                FilterChip(
                                    selected = meta.slowModeSeconds == sec,
                                    onClick = { chatViewModel.updateGroupMeta(meta.copy(slowModeSeconds = sec), "Set slow mode $label") },
                                    label = { Text(label) }
                                )
                            }
                        }

                        // Invite Link Control
                        SectionTitle(Icons.Filled.Link, "Group Invite Link")
                        val activeCode = meta.inviteCode.takeIf { it.isNotBlank() && !meta.inviteRevoked }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                val code = UUID.randomUUID().toString().take(8).uppercase()
                                chatViewModel.updateGroupMeta(
                                    meta.copy(inviteCode = code, inviteRevoked = false, inviteExpiresAtMs = System.currentTimeMillis() + 7L * 86_400_000L),
                                    "Generated invite link"
                                )
                                onNotify("Invite code: pipvoice://join/$code")
                            }) { Text(if (activeCode == null) "Generate Link" else "Reset Link") }
                            if (activeCode != null) {
                                OutlinedButton(onClick = {
                                    clipboard.setText(AnnotatedString("pipvoice://join/$activeCode"))
                                    onNotify("Copied invite link")
                                }) { Text("Copy") }
                                OutlinedButton(onClick = {
                                    chatViewModel.updateGroupMeta(meta.copy(inviteRevoked = true), "Revoked invite link")
                                }) { Text("Revoke") }
                            }
                        }
                        if (activeCode != null) {
                            Text("Active: pipvoice://join/$activeCode (Expires in 7 days)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        HorizontalDivider()
                    }

                    // Privacy & Security
                    SectionTitle(Icons.Filled.Security, "Privacy & Security")
                    Text("Disappearing Messages", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0 to "Off", 1 to "1h", 24 to "24h", 168 to "7d").forEach { (h, label) ->
                            FilterChip(selected = chat.disappearingHours == h, onClick = { chatViewModel.updateDisappearingHours(h) }, label = { Text(label) })
                        }
                    }
                    if (isAdmin) {
                        ToggleRow("Restrict Forwarding", meta.disableForwarding) {
                            chatViewModel.updateGroupMeta(meta.copy(disableForwarding = it), "Updated forwarding policy")
                        }
                        ToggleRow("Restrict Message Copy", meta.disableCopy) {
                            chatViewModel.updateGroupMeta(meta.copy(disableCopy = it), "Updated copy policy")
                        }
                        ToggleRow("Sensitive Media Protection", meta.sensitiveMediaGuard) {
                            chatViewModel.updateGroupMeta(meta.copy(sensitiveMediaGuard = it), "Updated media guard")
                        }
                    }
                    Text(
                        "Note: Standard Group Chats are protected by Firebase rules and role checks. For end-to-end encrypted messaging, use Hidden Secret Chat.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    HorizontalDivider()
                    // Smart Notifications
                    SectionTitle(Icons.Filled.Notifications, "Smart Group Notifications")
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GroupNotifMode.entries.forEach { mode ->
                            FilterChip(
                                selected = localPrefs.notifMode == mode,
                                onClick = { GroupStores.updatePrefs(context, chat.id) { it.copy(notifMode = mode) } },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                    Text("Mute Duration", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0L to "Unmuted", 3_600_000L to "1h", 28_800_000L to "8h", 86_400_000L to "24h", 315_360_000_000L to "Always").forEach { (dur, label) ->
                            val active = if (dur == 0L) localPrefs.muteUntilMs <= System.currentTimeMillis() else localPrefs.muteUntilMs > System.currentTimeMillis()
                            FilterChip(
                                selected = if (dur == 0L) localPrefs.muteUntilMs == 0L else false,
                                onClick = {
                                    GroupStores.updatePrefs(context, chat.id) {
                                        it.copy(muteUntilMs = if (dur == 0L) 0L else System.currentTimeMillis() + dur)
                                    }
                                    onNotify(if (dur == 0L) "Group unmuted" else "Muted for $label")
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                    ToggleRow("Hide Notification Previews", localPrefs.hideNotificationPreview) {
                        GroupStores.updatePrefs(context, chat.id) { p -> p.copy(hideNotificationPreview = it) }
                    }

                    HorizontalDivider()
                    // Personalization
                    Text("Bubble Style & Text Size", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GroupBubblePreset.entries.forEach { preset ->
                            FilterChip(
                                selected = localPrefs.bubblePreset == preset,
                                onClick = { GroupStores.updatePrefs(context, chat.id) { it.copy(bubblePreset = preset) } },
                                label = { Text(preset.label) }
                            )
                        }
                    }
                    var fontScale by remember(localPrefs.fontScale) { mutableFloatStateOf(localPrefs.fontScale) }
                    Text("Message Font Scale: ${String.format(Locale.US, "%.2fx", fontScale)}", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = fontScale,
                        onValueChange = { fontScale = it },
                        valueRange = 0.85f..1.35f,
                        onValueChangeFinished = {
                            GroupStores.updatePrefs(context, chat.id) { it.copy(fontScale = fontScale) }
                        }
                    )

                    HorizontalDivider()
                    // Data Saver & Performance
                    Text("Data Saver & Auto-Download", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    ToggleRow("Low Network / Data Saver Mode", localPrefs.dataSaverEnabled) {
                        GroupStores.updatePrefs(context, chat.id) { p -> p.copy(dataSaverEnabled = it) }
                    }
                    ToggleRow("Auto-Download Photos", localPrefs.autoDownloadPhotos) {
                        GroupStores.updatePrefs(context, chat.id) { p -> p.copy(autoDownloadPhotos = it) }
                    }
                    ToggleRow("Auto-Download Videos", localPrefs.autoDownloadVideos) {
                        GroupStores.updatePrefs(context, chat.id) { p -> p.copy(autoDownloadVideos = it) }
                    }
                }
            }
        }
    }

    // Dialogs
    if (showEditGroupDialog) {
        var gName by remember { mutableStateOf(chat.title) }
        var gDesc by remember { mutableStateOf(meta.description) }
        var gRules by remember { mutableStateOf(meta.rules) }
        AlertDialog(
            onDismissRequest = { showEditGroupDialog = false },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            title = { Text("Edit Group Info", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isOwner) {
                        OutlinedTextField(value = gName, onValueChange = { if (it.length <= 60) gName = it }, label = { Text("Group Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    OutlinedTextField(value = gDesc, onValueChange = { if (it.length <= 260) gDesc = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = gRules, onValueChange = { if (it.length <= 360) gRules = it }, label = { Text("Group Rules") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (isOwner && gName.trim() != chat.title && gName.isNotBlank()) {
                        chatViewModel.updateGroupTitleAndMembers(newTitle = gName.trim(), auditAction = "Renamed group to", targetName = gName.trim())
                    }
                    chatViewModel.updateGroupMeta(meta.copy(description = gDesc.trim(), rules = gRules.trim()), "Updated group info")
                    showEditGroupDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showEditGroupDialog = false }) { Text("Cancel") } }
        )
    }

    if (showAnnouncementDialog) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAnnouncementDialog = false },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            title = { Text("Post Announcement", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Announcement Message") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(enabled = title.isNotBlank(), onClick = {
                    chatViewModel.postAnnouncement(title, body, pinned = true)
                    showAnnouncementDialog = false
                }) { Text("Post") }
            },
            dismissButton = { TextButton(onClick = { showAnnouncementDialog = false }) { Text("Cancel") } }
        )
    }

    if (showEventDialog) {
        var title by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var loc by remember { mutableStateOf("") }
        var inHours by remember { mutableIntStateOf(24) }
        AlertDialog(
            onDismissRequest = { showEventDialog = false },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            title = { Text("Create Group Event", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Event Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = loc, onValueChange = { loc = it }, label = { Text("Location / Link") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(2 to "In 2h", 24 to "Tomorrow", 72 to "3 days", 168 to "1 week").forEach { (h, l) ->
                            FilterChip(selected = inHours == h, onClick = { inHours = h }, label = { Text(l) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(enabled = title.isNotBlank(), onClick = {
                    chatViewModel.postEvent(title, desc, loc, System.currentTimeMillis() + inHours * 3_600_000L)
                    showEventDialog = false
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showEventDialog = false }) { Text("Cancel") } }
        )
    }

    if (showTaskDialog) {
        var title by remember { mutableStateOf("") }
        var priority by remember { mutableStateOf(TaskPriority.NORMAL) }
        AlertDialog(
            onDismissRequest = { showTaskDialog = false },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            title = { Text("Add Shared Task", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Task description") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TaskPriority.entries.forEach { p ->
                            FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(p.label) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(enabled = title.isNotBlank(), onClick = {
                    chatViewModel.postTask(title = title, priority = priority)
                    showTaskDialog = false
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showTaskDialog = false }) { Text("Cancel") } }
        )
    }

    if (showNoteDialog) {
        var title by remember { mutableStateOf("") }
        var content by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            title = { Text("New Shared Note", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Note content") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(enabled = title.isNotBlank(), onClick = {
                    chatViewModel.postNote(title, content)
                    showNoteDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showNoteDialog = false }) { Text("Cancel") } }
        )
    }

    selectedMemberForActions?.let { targetUid ->
        val targetName = nameForUid(targetUid)
        val targetRole = meta.roleOf(targetUid, chat)
        val isMutedLocal = targetUid in localPrefs.mutedMemberUids
        AlertDialog(
            onDismissRequest = { selectedMemberForActions = null },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            title = { Text("$targetName (${targetRole.label})", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        GroupStores.updatePrefs(context, chat.id) { p ->
                            val next = if (isMutedLocal) p.mutedMemberUids - targetUid else p.mutedMemberUids + targetUid
                            p.copy(mutedMemberUids = next)
                        }
                        selectedMemberForActions = null
                    }) { Text(if (isMutedLocal) "Unmute Member Notifications" else "Mute Member Notifications") }

                    if (isAdmin && targetRole != GroupRole.OWNER) {
                        val isTargetAdmin = targetUid in meta.adminUids
                        val isTargetMod = targetUid in meta.moderatorUids
                        TextButton(onClick = {
                            val nextAdmins = if (isTargetAdmin) meta.adminUids - targetUid else meta.adminUids + targetUid
                            chatViewModel.updateGroupMeta(meta.copy(adminUids = nextAdmins, moderatorUids = meta.moderatorUids - targetUid), if (isTargetAdmin) "Demoted admin" else "Promoted admin", targetName)
                            selectedMemberForActions = null
                        }) { Text(if (isTargetAdmin) "Demote from Admin" else "Promote to Admin") }

                        TextButton(onClick = {
                            val nextMods = if (isTargetMod) meta.moderatorUids - targetUid else meta.moderatorUids + targetUid
                            chatViewModel.updateGroupMeta(meta.copy(moderatorUids = nextMods, adminUids = meta.adminUids - targetUid), if (isTargetMod) "Removed moderator" else "Made moderator", targetName)
                            selectedMemberForActions = null
                        }) { Text(if (isTargetMod) "Remove Moderator" else "Make Moderator") }

                        TextButton(onClick = {
                            val map = meta.restrictedUntilMs.toMutableMap()
                            map[targetUid] = System.currentTimeMillis() + 3_600_000L
                            chatViewModel.updateGroupMeta(meta.copy(restrictedUntilMs = map), "Restricted 1h", targetName)
                            selectedMemberForActions = null
                        }) { Text("Restrict Sending (1 hour)") }

                        TextButton(onClick = {
                            chatViewModel.updateGroupMeta(meta.copy(bannedUids = meta.bannedUids + targetUid), "Banned member", targetName)
                            selectedMemberForActions = null
                        }) { Text("Ban Member", color = MaterialTheme.colorScheme.error) }
                    }

                    if (isOwner && targetUid != currentUserId) {
                        TextButton(onClick = {
                            chatViewModel.updateGroupMeta(meta.copy(transferredOwnerUid = targetUid, adminUids = meta.adminUids + currentUserId), "Transferred ownership to", targetName)
                            selectedMemberForActions = null
                        }) { Text("Transfer Ownership") }

                        TextButton(onClick = {
                            val nextMembers = chat.memberUids.filterNot { it == targetUid }
                            chatViewModel.updateGroupTitleAndMembers(newMemberUids = nextMembers, auditAction = "Removed member", targetName = targetName)
                            selectedMemberForActions = null
                        }) { Text("Remove from Group", color = MaterialTheme.colorScheme.error) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectedMemberForActions = null }) { Text("Close") } }
        )
    }
}

@Composable
private fun MiniStatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), modifier = modifier) {
        Column(modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SectionTitle(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun EmptySmallText(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
