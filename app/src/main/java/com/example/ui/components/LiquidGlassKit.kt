package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

/**
 * Unified Liquid Glass Design Kit tokens — one strict radius scale matching the reference style.
 */
object LiquidGlass {
    // One radius scale (no random rounding)
    val CardRadius = 24.dp
    val SmallRadius = 14.dp
    val PillRadius = 999.dp

    val CardShape = RoundedCornerShape(CardRadius)
    val SmallShape = RoundedCornerShape(SmallRadius)
    val PillShape = RoundedCornerShape(PillRadius)

    // Signature Liquid Glass chromatic palette
    val Violet = Color(0xFF745AF6)
    val VioletSoft = Color(0xFFA08DFF)
    val VioletDeep = Color(0xFF5D42E6)

    val Aqua = Color(0xFF4CCDC1)
    val AquaSoft = Color(0xFF88E8DF)
    val AquaDeep = Color(0xFF2EAFA3)

    val Peach = Color(0xFFF4C1B2)
    val Periwinkle = Color(0xFFAEB4FF)
    val SkyGlow = Color(0xFF9DEAE7)

    val Graphite = Color(0xFF171923)
    val SlateMuted = Color(0xFF555C6E)
    val DarkInk = Color(0xFFF4F5FA)
    val DarkMuted = Color(0xFFA3ACC4)
    val PurePill = Color(0xFFF9F8FA)

    // Warm sunlit champagne → cool pearl slate background
    val LightCanvasTop = Color(0xFFF2EAE2)
    val LightCanvasMid = Color(0xFFE1DFE4)
    val LightCanvasBottom = Color(0xFFB5BFCC)

    val DarkCanvasTop = Color(0xFF151926)
    val DarkCanvasMid = Color(0xFF111521)
    val DarkCanvasBottom = Color(0xFF0C0F18)
}

/**
 * Full-screen studio-lit Liquid Glass backdrop with soft diagonal light beam
 * and subtle iridescent caustic glows matching the uploaded Liquid Glass Kit image.
 */
@Composable
fun LiquidGlassBackdrop(
    isDark: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                if (isDark) {
                    Brush.linearGradient(
                        colors = listOf(
                            LiquidGlass.DarkCanvasTop,
                            LiquidGlass.DarkCanvasMid,
                            LiquidGlass.DarkCanvasBottom
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(1000f, 2200f)
                    )
                } else {
                    Brush.linearGradient(
                        colors = listOf(
                            LiquidGlass.LightCanvasTop,
                            LiquidGlass.LightCanvasMid,
                            LiquidGlass.LightCanvasBottom
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(1000f, 2100f)
                    )
                }
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    if (isDark) {
                        val b1 = Brush.radialGradient(
                            colors = listOf(LiquidGlass.Violet.copy(alpha = 0.24f), Color.Transparent),
                            center = Offset(w * 0.16f, h * 0.14f),
                            radius = w * 0.72f
                        )
                        val b2 = Brush.radialGradient(
                            colors = listOf(LiquidGlass.Aqua.copy(alpha = 0.20f), Color.Transparent),
                            center = Offset(w * 0.88f, h * 0.34f),
                            radius = w * 0.68f
                        )
                        val b3 = Brush.radialGradient(
                            colors = listOf(LiquidGlass.Peach.copy(alpha = 0.14f), Color.Transparent),
                            center = Offset(w * 0.22f, h * 0.76f),
                            radius = w * 0.65f
                        )
                        val b4 = Brush.radialGradient(
                            colors = listOf(LiquidGlass.VioletSoft.copy(alpha = 0.18f), Color.Transparent),
                            center = Offset(w * 0.84f, h * 0.88f),
                            radius = w * 0.62f
                        )
                        onDrawBehind {
                            drawCircle(brush = b1, radius = w * 0.72f, center = Offset(w * 0.16f, h * 0.14f))
                            drawCircle(brush = b2, radius = w * 0.68f, center = Offset(w * 0.88f, h * 0.34f))
                            drawCircle(brush = b3, radius = w * 0.65f, center = Offset(w * 0.22f, h * 0.76f))
                            drawCircle(brush = b4, radius = w * 0.62f, center = Offset(w * 0.84f, h * 0.88f))
                        }
                    } else {
                        val beamPath = Path().apply {
                            moveTo(0f, 0f)
                            lineTo(w * 0.56f, 0f)
                            lineTo(w * 0.96f, h * 0.58f)
                            lineTo(w * 0.18f, h * 0.72f)
                            close()
                        }
                        val beamBrush = Brush.linearGradient(
                            colors = listOf(
                                Color(0xFFFFF8F0).copy(alpha = 0.58f),
                                Color(0xFFFFF3EA).copy(alpha = 0.16f),
                                Color.Transparent
                            ),
                            start = Offset(0f, 0f),
                            end = Offset(w * 0.72f, h * 0.55f)
                        )
                        val shadowPlane = Path().apply {
                            moveTo(w * 0.52f, 0f)
                            lineTo(w, 0f)
                            lineTo(w, h * 0.62f)
                            lineTo(w * 0.92f, h * 0.54f)
                            close()
                        }
                        val shadowBrush = Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF7D8A9C).copy(alpha = 0.24f),
                                Color(0xFF9BA7B8).copy(alpha = 0.10f),
                                Color.Transparent
                            ),
                            start = Offset(w * 0.75f, 0f),
                            end = Offset(w * 0.75f, h * 0.62f)
                        )
                        val c1 = Brush.radialGradient(
                            colors = listOf(LiquidGlass.Violet.copy(alpha = 0.18f), Color.Transparent),
                            center = Offset(w * 0.18f, h * 0.22f),
                            radius = w * 0.52f
                        )
                        val c2 = Brush.radialGradient(
                            colors = listOf(LiquidGlass.Aqua.copy(alpha = 0.22f), Color.Transparent),
                            center = Offset(w * 0.86f, h * 0.28f),
                            radius = w * 0.56f
                        )
                        val c3 = Brush.radialGradient(
                            colors = listOf(LiquidGlass.Peach.copy(alpha = 0.22f), Color.Transparent),
                            center = Offset(w * 0.14f, h * 0.70f),
                            radius = w * 0.50f
                        )
                        val c4 = Brush.radialGradient(
                            colors = listOf(LiquidGlass.SkyGlow.copy(alpha = 0.26f), Color.Transparent),
                            center = Offset(w * 0.84f, h * 0.84f),
                            radius = w * 0.58f
                        )
                        onDrawBehind {
                            drawPath(path = beamPath, brush = beamBrush)
                            drawPath(path = shadowPlane, brush = shadowBrush)
                            drawCircle(brush = c1, radius = w * 0.52f, center = Offset(w * 0.18f, h * 0.22f))
                            drawCircle(brush = c2, radius = w * 0.56f, center = Offset(w * 0.86f, h * 0.28f))
                            drawCircle(brush = c3, radius = w * 0.50f, center = Offset(w * 0.14f, h * 0.70f))
                            drawCircle(brush = c4, radius = w * 0.58f, center = Offset(w * 0.84f, h * 0.84f))
                        }
                    }
                }
        )
        content()
    }
}

/**
 * Reusable Liquid Glass container modifier with translucent milky fill,
 * specular double-rim border, and soft chromatic caustic shadow.
 */
fun Modifier.liquidGlassSurface(
    shape: Shape = LiquidGlass.CardShape,
    isDark: Boolean,
    tintBrush: Brush? = null,
    borderWidth: Dp = 1.25.dp,
    shadowElevation: Dp = 8.dp,
    causticColor: Color = if (isDark) LiquidGlass.Violet else Color(0xFF6B778F),
    iridescentBorder: Boolean = false
): Modifier {
    val fillBrush = tintBrush ?: if (isDark) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.16f),
                Color(0xFF262D42).copy(alpha = 0.52f),
                Color(0xFF1A2033).copy(alpha = 0.62f)
            ),
            start = Offset(0f, 0f),
            end = Offset(600f, 500f)
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.68f),
                Color.White.copy(alpha = 0.34f),
                Color(0xFFF0ECF8).copy(alpha = 0.44f)
            ),
            start = Offset(0f, 0f),
            end = Offset(600f, 500f)
        )
    }

    val rimBrush = when {
        iridescentBorder -> Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.96f),
                LiquidGlass.Peach.copy(alpha = 0.72f),
                LiquidGlass.VioletSoft.copy(alpha = 0.72f),
                LiquidGlass.AquaSoft.copy(alpha = 0.88f)
            ),
            start = Offset(0f, 0f),
            end = Offset(600f, 400f)
        )
        isDark -> Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.42f),
                Color.White.copy(alpha = 0.10f),
                LiquidGlass.AquaSoft.copy(alpha = 0.22f)
            ),
            start = Offset(0f, 0f),
            end = Offset(600f, 400f)
        )
        else -> Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.96f),
                Color.White.copy(alpha = 0.35f),
                Color.White.copy(alpha = 0.78f)
            ),
            start = Offset(0f, 0f),
            end = Offset(600f, 400f)
        )
    }

    return this
        .shadow(
            elevation = shadowElevation,
            shape = shape,
            ambientColor = causticColor.copy(alpha = if (isDark) 0.28f else 0.22f),
            spotColor = causticColor.copy(alpha = if (isDark) 0.32f else 0.26f)
        )
        .clip(shape)
        .background(fillBrush, shape)
        .border(borderWidth, rimBrush, shape)
}

/**
 * Signature glossy Liquid Glass button pill (Violet Primary or Aqua Secondary).
 */
@Composable
fun LiquidGlassPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = true,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    testTag: String? = null
) {
    val bodyColors = if (isPrimary) {
        listOf(LiquidGlass.VioletSoft, LiquidGlass.Violet, LiquidGlass.VioletDeep)
    } else {
        listOf(LiquidGlass.AquaSoft, LiquidGlass.Aqua, LiquidGlass.AquaDeep)
    }
    val glowColor = if (isPrimary) LiquidGlass.Violet else LiquidGlass.Aqua

    Box(
        modifier = modifier
            .height(50.dp)
            .shadow(
                elevation = if (enabled) 10.dp else 0.dp,
                shape = LiquidGlass.PillShape,
                ambientColor = glowColor.copy(alpha = 0.45f),
                spotColor = glowColor.copy(alpha = 0.55f)
            )
            .clip(LiquidGlass.PillShape)
            .background(
                brush = Brush.verticalGradient(
                    colors = if (enabled) bodyColors else bodyColors.map { it.copy(alpha = 0.45f) }
                ),
                shape = LiquidGlass.PillShape
            )
            .border(
                width = 1.4.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.88f),
                        Color.White.copy(alpha = 0.22f),
                        Color.White.copy(alpha = 0.65f)
                    )
                ),
                shape = LiquidGlass.PillShape
            )
            .drawWithContent {
                drawContent()
                // Glossy top specular glass sheen
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.42f), Color.Transparent),
                        startY = 0f,
                        endY = size.height * 0.52f
                    ),
                    topLeft = Offset(size.height * 0.22f, 2f),
                    size = Size(size.width - size.height * 0.44f, size.height * 0.42f),
                    cornerRadius = CornerRadius(size.height, size.height)
                )
            }
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 22.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = text,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Iridescent Peach → Violet → Aqua glass gradient brush matching the featured card in the reference image.
 */
fun iridescentGlassBrush(isDark: Boolean): Brush = if (isDark) {
    Brush.linearGradient(
        colors = listOf(
            LiquidGlass.Peach.copy(alpha = 0.28f),
            LiquidGlass.Violet.copy(alpha = 0.36f),
            LiquidGlass.Aqua.copy(alpha = 0.28f)
        ),
        start = Offset(0f, 0f),
        end = Offset(800f, 360f)
    )
} else {
    Brush.linearGradient(
        colors = listOf(
            LiquidGlass.Peach.copy(alpha = 0.68f),
            LiquidGlass.Periwinkle.copy(alpha = 0.62f),
            LiquidGlass.SkyGlow.copy(alpha = 0.72f)
        ),
        start = Offset(0f, 0f),
        end = Offset(800f, 360f)
    )
}

// ============================================================================
// Liquid Glass Animated In-App Notification System
// ============================================================================

data class LiquidNotificationData(
    val id: Long = System.currentTimeMillis(),
    val title: String,
    val message: String,
    val avatarColorHex: String = "#745AF6",
    val avatarPhotoBase64: String = "",
    val badgeLabel: String = "Now",
    val isAccentAqua: Boolean = false,
    val chatId: String? = null,
    val onCustomTap: (() -> Unit)? = null
)

object LiquidGlassNotificationController {
    private val _current = MutableStateFlow<LiquidNotificationData?>(null)
    val current: StateFlow<LiquidNotificationData?> = _current.asStateFlow()

    fun show(notification: LiquidNotificationData) {
        _current.value = notification
    }

    fun showMessage(
        title: String,
        message: String,
        chatId: String? = null,
        avatarColorHex: String = "#745AF6",
        avatarPhotoBase64: String = "",
        isAccentAqua: Boolean = false
    ) {
        show(
            LiquidNotificationData(
                id = System.nanoTime(),
                title = title,
                message = message,
                avatarColorHex = avatarColorHex,
                avatarPhotoBase64 = avatarPhotoBase64,
                badgeLabel = "Now",
                isAccentAqua = isAccentAqua,
                chatId = chatId
            )
        )
    }

    fun showUpdate(
        title: String,
        message: String,
        versionLabel: String,
        onTap: () -> Unit
    ) {
        show(
            LiquidNotificationData(
                id = System.nanoTime(),
                title = title,
                message = message,
                avatarColorHex = "#745AF6",
                badgeLabel = versionLabel,
                isAccentAqua = true,
                chatId = null,
                onCustomTap = onTap
            )
        )
    }

    fun dismiss(id: Long? = null) {
        val active = _current.value ?: return
        if (id == null || active.id == id) {
            _current.value = null
        }
    }
}

/**
 * Floating top overlay displaying animated Liquid Glass notifications with:
 * - Bouncy spring liquid drop-in + scale morph
 * - Continuous diagonal shimmering glass specular sweep
 * - Breathing iridescent caustic aura halo
 * - Animated bottom progress drain bar & swipe-up dismissal
 */
@Composable
fun LiquidGlassNotificationHost(
    isDark: Boolean,
    topOffsetDp: Dp = 0.dp,
    onOpenChat: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val notification by LiquidGlassNotificationController.current.collectAsStateWithLifecycle()
    val visible = notification != null

    // Keep last non-null value briefly so exit animation renders smoothly
    val lastRendered = remember { MutableRef<LiquidNotificationData?>(null) }
    if (notification != null) {
        lastRendered.value = notification
    }

    val durationMs = 4500L

    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = topOffsetDp + 8.dp, start = 14.dp, end = 14.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                initialOffsetY = { -it - 80 }
            ) + scaleIn(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                initialScale = 0.78f
            ) + fadeIn(animationSpec = tween(220)),
            exit = slideOutVertically(
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                targetOffsetY = { -it - 60 }
            ) + scaleOut(
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                targetScale = 0.85f
            ) + fadeOut(animationSpec = tween(200))
        ) {
            val item = lastRendered.value ?: return@AnimatedVisibility
            LiquidGlassNotificationCard(
                item = item,
                isDark = isDark,
                durationMs = durationMs,
                onTap = {
                    LiquidGlassNotificationController.dismiss(item.id)
                    val customTap = item.onCustomTap
                    if (customTap != null) {
                        customTap()
                    } else {
                        item.chatId?.let(onOpenChat)
                    }
                },
                onDismiss = {
                    LiquidGlassNotificationController.dismiss(item.id)
                }
            )
        }
    }
}

private class MutableRef<T>(var value: T)

@Composable
private fun LiquidGlassNotificationCard(
    item: LiquidNotificationData,
    isDark: Boolean,
    durationMs: Long,
    onTap: () -> Unit,
    onDismiss: () -> Unit
) {
    val progress = remember(item.id) { Animatable(1f) }
    var dragOffsetY by remember(item.id) { mutableFloatStateOf(0f) }

    LaunchedEffect(item.id) {
        progress.snapTo(1f)
        progress.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = durationMs.toInt(), easing = LinearEasing)
        )
        delay(80L)
        onDismiss()
    }

    val infiniteTransition = rememberInfiniteTransition(label = "liquid_notif")
    val shimmerShift by infiniteTransition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_shift"
    )
    val auraPulse by infiniteTransition.animateFloat(
        initialValue = 0.26f,
        targetValue = 0.56f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aura_pulse"
    )

    val glowColor = if (item.isAccentAqua) LiquidGlass.Aqua else LiquidGlass.Violet
    val titleColor = if (isDark) LiquidGlass.DarkInk else LiquidGlass.Graphite
    val bodyColor = if (isDark) LiquidGlass.DarkMuted else Color(0xFF3E4558)

    Box(
        modifier = Modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .offset { IntOffset(0, dragOffsetY.roundToInt()) }
            .pointerInput(item.id) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (dragOffsetY < -42f) onDismiss()
                        else dragOffsetY = 0f
                    },
                    onDragCancel = { dragOffsetY = 0f }
                ) { _, dragAmount ->
                    dragOffsetY = (dragOffsetY + dragAmount).coerceAtMost(24f)
                }
            }
            .testTag("liquid_glass_notification_banner")
    ) {
        // Outer breathing iridescent liquid aura halo
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(horizontal = 6.dp, vertical = 2.dp)
                .shadow(
                    elevation = 18.dp,
                    shape = LiquidGlass.PillShape,
                    ambientColor = glowColor.copy(alpha = auraPulse),
                    spotColor = LiquidGlass.Aqua.copy(alpha = auraPulse * 0.85f)
                )
        )

        // Main Liquid Glass Notification Capsule
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(LiquidGlass.CardShape)
                .background(
                    brush = if (isDark) {
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF232840).copy(alpha = 0.88f),
                                Color(0xFF1A2036).copy(alpha = 0.84f),
                                Color(0xFF243442).copy(alpha = 0.86f)
                            )
                        )
                    } else {
                        Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.86f),
                                LiquidGlass.Periwinkle.copy(alpha = 0.36f),
                                LiquidGlass.SkyGlow.copy(alpha = 0.44f),
                                Color.White.copy(alpha = 0.82f)
                            )
                        )
                    }
                )
                .border(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.96f),
                            LiquidGlass.Peach.copy(alpha = 0.78f),
                            LiquidGlass.VioletSoft.copy(alpha = 0.82f),
                            LiquidGlass.AquaSoft.copy(alpha = 0.92f)
                        )
                    ),
                    shape = LiquidGlass.CardShape
                )
                .drawWithContent {
                    drawContent()
                    // Animated liquid glass light-refraction shimmer sweeping across the capsule
                    val bandWidth = size.width * 0.36f
                    val startX = (size.width + bandWidth) * shimmerShift - bandWidth
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = if (isDark) 0.16f else 0.48f),
                                Color.Transparent
                            ),
                            start = Offset(startX, 0f),
                            end = Offset(startX + bandWidth, size.height)
                        )
                    )
                    // Subtle top specular ridge
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.50f), Color.Transparent),
                            startY = 0f,
                            endY = 26f
                        ),
                        topLeft = Offset(28f, 3f),
                        size = Size((size.width - 56f).coerceAtLeast(0f), 20f),
                        cornerRadius = CornerRadius(20f, 20f)
                    )
                    // Bottom liquid countdown bar
                    val barInset = 24.dp.toPx()
                    val usableWidth = (size.width - barInset * 2).coerceAtLeast(0f)
                    val barHeight = 3.dp.toPx()
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(LiquidGlass.Violet, LiquidGlass.Aqua, LiquidGlass.Peach)
                        ),
                        topLeft = Offset(barInset, size.height - barHeight - 2.dp.toPx()),
                        size = Size(usableWidth * progress.value, barHeight),
                        cornerRadius = CornerRadius(barHeight, barHeight)
                    )
                }
                .clickable(onClick = onTap)
                .padding(start = 12.dp, end = 6.dp, top = 11.dp, bottom = 13.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Avatar with glowing liquid ring
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.sweepGradient(
                                listOf(LiquidGlass.Violet, LiquidGlass.Aqua, LiquidGlass.Peach, LiquidGlass.Violet)
                            )
                        )
                        .padding(2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (item.chatId != null || item.avatarPhotoBase64.isNotBlank()) {
                        BartaAvatar(
                            name = item.title,
                            colorHex = item.avatarColorHex,
                            photoBase64 = item.avatarPhotoBase64,
                            size = 44.dp,
                            isOnline = true
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(LiquidGlass.VioletSoft, glowColor)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = item.title,
                            color = titleColor,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Box(
                            modifier = Modifier
                                .clip(LiquidGlass.PillShape)
                                .background(glowColor.copy(alpha = if (isDark) 0.30f else 0.16f))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = if (isDark) LiquidGlass.AquaSoft else glowColor,
                                    modifier = Modifier.size(10.dp)
                                )
                                Text(
                                    text = item.badgeLabel,
                                    color = if (isDark) LiquidGlass.AquaSoft else glowColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Text(
                        text = item.message,
                        color = bodyColor,
                        fontSize = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 17.sp
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("liquid_notification_dismiss_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = if (isDark) 0.14f else 0.65f))
                            .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss notification",
                            tint = titleColor,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}
