package com.example.ui.theme

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppThemeMode(val raw: String, val labelBn: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        fun fromRaw(raw: String): AppThemeMode = entries.firstOrNull { it.raw == raw } ?: SYSTEM
    }
}

enum class AppAccentStyle(
    val raw: String,
    val labelBn: String,
    val primaryLight: Color,
    val primaryDark: Color,
    val bubbleLight: Color,
    val bubbleDark: Color,
    val headerLight: Color
) {
    INDIGO(
        raw = "indigo",
        labelBn = "Violet",
        primaryLight = IndigoPrimary,
        primaryDark = IndigoPrimaryDark,
        bubbleLight = OutgoingBubbleLight,
        bubbleDark = OutgoingBubbleDark,
        headerLight = DeepIndigoHeader
    ),
    CYAN(
        raw = "cyan",
        labelBn = "Aqua",
        primaryLight = Color(0xFF28B5A8),
        primaryDark = Color(0xFF66E2D6),
        bubbleLight = Color(0xFFD2F5F1),
        bubbleDark = Color(0xFF144B4E),
        headerLight = Color(0xFFE1F2F0)
    ),
    VIOLET(
        raw = "violet",
        labelBn = "Iris",
        primaryLight = Color(0xFF835AF6),
        primaryDark = Color(0xFFBBA4FF),
        bubbleLight = Color(0xFFECE3FF),
        bubbleDark = Color(0xFF3E2672),
        headerLight = Color(0xFFEDE6FA)
    ),
    ROSE(
        raw = "rose",
        labelBn = "Peach",
        primaryLight = Color(0xFFDF7363),
        primaryDark = Color(0xFFFFB2A3),
        bubbleLight = Color(0xFFFDE4DC),
        bubbleDark = Color(0xFF5D2B2A),
        headerLight = Color(0xFFF5E5DF)
    );

    companion object {
        fun fromRaw(raw: String): AppAccentStyle = entries.firstOrNull { it.raw == raw } ?: INDIGO
    }
}

data class AppearanceSettings(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val accentStyle: AppAccentStyle = AppAccentStyle.INDIGO
)

object AppAppearanceStore {
    private const val PREFS_NAME = "alaap_appearance_prefs"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_ACCENT_STYLE = "accent_style"

    private val _settings = MutableStateFlow(AppearanceSettings())
    val settings: StateFlow<AppearanceSettings> = _settings.asStateFlow()

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _settings.value = AppearanceSettings(
            themeMode = AppThemeMode.fromRaw(prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.raw).orEmpty()),
            accentStyle = AppAccentStyle.fromRaw(prefs.getString(KEY_ACCENT_STYLE, AppAccentStyle.INDIGO.raw).orEmpty())
        )
    }

    fun setThemeMode(context: Context, mode: AppThemeMode) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_THEME_MODE, mode.raw).apply()
        _settings.value = _settings.value.copy(themeMode = mode)
    }

    fun setAccentStyle(context: Context, style: AppAccentStyle) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_ACCENT_STYLE, style.raw).apply()
        _settings.value = _settings.value.copy(accentStyle = style)
    }
}

@Immutable
data class BartaExtendedColors(
    val headerContainer: Color,
    val onHeaderContainer: Color,
    val chatCanvas: Color,
    val outgoingBubble: Color,
    val onOutgoingBubble: Color,
    val incomingBubble: Color,
    val onIncomingBubble: Color,
    val readTick: Color,
    val unreadBadge: Color,
    val onUnreadBadge: Color,
    val starAccent: Color,
    val subtleDivider: Color,
    val mutedText: Color,
    val isDark: Boolean
)

val LocalBartaColors = staticCompositionLocalOf {
    BartaExtendedColors(
        headerContainer = DeepIndigoHeader,
        onHeaderContainer = LightOnSurface,
        chatCanvas = CoolMistChatCanvas,
        outgoingBubble = OutgoingBubbleLight,
        onOutgoingBubble = LightOnSurface,
        incomingBubble = IncomingBubbleLight,
        onIncomingBubble = LightOnSurface,
        readTick = ReadTickCyan,
        unreadBadge = IndigoPrimary,
        onUnreadBadge = Color.White,
        starAccent = StarGold,
        subtleDivider = LightDivider,
        mutedText = LightOnSurfaceMuted,
        isDark = false
    )
}

/**
 * Centralized pop-up shape token used across every AlertDialog, Dialog,
 * ModalBottomSheet, DropdownMenu, and DatePickerDialog in the app — ensuring
 * a crisp square silhouette with subtle rounded corners matching the app theme.
 */
object AppPopupShape {
    val CornerRadius = 8.dp
    val Dialog = RoundedCornerShape(CornerRadius)
    val Sheet = RoundedCornerShape(topStart = CornerRadius, topEnd = CornerRadius)
    val Menu = RoundedCornerShape(CornerRadius)
}

// Unified square-with-subtle-rounding shape scale so all current & future Material 3 pop-ups match
private val AlaapShapes = Shapes(
    small = RoundedCornerShape(AppPopupShape.CornerRadius),
    medium = RoundedCornerShape(AppPopupShape.CornerRadius),
    large = RoundedCornerShape(AppPopupShape.CornerRadius),
    extraLarge = RoundedCornerShape(AppPopupShape.CornerRadius)
)

@Composable
fun BartaTheme(
    appearance: AppearanceSettings = AppearanceSettings(),
    fontScale: Float = 1.0f,
    content: @Composable () -> Unit
) {
    val darkTheme = when (appearance.themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    val accent = appearance.accentStyle

    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = accent.primaryDark,
            onPrimary = Color(0xFF14112B),
            primaryContainer = accent.bubbleDark,
            onPrimaryContainer = DarkOnSurface,
            secondary = ElectricCyan,
            onSecondary = Color(0xFF062523),
            secondaryContainer = DarkSurfaceVariant,
            onSecondaryContainer = DarkOnSurface,
            tertiary = RoseAccent,
            background = DarkBackground,
            onBackground = DarkOnSurface,
            surface = DarkSurface,
            onSurface = DarkOnSurface,
            surfaceVariant = DarkSurfaceVariant,
            onSurfaceVariant = DarkOnSurfaceMuted,
            outline = Color(0x38FFFFFF),
            outlineVariant = DarkDivider,
            error = DarkErrorCrimson,
            onError = Color(0xFF5D0008)
        )
    } else {
        lightColorScheme(
            primary = accent.primaryLight,
            onPrimary = Color.White,
            primaryContainer = accent.bubbleLight,
            onPrimaryContainer = OnLavenderContainer,
            secondary = ElectricCyan,
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFD6F6F2),
            onSecondaryContainer = Color(0xFF0E4742),
            tertiary = RoseAccent,
            background = LightBackground,
            onBackground = LightOnSurface,
            surface = Color(0x99FFFFFF),
            onSurface = LightOnSurface,
            surfaceVariant = LightSurfaceVariant,
            onSurfaceVariant = LightOnSurfaceMuted,
            outline = Color(0x99FFFFFF),
            outlineVariant = LightDivider,
            error = ErrorCrimson,
            onError = Color.White
        )
    }

    val extendedColors = if (darkTheme) {
        BartaExtendedColors(
            headerContainer = MidnightIndigoHeader.copy(alpha = 0.86f),
            onHeaderContainer = DarkOnSurface,
            chatCanvas = DarkChatCanvas,
            outgoingBubble = accent.bubbleDark,
            onOutgoingBubble = DarkOnSurface,
            incomingBubble = IncomingBubbleDark,
            onIncomingBubble = DarkOnSurface,
            readTick = accent.primaryDark,
            unreadBadge = accent.primaryDark,
            onUnreadBadge = Color(0xFF14112B),
            starAccent = StarGold,
            subtleDivider = DarkDivider,
            mutedText = DarkOnSurfaceMuted,
            isDark = true
        )
    } else {
        BartaExtendedColors(
            headerContainer = accent.headerLight.copy(alpha = 0.78f),
            onHeaderContainer = LightOnSurface,
            chatCanvas = CoolMistChatCanvas,
            outgoingBubble = accent.bubbleLight,
            onOutgoingBubble = LightOnSurface,
            incomingBubble = IncomingBubbleLight,
            onIncomingBubble = LightOnSurface,
            readTick = accent.primaryLight,
            unreadBadge = accent.primaryLight,
            onUnreadBadge = Color.White,
            starAccent = StarGold,
            subtleDivider = LightDivider,
            mutedText = LightOnSurfaceMuted,
            isDark = false
        )
    }

    val scaledTypography = if (fontScale == 1.0f) {
        BartaTypography
    } else {
        BartaTypography.copy(
            displaySmall = BartaTypography.displaySmall.copy(fontSize = BartaTypography.displaySmall.fontSize * fontScale),
            headlineSmall = BartaTypography.headlineSmall.copy(fontSize = BartaTypography.headlineSmall.fontSize * fontScale),
            titleLarge = BartaTypography.titleLarge.copy(fontSize = BartaTypography.titleLarge.fontSize * fontScale),
            titleMedium = BartaTypography.titleMedium.copy(fontSize = BartaTypography.titleMedium.fontSize * fontScale),
            titleSmall = BartaTypography.titleSmall.copy(fontSize = BartaTypography.titleSmall.fontSize * fontScale),
            bodyLarge = BartaTypography.bodyLarge.copy(fontSize = BartaTypography.bodyLarge.fontSize * fontScale),
            bodyMedium = BartaTypography.bodyMedium.copy(fontSize = BartaTypography.bodyMedium.fontSize * fontScale),
            bodySmall = BartaTypography.bodySmall.copy(fontSize = BartaTypography.bodySmall.fontSize * fontScale),
            labelLarge = BartaTypography.labelLarge.copy(fontSize = BartaTypography.labelLarge.fontSize * fontScale),
            labelMedium = BartaTypography.labelMedium.copy(fontSize = BartaTypography.labelMedium.fontSize * fontScale),
            labelSmall = BartaTypography.labelSmall.copy(fontSize = BartaTypography.labelSmall.fontSize * fontScale)
        )
    }

    CompositionLocalProvider(LocalBartaColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = scaledTypography,
            shapes = AlaapShapes,
            content = content
        )
    }
}
