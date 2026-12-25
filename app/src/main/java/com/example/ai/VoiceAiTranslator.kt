package com.example.ai

import android.content.Context
import android.util.Log
import com.example.settings.ChatTranslateLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.File

/**
 * Thrown when cloud Firebase AI Logic rejects App Check attestation and no transcript hint
 * is available yet so the UI can seamlessly activate on-device SpeechRecognizer + ML Kit translation.
 */
class VoiceAppCheckException(message: String) : IllegalStateException(message)

/**
 * Translates recorded voice message audio using Firebase AI Logic (Gemini multimodal audio).
 * Uses `gemini-4-hydrogen` (ThinkingLevel.LOW) primary with automatic failover to
 * `gemini-3.5-flash-lite` (ThinkingLevel.MINIMAL) only for transient failures.
 * Never falls back to a second cloud model on HTTP 400/403/App Check errors or cancellation.
 * When App Check is rejected on a sideloaded/unverified build, falls back seamlessly to
 * real on-device Google ML Kit translation when a transcript is available.
 */
object VoiceAiTranslator {
    private const val TAG = "VoiceAiTranslator"
    private const val PRIMARY_MODEL = "gemini-4-hydrogen"
    private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
    private const val TIMEOUT_MS = 25_000L

    private val responseSchema = Schema.obj(
        mapOf(
            "detectedLanguage" to Schema.string("ISO 639-1 language code spoken in the audio (e.g., bn, en, hi, ar)"),
            "originalTranscript" to Schema.string("Accurate verbatim transcript of what was spoken"),
            "translatedText" to Schema.string("Natural, clear, accurate translation in the target language")
        )
    )

    private fun buildModel(modelName: String, thinkingLevel: ThinkingLevel) =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = 0.2f
                maxOutputTokens = 4096
                responseMimeType = "application/json"
                responseSchema = VoiceAiTranslator.responseSchema
                thinkingConfig = thinkingConfig {
                    this.thinkingLevel = thinkingLevel
                }
            },
            systemInstruction = content {
                text(
                    "You are an expert multilingual voice translator for a messaging app. " +
                        "Transcribe spoken audio verbatim (including Bengali, English, Banglish / romanized Bengali, Hindi, Arabic, and mixed speech). " +
                        "Understand colloquial phrasing, accents, and informal speech accurately. " +
                        "Then produce a natural, conversational, clear translation in the requested target language. " +
                        "Respond strictly as JSON matching the schema."
                )
            }
        )

    private val primaryModel by lazy { buildModel(PRIMARY_MODEL, ThinkingLevel.LOW) }
    private val fallbackModel by lazy { buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL) }

    suspend fun translateTranscriptOnDevice(
        transcript: String,
        targetLang: ChatTranslateLanguage,
        sourceLangCode: String? = null
    ): Result<VoiceTranslationPayload> = withContext(Dispatchers.IO) {
        val cleaned = transcript.trim()
        if (cleaned.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Please speak or enter text to translate."))
        }
        val detected = sourceLangCode?.takeIf { it.isNotBlank() } ?: guessScriptCode(cleaned)
        OnDeviceMlKitTranslator.translate(
            text = cleaned,
            targetLangCode = targetLang.code,
            sourceLangCode = sourceLangCode?.takeIf { it.isNotBlank() }
        ).map { translated ->
            VoiceTranslationPayload(
                detectedLang = detected,
                targetLang = targetLang.code,
                originalTranscript = cleaned,
                translatedText = translated
            )
        }
    }

    private fun guessScriptCode(text: String): String = when {
        text.any { it in '\u0980'..'\u09FF' } -> "bn"
        text.any { it in '\u0900'..'\u097F' } -> "hi"
        text.any { it in '\u0600'..'\u06FF' } -> "ar"
        else -> ""
    }

    private suspend fun translateAudioFileOnDevice(
        context: Context,
        audioFile: File,
        targetLang: ChatTranslateLanguage
    ): Result<VoiceTranslationPayload> {
        val transcribed = OnDeviceAudioTranscriber.transcribeAudioFile(
            context = context,
            audioFile = audioFile,
            targetLang = targetLang
        )
        return transcribed.fold(
            onSuccess = { res ->
                translateTranscriptOnDevice(
                    transcript = res.transcript,
                    targetLang = targetLang,
                    sourceLangCode = res.detectedLangCode
                )
            },
            onFailure = { err ->
                Result.failure(err)
            }
        )
    }

    suspend fun translateAudioFile(
        audioFile: File,
        mimeType: String,
        targetLang: ChatTranslateLanguage,
        transcriptHint: String? = null,
        context: Context? = null
    ): Result<VoiceTranslationPayload> = withContext(Dispatchers.IO) {
        if (ChatAiTranslator.isCloudBypassed()) {
            if (!transcriptHint.isNullOrBlank()) {
                return@withContext translateTranscriptOnDevice(transcriptHint, targetLang)
            }
            if (context != null && audioFile.exists() && audioFile.length() > 0L) {
                return@withContext translateAudioFileOnDevice(context, audioFile, targetLang)
            }
        }
        if (!audioFile.exists() || audioFile.length() == 0L) {
            if (!transcriptHint.isNullOrBlank()) {
                return@withContext translateTranscriptOnDevice(transcriptHint, targetLang)
            }
            return@withContext Result.failure(IllegalArgumentException("Voice recording file is empty or missing."))
        }
        val bytes = try {
            audioFile.readBytes()
        } catch (t: Throwable) {
            if (!transcriptHint.isNullOrBlank()) {
                return@withContext translateTranscriptOnDevice(transcriptHint, targetLang)
            }
            return@withContext Result.failure(t)
        }
        translateAudioBytes(bytes, mimeType, targetLang, transcriptHint, context, audioFile)
    }

    suspend fun translateAudioBytes(
        audioBytes: ByteArray,
        mimeType: String,
        targetLang: ChatTranslateLanguage,
        transcriptHint: String? = null,
        context: Context? = null,
        sourceAudioFile: File? = null
    ): Result<VoiceTranslationPayload> = withContext(Dispatchers.IO) {
        if (ChatAiTranslator.isCloudBypassed()) {
            if (!transcriptHint.isNullOrBlank()) {
                return@withContext translateTranscriptOnDevice(transcriptHint, targetLang)
            }
            if (context != null && sourceAudioFile != null && sourceAudioFile.exists()) {
                return@withContext translateAudioFileOnDevice(context, sourceAudioFile, targetLang)
            }
        }
        if (audioBytes.isEmpty()) {
            if (!transcriptHint.isNullOrBlank()) {
                return@withContext translateTranscriptOnDevice(transcriptHint, targetLang)
            }
            return@withContext Result.failure(IllegalArgumentException("Empty audio data."))
        }
        if (audioBytes.size > 15 * 1024 * 1024) {
            return@withContext Result.failure(IllegalArgumentException("Audio clip is too large for translation."))
        }
        val normalizedMime = when {
            mimeType.contains("3gpp", ignoreCase = true) || mimeType.contains("amr", ignoreCase = true) -> "audio/amr"
            mimeType.contains("aac", ignoreCase = true) || mimeType.contains("mp4", ignoreCase = true) || mimeType.contains("m4a", ignoreCase = true) -> "audio/mp4"
            mimeType.contains("ogg", ignoreCase = true) -> "audio/ogg"
            mimeType.contains("wav", ignoreCase = true) -> "audio/wav"
            mimeType.contains("mpeg", ignoreCase = true) || mimeType.contains("mp3", ignoreCase = true) -> "audio/mpeg"
            else -> "audio/mp4"
        }

        val promptText =
            "Listen carefully to this voice message. " +
                "1) Set 'detectedLanguage' to the ISO 639-1 code of the spoken language. " +
                "2) Set 'originalTranscript' to the exact words spoken (use native script if Bengali/Hindi/Arabic, preserving exact meaning). " +
                "3) Set 'translatedText' to a natural, fluent, clear translation into ${targetLang.englishName} (${targetLang.nativeLabel}, ISO: ${targetLang.code}). " +
                "If the speaker mixes Bengali and English (Banglish), translate the complete meaning accurately into ${targetLang.englishName}."

        val requestContent = content {
            inlineData(audioBytes, normalizedMime)
            text(promptText)
        }

        val tryOnDeviceFallback: suspend () -> Result<VoiceTranslationPayload>? = {
            when {
                !transcriptHint.isNullOrBlank() ->
                    translateTranscriptOnDevice(transcriptHint, targetLang)
                context != null && sourceAudioFile != null && sourceAudioFile.exists() && sourceAudioFile.length() > 0L ->
                    translateAudioFileOnDevice(context, sourceAudioFile, targetLang)
                context != null -> {
                    val tempFile = runCatching {
                        File.createTempFile("voice_tr_", ".m4a", context.cacheDir).apply {
                            writeBytes(audioBytes)
                        }
                    }.getOrNull()
                    if (tempFile != null) {
                        try {
                            translateAudioFileOnDevice(context, tempFile, targetLang)
                        } finally {
                            runCatching { tempFile.delete() }
                        }
                    } else null
                }
                else -> null
            }
        }

        try {
            val primaryResult = withTimeout(TIMEOUT_MS) {
                streamJson(primaryModel, requestContent)
            }
            Result.success(parsePayload(primaryResult, targetLang.code))
        } catch (ce: CancellationException) {
            throw ce
        } catch (primaryErr: Throwable) {
            if (isAppCheckFailure(primaryErr)) {
                ChatAiTranslator.markAppCheckRejected(TAG)
                tryOnDeviceFallback()?.let { return@withContext it }
                return@withContext Result.failure(friendlyError(primaryErr))
            }
            if (!isTransientError(primaryErr)) {
                Log.w(TAG, "Primary voice translate non-transient error: ${primaryErr.message}")
                tryOnDeviceFallback()?.let { return@withContext it }
                return@withContext Result.failure(friendlyError(primaryErr))
            }
            Log.w(TAG, "Primary model failed transiently, trying fallback: ${primaryErr.message}")
            try {
                val fallbackResult = withTimeout(TIMEOUT_MS) {
                    streamJson(fallbackModel, requestContent)
                }
                Result.success(parsePayload(fallbackResult, targetLang.code))
            } catch (ce: CancellationException) {
                throw ce
            } catch (fallbackErr: Throwable) {
                if (isAppCheckFailure(fallbackErr)) {
                    ChatAiTranslator.markAppCheckRejected(TAG)
                }
                tryOnDeviceFallback()?.let { return@withContext it }
                Log.w(TAG, "Fallback voice translate failed: ${fallbackErr.message}")
                Result.failure(friendlyError(fallbackErr))
            }
        }
    }

    private fun isAppCheckFailure(t: Throwable): Boolean {
        if (ChatAiTranslator.isAppCheckError(t)) return true
        val msg = generateSequence<Throwable>(t) { it.cause }
            .joinToString(" ") { it.message.orEmpty() }
            .lowercase()
        return msg.contains("403")
    }

    private suspend fun streamJson(
        model: com.google.firebase.ai.GenerativeModel,
        input: com.google.firebase.ai.type.Content
    ): String {
        val sb = StringBuilder()
        model.generateContentStream(input).collect { chunk ->
            chunk.text?.let { sb.append(it) }
        }
        return sb.toString().trim()
    }

    private fun parsePayload(rawJson: String, targetCode: String): VoiceTranslationPayload {
        val clean = rawJson
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val obj = JSONObject(clean)
        val detected = obj.optString("detectedLanguage").trim().ifBlank { "" }
        val transcript = obj.optString("originalTranscript").trim()
        val translated = obj.optString("translatedText").trim()
        if (transcript.isBlank() && translated.isBlank()) {
            throw IllegalStateException("Could not detect clear speech in this voice note.")
        }
        return VoiceTranslationPayload(
            detectedLang = detected,
            targetLang = targetCode,
            originalTranscript = transcript,
            translatedText = translated.ifBlank { transcript }
        )
    }

    private fun isTransientError(t: Throwable): Boolean {
        val msg = (t.message ?: "").lowercase()
        val name = t.javaClass.simpleName.lowercase()
        if (isAppCheckFailure(t) ||
            msg.contains("401") || msg.contains("400") ||
            msg.contains("permission") || msg.contains("invalid argument") || msg.contains("api key")
        ) {
            return false
        }
        return name.contains("timeout") ||
            msg.contains("timeout") ||
            msg.contains("429") ||
            msg.contains("quota") ||
            msg.contains("rate") ||
            msg.contains("503") ||
            msg.contains("504") ||
            msg.contains("unavailable") ||
            msg.contains("overloaded") ||
            msg.contains("reset") ||
            msg.contains("network")
    }

    private fun friendlyError(t: Throwable): Exception {
        val msg = (t.message ?: "").lowercase()
        return when {
            isAppCheckFailure(t) ->
                VoiceAppCheckException("Could not translate voice automatically on this build. Tap Speak / Type below to translate.")
            msg.contains("timeout") || msg.contains("network") || msg.contains("unavailable") ->
                IllegalStateException("Network is slow right now. Please try again or send the original voice note.")
            else -> IllegalStateException(t.localizedMessage ?: "Voice translation failed.")
        }
    }
}
