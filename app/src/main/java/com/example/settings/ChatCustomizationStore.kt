package com.example.settings

import android.content.Context
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

enum class MessageBubbleStyle(
    val raw: String,
    val displayName: String,
    val shortDesc: String,
    val defaultCornerDp: Float,
    val defaultShadowDp: Float,
    val defaultBorderDp: Float,
    val defaultOpacity: Float
) {
    CLASSIC("classic", "Classic", "Clean messenger bubble", 16f, 1.0f, 0f, 1.0f),
    MODERN_ROUNDED("modern_rounded", "Modern Rounded", "Extra smooth pill corners", 24f, 1.5f, 0f, 1.0f),
    MINIMAL("minimal", "Minimal", "Airy borderless layout", 10f, 0f, 0f, 0.25f),
    WHATSAPP("whatsapp", "WhatsApp", "Crisp tail & classic tone", 14f, 1.2f, 0f, 1.0f),
    TELEGRAM("telegram", "Telegram", "Bottom tail & airy tint", 18f, 0.8f, 0f, 1.0f),
    GRADIENT("gradient", "Gradient", "Vibrant multi-color blend", 20f, 2.5f, 0f, 1.0f),
    GLASS("glass", "Glass", "Translucent glassmorphism", 20f, 1.0f, 1.2f, 0.62f),
    SQUARE("square", "Square", "Sharp geometric corners", 6f, 1.0f, 0.6f, 1.0f),
    SOFT_SHADOW("soft_shadow", "Soft Shadow", "Elevated floating card", 20f, 7.0f, 0f, 1.0f),
    NEON("neon", "Neon", "Modern luminous glow", 18f, 5.0f, 1.8f, 0.94f);

    companion object {
        fun fromRaw(raw: String?): MessageBubbleStyle =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: CLASSIC
    }
}

enum class MessageFontFamily(val raw: String, val label: String) {
    DEFAULT("default", "Default"),
    SANS_SERIF("sans", "Sans"),
    SERIF("serif", "Serif"),
    MONOSPACE("mono", "Mono"),
    CURSIVE("cursive", "Cursive");

    companion object {
        fun fromRaw(raw: String?): MessageFontFamily =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: DEFAULT
    }
}

enum class AvatarVerticalPosition(val raw: String, val label: String) {
    TOP("top", "Top"),
    CENTER("center", "Center"),
    BOTTOM("bottom", "Bottom");

    companion object {
        fun fromRaw(raw: String?): AvatarVerticalPosition =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: BOTTOM
    }
}

enum class BubbleGradientPreset(
    val raw: String,
    val label: String,
    val outgoingColors: List<Color>,
    val incomingColors: List<Color>,
    val neonGlow: Color
) {
    INDIGO_VIOLET(
        raw = "indigo_violet",
        label = "Indigo",
        outgoingColors = listOf(Color(0xFF4F46E5), Color(0xFF7C3AED)),
        incomingColors = listOf(Color(0xFF2B2D42), Color(0xFF3F4568)),
        neonGlow = Color(0xFF8B5CF6)
    ),
    OCEAN_CYAN(
        raw = "ocean_cyan",
        label = "Ocean",
        outgoingColors = listOf(Color(0xFF0284C7), Color(0xFF00B8B0)),
        incomingColors = listOf(Color(0xFF153243), Color(0xFF284B63)),
        neonGlow = Color(0xFF22D3EE)
    ),
    SUNSET_ROSE(
        raw = "sunset_rose",
        label = "Sunset",
        outgoingColors = listOf(Color(0xFFEC4899), Color(0xFFF97316)),
        incomingColors = listOf(Color(0xFF3D223B), Color(0xFF5C2D4C)),
        neonGlow = Color(0xFFF472B6)
    ),
    EMERALD_TEAL(
        raw = "emerald_teal",
        label = "Emerald",
        outgoingColors = listOf(Color(0xFF059669), Color(0xFF14B8A6)),
        incomingColors = listOf(Color(0xFF132F2B), Color(0xFF1F4B45)),
        neonGlow = Color(0xFF34D399)
    ),
    AURORA_GOLD(
        raw = "aurora_gold",
        label = "Aurora",
        outgoingColors = listOf(Color(0xFF6366F1), Color(0xFFF59E0B)),
        incomingColors = listOf(Color(0xFF262A44), Color(0xFF3A3555)),
        neonGlow = Color(0xFFFBBF24)
    ),
    NEON_CYBER(
        raw = "neon_cyber",
        label = "Cyber",
        outgoingColors = listOf(Color(0xFF00E5FF), Color(0xFF7C3AED)),
        incomingColors = listOf(Color(0xFF12182B), Color(0xFF1E2942)),
        neonGlow = Color(0xFF00E5FF)
    );

    companion object {
        fun fromRaw(raw: String?): BubbleGradientPreset =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: INDIGO_VIOLET
    }
}

data class ChatAppearanceConfig(
    val bubbleStyle: MessageBubbleStyle = MessageBubbleStyle.CLASSIC,
    val useSeparateStyles: Boolean = false,
    val incomingBubbleStyle: MessageBubbleStyle = MessageBubbleStyle.CLASSIC,
    val outgoingBubbleStyle: MessageBubbleStyle = MessageBubbleStyle.CLASSIC,
    val showIncomingAvatar: Boolean = true,
    val showOutgoingAvatar: Boolean = false,
    val avatarSizeDp: Float = 30f,
    val avatarPosition: AvatarVerticalPosition = AvatarVerticalPosition.BOTTOM,
    val customIncomingColorHex: String = "",
    val customOutgoingColorHex: String = "",
    val customTextColorHex: String = "",
    val cornerRadiusDp: Float = 16f,
    val bubblePaddingH: Float = 12f,
    val bubblePaddingV: Float = 8f,
    val fontFamily: MessageFontFamily = MessageFontFamily.DEFAULT,
    val fontSizeSp: Float = 15f,
    val messageSpacingDp: Float = 6f,
    val bubbleOpacity: Float = 1.0f,
    val shadowElevationDp: Float = 1.0f,
    val borderWidthDp: Float = 0f,
    val gradientPreset: BubbleGradientPreset = BubbleGradientPreset.INDIGO_VIOLET,
    val globalWallpaperThemeId: String = ""
) {
    fun effectiveStyle(isMine: Boolean): MessageBubbleStyle = when {
        useSeparateStyles && isMine -> outgoingBubbleStyle
        useSeparateStyles && !isMine -> incomingBubbleStyle
        else -> bubbleStyle
    }

    fun applyStylePreset(style: MessageBubbleStyle): ChatAppearanceConfig = copy(
        bubbleStyle = style,
        useSeparateStyles = false,
        incomingBubbleStyle = style,
        outgoingBubbleStyle = style,
        cornerRadiusDp = style.defaultCornerDp,
        shadowElevationDp = style.defaultShadowDp,
        borderWidthDp = style.defaultBorderDp,
        bubbleOpacity = style.defaultOpacity
    )

    fun toJson(): String = JSONObject().apply {
        put("bubbleStyle", bubbleStyle.raw)
        put("useSeparateStyles", useSeparateStyles)
        put("incomingBubbleStyle", incomingBubbleStyle.raw)
        put("outgoingBubbleStyle", outgoingBubbleStyle.raw)
        put("showIncomingAvatar", showIncomingAvatar)
        put("showOutgoingAvatar", showOutgoingAvatar)
        put("avatarSizeDp", avatarSizeDp.toDouble())
        put("avatarPosition", avatarPosition.raw)
        put("customIncomingColorHex", customIncomingColorHex)
        put("customOutgoingColorHex", customOutgoingColorHex)
        put("customTextColorHex", customTextColorHex)
        put("cornerRadiusDp", cornerRadiusDp.toDouble())
        put("bubblePaddingH", bubblePaddingH.toDouble())
        put("bubblePaddingV", bubblePaddingV.toDouble())
        put("fontFamily", fontFamily.raw)
        put("fontSizeSp", fontSizeSp.toDouble())
        put("messageSpacingDp", messageSpacingDp.toDouble())
        put("bubbleOpacity", bubbleOpacity.toDouble())
        put("shadowElevationDp", shadowElevationDp.toDouble())
        put("borderWidthDp", borderWidthDp.toDouble())
        put("gradientPreset", gradientPreset.raw)
        put("globalWallpaperThemeId", globalWallpaperThemeId)
    }.toString()

    companion object {
        fun fromJson(raw: String?): ChatAppearanceConfig {
            if (raw.isNullOrBlank()) return ChatAppearanceConfig()
            return try {
                val obj = JSONObject(raw)
                val baseStyle = MessageBubbleStyle.fromRaw(obj.optString("bubbleStyle"))
                ChatAppearanceConfig(
                    bubbleStyle = baseStyle,
                    useSeparateStyles = obj.optBoolean("useSeparateStyles", false),
                    incomingBubbleStyle = MessageBubbleStyle.fromRaw(
                        obj.optString("incomingBubbleStyle", baseStyle.raw)
                    ),
                    outgoingBubbleStyle = MessageBubbleStyle.fromRaw(
                        obj.optString("outgoingBubbleStyle", baseStyle.raw)
                    ),
                    showIncomingAvatar = obj.optBoolean("showIncomingAvatar", true),
                    showOutgoingAvatar = obj.optBoolean("showOutgoingAvatar", false),
                    avatarSizeDp = obj.optDouble("avatarSizeDp", 30.0).toFloat().coerceIn(20f, 44f),
                    avatarPosition = AvatarVerticalPosition.fromRaw(obj.optString("avatarPosition")),
                    customIncomingColorHex = obj.optString("customIncomingColorHex", ""),
                    customOutgoingColorHex = obj.optString("customOutgoingColorHex", ""),
                    customTextColorHex = obj.optString("customTextColorHex", ""),
                    cornerRadiusDp = obj.optDouble("cornerRadiusDp", 16.0).toFloat().coerceIn(4f, 28f),
                    bubblePaddingH = obj.optDouble("bubblePaddingH", 12.0).toFloat().coerceIn(6f, 22f),
                    bubblePaddingV = obj.optDouble("bubblePaddingV", 8.0).toFloat().coerceIn(4f, 16f),
                    fontFamily = MessageFontFamily.fromRaw(obj.optString("fontFamily")),
                    fontSizeSp = obj.optDouble("fontSizeSp", 15.0).toFloat().coerceIn(12f, 22f),
                    messageSpacingDp = obj.optDouble("messageSpacingDp", 6.0).toFloat().coerceIn(2f, 18f),
                    bubbleOpacity = obj.optDouble("bubbleOpacity", 1.0).toFloat().coerceIn(0.35f, 1.0f),
                    shadowElevationDp = obj.optDouble("shadowElevationDp", 1.0).toFloat().coerceIn(0f, 10f),
                    borderWidthDp = obj.optDouble("borderWidthDp", 0.0).toFloat().coerceIn(0f, 3f),
                    gradientPreset = BubbleGradientPreset.fromRaw(obj.optString("gradientPreset")),
                    globalWallpaperThemeId = obj.optString("globalWallpaperThemeId", "")
                )
            } catch (_: Exception) {
                ChatAppearanceConfig()
            }
        }
    }
}

object ChatCustomizationStore {
    private const val PREFS_NAME = "pipchat_chat_customization_prefs"
    private const val KEY_GLOBAL = "global_config_json"
    private const val KEY_CHAT_PREFIX = "chat_override_"

    private val _globalConfig = MutableStateFlow(ChatAppearanceConfig())
    val globalConfig: StateFlow<ChatAppearanceConfig> = _globalConfig.asStateFlow()

    private val _perChatOverrides = MutableStateFlow<Map<String, ChatAppearanceConfig>>(emptyMap())
    val perChatOverrides: StateFlow<Map<String, ChatAppearanceConfig>> = _perChatOverrides.asStateFlow()

    @Volatile
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val global = ChatAppearanceConfig.fromJson(prefs.getString(KEY_GLOBAL, null))
        val overrides = mutableMapOf<String, ChatAppearanceConfig>()
        prefs.all.forEach { (key, value) ->
            if (key.startsWith(KEY_CHAT_PREFIX) && value is String) {
                val chatId = key.removePrefix(KEY_CHAT_PREFIX)
                if (chatId.isNotBlank()) {
                    overrides[chatId] = ChatAppearanceConfig.fromJson(value)
                }
            }
        }
        _globalConfig.value = global
        _perChatOverrides.value = overrides
        loaded = true
    }

    fun saveGlobal(context: Context, config: ChatAppearanceConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_GLOBAL, config.toJson())
            .apply()
        _globalConfig.value = config
    }

    fun saveForChat(context: Context, chatId: String, config: ChatAppearanceConfig) {
        if (chatId.isBlank()) {
            saveGlobal(context, config)
            return
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CHAT_PREFIX + chatId, config.toJson())
            .apply()
        _perChatOverrides.value = _perChatOverrides.value.toMutableMap().apply {
            put(chatId, config)
        }
    }

    fun clearChatOverride(context: Context, chatId: String) {
        if (chatId.isBlank()) return
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_CHAT_PREFIX + chatId)
            .apply()
        _perChatOverrides.value = _perChatOverrides.value.toMutableMap().apply {
            remove(chatId)
        }
    }

    fun resetGlobalToDefault(context: Context) {
        saveGlobal(context, ChatAppearanceConfig())
    }

    fun effectiveConfig(chatId: String?): ChatAppearanceConfig {
        if (!chatId.isNullOrBlank()) {
            _perChatOverrides.value[chatId]?.let { return it }
        }
        return _globalConfig.value
    }

    fun hasOverride(chatId: String?): Boolean =
        !chatId.isNullOrBlank() && _perChatOverrides.value.containsKey(chatId)
}

object ChatColorPalette {
    val incomingSwatches = listOf(
        "#FFFFFF", "#F1F5F9", "#EEF2FF", "#ECFDF5", "#FEF3C7",
        "#FCE7F3", "#E0F2FE", "#1E293B", "#1F2C34", "#27272A"
    )
    val outgoingSwatches = listOf(
        "#E2E4FF", "#4F46E5", "#005C4B", "#DCF8C6", "#2563EB",
        "#0891B2", "#7C3AED", "#DB2777", "#EA580C", "#18181B"
    )
    val textSwatches = listOf(
        "#111827", "#1E293B", "#FFFFFF", "#F8FAFC", "#E0F2FE",
        "#FEF08A", "#A7F3D0", "#FBCFE8"
    )
}
