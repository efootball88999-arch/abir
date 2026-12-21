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

enum class ChatCardAnimationStyle(
    val raw: String,
    val title: String,
    val description: String
) {
    GLOW_PULSE(
        raw = "glow_pulse",
        title = "Glow Pulse",
        description = "Soft expanding violet-aqua glow halo around the chat card"
    ),
    SOFT_BOUNCE(
        raw = "soft_bounce",
        title = "Soft Bounce",
        description = "Gentle rhythmic spring bounce to catch your eye"
    ),
    LIQUID_SHIMMER(
        raw = "liquid_shimmer",
        title = "Liquid Shimmer",
        description = "Smooth glossy light wave sweeping across the glass card"
    ),
    SHAKE_NUDGE(
        raw = "shake_nudge",
        title = "Gentle Shake",
        description = "Quick side-to-side nudge alert when a message arrives"
    ),
    COLOR_BREATHE(
        raw = "color_breathe",
        title = "Color Breathe",
        description = "Calm breathing tint shift across the card background"
    ),
    BORDER_WAVE(
        raw = "border_wave",
        title = "Neon Border Wave",
        description = "Animated gradient highlight traveling along the card border"
    ),
    FLOAT_LIFT(
        raw = "float_lift",
        title = "Float Lift",
        description = "Elegant vertical floating lift with subtle shadow pulse"
    );

    companion object {
        fun fromRaw(raw: String?): ChatCardAnimationStyle =
            entries.firstOrNull { it.raw == raw } ?: GLOW_PULSE
    }
}

enum class ChatCardAnimationMode(
    val raw: String,
    val title: String,
    val description: String
) {
    UNTIL_SEEN(
        raw = "until_seen",
        title = "Until Seen",
        description = "Keep animating until you open and read the message"
    ),
    FIXED_DURATION(
        raw = "fixed_duration",
        title = "Fixed Duration",
        description = "Animate for a set number of seconds when a message arrives"
    );

    companion object {
        fun fromRaw(raw: String?): ChatCardAnimationMode =
            entries.firstOrNull { it.raw == raw } ?: UNTIL_SEEN
    }
}

enum class ChatCardAnimationSpeed(
    val raw: String,
    val title: String,
    val durationFactor: Float
) {
    SLOW("slow", "Slow", 1.45f),
    NORMAL("normal", "Normal", 1.0f),
    FAST("fast", "Fast", 0.65f);

    companion object {
        fun fromRaw(raw: String?): ChatCardAnimationSpeed =
            entries.firstOrNull { it.raw == raw } ?: NORMAL
    }
}

data class ChatCardAlertConfig(
    val enabled: Boolean = true,
    val style: ChatCardAnimationStyle = ChatCardAnimationStyle.GLOW_PULSE,
    val mode: ChatCardAnimationMode = ChatCardAnimationMode.UNTIL_SEEN,
    val durationSeconds: Int = 5,
    val speed: ChatCardAnimationSpeed = ChatCardAnimationSpeed.NORMAL
) {
    companion object {
        val DURATION_OPTIONS = listOf(2, 3, 5, 10, 30, 60)
    }
}

/**
 * Persists user preferences for incoming/unread message animations on the Chats list cards.
 */
object ChatAlertAnimationStore {
    private const val PREFS_NAME = "pipvoice_chat_card_alert_prefs"
    private const val KEY_JSON = "chat_card_alert_json"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _config = MutableStateFlow(ChatCardAlertConfig())
    val config: StateFlow<ChatCardAlertConfig> = _config.asStateFlow()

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

    fun update(context: Context, transform: (ChatCardAlertConfig) -> ChatCardAlertConfig) {
        val next = transform(_config.value)
        _config.value = next
        val appCtx = context.applicationContext
        scope.launch {
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_JSON, toJson(next))
                .apply()
        }
    }

    private fun toJson(c: ChatCardAlertConfig): String = JSONObject().apply {
        put("enabled", c.enabled)
        put("style", c.style.raw)
        put("mode", c.mode.raw)
        put("durationSeconds", c.durationSeconds)
        put("speed", c.speed.raw)
    }.toString()

    private fun parseJson(raw: String): ChatCardAlertConfig {
        val obj = JSONObject(raw)
        val dur = obj.optInt("durationSeconds", 5).coerceIn(2, 60)
        return ChatCardAlertConfig(
            enabled = obj.optBoolean("enabled", true),
            style = ChatCardAnimationStyle.fromRaw(obj.optString("style")),
            mode = ChatCardAnimationMode.fromRaw(obj.optString("mode")),
            durationSeconds = dur,
            speed = ChatCardAnimationSpeed.fromRaw(obj.optString("speed"))
        )
    }
}
