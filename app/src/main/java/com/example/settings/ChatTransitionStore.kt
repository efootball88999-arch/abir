package com.example.settings

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

enum class ChatTransitionStyle(
    val raw: String,
    val title: String,
    val description: String
) {
    SLIDE_GLIDE(
        raw = "slide_glide",
        title = "Slide Glide",
        description = "Smooth horizontal slide with soft parallax fade"
    ),
    ZOOM_REVEAL(
        raw = "zoom_reveal",
        title = "Zoom Reveal",
        description = "Chat expands cleanly from the center with a gentle fade"
    ),
    BOTTOM_RISE(
        raw = "bottom_rise",
        title = "Bottom Rise",
        description = "Rises gracefully up from the bottom edge"
    ),
    LIQUID_FADE(
        raw = "liquid_fade",
        title = "Liquid Fade",
        description = "Airy cross-dissolve with subtle breathing scale"
    ),
    SPRING_POP(
        raw = "spring_pop",
        title = "Spring Pop",
        description = "Playful elastic settle with crisp momentum"
    ),
    DEPTH_PUSH(
        raw = "depth_push",
        title = "Depth Push",
        description = "Layered 3D depth recess as the chat glides forward"
    ),
    CURVED_GLIDE(
        raw = "curved_glide",
        title = "Diagonal Glide",
        description = "Silky diagonal sweep combining lift and slide"
    ),
    INSTANT(
        raw = "instant",
        title = "Instant",
        description = "No animation — snaps immediately into the chat"
    );

    companion object {
        fun fromRaw(raw: String?): ChatTransitionStyle =
            entries.firstOrNull { it.raw == raw } ?: SLIDE_GLIDE
    }
}

enum class ChatTransitionSpeed(
    val raw: String,
    val title: String,
    val durationMs: Int
) {
    FAST("fast", "Fast", 180),
    NORMAL("normal", "Normal", 290),
    SMOOTH("smooth", "Smooth", 430);

    companion object {
        fun fromRaw(raw: String?): ChatTransitionSpeed =
            entries.firstOrNull { it.raw == raw } ?: NORMAL
    }
}

data class ChatTransitionConfig(
    val style: ChatTransitionStyle = ChatTransitionStyle.SLIDE_GLIDE,
    val speed: ChatTransitionSpeed = ChatTransitionSpeed.NORMAL
)

/**
 * Persists user-selected chat open/close transition animations and speed.
 */
object ChatTransitionStore {
    private const val PREFS_NAME = "pipvoice_chat_transition_prefs"
    private const val KEY_JSON = "chat_transition_json"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _config = MutableStateFlow(ChatTransitionConfig())
    val config: StateFlow<ChatTransitionConfig> = _config.asStateFlow()

    @Volatile
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_JSON, null)
        if (!raw.isNullOrBlank()) {
            runCatching { parseJson(raw) }.onSuccess { _config.value = it }
        }
        loaded = true
    }

    fun update(context: Context, transform: (ChatTransitionConfig) -> ChatTransitionConfig) {
        val next = transform(_config.value)
        _config.value = next
        val appCtx = context.applicationContext
        scope.launch {
            runCatching {
                val json = JSONObject().apply {
                    put("style", next.style.raw)
                    put("speed", next.speed.raw)
                }.toString()
                appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_JSON, json)
                    .apply()
            }
        }
    }

    private fun parseJson(raw: String): ChatTransitionConfig {
        val obj = JSONObject(raw)
        return ChatTransitionConfig(
            style = ChatTransitionStyle.fromRaw(obj.optString("style")),
            speed = ChatTransitionSpeed.fromRaw(obj.optString("speed"))
        )
    }
}

/**
 * Stores manual "Mark as unread" chat IDs locally per user so the chat list
 * badge updates instantaneously and persists across restarts.
 */
object ChatUnreadFlagStore {
    private const val PREFS_NAME = "pipvoice_chat_manual_unread_prefs"
    private const val KEY_PREFIX = "manual_unread_"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _unreadIds = MutableStateFlow<Set<String>>(emptySet())
    val unreadIds: StateFlow<Set<String>> = _unreadIds.asStateFlow()

    @Volatile
    private var loadedUid: String? = null

    fun load(context: Context, uid: String) {
        if (uid.isBlank() || loadedUid == uid) return
        loadedUid = uid
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _unreadIds.value = prefs.getStringSet("$KEY_PREFIX$uid", emptySet()).orEmpty().toSet()
    }

    fun markUnread(context: Context, uid: String, chatId: String) {
        if (uid.isBlank() || chatId.isBlank()) return
        val next = _unreadIds.value + chatId
        _unreadIds.value = next
        persist(context, uid, next)
    }

    fun clearUnread(context: Context, uid: String, chatId: String) {
        if (uid.isBlank() || chatId.isBlank()) return
        if (chatId !in _unreadIds.value) return
        val next = _unreadIds.value - chatId
        _unreadIds.value = next
        persist(context, uid, next)
    }

    fun toggleUnread(context: Context, uid: String, chatId: String): Boolean {
        val willBeUnread = chatId !in _unreadIds.value
        if (willBeUnread) markUnread(context, uid, chatId) else clearUnread(context, uid, chatId)
        return willBeUnread
    }

    fun resetForSignOut() {
        loadedUid = null
        _unreadIds.value = emptySet()
    }

    private fun persist(context: Context, uid: String, ids: Set<String>) {
        val appCtx = context.applicationContext
        scope.launch {
            runCatching {
                appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putStringSet("$KEY_PREFIX$uid", ids.toSet())
                    .apply()
            }
        }
    }
}
