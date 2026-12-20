package com.example.ui.components

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Realistic animated eye indicator shown when the recipient has seen a message.
 * Smoothly blinks both eyelids at a natural cadence while displaying sclera, iris,
 * pupil, and specular highlight.
 */
@Composable
fun BlinkingEyeSeenIcon(
    tint: Color,
    contentDescription: String = "Seen",
    size: Dp = 18.dp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "seen_eye_blink")
    // 0f = fully open, 1f = fully closed eyelid
    val blinkProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 3600
                0f at 0
                0f at 2650
                1f at 2790 using LinearOutSlowInEasing
                1f at 2850
                0f at 3010 using LinearOutSlowInEasing
                0f at 3600
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "eyelid_progress"
    )

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { this.contentDescription = contentDescription }
    ) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f
        val halfW = w * 0.46f
        val halfH = h * 0.30f

        // Smooth almond eye contour
        val eyePath = Path().apply {
            moveTo(cx - halfW, cy)
            quadraticTo(cx, cy - halfH * 1.95f, cx + halfW, cy)
            quadraticTo(cx, cy + halfH * 1.95f, cx - halfW, cy)
            close()
        }

        // Draw sclera + iris + pupil + moving eyelids clipped inside the eye opening
        clipPath(eyePath) {
            // Eye white (sclera)
            drawRect(
                color = Color.White.copy(alpha = 0.94f),
                topLeft = Offset(0f, 0f),
                size = Size(w, h)
            )

            // Iris
            val irisRadius = h * 0.23f
            drawCircle(
                color = tint,
                radius = irisRadius,
                center = Offset(cx, cy)
            )

            // Pupil
            drawCircle(
                color = Color(0xFF0F172A),
                radius = irisRadius * 0.50f,
                center = Offset(cx, cy)
            )

            // Specular highlight glint
            drawCircle(
                color = Color.White.copy(alpha = 0.92f),
                radius = irisRadius * 0.20f,
                center = Offset(cx - irisRadius * 0.28f, cy - irisRadius * 0.28f)
            )

            // Upper & lower eyelids sweeping shut during blink
            val lidHeight = (h * 0.54f) * blinkProgress
            if (lidHeight > 0.2f) {
                val lidColor = tint.copy(alpha = 0.95f)
                drawRect(
                    color = lidColor,
                    topLeft = Offset(0f, 0f),
                    size = Size(w, lidHeight)
                )
                drawRect(
                    color = lidColor,
                    topLeft = Offset(0f, h - lidHeight),
                    size = Size(w, lidHeight)
                )
            }
        }

        // Crisp eyelid contour stroke
        drawPath(
            path = eyePath,
            color = tint,
            style = Stroke(width = (w * 0.08f).coerceAtLeast(1.1f), cap = StrokeCap.Round)
        )

        // Subtle upper eyelashes for a lifelike eye silhouette
        val lashStroke = (w * 0.055f).coerceAtLeast(0.8f)
        if (blinkProgress < 0.5f) {
            drawLine(
                color = tint.copy(alpha = 0.8f),
                start = Offset(cx, cy - halfH * 0.98f),
                end = Offset(cx, cy - halfH * 1.42f),
                strokeWidth = lashStroke,
                cap = StrokeCap.Round
            )
            drawLine(
                color = tint.copy(alpha = 0.72f),
                start = Offset(cx - halfW * 0.42f, cy - halfH * 0.78f),
                end = Offset(cx - halfW * 0.56f, cy - halfH * 1.22f),
                strokeWidth = lashStroke,
                cap = StrokeCap.Round
            )
            drawLine(
                color = tint.copy(alpha = 0.72f),
                start = Offset(cx + halfW * 0.42f, cy - halfH * 0.78f),
                end = Offset(cx + halfW * 0.56f, cy - halfH * 1.22f),
                strokeWidth = lashStroke,
                cap = StrokeCap.Round
            )
        }
    }
}
