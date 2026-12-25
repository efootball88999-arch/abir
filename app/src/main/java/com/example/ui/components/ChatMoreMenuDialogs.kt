package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.settings.ChatListEntry
import com.example.ui.theme.AppPopupShape

@Composable
fun DisappearingMessagesDialog(
    currentHours: Int,
    onSelectHours: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val options = remember {
        listOf(
            0 to "Off",
            24 to "24 hours",
            168 to "7 days",
            720 to "30 days"
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = AppPopupShape.Dialog,
        title = {
            Text(
                text = "Disappearing messages",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "New messages in this chat will automatically disappear after the selected time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                options.forEach { (hours, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable {
                                onSelectHours(hours)
                                onDismiss()
                            }
                            .padding(horizontal = 4.dp)
                            .testTag("disappearing_opt_$hours"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = currentHours == hours,
                            onClick = {
                                onSelectHours(hours)
                                onDismiss()
                            }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("disappearing_cancel_btn")
            ) {
                Text("Close")
            }
        }
    )
}

@Composable
fun ReportChatDialog(
    targetName: String,
    canAlsoBlock: Boolean,
    onSubmit: (reason: String, details: String, alsoBlock: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val reasons = remember {
        listOf(
            "Spam",
            "Harassment or bullying",
            "Scam or fraud",
            "Inappropriate content",
            "Other"
        )
    }
    var selectedReason by remember { mutableStateOf(reasons.first()) }
    var details by remember { mutableStateOf("") }
    var alsoBlock by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = AppPopupShape.Dialog,
        title = {
            Text(
                text = "Report $targetName",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                reasons.forEach { reason ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { selectedReason = reason }
                            .testTag("report_reason_${reason.lowercase().replace(' ', '_')}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedReason == reason,
                            onClick = { selectedReason = reason }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = reason, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                OutlinedTextField(
                    value = details,
                    onValueChange = { if (it.length <= 500) details = it },
                    label = { Text("Additional details (optional)") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .testTag("report_details_input")
                )
                if (canAlsoBlock) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { alsoBlock = !alsoBlock }
                            .padding(top = 4.dp)
                            .testTag("report_also_block_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = alsoBlock,
                            onCheckedChange = { alsoBlock = it }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Also block $targetName",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("report_cancel_btn")
            ) {
                Text("Cancel")
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(selectedReason, details, alsoBlock) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("report_submit_btn")
            ) {
                Text("Report")
            }
        }
    )
}

@Composable
fun AddToListDialog(
    chatId: String,
    lists: List<ChatListEntry>,
    onToggleList: (String) -> Unit,
    onCreateList: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newListName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = AppPopupShape.Dialog,
        title = {
            Text(
                text = "Add to list",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                lists.forEach { entry ->
                    val checked = chatId in entry.chatIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { onToggleList(entry.id) }
                            .testTag("add_to_list_item_${entry.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { onToggleList(entry.id) }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = entry.name,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${entry.chatIds.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newListName,
                        onValueChange = { if (it.length <= 32) newListName = it },
                        label = { Text("New list") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("new_chat_list_input")
                    )
                    Button(
                        onClick = {
                            val trimmed = newListName.trim()
                            if (trimmed.isNotBlank()) {
                                onCreateList(trimmed)
                                newListName = ""
                            }
                        },
                        enabled = newListName.trim().isNotBlank(),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("create_chat_list_btn")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Create list")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("add_to_list_done_btn")
            ) {
                Text("Done")
            }
        }
    )
}
