package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Smooth bi-directional (Left AND Right) swipe-to-reply wrapper for any message bubble
 * (Text, Image, Video, Audio, File). Triggers [onReply] once dragged past threshold
 * with subtle haptic feedback and a spring return animation.
 */
@Composable
fun SwipeToReplyBox(
    enabled: Boolean,
    onReply: () -> Unit,
    modifier: Modifier = Modifier,
    iconTint: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    badgeColor: Color = MaterialTheme.colorScheme.primaryContainer,
    content: @Composable () -> Unit
) {
    val latestOnReply by rememberUpdatedState(onReply)
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val maxDragPx = with(density) { 84.dp.toPx() }
    val triggerThresholdPx = with(density) { 54.dp.toPx() }
    val offsetX = remember { Animatable(0f) }
    var triggeredHaptic by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (enabled) {
                    Modifier.pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = {
                                triggeredHaptic = false
                            },
                            onDragEnd = {
                                val current = offsetX.value
                                if (abs(current) >= triggerThresholdPx) {
                                    latestOnReply()
                                }
                                triggeredHaptic = false
                                scope.launch {
                                    offsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    )
                                }
                            },
                            onDragCancel = {
                                triggeredHaptic = false
                                scope.launch {
                                    offsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    )
                                }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                val next = (offsetX.value + dragAmount * 0.72f).coerceIn(-maxDragPx, maxDragPx)
                                if (!triggeredHaptic && abs(next) >= triggerThresholdPx) {
                                    triggeredHaptic = true
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                scope.launch {
                                    offsetX.snapTo(next)
                                }
                            }
                        )
                    }
                } else {
                    Modifier
                }
            )
    ) {
        val progress = (abs(offsetX.value) / triggerThresholdPx).coerceIn(0f, 1f)
        if (progress > 0.08f) {
            val isSwipingRight = offsetX.value > 0f
            Surface(
                shape = CircleShape,
                color = badgeColor.copy(alpha = (0.35f + progress * 0.65f).coerceIn(0f, 1f)),
                tonalElevation = if (progress >= 1f) 3.dp else 0.dp,
                modifier = Modifier
                    .align(if (isSwipingRight) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 10.dp)
                    .size(36.dp)
                    .graphicsLayer {
                        val s = 0.65f + (progress * 0.42f)
                        scaleX = s
                        scaleY = s
                        alpha = progress
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Reply,
                        contentDescription = "Reply",
                        tint = iconTint,
                        modifier = Modifier
                            .size(20.dp)
                            .graphicsLayer {
                                if (!isSwipingRight) {
                                    scaleX = -1f
                                }
                            }
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
        ) {
            content()
        }
    }
}
