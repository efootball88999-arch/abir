package com.example.status

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

enum class StatusPrivacy(val raw: String, val label: String, val description: String) {
    MY_CONTACTS("contacts", "My Contacts", "Share with people in your contacts list"),
    EXCEPT("except", "My Contacts Except...", "Hide this status from selected contacts"),
    ONLY_SHARE_WITH("only", "Only Share With...", "Share exclusively with selected friends"),
    PUBLIC("public", "Public", "Visible to all signed-in PipVoice users");

    companion object {
        fun fromRaw(raw: String?): StatusPrivacy =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: MY_CONTACTS
    }
}

enum class StatusMediaType(val raw: String, val label: String) {
    TEXT("text", "Text"),
    PHOTO("photo", "Photo"),
    MULTI_PHOTO("multi_photo", "Photos"),
    VIDEO("video", "Video"),
    VOICE("voice", "Voice"),
    MUSIC("music", "Music"),
    GIF("gif", "GIF");

    companion object {
        fun fromRaw(raw: String?): StatusMediaType =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: TEXT
    }
}

enum class StatusExpiration(val raw: String, val label: String, val durationMs: Long) {
    H6("6h", "6 hours", 6L * 3600_000L),
    H12("12h", "12 hours", 12L * 3600_000L),
    H24("24h", "24 hours", 24L * 3600_000L),
    H48("48h", "48 hours", 48L * 3600_000L),
    D7("7d", "7 days", 7L * 24L * 3600_000L);

    companion object {
        fun fromRaw(raw: String?): StatusExpiration =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: H24
    }
}

enum class StatusFontStyle(val raw: String, val label: String) {
    SANS("sans", "Modern"),
    SERIF("serif", "Serif"),
    MONO("mono", "Mono"),
    CURSIVE("cursive", "Script"),
    BOLD_DISPLAY("display", "Bold");

    companion object {
        fun fromRaw(raw: String?): StatusFontStyle =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: SANS
    }
}

enum class StatusTextAlign(val raw: String, val label: String) {
    CENTER("center", "Center"),
    LEFT("left", "Left"),
    RIGHT("right", "Right");

    companion object {
        fun fromRaw(raw: String?): StatusTextAlign =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: CENTER
    }
}

enum class StatusTextAnim(val raw: String, val label: String) {
    NONE("none", "Static"),
    POP("pop", "Pop"),
    PULSE("pulse", "Pulse"),
    SLIDE("slide", "Slide"),
    GLOW("glow", "Glow");

    companion object {
        fun fromRaw(raw: String?): StatusTextAnim =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: NONE
    }
}

enum class StatusTextBgStyle(val raw: String, val label: String) {
    NONE("none", "Plain"),
    FROSTED("frosted", "Glass"),
    SOLID_DARK("dark", "Dark"),
    SOLID_LIGHT("light", "Light");

    companion object {
        fun fromRaw(raw: String?): StatusTextBgStyle =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: NONE
    }
}

data class StatusGradientPreset(
    val id: String,
    val label: String,
    val startHex: String,
    val endHex: String
) {
    val startColor: Color get() = parseHexSafe(startHex)
    val endColor: Color get() = parseHexSafe(endHex)
}

object StatusPalette {
    val GRADIENTS = listOf(
        StatusGradientPreset("violet_aqua", "Aurora", "#745AF6", "#4CCDC1"),
        StatusGradientPreset("sunset", "Sunset", "#F97316", "#EC4899"),
        StatusGradientPreset("ocean", "Ocean", "#0EA5E9", "#2563EB"),
        StatusGradientPreset("emerald", "Emerald", "#10B981", "#047857"),
        StatusGradientPreset("berry", "Berry", "#8B5CF6", "#DB2777"),
        StatusGradientPreset("midnight", "Midnight", "#0F172A", "#312E81"),
        StatusGradientPreset("peach", "Peach", "#FB7185", "#FBBF24"),
        StatusGradientPreset("indigo", "Royal", "#4F46E5", "#7C3AED"),
        StatusGradientPreset("forest", "Forest", "#166534", "#0D9488"),
        StatusGradientPreset("slate", "Graphite", "#334155", "#1E293B")
    )

    fun byId(id: String?): StatusGradientPreset =
        GRADIENTS.firstOrNull { it.id == id } ?: GRADIENTS.first()
}

private fun parseHexSafe(hex: String): Color = try {
    Color(android.graphics.Color.parseColor(hex))
} catch (_: Throwable) {
    Color(0xFF745AF6)
}

/**
 * Full-featured Status document stored in `/statuses/{statusId}`.
 * Remains 100% backwards compatible with legacy StatusUpdate records.
 */
data class StatusItem(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorAvatarColor: String = "#4F46E5",
    val authorPhotoBase64: String = "",
    val mediaType: String = StatusMediaType.TEXT.raw,
    val text: String = "",
    val caption: String = "",
    val backgroundHex: String = "#745AF6",
    val gradientId: String = "violet_aqua",
    val fontStyle: String = StatusFontStyle.SANS.raw,
    val fontSizeSp: Int = 26,
    val textAlign: String = StatusTextAlign.CENTER.raw,
    val textAnim: String = StatusTextAnim.NONE.raw,
    val textBgStyle: String = StatusTextBgStyle.NONE.raw,
    val mediaBase64: String = "",
    val thumbBase64: String = "",
    val extraPhotosJson: String = "",
    val mediaMimeType: String = "",
    val fileName: String = "",
    val fileSizeBytes: Long = 0L,
    val mediaDurationMs: Long = 0L,
    val mediaWidth: Int = 0,
    val mediaHeight: Int = 0,
    val mediaChecksumSha256: String = "",
    val chunkCount: Int = 0,
    val isOriginalQuality: Boolean = true,
    val uploadComplete: Boolean = true,
    val musicTitle: String = "",
    val privacy: String = StatusPrivacy.MY_CONTACTS.raw,
    val allowedUids: List<String> = emptyList(),
    val excludedUids: List<String> = emptyList(),
    val viewerUids: List<String> = emptyList(),
    val viewedByUids: List<String> = emptyList(),
    val mentionedUids: List<String> = emptyList(),
    val mentionedNames: List<String> = emptyList(),
    val allowDownload: Boolean = true,
    val isArchived: Boolean = false,
    val isHighlighted: Boolean = false,
    val expiresAtMs: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun typeEnum(): StatusMediaType = StatusMediaType.fromRaw(mediaType)
    fun privacyEnum(): StatusPrivacy = StatusPrivacy.fromRaw(privacy)
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        val effectiveExpiry = if (expiresAtMs > 0L) {
            expiresAtMs
        } else {
            val base = createdAt?.toDate()?.time ?: nowMs
            base + StatusExpiration.H24.durationMs
        }
        return nowMs >= effectiveExpiry
    }

    fun effectiveCaption(): String = caption.ifBlank { text }
}

data class StatusViewerRecord(
    @DocumentId val viewerUid: String = "",
    val viewerName: String = "",
    val viewerPhotoBase64: String = "",
    val viewerColorHex: String = "#4F46E5",
    val viewCount: Int = 1,
    val viewedAt: Timestamp? = null
)

data class StatusReactionRecord(
    @DocumentId val reactorUid: String = "",
    val reactorName: String = "",
    val reactorPhotoBase64: String = "",
    val emoji: String = "",
    val createdAt: Timestamp? = null
)

data class StatusUploadProgress(
    val statusId: String = "",
    val label: String = "Uploading status...",
    val fraction: Float = 0f,
    val failed: Boolean = false,
    val errorMessage: String? = null
)

data class StatusSettingsConfig(
    val defaultPrivacy: StatusPrivacy = StatusPrivacy.MY_CONTACTS,
    val defaultExpiration: StatusExpiration = StatusExpiration.H24,
    val readReceiptsEnabled: Boolean = true,
    val autoDownloadEnabled: Boolean = true,
    val dataSaverEnabled: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val notifyReactionsEnabled: Boolean = true,
    val notifyRepliesEnabled: Boolean = true,
    val notifyMentionsEnabled: Boolean = true,
    val screenshotProtectionEnabled: Boolean = false,
    val originalQualityDefault: Boolean = true,
    val autoArchiveExpired: Boolean = true,
    val mutedUserIds: Set<String> = emptySet(),
    val notifyUserIds: Set<String> = emptySet(),
    val defaultExcludedUids: Set<String> = emptySet(),
    val defaultAllowedUids: Set<String> = emptySet()
)

/**
 * Local-first + Firestore-synced store for all Status preferences.
 */
object StatusSettingsStore {
    private const val PREFS = "pipvoice_status_settings"
    private const val KEY_JSON = "status_settings_json"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _config = MutableStateFlow(StatusSettingsConfig())
    val config: StateFlow<StatusSettingsConfig> = _config.asStateFlow()

    @Volatile
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        val raw = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_JSON, null)
        if (!raw.isNullOrBlank()) {
            runCatching { fromJson(raw) }.onSuccess { _config.value = it }
        }
        loaded = true
    }

    fun update(
        context: Context,
        firestore: FirebaseFirestore? = null,
        uid: String? = null,
        transform: (StatusSettingsConfig) -> StatusSettingsConfig
    ) {
        val next = transform(_config.value)
        _config.value = next
        val appCtx = context.applicationContext
        scope.launch {
            appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_JSON, toJson(next))
                .apply()
            if (firestore != null && !uid.isNullOrBlank()) {
                runCatching {
                    firestore.collection("users").document(uid)
                        .collection("settings").document("status")
                        .set(
                            mapOf(
                                "ownerId" to uid,
                                "defaultPrivacy" to next.defaultPrivacy.raw,
                                "defaultExpiration" to next.defaultExpiration.raw,
                                "readReceiptsEnabled" to next.readReceiptsEnabled,
                                "autoDownloadEnabled" to next.autoDownloadEnabled,
                                "dataSaverEnabled" to next.dataSaverEnabled,
                                "notificationsEnabled" to next.notificationsEnabled,
                                "notifyReactionsEnabled" to next.notifyReactionsEnabled,
                                "notifyRepliesEnabled" to next.notifyRepliesEnabled,
                                "notifyMentionsEnabled" to next.notifyMentionsEnabled,
                                "screenshotProtectionEnabled" to next.screenshotProtectionEnabled,
                                "originalQualityDefault" to next.originalQualityDefault,
                                "autoArchiveExpired" to next.autoArchiveExpired,
                                "mutedUserIds" to next.mutedUserIds.toList().take(100),
                                "notifyUserIds" to next.notifyUserIds.toList().take(100),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                }
            }
        }
    }

    fun toJson(c: StatusSettingsConfig): String = JSONObject().apply {
        put("defaultPrivacy", c.defaultPrivacy.raw)
        put("defaultExpiration", c.defaultExpiration.raw)
        put("readReceiptsEnabled", c.readReceiptsEnabled)
        put("autoDownloadEnabled", c.autoDownloadEnabled)
        put("dataSaverEnabled", c.dataSaverEnabled)
        put("notificationsEnabled", c.notificationsEnabled)
        put("notifyReactionsEnabled", c.notifyReactionsEnabled)
        put("notifyRepliesEnabled", c.notifyRepliesEnabled)
        put("notifyMentionsEnabled", c.notifyMentionsEnabled)
        put("screenshotProtectionEnabled", c.screenshotProtectionEnabled)
        put("originalQualityDefault", c.originalQualityDefault)
        put("autoArchiveExpired", c.autoArchiveExpired)
        put("mutedUserIds", JSONArray(c.mutedUserIds.toList()))
        put("notifyUserIds", JSONArray(c.notifyUserIds.toList()))
        put("defaultExcludedUids", JSONArray(c.defaultExcludedUids.toList()))
        put("defaultAllowedUids", JSONArray(c.defaultAllowedUids.toList()))
    }.toString()

    private fun fromJson(raw: String): StatusSettingsConfig {
        val o = JSONObject(raw)
        fun readSet(key: String): Set<String> {
            val arr = o.optJSONArray(key) ?: return emptySet()
            return buildSet {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i)
                    if (v.isNotBlank()) add(v)
                }
            }
        }
        return StatusSettingsConfig(
            defaultPrivacy = StatusPrivacy.fromRaw(o.optString("defaultPrivacy")),
            defaultExpiration = StatusExpiration.fromRaw(o.optString("defaultExpiration")),
            readReceiptsEnabled = o.optBoolean("readReceiptsEnabled", true),
            autoDownloadEnabled = o.optBoolean("autoDownloadEnabled", true),
            dataSaverEnabled = o.optBoolean("dataSaverEnabled", false),
            notificationsEnabled = o.optBoolean("notificationsEnabled", true),
            notifyReactionsEnabled = o.optBoolean("notifyReactionsEnabled", true),
            notifyRepliesEnabled = o.optBoolean("notifyRepliesEnabled", true),
            notifyMentionsEnabled = o.optBoolean("notifyMentionsEnabled", true),
            screenshotProtectionEnabled = o.optBoolean("screenshotProtectionEnabled", false),
            originalQualityDefault = o.optBoolean("originalQualityDefault", true),
            autoArchiveExpired = o.optBoolean("autoArchiveExpired", true),
            mutedUserIds = readSet("mutedUserIds"),
            notifyUserIds = readSet("notifyUserIds"),
            defaultExcludedUids = readSet("defaultExcludedUids"),
            defaultAllowedUids = readSet("defaultAllowedUids")
        )
    }
}
