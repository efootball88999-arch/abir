package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CallKind
import com.example.model.CallSession
import kotlin.math.roundToInt

/**
 * Draggable in-app Liquid Glass floating call bar shown when the user minimizes an active Audio or Video Call.
 */
@Composable
fun MinimizedCallBanner(
    call: CallSession,
    currentUserId: String,
    elapsedSeconds: Int,
    onExpand: () -> Unit,
    onToggleMute: () -> Unit,
    onEndCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isCaller = call.callerId == currentUserId
    val localMuted = if (isCaller) call.callerMuted else call.calleeMuted
    val isVideo = call.kind() == CallKind.VIDEO
    val peerName = call.peerNameFor(currentUserId)
    val mins = elapsedSeconds / 60
    val secs = elapsedSeconds % 60
    val timer = "%02d:%02d".format(mins, secs)
    val callType = if (isVideo) "Video Call" else "Audio Call"
    val direction = if (isCaller) "↗ Outgoing" else "↙ Incoming"

    var dragY by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .offset { IntOffset(0, dragY.roundToInt()) }
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = LiquidGlass.CardShape,
                isDark = true,
                tintBrush = Brush.linearGradient(
                    listOf(
                        Color(0xFF1F233B).copy(alpha = 0.88f),
                        Color(0xFF1A353A).copy(alpha = 0.88f)
                    )
                ),
                borderWidth = 1.4.dp,
                shadowElevation = 14.dp,
                causticColor = LiquidGlass.Aqua,
                iridescentBorder = true
            )
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    dragY = (dragY + dragAmount.y).coerceIn(0f, 1200f)
                }
            }
            .clickable(onClick = onExpand)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("minimized_call_banner")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(LiquidGlass.AquaSoft, LiquidGlass.AquaDeep)))
                    .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape)
            ) {
                Icon(
                    imageVector = if (isVideo) Icons.Filled.Videocam else Icons.Filled.Call,
                    contentDescription = callType,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = peerName,
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$direction • $callType • $timer",
                    color = LiquidGlass.AquaSoft,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onToggleMute,
                modifier = Modifier.testTag("minimized_call_mute")
            ) {
                Icon(
                    imageVector = if (localMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                    contentDescription = stringResource(R.string.call_mute_cd),
                    tint = if (localMuted) Color(0xFFFF8A80) else Color.White
                )
            }

            IconButton(
                onClick = onExpand,
                modifier = Modifier.testTag("minimized_call_expand")
            ) {
                Icon(
                    imageVector = Icons.Filled.OpenInFull,
                    contentDescription = "Expand call",
                    tint = Color.White
                )
            }

            Surface(
                onClick = onEndCall,
                shape = CircleShape,
                color = Color(0xFFE5484D),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("minimized_call_end")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.CallEnd,
                        contentDescription = stringResource(R.string.call_end_cd),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
