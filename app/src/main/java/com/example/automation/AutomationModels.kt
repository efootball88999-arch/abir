package com.example.automation

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

enum class ScheduledMessageStatus(val raw: String, val label: String) {
    PENDING("pending", "Pending"),
    SENDING("sending", "Sending"),
    SENT("sent", "Sent"),
    FAILED("failed", "Failed"),
    PAUSED("paused", "Paused");

    companion object {
        fun fromRaw(raw: String?): ScheduledMessageStatus =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

enum class RecurrenceRule(val raw: String, val label: String) {
    ONCE("once", "Once"),
    DAILY("daily", "Daily"),
    WEEKLY("weekly", "Weekly"),
    MONTHLY("monthly", "Monthly"),
    CUSTOM("custom", "Custom");

    companion object {
        fun fromRaw(raw: String?): RecurrenceRule =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: ONCE
    }
}

enum class AutoReplyMatchMode(val raw: String, val label: String) {
    EXACT("exact", "Exact"),
    KEYWORD("keyword", "Keyword"),
    SMART_AI("smart_ai", "Smart AI");

    companion object {
        fun fromRaw(raw: String?): AutoReplyMatchMode =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: SMART_AI
    }
}

enum class AutoReplyScope(val raw: String, val label: String) {
    EVERYONE("everyone", "Everyone"),
    CONTACTS_ONLY("contacts_only", "Contacts Only"),
    SELECTED_CHATS("selected_chats", "Selected Only");

    companion object {
        fun fromRaw(raw: String?): AutoReplyScope =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: EVERYONE
    }
}

enum class AutoReplyPresetMode(val raw: String, val label: String, val emoji: String) {
    NORMAL("normal", "Normal", "🤖"),
    BUSY("busy", "Busy", "💼"),
    SLEEPING("sleeping", "Sleeping", "😴"),
    MEETING("meeting", "In Meeting", "📅");

    companion object {
        fun fromRaw(raw: String?): AutoReplyPresetMode =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: NORMAL
    }
}

@Keep
@IgnoreExtraProperties
data class ScheduledMessageRecord(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val uniqueMessageId: String = UUID.randomUUID().toString().replace("-", "").take(24),
    val targetChatIds: List<String> = emptyList(),
    val targetChatTitles: List<String> = emptyList(),
    val text: String = "",
    val messageType: String = "text",
    val mediaBase64: String = "",
    val thumbBase64: String = "",
    val mediaMimeType: String = "",
    val fileName: String = "",
    val fileSizeBytes: Long = 0L,
    val localMediaUri: String = "",
    val scheduledAtMs: Long = 0L,
    val timeZoneId: String = TimeZone.getDefault().id,
    val recurrence: String = RecurrenceRule.ONCE.raw,
    val customIntervalHours: Int = 24,
    val status: String = ScheduledMessageStatus.PENDING.raw,
    val retryCount: Int = 0,
    val maxRetries: Int = 3,
    val sentCount: Int = 0,
    val lastSentAtMs: Long = 0L,
    val lastError: String = "",
    val createdByName: String = "",
    val secretChatAllowed: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun statusEnum(): ScheduledMessageStatus = ScheduledMessageStatus.fromRaw(status)
    fun recurrenceEnum(): RecurrenceRule = RecurrenceRule.fromRaw(recurrence)

    fun formattedScheduleTime(): String {
        if (scheduledAtMs <= 0L) return "Not set"
        return try {
            val tz = TimeZone.getTimeZone(timeZoneId.ifBlank { TimeZone.getDefault().id })
            val fmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
            fmt.timeZone = tz
            "${fmt.format(Date(scheduledAtMs))} (${tz.id.substringAfterLast('/')})"
        } catch (_: Exception) {
            SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(scheduledAtMs))
        }
    }

    fun computeNextOccurrenceMs(fromMs: Long = System.currentTimeMillis()): Long {
        val tz = runCatching { TimeZone.getTimeZone(timeZoneId) }.getOrDefault(TimeZone.getDefault())
        val base = maxOf(scheduledAtMs, fromMs)
        val cal = Calendar.getInstance(tz).apply { timeInMillis = base }
        return when (recurrenceEnum()) {
            RecurrenceRule.ONCE -> 0L
            RecurrenceRule.DAILY -> {
                cal.add(Calendar.DAY_OF_YEAR, 1)
                cal.timeInMillis
            }
            RecurrenceRule.WEEKLY -> {
                cal.add(Calendar.WEEK_OF_YEAR, 1)
                cal.timeInMillis
            }
            RecurrenceRule.MONTHLY -> {
                cal.add(Calendar.MONTH, 1)
                cal.timeInMillis
            }
            RecurrenceRule.CUSTOM -> {
                val hrs = customIntervalHours.coerceIn(1, 8760)
                cal.add(Calendar.HOUR_OF_DAY, hrs)
                cal.timeInMillis
            }
        }
    }
}

@Keep
@IgnoreExtraProperties
data class AutoReplyRule(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val title: String = "",
    val triggers: List<String> = emptyList(),
    val replyText: String = "",
    val matchMode: String = AutoReplyMatchMode.SMART_AI.raw,
    val priority: Int = 50,
    val enabled: Boolean = true,
    val cooldownSeconds: Int = 60,
    val targetChatIds: List<String> = emptyList(),
    val scope: String = AutoReplyScope.EVERYONE.raw,
    val hitCount: Int = 0,
    val lastTriggeredAtMs: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun matchModeEnum(): AutoReplyMatchMode = AutoReplyMatchMode.fromRaw(matchMode)
    fun scopeEnum(): AutoReplyScope = AutoReplyScope.fromRaw(scope)
}

@Keep
@IgnoreExtraProperties
data class AutoReplyConfig(
    val ownerId: String = "",
    val enabled: Boolean = false,
    val activeUntilMs: Long = 0L,
    val presetMode: String = AutoReplyPresetMode.NORMAL.raw,
    val busyReplyText: String = "আমি এখন একটু ব্যস্ত আছি, পরে কথা বলবো।",
    val sleepingReplyText: String = "আমি এখন ঘুমাচ্ছি। সকালে রিপ্লাই দেবো! 😴",
    val meetingReplyText: String = "আমি এখন একটি মিটিংয়ে আছি, শেষ হলে যোগাযোগ করবো।",
    val defaultReplyEnabled: Boolean = false,
    val defaultReplyText: String = "আপনার মেসেজটি পেয়েছি, একটু পর উত্তর দিচ্ছি।",
    val scope: String = AutoReplyScope.EVERYONE.raw,
    val allowedContactUids: List<String> = emptyList(),
    val globalCooldownSeconds: Int = 45,
    val aiSemanticEnabled: Boolean = true,
    val scheduledSendPermissionGranted: Boolean = true,
    val autoReplyPermissionGranted: Boolean = true,
    val allowInSecretChats: Boolean = false,
    val updatedAt: Timestamp? = null
) {
    fun presetEnum(): AutoReplyPresetMode = AutoReplyPresetMode.fromRaw(presetMode)
    fun scopeEnum(): AutoReplyScope = AutoReplyScope.fromRaw(scope)
    fun isCurrentlyActive(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!enabled || !autoReplyPermissionGranted) return false
        return activeUntilMs <= 0L || nowMs <= activeUntilMs
    }
}

@Keep
@IgnoreExtraProperties
data class AutoReplyHistoryItem(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val chatId: String = "",
    val chatTitle: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val incomingText: String = "",
    val incomingMessageId: String = "",
    val matchedRuleId: String = "",
    val matchedRuleTitle: String = "",
    val matchMethod: String = "",
    val sentReplyText: String = "",
    val status: String = "sent",
    val createdAt: Timestamp? = null
)

data class AutoReplyMatchResult(
    val rule: AutoReplyRule? = null,
    val replyText: String,
    val method: String,
    val confidence: Float,
    val matchedLabel: String
)

object AutomationDefaults {
    val supportedTimeZones: List<String> = listOf(
        "Asia/Dhaka",
        "Asia/Kolkata",
        "Asia/Dubai",
        "Asia/Riyadh",
        "Asia/Singapore",
        "Asia/Kuala_Lumpur",
        "Europe/London",
        "Europe/Paris",
        "America/New_York",
        "America/Los_Angeles",
        "UTC"
    ).let { list ->
        val dev = TimeZone.getDefault().id
        if (dev in list) list else listOf(dev) + list
    }

    fun exampleRules(ownerId: String): List<AutoReplyRule> = listOf(
        AutoReplyRule(
            ownerId = ownerId,
            title = "Greeting",
            triggers = listOf("Hi", "Hello", "Hey", "হাই", "হ্যালো", "hlw", "salam", "assalamu alaikum"),
            replyText = "Hello! How are you?",
            matchMode = AutoReplyMatchMode.SMART_AI.raw,
            priority = 90,
            enabled = true,
            cooldownSeconds = 60
        ),
        AutoReplyRule(
            ownerId = ownerId,
            title = "How are you?",
            triggers = listOf("How are you?", "how r u", "kemon aso", "kmn acho", "কেমন আছো?", "ভালো আছো?"),
            replyText = "I'm fine. What about you?",
            matchMode = AutoReplyMatchMode.SMART_AI.raw,
            priority = 85,
            enabled = true,
            cooldownSeconds = 60
        ),
        AutoReplyRule(
            ownerId = ownerId,
            title = "কোথায় আছো?",
            triggers = listOf("কোথায় আছো?", "কোথায় আছো", "kothay aso", "kothai acho", "where are you", "wer r u"),
            replyText = "আমি বাসায় আছি।",
            matchMode = AutoReplyMatchMode.SMART_AI.raw,
            priority = 80,
            enabled = true,
            cooldownSeconds = 90
        ),
        AutoReplyRule(
            ownerId = ownerId,
            title = "কি করছো?",
            triggers = listOf("কি করছো?", "কী করছো", "ki korcho", "ki korteso", "ki korso", "what are you doing", "wyd"),
            replyText = "তোমার সাথে কথা বলছি।",
            matchMode = AutoReplyMatchMode.SMART_AI.raw,
            priority = 75,
            enabled = true,
            cooldownSeconds = 90
        ),
        AutoReplyRule(
            ownerId = ownerId,
            title = "এখন ব্যস্ত আছো?",
            triggers = listOf("এখন ব্যস্ত আছো?", "ব্যস্ত নাকি", "busy aso", "ekhon busy", "are you busy", "busy?"),
            replyText = "না, বলো কী হয়েছে।",
            matchMode = AutoReplyMatchMode.SMART_AI.raw,
            priority = 70,
            enabled = true,
            cooldownSeconds = 90
        ),
        AutoReplyRule(
            ownerId = ownerId,
            title = "Good Night",
            triggers = listOf("Good Night", "gn", "goodnight", "শুভ রাত্রি", "subho ratri"),
            replyText = "Good Night! Take Care.",
            matchMode = AutoReplyMatchMode.SMART_AI.raw,
            priority = 85,
            enabled = true,
            cooldownSeconds = 120
        )
    )
}
