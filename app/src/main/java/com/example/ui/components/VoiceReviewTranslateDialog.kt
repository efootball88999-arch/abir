package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.VoiceTranslationPayload
import com.example.media.MediaAttachmentHelper
import com.example.media.PreparedMedia
import com.example.settings.ChatTranslateLanguage
import kotlinx.coroutines.launch
import android.media.MediaPlayer
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.graphics.RectangleShape

/**
 * Pre-send Voice Review & AI Translation dialog.
 * Lets the user:
 *  - Play their Original recorded voice note
 *  - Choose the target translation language
 *  - Translate the voice via AI (Firebase AI Logic Gemini multimodal audio)
 *  - Listen to the Translated voice clearly (via TTS)
 *  - Send either Original-only or Original + AI Translation
 */
@Composable
fun VoiceReviewTranslateDialog(
    voiceMedia: PreparedMedia,
    initialTargetLang: ChatTranslateLanguage,
    voiceReader: MessageVoiceReader,
    onTranslate: suspend (ChatTranslateLanguage) -> Result<VoiceTranslationPayload>,
    onSendOriginal: () -> Unit,
    onSendWithTranslation: (VoiceTranslationPayload) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val playingId by voiceReader.playingMessageId.collectAsStateWithLifecycle()

    var selectedLang by remember { mutableStateOf(initialTargetLang) }
    var isTranslating by remember { mutableStateOf(false) }
    var translation by remember { mutableStateOf<VoiceTranslationPayload?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var isPlayingOriginal by remember { mutableStateOf(false) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    fun stopOriginal() {
        try {
            mediaPlayer?.stop()
        } catch (_: Throwable) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Throwable) {
        }
        mediaPlayer = null
        isPlayingOriginal = false
    }

    DisposableEffect(Unit) {
        onDispose {
            stopOriginal()
            voiceReader.stop()
        }
    }

    fun toggleOriginal() {
        voiceReader.stop()
        if (isPlayingOriginal) {
            stopOriginal()
            return
        }
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(voiceMedia.localFilePath)
                setOnCompletionListener { stopOriginal() }
                prepare()
                start()
            }
            mediaPlayer = mp
            isPlayingOriginal = true
        }.onFailure {
            errorMsg = "Could not play recording preview."
        }
    }

    val previewTtsId = "voice_preview_tr"
    val isPlayingTranslated = playingId == previewTtsId

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = com.example.ui.theme.AppPopupShape.Dialog,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Voice Message Preview",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Original voice preview card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = ::toggleOriginal,
                            modifier = Modifier.testTag("voice_preview_play_original")
                        ) {
                            Icon(
                                imageVector = if (isPlayingOriginal) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (isPlayingOriginal) "Pause original voice" else "Play original voice",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Original Voice",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = MediaAttachmentHelper.formatDuration(voiceMedia.durationMs),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Text(
                    text = "Translate Voice to:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(ChatTranslateLanguage.entries, key = { it.code }) { lang ->
                        FilterChip(
                            selected = selectedLang == lang,
                            onClick = {
                                selectedLang = lang
                                errorMsg = null
                            },
                            label = { Text("${lang.nativeLabel} (${lang.shortLabel})") },
                            modifier = Modifier.testTag("voice_tr_lang_${lang.code}")
                        )
                    }
                }

                Button(
                    onClick = {
                        if (isTranslating) return@Button
                        errorMsg = null
                        scope.launch {
                            isTranslating = true
                            onTranslate(selectedLang)
                                .onSuccess { payload ->
                                    translation = payload
                                }
                                .onFailure { err ->
                                    errorMsg = err.localizedMessage ?: "Voice translation failed."
                                }
                            isTranslating = false
                        }
                    },
                    enabled = !isTranslating,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_preview_translate_btn")
                ) {
                    if (isTranslating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Translating voice with AI...")
                    } else {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Translate to ${selectedLang.nativeLabel}")
                    }
                }

                if (errorMsg != null) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                translation?.let { payload ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Translate,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "AI Translated (${selectedLang.nativeLabel})",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        stopOriginal()
                                        voiceReader.toggle(
                                            messageId = previewTtsId,
                                            text = payload.translatedText,
                                            preferredLangCode = payload.targetLang
                                        )
                                    },
                                    modifier = Modifier.testTag("voice_preview_listen_translated")
                                ) {
                                    Icon(
                                        imageVector = if (isPlayingTranslated) Icons.Filled.Pause else Icons.Filled.VolumeUp,
                                        contentDescription = "Listen translated voice",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Text(
                                text = payload.translatedText,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            if (payload.originalTranscript.isNotBlank()) {
                                Text(
                                    text = "Original: ${payload.originalTranscript}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("voice_preview_discard")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("Discard")
                }
                OutlinedButton(
                    onClick = onSendOriginal,
                    modifier = Modifier.testTag("voice_preview_send_original")
                ) {
                    Text("Original")
                }
            }
        },
        confirmButton = {
            val readyPayload = translation
            if (readyPayload != null) {
                Button(
                    onClick = { onSendWithTranslation(readyPayload) },
                    modifier = Modifier.testTag("voice_preview_send_translated")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Send Translated")
                }
            } else {
                Button(
                    onClick = onSendOriginal,
                    modifier = Modifier.testTag("voice_preview_send_now")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Send")
                }
            }
        }
    )
}
