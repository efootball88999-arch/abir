package com.example.ai

import org.json.JSONObject

/**
 * Compact structured payload stored inside `ChatMessage.text` (and inside E2EE
 * `DecryptedSecretPayload.text`) so translated voice transcripts & Banglish
 * original/translated text pairs sync cleanly with ZERO Firestore schema changes.
 */
data class VoiceTranslationPayload(
    val detectedLang: String = "",
    val targetLang: String = "en",
    val originalTranscript: String = "",
    val translatedText: String = ""
) {
    fun encode(): String {
        val json = JSONObject().apply {
            put("d", detectedLang.take(16))
            put("t", targetLang.take(16))
            put("o", originalTranscript.trim().take(700))
            put("x", translatedText.trim().take(700))
        }.toString()
        val encoded = PREFIX + json
        return encoded.take(MAX_ENCODED_LEN)
    }

    companion object {
        const val PREFIX = "VTR1:"
        private const val MAX_ENCODED_LEN = 1950

        fun decode(raw: String): VoiceTranslationPayload? {
            if (!raw.startsWith(PREFIX)) return null
            val body = raw.removePrefix(PREFIX)
            return runCatching {
                val obj = JSONObject(body)
                val tr = obj.optString("x").trim()
                val orig = obj.optString("o").trim()
                if (tr.isBlank() && orig.isBlank()) return null
                VoiceTranslationPayload(
                    detectedLang = obj.optString("d").trim(),
                    targetLang = obj.optString("t").trim().ifBlank { "en" },
                    originalTranscript = orig,
                    translatedText = tr
                )
            }.getOrNull()
        }

        fun displayPreview(raw: String, fallback: String = "🎤 Voice message"): String {
            val parsed = decode(raw) ?: return fallback
            return parsed.translatedText.ifBlank { parsed.originalTranscript }.ifBlank { fallback }
        }
    }
}

/**
 * Structured dual-text payload for translated text messages so receivers can see
 * BOTH the translated message and the original (e.g., Banglish / Bengali) message.
 */
data class TextTranslationPair(
    val targetLang: String = "en",
    val originalText: String = "",
    val translatedText: String = ""
) {
    fun encode(): String {
        val json = JSONObject().apply {
            put("t", targetLang.take(16))
            put("o", originalText.trim().take(850))
            put("x", translatedText.trim().take(850))
        }.toString()
        val candidate = PREFIX + json
        return if (candidate.length <= 1980) candidate else translatedText.take(1980)
    }

    companion object {
        const val PREFIX = "TTR1:"

        fun decode(raw: String): TextTranslationPair? {
            if (!raw.startsWith(PREFIX)) return null
            return runCatching {
                val obj = JSONObject(raw.removePrefix(PREFIX))
                val orig = obj.optString("o").trim()
                val tr = obj.optString("x").trim()
                if (tr.isBlank()) return null
                TextTranslationPair(
                    targetLang = obj.optString("t").trim().ifBlank { "en" },
                    originalText = orig,
                    translatedText = tr
                )
            }.getOrNull()
        }

        fun readableText(raw: String): String {
            val unwrapped = com.example.effects.MessageEffectCodec.stripPrefix(raw)
            val pair = decode(unwrapped) ?: return unwrapped
            return pair.translatedText
        }
    }
}
