package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ChatMessage
import com.example.model.SupportedReactions
import com.example.model.UserHandle

/**
 * Interactive reaction picker bar displayed inside the message action sheet.
 * Includes the 6 core reactions (Like, Love, Haha, Wow, Sad, Angry) plus an expandable extra row.
 */
@Composable
fun EmojiReactionBar(
    selectedEmoji: String,
    onSelectEmoji: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showExtras by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SupportedReactions.PRIMARY.forEach { emoji ->
                val isSelected = selectedEmoji == emoji
                Surface(
                    onClick = { onSelectEmoji(emoji) },
                    shape = CircleShape,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    border = if (isSelected) {
                        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                    } else {
                        null
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("reaction_pick_${SupportedReactions.keyFor(emoji)}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(text = emoji, fontSize = 23.sp)
                    }
                }
            }
            Surface(
                onClick = { showExtras = !showExtras },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("reaction_more_emojis_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "More reactions",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        AnimatedVisibility(visible = showExtras) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(SupportedReactions.EXTRA) { emoji ->
                    val isSelected = selectedEmoji == emoji
                    Surface(
                        onClick = { onSelectEmoji(emoji) },
                        shape = CircleShape,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(text = emoji, fontSize = 21.sp)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Multi-user reaction pill counters beneath a message bubble.
 * Tapping shows a breakdown dialog listing every user's reaction, and lets the current user remove theirs.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MessageReactionPills(
    message: ChatMessage,
    currentUserId: String,
    peerHandlesByUid: Map<String, UserHandle>,
    myDisplayName: String,
    onToggleMyReaction: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val counts = remember(message.reaction, message.reactions) { message.reactionCounts() }
    if (counts.isEmpty() || message.deleted) return

    val myEmoji = message.myReactionFor(currentUserId)
    var showDetails by remember { mutableStateOf(false) }

    FlowRow(
        modifier = modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        counts.forEach { (emoji, count) ->
            val isMine = myEmoji == emoji
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isMine) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surface
                },
                border = BorderStroke(
                    width = if (isMine) 1.dp else 0.5.dp,
                    color = if (isMine) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                shadowElevation = 1.dp,
                modifier = Modifier
                    .clickable { showDetails = true }
                    .testTag("reaction_pill_${message.id}_${SupportedReactions.keyFor(emoji)}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(text = emoji, fontSize = 13.sp)
                    if (count > 1) {
                        Text(
                            text = count.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isMine) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
            }
        }
    }

    if (showDetails) {
        val entries = message.effectiveReactions().entries.toList()
        AlertDialog(
            onDismissRequest = { showDetails = false },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            title = { Text("Reactions (${entries.size})", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    entries.forEach { (uid, emoji) ->
                        val label = when {
                            uid == currentUserId -> "$myDisplayName (You)"
                            uid == "_legacy" -> "Reaction"
                            else -> peerHandlesByUid[uid]?.displayName?.ifBlank { "@${peerHandlesByUid[uid]?.handle}" }
                                ?: "Member"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = uid == currentUserId) {
                                    onToggleMyReaction(emoji)
                                    showDetails = false
                                }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (uid == currentUserId) FontWeight.Bold else FontWeight.Normal
                                )
                                if (uid == currentUserId) {
                                    Text(
                                        text = "Tap to remove",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Text(text = emoji, fontSize = 22.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDetails = false }) {
                    Text("Close")
                }
            }
        )
    }
}
