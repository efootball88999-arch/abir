package com.example.call

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.util.Log
import android.util.LruCache
import com.example.settings.TranslateLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.Locale

private const val TAG = "LiveVoiceTranslator"
private const val PRIMARY_TIMEOUT_MS = 4_000L
private const val FALLBACK_TIMEOUT_MS = 6_000L
private const val MAX_CACHE_ENTRIES = 200

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

/**
 * Translates spoken utterances during audio calls using Firebase AI Logic (Gemini)
 * with lazy model init, split-timeout failover, and real error propagation.
 */
object LiveVoiceTranslator {

    private val cache = object : LruCache<String, String>(MAX_CACHE_ENTRIES) {}

    private fun createTranslatorModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = 0.2f
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "Fast real-time call translator. Translate naturally into the target language. " +
                        "Output ONLY the translated sentence."
                )
            }
        )

    private val primaryModel by lazy {
        // Ultra-fast model for live voice translation latency.
        createTranslatorModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val fallbackModel by lazy {
        // gemini-4-hydrogen requires LOW (MINIMAL returns HTTP 400).
        createTranslatorModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    suspend fun translate(
        text: String,
        sourceLang: TranslateLanguage,
        targetLang: TranslateLanguage
    ): Result<String> {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return Result.failure(IllegalArgumentException("Empty utterance"))
        if (sourceLang == targetLang || cleaned.none { it.isLetter() }) return Result.success(cleaned)

        val cacheKey = "${sourceLang.code}|${targetLang.code}|$cleaned"
        synchronized(cache) {
            cache.get(cacheKey)?.let { return Result.success(it) }
        }

        val prompt = "Translate from ${sourceLang.englishName} INTO ${targetLang.englishName}. Output ONLY the ${targetLang.englishName} translation.\n\"\"\"$cleaned\"\"\""
        val block: suspend (GenerativeModel) -> String = { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                }
            }
            sb.toString().trim().removeSurrounding("\"")
        }
        return withContext(Dispatchers.IO) {
            if (!com.example.ai.ChatAiTranslator.isCloudBypassed()) {
                try {
                    val translated = runWithFallback(block)
                    if (translated.isNotBlank()) {
                        synchronized(cache) { cache.put(cacheKey, translated) }
                        return@withContext Result.success(translated)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (com.example.ai.ChatAiTranslator.isAppCheckError(e)) {
                        com.example.ai.ChatAiTranslator.markAppCheckRejected(TAG)
                    } else {
                        Log.w(TAG, "Cloud live translation unavailable; falling back to on-device ML Kit", e)
                    }
                }
            }
            val local = com.example.ai.OnDeviceMlKitTranslator.translate(
                text = cleaned,
                targetLangCode = targetLang.code,
                sourceLangCode = sourceLang.code
            )
            local.onSuccess { translated ->
                synchronized(cache) { cache.put(cacheKey, translated) }
            }
            local
        }
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary translation timed out; switching to fallback", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (com.example.ai.ChatAiTranslator.isAppCheckError(e) || !isTransientFailure(e)) throw e
            Log.w(TAG, "Primary translation hit transient failure; switching to fallback", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }
}

/**
 * Wraps Android TextToSpeech for speaking translated call audio on the receiver's device.
 * Configures communication AudioAttributes so audio plays clearly during active calls
 * and queues utterances received before TTS finishes initializing.
 */
class CallTtsSpeaker(context: Context) {
    private val appContext = context.applicationContext
    private var ready = false
    private var tts: TextToSpeech? = null
    private val pendingQueue = ArrayDeque<Pair<String, String>>()
    private val lock = Any()

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts
                    if (engine != null) {
                        try {
                            val attrs = android.media.AudioAttributes.Builder()
                                .setUsage(android.media.AudioAttributes.USAGE_VOICE_COMMUNICATION)
                                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                            engine.setAudioAttributes(attrs)
                        } catch (t: Throwable) {
                            Log.w(TAG, "TTS setAudioAttributes failed", t)
                        }
                        try {
                            engine.setSpeechRate(1.0f)
                        } catch (_: Throwable) {
                        }
                    }
                    val toFlush: List<Pair<String, String>>
                    synchronized(lock) {
                        ready = true
                        toFlush = pendingQueue.toList()
                        pendingQueue.clear()
                    }
                    toFlush.forEach { (text, lang) -> speakInternal(text, lang) }
                } else {
                    Log.w(TAG, "TTS init returned error status=$status")
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "TTS init failed", t)
        }
    }

    private fun normalizeLocale(code: String): Locale {
        return when (code.trim().lowercase()) {
            "bn", "bn-bd", "bn-in" -> Locale.forLanguageTag("bn-BD")
            "en", "en-us", "en-gb" -> Locale.forLanguageTag("en-US")
            "hi", "hi-in" -> Locale.forLanguageTag("hi-IN")
            "ar", "ar-sa" -> Locale.forLanguageTag("ar-SA")
            else -> Locale.forLanguageTag(code)
        }
    }

    fun speak(text: String, languageCode: String) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return
        val shouldSpeakNow: Boolean
        synchronized(lock) {
            if (!ready) {
                if (pendingQueue.size >= 8) pendingQueue.removeFirst()
                pendingQueue.addLast(cleaned to languageCode)
                shouldSpeakNow = false
            } else {
                shouldSpeakNow = true
            }
        }
        if (shouldSpeakNow) {
            speakInternal(cleaned, languageCode)
        }
    }

    private fun speakInternal(text: String, languageCode: String) {
        try {
            val engine = tts ?: return
            val desired = normalizeLocale(languageCode)
            val availability = engine.isLanguageAvailable(desired)
            val finalLocale = when {
                availability >= TextToSpeech.LANG_AVAILABLE -> desired
                desired.language == "en" -> Locale.ENGLISH
                else -> Locale.forLanguageTag(desired.language).takeIf {
                    engine.isLanguageAvailable(it) >= TextToSpeech.LANG_AVAILABLE
                } ?: Locale.ENGLISH
            }
            engine.language = finalLocale
            val params = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
                putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, android.media.AudioManager.STREAM_VOICE_CALL)
            }
            val result = engine.speak(
                text,
                TextToSpeech.QUEUE_ADD,
                params,
                "pip_tr_${System.currentTimeMillis()}"
            )
            if (result != TextToSpeech.SUCCESS) {
                // Retry with STREAM_MUSIC if communication stream is rejected by OEM TTS engine
                val fallbackParams = Bundle().apply {
                    putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
                }
                engine.speak(
                    text,
                    TextToSpeech.QUEUE_ADD,
                    fallbackParams,
                    "pip_tr_fb_${System.currentTimeMillis()}"
                )
            }
        } catch (t: Throwable) {
            Log.w(TAG, "TTS speak failed", t)
        }
    }

    fun release() {
        synchronized(lock) {
            ready = false
            pendingQueue.clear()
        }
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Throwable) {
        }
        tts = null
    }
}

/**
 * Wraps Android SpeechRecognizer with safe main-thread retries for continuous call dictation.
 */
class CallSpeechCapture(
    private val context: Context,
    private val onResult: (String) -> Unit,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onError: (String) -> Unit
) {
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var running = false
    private var languageTag = "bn-BD"
    private var restartRunnable: Runnable? = null

    fun start(bcp47: String) {
        languageTag = bcp47
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onError("Speech recognition unavailable — use the text translate bar below")
            return
        }
        running = true
        mainHandler.post { beginListening() }
    }

    private fun scheduleRestart(delayMs: Long, recreate: Boolean = false) {
        if (!running) return
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            if (!running) return@Runnable
            if (recreate) {
                destroyRecognizerOnly()
            }
            beginListening()
        }
        restartRunnable = r
        mainHandler.postDelayed(r, delayMs)
    }

    private fun destroyRecognizerOnly() {
        try {
            recognizer?.stopListening()
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (_: Throwable) {
        }
        recognizer = null
    }

    private fun beginListening() {
        if (!running) return
        try {
            if (recognizer == null) {
                recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                    setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            onListeningChanged(true)
                        }

                        override fun onBeginningOfSpeech() {}
                        override fun onRmsChanged(rmsdB: Float) {}
                        override fun onBufferReceived(buffer: ByteArray?) {}

                        override fun onEndOfSpeech() {
                            onListeningChanged(false)
                        }

                        override fun onError(error: Int) {
                            onListeningChanged(false)
                            if (!running) return
                            when (error) {
                                SpeechRecognizer.ERROR_NO_MATCH,
                                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> scheduleRestart(250L)
                                SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                                SpeechRecognizer.ERROR_CLIENT -> scheduleRestart(700L, recreate = true)
                                SpeechRecognizer.ERROR_AUDIO -> {
                                    onError("Mic busy — tap Speak or type below to translate")
                                    scheduleRestart(1200L, recreate = true)
                                }
                                SpeechRecognizer.ERROR_NETWORK,
                                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                                    onError("Speech network timeout — retrying...")
                                    scheduleRestart(1200L)
                                }
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                                    running = false
                                    onError("Microphone permission required")
                                }
                                else -> scheduleRestart(900L, recreate = true)
                            }
                        }

                        override fun onResults(results: Bundle?) {
                            onListeningChanged(false)
                            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            val best = matches?.firstOrNull()?.trim().orEmpty()
                            if (best.isNotEmpty()) {
                                onResult(best)
                            }
                            scheduleRestart(250L)
                        }

                        override fun onPartialResults(partialResults: Bundle?) {}
                        override fun onEvent(eventType: Int, params: Bundle?) {}
                    })
                }
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }
            recognizer?.startListening(intent)
        } catch (t: Throwable) {
            Log.w(TAG, "SpeechRecognizer start failed", t)
            onListeningChanged(false)
            onError(t.localizedMessage ?: "Speech recognition error")
            scheduleRestart(1200L, recreate = true)
        }
    }

    fun stop() {
        running = false
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        restartRunnable = null
        onListeningChanged(false)
        mainHandler.post { destroyRecognizerOnly() }
    }
}
