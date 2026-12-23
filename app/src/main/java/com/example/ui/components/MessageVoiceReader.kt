package com.example.ui.components

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

private const val TAG = "MessageVoiceReader"

/**
 * Reads any chat message aloud cleanly using Android TextToSpeech with automatic
 * language/script detection (Bengali, Hindi, Arabic, Urdu, Chinese, Japanese, Korean,
 * Russian, or English/fallback). Tracks which message ID is actively playing so the
 * Play/Stop button stays synced across the message list.
 */
class MessageVoiceReader(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: Triple<String, String, String>? = null

    private val _playingMessageId = MutableStateFlow<String?>(null)
    val playingMessageId: StateFlow<String?> = _playingMessageId.asStateFlow()

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts
                    engine?.setSpeechRate(0.95f)
                    engine?.setPitch(1.0f)
                    engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            mainHandler.post { _playingMessageId.value = utteranceId }
                        }

                        override fun onDone(utteranceId: String?) {
                            mainHandler.post {
                                if (_playingMessageId.value == utteranceId) {
                                    _playingMessageId.value = null
                                }
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            mainHandler.post {
                                if (_playingMessageId.value == utteranceId) {
                                    _playingMessageId.value = null
                                }
                            }
                        }

                        override fun onStop(utteranceId: String?, interrupted: Boolean) {
                            mainHandler.post {
                                if (_playingMessageId.value == utteranceId) {
                                    _playingMessageId.value = null
                                }
                            }
                        }
                    })
                    ready = true
                    val queued = pending
                    pending = null
                    if (queued != null) {
                        speakInternal(queued.first, queued.second, queued.third)
                    }
                } else {
                    Log.w(TAG, "TextToSpeech init failed with status=$status")
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "TextToSpeech creation failed", t)
        }
    }

    fun toggle(messageId: String, text: String, preferredLangCode: String = "bn"): Boolean {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return false
        if (_playingMessageId.value == messageId) {
            stop()
            return true
        }
        val engine = tts ?: return false
        if (!ready) {
            pending = Triple(messageId, cleaned, preferredLangCode)
            _playingMessageId.value = messageId
            return true
        }
        return speakInternal(messageId, cleaned, preferredLangCode, engine)
    }

    private fun speakInternal(
        messageId: String,
        text: String,
        preferredLangCode: String = "bn",
        engine: TextToSpeech? = tts
    ): Boolean {
        val activeEngine = engine ?: return false
        return try {
            val detected = detectLocale(text, preferredLangCode)
            val availability = activeEngine.isLanguageAvailable(detected)
            val finalLocale = when {
                availability >= TextToSpeech.LANG_AVAILABLE -> detected
                detected.language == "bn" && activeEngine.isLanguageAvailable(Locale.forLanguageTag("bn-IN")) >= TextToSpeech.LANG_AVAILABLE ->
                    Locale.forLanguageTag("bn-IN")
                activeEngine.isLanguageAvailable(Locale.forLanguageTag(preferredLangCode)) >= TextToSpeech.LANG_AVAILABLE ->
                    Locale.forLanguageTag(preferredLangCode)
                else -> Locale.ENGLISH
            }
            activeEngine.language = finalLocale
            _playingMessageId.value = messageId
            val params = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
            }
            val result = activeEngine.speak(text, TextToSpeech.QUEUE_FLUSH, params, messageId)
            if (result != TextToSpeech.SUCCESS) {
                _playingMessageId.value = null
                false
            } else {
                true
            }
        } catch (t: Throwable) {
            Log.w(TAG, "speakInternal failed", t)
            _playingMessageId.value = null
            false
        }
    }

    fun stop() {
        pending = null
        _playingMessageId.value = null
        try {
            tts?.stop()
        } catch (_: Throwable) {
        }
    }

    fun release() {
        stop()
        try {
            tts?.shutdown()
        } catch (_: Throwable) {
        }
        tts = null
        ready = false
    }

    private fun detectLocale(text: String, fallbackCode: String): Locale {
        for (ch in text) {
            when (ch.code) {
                in 0x0980..0x09FF -> return Locale.forLanguageTag("bn-BD")
                in 0x0900..0x097F -> return Locale.forLanguageTag("hi-IN")
                in 0x0600..0x06FF -> return Locale.forLanguageTag("ar-SA")
                in 0x0400..0x04FF -> return Locale.forLanguageTag("ru-RU")
                in 0x3040..0x30FF -> return Locale.JAPAN
                in 0xAC00..0xD7AF -> return Locale.KOREA
                in 0x4E00..0x9FFF -> return Locale.SIMPLIFIED_CHINESE
            }
        }
        return when (fallbackCode.lowercase()) {
            "bn" -> Locale.ENGLISH // Latin letters read better with English voice than Bengali TTS
            "hi" -> Locale.ENGLISH
            "ar" -> Locale.ENGLISH
            else -> Locale.forLanguageTag(fallbackCode)
        }
    }
}
