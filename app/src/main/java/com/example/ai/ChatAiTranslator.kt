package com.example.ai

import android.content.Context
import android.content.SharedPreferences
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
private const val PRIMARY_TIMEOUT_MS = 4_000L
private const val FALLBACK_TIMEOUT_MS = 6_000L
private const val MAX_CACHE_ENTRIES = 400
private const val APP_CHECK_BYPASS_MS = 60 * 60 * 1000L
private const val PREFS_NAME = "pip_ai_translate_prefs"
private const val KEY_BYPASS_UNTIL_MS = "app_check_bypass_until_ms"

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
 * Persists an App Check rejection cooldown across app restarts so reinstalled
 * or sideloaded APKs on any phone translate in seconds with zero token errors.
 */
object ChatAiTranslator {

    private val cache = object : LruCache<String, String>(MAX_CACHE_ENTRIES) {}

    @Volatile
    private var prefs: SharedPreferences? = null

    @Volatile
    private var appCheckBypassUntilMs: Long = 0L

    fun init(context: Context) {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        appCheckBypassUntilMs = sp.getLong(KEY_BYPASS_UNTIL_MS, 0L)
    }

    fun isCloudBypassed(): Boolean = System.currentTimeMillis() < appCheckBypassUntilMs

    fun markAppCheckRejected(source: String = TAG) {
        val until = System.currentTimeMillis() + APP_CHECK_BYPASS_MS
        appCheckBypassUntilMs = until
        prefs?.edit()?.putLong(KEY_BYPASS_UNTIL_MS, until)?.apply()
        Log.w(source, "Cloud AI App Check rejected (${appCheckDiagnosticSummary()}); bypassing cloud for 60m and using on-device ML Kit.")
    }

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
                    "You are an expert, natural chat translator supporting Bengali, English, Banglish (romanized Bengali written in English letters), Hindi, Arabic, and global languages. " +
                        "The user prompt specifies the exact TARGET language to translate into. " +
                        "Auto-detect the source language carefully, including informal Banglish with typos or shorthand (for example: 'Ami valo achi' = 'I am fine', 'kmn aso' = 'How are you?', 'tumi kothay' = 'Where are you?', 'kal dekha hobe' = 'See you tomorrow'). " +
                        "ALWAYS translate the TRUE intended meaning INTO the specified TARGET language. NEVER invert the direction, NEVER echo Banglish verbatim when targeting English or Bengali. " +
                        "Preserve emojis, names, links, and numbers. Output ONLY the final translated text with no quotes, labels, or explanations."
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
                if (!isCloudBypassed()) {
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
            "invalid token" in msg ||
            ("403" in msg && "token" in msg) ||
            "unauthenticated" in msg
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

    private fun cleanOutput(raw: String): String {
        var trimmed = raw.trim()
        // Strip accidental quotes or markdown wrappers returned by small models.
        if (trimmed.length >= 2 &&
            ((trimmed.first() == '"' && trimmed.last() == '"') ||
                (trimmed.first() == '“' && trimmed.last() == '”'))
        ) {
            trimmed = trimmed.substring(1, trimmed.length - 1).trim()
        }
        // Strip accidental leading "Translation:" or "<Language>:" prefix echoed by the model.
        trimmed = trimmed.replace(Regex("^(?:translation|translated text|output)\\s*:\\s*", RegexOption.IGNORE_CASE), "").trim()
        return trimmed
    }

    private fun isOutputInWrongScript(source: String, output: String, targetLang: ChatTranslateLanguage): Boolean {
        val sourceLetters = source.filter { it.isLetter() }
        val outputLetters = output.filter { it.isLetter() }
        if (outputLetters.isEmpty()) return false
        val srcBengali = sourceLetters.count { it in '\u0980'..'\u09FF' }
        val outBengali = outputLetters.count { it in '\u0980'..'\u09FF' }
        val outLatin = outputLetters.count { it in 'A'..'Z' || it in 'a'..'z' }
        val outArabic = outputLetters.count { it in '\u0600'..'\u06FF' }
        val outDevanagari = outputLetters.count { it in '\u0900'..'\u097F' }

        return when (targetLang) {
            ChatTranslateLanguage.EN -> {
                // If input had Bengali/Arabic/Devanagari and output is still mostly non-Latin, cloud inverted or echoed it.
                (srcBengali > 0 && outBengali >= outLatin) ||
                    (sourceLetters.any { it in '\u0600'..'\u06FF' } && outArabic >= outLatin) ||
                    (sourceLetters.any { it in '\u0900'..'\u097F' } && outDevanagari >= outLatin)
            }
            ChatTranslateLanguage.BN -> {
                // When targeting Bengali, output must contain Bengali characters (not stay in English).
                outBengali == 0 && outLatin > 0
            }
            ChatTranslateLanguage.HI -> outDevanagari == 0 && outLatin > 0
            ChatTranslateLanguage.AR, ChatTranslateLanguage.UR -> outArabic == 0 && outLatin > 0
            else -> false
        }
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
        val cacheKey = "v3|${targetLang.code}|$cleaned"
        synchronized(cache) {
            cache.get(cacheKey)?.let { return Result.success(it) }
        }

        return withContext(Dispatchers.IO) {
            val hasBengaliScript = cleaned.any { it in '\u0980'..'\u09FF' }
            val banglishDetected = !hasBengaliScript && looksLikeBanglish(cleaned)
            val explicitSourceHint = when {
                hasBengaliScript && targetLang != ChatTranslateLanguage.BN -> "from Bengali "
                banglishDetected -> "from Banglish (romanized Bengali) "
                cleaned.any { it in '\u0900'..'\u097F' } && targetLang != ChatTranslateLanguage.HI -> "from Hindi "
                cleaned.any { it in '\u0600'..'\u06FF' } && targetLang != ChatTranslateLanguage.AR && targetLang != ChatTranslateLanguage.UR -> "from Arabic "
                else -> ""
            }
            if (!isCloudBypassed()) {
                val banglishNote = if (banglishDetected) {
                    " Note: The text may be informal Banglish with phonetic spelling or typos. Interpret the true Bengali meaning first."
                } else {
                    ""
                }
                val prompt = "Translate the text inside the triple quotes ${explicitSourceHint}INTO ${targetLang.englishName} (${targetLang.nativeLabel})." +
                    "$banglishNote Output ONLY the ${targetLang.englishName} translation.\n\"\"\"$cleaned\"\"\""
                try {
                    val translated = cleanOutput(runTranslation(prompt))
                    if (translated.isNotBlank() && !isOutputInWrongScript(cleaned, translated, targetLang)) {
                        synchronized(cache) { cache.put(cacheKey, translated) }
                        return@withContext Result.success(translated)
                    } else if (translated.isNotBlank()) {
                        Log.w(TAG, "Cloud returned wrong script for target=${targetLang.code}; retrying with on-device ML Kit.")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (isAppCheckError(e)) {
                        markAppCheckRejected(TAG)
                    } else {
                        Log.w(TAG, "Cloud translation failed; switching to on-device ML Kit.", e)
                    }
                }
            }

            // Seamless real on-device ML Kit translation (zero token or App Check errors).
            val explicitSourceCode = when {
                hasBengaliScript && targetLang != ChatTranslateLanguage.BN -> "bn"
                cleaned.any { it in '\u0900'..'\u097F' } && targetLang != ChatTranslateLanguage.HI -> "hi"
                cleaned.any { it in '\u0600'..'\u06FF' } && targetLang != ChatTranslateLanguage.AR && targetLang != ChatTranslateLanguage.UR -> "ar"
                else -> null
            }
            val localResult = OnDeviceMlKitTranslator.translate(
                text = cleaned,
                targetLangCode = targetLang.code,
                sourceLangCode = explicitSourceCode
            )
            localResult.onSuccess { translated ->
                if (!isOutputInWrongScript(cleaned, translated, targetLang)) {
                    synchronized(cache) { cache.put(cacheKey, translated) }
                }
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
            if (isAppCheckError(e) || !isTransientFailure(e)) throw e
            Log.w(TAG, "Primary translator hit transient error; trying secondary", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private fun looksLikeBanglish(text: String): Boolean {
        val tokens = text.lowercase()
            .split(Regex("[^a-z]+"))
            .filter { it.length >= 2 }
        if (tokens.isEmpty()) return false
        return tokens.any { it in BANGLISH_MARKERS }
    }

    private val BANGLISH_MARKERS = setOf(
        "ami", "tumi", "apni", "amra", "tomra", "apnara", "valo", "bhalo", "achi", "acho", "achen",
        "aso", "ase", "kemon", "kmn", "kothay", "kothai", "khabar", "kheyecho", "khaicho", "korcho",
        "korso", "kori", "korbo", "korte", "jabo", "jabe", "jacchi", "asche", "aschi", "ashbo",
        "dekha", "hobe", "hoy", "hoche", "hocche", "bolbo", "bolo", "bolchi", "bolte", "shuno",
        "dorkar", "lagbe", "parbo", "pari", "parina", "parchina", "jano", "jani", "janina", "kisu",
        "kichu", "onek", "beshi", "ektu", "ekhon", "akhon", "kal", "kalke", "ajke", "aaj", "por",
        "pore", "age", "agey", "sathe", "shathe", "jonno", "theke", "kache", "baire", "basa",
        "basha", "bari", "taka", "kotha", "bhai", "vai", "apu", "baba", "maa", "bondhu", "dost",
        "tomar", "amar", "tar", "oder", "koto", "kobe", "keno", "kintu", "taile", "tahole", "thik"
    )
}
