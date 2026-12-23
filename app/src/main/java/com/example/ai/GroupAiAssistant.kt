package com.example.ai

import android.util.Log
import com.example.group.GroupCodecPrefixes
import com.example.model.ChatMessage
import com.example.settings.ChatTranslateLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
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
import org.json.JSONObject

private const val TAG = "GroupAiAssistant"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

data class SpamCheckResult(
    val riskLevel: String, // "SAFE", "CAUTION", "SUSPICIOUS"
    val reason: String,
    val recommendation: String
)

/**
 * Smart Group Chat AI powered exclusively by Firebase AI Logic (`Firebase.ai`).
 * Uses `gemini-4-hydrogen` (ThinkingLevel.LOW) primary with transient-only failover
 * to `gemini-3.5-flash-lite` (ThinkingLevel.MINIMAL).
 */
object GroupAiAssistant {

    private fun createTextModel(modelName: String, level: ThinkingLevel, systemPrompt: String): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = 0.3f
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content { text(systemPrompt) }
        )

    private fun createJsonModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        systemPrompt: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            temperature = 0.2f
            maxOutputTokens = 4096
            responseMimeType = "application/json"
            responseSchema = schema
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content { text(systemPrompt) }
    )

    private val generalSystemPrompt =
        "You are a helpful, concise group chat AI assistant supporting Bengali, English, and Banglish. " +
            "Respond clearly in the user's requested language with crisp bullet points when helpful. " +
            "Never invent messages that were not provided."

    private val primaryGeneral by lazy { createTextModel(PRIMARY_MODEL, ThinkingLevel.LOW, generalSystemPrompt) }
    private val fallbackGeneral by lazy { createTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, generalSystemPrompt) }

    private val replySchema = Schema.obj(
        mapOf(
            "replies" to Schema.array(
                items = Schema.string("Short natural reply suggestion under 12 words")
            )
        )
    )
    private val primaryReplies by lazy {
        createJsonModel(
            PRIMARY_MODEL, ThinkingLevel.LOW, replySchema,
            "Generate 3 brief, natural, context-aware quick reply suggestions for a group chat."
        )
    }
    private val fallbackReplies by lazy {
        createJsonModel(
            FALLBACK_MODEL, ThinkingLevel.MINIMAL, replySchema,
            "Generate 3 brief, natural, context-aware quick reply suggestions for a group chat."
        )
    }

    private val tasksSchema = Schema.obj(
        mapOf(
            "tasks" to Schema.array(
                items = Schema.string("Actionable to-do item with owner or deadline if mentioned")
            )
        )
    )
    private val primaryTasks by lazy {
        createJsonModel(
            PRIMARY_MODEL, ThinkingLevel.LOW, tasksSchema,
            "Extract concrete, actionable to-do items from a group chat conversation."
        )
    }
    private val fallbackTasks by lazy {
        createJsonModel(
            FALLBACK_MODEL, ThinkingLevel.MINIMAL, tasksSchema,
            "Extract concrete, actionable to-do items from a group chat conversation."
        )
    }

    private val spamSchema = Schema.obj(
        mapOf(
            "riskLevel" to Schema.enumeration(listOf("SAFE", "CAUTION", "SUSPICIOUS")),
            "reason" to Schema.string("Short plain-language explanation"),
            "recommendation" to Schema.string("Short advice for group members")
        )
    )
    private val primarySpam by lazy {
        createJsonModel(
            PRIMARY_MODEL, ThinkingLevel.LOW, spamSchema,
            "Analyze a single chat message for phishing links, scams, spam, or suspicious social engineering."
        )
    }
    private val fallbackSpam by lazy {
        createJsonModel(
            FALLBACK_MODEL, ThinkingLevel.MINIMAL, spamSchema,
            "Analyze a single chat message for phishing links, scams, spam, or suspicious social engineering."
        )
    }

    private fun isTransientError(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || "appcheck" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun streamWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: String
    ): String {
        val run: suspend (GenerativeModel) -> String = { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                chunk.text?.let { if (it.isNotEmpty()) sb.append(it) }
            }
            sb.toString().trim()
        }
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { run(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; trying fallback", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientError(e)) throw e
            Log.w(TAG, "Primary model hit transient error; trying fallback", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { run(fallback) }
    }

    private fun buildTranscript(messages: List<ChatMessage>, maxMessages: Int = 60): String {
        val filtered = messages
            .filter { !it.deleted && !GroupCodecPrefixes.isHiddenControlMessage(it.text) }
            .takeLast(maxMessages)
        return filtered.joinToString("\n") { msg ->
            val body = TextTranslationPair.readableText(msg.text).take(300)
            val prefix = when (msg.messageType) {
                "voice" -> "[Voice] "
                "image" -> "[Photo] "
                "video" -> "[Video] "
                "poll" -> "[Poll] "
                "file", "document" -> "[File: ${msg.fileName}] "
                else -> ""
            }
            "${msg.senderName.ifBlank { "Member" }}: $prefix$body"
        }
    }

    suspend fun summarizeConversation(
        messages: List<ChatMessage>,
        targetLang: ChatTranslateLanguage
    ): Result<String> = withContext(Dispatchers.IO) {
        val transcript = buildTranscript(messages, maxMessages = 80)
        if (transcript.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Not enough messages to summarize yet."))
        }
        val prompt = """
            Summarize this group chat conversation in ${targetLang.englishName} (${targetLang.nativeLabel}).
            Include:
            1) Short Overview (2 sentences)
            2) Key Highlights & Decisions (bullet points)
            3) Important Discussions to Follow Up
            Conversation:
            $transcript
        """.trimIndent()
        runCatching {
            val out = streamWithFallback(primaryGeneral, fallbackGeneral, prompt)
            out.ifBlank { throw IllegalStateException("AI returned an empty summary.") }
        }
    }

    suspend fun summarizeUnread(
        unreadMessages: List<ChatMessage>,
        targetLang: ChatTranslateLanguage
    ): Result<String> = withContext(Dispatchers.IO) {
        val transcript = buildTranscript(unreadMessages, maxMessages = 50)
        if (transcript.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("You're all caught up — no unread messages."))
        }
        val prompt = """
            Give a crisp catch-up summary of these unread group messages in ${targetLang.englishName} (${targetLang.nativeLabel}).
            Highlight mentions, decisions, questions needing an answer, and key updates.
            Unread messages:
            $transcript
        """.trimIndent()
        runCatching {
            streamWithFallback(primaryGeneral, fallbackGeneral, prompt)
                .ifBlank { throw IllegalStateException("AI returned an empty summary.") }
        }
    }

    suspend fun findKeyInfo(
        messages: List<ChatMessage>,
        targetLang: ChatTranslateLanguage
    ): Result<String> = withContext(Dispatchers.IO) {
        val transcript = buildTranscript(messages, maxMessages = 80)
        if (transcript.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("No conversation content to analyze."))
        }
        val prompt = """
            Extract all important facts from this group chat in ${targetLang.englishName} (${targetLang.nativeLabel}).
            Group into short sections if present: Dates/Times, Locations, Links, Decisions, Numbers/Amounts, Deadlines.
            Skip sections with nothing found.
            Conversation:
            $transcript
        """.trimIndent()
        runCatching {
            streamWithFallback(primaryGeneral, fallbackGeneral, prompt)
                .ifBlank { throw IllegalStateException("No key info returned.") }
        }
    }

    suspend fun extractTasks(
        messages: List<ChatMessage>,
        targetLang: ChatTranslateLanguage
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        val transcript = buildTranscript(messages, maxMessages = 60)
        if (transcript.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("No messages available to extract tasks."))
        }
        val prompt = "Extract concrete to-do list tasks from this group chat, written in ${targetLang.englishName}.\n$transcript"
        runCatching {
            val raw = streamWithFallback(primaryTasks, fallbackTasks, prompt)
            val arr = JSONObject(raw).optJSONArray("tasks") ?: return@runCatching emptyList()
            (0 until arr.length()).mapNotNull { arr.optString(it).trim().takeIf(String::isNotBlank) }
        }
    }

    suspend fun suggestSmartReplies(
        recentMessages: List<ChatMessage>,
        targetLang: ChatTranslateLanguage
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        val transcript = buildTranscript(recentMessages, maxMessages = 12)
        if (transcript.isBlank()) {
            return@withContext Result.success(emptyList())
        }
        val prompt = "Suggest 3 short, friendly, natural replies in ${targetLang.englishName} to the latest message.\n$transcript"
        runCatching {
            val raw = streamWithFallback(primaryReplies, fallbackReplies, prompt)
            val arr = JSONObject(raw).optJSONArray("replies") ?: return@runCatching emptyList()
            (0 until arr.length()).mapNotNull { arr.optString(it).trim().takeIf(String::isNotBlank) }.take(3)
        }
    }

    suspend fun polishText(
        draft: String,
        targetLang: ChatTranslateLanguage
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleaned = draft.trim()
        if (cleaned.isBlank()) return@withContext Result.failure(IllegalArgumentException("Type a message first."))
        val prompt = """
            Fix spelling, grammar, and clarity of the following chat message while keeping its exact meaning and friendly tone.
            Keep the same language (Bengali, English, or Banglish unless clearly mixed with ${targetLang.englishName}).
            Return ONLY the improved message text with no quotes or explanation:
            $cleaned
        """.trimIndent()
        runCatching {
            streamWithFallback(primaryGeneral, fallbackGeneral, prompt)
                .trim().removeSurrounding("\"").ifBlank { cleaned }
        }
    }

    suspend fun summarizeVoiceTranscript(
        transcript: String,
        targetLang: ChatTranslateLanguage
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleaned = transcript.trim()
        if (cleaned.isBlank()) return@withContext Result.failure(IllegalArgumentException("No voice transcript available."))
        val prompt = "Summarize this voice message transcript in 1-2 short bullet points in ${targetLang.englishName}:\n$cleaned"
        runCatching {
            streamWithFallback(primaryGeneral, fallbackGeneral, prompt)
                .ifBlank { throw IllegalStateException("Empty voice summary.") }
        }
    }

    suspend fun checkSpamOrSuspicious(text: String): Result<SpamCheckResult> = withContext(Dispatchers.IO) {
        val cleaned = TextTranslationPair.readableText(text).trim()
        if (cleaned.isBlank()) return@withContext Result.failure(IllegalArgumentException("Empty message."))
        val prompt = "Evaluate this group chat message for spam, phishing, scams, or suspicious links:\n\"\"\"$cleaned\"\"\""
        runCatching {
            val raw = streamWithFallback(primarySpam, fallbackSpam, prompt)
            val obj = JSONObject(raw)
            SpamCheckResult(
                riskLevel = obj.optString("riskLevel", "SAFE"),
                reason = obj.optString("reason", "No suspicious patterns detected."),
                recommendation = obj.optString("recommendation", "Looks normal.")
            )
        }
    }
}
