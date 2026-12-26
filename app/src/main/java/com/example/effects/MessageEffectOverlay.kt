package com.example.effects

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Zero-recomposition registry of live message bubble bounds in root window coordinates.
 * Updated from Modifier.onGloballyPositioned and read directly inside Canvas draw pass
 * so every effect tracks and lands on the exact sent/received bubble even while scrolling.
 */
class MessageBubbleBoundsRegistry(private val maxEntries: Int = 80) {
    private val boundsMap = LinkedHashMap<String, Rect>(32, 0.75f, true)

    fun update(messageId: String, rectInRoot: Rect) {
        if (rectInRoot.width <= 1f || rectInRoot.height <= 1f) return
        boundsMap[messageId] = rectInRoot
        if (boundsMap.size > maxEntries) {
            val firstKey = boundsMap.keys.firstOrNull() ?: return
            boundsMap.remove(firstKey)
        }
    }

    fun get(messageId: String?): Rect? {
        if (messageId.isNullOrBlank()) return null
        return boundsMap[messageId]
    }
}

/**
 * Drives the "effect first, then reveal message" choreography directly inside
 * the message bubble's Modifier.graphicsLayer — zero layout shift, zero
 * recomposition during 60fps playback, and guaranteed visibility restoration.
 */
class MessageEffectRevealState {
    var targetMessageId by mutableStateOf<String?>(null)
    var revealProgress by mutableFloatStateOf(1f)
    var reduceMotion by mutableStateOf(false)

    fun begin(messageId: String?, isReduceMotion: Boolean) {
        if (messageId.isNullOrBlank()) {
            clear()
            return
        }
        reduceMotion = isReduceMotion
        targetMessageId = messageId
        revealProgress = 0f
    }

    fun update(messageId: String?, effectProgress: Float, revealStart: Float) {
        if (messageId.isNullOrBlank() || targetMessageId != messageId) return
        revealProgress = if (effectProgress <= revealStart) {
            0f
        } else {
            ((effectProgress - revealStart) / (1f - revealStart)).coerceIn(0f, 1f)
        }
    }

    fun clear() {
        targetMessageId = null
        revealProgress = 1f
        reduceMotion = false
    }

    fun alphaFor(messageId: String, initialPendingHidden: Boolean = false): Float {
        if (initialPendingHidden) return 0f
        if (targetMessageId != messageId) return 1f
        return revealProgress.coerceIn(0f, 1f)
    }

    fun scaleFor(messageId: String, initialPendingHidden: Boolean = false): Float {
        if (initialPendingHidden) return if (reduceMotion) 1f else 0.68f
        if (targetMessageId != messageId || reduceMotion) return 1f
        val t = revealProgress.coerceIn(0f, 1f)
        return when {
            t <= 0f -> 0.68f
            t < 0.72f -> {
                val u = t / 0.72f
                val eased = 1f - (1f - u) * (1f - u)
                0.68f + (1.05f - 0.68f) * eased
            }
            else -> {
                val u = (t - 0.72f) / 0.28f
                1.05f - 0.05f * u
            }
        }
    }
}

private fun MessageEffectType.revealStartFraction(reduceMotion: Boolean): Float {
    if (reduceMotion) return 0.35f
    return when (this) {
        MessageEffectType.ROCKET_LAUNCH -> 0.58f
        MessageEffectType.BOMB_EXPLOSION -> 0.56f
        MessageEffectType.METEOR_EFFECT -> 0.60f
        MessageEffectType.SUPER_PUNCH -> 0.52f
        MessageEffectType.THUNDER_LIGHTNING -> 0.58f
        MessageEffectType.LASER_EFFECT -> 0.62f
        MessageEffectType.NINJA_EFFECT -> 0.55f
        MessageEffectType.SMOKE_EFFECT -> 0.58f
        MessageEffectType.PORTAL_EFFECT -> 0.54f
        else -> 0.58f
    }
}

data class MessageEffectEvent(
    val id: Long = System.nanoTime(),
    val effect: MessageEffectType,
    val isSentByMe: Boolean = true,
    val durationMs: Int = effect.defaultDurationMs,
    val reduceMotion: Boolean = false,
    val targetMessageId: String? = null
)

private data class FxParticle(
    val angle: Float,
    val speed: Float,
    val radius: Float,
    val colorIndex: Int,
    val phaseOffset: Float,
    val drift: Float,
    val spin: Float
)

/**
 * Hardware-accelerated, non-blocking Jetpack Compose Canvas renderer for all 18
 * PipChat Message Effects. Every effect targets and lands directly on the exact
 * message bubble bounds when provided via [resolveTargetRectInRoot], and can
 * play before the message appears via [revealState].
 */
@Composable
fun MessageEffectOverlay(
    event: MessageEffectEvent?,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    resolveTargetRectInRoot: ((String?) -> Rect?)? = null,
    revealState: MessageEffectRevealState? = null
) {
    var overlayOriginInRoot by remember { mutableStateOf(Offset.Zero) }

    if (event == null) {
        return
    }

    val progress = remember(event.id) { Animatable(0f) }
    val particles = remember(event.id) {
        val rng = Random(event.id xor event.effect.ordinal.toLong())
        List(44) {
            FxParticle(
                angle = rng.nextFloat() * (2f * PI.toFloat()),
                speed = 0.25f + rng.nextFloat() * 0.95f,
                radius = 4f + rng.nextFloat() * 14f,
                colorIndex = rng.nextInt(4),
                phaseOffset = rng.nextFloat(),
                drift = (rng.nextFloat() - 0.5f) * 2f,
                spin = (rng.nextFloat() - 0.5f) * 720f
            )
        }
    }

    LaunchedEffect(event.id) {
        val revealStart = event.effect.revealStartFraction(event.reduceMotion)
        revealState?.begin(event.targetMessageId, event.reduceMotion)
        try {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = event.durationMs.coerceIn(100, 2000),
                    easing = LinearEasing
                )
            ) {
                revealState?.update(event.targetMessageId, value, revealStart)
            }
        } finally {
            revealState?.clear()
            onFinished()
        }
    }

    val p = progress.value
    if (p <= 0f || p >= 1f) return

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                overlayOriginInRoot = coords.positionInRoot()
            }
    ) {
        val rawRect = resolveTargetRectInRoot?.invoke(event.targetMessageId)
        val target = if (rawRect != null && rawRect.width > 1f && rawRect.height > 1f) {
            val local = rawRect.translate(-overlayOriginInRoot.x, -overlayOriginInRoot.y)
            // Keep target clamped gently inside visible overlay so projectiles always land on screen
            val clampedCx = local.center.x.coerceIn(28f, (size.width - 28f).coerceAtLeast(28f))
            val clampedCy = local.center.y.coerceIn(36f, (size.height - 36f).coerceAtLeast(36f))
            val w = local.width.coerceIn(64f, size.width * 0.88f)
            val h = local.height.coerceIn(38f, size.height * 0.6f)
            Rect(
                left = clampedCx - w * 0.5f,
                top = clampedCy - h * 0.5f,
                right = clampedCx + w * 0.5f,
                bottom = clampedCy + h * 0.5f
            )
        } else {
            // Sensible sent/received bubble fallback while first layout pass completes
            val w = (size.width * 0.56f).coerceIn(140f, 360f)
            val h = 92f
            val cx = if (event.isSentByMe) size.width - w * 0.5f - 28f else w * 0.5f + 28f
            val cy = if (event.isSentByMe) size.height * 0.72f else size.height * 0.50f
            Rect(cx - w * 0.5f, cy - h * 0.5f, cx + w * 0.5f, cy + h * 0.5f)
        }

        if (event.reduceMotion) {
            drawReduceMotionAura(event.effect, target, p)
            return@Canvas
        }

        when (event.effect) {
            MessageEffectType.ROCKET_LAUNCH -> drawRocketLaunch(p, target, particles)
            MessageEffectType.BOMB_EXPLOSION -> drawBombExplosion(p, target, particles)
            MessageEffectType.FIREWORKS -> drawFireworks(p, target, particles)
            MessageEffectType.FIRE_BLAST -> drawFireBlast(p, target, particles)
            MessageEffectType.THUNDER_LIGHTNING -> drawThunderLightning(p, target, event.id, particles)
            MessageEffectType.MAGIC_EFFECT -> drawMagicEffect(p, target, particles)
            MessageEffectType.HEART_EXPLOSION -> drawHeartExplosion(p, target, particles)
            MessageEffectType.PARTY_BLAST -> drawPartyBlast(p, target, particles)
            MessageEffectType.METEOR_EFFECT -> drawMeteorEffect(p, target, particles)
            MessageEffectType.LASER_EFFECT -> drawLaserEffect(p, target, event.isSentByMe, particles)
            MessageEffectType.SMOKE_EFFECT -> drawSmokeEffect(p, target, particles)
            MessageEffectType.NINJA_EFFECT -> drawNinjaEffect(p, target, particles)
            MessageEffectType.PORTAL_EFFECT -> drawPortalEffect(p, target, particles)
            MessageEffectType.ICE_EFFECT -> drawIceEffect(p, target, particles)
            MessageEffectType.WATER_SPLASH -> drawWaterSplash(p, target, particles)
            MessageEffectType.GHOST_EFFECT -> drawGhostEffect(p, target, particles)
            MessageEffectType.GALAXY_EFFECT -> drawGalaxyEffect(p, target, particles)
            MessageEffectType.SUPER_PUNCH -> drawSuperPunch(p, target, event.isSentByMe, particles)
        }
    }
}

/**
 * Draws a crisp glowing impact ring + subtle tint tightly hugging the target message bubble.
 */
private fun DrawScope.drawBubbleImpactFrame(
    target: Rect,
    primary: Color,
    secondary: Color,
    intensity: Float,
    expandPx: Float = 0f
) {
    val a = intensity.coerceIn(0f, 1f)
    if (a <= 0.01f) return
    val pad = 4f + expandPx
    val topLeft = Offset(target.left - pad, target.top - pad)
    val rectSize = Size(target.width + pad * 2f, target.height + pad * 2f)
    val corner = CornerRadius(26f + expandPx * 0.25f, 26f + expandPx * 0.25f)

    // Soft outer glow hugging the bubble
    drawRoundRect(
        color = primary.copy(alpha = a * 0.22f),
        topLeft = topLeft,
        size = rectSize,
        cornerRadius = corner
    )
    // Bright rim stroke
    drawRoundRect(
        color = secondary.copy(alpha = a * 0.82f),
        topLeft = topLeft,
        size = rectSize,
        cornerRadius = corner,
        style = Stroke(width = (6f * a + 1.5f))
    )
}

private fun DrawScope.drawReduceMotionAura(effect: MessageEffectType, target: Rect, p: Float) {
    val alpha = sin(p * PI.toFloat()).coerceIn(0f, 1f)
    drawBubbleImpactFrame(target, effect.primaryColor, effect.secondaryColor, alpha * 0.8f, expandPx = p * 8f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                effect.primaryColor.copy(alpha = alpha * 0.28f),
                effect.secondaryColor.copy(alpha = alpha * 0.12f),
                Color.Transparent
            ),
            center = target.center,
            radius = maxOf(target.width, target.height) * 1.1f
        ),
        radius = maxOf(target.width, target.height) * 1.1f,
        center = target.center
    )
}

private fun DrawScope.drawRocketLaunch(p: Float, target: Rect, particles: List<FxParticle>) {
    val impactP = 0.56f
    val dest = target.center
    val start = Offset(
        x = (dest.x + if (dest.x > size.width * 0.5f) -60f else 60f).coerceIn(40f, size.width - 40f),
        y = size.height + 40f
    )

    if (p < impactP) {
        val flight = (p / impactP).pow(1.25f)
        val rx = start.x + (dest.x - start.x) * flight + sin(flight * 14f) * 8f * (1f - flight)
        val ry = start.y + (dest.y - start.y) * flight
        val angleDeg = Math.toDegrees(atan2((dest.y - start.y).toDouble(), (dest.x - start.x).toDouble())).toFloat() + 90f

        // Smoke & fire trail behind rocket toward launch point
        particles.forEach { pt ->
            val trailT = ((flight - pt.phaseOffset * 0.55f) * 1.5f).coerceIn(0f, 1f)
            if (trailT <= 0f) return@forEach
            val py = ry + 18f + trailT * 190f * pt.speed
            val px = rx + pt.drift * (10f + trailT * 42f)
            val isFlame = trailT < 0.30f && pt.colorIndex % 2 == 0
            val col = when {
                isFlame && pt.colorIndex == 0 -> Color(0xFFFFEB3B)
                isFlame -> Color(0xFFFF6B2B)
                else -> Color(0xFFCFD8DC)
            }
            drawCircle(
                color = col.copy(alpha = (1f - trailT) * 0.7f),
                radius = pt.radius * (if (isFlame) 1.0f else 1.0f + trailT * 1.7f),
                center = Offset(px, py)
            )
        }

        withTransform({ rotate(degrees = angleDeg, pivot = Offset(rx, ry)) }) {
            // Exhaust cone
            val flameLen = 48f + 22f * sin(p * 52f)
            val flamePath = Path().apply {
                moveTo(rx - 14f, ry + 20f)
                lineTo(rx, ry + 20f + flameLen)
                lineTo(rx + 14f, ry + 20f)
                close()
            }
            drawPath(
                path = flamePath,
                brush = Brush.verticalGradient(
                    listOf(Color.White, Color(0xFFFFC107), Color(0xFFFF5722).copy(alpha = 0f)),
                    startY = ry + 18f,
                    endY = ry + 22f + flameLen
                )
            )
            // Sleek rocket body
            val body = Path().apply {
                moveTo(rx, ry - 42f)
                cubicTo(rx + 20f, ry - 14f, rx + 18f, ry + 16f, rx + 14f, ry + 24f)
                lineTo(rx - 14f, ry + 24f)
                cubicTo(rx - 18f, ry + 16f, rx - 20f, ry - 14f, rx, ry - 42f)
                close()
            }
            drawPath(body, color = Color(0xFFF8FAFC))
            val nose = Path().apply {
                moveTo(rx, ry - 42f)
                lineTo(rx + 11f, ry - 20f)
                lineTo(rx - 11f, ry - 20f)
                close()
            }
            drawPath(nose, color = Color(0xFFFF3D00))
            val leftFin = Path().apply {
                moveTo(rx - 14f, ry + 4f)
                lineTo(rx - 26f, ry + 26f)
                lineTo(rx - 12f, ry + 22f)
                close()
            }
            val rightFin = Path().apply {
                moveTo(rx + 14f, ry + 4f)
                lineTo(rx + 26f, ry + 26f)
                lineTo(rx + 12f, ry + 22f)
                close()
            }
            drawPath(leftFin, color = Color(0xFFFF5722))
            drawPath(rightFin, color = Color(0xFFFF5722))
            drawCircle(color = Color(0xFF00E5FF), radius = 6f, center = Offset(rx, ry - 4f))
            drawCircle(color = Color(0xFF334155), radius = 6f, center = Offset(rx, ry - 4f), style = Stroke(2f))
        }
    } else {
        // Impact directly on the sent message bubble!
        val bp = ((p - impactP) / (1f - impactP)).coerceIn(0f, 1f)
        val fade = 1f - bp
        val maxR = maxOf(target.width * 0.72f, 140f)

        drawBubbleImpactFrame(
            target = target,
            primary = Color(0xFFFF6B2B),
            secondary = Color(0xFFFFD54F),
            intensity = fade,
            expandPx = bp * 22f
        )

        drawCircle(
            brush = Brush.radialGradient(
                listOf(
                    Color.White.copy(alpha = fade * 0.8f),
                    Color(0xFFFFD54F).copy(alpha = fade * 0.65f),
                    Color(0xFFFF5722).copy(alpha = fade * 0.35f),
                    Color.Transparent
                ),
                center = dest,
                radius = (bp * maxR + 24f)
            ),
            radius = bp * maxR + 24f,
            center = dest
        )

        particles.forEach { pt ->
            val d = bp.pow(0.7f) * maxR * pt.speed * 1.15f
            val x = dest.x + cos(pt.angle) * d
            val y = dest.y + sin(pt.angle) * d * 0.85f
            val col = when (pt.colorIndex) {
                0 -> Color(0xFFFFEB3B)
                1 -> Color(0xFFFF6B2B)
                2 -> Color(0xFFCFD8DC)
                else -> Color(0xFFFF3D00)
            }
            drawCircle(
                color = col.copy(alpha = fade * 0.82f),
                radius = pt.radius * (0.8f + (1f - fade) * 1.3f),
                center = Offset(x, y)
            )
        }
    }
}

private fun DrawScope.drawBombExplosion(p: Float, target: Rect, particles: List<FxParticle>) {
    val center = target.center
    val maxR = maxOf(target.width * 0.88f, 165f)
    if (p < 0.28f) {
        // Bomb drops onto the message bubble and fuse sparks
        val dp = (p / 0.16f).coerceIn(0f, 1f)
        val bombY = (target.top - 120f) + (center.y - (target.top - 120f)) * dp.pow(2f)
        val pulse = if (p > 0.16f) sin(((p - 0.16f) / 0.12f) * 28f) * 4f else 0f
        val r = 22f + pulse
        drawCircle(color = Color(0xFF212121), radius = r, center = Offset(center.x, bombY))
        drawCircle(
            color = Color(0xFFFFD600),
            radius = 7f + dp * 7f,
            center = Offset(center.x + r * 0.55f, bombY - r * 0.9f)
        )
        drawBubbleImpactFrame(target, Color(0xFFFFAB00), Color(0xFFFF3D00), (p / 0.28f) * 0.55f)
        return
    }
    val bp = ((p - 0.28f) / 0.72f).coerceIn(0f, 1f)
    val fade = 1f - bp

    drawBubbleImpactFrame(target, Color(0xFFFF3D00), Color(0xFFFFD600), fade, expandPx = bp * 28f)

    // Expanding shockwave ring centered on the bubble
    drawCircle(
        color = Color(0xFFFFAB00).copy(alpha = fade * 0.78f),
        radius = bp * maxR * 1.1f,
        center = center,
        style = Stroke(width = (18f * fade).coerceAtLeast(1f))
    )

    // Fireball core
    drawCircle(
        brush = Brush.radialGradient(
            listOf(
                Color.White.copy(alpha = fade * 0.85f),
                Color(0xFFFFAB00).copy(alpha = fade * 0.72f),
                Color(0xFFFF3D00).copy(alpha = fade * 0.42f),
                Color.Transparent
            ),
            center = center,
            radius = (bp * maxR * 0.8f).coerceAtLeast(12f)
        ),
        radius = (bp * maxR * 0.8f).coerceAtLeast(12f),
        center = center
    )

    // Debris & fire chunks radiating from bubble
    particles.forEach { pt ->
        val dist = bp.pow(0.72f) * maxR * pt.speed * 1.05f
        val x = center.x + cos(pt.angle) * dist
        val y = center.y + sin(pt.angle) * dist + bp * bp * 75f
        val col = when (pt.colorIndex) {
            0 -> Color(0xFFFF3D00)
            1 -> Color(0xFFFFC107)
            2 -> Color(0xFF424242)
            else -> Color(0xFFFF8F00)
        }
        drawCircle(
            color = col.copy(alpha = fade * 0.85f),
            radius = pt.radius * (0.55f + fade * 0.85f),
            center = Offset(x, y)
        )
    }
}

private fun DrawScope.drawFireworks(p: Float, target: Rect, particles: List<FxParticle>) {
    val centers = listOf(
        Offset(target.left + target.width * 0.22f, target.top - 10f) to 0.0f,
        Offset(target.right - target.width * 0.22f, target.top + 4f) to 0.20f,
        Offset(target.center.x, target.center.y) to 0.36f
    )
    val palette = listOf(Color(0xFFFF4081), Color(0xFF00E5FF), Color(0xFFFFD740), Color(0xFF76FF03))
    val maxR = maxOf(target.width * 0.56f, 110f)

    drawBubbleImpactFrame(
        target = target,
        primary = Color(0xFF00E5FF),
        secondary = Color(0xFFFFD740),
        intensity = sin(p * PI.toFloat()).coerceIn(0f, 1f) * 0.72f,
        expandPx = p * 12f
    )

    centers.forEachIndexed { idx, (burstCenter, delay) ->
        val local = ((p - delay) / (1f - delay)).coerceIn(0f, 1f)
        if (local <= 0f) return@forEachIndexed
        if (local < 0.18f) {
            val rp = local / 0.18f
            val startY = (target.bottom + 140f).coerceAtMost(size.height)
            val y = startY + (burstCenter.y - startY) * rp
            drawCircle(color = palette[idx % palette.size], radius = 5.5f, center = Offset(burstCenter.x, y))
            drawLine(
                color = Color(0xFFFFF59D).copy(alpha = 0.65f),
                start = Offset(burstCenter.x, y),
                end = Offset(burstCenter.x, y + 36f),
                strokeWidth = 3f
            )
        } else {
            val bp = (local - 0.18f) / 0.82f
            val fade = (1f - bp).pow(1.25f)
            particles.take(26).forEach { pt ->
                val dist = bp.pow(0.7f) * maxR * (0.45f + pt.speed * 0.75f)
                val x = burstCenter.x + cos(pt.angle) * dist
                val y = burstCenter.y + sin(pt.angle) * dist + bp * bp * 62f
                val prevDist = (bp * 0.78f).pow(0.7f) * maxR * (0.45f + pt.speed * 0.75f)
                val px = burstCenter.x + cos(pt.angle) * prevDist
                val py = burstCenter.y + sin(pt.angle) * prevDist + (bp * 0.78f).pow(2) * 62f
                val col = palette[(pt.colorIndex + idx) % palette.size]
                drawLine(color = col.copy(alpha = fade * 0.88f), start = Offset(px, py), end = Offset(x, y), strokeWidth = 3.6f, cap = StrokeCap.Round)
                drawCircle(color = Color.White.copy(alpha = fade), radius = 2.8f, center = Offset(x, y))
            }
        }
    }
}

private fun DrawScope.drawFireBlast(p: Float, target: Rect, particles: List<FxParticle>) {
    val fade = sin(p * PI.toFloat()).coerceIn(0f, 1f)
    drawBubbleImpactFrame(target, Color(0xFFFF3D00), Color(0xFFFFC107), fade * 0.92f, expandPx = fade * 14f)

    // Radiant fire aura engulfing the bubble
    drawCircle(
        brush = Brush.radialGradient(
            listOf(
                Color(0xFFFFEB3B).copy(alpha = fade * 0.42f),
                Color(0xFFFF6D00).copy(alpha = fade * 0.46f),
                Color(0xFFD50000).copy(alpha = fade * 0.2f),
                Color.Transparent
            ),
            center = target.center,
            radius = maxOf(target.width * 0.82f, 150f)
        ),
        radius = maxOf(target.width * 0.82f, 150f),
        center = target.center
    )

    // Rising flame tongues & embers tightly wrapping the message bubble
    particles.forEach { pt ->
        val local = ((p * 1.25f + pt.phaseOffset * 0.55f) % 1f)
        val x = target.left - 18f + pt.phaseOffset * (target.width + 36f) + sin(p * 16f + pt.angle) * 20f
        val y = target.bottom + 24f - local * (target.height + 150f)
        val r = pt.radius * (0.95f + (1f - local) * 1.25f)
        val col = when (pt.colorIndex) {
            0 -> Color(0xFFFFEB3B)
            1 -> Color(0xFFFF9800)
            2 -> Color(0xFFFF3D00)
            else -> Color(0xFFFFC400)
        }
        drawCircle(color = col.copy(alpha = fade * (1f - local) * 0.84f), radius = r, center = Offset(x, y))
    }
}

private fun DrawScope.drawThunderLightning(p: Float, target: Rect, seed: Long, particles: List<FxParticle>) {
    val strike = target.center
    val flash = when {
        p < 0.16f -> (p / 0.16f) * 0.9f
        p < 0.34f -> (1f - (p - 0.16f) / 0.18f) * 0.85f
        p in 0.42f..0.54f -> 0.78f
        else -> (1f - p).coerceAtLeast(0f) * 0.35f
    }
    drawBubbleImpactFrame(target, Color(0xFF00E5FF), Color(0xFFFFFF8D), flash, expandPx = flash * 16f)

    // Bolt strikes from top of screen directly onto the top/center of the message bubble
    val rng = Random(seed + (p * 6f).toInt())
    val fade = (1f - p).coerceIn(0f, 1f)
    repeat(2) { b ->
        val startX = strike.x + if (b == 0) -65f else 70f
        val endX = strike.x + if (b == 0) -target.width * 0.14f else target.width * 0.14f
        val endY = target.top + target.height * 0.3f
        val path = Path().apply { moveTo(startX.coerceIn(20f, size.width - 20f), 0f) }
        val steps = 8
        repeat(steps) { s ->
            val t = (s + 1).toFloat() / steps
            val bx = startX + (endX - startX) * t + if (s < steps - 1) (rng.nextFloat() - 0.5f) * 90f else 0f
            val by = endY * t
            path.lineTo(bx, by)
        }
        drawPath(path, color = Color(0xFF00E5FF).copy(alpha = fade * 0.65f), style = Stroke(width = 16f, cap = StrokeCap.Round))
        drawPath(path, color = Color(0xFFFFFF8D).copy(alpha = fade * 0.96f), style = Stroke(width = 5f, cap = StrokeCap.Round))
    }

    // Impact sparks bouncing off the message bubble
    particles.take(24).forEach { pt ->
        val dist = 12f + p * maxOf(target.width * 0.58f, 110f) * pt.speed
        val cx = strike.x + cos(pt.angle) * dist
        val cy = strike.y + sin(pt.angle) * dist * 0.7f
        drawCircle(color = Color(0xFFFFFF8D).copy(alpha = fade * 0.95f), radius = 3.8f, center = Offset(cx, cy))
    }
}

private fun DrawScope.drawMagicEffect(p: Float, target: Rect, particles: List<FxParticle>) {
    val center = target.center
    val fade = sin(p * PI.toFloat()).coerceIn(0f, 1f)
    val maxR = maxOf(target.width * 0.76f, 145f)

    drawBubbleImpactFrame(target, Color(0xFFA855F7), Color(0xFFFFD54F), fade * 0.9f, expandPx = fade * 10f)

    drawCircle(
        brush = Brush.radialGradient(
            listOf(Color(0xFFA855F7).copy(alpha = fade * 0.34f), Color(0xFFEC4899).copy(alpha = fade * 0.14f), Color.Transparent),
            center = center,
            radius = maxR
        ),
        radius = maxR,
        center = center
    )
    particles.forEach { pt ->
        val spiral = pt.angle + p * 6.0f
        val dist = (0.28f + p * 0.85f) * maxR * pt.speed * 0.75f
        val x = center.x + cos(spiral) * dist
        val y = center.y + sin(spiral) * dist * 0.68f - p * 28f
        val twinkle = 0.5f + 0.5f * sin(p * 18f + pt.phaseOffset * 10f)
        val col = when (pt.colorIndex) {
            0 -> Color(0xFFFFD54F)
            1 -> Color(0xFFA855F7)
            2 -> Color(0xFFEC4899)
            else -> Color.White
        }
        drawFourPointStar(Offset(x, y), pt.radius * (0.65f + twinkle * 0.75f), col.copy(alpha = fade * twinkle))
    }
}

private fun DrawScope.drawFourPointStar(center: Offset, r: Float, color: Color) {
    val inner = r * 0.28f
    val path = Path().apply {
        moveTo(center.x, center.y - r)
        lineTo(center.x + inner, center.y - inner)
        lineTo(center.x + r, center.y)
        lineTo(center.x + inner, center.y + inner)
        lineTo(center.x, center.y + r)
        lineTo(center.x - inner, center.y + inner)
        lineTo(center.x - r, center.y)
        lineTo(center.x - inner, center.y - inner)
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawHeartExplosion(p: Float, target: Rect, particles: List<FxParticle>) {
    val origin = target.center
    val fade = (1f - ((p - 0.65f) / 0.35f).coerceIn(0f, 1f))
    val maxR = maxOf(target.width * 0.76f, 145f)
    val palette = listOf(Color(0xFFFF1744), Color(0xFFFF4081), Color(0xFFFF80AB), Color(0xFFE040FB))

    drawBubbleImpactFrame(target, Color(0xFFFF4081), Color(0xFFFF80AB), fade * 0.8f, expandPx = p * 14f)

    particles.take(28).forEach { pt ->
        val dist = p.pow(0.75f) * maxR * pt.speed
        val x = origin.x + cos(pt.angle) * dist * 0.9f + sin(p * 8f + pt.phaseOffset * 6f) * 12f
        val y = origin.y + sin(pt.angle) * dist * 0.55f - p * 140f * pt.speed
        val r = pt.radius * (1.05f + p * 0.35f)
        drawHeart(Offset(x, y), r, palette[pt.colorIndex % palette.size].copy(alpha = fade * 0.92f))
    }
}

private fun DrawScope.drawHeart(center: Offset, r: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y + r * 0.8f)
        cubicTo(center.x - r * 1.4f, center.y - r * 0.1f, center.x - r * 0.7f, center.y - r * 1.2f, center.x, center.y - r * 0.35f)
        cubicTo(center.x + r * 0.7f, center.y - r * 1.2f, center.x + r * 1.4f, center.y - r * 0.1f, center.x, center.y + r * 0.8f)
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawPartyBlast(p: Float, target: Rect, particles: List<FxParticle>) {
    val origin = target.center
    val fade = (1f - ((p - 0.70f) / 0.30f).coerceIn(0f, 1f))
    val colors = listOf(Color(0xFFFF4081), Color(0xFF00E676), Color(0xFFFFEA00), Color(0xFF00B0FF))

    drawBubbleImpactFrame(target, Color(0xFFFFEA00), Color(0xFFFF4081), fade * 0.78f, expandPx = p * 14f)

    particles.forEach { pt ->
        val vx = cos(pt.angle) * maxOf(target.width * 0.82f, 160f) * pt.speed
        val vy = -(90f + pt.speed * 190f)
        val x = origin.x + vx * p + sin(p * 12f + pt.phaseOffset * 10f) * 14f
        val y = origin.y + vy * p + 0.5f * 420f * p * p
        val w = pt.radius * 1.35f
        val h = pt.radius * 0.65f
        rotate(degrees = pt.spin * p, pivot = Offset(x, y)) {
            drawRoundRect(
                color = colors[pt.colorIndex % colors.size].copy(alpha = fade * 0.94f),
                topLeft = Offset(x - w / 2f, y - h / 2f),
                size = Size(w, h),
                cornerRadius = CornerRadius(3f, 3f)
            )
        }
    }
}

private fun DrawScope.drawMeteorEffect(p: Float, target: Rect, particles: List<FxParticle>) {
    val impactP = 0.58f
    val dest = target.center
    val start = Offset((dest.x - size.width * 0.62f).coerceAtLeast(-60f), (dest.y - size.height * 0.52f).coerceAtLeast(-60f))

    if (p < impactP) {
        val flight = (p / impactP).pow(1.18f)
        val headX = start.x + (dest.x - start.x) * flight
        val headY = start.y + (dest.y - start.y) * flight
        val tailX = headX - (dest.x - start.x) * 0.42f
        val tailY = headY - (dest.y - start.y) * 0.42f

        drawLine(
            brush = Brush.linearGradient(
                listOf(Color.Transparent, Color(0xFFFF3D00).copy(alpha = 0.72f), Color(0xFFFFE57F)),
                start = Offset(tailX, tailY),
                end = Offset(headX, headY)
            ),
            start = Offset(tailX, tailY),
            end = Offset(headX, headY),
            strokeWidth = 34f,
            cap = StrokeCap.Round
        )
        drawCircle(color = Color.White, radius = 18f, center = Offset(headX, headY))
        drawCircle(color = Color(0xFFFF6D00).copy(alpha = 0.65f), radius = 34f, center = Offset(headX, headY))

        particles.take(24).forEach { pt ->
            val t = pt.phaseOffset
            val sx = tailX + (headX - tailX) * t + pt.drift * 20f * (1f - t)
            val sy = tailY + (headY - tailY) * t + pt.drift * 20f * (1f - t)
            drawCircle(color = Color(0xFFFFC107).copy(alpha = t * 0.9f), radius = pt.radius * 0.52f, center = Offset(sx, sy))
        }
    } else {
        // Meteor crash impact directly onto the message bubble!
        val bp = ((p - impactP) / (1f - impactP)).coerceIn(0f, 1f)
        val fade = 1f - bp
        val maxR = maxOf(target.width * 0.85f, 160f)

        drawBubbleImpactFrame(target, Color(0xFFFF3D00), Color(0xFFFFE57F), fade, expandPx = bp * 26f)
        drawCircle(
            color = Color(0xFFFF6D00).copy(alpha = fade * 0.75f),
            radius = bp * maxR,
            center = dest,
            style = Stroke(width = (14f * fade).coerceAtLeast(1f))
        )
        particles.take(30).forEach { pt ->
            val d = bp.pow(0.7f) * maxR * pt.speed
            drawCircle(
                color = (if (pt.colorIndex % 2 == 0) Color(0xFFFFE57F) else Color(0xFFFF3D00)).copy(alpha = fade * 0.9f),
                radius = pt.radius * 0.75f * (0.4f + fade),
                center = Offset(dest.x + cos(pt.angle) * d, dest.y + sin(pt.angle) * d * 0.8f)
            )
        }
    }
}

private fun DrawScope.drawLaserEffect(p: Float, target: Rect, isSentByMe: Boolean, particles: List<FxParticle>) {
    val strike = target.center
    val fade = sin(p * PI.toFloat()).coerceIn(0f, 1f)
    val startX = if (isSentByMe) 0f else size.width
    val travel = (p * 1.9f).coerceIn(0f, 1f)
    val endX = startX + (strike.x - startX) * travel

    // High-energy neon laser beam firing straight into the message bubble
    drawLine(color = Color(0xFF00E5FF).copy(alpha = fade * 0.48f), start = Offset(startX, strike.y), end = Offset(endX, strike.y), strokeWidth = 30f, cap = StrokeCap.Round)
    drawLine(color = Color(0xFFFF1744).copy(alpha = fade * 0.88f), start = Offset(startX, strike.y), end = Offset(endX, strike.y), strokeWidth = 9f, cap = StrokeCap.Round)
    drawLine(color = Color.White.copy(alpha = fade), start = Offset(startX, strike.y), end = Offset(endX, strike.y), strokeWidth = 3.2f, cap = StrokeCap.Round)

    // Impact glow & sparks when beam locks onto the message bubble
    if (travel > 0.75f) {
        val hitFade = fade * ((travel - 0.75f) / 0.25f).coerceIn(0f, 1f)
        drawBubbleImpactFrame(target, Color(0xFFFF1744), Color(0xFF00E5FF), hitFade, expandPx = p * 12f)
        particles.take(20).forEach { pt ->
            val dist = 16f + pt.speed * 78f * p
            drawCircle(
                color = if (pt.colorIndex % 2 == 0) Color.White.copy(alpha = hitFade) else Color(0xFF00E5FF).copy(alpha = hitFade),
                radius = 4f,
                center = Offset(strike.x + cos(pt.angle) * dist, strike.y + sin(pt.angle) * dist)
            )
        }
    }
}

private fun DrawScope.drawSmokeEffect(p: Float, target: Rect, particles: List<FxParticle>) {
    val center = target.center
    val fade = sin(p * PI.toFloat()).coerceIn(0f, 1f)
    val maxR = maxOf(target.width * 0.65f, 120f)
    drawBubbleImpactFrame(target, Color(0xFF90A4AE), Color(0xFFCFD8DC), fade * 0.45f)
    particles.take(28).forEach { pt ->
        val dist = p.pow(0.7f) * maxR * pt.speed
        val x = center.x + cos(pt.angle) * dist
        val y = center.y + sin(pt.angle) * dist * 0.62f - p * 34f
        val col = if (pt.colorIndex % 2 == 0) Color(0xFFCFD8DC) else Color(0xFF90A4AE)
        drawCircle(color = col.copy(alpha = fade * 0.44f), radius = pt.radius * (2.6f + p * 2.4f), center = Offset(x, y))
    }
}

private fun DrawScope.drawNinjaEffect(p: Float, target: Rect, particles: List<FxParticle>) {
    val center = target.center
    val fade = (1f - p).coerceIn(0f, 1f)
    val slashP = (p * 2.4f).coerceIn(0f, 1f)
    val start = Offset(target.left - 34f, target.bottom + 24f)
    val end = Offset(target.right + 34f, target.top - 24f)
    val cur = Offset(start.x + (end.x - start.x) * slashP, start.y + (end.y - start.y) * slashP)

    drawBubbleImpactFrame(target, Color(0xFF00E5FF), Color(0xFFFFFFFF), fade * 0.78f, expandPx = p * 10f)

    // Katana slash gleam directly across the message bubble
    drawLine(color = Color(0xFF00E5FF).copy(alpha = fade * 0.72f), start = start, end = cur, strokeWidth = 22f * fade + 2f, cap = StrokeCap.Round)
    drawLine(color = Color.White.copy(alpha = fade), start = start, end = cur, strokeWidth = 6f * fade + 1f, cap = StrokeCap.Round)

    // Ink smoke puff bursting around the bubble
    particles.take(24).forEach { pt ->
        val d = p * maxOf(target.width * 0.65f, 120f) * pt.speed
        drawCircle(
            color = (if (pt.colorIndex == 0) Color(0xFF00E5FF) else Color(0xFF263238)).copy(alpha = fade * 0.58f),
            radius = pt.radius * (1.1f + p * 1.2f),
            center = Offset(center.x + cos(pt.angle) * d, center.y + sin(pt.angle) * d * 0.7f)
        )
    }
}

private fun DrawScope.drawPortalEffect(p: Float, target: Rect, particles: List<FxParticle>) {
    val center = target.center
    val open = sin(p * PI.toFloat()).coerceIn(0f, 1f)
    val baseR = maxOf(target.width * 0.56f, target.height * 0.95f) * (0.3f + open * 0.78f)

    drawBubbleImpactFrame(target, Color(0xFF7C4DFF), Color(0xFF00E5FF), open * 0.85f)

    withTransform({ rotate(degrees = p * 540f, pivot = center) }) {
        listOf(Color(0xFF7C4DFF), Color(0xFF00E5FF), Color(0xFFFF4081)).forEachIndexed { idx, col ->
            drawCircle(
                color = col.copy(alpha = open * (0.78f - idx * 0.16f)),
                radius = (baseR - idx * 14f).coerceAtLeast(10f),
                center = center,
                style = Stroke(width = 9f - idx * 2f)
            )
        }
    }
    particles.take(30).forEach { pt ->
        val angle = pt.angle + p * 8.5f
        val r = baseR * (0.45f + pt.speed * 0.7f)
        val col = if (pt.colorIndex % 2 == 0) Color(0xFF00E5FF) else Color(0xFFD500F9)
        drawCircle(
            color = col.copy(alpha = open * 0.92f),
            radius = pt.radius * 0.5f,
            center = Offset(center.x + cos(angle) * r, center.y + sin(angle) * r * 0.75f)
        )
    }
}

private fun DrawScope.drawIceEffect(p: Float, target: Rect, particles: List<FxParticle>) {
    val center = target.center
    val fade = sin(p * PI.toFloat()).coerceIn(0f, 1f)
    drawBubbleImpactFrame(target, Color(0xFF40C4FF), Color(0xFFE1F5FE), fade * 0.92f, expandPx = fade * 8f)

    // Radial frost crystal spikes erupting from the message bubble
    val spikeCount = 10
    val maxLen = maxOf(target.width * 0.62f, 120f) * p.pow(0.6f)
    for (i in 0 until spikeCount) {
        val a = (i * 2.0 * PI / spikeCount).toFloat() + 0.15f
        val tip = Offset(center.x + cos(a) * maxLen, center.y + sin(a) * maxLen * 0.68f)
        drawLine(color = Color(0xFFE1F5FE).copy(alpha = fade * 0.88f), start = center, end = tip, strokeWidth = 4.2f, cap = StrokeCap.Round)
    }
    // Snowflakes falling onto and around the bubble
    particles.forEach { pt ->
        val x = target.left - 24f + pt.phaseOffset * (target.width + 48f) + sin(p * 8f + pt.angle) * 16f
        val y = (target.top - 70f) + p * (target.height + 140f) * (0.4f + pt.speed * 0.6f)
        drawFourPointStar(Offset(x, y), pt.radius * 0.75f, Color(0xFFE1F5FE).copy(alpha = fade * 0.92f))
    }
}

private fun DrawScope.drawWaterSplash(p: Float, target: Rect, particles: List<FxParticle>) {
    val origin = target.center
    val fade = (1f - p).coerceIn(0f, 1f)
    val maxR = maxOf(target.width * 0.68f, 130f)

    drawBubbleImpactFrame(target, Color(0xFF00B0FF), Color(0xFF80D8FF), fade * 0.85f, expandPx = p * 16f)

    // Expanding water ripples from the message bubble
    repeat(3) { r ->
        val rp = ((p - r * 0.14f) / 0.72f).coerceIn(0f, 1f)
        if (rp > 0f) {
            drawCircle(
                color = Color(0xFF00B0FF).copy(alpha = (1f - rp) * 0.62f),
                radius = rp * maxR,
                center = origin,
                style = Stroke(width = 6.5f * (1f - rp) + 1f)
            )
        }
    }
    // Droplet spray arcing off the bubble with gravity
    particles.take(32).forEach { pt ->
        val x = origin.x + cos(pt.angle) * maxR * 0.92f * pt.speed * p
        val y = origin.y + sin(pt.angle) * maxR * 0.55f * pt.speed * p - 92f * p + 220f * p * p
        val col = if (pt.colorIndex % 2 == 0) Color(0xFF00B0FF) else Color(0xFF80D8FF)
        drawCircle(color = col.copy(alpha = fade * 0.92f), radius = pt.radius * 0.72f, center = Offset(x, y))
    }
}

private fun DrawScope.drawGhostEffect(p: Float, target: Rect, particles: List<FxParticle>) {
    val center = target.center
    val fade = sin(p * PI.toFloat()).coerceIn(0f, 1f)
    val gx = center.x + sin(p * 10f) * 38f
    val gy = center.y + 42f - p * 96f

    drawBubbleImpactFrame(target, Color(0xFFB388FF), Color(0xFF64FFDA), fade * 0.78f, expandPx = fade * 10f)

    drawCircle(
        brush = Brush.radialGradient(
            listOf(Color(0xFFE8EAF6).copy(alpha = fade * 0.58f), Color(0xFFB388FF).copy(alpha = fade * 0.28f), Color.Transparent),
            center = Offset(gx, gy),
            radius = 96f
        ),
        radius = 96f,
        center = Offset(gx, gy)
    )
    particles.take(24).forEach { pt ->
        val x = target.left - 16f + pt.phaseOffset * (target.width + 32f) + sin(p * 6f + pt.angle) * 24f
        val y = target.bottom + 24f - p * (target.height + 120f) * pt.speed
        val col = if (pt.colorIndex % 2 == 0) Color(0xFFE8EAF6) else Color(0xFF64FFDA)
        drawCircle(color = col.copy(alpha = fade * 0.58f), radius = pt.radius * 1.15f, center = Offset(x, y))
    }
}

private fun DrawScope.drawGalaxyEffect(p: Float, target: Rect, particles: List<FxParticle>) {
    val center = target.center
    val fade = sin(p * PI.toFloat()).coerceIn(0f, 1f)
    val maxR = maxOf(target.width * 0.78f, 150f)

    drawBubbleImpactFrame(target, Color(0xFF7C4DFF), Color(0xFF18FFFF), fade * 0.85f, expandPx = fade * 8f)

    drawCircle(
        brush = Brush.radialGradient(
            listOf(Color(0xFF651FFF).copy(alpha = fade * 0.4f), Color(0xFF18FFFF).copy(alpha = fade * 0.14f), Color.Transparent),
            center = center,
            radius = maxR
        ),
        radius = maxR,
        center = center
    )
    val palette = listOf(Color(0xFF18FFFF), Color(0xFFFF4081), Color(0xFFE0E7FF), Color(0xFF7C4DFF))
    particles.forEach { pt ->
        val armAngle = pt.angle + p * 6.5f + pt.speed * 2.5f
        val r = maxR * 0.85f * pt.speed * (0.3f + p * 0.7f)
        val x = center.x + cos(armAngle) * r
        val y = center.y + sin(armAngle) * r * 0.56f
        drawFourPointStar(Offset(x, y), pt.radius * 0.7f, palette[pt.colorIndex % palette.size].copy(alpha = fade * 0.92f))
    }
}

private fun DrawScope.drawSuperPunch(p: Float, target: Rect, isSentByMe: Boolean, particles: List<FxParticle>) {
    val center = target.center
    val impactP = 0.24f
    val maxR = maxOf(target.width * 0.78f, 150f)

    if (p < impactP) {
        // Incoming kinetic punch streak slamming into the message bubble!
        val lp = (p / impactP).pow(1.4f)
        val startX = if (isSentByMe) 0f else size.width
        val fistX = startX + (center.x - startX) * lp
        drawLine(
            brush = Brush.linearGradient(
                listOf(Color.Transparent, Color(0xFFFFC400).copy(alpha = 0.75f), Color.White),
                start = Offset(startX, center.y),
                end = Offset(fistX, center.y)
            ),
            start = Offset(startX, center.y),
            end = Offset(fistX, center.y),
            strokeWidth = 26f,
            cap = StrokeCap.Round
        )
        drawCircle(color = Color(0xFFFF3D00), radius = 26f, center = Offset(fistX, center.y))
        drawCircle(color = Color(0xFFFFC400), radius = 16f, center = Offset(fistX, center.y))
        return
    }

    val bp = ((p - impactP) / (1f - impactP)).coerceIn(0f, 1f)
    val fade = (1f - bp).coerceIn(0f, 1f)

    drawBubbleImpactFrame(target, Color(0xFFFF3D00), Color(0xFFFFC400), fade, expandPx = bp * 26f)

    // Comic burst impact rays centered on the message bubble
    val rayCount = 16
    for (i in 0 until rayCount) {
        val a = (i * 2.0 * PI / rayCount).toFloat()
        val r1 = 28f + bp * maxR * 0.28f
        val r2 = 56f + bp * maxR * 0.85f
        drawLine(
            color = (if (i % 2 == 0) Color(0xFFFFC400) else Color(0xFFFF3D00)).copy(alpha = fade * 0.9f),
            start = Offset(center.x + cos(a) * r1, center.y + sin(a) * r1),
            end = Offset(center.x + cos(a) * r2, center.y + sin(a) * r2),
            strokeWidth = (10f * fade).coerceAtLeast(2f),
            cap = StrokeCap.Round
        )
    }
    // Kinetic shockwave ring
    drawCircle(
        color = Color.White.copy(alpha = fade * 0.88f),
        radius = bp.pow(0.6f) * maxR * 0.72f,
        center = center,
        style = Stroke(width = (16f * fade).coerceAtLeast(2f))
    )
    particles.take(22).forEach { pt ->
        val d = bp.pow(0.65f) * maxR * pt.speed
        drawCircle(
            color = (if (pt.colorIndex % 2 == 0) Color(0xFFFFC400) else Color(0xFFFF3D00)).copy(alpha = fade),
            radius = pt.radius * 0.75f * fade + 2f,
            center = Offset(center.x + cos(pt.angle) * d, center.y + sin(pt.angle) * d)
        )
    }
}
