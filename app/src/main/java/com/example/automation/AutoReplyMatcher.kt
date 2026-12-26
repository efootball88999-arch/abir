package com.example.automation

import android.util.Log
import com.example.ai.ChatAiTranslator
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private const val MATCHER_TAG = "AutoReplyMatcher"

/**
 * Multi-tier Smart Auto Reply matching engine:
 *  1) Exact Match (case-insensitive, Unicode/zero-width stripped)
 *  2) Banglish/Bengali/English Canonical + Keyword + Typo-Tolerant Fuzzy Match
 *  3) Real Firebase AI Logic Semantic Matching (Gemini 3.5 Flash-Lite -> Hydrogen fallback)
 *  4) Preset Status Mode (Busy / Sleeping / In Meeting)
 *  5) Default Fallback Reply
 */
object AutoReplyMatcher {

    private val banglishTokens = mapOf(
        "hlw" to "hi", "hlo" to "hi", "helo" to "hi", "hello" to "hi", "hii" to "hi",
        "hey" to "hi", "hy" to "hi", "হাই" to "hi", "হ্যালো" to "hi", "হেলো" to "hi",
        "salam" to "salam", "assalamu" to "salam", "slm" to "salam", "সালাম" to "salam",
        "kmn" to "how", "kemon" to "how", "kmon" to "how", "কেমন" to "how",
        "aso" to "are", "acho" to "are", "achho" to "are", "আছো" to "are", "আছেন" to "are", "asen" to "are",
        "valo" to "good", "bhalo" to "good", "ভালো" to "good", "fine" to "good",
        "kothay" to "where", "kothai" to "where", "kotay" to "where", "কোথায়" to "where", "কোথায়" to "where", "where" to "where", "wer" to "where",
        "ki" to "what", "kee" to "what", "কি" to "what", "কী" to "what", "what" to "what", "wyd" to "what doing",
        "korcho" to "doing", "korteso" to "doing", "korso" to "doing", "korchho" to "doing", "করছো" to "doing", "করছেন" to "doing", "doing" to "doing",
        "busy" to "busy", "besto" to "busy", "bizi" to "busy", "ব্যস্ত" to "busy", "বেস্ত" to "busy",
        "ekhon" to "now", "ekhn" to "now", "এখন" to "now",
        "gn" to "good night", "goodnight" to "good night", "subho" to "good", "ratri" to "night", "শুভ" to "good", "রাত্রি" to "night",
        "gm" to "good morning", "morning" to "morning", "সকাল" to "morning",
        "tumi" to "you", "tui" to "you", "apni" to "you", "তুমি" to "you", "আপনি" to "you", "u" to "you", "r" to "are"
    )

    private val semanticSchema = Schema.obj(
        properties = mapOf(
            "matchedRuleId" to Schema.string(description = "Exact id of the best matching rule, or empty string if none match."),
            "confidence" to Schema.double(description = "Confidence score between 0.0 and 1.0"),
            "reason" to Schema.string(description = "Short reason for match")
        )
    )

    private fun buildSemanticModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = 0.0f
                maxOutputTokens = 512
                responseMimeType = "application/json"
                responseSchema = semanticSchema
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You match incoming chat messages (Bengali, English, or Banglish with typos/slang/different phrasing) " +
                        "to the user's highest-priority matching auto-reply rule. " +
                        "Return the exact rule id ONLY when the meaning genuinely matches (>= 0.65 confidence). " +
                        "Otherwise return an empty string for matchedRuleId."
                )
            }
        )

    private val primaryAiModel by lazy {
        buildSemanticModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val fallbackAiModel by lazy {
        buildSemanticModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    fun normalize(raw: String): String {
        val cleaned = raw
            .replace(Regex("[\\u200B\\u200C\\u200D\\uFEFF]"), "")
            .lowercase()
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        // Collapse excessive repeated Latin characters ("heloooo" -> "helo")
        return cleaned.replace(Regex("([a-z])\\1{2,}"), "$1$1")
    }

    fun canonicalize(raw: String): String {
        val norm = normalize(raw)
        if (norm.isBlank()) return ""
        return norm.split(" ")
            .mapNotNull { token ->
                val t = token.trim()
                if (t.isEmpty()) null else banglishTokens[t] ?: t
            }
            .joinToString(" ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = i - 1
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + cost)
                prev = temp
            }
        }
        return dp[b.length]
    }

    private fun similarity(a: String, b: String): Float {
        if (a.isBlank() || b.isBlank()) return 0f
        if (a == b) return 1f
        val maxLen = max(a.length, b.length)
        if (abs(a.length - b.length) > maxLen * 0.5f) return 0f
        return (1f - levenshtein(a, b).toFloat() / maxLen.toFloat()).coerceIn(0f, 1f)
    }

    suspend fun match(
        incomingText: String,
        rules: List<AutoReplyRule>,
        config: AutoReplyConfig,
        chatId: String = "",
        senderId: String = "",
        allowAiSemantic: Boolean = true
    ): AutoReplyMatchResult? {
        val cleanIncoming = incomingText.trim()
        if (cleanIncoming.isBlank()) return null

        val normIn = normalize(cleanIncoming)
        val canonIn = canonicalize(cleanIncoming)
        val inTokens = canonIn.split(" ").filter { it.isNotBlank() }.toSet()

        val applicableRules = rules
            .filter { rule ->
                rule.enabled &&
                    rule.replyText.isNotBlank() &&
                    (rule.targetChatIds.isEmpty() ||
                        chatId.isBlank() ||
                        chatId in rule.targetChatIds ||
                        (senderId.isNotBlank() && senderId in rule.targetChatIds))
            }
            .sortedByDescending { it.priority }

        // Pass 1: Exact match (highest priority first)
        for (rule in applicableRules) {
            for (trigger in rule.triggers) {
                val normT = normalize(trigger)
                if (normT.isBlank()) continue
                if (normIn == normT) {
                    return AutoReplyMatchResult(
                        rule = rule,
                        replyText = rule.replyText,
                        method = "exact",
                        confidence = 1.0f,
                        matchedLabel = rule.title
                    )
                }
            }
        }

        // Pass 2: Keyword + Banglish Canonical + Typo-tolerant Fuzzy match
        var bestFuzzy: AutoReplyMatchResult? = null
        for (rule in applicableRules) {
            if (rule.matchModeEnum() == AutoReplyMatchMode.EXACT) continue
            for (trigger in rule.triggers) {
                val normT = normalize(trigger)
                val canonT = canonicalize(trigger)
                if (normT.isBlank()) continue

                if (canonIn == canonT && canonT.isNotBlank()) {
                    return AutoReplyMatchResult(
                        rule = rule,
                        replyText = rule.replyText,
                        method = "fuzzy_banglish",
                        confidence = 0.96f,
                        matchedLabel = rule.title
                    )
                }

                if (normIn.contains(normT) || (canonT.length >= 3 && canonIn.contains(canonT))) {
                    return AutoReplyMatchResult(
                        rule = rule,
                        replyText = rule.replyText,
                        method = "keyword",
                        confidence = 0.90f,
                        matchedLabel = rule.title
                    )
                }

                val tTokens = canonT.split(" ").filter { it.isNotBlank() }.toSet()
                val tokenOverlap = if (tTokens.isNotEmpty() && inTokens.isNotEmpty()) {
                    tTokens.intersect(inTokens).size.toFloat() / tTokens.size.toFloat()
                } else 0f
                val sim = max(similarity(normIn, normT), similarity(canonIn, canonT))
                val score = max(sim, if (tTokens.size >= 2) tokenOverlap * 0.88f else 0f)
                if (score >= 0.72f) {
                    val candidate = AutoReplyMatchResult(
                        rule = rule,
                        replyText = rule.replyText,
                        method = "fuzzy_banglish",
                        confidence = score,
                        matchedLabel = rule.title
                    )
                    if (bestFuzzy == null ||
                        rule.priority > (bestFuzzy.rule?.priority ?: 0) ||
                        (rule.priority == (bestFuzzy.rule?.priority ?: 0) && score > bestFuzzy.confidence)
                    ) {
                        bestFuzzy = candidate
                    }
                }
            }
        }
        if (bestFuzzy != null) return bestFuzzy

        // Pass 3: Real Firebase AI Logic Semantic Match (Gemini) for SMART_AI rules
        val aiCandidates = applicableRules.filter { it.matchModeEnum() == AutoReplyMatchMode.SMART_AI }
        if (allowAiSemantic && config.aiSemanticEnabled && aiCandidates.isNotEmpty() && !ChatAiTranslator.isCloudBypassed()) {
            val aiResult = runAiSemanticMatch(cleanIncoming, aiCandidates)
            if (aiResult != null) return aiResult
        }

        // Pass 4: Preset Status Mode (Busy / Sleeping / In Meeting)
        val preset = config.presetEnum()
        when (preset) {
            AutoReplyPresetMode.BUSY -> if (config.busyReplyText.isNotBlank()) {
                return AutoReplyMatchResult(
                    rule = null,
                    replyText = config.busyReplyText,
                    method = "preset_busy",
                    confidence = 1f,
                    matchedLabel = "Busy Mode"
                )
            }
            AutoReplyPresetMode.SLEEPING -> if (config.sleepingReplyText.isNotBlank()) {
                return AutoReplyMatchResult(
                    rule = null,
                    replyText = config.sleepingReplyText,
                    method = "preset_sleeping",
                    confidence = 1f,
                    matchedLabel = "Sleeping Mode"
                )
            }
            AutoReplyPresetMode.MEETING -> if (config.meetingReplyText.isNotBlank()) {
                return AutoReplyMatchResult(
                    rule = null,
                    replyText = config.meetingReplyText,
                    method = "preset_meeting",
                    confidence = 1f,
                    matchedLabel = "Meeting Mode"
                )
            }
            AutoReplyPresetMode.NORMAL -> Unit
        }

        // Pass 5: Default Auto Reply
        if (config.defaultReplyEnabled && config.defaultReplyText.isNotBlank()) {
            return AutoReplyMatchResult(
                rule = null,
                replyText = config.defaultReplyText,
                method = "default",
                confidence = 0.5f,
                matchedLabel = "Default Reply"
            )
        }

        return null
    }

    private suspend fun runAiSemanticMatch(
        incomingText: String,
        rules: List<AutoReplyRule>
    ): AutoReplyMatchResult? {
        val rulesBlock = rules.take(25).joinToString("\n") { r ->
            "- id=\"${r.id}\" priority=${r.priority} title=\"${r.title}\" examples=${r.triggers.take(6).joinToString(" | ")}"
        }
        val prompt = """
            Incoming message: "$incomingText"
            Available auto-reply rules (sorted by priority):
            $rulesBlock
            Pick the best semantically matching rule id (handles Bangla, English, Banglish, typos, paraphrases).
        """.trimIndent()

        val jsonStr = try {
            withTimeout(5_000L) {
                primaryAiModel.generateContent(prompt).text.orEmpty()
            }
        } catch (e: TimeoutCancellationException) {
            try {
                withTimeout(7_000L) {
                    fallbackAiModel.generateContent(prompt).text.orEmpty()
                }
            } catch (e2: CancellationException) {
                throw e2
            } catch (e2: Exception) {
                Log.w(MATCHER_TAG, "Fallback AI match failed", e2)
                return null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (ChatAiTranslator.isAppCheckError(e)) {
                ChatAiTranslator.markAppCheckRejected(MATCHER_TAG)
            }
            Log.w(MATCHER_TAG, "AI semantic match skipped", e)
            return null
        }

        if (jsonStr.isBlank()) return null
        return try {
            val obj = JSONObject(jsonStr)
            val matchedId = obj.optString("matchedRuleId").trim()
            val confidence = obj.optDouble("confidence", 0.0).toFloat()
            if (matchedId.isBlank() || confidence < 0.65f) return null
            val matchedRule = rules.firstOrNull { it.id == matchedId } ?: return null
            AutoReplyMatchResult(
                rule = matchedRule,
                replyText = matchedRule.replyText,
                method = "ai_semantic",
                confidence = confidence,
                matchedLabel = matchedRule.title
            )
        } catch (e: Exception) {
            Log.w(MATCHER_TAG, "Failed to parse AI semantic JSON", e)
            null
        }
    }
}
