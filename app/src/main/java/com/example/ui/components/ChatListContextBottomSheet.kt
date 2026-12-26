package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.BubbleChart
import androidx.compose.material.icons.outlined.CommentsDisabled
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Long-press context action sheet for chat list items matching the requested menu layout:
 * Pin, Archive, Mute, Create group chat with <Name>, Open chat head, Mark as unread,
 * Restrict, Block, Delete.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatListContextBottomSheet(
    chatTitle: String,
    isDirectChat: Boolean,
    isSelfChat: Boolean,
    isPinned: Boolean,
    isArchived: Boolean,
    isMuted: Boolean,
    isMarkedUnread: Boolean,
    isRestricted: Boolean,
    isBlocked: Boolean,
    onDismiss: () -> Unit,
    onPin: () -> Unit,
    onArchive: () -> Unit,
    onMute: () -> Unit,
    onCreateGroupWithPeer: () -> Unit,
    onOpenChatHead: () -> Unit,
    onToggleUnread: () -> Unit,
    onRestrict: () -> Unit,
    onBlock: () -> Unit,
    onDelete: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val deleteRed = Color(0xFFD93025)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 8.dp)
                    .width(42.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp)
        ) {
            ChatContextRow(
                icon = Icons.Outlined.PushPin,
                label = if (isPinned) "Unpin" else "Pin",
                testTag = "chat_ctx_pin",
                onClick = {
                    onPin()
                    onDismiss()
                }
            )
            ChatContextRow(
                icon = Icons.Outlined.Inventory2,
                label = if (isArchived) "Unarchive" else "Archive",
                testTag = "chat_ctx_archive",
                onClick = {
                    onArchive()
                    onDismiss()
                }
            )
            ChatContextRow(
                icon = if (isMuted) Icons.Outlined.NotificationsOff else Icons.Outlined.NotificationsNone,
                label = if (isMuted) "Unmute" else "Mute",
                testTag = "chat_ctx_mute",
                onClick = {
                    onMute()
                    onDismiss()
                }
            )
            if (isDirectChat) {
                ChatContextRow(
                    icon = Icons.Outlined.GroupAdd,
                    label = "Create group chat with $chatTitle",
                    testTag = "chat_ctx_create_group",
                    onClick = {
                        onCreateGroupWithPeer()
                        onDismiss()
                    }
                )
            }
            ChatContextRow(
                icon = Icons.Outlined.BubbleChart,
                label = "Open chat head",
                testTag = "chat_ctx_chat_head",
                onClick = {
                    onOpenChatHead()
                    onDismiss()
                }
            )
            ChatContextRow(
                icon = if (isMarkedUnread) Icons.Outlined.MarkEmailRead else Icons.Outlined.MarkEmailUnread,
                label = if (isMarkedUnread) "Mark as read" else "Mark as unread",
                testTag = "chat_ctx_mark_unread",
                onClick = {
                    onToggleUnread()
                    onDismiss()
                }
            )
            if (isDirectChat) {
                ChatContextRow(
                    icon = Icons.Outlined.CommentsDisabled,
                    label = if (isRestricted) "Unrestrict" else "Restrict",
                    testTag = "chat_ctx_restrict",
                    onClick = {
                        onRestrict()
                        onDismiss()
                    }
                )
                ChatContextRow(
                    icon = Icons.Outlined.Block,
                    label = if (isBlocked) "Unblock" else "Block",
                    testTag = "chat_ctx_block",
                    onClick = {
                        onBlock()
                        onDismiss()
                    }
                )
            }
            if (!isSelfChat) {
                ChatContextRow(
                    icon = Icons.Outlined.Delete,
                    label = "Delete",
                    tint = deleteRed,
                    testTag = "chat_ctx_delete",
                    onClick = {
                        onDelete()
                        onDismiss()
                    }
                )
            }
        }
    }
}

@Composable
private fun ChatContextRow(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(22.dp))
        Text(
            text = label,
            color = tint,
            fontSize = 16.sp,
            fontWeight = FontWeight.Normal,
            style = MaterialTheme.typography.bodyLarge
        )
    }
}
