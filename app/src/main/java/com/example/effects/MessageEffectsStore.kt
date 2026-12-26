package com.example.effects

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Persists user preferences for PipChat's Advanced Message Effects System
 * and tracks played message IDs so the same message never replays repeatedly.
 */
object MessageEffectsStore {
    private const val PREFS_NAME = "pipvoice_message_effects_prefs"
    private const val KEY_JSON = "message_effects_json"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _config = MutableStateFlow(MessageEffectConfig())
    val config: StateFlow<MessageEffectConfig> = _config.asStateFlow()

    private val playedMessageIds = ConcurrentHashMap.newKeySet<String>()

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

    fun update(context: Context, transform: (MessageEffectConfig) -> MessageEffectConfig) {
        val next = transform(_config.value)
        _config.value = next
        persist(context, next)
    }

    fun resetDefaults(context: Context) {
        val defaults = MessageEffectConfig()
        _config.value = defaults
        persist(context, defaults)
    }

    /** Returns true the FIRST time this message ID is marked played; false thereafter. */
    fun markPlayedIfNew(messageId: String): Boolean {
        if (messageId.isBlank()) return false
        if (playedMessageIds.size > 2000) {
            playedMessageIds.clear()
        }
        return playedMessageIds.add(messageId)
    }

    private fun persist(context: Context, cfg: MessageEffectConfig) {
        val appCtx = context.applicationContext
        scope.launch {
            runCatching {
                val json = JSONObject().apply {
                    put("enabled", cfg.enabled)
                    put("sentEffect", cfg.sentEffect.id)
                    put("receivedEffect", cfg.receivedEffect.id)
                    put("speed", cfg.speed.raw)
                    put("durationOverrideMs", cfg.durationOverrideMs.coerceIn(0, 2000))
                    put("soundEnabled", cfg.soundEnabled)
                    put("soundVolume", cfg.soundVolume.coerceIn(0f, 1f).toDouble())
                    put("reduceMotion", cfg.reduceMotion)
                }.toString()
                appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_JSON, json)
                    .apply()
            }
        }
    }

    private fun parseJson(raw: String): MessageEffectConfig {
        val obj = JSONObject(raw)
        val override = obj.optInt("durationOverrideMs", 0)
        return MessageEffectConfig(
            enabled = obj.optBoolean("enabled", true),
            sentEffect = MessageEffectType.fromIdOrDefault(obj.optString("sentEffect")),
            receivedEffect = MessageEffectType.fromIdOrDefault(obj.optString("receivedEffect")),
            speed = MessageEffectSpeed.fromRaw(obj.optString("speed")),
            durationOverrideMs = if (override in 100..2000) override else 0,
            soundEnabled = obj.optBoolean("soundEnabled", true),
            soundVolume = obj.optDouble("soundVolume", 0.75).toFloat().coerceIn(0f, 1f),
            reduceMotion = obj.optBoolean("reduceMotion", false)
        )
    }
}
