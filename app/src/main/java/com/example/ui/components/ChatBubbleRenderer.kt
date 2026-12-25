package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Done
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.settings.AvatarVerticalPosition
import com.example.settings.ChatAppearanceConfig
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import coil.compose.AsyncImage
import com.example.settings.ChatWallpaperTheme
import com.example.settings.MessageBubbleStyle
import com.example.settings.MessageFontFamily
import com.example.ui.theme.BartaExtendedColors
import com.example.ui.theme.LocalBartaColors

data class ResolvedBubbleVisuals(
    val shape: Shape,
    val backgroundBrush: Brush,
    val solidHintColor: Color,
    val textColor: Color,
    val metaColor: Color,
    val tickColor: Color,
    val border: BorderStroke?,
    val elevationDp: Dp,
    val neonGlowColor: Color?,
    val fontFamily: FontFamily,
    val fontSizeSp: Float,
    val paddingH: Dp,
    val paddingV: Dp,
    val isMinimalAccent: Boolean
)

fun MessageFontFamily.toComposeFontFamily(): FontFamily = when (this) {
    MessageFontFamily.DEFAULT -> FontFamily.Default
    MessageFontFamily.SANS_SERIF -> FontFamily.SansSerif
    MessageFontFamily.SERIF -> FontFamily.Serif
    MessageFontFamily.MONOSPACE -> FontFamily.Monospace
    MessageFontFamily.CURSIVE -> FontFamily.Cursive
}

fun AvatarVerticalPosition.toVerticalAlignment(): Alignment.Vertical = when (this) {
    AvatarVerticalPosition.TOP -> Alignment.Top
    AvatarVerticalPosition.CENTER -> Alignment.CenterVertically
    AvatarVerticalPosition.BOTTOM -> Alignment.Bottom
}

fun resolveBubbleVisuals(
    config: ChatAppearanceConfig,
    isMine: Boolean,
    colors: BartaExtendedColors,
    primaryColor: Color
): ResolvedBubbleVisuals {
    val style = config.effectiveStyle(isMine)
    val radius = config.cornerRadiusDp.coerceIn(4f, 28f)
    val tail = (radius * 0.25f).coerceIn(2f, 6f)

    val shape: Shape = when (style) {
        MessageBubbleStyle.CLASSIC -> if (isMine) {
            RoundedCornerShape(topStart = radius.dp, topEnd = tail.dp, bottomStart = radius.dp, bottomEnd = radius.dp)
        } else {
            RoundedCornerShape(topStart = tail.dp, topEnd = radius.dp, bottomStart = radius.dp, bottomEnd = radius.dp)
        }
        MessageBubbleStyle.MODERN_ROUNDED -> {
            val r = radius.coerceAtLeast(20f)
            RoundedCornerShape(r.dp)
        }
        MessageBubbleStyle.MINIMAL -> RoundedCornerShape(radius.coerceAtMost(14f).dp)
        MessageBubbleStyle.WHATSAPP -> if (isMine) {
            RoundedCornerShape(topStart = radius.dp, topEnd = 2.dp, bottomStart = radius.dp, bottomEnd = radius.dp)
        } else {
            RoundedCornerShape(topStart = 2.dp, topEnd = radius.dp, bottomStart = radius.dp, bottomEnd = radius.dp)
        }
        MessageBubbleStyle.TELEGRAM -> if (isMine) {
            RoundedCornerShape(topStart = radius.dp, topEnd = radius.dp, bottomStart = radius.dp, bottomEnd = 3.dp)
        } else {
            RoundedCornerShape(topStart = radius.dp, topEnd = radius.dp, bottomStart = 3.dp, bottomEnd = radius.dp)
        }
        MessageBubbleStyle.GRADIENT -> RoundedCornerShape(radius.dp)
        MessageBubbleStyle.GLASS -> RoundedCornerShape(radius.dp)
        MessageBubbleStyle.SQUARE -> RoundedCornerShape(radius.coerceAtMost(8f).dp)
        MessageBubbleStyle.SOFT_SHADOW -> RoundedCornerShape(radius.dp)
        MessageBubbleStyle.NEON -> RoundedCornerShape(radius.dp)
    }

    val customHex = if (isMine) config.customOutgoingColorHex else config.customIncomingColorHex
    val customColor = customHex.takeIf { it.isNotBlank() }?.let { parseColorSafe(it) }
    val alpha = config.bubbleOpacity.coerceIn(0.35f, 1.0f)

    val baseSolidColor: Color = customColor ?: when (style) {
        MessageBubbleStyle.WHATSAPP -> if (isMine) {
            if (colors.isDark) Color(0xFF005C4B) else Color(0xFFD9FDD3)
        } else {
            if (colors.isDark) Color(0xFF202C33) else Color(0xFFFFFFFF)
        }
        MessageBubbleStyle.TELEGRAM -> if (isMine) {
            if (colors.isDark) Color(0xFF2B5278) else Color(0xFFEFFFE0)
        } else {
            if (colors.isDark) Color(0xFF182533) else Color(0xFFFFFFFF)
        }
        MessageBubbleStyle.GLASS -> if (isMine) {
            if (colors.isDark) Color(0xFF334155) else Color(0xFF6366F1)
        } else {
            if (colors.isDark) Color(0xFF1E293B) else Color(0xFFFFFFFF)
        }
        MessageBubbleStyle.NEON -> if (isMine) {
            Color(0xFF111827)
        } else {
            Color(0xFF0F172A)
        }
        MessageBubbleStyle.MINIMAL -> if (isMine) {
            primaryColor.copy(alpha = if (colors.isDark) 0.18f else 0.10f)
        } else {
            if (colors.isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f)
        }
        else -> if (isMine) colors.outgoingBubble else colors.incomingBubble
    }

    val appliedAlpha = when (style) {
        MessageBubbleStyle.MINIMAL -> if (customColor != null) alpha.coerceAtMost(0.65f) else 1f
        MessageBubbleStyle.GLASS -> alpha.coerceAtMost(0.76f)
        else -> alpha
    }

    val solidWithAlpha = if (style == MessageBubbleStyle.MINIMAL && customColor == null) {
        baseSolidColor
    } else {
        baseSolidColor.copy(alpha = appliedAlpha)
    }

    val backgroundBrush: Brush = if (style == MessageBubbleStyle.GRADIENT && customColor == null) {
        val gradColors = (if (isMine) config.gradientPreset.outgoingColors else config.gradientPreset.incomingColors)
            .map { it.copy(alpha = alpha) }
        Brush.linearGradient(gradColors)
    } else {
        Brush.linearGradient(listOf(solidWithAlpha, solidWithAlpha))
    }

    val representativeColor = if (style == MessageBubbleStyle.GRADIENT && customColor == null) {
        if (isMine) config.gradientPreset.outgoingColors.first() else config.gradientPreset.incomingColors.first()
    } else {
        baseSolidColor
    }

    val effectiveIsDarkSurface = when (style) {
        MessageBubbleStyle.MINIMAL -> colors.isDark
        MessageBubbleStyle.GLASS -> colors.isDark || (isMine && customColor == null && !colors.isDark && alpha >= 0.45f)
        else -> representativeColor.luminance() < 0.48f
    }

    val explicitTextColor = config.customTextColorHex.takeIf { it.isNotBlank() }?.let { parseColorSafe(it) }
    val resolvedTextColor = explicitTextColor ?: if (effectiveIsDarkSurface) {
        Color(0xFFF8FAFC)
    } else {
        Color(0xFF111827)
    }

    val metaColor = if (explicitTextColor != null) {
        explicitTextColor.copy(alpha = 0.72f)
    } else if (effectiveIsDarkSurface) {
        Color(0xFFE2E8F0).copy(alpha = 0.78f)
    } else {
        Color(0xFF475569).copy(alpha = 0.85f)
    }

    val tickColor = when (style) {
        MessageBubbleStyle.NEON -> config.gradientPreset.neonGlow
        MessageBubbleStyle.GRADIENT -> Color(0xFF67E8F9)
        else -> if (effectiveIsDarkSurface) Color(0xFF67E8F9) else colors.readTick
    }

    val borderWidth = when {
        config.borderWidthDp > 0.1f -> config.borderWidthDp
        style == MessageBubbleStyle.NEON -> 1.6f
        style == MessageBubbleStyle.GLASS -> 1.1f
        style == MessageBubbleStyle.SQUARE -> 0.7f
        else -> 0f
    }

    val neonColor = if (style == MessageBubbleStyle.NEON) {
        if (isMine) config.gradientPreset.neonGlow else Color(0xFF38BDF8)
    } else {
        null
    }

    val border: BorderStroke? = if (borderWidth > 0.05f) {
        val strokeColor = when (style) {
            MessageBubbleStyle.NEON -> (neonColor ?: primaryColor).copy(alpha = 0.92f)
            MessageBubbleStyle.GLASS -> Color.White.copy(alpha = if (colors.isDark) 0.28f else 0.65f)
            else -> if (effectiveIsDarkSurface) Color.White.copy(alpha = 0.22f) else primaryColor.copy(alpha = 0.28f)
        }
        BorderStroke(borderWidth.dp, strokeColor)
    } else {
        null
    }

    val elevationDp = when (style) {
        MessageBubbleStyle.MINIMAL -> 0.dp
        MessageBubbleStyle.SOFT_SHADOW -> config.shadowElevationDp.coerceAtLeast(4f).dp
        MessageBubbleStyle.NEON -> config.shadowElevationDp.coerceAtLeast(4f).dp
        else -> config.shadowElevationDp.coerceIn(0f, 10f).dp
    }

    return ResolvedBubbleVisuals(
        shape = shape,
        backgroundBrush = backgroundBrush,
        solidHintColor = representativeColor,
        textColor = resolvedTextColor,
        metaColor = metaColor,
        tickColor = tickColor,
        border = border,
        elevationDp = elevationDp,
        neonGlowColor = neonColor,
        fontFamily = config.fontFamily.toComposeFontFamily(),
        fontSizeSp = config.fontSizeSp.coerceIn(12f, 22f),
        paddingH = config.bubblePaddingH.coerceIn(6f, 22f).dp,
        paddingV = config.bubblePaddingV.coerceIn(4f, 16f).dp,
        isMinimalAccent = style == MessageBubbleStyle.MINIMAL
    )
}

@Composable
fun StyledBubbleContainer(
    visuals: ResolvedBubbleVisuals,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val shadowModifier = if (visuals.elevationDp > 0.dp) {
        val spot = visuals.neonGlowColor ?: Color.Black.copy(alpha = 0.28f)
        val ambient = visuals.neonGlowColor ?: Color.Black.copy(alpha = 0.18f)
        Modifier.shadow(
            elevation = visuals.elevationDp,
            shape = visuals.shape,
            ambientColor = ambient,
            spotColor = spot,
            clip = false
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(shadowModifier)
            .clip(visuals.shape)
            .background(visuals.backgroundBrush, visuals.shape)
            .then(
                if (visuals.border != null) {
                    Modifier.border(visuals.border, visuals.shape)
                } else {
                    Modifier
                }
            )
    ) {
        content()
    }
}

@Composable
fun ChatLivePreviewCard(
    config: ChatAppearanceConfig,
    peerName: String = "Ayesha",
    peerColorHex: String = "#0EA5E9",
    peerPhotoBase64: String = "",
    myName: String = "You",
    myColorHex: String = "#4F46E5",
    myPhotoBase64: String = "",
    modifier: Modifier = Modifier
) {
    val colors = LocalBartaColors.current
    val primary = MaterialTheme.colorScheme.primary
    val incomingVisuals = resolveBubbleVisuals(config, isMine = false, colors = colors, primaryColor = primary)
    val outgoingVisuals = resolveBubbleVisuals(config, isMine = true, colors = colors, primaryColor = primary)
    val wpTheme = ChatWallpaperTheme.fromId(config.globalWallpaperThemeId)
    val bgBrush = if (wpTheme != ChatWallpaperTheme.DEFAULT) {
        Brush.verticalGradient(wpTheme.colors)
    } else {
        Brush.verticalGradient(listOf(colors.chatCanvas, colors.chatCanvas))
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        tonalElevation = 2.dp,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = modifier.fillMaxWidth()
    ) {
        val scenicRes = wpTheme.imageRes
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(bgBrush)
        ) {
            if (scenicRes != null) {
                val previewPainter = if (LocalInspectionMode.current) painterResource(scenicRes) else null
                AsyncImage(
                    model = scenicRes,
                    contentDescription = wpTheme.label,
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Color.Black.copy(
                                alpha = if (colors.isDark) wpTheme.scrimAlphaDark else wpTheme.scrimAlphaLight
                            )
                        )
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(config.messageSpacingDp.coerceIn(2f, 16f).dp)
            ) {
            // Incoming sample message
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = config.avatarPosition.toVerticalAlignment()
            ) {
                if (config.showIncomingAvatar) {
                    BartaAvatar(
                        name = peerName,
                        colorHex = peerColorHex,
                        photoBase64 = peerPhotoBase64,
                        size = config.avatarSizeDp.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                StyledBubbleContainer(
                    visuals = incomingVisuals,
                    modifier = Modifier.widthIn(max = 250.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = incomingVisuals.paddingH, vertical = incomingVisuals.paddingV),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Hey! This new chat look feels awesome ✨",
                            color = incomingVisuals.textColor,
                            fontFamily = incomingVisuals.fontFamily,
                            fontSize = incomingVisuals.fontSizeSp.sp,
                            lineHeight = (incomingVisuals.fontSizeSp * 1.28f).sp
                        )
                        Text(
                            text = "10:41 AM",
                            color = incomingVisuals.metaColor,
                            fontSize = 10.sp,
                            modifier = Modifier.align(Alignment.End)
                        )
                    }
                }
            }

            // Outgoing sample message (Read with blinking eye)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = config.avatarPosition.toVerticalAlignment()
            ) {
                StyledBubbleContainer(
                    visuals = outgoingVisuals,
                    modifier = Modifier.widthIn(max = 250.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = outgoingVisuals.paddingH, vertical = outgoingVisuals.paddingV),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Agreed! I love the custom bubble style 😊",
                            color = outgoingVisuals.textColor,
                            fontFamily = outgoingVisuals.fontFamily,
                            fontSize = outgoingVisuals.fontSizeSp.sp,
                            lineHeight = (outgoingVisuals.fontSizeSp * 1.28f).sp
                        )
                        Row(
                            modifier = Modifier.align(Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "10:42 AM",
                                color = outgoingVisuals.metaColor,
                                fontSize = 10.sp
                            )
                            BlinkingEyeSeenIcon(
                                tint = outgoingVisuals.tickColor,
                                contentDescription = "Read",
                                size = 16.dp
                            )
                        }
                    }
                }
                if (config.showOutgoingAvatar) {
                    Spacer(modifier = Modifier.width(6.dp))
                    BartaAvatar(
                        name = myName,
                        colorHex = myColorHex,
                        photoBase64 = myPhotoBase64,
                        size = config.avatarSizeDp.dp
                    )
                }
            }

            // Second compact outgoing sample (Sent status)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = config.avatarPosition.toVerticalAlignment()
            ) {
                StyledBubbleContainer(
                    visuals = outgoingVisuals,
                    modifier = Modifier.widthIn(max = 220.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = outgoingVisuals.paddingH, vertical = (outgoingVisuals.paddingV * 0.85f)),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Looks clean!",
                            color = outgoingVisuals.textColor,
                            fontFamily = outgoingVisuals.fontFamily,
                            fontSize = outgoingVisuals.fontSizeSp.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "10:42 AM",
                                color = outgoingVisuals.metaColor,
                                fontSize = 10.sp
                            )
                            Icon(
                                imageVector = Icons.Filled.Done,
                                contentDescription = "Sent",
                                tint = outgoingVisuals.metaColor,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
                if (config.showOutgoingAvatar) {
                    Spacer(modifier = Modifier.width(6.dp))
                    BartaAvatar(
                        name = myName,
                        colorHex = myColorHex,
                        photoBase64 = myPhotoBase64,
                        size = config.avatarSizeDp.dp
                    )
                }
            }
        }
        }
    }
}
