package com.example.ui.components

import android.content.Intent
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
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
import androidx.compose.material3.OutlinedTextField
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
import com.example.ai.VoiceAiTranslator
import com.example.ai.VoiceAppCheckException
import com.example.ai.VoiceTranslationPayload
import com.example.media.MediaAttachmentHelper
import com.example.media.PreparedMedia
import com.example.settings.ChatTranslateLanguage
import com.example.ui.theme.AppPopupShape
import kotlinx.coroutines.launch

private data class SpokenLocaleOption(
    val code: String,
    val bcp47: String,
    val label: String
)

private val SPOKEN_LOCALES = listOf(
    SpokenLocaleOption("bn", "bn-BD", "বাংলা"),
    SpokenLocaleOption("en", "en-US", "English"),
    SpokenLocaleOption("hi", "hi-IN", "हिन्दी"),
    SpokenLocaleOption("ar", "ar-SA", "العربية")
)

/**
 * Pre-send Voice Review & AI Translation dialog.
 * Lets the user:
 *  - Play their Original recorded voice note
 *  - Choose the target translation language
 *  - Translate the voice via AI (Firebase AI Logic Gemini multimodal audio)
 *  - Automatically switch to real on-device SpeechRecognizer + ML Kit translation
 *    when cloud App Check is rejected on an unverified/sideloaded build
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

    var showOnDeviceFallback by remember { mutableStateOf(false) }
    var manualTranscript by remember { mutableStateOf("") }
    var spokenLocale by remember {
        mutableStateOf(
            if (initialTargetLang == ChatTranslateLanguage.BN) SPOKEN_LOCALES[1] else SPOKEN_LOCALES[0]
        )
    }
    var isListening by remember { mutableStateOf(false) }
    var speechRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    val serviceComponent = remember(context) {
        com.example.ai.OnDeviceAudioTranscriber.resolveRecognitionServiceComponent(context)
    }
    val recognitionAvailable = remember(context, serviceComponent) {
        serviceComponent != null || runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
    }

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

    fun stopListening() {
        try {
            speechRecognizer?.stopListening()
        } catch (_: Throwable) {
        }
        try {
            speechRecognizer?.destroy()
        } catch (_: Throwable) {
        }
        speechRecognizer = null
        isListening = false
    }

    fun startOnDeviceDictation() {
        stopOriginal()
        voiceReader.stop()
        errorMsg = null
        stopListening()
        runCatching {
            val sr = (if (serviceComponent != null) {
                SpeechRecognizer.createSpeechRecognizer(context, serviceComponent)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        isListening = true
                    }

                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {
                        isListening = false
                    }

                    override fun onError(error: Int) {
                        isListening = false
                        errorMsg = when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH,
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                                "No clear speech detected. Tap Speak Again or type your message."
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                                "Microphone permission is required for dictation."
                            SpeechRecognizer.ERROR_NETWORK,
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                                "Speech recognition network error. You can type the text instead."
                            else -> "Dictation stopped. You can retry or type the text."
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        isListening = false
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val spoken = matches?.firstOrNull()?.trim().orEmpty()
                        if (spoken.isNotBlank()) {
                            manualTranscript = spoken
                            errorMsg = null
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()
                        if (partial.isNotBlank()) {
                            manualTranscript = partial
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, spokenLocale.bcp47)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, spokenLocale.bcp47)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            speechRecognizer = sr
            isListening = true
            sr.startListening(intent)
        }.onFailure {
            stopListening()
            errorMsg = "Could not start voice dictation. Please type the text below."
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stopListening()
            stopOriginal()
            voiceReader.stop()
        }
    }

    fun toggleOriginal() {
        stopListening()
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
        shape = AppPopupShape.Dialog,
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
                        stopOriginal()
                        voiceReader.stop()
                        stopListening()
                        errorMsg = null
                        scope.launch {
                            isTranslating = true
                            val result = if (manualTranscript.isNotBlank() && showOnDeviceFallback) {
                                VoiceAiTranslator.translateTranscriptOnDevice(
                                    transcript = manualTranscript,
                                    targetLang = selectedLang,
                                    sourceLangCode = spokenLocale.code
                                )
                            } else {
                                onTranslate(selectedLang)
                            }
                            result
                                .onSuccess { payload ->
                                    translation = payload
                                    errorMsg = null
                                }
                                .onFailure { err ->
                                    if (err is VoiceAppCheckException) {
                                        showOnDeviceFallback = true
                                    }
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
                        Text(
                            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) {
                                "Listening & translating..."
                            } else {
                                "Transcribing & translating..."
                            }
                        )
                    } else {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (showOnDeviceFallback && manualTranscript.isNotBlank()) {
                                "Translate On-Device to ${selectedLang.nativeLabel}"
                            } else {
                                "Translate to ${selectedLang.nativeLabel}"
                            }
                        )
                    }
                }

                if (errorMsg != null) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (!showOnDeviceFallback) {
                    TextButton(
                        onClick = {
                            showOnDeviceFallback = true
                            errorMsg = null
                        },
                        modifier = Modifier.testTag("voice_preview_open_ondevice_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Use On-Device Speak / Type")
                    }
                }

                if (showOnDeviceFallback) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_preview_ondevice_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Manual Speak / Type Translate",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Spoken language:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(SPOKEN_LOCALES, key = { it.code }) { opt ->
                                    FilterChip(
                                        selected = spokenLocale.code == opt.code,
                                        onClick = { spokenLocale = opt },
                                        label = { Text(opt.label) },
                                        modifier = Modifier.testTag("voice_spoken_lang_${opt.code}")
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    if (isListening) stopListening() else startOnDeviceDictation()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("voice_preview_dictate_btn")
                            ) {
                                Icon(
                                    imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                                    contentDescription = if (isListening) "Stop listening" else "Speak to transcribe",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isListening) "Listening... Tap to Stop" else "Speak to Transcribe")
                            }
                            OutlinedTextField(
                                value = manualTranscript,
                                onValueChange = { manualTranscript = it },
                                label = { Text("Transcript text") },
                                placeholder = { Text("Tap Speak or type what you said...") },
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("voice_preview_transcript_input")
                            )
                            Button(
                                onClick = {
                                    if (isTranslating) return@Button
                                    stopListening()
                                    errorMsg = null
                                    scope.launch {
                                        isTranslating = true
                                        VoiceAiTranslator.translateTranscriptOnDevice(
                                            transcript = manualTranscript,
                                            targetLang = selectedLang,
                                            sourceLangCode = spokenLocale.code
                                        ).onSuccess { payload ->
                                            translation = payload
                                            errorMsg = null
                                        }.onFailure { err ->
                                            errorMsg = err.localizedMessage ?: "On-device translation failed."
                                        }
                                        isTranslating = false
                                    }
                                },
                                enabled = !isTranslating && manualTranscript.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("voice_preview_ondevice_translate_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Translate,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Translate On-Device")
                            }
                        }
                    }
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
