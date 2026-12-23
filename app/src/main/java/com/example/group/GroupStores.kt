package com.example.group

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class GroupNotifMode(val label: String) {
    ALL("All Messages"),
    MENTIONS("Mentions Only"),
    REPLIES("Replies & Mentions"),
    ANNOUNCEMENTS("Announcements Only")
}

enum class GroupBubblePreset(val label: String) {
    NORMAL("Normal"),
    MODERN("Modern"),
    MINIMAL("Minimal"),
    CLASSIC("Classic")
}

data class ScheduledGroupMessage(
    val id: String = UUID.randomUUID().toString(),
    val chatId: String,
    val text: String,
    val scheduledAtMs: Long
)

data class GroupLocalPreferences(
    val notifMode: GroupNotifMode = GroupNotifMode.ALL,
    val muteUntilMs: Long = 0L,
    val mutedMemberUids: Set<String> = emptySet(),
    val hideNotificationPreview: Boolean = false,
    val customSoundName: String = "Default",
    val priorityHigh: Boolean = true,
    val bubblePreset: GroupBubblePreset = GroupBubblePreset.MODERN,
    val fontScale: Float = 1.0f,
    val dataSaverEnabled: Boolean = false,
    val autoDownloadPhotos: Boolean = true,
    val autoDownloadVideos: Boolean = false,
    val autoDownloadFiles: Boolean = false,
    val themeAccentHex: String = ""
)

/**
 * Local persistent store for per-group drafts, scheduled messages, bookmarks,
 * favourite media, unread dividers, smart notifications, personalization overrides,
 * and data-saver/cache settings.
 */
object GroupStores {
    private const val PREFS_NAME = "pipvoice_group_store_v1"

    @Volatile
    private var prefs: SharedPreferences? = null

    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    private fun sp(context: Context): SharedPreferences {
        return prefs ?: synchronized(this) {
            prefs ?: context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .also { prefs = it }
        }
    }

    private fun bump() {
        _revision.value = System.currentTimeMillis()
    }

    // --- Auto-Saved Drafts ---
    fun getDraft(context: Context, chatId: String): String =
        if (chatId.isBlank()) "" else sp(context).getString("draft_$chatId", "").orEmpty()

    fun saveDraft(context: Context, chatId: String, text: String) {
        if (chatId.isBlank()) return
        val editor = sp(context).edit()
        if (text.isBlank()) editor.remove("draft_$chatId") else editor.putString("draft_$chatId", text)
        editor.apply()
    }

    fun clearDraft(context: Context, chatId: String) {
        if (chatId.isBlank()) return
        sp(context).edit().remove("draft_$chatId").apply()
    }

    // --- Unread Divider Anchor ---
    fun getLastSeenMessageTimeMs(context: Context, chatId: String): Long =
        if (chatId.isBlank()) 0L else sp(context).getLong("last_seen_$chatId", 0L)

    fun setLastSeenMessageTimeMs(context: Context, chatId: String, timeMs: Long) {
        if (chatId.isBlank() || timeMs <= 0L) return
        val prev = getLastSeenMessageTimeMs(context, chatId)
        if (timeMs > prev) {
            sp(context).edit().putLong("last_seen_$chatId", timeMs).apply()
        }
    }

    // --- Bookmarked Messages & Favourite Media ---
    fun getBookmarks(context: Context, chatId: String): Set<String> =
        sp(context).getStringSet("bmk_$chatId", emptySet())?.toSet() ?: emptySet()

    fun toggleBookmark(context: Context, chatId: String, messageId: String): Boolean {
        val set = getBookmarks(context, chatId).toMutableSet()
        val added = if (messageId in set) {
            set.remove(messageId)
            false
        } else {
            set.add(messageId)
            true
        }
        sp(context).edit().putStringSet("bmk_$chatId", set).apply()
        bump()
        return added
    }

    fun getFavouriteMedia(context: Context, chatId: String): Set<String> =
        sp(context).getStringSet("favm_$chatId", emptySet())?.toSet() ?: emptySet()

    fun toggleFavouriteMedia(context: Context, chatId: String, messageId: String): Boolean {
        val set = getFavouriteMedia(context, chatId).toMutableSet()
        val added = if (messageId in set) {
            set.remove(messageId)
            false
        } else {
            set.add(messageId)
            true
        }
        sp(context).edit().putStringSet("favm_$chatId", set).apply()
        bump()
        return added
    }

    // --- Scheduled Messages Queue ---
    fun getScheduledMessages(context: Context, chatId: String): List<ScheduledGroupMessage> {
        val raw = sp(context).getString("sched_$chatId", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                ScheduledGroupMessage(
                    id = obj.optString("id"),
                    chatId = chatId,
                    text = obj.optString("tx"),
                    scheduledAtMs = obj.optLong("at")
                )
            }.sortedBy { it.scheduledAtMs }
        }.getOrDefault(emptyList())
    }

    private fun saveScheduledList(context: Context, chatId: String, list: List<ScheduledGroupMessage>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("tx", item.text)
                put("at", item.scheduledAtMs)
            })
        }
        sp(context).edit().putString("sched_$chatId", arr.toString()).apply()
        bump()
    }

    fun scheduleMessage(context: Context, chatId: String, text: String, scheduledAtMs: Long): ScheduledGroupMessage {
        val item = ScheduledGroupMessage(
            chatId = chatId,
            text = text.trim(),
            scheduledAtMs = scheduledAtMs
        )
        val next = getScheduledMessages(context, chatId) + item
        saveScheduledList(context, chatId, next)
        return item
    }

    fun removeScheduledMessage(context: Context, chatId: String, scheduledId: String) {
        val next = getScheduledMessages(context, chatId).filterNot { it.id == scheduledId }
        saveScheduledList(context, chatId, next)
    }

    // --- Group Local Preferences (Notifications, Personalization, Data Saver) ---
    fun getPrefs(context: Context, chatId: String): GroupLocalPreferences {
        val raw = sp(context).getString("gpref_$chatId", null) ?: return GroupLocalPreferences()
        return runCatching {
            val obj = JSONObject(raw)
            val mutedArr = obj.optJSONArray("mm") ?: JSONArray()
            val mutedSet = (0 until mutedArr.length())
                .mapNotNull { mutedArr.optString(it).takeIf(String::isNotBlank) }.toSet()
            GroupLocalPreferences(
                notifMode = runCatching { GroupNotifMode.valueOf(obj.optString("nm", "ALL")) }
                    .getOrDefault(GroupNotifMode.ALL),
                muteUntilMs = obj.optLong("mu", 0L),
                mutedMemberUids = mutedSet,
                hideNotificationPreview = obj.optBoolean("hp", false),
                customSoundName = obj.optString("cs", "Default"),
                priorityHigh = obj.optBoolean("ph", true),
                bubblePreset = runCatching { GroupBubblePreset.valueOf(obj.optString("bp", "MODERN")) }
                    .getOrDefault(GroupBubblePreset.MODERN),
                fontScale = obj.optDouble("fs", 1.0).toFloat().coerceIn(0.85f, 1.35f),
                dataSaverEnabled = obj.optBoolean("ds", false),
                autoDownloadPhotos = obj.optBoolean("adp", true),
                autoDownloadVideos = obj.optBoolean("adv", false),
                autoDownloadFiles = obj.optBoolean("adf", false),
                themeAccentHex = obj.optString("ta", "")
            )
        }.getOrDefault(GroupLocalPreferences())
    }

    fun updatePrefs(context: Context, chatId: String, transform: (GroupLocalPreferences) -> GroupLocalPreferences) {
        if (chatId.isBlank()) return
        val next = transform(getPrefs(context, chatId))
        val obj = JSONObject().apply {
            put("nm", next.notifMode.name)
            put("mu", next.muteUntilMs)
            put("mm", JSONArray(next.mutedMemberUids.toList()))
            put("hp", next.hideNotificationPreview)
            put("cs", next.customSoundName)
            put("ph", next.priorityHigh)
            put("bp", next.bubblePreset.name)
            put("fs", next.fontScale.toDouble())
            put("ds", next.dataSaverEnabled)
            put("adp", next.autoDownloadPhotos)
            put("adv", next.autoDownloadVideos)
            put("adf", next.autoDownloadFiles)
            put("ta", next.themeAccentHex)
        }
        sp(context).edit().putString("gpref_$chatId", obj.toString()).apply()
        bump()
    }

    // --- Cache Size & Cleanup ---
    fun calculateCacheSizeBytes(context: Context): Long {
        fun dirSize(f: File?): Long {
            if (f == null || !f.exists()) return 0L
            if (f.isFile) return f.length()
            return f.listFiles()?.sumOf { dirSize(it) } ?: 0L
        }
        return dirSize(context.cacheDir)
    }

    fun clearMediaCache(context: Context): Long {
        val before = calculateCacheSizeBytes(context)
        context.cacheDir.listFiles()?.forEach { child ->
            if (child.name != "reaction_sfx_v2") {
                runCatching { child.deleteRecursively() }
            }
        }
        val after = calculateCacheSizeBytes(context)
        bump()
        return (before - after).coerceAtLeast(0L)
    }
}
