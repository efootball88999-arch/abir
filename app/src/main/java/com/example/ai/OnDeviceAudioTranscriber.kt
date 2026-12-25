package com.example.ai

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.settings.ChatTranslateLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.resume
import kotlin.math.min

/**
 * Result of automatic on-device recorded-audio transcription.
 */
data class AudioTranscriptResult(
    val transcript: String,
    val detectedLangCode: String
)

/**
 * Automatically transcribes recorded voice note files (.m4a / .3gp / etc.) on ALL Android versions:
 *  - Android 13+ (API 33+): Silent direct PCM pipe via MediaExtractor + MediaCodec ->
 *    SpeechRecognizer (EXTRA_AUDIO_SOURCE).
 *  - Android 7–12 (API 24–32): Automated MediaPlayer + SpeechRecognizer acoustic bridge
 *    (briefly plays the recorded note while listening, auto-restoring media volume afterward).
 *
 * Requires zero API keys and zero Firebase App Check attestation, enabling instant voice
 * translation on any installed APK even when cloud Gemini AI is unavailable.
 */
object OnDeviceAudioTranscriber {
    private const val TAG = "OnDeviceAudioTranscriber"
    private const val TARGET_SAMPLE_RATE = 16_000
    private const val MAX_PCM_BYTES = TARGET_SAMPLE_RATE * 2 * 60 // ~60s of 16kHz mono PCM16
    private const val RECOGNITION_TIMEOUT_MS = 18_000L
    private const val DECODE_TIMEOUT_US = 10_000L

    private data class LocaleCandidate(val langCode: String, val bcp47: String)

    private data class AttemptResult(
        val transcript: String? = null,
        val errorCode: Int = 0,
        val errorMessage: String? = null
    )

    suspend fun transcribeAudioFile(
        context: Context,
        audioFile: File,
        targetLang: ChatTranslateLanguage
    ): Result<AudioTranscriptResult> {
        val appContext = context.applicationContext
        if (!audioFile.exists() || audioFile.length() == 0L) {
            return Result.failure(IllegalArgumentException("Voice recording file is empty or missing."))
        }

        val serviceComponent = resolveRecognitionServiceComponent(appContext)
        val hasStandard = runCatching {
            SpeechRecognizer.isRecognitionAvailable(appContext)
        }.getOrDefault(false) || serviceComponent != null
        val hasOnDevice = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext) }.getOrDefault(false)
        } else {
            false
        }

        if (!hasStandard && !hasOnDevice) {
            Log.w(TAG, "isRecognitionAvailable=false and no RecognitionService found; still trying default factory.")
        }

        val candidates = buildLocaleCandidates(targetLang)
        var lastErr = "Could not detect clear speech in this recording."

        // --- Path A: Android 13+ (API 33+) silent direct PCM pipe ---
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val pcmBytes = withContext(Dispatchers.IO) {
                decodeAudioToPcm16Mono16k(audioFile)
            }
            if (pcmBytes != null && pcmBytes.size >= 3200) {
                val backends = buildList {
                    add(false) // standard (explicit component or default)
                    if (hasOnDevice) add(true)
                }
                for (useOnDevice in backends) {
                    for (candidate in candidates) {
                        val attempt = try {
                            recognizeFromPcm(
                                context = appContext,
                                pcmBytes = pcmBytes,
                                bcp47 = candidate.bcp47,
                                useOnDeviceRecognizer = useOnDevice,
                                serviceComponent = serviceComponent
                            )
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (t: Throwable) {
                            Log.w(TAG, "PCM pipe attempt failed (onDevice=$useOnDevice, lang=${candidate.bcp47}): ${t.message}")
                            AttemptResult(errorMessage = t.localizedMessage)
                        }

                        val text = attempt.transcript?.trim().orEmpty()
                        if (text.isNotBlank()) {
                            val detected = refineDetectedCode(text, candidate.langCode)
                            Log.i(TAG, "Auto-transcribed ${text.length} chars via PCM pipe (lang=$detected)")
                            return Result.success(AudioTranscriptResult(transcript = text, detectedLangCode = detected))
                        }

                        if (!attempt.errorMessage.isNullOrBlank()) {
                            lastErr = attempt.errorMessage
                        }
                        if (attempt.errorCode == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ||
                            attempt.errorCode == SpeechRecognizer.ERROR_CLIENT
                        ) {
                            break
                        }
                    }
                }
            }
            return Result.failure(
                VoiceAppCheckException("$lastErr Tap Speak / Type below to translate manually.")
            )
        }

        // --- Path B: Android 7–12 (API 24–32) automated MediaPlayer + SpeechRecognizer bridge ---
        val hasMicPerm = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMicPerm) {
            return Result.failure(
                VoiceAppCheckException(
                    "Microphone permission is needed to transcribe this voice note. Tap Speak / Type below to translate."
                )
            )
        }

        // Try the two most likely locales (e.g., bn-BD then en-US when targeting English) to keep
        // playback brief and responsive on Android 7–12 devices.
        val legacyCandidates = candidates.take(2)
        for ((idx, candidate) in legacyCandidates.withIndex()) {
            if (idx > 0) delay(350L)
            val attempt = try {
                recognizeViaPlaybackBridge(
                    context = appContext,
                    audioFile = audioFile,
                    bcp47 = candidate.bcp47,
                    serviceComponent = serviceComponent
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.w(TAG, "Playback bridge failed (lang=${candidate.bcp47}): ${t.message}")
                AttemptResult(errorMessage = t.localizedMessage)
            }

            val text = attempt.transcript?.trim().orEmpty()
            if (text.isNotBlank()) {
                val detected = refineDetectedCode(text, candidate.langCode)
                Log.i(TAG, "Auto-transcribed ${text.length} chars via playback bridge (lang=$detected)")
                return Result.success(AudioTranscriptResult(transcript = text, detectedLangCode = detected))
            }

            if (!attempt.errorMessage.isNullOrBlank()) {
                lastErr = attempt.errorMessage
            }
            if (attempt.errorCode == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ||
                attempt.errorCode == SpeechRecognizer.ERROR_NETWORK ||
                attempt.errorCode == SpeechRecognizer.ERROR_NETWORK_TIMEOUT
            ) {
                break
            }
        }

        return Result.failure(
            VoiceAppCheckException("$lastErr Tap Speak / Type below to translate manually.")
        )
    }

    /**
     * Resolves the best installed RecognitionService component (preferring Google Speech Services /
     * Google App / Android System Intelligence), working cleanly across Android 11+ package visibility.
     */
    fun resolveRecognitionServiceComponent(context: Context): ComponentName? {
        return runCatching {
            val intent = Intent(RecognitionService.SERVICE_INTERFACE)
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.queryIntentServices(
                    intent,
                    PackageManager.ResolveInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.queryIntentServices(intent, 0)
            }
            if (resolved.isEmpty()) return@runCatching null
            val preferredPackages = listOf(
                "com.google.android.googlequicksearchbox",
                "com.google.android.tts",
                "com.google.android.as"
            )
            val chosen = preferredPackages.firstNotNullOfOrNull { pkg ->
                resolved.firstOrNull { it.serviceInfo?.packageName == pkg }
            } ?: resolved.first()
            val si = chosen.serviceInfo ?: return@runCatching null
            ComponentName(si.packageName, si.name)
        }.getOrNull()
    }

    /**
     * Plays the recorded voice file through MediaPlayer while SpeechRecognizer listens on API < 33.
     * Temporarily ensures STREAM_MUSIC is audible if muted, then restores the exact original volume.
     */
    private suspend fun recognizeViaPlaybackBridge(
        context: Context,
        audioFile: File,
        bcp47: String,
        serviceComponent: ComponentName?
    ): AttemptResult {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val originalVolume = runCatching {
            audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC)
        }.getOrNull()
        val maxVolume = runCatching {
            audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        }.getOrNull() ?: 0
        var volumeBoosted = false

        var mediaPlayer: MediaPlayer? = null
        var recognizer: SpeechRecognizer? = null
        var stopFlushJob: Job? = null

        // Pre-prepare MediaPlayer on IO to measure duration and avoid blocking Main thread.
        val prepared = withContext(Dispatchers.IO) {
            runCatching {
                MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    setDataSource(audioFile.absolutePath)
                    prepare()
                }
            }.getOrNull()
        } ?: return AttemptResult(errorMessage = "Could not play voice recording for transcription.")

        mediaPlayer = prepared
        val durationMs = runCatching { prepared.duration.toLong() }.getOrDefault(5_000L).coerceAtLeast(1_000L)
        val timeoutMs = (durationMs + 10_000L).coerceIn(12_000L, 45_000L)

        // Ensure speaker volume is audible enough for the recognizer to hear the playback.
        if (audioManager != null && originalVolume != null && maxVolume > 0) {
            val targetMin = (maxVolume * 0.72f).toInt().coerceAtLeast(1)
            if (originalVolume < targetMin) {
                runCatching {
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetMin, 0)
                    volumeBoosted = true
                }
            }
        }

        return try {
            val result = withTimeoutOrNull(timeoutMs) {
                withContext(Dispatchers.Main) {
                    suspendCancellableCoroutine<AttemptResult> { cont ->
                        val sr = runCatching {
                            if (serviceComponent != null) {
                                SpeechRecognizer.createSpeechRecognizer(context, serviceComponent)
                            } else {
                                SpeechRecognizer.createSpeechRecognizer(context)
                            }
                        }.getOrElse { err ->
                            if (cont.isActive) {
                                cont.resume(AttemptResult(errorMessage = err.localizedMessage))
                            }
                            return@suspendCancellableCoroutine
                        }
                        recognizer = sr

                        var bestPartial = ""
                        var playbackStarted = false
                        var finished = false

                        val finishOnce: (AttemptResult) -> Unit = { res ->
                            if (!finished) {
                                finished = true
                                stopFlushJob?.cancel()
                                if (cont.isActive) cont.resume(res)
                            }
                        }

                        prepared.setOnCompletionListener {
                            stopFlushJob?.cancel()
                            stopFlushJob = launch(Dispatchers.Main) {
                                // Brief grace period so SpeechRecognizer flushes trailing syllables.
                                delay(900L)
                                runCatching { sr.stopListening() }
                                delay(2_500L)
                                if (bestPartial.isNotBlank()) {
                                    finishOnce(AttemptResult(transcript = bestPartial))
                                } else {
                                    finishOnce(
                                        AttemptResult(
                                            errorCode = SpeechRecognizer.ERROR_NO_MATCH,
                                            errorMessage = "No clear speech detected in this voice note."
                                        )
                                    )
                                }
                            }
                        }
                        prepared.setOnErrorListener { _, _, _ ->
                            runCatching { sr.stopListening() }
                            false
                        }

                        val startPlaybackOnce: () -> Unit = {
                            if (!playbackStarted && !finished) {
                                playbackStarted = true
                                runCatching { prepared.start() }.onFailure { err ->
                                    finishOnce(AttemptResult(errorMessage = err.localizedMessage))
                                }
                            }
                        }

                        sr.setRecognitionListener(object : RecognitionListener {
                            override fun onReadyForSpeech(params: Bundle?) {
                                startPlaybackOnce()
                            }

                            override fun onBeginningOfSpeech() {}
                            override fun onRmsChanged(rmsdB: Float) {}
                            override fun onBufferReceived(buffer: ByteArray?) {}
                            override fun onEndOfSpeech() {}

                            override fun onError(error: Int) {
                                runCatching { if (prepared.isPlaying) prepared.stop() }
                                if (bestPartial.isNotBlank()) {
                                    finishOnce(AttemptResult(transcript = bestPartial))
                                } else {
                                    finishOnce(
                                        AttemptResult(
                                            errorCode = error,
                                            errorMessage = errorToMessage(error)
                                        )
                                    )
                                }
                            }

                            override fun onResults(results: Bundle?) {
                                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                val top = matches?.firstOrNull()?.trim().orEmpty()
                                val resolved = top.ifBlank { bestPartial }
                                if (resolved.isNotBlank()) {
                                    finishOnce(AttemptResult(transcript = resolved))
                                } else {
                                    finishOnce(
                                        AttemptResult(
                                            errorCode = SpeechRecognizer.ERROR_NO_MATCH,
                                            errorMessage = "No clear speech detected in this voice note."
                                        )
                                    )
                                }
                            }

                            override fun onPartialResults(partialResults: Bundle?) {
                                val partial = partialResults
                                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                    ?.firstOrNull()
                                    ?.trim()
                                    .orEmpty()
                                if (partial.isNotBlank()) {
                                    bestPartial = partial
                                }
                            }

                            override fun onEvent(eventType: Int, params: Bundle?) {}
                        })

                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(
                                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                            )
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, bcp47)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, bcp47)
                            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
                            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, durationMs)
                        }

                        runCatching {
                            sr.startListening(intent)
                        }.onFailure { err ->
                            finishOnce(AttemptResult(errorMessage = err.localizedMessage))
                        }

                        cont.invokeOnCancellation {
                            runCatching { sr.cancel() }
                            runCatching { if (prepared.isPlaying) prepared.stop() }
                        }
                    }
                }
            }
            result ?: AttemptResult(errorMessage = "Voice transcription timed out.")
        } finally {
            stopFlushJob?.cancel()
            withContext(Dispatchers.Main) {
                runCatching { recognizer?.destroy() }
            }
            runCatching {
                if (mediaPlayer.isPlaying) mediaPlayer.stop()
            }
            runCatching { mediaPlayer.release() }
            if (volumeBoosted && audioManager != null && originalVolume != null) {
                runCatching {
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, originalVolume, 0)
                }
            }
        }
    }

    private fun buildLocaleCandidates(targetLang: ChatTranslateLanguage): List<LocaleCandidate> {
        val list = when (targetLang) {
            ChatTranslateLanguage.BN -> listOf(
                LocaleCandidate("en", "en-US"),
                LocaleCandidate("hi", "hi-IN"),
                LocaleCandidate("bn", "bn-BD")
            )
            ChatTranslateLanguage.EN -> listOf(
                LocaleCandidate("bn", "bn-BD"),
                LocaleCandidate("hi", "hi-IN"),
                LocaleCandidate("en", "en-US")
            )
            ChatTranslateLanguage.HI -> listOf(
                LocaleCandidate("bn", "bn-BD"),
                LocaleCandidate("en", "en-US"),
                LocaleCandidate("hi", "hi-IN")
            )
            ChatTranslateLanguage.AR -> listOf(
                LocaleCandidate("en", "en-US"),
                LocaleCandidate("bn", "bn-BD"),
                LocaleCandidate("ar", "ar-SA")
            )
            else -> listOf(
                LocaleCandidate("bn", "bn-BD"),
                LocaleCandidate("en", "en-US"),
                LocaleCandidate(targetLang.code, targetLang.code)
            )
        }
        return list.distinctBy { it.bcp47 }
    }

    private fun refineDetectedCode(text: String, fallback: String): String = when {
        text.any { it in '\u0980'..'\u09FF' } -> "bn"
        text.any { it in '\u0900'..'\u097F' } -> "hi"
        text.any { it in '\u0600'..'\u06FF' } -> "ar"
        else -> fallback
    }

    private suspend fun recognizeFromPcm(
        context: Context,
        pcmBytes: ByteArray,
        bcp47: String,
        useOnDeviceRecognizer: Boolean,
        serviceComponent: ComponentName?
    ): AttemptResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return AttemptResult(errorMessage = "Android 13+ required for silent PCM recognition.")
        }

        val pipe = runCatching { ParcelFileDescriptor.createPipe() }.getOrElse {
            return AttemptResult(errorMessage = "Could not open audio pipe for transcription.")
        }
        val readEnd = pipe[0]
        val writeEnd = pipe[1]
        var writerJob: Job? = null
        var recognizer: SpeechRecognizer? = null

        return try {
            val result = withTimeoutOrNull(RECOGNITION_TIMEOUT_MS) {
                withContext(Dispatchers.Main) {
                    suspendCancellableCoroutine<AttemptResult> { cont ->
                        val sr = runCatching {
                            when {
                                useOnDeviceRecognizer -> SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                                serviceComponent != null -> SpeechRecognizer.createSpeechRecognizer(context, serviceComponent)
                                else -> SpeechRecognizer.createSpeechRecognizer(context)
                            }
                        }.getOrElse { err ->
                            if (cont.isActive) {
                                cont.resume(AttemptResult(errorMessage = err.localizedMessage))
                            }
                            return@suspendCancellableCoroutine
                        }
                        recognizer = sr

                        val finishOnce: (AttemptResult) -> Unit = { res ->
                            if (cont.isActive) cont.resume(res)
                        }

                        var bestPartial = ""
                        sr.setRecognitionListener(object : RecognitionListener {
                            override fun onReadyForSpeech(params: Bundle?) {}
                            override fun onBeginningOfSpeech() {}
                            override fun onRmsChanged(rmsdB: Float) {}
                            override fun onBufferReceived(buffer: ByteArray?) {}
                            override fun onEndOfSpeech() {}

                            override fun onError(error: Int) {
                                if (bestPartial.isNotBlank()) {
                                    finishOnce(AttemptResult(transcript = bestPartial))
                                } else {
                                    finishOnce(
                                        AttemptResult(
                                            errorCode = error,
                                            errorMessage = errorToMessage(error)
                                        )
                                    )
                                }
                            }

                            override fun onResults(results: Bundle?) {
                                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                val top = matches?.firstOrNull()?.trim().orEmpty()
                                val resolved = top.ifBlank { bestPartial }
                                if (resolved.isNotBlank()) {
                                    finishOnce(AttemptResult(transcript = resolved))
                                } else {
                                    finishOnce(
                                        AttemptResult(
                                            errorCode = SpeechRecognizer.ERROR_NO_MATCH,
                                            errorMessage = "No clear speech detected in this voice note."
                                        )
                                    )
                                }
                            }

                            override fun onPartialResults(partialResults: Bundle?) {
                                val partial = partialResults
                                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                    ?.firstOrNull()
                                    ?.trim()
                                    .orEmpty()
                                if (partial.isNotBlank()) {
                                    bestPartial = partial
                                }
                            }

                            override fun onEvent(eventType: Int, params: Bundle?) {}
                        })

                        val intent = android.content.Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(
                                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                            )
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, bcp47)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, bcp47)
                            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, readEnd)
                            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, TARGET_SAMPLE_RATE)
                            if (useOnDeviceRecognizer) {
                                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                            }
                        }

                        // Stream decoded PCM bytes concurrently on IO and close write end at EOF.
                        writerJob = launch(Dispatchers.IO) {
                            runCatching {
                                ParcelFileDescriptor.AutoCloseOutputStream(writeEnd).use { out ->
                                    var offset = 0
                                    val chunkSize = 4096
                                    while (offset < pcmBytes.size) {
                                        val len = min(chunkSize, pcmBytes.size - offset)
                                        out.write(pcmBytes, offset, len)
                                        offset += len
                                    }
                                    out.flush()
                                }
                            }
                        }

                        runCatching {
                            sr.startListening(intent)
                        }.onFailure { err ->
                            finishOnce(AttemptResult(errorMessage = err.localizedMessage))
                        }

                        cont.invokeOnCancellation {
                            runCatching { sr.cancel() }
                        }
                    }
                }
            }
            result ?: AttemptResult(errorMessage = "Voice transcription timed out.")
        } finally {
            writerJob?.cancel()
            withContext(Dispatchers.Main) {
                runCatching { recognizer?.destroy() }
            }
            runCatching { writeEnd.close() }
            runCatching { readEnd.close() }
        }
    }

    private fun errorToMessage(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH,
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No clear speech detected in this voice note."
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech service needs internet right now."
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "Offline speech language pack is not installed yet."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Audio permission is required for transcription."
        else -> "Voice transcription could not complete."
    }

    /**
     * Decodes AAC (.m4a), AMR (.3gp), MP3, WAV, or OGG voice files to 16kHz mono PCM16 LE bytes.
     */
    private fun decodeAudioToPcm16Mono16k(audioFile: File): ByteArray? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(audioFile.absolutePath)
            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    inputFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || inputFormat == null) return null

            extractor.selectTrack(audioTrackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: return null
            val dec = MediaCodec.createDecoderByType(mime)
            codec = dec
            dec.configure(inputFormat, null, null, 0)
            dec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            val rawOut = ByteArrayOutputStream()
            var sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else {
                TARGET_SAMPLE_RATE
            }
            var channelCount = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else {
                1
            }

            var inputDone = false
            var outputDone = false
            var maxRawBytes = MAX_PCM_BYTES * 6

            while (!outputDone && rawOut.size() < maxRawBytes) {
                if (!inputDone) {
                    val inIdx = dec.dequeueInputBuffer(DECODE_TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = dec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                dec.queueInputBuffer(
                                    inIdx,
                                    0,
                                    0,
                                    0L,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                dec.queueInputBuffer(
                                    inIdx,
                                    0,
                                    sampleSize,
                                    extractor.sampleTime,
                                    0
                                )
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = dec.dequeueOutputBuffer(bufferInfo, DECODE_TIMEOUT_US)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = dec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channelCount = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = dec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val chunk = ByteArray(bufferInfo.size)
                            outBuf.get(chunk)
                            rawOut.write(chunk)
                        }
                        dec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (inputDone) {
                            // Keep waiting briefly for codec flush
                        }
                    }
                }
            }

            val rawPcm = rawOut.toByteArray()
            if (rawPcm.isEmpty()) return null

            val monoSamples = downmixPcm16ToMono(rawPcm, channelCount)
            val resampled = if (sampleRate == TARGET_SAMPLE_RATE) {
                monoSamples
            } else {
                resampleLinear(monoSamples, sampleRate, TARGET_SAMPLE_RATE)
            }
            val maxSamples = MAX_PCM_BYTES / 2
            val finalCount = min(resampled.size, maxSamples)
            val outBytes = ByteArray(finalCount * 2)
            ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(resampled, 0, finalCount)
            outBytes
        } catch (t: Throwable) {
            Log.w(TAG, "decodeAudioToPcm16Mono16k failed for ${audioFile.name}: ${t.message}")
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun downmixPcm16ToMono(rawBytes: ByteArray, channels: Int): ShortArray {
        val safeChannels = channels.coerceAtLeast(1)
        val totalShorts = rawBytes.size / 2
        val frames = totalShorts / safeChannels
        if (frames <= 0) return ShortArray(0)

        val shortBuf = ByteBuffer.wrap(rawBytes, 0, totalShorts * 2)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asShortBuffer()
        if (safeChannels == 1) {
            return ShortArray(frames) { shortBuf.get(it) }
        }
        return ShortArray(frames) { f ->
            var sum = 0
            val base = f * safeChannels
            for (c in 0 until safeChannels) {
                sum += shortBuf.get(base + c).toInt()
            }
            (sum / safeChannels).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun resampleLinear(input: ShortArray, srcRate: Int, dstRate: Int): ShortArray {
        if (input.isEmpty() || srcRate <= 0 || dstRate <= 0) return input
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = ((input.size / ratio).toInt()).coerceAtLeast(1)
        val out = ShortArray(outLen)
        val lastIdx = input.size - 1
        for (i in 0 until outLen) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, lastIdx)
            val idx1 = (idx0 + 1).coerceAtMost(lastIdx)
            val frac = srcPos - idx0
            val s = input[idx0] + ((input[idx1] - input[idx0]) * frac)
            out[i] = s.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }
}
