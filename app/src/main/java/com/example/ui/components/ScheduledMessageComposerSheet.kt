package com.example.ui.components

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.automation.AutomationDefaults
import com.example.automation.RecurrenceRule
import com.example.automation.ScheduledMessageRecord
import com.example.automation.ScheduledMessageStatus
import com.example.model.Chat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Calendar
import java.util.TimeZone
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScheduledMessageComposerSheet(
    initialRecord: ScheduledMessageRecord?,
    preselectedChatId: String = "",
    currentUserId: String,
    currentUserName: String,
    availableChats: List<Chat>,
    onDismiss: () -> Unit,
    onSaveRecords: (List<ScheduledMessageRecord>, isEdit: Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEdit = initialRecord != null && initialRecord.id.isNotBlank()

    var messageText by remember(initialRecord) { mutableStateOf(initialRecord?.text.orEmpty()) }
    var searchQuery by remember { mutableStateOf("") }
    val selectedChatIds = remember(initialRecord, preselectedChatId) {
        mutableStateListOf<String>().apply {
            when {
                initialRecord != null && initialRecord.targetChatIds.isNotEmpty() -> addAll(initialRecord.targetChatIds)
                preselectedChatId.isNotBlank() -> add(preselectedChatId)
            }
        }
    }
    var splitPerRecipient by remember { mutableStateOf(false) }

    var scheduledAtMs by remember(initialRecord) {
        mutableLongStateOf(
            if (initialRecord != null && initialRecord.scheduledAtMs > System.currentTimeMillis() - 60_000L) {
                initialRecord.scheduledAtMs
            } else {
                System.currentTimeMillis() + 15 * 60_000L
            }
        )
    }
    var timeZoneId by remember(initialRecord) {
        mutableStateOf(initialRecord?.timeZoneId?.ifBlank { TimeZone.getDefault().id } ?: TimeZone.getDefault().id)
    }
    var showTzMenu by remember { mutableStateOf(false) }

    var recurrence by remember(initialRecord) {
        mutableStateOf(initialRecord?.recurrenceEnum() ?: RecurrenceRule.ONCE)
    }
    var customHoursText by remember(initialRecord) {
        mutableStateOf((initialRecord?.customIntervalHours ?: 24).coerceAtLeast(1).toString())
    }

    var messageType by remember(initialRecord) { mutableStateOf(initialRecord?.messageType ?: "text") }
    var mediaBase64 by remember(initialRecord) { mutableStateOf(initialRecord?.mediaBase64.orEmpty()) }
    var thumbBase64 by remember(initialRecord) { mutableStateOf(initialRecord?.thumbBase64.orEmpty()) }
    var mediaMimeType by remember(initialRecord) { mutableStateOf(initialRecord?.mediaMimeType.orEmpty()) }
    var fileName by remember(initialRecord) { mutableStateOf(initialRecord?.fileName.orEmpty()) }
    var fileSizeBytes by remember(initialRecord) { mutableLongStateOf(initialRecord?.fileSizeBytes ?: 0L) }
    var localMediaUri by remember(initialRecord) { mutableStateOf(initialRecord?.localMediaUri.orEmpty()) }
    var attachmentNote by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) { encodeImageAttachment(context, uri) }
                if (res != null) {
                    messageType = "image"
                    mediaBase64 = res.base64
                    thumbBase64 = res.thumbBase64
                    mediaMimeType = "image/jpeg"
                    fileName = res.fileName
                    fileSizeBytes = res.sizeBytes
                    localMediaUri = uri.toString()
                    attachmentNote = "Photo compressed for cloud & offline server delivery."
                }
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val info = withContext(Dispatchers.IO) { readGenericAttachment(context, uri, "video") }
                messageType = "video"
                mediaBase64 = info.base64
                thumbBase64 = ""
                mediaMimeType = info.mimeType.ifBlank { "video/mp4" }
                fileName = info.fileName
                fileSizeBytes = info.sizeBytes
                localMediaUri = uri.toString()
                attachmentNote = if (info.base64.isNotBlank()) {
                    "Video encoded for cloud server auto send."
                } else {
                    "Video >450KB linked via device URI (sends when device is online)."
                }
            }
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                val info = withContext(Dispatchers.IO) { readGenericAttachment(context, uri, "file") }
                messageType = if (info.mimeType.contains("pdf", true)) "document" else "file"
                mediaBase64 = info.base64
                thumbBase64 = ""
                mediaMimeType = info.mimeType
                fileName = info.fileName
                fileSizeBytes = info.sizeBytes
                localMediaUri = uri.toString()
                attachmentNote = if (info.base64.isNotBlank()) {
                    "File embedded securely for cloud server delivery."
                } else {
                    "Large file linked locally (delivers while app/device is online)."
                }
            }
        }
    }

    fun openDatePicker() {
        val tz = TimeZone.getTimeZone(timeZoneId)
        val cal = Calendar.getInstance(tz).apply { timeInMillis = scheduledAtMs }
        DatePickerDialog(
            context,
            { _, year, month, day ->
                val updated = Calendar.getInstance(tz).apply {
                    timeInMillis = scheduledAtMs
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, day)
                }
                scheduledAtMs = updated.timeInMillis
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    fun openTimePicker() {
        val tz = TimeZone.getTimeZone(timeZoneId)
        val cal = Calendar.getInstance(tz).apply { timeInMillis = scheduledAtMs }
        TimePickerDialog(
            context,
            { _, hour, minute ->
                val updated = Calendar.getInstance(tz).apply {
                    timeInMillis = scheduledAtMs
                    set(Calendar.HOUR_OF_DAY, hour)
                    set(Calendar.MINUTE, minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                scheduledAtMs = updated.timeInMillis
            },
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE),
            false
        ).show()
    }

    val filteredChats = remember(availableChats, searchQuery, currentUserId) {
        val q = searchQuery.trim()
        availableChats.filter { chat ->
            !chat.chatType.equals("secret", ignoreCase = true) &&
                (q.isBlank() || chat.displayTitle(currentUserId, "Chat").contains(q, ignoreCase = true))
        }
    }

    val previewRecord = remember(
        scheduledAtMs, timeZoneId, recurrence, customHoursText, messageText, fileName, messageType, selectedChatIds.toList()
    ) {
        ScheduledMessageRecord(
            text = messageText,
            messageType = messageType,
            fileName = fileName,
            scheduledAtMs = scheduledAtMs,
            timeZoneId = timeZoneId,
            recurrence = recurrence.raw,
            customIntervalHours = customHoursText.toIntOrNull()?.coerceIn(1, 8760) ?: 24
        )
    }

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
                text = if (isEdit) "Edit Scheduled Message" else "Schedule Auto Message",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = messageText,
                onValueChange = { messageText = it },
                label = { Text("Message Text") },
                placeholder = { Text("Write your scheduled message...") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("schedule_message_input")
            )

            // Attachments (Play-policy zero-permission pickers)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Photo", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Video", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        filePicker.launch(arrayOf("application/pdf", "*/*"))
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PDF/File", maxLines = 1)
                }
            }

            if (fileName.isNotBlank() || localMediaUri.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${messageType.uppercase()} • ${fileName.ifBlank { "Attached media" }}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (attachmentNote.isNotBlank()) {
                                Text(
                                    text = attachmentNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                messageType = "text"
                                mediaBase64 = ""
                                thumbBase64 = ""
                                mediaMimeType = ""
                                fileName = ""
                                fileSizeBytes = 0L
                                localMediaUri = ""
                                attachmentNote = ""
                            }
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Remove attachment")
                        }
                    }
                }
            }

            HorizontalDivider()

            Text("Date, Time & Time Zone", fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { openDatePicker() },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("schedule_date_button")
                ) {
                    Icon(Icons.Filled.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pick Date")
                }
                OutlinedButton(
                    onClick = { openTimePicker() },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("schedule_time_button")
                ) {
                    Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pick Time")
                }
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                onClick = { showTzMenu = true },
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Time Zone: $timeZoneId", modifier = Modifier.weight(1f))
                    Text("Change", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                }
                DropdownMenu(expanded = showTzMenu, onDismissRequest = { showTzMenu = false }) {
                    AutomationDefaults.supportedTimeZones.forEach { tz ->
                        DropdownMenuItem(
                            text = { Text(tz) },
                            onClick = {
                                timeZoneId = tz
                                showTzMenu = false
                            }
                        )
                    }
                }
            }

            Text("Repeat Schedule", fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RecurrenceRule.entries.forEach { rule ->
                    FilterChip(
                        selected = recurrence == rule,
                        onClick = { recurrence = rule },
                        label = { Text(rule.label) }
                    )
                }
            }
            if (recurrence == RecurrenceRule.CUSTOM) {
                OutlinedTextField(
                    value = customHoursText,
                    onValueChange = { customHoursText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Repeat every X hours") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            HorizontalDivider()

            Text("Select Recipients (People / Groups)", fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search chats or groups...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (filteredChats.isEmpty()) {
                    Text(
                        "No chats found. Open a chat first to schedule messages.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(8.dp)
                    )
                } else {
                    filteredChats.forEach { chat ->
                        val title = chat.displayTitle(currentUserId, "Chat")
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
                                text = if (chat.chatType == "group") "👥 $title" else title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (!isEdit && selectedChatIds.size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Separate schedule per recipient", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            "Lets you edit/pause each person's message separately",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = splitPerRecipient, onCheckedChange = { splitPerRecipient = it })
                }
            }

            // Live Preview Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "PREVIEW",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "When: ${previewRecord.formattedScheduleTime()} • ${recurrence.label}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    val targetNames = availableChats
                        .filter { it.id in selectedChatIds }
                        .map { it.displayTitle(currentUserId, "Chat") }
                    Text(
                        text = "To: ${if (targetNames.isEmpty()) "Select recipient(s)" else targetNames.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (fileName.isNotBlank()) {
                        Text("Attachment: [$messageType] $fileName", style = MaterialTheme.typography.bodySmall)
                    }
                    if (messageText.isNotBlank()) {
                        Text(
                            text = messageText,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }

            if (!errorMsg.isNullOrBlank()) {
                Text(
                    text = errorMsg.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Button(
                onClick = {
                    when {
                        selectedChatIds.isEmpty() -> errorMsg = "Select at least one person or group."
                        messageText.isBlank() && fileName.isBlank() && localMediaUri.isBlank() ->
                            errorMsg = "Enter a message or attach a photo/video/file."
                        else -> {
                            val titleMap = availableChats.associate { it.id to it.displayTitle(currentUserId, "Chat") }
                            val customHrs = customHoursText.toIntOrNull()?.coerceIn(1, 8760) ?: 24
                            val records = if (!isEdit && splitPerRecipient && selectedChatIds.size > 1) {
                                selectedChatIds.map { cid ->
                                    ScheduledMessageRecord(
                                        ownerId = currentUserId,
                                        uniqueMessageId = UUID.randomUUID().toString().replace("-", "").take(24),
                                        targetChatIds = listOf(cid),
                                        targetChatTitles = listOf(titleMap[cid] ?: "Chat"),
                                        text = messageText.trim(),
                                        messageType = messageType,
                                        mediaBase64 = mediaBase64,
                                        thumbBase64 = thumbBase64,
                                        mediaMimeType = mediaMimeType,
                                        fileName = fileName,
                                        fileSizeBytes = fileSizeBytes,
                                        localMediaUri = localMediaUri,
                                        scheduledAtMs = scheduledAtMs,
                                        timeZoneId = timeZoneId,
                                        recurrence = recurrence.raw,
                                        customIntervalHours = customHrs,
                                        status = ScheduledMessageStatus.PENDING.raw,
                                        createdByName = currentUserName.ifBlank { "User" }
                                    )
                                }
                            } else {
                                val ids = selectedChatIds.toList()
                                listOf(
                                    (initialRecord ?: ScheduledMessageRecord()).copy(
                                        ownerId = currentUserId,
                                        targetChatIds = ids,
                                        targetChatTitles = ids.map { titleMap[it] ?: "Chat" },
                                        text = messageText.trim(),
                                        messageType = messageType,
                                        mediaBase64 = mediaBase64,
                                        thumbBase64 = thumbBase64,
                                        mediaMimeType = mediaMimeType,
                                        fileName = fileName,
                                        fileSizeBytes = fileSizeBytes,
                                        localMediaUri = localMediaUri,
                                        scheduledAtMs = scheduledAtMs,
                                        timeZoneId = timeZoneId,
                                        recurrence = recurrence.raw,
                                        customIntervalHours = customHrs,
                                        status = if (isEdit) initialRecord!!.status else ScheduledMessageStatus.PENDING.raw,
                                        createdByName = currentUserName.ifBlank { "User" }
                                    )
                                )
                            }
                            onSaveRecords(records, isEdit)
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("schedule_save_button")
            ) {
                Text(if (isEdit) "Update Schedule" else "Save Schedule", fontWeight = FontWeight.Bold)
            }
        }
    }
}

private data class EncodedAttachment(
    val base64: String,
    val thumbBase64: String,
    val mimeType: String,
    val fileName: String,
    val sizeBytes: Long
)

private fun queryDisplayName(context: Context, uri: Uri, fallback: String): Pair<String, Long> {
    var name = fallback
    var size = 0L
    runCatching {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nIdx >= 0) name = cursor.getString(nIdx).orEmpty().ifBlank { fallback }
                if (sIdx >= 0) size = cursor.getLong(sIdx)
            }
        }
    }
    return name to size
}

private fun encodeImageAttachment(context: Context, uri: Uri): EncodedAttachment? = runCatching {
    val (name, origSize) = queryDisplayName(context, uri, "scheduled_photo.jpg")
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
    val maxDim = 960
    val scaled = if (bmp.width > maxDim || bmp.height > maxDim) {
        val ratio = minOf(maxDim.toFloat() / bmp.width, maxDim.toFloat() / bmp.height)
        Bitmap.createScaledBitmap(bmp, (bmp.width * ratio).toInt().coerceAtLeast(1), (bmp.height * ratio).toInt().coerceAtLeast(1), true)
    } else bmp

    val out = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, 70, out)
    var imgBytes = out.toByteArray()
    if (imgBytes.size > 440_000) {
        out.reset()
        scaled.compress(Bitmap.CompressFormat.JPEG, 48, out)
        imgBytes = out.toByteArray()
    }
    val thumb = Bitmap.createScaledBitmap(scaled, 180, (180f * scaled.height / scaled.width.coerceAtLeast(1)).toInt().coerceAtLeast(1), true)
    val tOut = ByteArrayOutputStream()
    thumb.compress(Bitmap.CompressFormat.JPEG, 55, tOut)

    EncodedAttachment(
        base64 = Base64.encodeToString(imgBytes, Base64.NO_WRAP),
        thumbBase64 = Base64.encodeToString(tOut.toByteArray(), Base64.NO_WRAP),
        mimeType = "image/jpeg",
        fileName = name,
        sizeBytes = origSize.coerceAtLeast(imgBytes.size.toLong())
    )
}.getOrNull()

private fun readGenericAttachment(context: Context, uri: Uri, defaultType: String): EncodedAttachment {
    val mime = context.contentResolver.getType(uri).orEmpty().ifBlank {
        if (defaultType == "video") "video/mp4" else "application/octet-stream"
    }
    val (name, size) = queryDisplayName(context, uri, if (defaultType == "video") "video.mp4" else "document.pdf")
    val b64 = runCatching {
        if (size in 1..450_000L) {
            val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (raw != null && raw.size <= 450_000) Base64.encodeToString(raw, Base64.NO_WRAP) else ""
        } else ""
    }.getOrDefault("")
    return EncodedAttachment(
        base64 = b64,
        thumbBase64 = "",
        mimeType = mime,
        fileName = name,
        sizeBytes = size
    )
}
