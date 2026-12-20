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
private const val PRIMARY_TIMEOUT_MS = 8_000L
private const val FALLBACK_TIMEOUT_MS = 18_000L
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
 * Low-latency multi-language chat translator powered by Firebase AI Logic (Gemini).
 * Uses gemini-3.5-flash-lite with ThinkingLevel.MINIMAL as primary for near-instant
 * message translation, automatic failover to gemini-4-hydrogen (ThinkingLevel.LOW),
 * an in-memory LRU cache for repeated phrases, and a zero-latency pass-through for
 * emoji/number-only messages.
 */
object ChatAiTranslator {

    private val cache = object : LruCache<String, String>(MAX_CACHE_ENTRIES) {}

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
        // Ultra-fast model for interactive chat translation.
        createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val fallbackModel by lazy {
        // gemini-4-hydrogen requires LOW (MINIMAL throws HTTP 400).
        createModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    /**
     * Lazily initializes the primary model client ahead of time so the first Send is faster.
     */
    suspend fun warmUp() {
        withContext(Dispatchers.IO) {
            try {
                primaryModel
            } catch (e: Exception) {
                Log.w(TAG, "Warm-up skipped", e)
            }
        }
    }

    private fun isAppCheckError(e: Exception): Boolean {
        val msg = generateSequence<Throwable>(e) { it.cause }
            .joinToString(" ") { it.message.orEmpty() }
            .lowercase()
        return "app check" in msg || "appcheck" in msg || "attestation" in msg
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

        // Fast path: emoji, numbers, or punctuation only need zero AI round-trip.
        if (cleaned.none { it.isLetter() }) {
            return Result.success(cleaned)
        }

        // Fast path: repeated phrase cache (<1ms).
        val cacheKey = "${targetLang.code}|$cleaned"
        synchronized(cache) {
            cache.get(cacheKey)?.let { return Result.success(it) }
        }

        val prompt = "${targetLang.englishName}: $cleaned"
        return try {
            val translated = withContext(Dispatchers.IO) {
                runTranslationWithAppCheckRetry(prompt)
            }
            if (translated.isBlank()) {
                Result.failure(IllegalStateException("AI returned an empty translation."))
            } else {
                synchronized(cache) {
                    cache.put(cacheKey, translated)
                }
                Result.success(translated)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Chat translation timed out after fallback", e)
            Result.failure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Chat translation failed", e)
            val wrapped = if (isAppCheckError(e)) {
                val rootDetail = e.message?.trim().orEmpty().ifBlank { "Invalid token" }
                val diag = appCheckDiagnosticSummary()
                IllegalStateException(
                    "AI Translate App Check error [$diag]: $rootDetail",
                    e
                )
            } else {
                e
            }
            Result.failure(wrapped)
        }
    }

    private suspend fun runTranslationWithAppCheckRetry(prompt: String): String {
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
        return try {
            runWithFallback(block)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isAppCheckError(e)) {
                Log.w(TAG, "App Check error detected (${appCheckDiagnosticSummary()}): skipping forced refresh to avoid throttling.", e)
            }
            throw e
        }
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Fast primary translator timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Fast primary translator hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }
}
