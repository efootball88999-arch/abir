package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ReactionSettings
import com.example.model.SupportedReactions
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

data class ReactionBurstEvent(
    val id: Long = System.nanoTime(),
    val emoji: String
)

private data class ParticleSpec(
    val angleRad: Float,
    val radiusFactor: Float,
    val speedFactor: Float,
    val sizeDp: Float,
    val phase: Float,
    val color: Color,
    val isRing: Boolean = false
)

/**
 * Full-overlay Canvas + Compose animation engine that plays distinct, expressive
 * physics animations per emoji, synchronized with ReactionSoundEngine.
 */
@Composable
fun ReactionAnimationOverlay(
    event: ReactionBurstEvent?,
    settings: ReactionSettings,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (event == null || !settings.animationsEnabled || !settings.isEmojiEnabled(event.emoji)) {
        return
    }

    val progress = remember(event.id) { Animatable(0f) }
    val durationMs = remember(settings.durationSeconds) {
        (settings.durationSeconds.coerceIn(0.5f, 10.0f) * 1000f).toInt()
    }
    val sizeScale = settings.size.scale

    val normalizedEmoji = remember(event.emoji) { SupportedReactions.normalize(event.emoji) }
    val particles = remember(event.id, normalizedEmoji) {
        val rng = Random(event.id)
        val palette = when (normalizedEmoji) {
            SupportedReactions.normalize(SupportedReactions.LOVE) -> listOf(Color(0xFFFF4D6D), Color(0xFFFF758F), Color(0xFFFFB3C1), Color(0xFFE11D48))
            SupportedReactions.normalize(SupportedReactions.HAHA) -> listOf(Color(0xFFFACC15), Color(0xFFF59E0B), Color(0xFFFEF08A), Color(0xFF38BDF8))
            SupportedReactions.normalize(SupportedReactions.SAD) -> listOf(Color(0xFF38BDF8), Color(0xFF0EA5E9), Color(0xFF60A5FA), Color(0xFF93C5FD))
            SupportedReactions.normalize(SupportedReactions.ANGRY) -> listOf(Color(0xFFEF4444), Color(0xFFF97316), Color(0xFFDC2626), Color(0xFFFACC15))
            SupportedReactions.normalize(SupportedReactions.WOW) -> listOf(Color(0xFFA855F7), Color(0xFF38BDF8), Color(0xFFFACC15), Color(0xFFEC4899))
            SupportedReactions.normalize(SupportedReactions.LIKE) -> listOf(Color(0xFF3B82F6), Color(0xFF22D3EE), Color(0xFF60A5FA), Color(0xFF10B981))
            else -> listOf(Color(0xFF6366F1), Color(0xFF14B8A6), Color(0xFFF59E0B), Color(0xFFEC4899))
        }
        List(22) { idx ->
            ParticleSpec(
                angleRad = (idx * (2f * PI.toFloat() / 22f)) + (rng.nextFloat() - 0.5f) * 0.35f,
                radiusFactor = 0.45f + rng.nextFloat() * 0.75f,
                speedFactor = 0.7f + rng.nextFloat() * 0.65f,
                sizeDp = 5f + rng.nextFloat() * 10f,
                phase = rng.nextFloat() * 6.28f,
                color = palette[idx % palette.size],
                isRing = idx % 5 == 0
            )
        }
    }

    LaunchedEffect(event.id, durationMs) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = durationMs, easing = LinearEasing)
        )
        onFinished()
    }

    val p = progress.value
    val fadeOut = when {
        p < 0.12f -> p / 0.12f
        p > 0.78f -> ((1f - p) / 0.22f).coerceIn(0f, 1f)
        else -> 1f
    }

    // Distinct per-emoji transform choreography
    val heroScale = when (normalizedEmoji) {
        SupportedReactions.normalize(SupportedReactions.LOVE) -> (1f + 0.28f * sin(p * PI.toFloat() * 4f)) * sizeScale * (0.4f + 0.6f * fadeOut)
        SupportedReactions.normalize(SupportedReactions.HAHA) -> (1f + 0.18f * sin(p * PI.toFloat() * 8f)) * sizeScale
        SupportedReactions.normalize(SupportedReactions.SAD) -> (0.9f + 0.12f * (1f - p)) * sizeScale
        SupportedReactions.normalize(SupportedReactions.ANGRY) -> (1.08f + 0.22f * sin(p * PI.toFloat() * 10f)) * sizeScale
        SupportedReactions.normalize(SupportedReactions.WOW) -> (0.4f + 0.9f * sin((p * 1.4f).coerceAtMost(1f) * PI.toFloat() * 0.6f)) * sizeScale
        SupportedReactions.normalize(SupportedReactions.LIKE) -> (0.5f + 0.75f * (1f - (1f - p) * (1f - p))) * sizeScale
        else -> (0.6f + 0.55f * sin(p * PI.toFloat())) * sizeScale
    }.coerceAtLeast(0.1f)

    val heroRotation = when (normalizedEmoji) {
        SupportedReactions.normalize(SupportedReactions.HAHA) -> sin(p * PI.toFloat() * 10f) * 18f
        SupportedReactions.normalize(SupportedReactions.ANGRY) -> sin(p * PI.toFloat() * 18f) * 14f
        SupportedReactions.normalize(SupportedReactions.SAD) -> sin(p * PI.toFloat() * 3f) * 8f
        SupportedReactions.normalize(SupportedReactions.LIKE) -> -16f * sin(p * PI.toFloat() * 2f)
        SupportedReactions.normalize(SupportedReactions.WOW) -> sin(p * PI.toFloat() * 6f) * 6f
        else -> 0f
    }

    val heroOffsetX = when (normalizedEmoji) {
        SupportedReactions.normalize(SupportedReactions.ANGRY) -> (sin(p * PI.toFloat() * 22f) * 20f).roundToInt()
        else -> 0
    }

    val heroOffsetY = when (normalizedEmoji) {
        SupportedReactions.normalize(SupportedReactions.LOVE) -> (-110f * p * sizeScale).roundToInt()
        SupportedReactions.normalize(SupportedReactions.HAHA) -> (-40f * kotlin.math.abs(sin(p * PI.toFloat() * 5f)) * sizeScale).roundToInt()
        SupportedReactions.normalize(SupportedReactions.SAD) -> (95f * p * sizeScale).roundToInt()
        SupportedReactions.normalize(SupportedReactions.LIKE) -> (-85f * p * sizeScale).roundToInt()
        SupportedReactions.normalize(SupportedReactions.WOW) -> (-45f * sin(p * PI.toFloat()) * sizeScale).roundToInt()
        else -> (-60f * p * sizeScale).roundToInt()
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = (size.minDimension * 0.42f) * sizeScale

            // Expanding aura pulse ring
            val auraColor = particles.firstOrNull()?.color ?: Color(0xFF6366F1)
            val ringRadius = maxRadius * (0.25f + p * 0.95f)
            drawCircle(
                color = auraColor.copy(alpha = (0.30f * fadeOut).coerceIn(0f, 1f)),
                radius = ringRadius,
                center = center
            )

            // Particles tailored per emoji physics
            particles.forEach { spec ->
                val t = (p * spec.speedFactor).coerceIn(0f, 1f)
                val pos = when (normalizedEmoji) {
                    SupportedReactions.normalize(SupportedReactions.SAD) -> {
                        // Falling teardrops
                        val x = center.x + cos(spec.angleRad) * maxRadius * 0.55f * spec.radiusFactor
                        val y = center.y - maxRadius * 0.45f + (t * maxRadius * 1.4f)
                        Offset(x, y)
                    }
                    SupportedReactions.normalize(SupportedReactions.LOVE) -> {
                        // Rising drifting hearts/sparkles
                        val drift = sin(t * 6f + spec.phase) * 26f
                        val x = center.x + cos(spec.angleRad) * maxRadius * 0.65f * t + drift
                        val y = center.y + 40f - (t * maxRadius * 1.3f * spec.radiusFactor)
                        Offset(x, y)
                    }
                    SupportedReactions.normalize(SupportedReactions.ANGRY) -> {
                        // Aggressive outward ember burst
                        val dist = maxRadius * t * spec.radiusFactor * 1.1f
                        val jitter = sin(t * 30f + spec.phase) * 8f
                        Offset(
                            center.x + cos(spec.angleRad) * dist + jitter,
                            center.y + sin(spec.angleRad) * dist - (t * 45f)
                        )
                    }
                    else -> {
                        // Radial joyful burst (Haha, Wow, Like, Extra)
                        val dist = maxRadius * (0.15f + t * spec.radiusFactor)
                        Offset(
                            center.x + cos(spec.angleRad) * dist,
                            center.y + sin(spec.angleRad) * dist
                        )
                    }
                }
                val r = (spec.sizeDp.dp.toPx() * sizeScale * (1f - t * 0.45f)).coerceAtLeast(2f)
                drawCircle(
                    color = spec.color.copy(alpha = (0.9f * fadeOut).coerceIn(0f, 1f)),
                    radius = r,
                    center = pos
                )
            }
        }

        // Secondary floating mini emojis around hero
        val miniPositions = remember(event.id) {
            listOf(-72 to -48, 76 to -52, -88 to 40, 84 to 34)
        }
        miniPositions.forEachIndexed { idx, (dx, dy) ->
            val miniScale = (0.55f + 0.35f * sin((p + idx * 0.12f) * PI.toFloat())) * sizeScale
            Text(
                text = event.emoji,
                fontSize = 26.sp,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (dx * (0.4f + p * 0.9f) * sizeScale).roundToInt(),
                            (dy * (0.4f + p * 0.9f) * sizeScale + heroOffsetY / 2).roundToInt()
                        )
                    }
                    .scale(miniScale.coerceAtLeast(0.1f))
                    .alpha((fadeOut * 0.78f).coerceIn(0f, 1f))
            )
        }

        // Hero emoji
        Text(
            text = event.emoji,
            fontSize = 68.sp,
            modifier = Modifier
                .offset { IntOffset(heroOffsetX, heroOffsetY) }
                .scale(heroScale)
                .rotate(heroRotation)
                .alpha(fadeOut.coerceIn(0f, 1f))
        )
    }
}

/**
 * Compact stage used inside Reaction Animation Settings for live previewing
 * animation + sound before leaving settings.
 */
@Composable
fun ReactionPreviewStage(
    event: ReactionBurstEvent?,
    settings: ReactionSettings,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(180.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                    )
                )
            )
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(16.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        if (event == null) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = "Tap any emoji below to preview",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Animation: ${if (settings.animationsEnabled) "On" else "Off"} • Sound: ${if (settings.soundEnabled) "${(settings.soundVolume * 100).toInt()}%" else "Off"} • ${settings.durationSeconds}s • ${settings.size.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        ReactionAnimationOverlay(
            event = event,
            settings = settings,
            onFinished = onFinished
        )
    }
}
