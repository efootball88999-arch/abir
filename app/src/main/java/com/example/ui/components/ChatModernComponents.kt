package com.example.ui.components

import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.media.MediaAttachmentHelper
import com.example.media.MediaDownloadHelper
import com.example.media.VoiceNoteRecorder
import com.example.model.Chat
import com.example.model.ChatMessage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun VoiceMessageBubble(
    message: ChatMessage,
    isMine: Boolean,
    textColor: Color,
    onDownloadResult: (Boolean, String) -> Unit = { _, _ -> },
    isPlayingTranslated: Boolean = false,
    onTogglePlayTranslated: ((String, String) -> Unit)? = null,
    onTranslateOnDemand: (suspend () -> Result<com.example.ai.VoiceTranslationPayload>)? = null,
    targetLangLabel: String = "EN"
) {
    val embeddedTranslation = remember(message.text) {
        com.example.ai.VoiceTranslationPayload.decode(message.text)
    }
    var localTranslation by remember(message.id) { mutableStateOf<com.example.ai.VoiceTranslationPayload?>(null) }
    var isTranslatingVoice by remember(message.id) { mutableStateOf(false) }
    var voiceTranslateError by remember(message.id) { mutableStateOf<String?>(null) }
    val activeTranslation = embeddedTranslation ?: localTranslation
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val savedToast = stringResource(R.string.media_saved_audio_toast)
    val failedToast = stringResource(R.string.media_download_failed_toast)
    var isPlaying by remember(message.id) { mutableStateOf(false) }
    var isDownloading by remember(message.id) { mutableStateOf(false) }
    var progress by remember(message.id) { mutableFloatStateOf(0f) }
    var currentPosMs by remember(message.id) { mutableIntStateOf(0) }
    var totalDurationMs by remember(message.id) {
        mutableIntStateOf(message.mediaDurationMs.coerceAtLeast(1000L).toInt())
    }
    var playbackSpeed by remember(message.id) { mutableFloatStateOf(1f) }
    var player by remember(message.id) { mutableStateOf<MediaPlayer?>(null) }

    // Deterministic decorative waveform bars derived from message ID
    val waveformBars = remember(message.id) {
        val seed = message.id.hashCode()
        List(18) { idx ->
            val v = abs((seed * (idx + 7) + idx * 31) % 100)
            0.28f + (v / 100f) * 0.72f
        }
    }

    DisposableEffect(message.id) {
        onDispose {
            try {
                player?.stop()
            } catch (_: Throwable) {
            }
            try {
                player?.release()
            } catch (_: Throwable) {
            }
            player = null
        }
    }

    LaunchedEffect(isPlaying, player) {
        while (isPlaying && player != null) {
            try {
                val mp = player ?: break
                if (mp.isPlaying) {
                    currentPosMs = mp.currentPosition
                    val dur = mp.duration.coerceAtLeast(1)
                    totalDurationMs = dur
                    progress = (currentPosMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                }
            } catch (_: Throwable) {
                break
            }
            delay(100L)
        }
    }

    fun applySpeed(mp: MediaPlayer, speed: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                mp.playbackParams = PlaybackParams().setSpeed(speed)
            } catch (_: Throwable) {
            }
        }
    }

    fun togglePlayPause() {
        val existing = player
        if (existing != null) {
            try {
                if (existing.isPlaying) {
                    existing.pause()
                    isPlaying = false
                } else {
                    applySpeed(existing, playbackSpeed)
                    existing.start()
                    isPlaying = true
                }
            } catch (_: Throwable) {
                isPlaying = false
            }
            return
        }

        scope.launch {
            val file = VoiceNoteRecorder.getPlayableVoiceFile(
                context = context,
                messageId = message.id,
                mediaBase64 = message.mediaBase64,
                mimeType = message.mediaMimeType,
                localMediaUri = message.localMediaUri
            ) ?: return@launch

            try {
                val mp = MediaPlayer().apply {
                    setDataSource(file.absolutePath)
                    setOnCompletionListener {
                        isPlaying = false
                        progress = 0f
                        currentPosMs = 0
                        try {
                            seekTo(0)
                        } catch (_: Throwable) {
                        }
                    }
                    prepare()
                    totalDurationMs = duration.coerceAtLeast(1)
                    applySpeed(this, playbackSpeed)
                    start()
                }
                player = mp
                isPlaying = true
            } catch (_: Throwable) {
                isPlaying = false
            }
        }
    }

    Column(
        modifier = Modifier
            .width(268.dp)
            .padding(vertical = 2.dp)
            .testTag("voice_bubble_${message.id}"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            onClick = ::togglePlayPause,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .size(48.dp)
                .testTag("voice_play_button_${message.id}")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) {
                        stringResource(R.string.voice_pause_cd)
                    } else {
                        stringResource(R.string.voice_play_cd)
                    },
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                waveformBars.forEachIndexed { idx, heightFrac ->
                    val threshold = idx.toFloat() / waveformBars.size.toFloat()
                    val active = progress > threshold
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height((20f * heightFrac).dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(
                                if (active) MaterialTheme.colorScheme.primary
                                else textColor.copy(alpha = 0.28f)
                            )
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Mic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = MediaAttachmentHelper.formatDuration(
                            if (isPlaying || currentPosMs > 0) currentPosMs.toLong()
                            else totalDurationMs.toLong()
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor.copy(alpha = 0.78f)
                    )
                }

                Surface(
                    onClick = {
                        playbackSpeed = when (playbackSpeed) {
                            1f -> 1.5f
                            1.5f -> 2f
                            else -> 1f
                        }
                        player?.let { mp -> applySpeed(mp, playbackSpeed) }
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = if (isMine) 0.18f else 0.12f)
                ) {
                    Text(
                        text = if (playbackSpeed == 1.5f) "1.5x" else "${playbackSpeed.toInt()}x",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }

        IconButton(
            onClick = {
                if (isDownloading) return@IconButton
                isDownloading = true
                scope.launch {
                    MediaDownloadHelper.saveVoiceMessage(context, message)
                        .onSuccess { onDownloadResult(true, savedToast) }
                        .onFailure { err ->
                            onDownloadResult(false, err.localizedMessage ?: failedToast)
                        }
                    isDownloading = false
                }
            },
            enabled = !isDownloading,
            modifier = Modifier.testTag("voice_download_button_${message.id}")
        ) {
            if (isDownloading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = stringResource(R.string.media_download_cd),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }

    if (activeTranslation != null) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.11f),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("voice_translation_card_${message.id}")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Filled.Translate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "AI Translated (${activeTranslation.targetLang.uppercase()})",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    if (onTogglePlayTranslated != null) {
                        Surface(
                            onClick = {
                                if (isPlaying) {
                                    try { player?.pause() } catch (_: Throwable) {}
                                    isPlaying = false
                                }
                                onTogglePlayTranslated(
                                    activeTranslation.translatedText,
                                    activeTranslation.targetLang
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            modifier = Modifier.testTag("voice_play_translated_${message.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPlayingTranslated) Icons.Filled.Pause else Icons.Filled.VolumeUp,
                                    contentDescription = "Listen translated voice",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (isPlayingTranslated) "Stop" else "Listen",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
                Text(
                    text = activeTranslation.translatedText,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = textColor
                )
                if (activeTranslation.originalTranscript.isNotBlank() &&
                    !activeTranslation.originalTranscript.equals(activeTranslation.translatedText, ignoreCase = true)
                ) {
                    Text(
                        text = "Original: ${activeTranslation.originalTranscript}",
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor.copy(alpha = 0.72f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    } else if (onTranslateOnDemand != null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                onClick = {
                    if (isTranslatingVoice) return@Surface
                    voiceTranslateError = null
                    scope.launch {
                        isTranslatingVoice = true
                        onTranslateOnDemand()
                            .onSuccess { localTranslation = it }
                            .onFailure { voiceTranslateError = it.localizedMessage ?: "Failed" }
                        isTranslatingVoice = false
                    }
                },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                modifier = Modifier.testTag("voice_translate_ondemand_${message.id}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isTranslatingVoice) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 1.5.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Translate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Text(
                        text = if (isTranslatingVoice) "Translating..." else "AI Translate ($targetLangLabel)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (voiceTranslateError != null) {
                Text(
                    text = voiceTranslateError.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
    }
}

@Composable
fun PollMessageBubble(
    message: ChatMessage,
    currentUserId: String,
    textColor: Color,
    onVote: (Int) -> Unit
) {
    val totalVotes = message.pollVotes.size
    val myChoice = message.pollVotes[currentUserId]

    Column(
        modifier = Modifier
            .width(250.dp)
            .padding(vertical = 2.dp)
            .testTag("poll_bubble_${message.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Poll,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = message.text,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
        }

        message.pollOptions.forEachIndexed { idx, option ->
            val votesForOption = message.pollVotes.values.count { it == idx }
            val frac = if (totalVotes > 0) votesForOption.toFloat() / totalVotes.toFloat() else 0f
            val selected = myChoice == idx

            Surface(
                onClick = { onVote(idx) },
                shape = RoundedCornerShape(10.dp),
                color = if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("poll_option_${message.id}_$idx")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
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
                            Icon(
                                imageVector = if (selected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (selected) MaterialTheme.colorScheme.primary else textColor.copy(alpha = 0.5f),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = option,
                                style = MaterialTheme.typography.bodyMedium,
                                color = textColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = votesForOption.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = textColor.copy(alpha = 0.75f)
                        )
                    }
                    LinearProgressIndicator(
                        progress = { frac },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = textColor.copy(alpha = 0.12f)
                    )
                }
            }
        }

        Text(
            text = stringResource(R.string.poll_total_votes, totalVotes),
            style = MaterialTheme.typography.labelSmall,
            color = textColor.copy(alpha = 0.7f)
        )
    }
}

@Composable
fun CreatePollDialog(
    onDismiss: () -> Unit,
    onCreatePoll: (String, List<String>) -> Unit
) {
    var question by remember { mutableStateOf("") }
    val options = remember { mutableStateListOf("", "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = com.example.ui.theme.AppPopupShape.Dialog,
        icon = { Icon(Icons.Filled.Poll, contentDescription = null) },
        title = { Text(stringResource(R.string.poll_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = question,
                    onValueChange = { if (it.length <= 200) question = it },
                    label = { Text(stringResource(R.string.poll_question_label)) },
                    singleLine = false,
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("poll_question_input")
                )
                options.forEachIndexed { idx, value ->
                    OutlinedTextField(
                        value = value,
                        onValueChange = { if (it.length <= 80) options[idx] = it },
                        label = { Text(stringResource(R.string.poll_option_label, idx + 1)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (options.size < 4) {
                    TextButton(
                        onClick = { options.add("") },
                        modifier = Modifier.align(Alignment.Start)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.poll_option_label, options.size + 1))
                    }
                }
            }
        },
        confirmButton = {
            val cleanOptions = options.map { it.trim() }.filter { it.isNotBlank() }
            Button(
                onClick = { onCreatePoll(question.trim(), cleanOptions) },
                enabled = question.trim().isNotBlank() && cleanOptions.size >= 2,
                modifier = Modifier.testTag("confirm_create_poll_button")
            ) {
                Text(stringResource(R.string.poll_create_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel_button))
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForwardMessageSheet(
    chats: List<Chat>,
    currentUserId: String,
    selfTitle: String,
    onDismiss: () -> Unit,
    onSelectTargetChat: (Chat) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = com.example.ui.theme.AppPopupShape.Sheet
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Forward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.forward_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(chats, key = { it.id }) { chat ->
                    val title = chat.displayTitle(currentUserId, selfTitle)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onSelectTargetChat(chat) }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BartaAvatar(
                            name = title,
                            colorHex = chat.displayColorHex(currentUserId),
                            size = 42.dp,
                            chatKind = chat.kind()
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StarredMessagesDialog(
    starredMessages: List<ChatMessage>,
    onDismiss: () -> Unit,
    onOpenChat: (String) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = com.example.ui.theme.AppPopupShape.Sheet
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.starred_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cancel_button))
                }
            }

            if (starredMessages.isEmpty()) {
                Text(
                    text = stringResource(R.string.starred_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(starredMessages, key = { "${it.chatId}_${it.id}" }) { msg ->
                        Surface(
                            onClick = {
                                onOpenChat(msg.chatId)
                                onDismiss()
                            },
                            shape = RectangleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = msg.senderName,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = formatTimestampClock(msg.createdAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = msg.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
