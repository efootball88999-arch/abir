package com.example.ai

import android.util.Log
import android.util.LruCache
import com.example.settings.ChatTranslateLanguage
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

private const val TAG = "ChatAiTranslator"
private const val PRIMARY_TIMEOUT_MS = 6_000L
private const val FALLBACK_TIMEOUT_MS = 12_000L
private const val MAX_CACHE_ENTRIES = 300
private const val APP_CHECK_BYPASS_MS = 15 * 60 * 1000L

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
 * Fast multi-language chat translator combining Firebase AI Logic (Gemini)
 * with automatic real on-device Google ML Kit Translation fallback.
 * Guarantees accurate translation without ever exposing App Check token errors
 * on reinstalled or sideloaded APKs.
 */
object ChatAiTranslator {

    private val cache = object : LruCache<String, String>(MAX_CACHE_ENTRIES) {}

    @Volatile
    private var appCheckBypassUntilMs: Long = 0L

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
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
                    "Fast chat translator. Auto-detect input language (including Banglish/romanized text). " +
                        "Translate naturally into the target language keeping emojis, names, links, and numbers. " +
                        "Output ONLY the translated text."
                )
            }
        )

    private val primaryModel by lazy {
        createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val fallbackModel by lazy {
        createModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    suspend fun warmUp() {
        withContext(Dispatchers.IO) {
            try {
                if (System.currentTimeMillis() >= appCheckBypassUntilMs) {
                    primaryModel
                }
            } catch (e: Exception) {
                Log.w(TAG, "Warm-up skipped", e)
            }
        }
    }

    fun isAppCheckError(e: Throwable): Boolean {
        val msg = generateSequence<Throwable>(e) { it.cause }
            .joinToString(" ") { it.message.orEmpty() }
            .lowercase()
        return "app check" in msg ||
            "appcheck" in msg ||
            "attestation" in msg ||
            "recaptcha" in msg ||
            ("403" in msg && "token" in msg)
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

    suspend fun translateForChat(
        text: String,
        targetLang: ChatTranslateLanguage
    ): Result<String> {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) {
            return Result.failure(IllegalArgumentException("Empty message"))
        }

        // Fast path: emoji, numbers, or punctuation only need zero round-trip.
        if (cleaned.none { it.isLetter() }) {
            return Result.success(cleaned)
        }

        // Fast path: repeated phrase cache (<1ms).
        val cacheKey = "${targetLang.code}|$cleaned"
        synchronized(cache) {
            cache.get(cacheKey)?.let { return Result.success(it) }
        }

        return withContext(Dispatchers.IO) {
            val shouldTryCloud = System.currentTimeMillis() >= appCheckBypassUntilMs
            if (shouldTryCloud) {
                val prompt = "${targetLang.englishName}: $cleaned"
                try {
                    val translated = runTranslation(prompt)
                    if (translated.isNotBlank()) {
                        synchronized(cache) { cache.put(cacheKey, translated) }
                        return@withContext Result.success(translated)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (isAppCheckError(e)) {
                        // Bypass failing App Check calls for 15 minutes so translations stay instant.
                        appCheckBypassUntilMs = System.currentTimeMillis() + APP_CHECK_BYPASS_MS
                        Log.w(TAG, "Cloud AI App Check rejected (${appCheckDiagnosticSummary()}); switching seamlessly to on-device ML Kit.")
                    } else {
                        Log.w(TAG, "Cloud translation failed; switching to on-device ML Kit.", e)
                    }
                }
            }

            // Seamless real on-device ML Kit translation (never leaks App Check errors).
            val localResult = OnDeviceMlKitTranslator.translate(
                text = cleaned,
                targetLangCode = targetLang.code
            )
            localResult.onSuccess { translated ->
                synchronized(cache) { cache.put(cacheKey, translated) }
            }
            localResult
        }
    }

    private suspend fun runTranslation(prompt: String): String {
        val block: suspend (GenerativeModel) -> String = { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                }
            }
            sb.toString().trim()
        }
        return runWithFallback(block)
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary translator timed out; trying secondary", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary translator hit transient error; trying secondary", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }
}
