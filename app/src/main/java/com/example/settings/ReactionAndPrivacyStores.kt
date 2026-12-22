package com.example.settings

import android.content.Context
import android.os.Build
import com.example.BuildConfig
import com.example.model.PrivacyVisibility
import com.example.model.ReactionAnimSize
import com.example.model.ReactionSettings
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.security.MessageDigest
import java.util.UUID

/**
 * Local-first + Firestore-synced store for Reaction Animation & Sound Settings.
 * Automatically persists every change to SharedPreferences and mirrors to
 * `/users/{uid}/settings/reactions` when signed in.
 */
object ReactionSettingsStore {
    private const val PREFS_NAME = "pipvoice_reaction_settings"
    private const val KEY_JSON = "reaction_settings_json"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _settings = MutableStateFlow(ReactionSettings())
    val settings: StateFlow<ReactionSettings> = _settings.asStateFlow()

    @Volatile
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_JSON, null)
        if (!raw.isNullOrBlank()) {
            runCatching { parseJson(raw) }.onSuccess { _settings.value = it }
        }
        loaded = true
    }

    fun update(
        context: Context,
        firestore: FirebaseFirestore? = null,
        uid: String? = null,
        transform: (ReactionSettings) -> ReactionSettings
    ) {
        val next = transform(_settings.value)
        _settings.value = next
        val appCtx = context.applicationContext
        scope.launch {
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_JSON, toJson(next))
                .apply()

            if (firestore != null && !uid.isNullOrBlank()) {
                syncToFirestore(firestore, uid, next)
            }
        }
    }

    fun syncFromRemote(context: Context, firestore: FirebaseFirestore, uid: String) {
        if (uid.isBlank()) return
        firestore.collection("users").document(uid)
            .collection("settings").document("reactions")
            .get()
            .addOnSuccessListener { snap ->
                if (!snap.exists()) return@addOnSuccessListener
                val animationsEnabled = snap.getBoolean("animationsEnabled") ?: _settings.value.animationsEnabled
                val soundEnabled = snap.getBoolean("soundEnabled") ?: _settings.value.soundEnabled
                val duration = (snap.getDouble("durationSeconds") ?: _settings.value.durationSeconds.toDouble())
                    .toFloat().coerceIn(0.5f, 10.0f)
                val size = ReactionAnimSize.fromRaw(snap.getString("size"))
                val volume = (snap.getDouble("soundVolume") ?: _settings.value.soundVolume.toDouble())
                    .toFloat().coerceIn(0f, 1f)
                val rawEmojis = snap.get("enabledEmojis") as? Map<*, *>
                val emojiMap = _settings.value.enabledEmojis.toMutableMap()
                rawEmojis?.forEach { (k, v) ->
                    if (k is String && v is Boolean) emojiMap[k] = v
                }
                val merged = ReactionSettings(
                    animationsEnabled = animationsEnabled,
                    soundEnabled = soundEnabled,
                    durationSeconds = duration,
                    size = size,
                    soundVolume = volume,
                    enabledEmojis = emojiMap
                )
                _settings.value = merged
                context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_JSON, toJson(merged))
                    .apply()
            }
    }

    private fun syncToFirestore(firestore: FirebaseFirestore, uid: String, s: ReactionSettings) {
        val payload = mapOf(
            "ownerId" to uid,
            "animationsEnabled" to s.animationsEnabled,
            "soundEnabled" to s.soundEnabled,
            "durationSeconds" to s.durationSeconds.toDouble().coerceIn(0.5, 10.0),
            "size" to s.size.raw,
            "soundVolume" to s.soundVolume.toDouble().coerceIn(0.0, 1.0),
            "enabledEmojis" to s.enabledEmojis,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        runCatching {
            firestore.collection("users").document(uid)
                .collection("settings").document("reactions")
                .set(payload)
        }
    }

    fun toJson(s: ReactionSettings): String {
        val emojiObj = JSONObject()
        s.enabledEmojis.forEach { (k, v) -> emojiObj.put(k, v) }
        return JSONObject().apply {
            put("animationsEnabled", s.animationsEnabled)
            put("soundEnabled", s.soundEnabled)
            put("durationSeconds", s.durationSeconds.toDouble())
            put("size", s.size.raw)
            put("soundVolume", s.soundVolume.toDouble())
            put("enabledEmojis", emojiObj)
        }.toString()
    }

    private fun parseJson(raw: String): ReactionSettings {
        val obj = JSONObject(raw)
        val emojiMap = ReactionSettings().enabledEmojis.toMutableMap()
        val emojiObj = obj.optJSONObject("enabledEmojis")
        emojiObj?.keys()?.forEach { key ->
            emojiMap[key] = emojiObj.optBoolean(key, true)
        }
        return ReactionSettings(
            animationsEnabled = obj.optBoolean("animationsEnabled", true),
            soundEnabled = obj.optBoolean("soundEnabled", true),
            durationSeconds = obj.optDouble("durationSeconds", 2.0).toFloat().coerceIn(0.5f, 10.0f),
            size = ReactionAnimSize.fromRaw(obj.optString("size", "medium")),
            soundVolume = obj.optDouble("soundVolume", 0.8).toFloat().coerceIn(0f, 1f),
            enabledEmojis = emojiMap
        )
    }
}

data class PrivacySecurityConfig(
    val lastSeenPrivacy: PrivacyVisibility = PrivacyVisibility.EVERYONE,
    val onlinePrivacy: PrivacyVisibility = PrivacyVisibility.EVERYONE,
    val photoPrivacy: PrivacyVisibility = PrivacyVisibility.EVERYONE,
    val bioPrivacy: PrivacyVisibility = PrivacyVisibility.EVERYONE,
    val messagePermission: PrivacyVisibility = PrivacyVisibility.EVERYONE,
    val screenshotProtectionEnabled: Boolean = false,
    val videoCallScreenshotProtectionEnabled: Boolean = false,
    val twoStepEnabled: Boolean = false,
    val twoStepPinHash: String = "",
    val customNotificationSound: String = "Default Chime",
    val defaultDisappearingHours: Int = 0,
    val dataSentBytes: Long = 0L,
    val dataReceivedBytes: Long = 0L
)

/**
 * Persists Privacy, Security, Notification Sound, and real Data Usage byte counters locally
 * and mirrors privacy policy fields to Firestore (`users/{uid}` and `handles/{handle}`).
 */
object PrivacySecurityStore {
    private const val PREFS_NAME = "pipvoice_privacy_security"
    private const val KEY_JSON = "privacy_json"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _config = MutableStateFlow(PrivacySecurityConfig())
    val config: StateFlow<PrivacySecurityConfig> = _config.asStateFlow()

    val NOTIFICATION_SOUNDS = listOf(
        "Default Chime",
        "Glass Drop",
        "Soft Bell",
        "Crystal Ping",
        "Silent"
    )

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

    fun update(context: Context, transform: (PrivacySecurityConfig) -> PrivacySecurityConfig) {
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

    fun syncFromRemote(context: Context, firestore: FirebaseFirestore, uid: String) {
        if (uid.isBlank()) return
        firestore.collection("users").document(uid)
            .get()
            .addOnSuccessListener { snap ->
                if (!snap.exists()) return@addOnSuccessListener
                val cur = _config.value
                val merged = cur.copy(
                    lastSeenPrivacy = PrivacyVisibility.fromRaw(snap.getString("lastSeenPrivacy") ?: cur.lastSeenPrivacy.raw),
                    onlinePrivacy = PrivacyVisibility.fromRaw(snap.getString("onlinePrivacy") ?: cur.onlinePrivacy.raw),
                    photoPrivacy = PrivacyVisibility.fromRaw(snap.getString("photoPrivacy") ?: cur.photoPrivacy.raw),
                    bioPrivacy = PrivacyVisibility.fromRaw(snap.getString("bioPrivacy") ?: cur.bioPrivacy.raw),
                    messagePermission = PrivacyVisibility.fromRaw(snap.getString("messagePermission") ?: cur.messagePermission.raw),
                    twoStepEnabled = snap.getBoolean("twoStepEnabled") ?: cur.twoStepEnabled
                )
                // Only keep twoStepEnabled active locally when a local PIN hash exists (so user isn't locked out after reinstall without a PIN).
                val effective = if (merged.twoStepEnabled && merged.twoStepPinHash.isBlank()) {
                    merged.copy(twoStepEnabled = false)
                } else {
                    merged
                }
                _config.value = effective
                context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_JSON, toJson(effective))
                    .apply()
            }
    }

    fun recordBytesSent(context: Context, bytes: Long) {
        if (bytes <= 0L) return
        update(context) { it.copy(dataSentBytes = it.dataSentBytes + bytes) }
    }

    fun recordBytesReceived(context: Context, bytes: Long) {
        if (bytes <= 0L) return
        update(context) { it.copy(dataReceivedBytes = it.dataReceivedBytes + bytes) }
    }

    fun resetDataCounters(context: Context) {
        update(context) { it.copy(dataSentBytes = 0L, dataReceivedBytes = 0L) }
    }

    fun hashTwoStepPin(pin: String, salt: String = "pipvoice_2sv_v1"): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest("$salt:${pin.trim()}".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun verifyTwoStepPin(pin: String): Boolean {
        val stored = _config.value.twoStepPinHash
        if (stored.isBlank()) return false
        return hashTwoStepPin(pin) == stored
    }

    fun toJson(c: PrivacySecurityConfig): String = JSONObject().apply {
        put("lastSeenPrivacy", c.lastSeenPrivacy.raw)
        put("onlinePrivacy", c.onlinePrivacy.raw)
        put("photoPrivacy", c.photoPrivacy.raw)
        put("bioPrivacy", c.bioPrivacy.raw)
        put("messagePermission", c.messagePermission.raw)
        put("screenshotProtectionEnabled", c.screenshotProtectionEnabled)
        put("videoCallScreenshotProtectionEnabled", c.videoCallScreenshotProtectionEnabled)
        put("twoStepEnabled", c.twoStepEnabled)
        put("twoStepPinHash", c.twoStepPinHash)
        put("customNotificationSound", c.customNotificationSound)
        put("defaultDisappearingHours", c.defaultDisappearingHours)
        put("dataSentBytes", c.dataSentBytes)
        put("dataReceivedBytes", c.dataReceivedBytes)
    }.toString()

    private fun parseJson(raw: String): PrivacySecurityConfig {
        val obj = JSONObject(raw)
        return PrivacySecurityConfig(
            lastSeenPrivacy = PrivacyVisibility.fromRaw(obj.optString("lastSeenPrivacy")),
            onlinePrivacy = PrivacyVisibility.fromRaw(obj.optString("onlinePrivacy")),
            photoPrivacy = PrivacyVisibility.fromRaw(obj.optString("photoPrivacy")),
            bioPrivacy = PrivacyVisibility.fromRaw(obj.optString("bioPrivacy")),
            messagePermission = PrivacyVisibility.fromRaw(obj.optString("messagePermission")),
            screenshotProtectionEnabled = obj.optBoolean("screenshotProtectionEnabled", false),
            videoCallScreenshotProtectionEnabled = obj.optBoolean("videoCallScreenshotProtectionEnabled", false),
            twoStepEnabled = obj.optBoolean("twoStepEnabled", false),
            twoStepPinHash = obj.optString("twoStepPinHash", ""),
            customNotificationSound = obj.optString("customNotificationSound", "Default Chime"),
            defaultDisappearingHours = obj.optInt("defaultDisappearingHours", 0),
            dataSentBytes = obj.optLong("dataSentBytes", 0L),
            dataReceivedBytes = obj.optLong("dataReceivedBytes", 0L)
        )
    }
}

/**
 * Tracks a stable device ID for Active Sessions & Device Management in Firestore.
 */
object DeviceSessionManager {
    private const val PREFS_NAME = "pipvoice_device_identity"
    private const val KEY_DEVICE_ID = "device_id"

    fun getDeviceId(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_DEVICE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val generated = "dev_" + UUID.randomUUID().toString().replace("-", "").take(20)
        prefs.edit().putString(KEY_DEVICE_ID, generated).apply()
        return generated
    }

    fun getDeviceDisplayName(): String {
        val manufacturer = Build.MANUFACTURER.orEmpty().trim().replaceFirstChar { it.uppercase() }
        val model = Build.MODEL.orEmpty().trim()
        return when {
            model.startsWith(manufacturer, ignoreCase = true) -> model
            manufacturer.isNotBlank() && model.isNotBlank() -> "$manufacturer $model"
            else -> "Android Device"
        }.take(80)
    }

    fun getOsVersionLabel(): String = "Android ${Build.VERSION.RELEASE ?: Build.VERSION.SDK_INT}"

    fun getAppVersionLabel(): String = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
}
