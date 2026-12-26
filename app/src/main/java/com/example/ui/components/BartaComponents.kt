package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.media.MediaAttachmentHelper
import com.example.model.ChatKind
import com.example.model.Contact
import com.example.ui.theme.LocalBartaColors
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

fun parseColorSafe(hex: String, fallback: Color = Color(0xFF00A884)): Color {
    return try {
        val cleaned = hex.trim().removePrefix("#")
        val value = cleaned.toLong(16)
        when (cleaned.length) {
            6 -> Color(0xFF000000 or value)
            8 -> Color(value)
            else -> fallback
        }
    } catch (_: Exception) {
        fallback
    }
}

fun formatTimestampClock(timestamp: Timestamp?): String {
    if (timestamp == null) return ""
    val date = timestamp.toDate()
    val cal = Calendar.getInstance().apply { time = date }
    val today = Calendar.getInstance()
    return if (
        cal.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
        cal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
    ) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(date)
    } else {
        SimpleDateFormat("d MMM", Locale.getDefault()).format(date)
    }
}

fun formatMessageTimeOnly(timestamp: Timestamp?): String {
    val date = (timestamp ?: Timestamp.now()).toDate()
    return SimpleDateFormat("h:mm a", Locale.getDefault()).format(date)
}

fun formatMessageFullDateTime(timestamp: Timestamp?): String {
    val date = (timestamp ?: Timestamp.now()).toDate()
    val cal = Calendar.getInstance().apply { time = date }
    val today = Calendar.getInstance()
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val timeStr = SimpleDateFormat("h:mm a", Locale.getDefault()).format(date)
    return when {
        cal.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) ->
            "Today • $timeStr"
        cal.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR) ->
            "Yesterday • $timeStr"
        else ->
            SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault()).format(date)
    }
}

@Composable
fun BartaAvatar(
    name: String,
    colorHex: String,
    size: Dp = 48.dp,
    chatKind: ChatKind? = null,
    hasStatusRing: Boolean = false,
    isViewedStatus: Boolean = false,
    photoBase64: String = "",
    isOnline: Boolean = false
) {
    val colors = LocalBartaColors.current
    val bgColor = parseColorSafe(colorHex, MaterialTheme.colorScheme.primary)
    val initial = name.trim().firstOrNull()?.uppercase() ?: "A"
    val cachedAvatar = remember(photoBase64, chatKind) {
        if (photoBase64.isNotBlank() && chatKind != ChatKind.SELF && chatKind != ChatKind.GROUP) {
            MediaAttachmentHelper.getCachedBase64Bitmap(photoBase64)
        } else {
            null
        }
    }
    val photoBitmap by androidx.compose.runtime.produceState(
        initialValue = cachedAvatar,
        key1 = photoBase64,
        key2 = chatKind
    ) {
        if (cachedAvatar != null) {
            value = cachedAvatar
        } else if (photoBase64.isNotBlank() && chatKind != ChatKind.SELF && chatKind != ChatKind.GROUP) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                MediaAttachmentHelper.decodeBase64Bitmap(photoBase64, maxDim = 256)
            }
        } else {
            value = null
        }
    }

    val ringColor = when {
        !hasStatusRing -> Color.Transparent
        isViewedStatus -> colors.mutedText.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.primary
    }

    Box(modifier = Modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (hasStatusRing) {
                        Modifier
                            .border(2.5.dp, ringColor, CircleShape)
                            .padding(3.dp)
                    } else {
                        Modifier
                    }
                )
                .clip(CircleShape)
                .background(bgColor),
            contentAlignment = Alignment.Center
        ) {
            val avatarBmp = photoBitmap
            when {
                chatKind == ChatKind.SELF -> Icon(
                    imageVector = Icons.Filled.Bookmark,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.48f)
                )
                chatKind == ChatKind.GROUP -> Icon(
                    imageVector = Icons.Filled.Group,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.52f)
                )
                avatarBmp != null -> Image(
                    bitmap = avatarBmp.asImageBitmap(),
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                else -> Text(
                    text = initial,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        if (isOnline && chatKind != ChatKind.SELF && chatKind != ChatKind.GROUP) {
            val dotSize = (size * 0.30f).coerceIn(12.dp, 20.dp)
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .align(Alignment.BottomEnd)
                    .background(
                        color = if (colors.isDark) Color(0xFF141826) else Color.White,
                        shape = CircleShape
                    )
                    .border(
                        width = 0.5.dp,
                        color = Color.Black.copy(alpha = if (colors.isDark) 0.25f else 0.08f),
                        shape = CircleShape
                    )
                    .padding(2.5.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF22C55E))
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewChatBottomSheet(
    myHandle: String,
    isBusy: Boolean,
    contacts: List<Contact>,
    onDismiss: () -> Unit,
    onStartChatByHandle: (String) -> Unit,
    onSelectContact: (Contact) -> Unit,
    onCopiedHandle: () -> Unit
) {
    var handleInput by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = com.example.ui.theme.AppPopupShape.Sheet
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.new_chat_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            // Shareable Handle Card
            Surface(
                shape = RectangleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.your_handle_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "@$myHandle",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(myHandle))
                            onCopiedHandle()
                        },
                        modifier = Modifier.testTag("copy_my_handle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = stringResource(R.string.copy_handle_cd),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            OutlinedTextField(
                value = handleInput,
                onValueChange = { handleInput = it },
                label = { Text(stringResource(R.string.enter_handle_label)) },
                placeholder = { Text(stringResource(R.string.enter_handle_placeholder)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("new_chat_handle_input")
            )

            Button(
                onClick = { onStartChatByHandle(handleInput) },
                enabled = handleInput.trim().length >= 3 && !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("start_chat_by_handle_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(stringResource(R.string.find_and_chat_button))
                }
            }

            if (contacts.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.contacts_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(contacts, key = { it.id }) { contact ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable { onSelectContact(contact) }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BartaAvatar(
                                name = contact.displayName,
                                colorHex = contact.avatarColorHex,
                                size = 42.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = contact.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "@${contact.contactHandle}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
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
fun CreateGroupBottomSheet(
    contacts: List<Contact>,
    isBusy: Boolean,
    initialSelectedUids: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onCreateGroup: (String, List<Contact>) -> Unit
) {
    var groupName by remember { mutableStateOf("") }
    val selectedIds = remember {
        mutableStateListOf<String>().apply {
            addAll(initialSelectedUids.distinct())
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = com.example.ui.theme.AppPopupShape.Sheet
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.create_group_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = groupName,
                onValueChange = { groupName = it },
                label = { Text(stringResource(R.string.group_name_label)) },
                placeholder = { Text(stringResource(R.string.group_name_placeholder)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("group_name_input")
            )

            if (contacts.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.select_members_label),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                ) {
                    items(contacts, key = { it.id }) { contact ->
                        val checked = contact.contactUid in selectedIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (checked) selectedIds.remove(contact.contactUid)
                                    else selectedIds.add(contact.contactUid)
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BartaAvatar(
                                name = contact.displayName,
                                colorHex = contact.avatarColorHex,
                                size = 40.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(contact.displayName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "@${contact.contactHandle}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    if (isChecked) {
                                        if (contact.contactUid !in selectedIds) selectedIds.add(contact.contactUid)
                                    } else {
                                        selectedIds.remove(contact.contactUid)
                                    }
                                }
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val chosen = contacts.filter { it.contactUid in selectedIds }
                    onCreateGroup(groupName, chosen)
                },
                enabled = groupName.trim().isNotBlank() && !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("confirm_create_group_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(stringResource(R.string.create_group_button))
                }
            }
        }
    }
}

@Composable
fun AddContactDialog(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var handle by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = com.example.ui.theme.AppPopupShape.Dialog,
        icon = { Icon(Icons.Filled.PersonAdd, contentDescription = null) },
        title = { Text(stringResource(R.string.contacts_add_button)) },
        text = {
            OutlinedTextField(
                value = handle,
                onValueChange = { handle = it },
                label = { Text(stringResource(R.string.enter_handle_label)) },
                placeholder = { Text(stringResource(R.string.enter_handle_placeholder)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_contact_handle_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(handle) },
                enabled = handle.trim().length >= 3 && !isBusy,
                modifier = Modifier.testTag("confirm_add_contact_button")
            ) {
                Text(stringResource(R.string.save_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel_button))
            }
        }
    )
}

