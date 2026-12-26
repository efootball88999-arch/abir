package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.ChatKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

data class FloatingChatHead(
    val chatId: String,
    val title: String,
    val avatarColorHex: String,
    val avatarPhotoBase64: String = "",
    val chatKind: ChatKind = ChatKind.DIRECT,
    val preview: String = ""
)

object ChatHeadController {
    private val _heads = MutableStateFlow<List<FloatingChatHead>>(emptyList())
    val heads: StateFlow<List<FloatingChatHead>> = _heads.asStateFlow()

    fun open(head: FloatingChatHead) {
        val current = _heads.value.filterNot { it.chatId == head.chatId }
        _heads.value = (listOf(head) + current).take(4)
    }

    fun close(chatId: String) {
        _heads.value = _heads.value.filterNot { it.chatId == chatId }
    }

    fun clearAll() {
        _heads.value = emptyList()
    }
}

/**
 * Draggable in-app Floating Chat Head overlay so "Open chat head" gives an instant
 * persistent quick-jump bubble over every screen without requiring overlay permissions.
 */
@Composable
fun FloatingChatHeadOverlay(
    currentOpenChatId: String?,
    onOpenChat: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val heads by ChatHeadController.heads.collectAsStateWithLifecycle()
    val visibleHeads = remember(heads, currentOpenChatId) {
        heads.filter { it.chatId != currentOpenChatId }
    }
    if (visibleHeads.isEmpty()) return

    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }
        val bubbleSizePx = with(density) { 62.dp.toPx() }

        var offsetX by remember { mutableFloatStateOf((maxWidthPx - bubbleSizePx - with(density) { 12.dp.toPx() }).coerceAtLeast(16f)) }
        var offsetY by remember { mutableFloatStateOf((maxHeightPx * 0.42f).coerceAtLeast(120f)) }

        AnimatedVisibility(
            visible = visibleHeads.isNotEmpty(),
            enter = fadeIn() + scaleIn(initialScale = 0.7f),
            exit = fadeOut() + scaleOut(targetScale = 0.7f),
            modifier = Modifier
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .pointerInput(maxWidthPx, maxHeightPx) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        offsetX = (offsetX + dragAmount.x).coerceIn(8f, (maxWidthPx - bubbleSizePx - 8f).coerceAtLeast(8f))
                        offsetY = (offsetY + dragAmount.y).coerceIn(100f, (maxHeightPx - bubbleSizePx - 140f).coerceAtLeast(100f))
                    }
                }
        ) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                visibleHeads.forEachIndexed { idx, head ->
                    Box(
                        modifier = Modifier.testTag("chat_head_bubble_${head.chatId}")
                    ) {
                        Surface(
                            shape = if (idx == 0 && head.title.isNotBlank()) RoundedCornerShape(32.dp) else CircleShape,
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            shadowElevation = 10.dp,
                            tonalElevation = 4.dp,
                            modifier = Modifier
                                .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                                .clickable { onOpenChat(head.chatId) }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(3.dp)
                            ) {
                                BartaAvatar(
                                    name = head.title,
                                    colorHex = head.avatarColorHex,
                                    photoBase64 = head.avatarPhotoBase64,
                                    chatKind = head.chatKind,
                                    size = 52.dp
                                )
                            }
                        }

                        // Dismiss mini button
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 3.dp, y = (-3).dp)
                                .size(22.dp)
                                .shadow(3.dp, CircleShape)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.error)
                                .border(1.5.dp, Color.White, CircleShape)
                                .clickable { ChatHeadController.close(head.chatId) }
                                .testTag("chat_head_close_${head.chatId}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close chat head",
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }

                    if (idx == 0 && visibleHeads.size == 1 && head.title.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.85f),
                            modifier = Modifier.clickable { onOpenChat(head.chatId) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = head.title,
                                    color = MaterialTheme.colorScheme.inverseOnSurface,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
