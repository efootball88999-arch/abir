package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.settings.ChatCardAlertConfig
import com.example.settings.ChatCardAnimationStyle
import kotlin.math.PI
import kotlin.math.sin
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Re-export brand tokens harmonized with the Liquid Glass Kit palette
val PipBlue = LiquidGlass.Violet
val PipBlueLight = LiquidGlass.VioletSoft
val PipRingPurple = LiquidGlass.Aqua
val PipOnlineDot = Color(0xFF22C55E)
val PipBadgeRed = Color(0xFFE5484D)
val PipInk = LiquidGlass.Graphite
val PipMuted = LiquidGlass.SlateMuted

@Composable
fun PipChatBackdrop(
    isDark: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    LiquidGlassBackdrop(isDark = isDark, modifier = modifier, content = content)
}

@Composable
fun PipChatLogoMark(
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .shadow(
                elevation = 8.dp,
                shape = LiquidGlass.SmallShape,
                ambientColor = LiquidGlass.Violet.copy(alpha = 0.35f),
                spotColor = LiquidGlass.Aqua.copy(alpha = 0.35f)
            )
            .clip(LiquidGlass.SmallShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = 0.92f), Color(0xFFEFF3FF).copy(alpha = 0.84f))
                )
            )
            .border(
                width = 1.2.dp,
                brush = Brush.linearGradient(
                    colors = listOf(Color.White, LiquidGlass.VioletSoft.copy(alpha = 0.55f), LiquidGlass.AquaSoft.copy(alpha = 0.7f))
                ),
                shape = LiquidGlass.SmallShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.68f)) {
            val w = this.size.width
            val h = this.size.height
            val r = w * 0.42f
            val cx = w * 0.5f
            val cy = h * 0.46f

            val bubbleBrush = Brush.linearGradient(
                colors = listOf(LiquidGlass.VioletSoft, LiquidGlass.Violet, LiquidGlass.Aqua),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            )

            val tail = Path().apply {
                moveTo(cx - r * 0.55f, cy + r * 0.55f)
                lineTo(cx - r * 0.82f, h * 0.94f)
                lineTo(cx - r * 0.12f, cy + r * 0.78f)
                close()
            }
            drawPath(path = tail, brush = bubbleBrush)
            drawCircle(brush = bubbleBrush, radius = r, center = Offset(cx, cy))

            val dotR = w * 0.07f
            val dotGap = w * 0.19f
            listOf(-dotGap, 0f, dotGap).forEach { dx ->
                drawCircle(color = Color.White, radius = dotR, center = Offset(cx + dx, cy))
            }
        }
    }
}

@Composable
fun PipHeaderCircleButton(
    icon: ImageVector,
    contentDescription: String,
    isDark: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val iconTint = if (isDark) LiquidGlass.DarkInk else PipInk

    IconButton(
        onClick = onClick,
        modifier = Modifier.testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .liquidGlassSurface(
                    shape = CircleShape,
                    isDark = isDark,
                    borderWidth = 1.2.dp,
                    shadowElevation = 5.dp,
                    causticColor = LiquidGlass.Violet
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Search tray matching the reference image's frosted glass container
 * with a crisp pure-white inner search pill and glossy Violet circular AI button.
 */
@Composable
fun PipSearchPill(
    query: String,
    onQueryChange: (String) -> Unit,
    isDark: Boolean,
    onAiClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val textColor = if (isDark) LiquidGlass.DarkInk else PipInk
    val hintColor = if (isDark) LiquidGlass.DarkMuted else PipMuted

    Box(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = LiquidGlass.CardShape,
                isDark = isDark,
                tintBrush = if (isDark) {
                    Brush.linearGradient(
                        listOf(
                            LiquidGlass.Aqua.copy(alpha = 0.22f),
                            Color(0xFF20253A).copy(alpha = 0.60f),
                            LiquidGlass.Violet.copy(alpha = 0.24f)
                        )
                    )
                } else {
                    Brush.linearGradient(
                        listOf(
                            LiquidGlass.SkyGlow.copy(alpha = 0.56f),
                            Color.White.copy(alpha = 0.44f),
                            LiquidGlass.Periwinkle.copy(alpha = 0.48f)
                        )
                    )
                },
                borderWidth = 1.3.dp,
                shadowElevation = 10.dp,
                causticColor = LiquidGlass.Aqua,
                iridescentBorder = true
            )
            .padding(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Crisp nested white pill input matching "Search projects..."
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .shadow(
                        elevation = 2.dp,
                        shape = LiquidGlass.PillShape,
                        ambientColor = Color.Black.copy(alpha = 0.06f),
                        spotColor = Color.Black.copy(alpha = 0.08f)
                    )
                    .clip(LiquidGlass.PillShape)
                    .background(
                        if (isDark) Color(0xFF1A2032).copy(alpha = 0.92f)
                        else LiquidGlass.PurePill
                    )
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = hintColor,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Search or ask AI...",
                            color = hintColor,
                            fontSize = 14.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(color = textColor, fontSize = 14.5.sp),
                        cursorBrush = SolidColor(LiquidGlass.Violet),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_chats_input")
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.testTag("search_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Clear",
                            tint = hintColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Glossy Liquid Violet circular button matching the reference's right "+" button
            IconButton(
                onClick = onAiClick,
                modifier = Modifier.testTag("search_ai_sparkle_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .shadow(
                            elevation = 8.dp,
                            shape = CircleShape,
                            ambientColor = LiquidGlass.Violet.copy(alpha = 0.48f),
                            spotColor = LiquidGlass.Violet.copy(alpha = 0.56f)
                        )
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(
                                listOf(LiquidGlass.VioletSoft, LiquidGlass.Violet, LiquidGlass.VioletDeep)
                            )
                        )
                        .border(
                            width = 1.2.dp,
                            brush = Brush.linearGradient(
                                listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0.2f))
                            ),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = "AI Assistant",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun PipCreateStoryCard(
    isDark: Boolean,
    onClick: () -> Unit
) {
    val labelColor = if (isDark) LiquidGlass.DarkInk else PipInk

    Box(
        modifier = Modifier
            .size(width = 86.dp, height = 104.dp)
            .liquidGlassSurface(
                shape = LiquidGlass.CardShape,
                isDark = isDark,
                tintBrush = iridescentGlassBrush(isDark),
                borderWidth = 1.3.dp,
                shadowElevation = 7.dp,
                causticColor = LiquidGlass.Violet,
                iridescentBorder = true
            )
            .clickable(onClick = onClick)
            .testTag("my_status_card"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .shadow(
                        elevation = 5.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black.copy(alpha = 0.14f),
                        spotColor = LiquidGlass.Violet.copy(alpha = 0.25f)
                    )
                    .clip(CircleShape)
                    .background(LiquidGlass.PurePill),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Create Story",
                    tint = PipInk,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                text = "Create\nStory",
                color = labelColor,
                fontSize = 11.5.sp,
                lineHeight = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun PipStoryAvatarItem(
    name: String,
    colorHex: String,
    photoBase64: String,
    isOnline: Boolean,
    isViewed: Boolean,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val ringBrush = if (isViewed) {
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.5f), Color(0xFFB5BAC9)))
    } else {
        Brush.sweepGradient(
            listOf(LiquidGlass.Violet, LiquidGlass.Peach, LiquidGlass.Aqua, LiquidGlass.VioletSoft, LiquidGlass.Violet)
        )
    }
    val innerGapColor = if (isDark) Color(0xFF1A1F30) else Color(0xFFF6F4F7)
    val labelColor = if (isDark) LiquidGlass.DarkInk else PipInk
    val firstName = name.trim().substringBefore(" ").ifBlank { name }.take(10)

    Column(
        modifier = Modifier
            .width(78.dp)
            .clip(LiquidGlass.SmallShape)
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier.size(72.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(
                        elevation = if (isViewed) 2.dp else 6.dp,
                        shape = CircleShape,
                        ambientColor = LiquidGlass.Violet.copy(alpha = 0.25f),
                        spotColor = LiquidGlass.Aqua.copy(alpha = 0.28f)
                    )
                    .clip(CircleShape)
                    .background(ringBrush)
                    .padding(2.8.dp)
                    .clip(CircleShape)
                    .background(innerGapColor)
                    .padding(2.2.dp),
                contentAlignment = Alignment.Center
            ) {
                BartaAvatar(
                    name = name,
                    colorHex = colorHex,
                    photoBase64 = photoBase64,
                    size = 62.dp,
                    isOnline = false
                )
            }
            if (isOnline) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .align(Alignment.BottomEnd)
                        .offset(x = (-1).dp, y = (-1).dp)
                        .shadow(3.dp, CircleShape, spotColor = PipOnlineDot.copy(alpha = 0.65f))
                        .clip(CircleShape)
                        .background(if (isDark) Color(0xFF141826) else Color.White)
                        .padding(2.5.dp)
                        .clip(CircleShape)
                        .background(PipOnlineDot)
                )
            }
        }
        Text(
            text = firstName,
            color = labelColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PipFloatingChatCard(
    title: String,
    preview: String,
    timeLabel: String,
    avatarColorHex: String,
    avatarPhotoBase64: String,
    chatKind: com.example.model.ChatKind,
    isOnline: Boolean,
    isHighlighted: Boolean,
    isPinned: Boolean,
    isTyping: Boolean,
    isSentByMe: Boolean,
    unreadCount: Int = 0,
    isAlertAnimating: Boolean = false,
    alertConfig: ChatCardAlertConfig = ChatCardAlertConfig(),
    isDark: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    testTag: String
) {
    val hasUnreadBadge = unreadCount > 0
    val titleColor = if (isDark) LiquidGlass.DarkInk else PipInk
    val subColor = when {
        isTyping -> LiquidGlass.Violet
        hasUnreadBadge && !isDark -> Color(0xFF232736)
        isDark -> LiquidGlass.DarkMuted
        else -> PipMuted
    }

    val shouldAnimate = isAlertAnimating && alertConfig.enabled
    val cycleMs = (1200f * alertConfig.speed.durationFactor).toInt().coerceIn(500, 2400)
    val phase = if (shouldAnimate) {
        val transition = rememberInfiniteTransition(label = "chat_card_alert")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = cycleMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "chat_card_phase"
        )
        p
    } else {
        0f
    }

    val onlinePulse = if (isOnline && chatKind != com.example.model.ChatKind.SELF && chatKind != com.example.model.ChatKind.GROUP) {
        val transition = rememberInfiniteTransition(label = "online_dot_pulse")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "online_pulse_val"
        )
        p
    } else {
        0f
    }

    val wave = ((sin(phase * 2.0 * PI) + 1.0) * 0.5).toFloat()
    val animScale = if (shouldAnimate && alertConfig.style == ChatCardAnimationStyle.SOFT_BOUNCE) {
        1f + 0.026f * wave
    } else {
        1f
    }
    val animTranslateX = if (shouldAnimate && alertConfig.style == ChatCardAnimationStyle.SHAKE_NUDGE) {
        val shake = sin(phase * 6.0 * PI).toFloat() * (1f - phase * 0.35f)
        shake * 6f
    } else {
        0f
    }
    val animTranslateY = if (shouldAnimate && alertConfig.style == ChatCardAnimationStyle.FLOAT_LIFT) {
        -4.5f * wave
    } else {
        0f
    }
    val elevatedHighlight = isHighlighted || shouldAnimate

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .graphicsLayer {
                scaleX = animScale
                scaleY = animScale
                translationX = animTranslateX * density
                translationY = animTranslateY * density
            }
            .then(
                if (shouldAnimate && alertConfig.style == ChatCardAnimationStyle.GLOW_PULSE) {
                    Modifier.shadow(
                        elevation = (10f + 12f * wave).dp,
                        shape = LiquidGlass.CardShape,
                        ambientColor = LiquidGlass.Violet.copy(alpha = 0.25f + 0.35f * wave),
                        spotColor = LiquidGlass.Aqua.copy(alpha = 0.30f + 0.40f * wave)
                    )
                } else {
                    Modifier
                }
            )
            .liquidGlassSurface(
                shape = LiquidGlass.CardShape,
                isDark = isDark,
                tintBrush = if (elevatedHighlight) iridescentGlassBrush(isDark) else null,
                borderWidth = if (shouldAnimate) (1.6f + 1.1f * wave).dp else if (isHighlighted) 1.4.dp else 1.2.dp,
                shadowElevation = if (shouldAnimate && alertConfig.style == ChatCardAnimationStyle.FLOAT_LIFT) {
                    (10f + 8f * wave).dp
                } else if (elevatedHighlight) {
                    11.dp
                } else {
                    6.dp
                },
                causticColor = if (elevatedHighlight) LiquidGlass.Violet else Color(0xFF758099),
                iridescentBorder = elevatedHighlight
            )
            .drawWithContent {
                drawContent()
                if (shouldAnimate) {
                    val corner = CornerRadius(24.dp.toPx(), 24.dp.toPx())
                    when (alertConfig.style) {
                        ChatCardAnimationStyle.LIQUID_SHIMMER -> {
                            val bandW = size.width * 0.42f
                            val startX = -bandW + (size.width + bandW * 2f) * phase
                            drawRoundRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.White.copy(alpha = if (isDark) 0.22f else 0.50f),
                                        LiquidGlass.Aqua.copy(alpha = if (isDark) 0.20f else 0.24f),
                                        Color.Transparent
                                    ),
                                    start = Offset(startX, 0f),
                                    end = Offset(startX + bandW, size.height)
                                ),
                                cornerRadius = corner
                            )
                        }
                        ChatCardAnimationStyle.COLOR_BREATHE -> {
                            drawRoundRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        LiquidGlass.Violet.copy(alpha = 0.08f + 0.16f * wave),
                                        LiquidGlass.Aqua.copy(alpha = 0.06f + 0.18f * (1f - wave))
                                    )
                                ),
                                cornerRadius = corner
                            )
                        }
                        ChatCardAnimationStyle.BORDER_WAVE -> {
                            val sweepX = size.width * phase
                            drawRoundRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        LiquidGlass.Violet,
                                        LiquidGlass.Aqua,
                                        Color(0xFF22C55E),
                                        LiquidGlass.VioletSoft
                                    ),
                                    start = Offset(sweepX - size.width * 0.5f, 0f),
                                    end = Offset(sweepX + size.width * 0.5f, size.height)
                                ),
                                cornerRadius = corner,
                                style = Stroke(width = 3.dp.toPx())
                            )
                        }
                        ChatCardAnimationStyle.GLOW_PULSE -> {
                            drawRoundRect(
                                color = LiquidGlass.Aqua.copy(alpha = 0.35f + 0.45f * wave),
                                cornerRadius = corner,
                                style = Stroke(width = (1.5f + 1.8f * wave).dp.toPx())
                            )
                        }
                        else -> Unit
                    }
                }
            }
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 12.dp, vertical = 11.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Outer wrapper intentionally NOT clipped so the online green dot is always crisp and fully visible
            Box(
                modifier = Modifier.size(58.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (isDark) 0.14f else 0.72f))
                        .border(1.2.dp, Color.White.copy(alpha = if (isDark) 0.28f else 0.90f), CircleShape)
                        .padding(2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    BartaAvatar(
                        name = title,
                        colorHex = avatarColorHex,
                        size = 52.dp,
                        chatKind = chatKind,
                        photoBase64 = avatarPhotoBase64,
                        isOnline = false
                    )
                }
                if (isOnline && chatKind != com.example.model.ChatKind.SELF && chatKind != com.example.model.ChatKind.GROUP) {
                    // Subtle live pulsing emerald aura ring
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .align(Alignment.BottomEnd)
                            .offset(x = 1.dp, y = 1.dp)
                            .graphicsLayer {
                                val s = 1f + onlinePulse * 0.75f
                                scaleX = s
                                scaleY = s
                                alpha = (1f - onlinePulse) * 0.55f
                            }
                            .clip(CircleShape)
                            .background(PipOnlineDot)
                    )
                    // Crisp high-contrast green active indicator with solid halo ring
                    Box(
                        modifier = Modifier
                            .size(17.dp)
                            .align(Alignment.BottomEnd)
                            .offset(x = 0.5.dp, y = 0.5.dp)
                            .shadow(4.dp, CircleShape, spotColor = PipOnlineDot.copy(alpha = 0.8f))
                            .clip(CircleShape)
                            .background(if (isDark) Color(0xFF141826) else Color.White)
                            .padding(2.5.dp)
                            .clip(CircleShape)
                            .background(PipOnlineDot)
                            .testTag("${testTag}_online_dot")
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        color = titleColor,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (isPinned) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Filled.PushPin,
                            contentDescription = "Pinned",
                            tint = if (isDark) LiquidGlass.AquaSoft else LiquidGlass.Violet,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = timeLabel,
                        color = if (isDark) LiquidGlass.DarkMuted else PipMuted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = preview,
                        color = subColor,
                        fontSize = 13.5.sp,
                        fontWeight = if (hasUnreadBadge || isTyping) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    when {
                        hasUnreadBadge -> {
                            val badgeLabel = if (unreadCount > 99) "99+" else unreadCount.toString()
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
                                    .shadow(4.dp, CircleShape, spotColor = LiquidGlass.Violet.copy(alpha = 0.5f))
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(LiquidGlass.VioletSoft, LiquidGlass.Violet)
                                        )
                                    )
                                    .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                                    .padding(horizontal = if (badgeLabel.length > 1) 6.dp else 0.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = badgeLabel,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                        isSentByMe -> {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(LiquidGlass.Aqua.copy(alpha = if (isDark) 0.28f else 0.24f))
                                    .border(1.dp, LiquidGlass.Aqua.copy(alpha = 0.65f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Sent",
                                    tint = if (isDark) LiquidGlass.AquaSoft else LiquidGlass.AquaDeep,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PipGlowingChatFab(
    icon: ImageVector = Icons.Rounded.AddComment,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.size(72.dp),
        contentAlignment = Alignment.Center
    ) {
        // Luminous iridescent glass halo
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            LiquidGlass.Violet.copy(alpha = 0.34f),
                            LiquidGlass.Aqua.copy(alpha = 0.14f),
                            Color.Transparent
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .size(56.dp)
                .shadow(
                    elevation = 10.dp,
                    shape = CircleShape,
                    ambientColor = LiquidGlass.Violet.copy(alpha = 0.45f),
                    spotColor = LiquidGlass.Violet.copy(alpha = 0.55f)
                )
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(LiquidGlass.VioletSoft, LiquidGlass.Violet, LiquidGlass.VioletDeep)
                    )
                )
                .border(
                    width = 1.4.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(Color.White.copy(alpha = 0.90f), Color.White.copy(alpha = 0.22f))
                    ),
                    shape = CircleShape
                )
                .drawWithContent {
                    drawContent()
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.38f), Color.Transparent),
                            startY = 0f,
                            endY = size.height * 0.48f
                        ),
                        topLeft = Offset(size.width * 0.18f, 3f),
                        size = Size(size.width * 0.64f, size.height * 0.38f),
                        cornerRadius = CornerRadius(size.width, size.width)
                    )
                }
                .clickable(onClick = onClick)
                .testTag("home_fab"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(25.dp)
            )
        }
    }
}

private data class PipNavSpec(
    val index: Int,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

/**
 * Floating Liquid Glass bottom pill bar styled directly like the "Toast | Tabs"
 * segmented glass capsule in the reference image (crisp white active pill + Violet underline bar).
 */
@Composable
fun PipFloatingBottomBar(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    badgeCount: Int = 0,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val items = listOf(
        PipNavSpec(0, "Chats", Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline, "nav_tab_chats"),
        PipNavSpec(1, "People", Icons.Rounded.Group, Icons.Outlined.Group, "nav_tab_contacts"),
        PipNavSpec(2, "Stories", Icons.Rounded.SmartDisplay, Icons.Outlined.SmartDisplay, "nav_tab_updates"),
        PipNavSpec(3, "Menu", Icons.Rounded.GridView, Icons.Outlined.GridView, "nav_tab_menu")
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassSurface(
                    shape = LiquidGlass.PillShape,
                    isDark = isDark,
                    borderWidth = 1.4.dp,
                    shadowElevation = 12.dp,
                    causticColor = LiquidGlass.Violet,
                    iridescentBorder = true
                )
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val selected = selectedTab == item.index
                    val pillColor by animateColorAsState(
                        targetValue = when {
                            selected && isDark -> Color.White.copy(alpha = 0.16f)
                            selected -> LiquidGlass.PurePill
                            else -> Color.Transparent
                        },
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "nav_pill"
                    )
                    val contentTint by animateColorAsState(
                        targetValue = when {
                            selected && isDark -> LiquidGlass.DarkInk
                            selected -> PipInk
                            isDark -> LiquidGlass.DarkMuted
                            else -> Color(0xFF42485A)
                        },
                        label = "nav_tint"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .then(
                                if (selected) {
                                    Modifier.shadow(
                                        elevation = 4.dp,
                                        shape = LiquidGlass.PillShape,
                                        ambientColor = LiquidGlass.Violet.copy(alpha = 0.18f),
                                        spotColor = LiquidGlass.Violet.copy(alpha = 0.22f)
                                    )
                                } else Modifier
                            )
                            .clip(LiquidGlass.PillShape)
                            .background(pillColor)
                            .clickable { onSelectTab(item.index) }
                            .testTag(item.testTag),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Box {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label,
                                    tint = if (selected && !isDark) LiquidGlass.Violet else contentTint,
                                    modifier = Modifier.size(22.dp)
                                )
                                if (item.index == 0 && badgeCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .align(Alignment.TopEnd)
                                            .offset(x = 6.dp, y = (-4).dp)
                                            .clip(CircleShape)
                                            .background(LiquidGlass.Violet)
                                            .border(1.5.dp, Color.White, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            Text(
                                text = item.label,
                                color = contentTint,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                            if (selected) {
                                Box(
                                    modifier = Modifier
                                        .width(24.dp)
                                        .height(2.5.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(LiquidGlass.Violet)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
