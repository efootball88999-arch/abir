package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.settings.ChatTransitionConfig
import com.example.settings.ChatTransitionSpeed
import com.example.settings.ChatTransitionStore
import com.example.settings.ChatTransitionStyle
import com.example.ui.components.LiquidGlass
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.liquidGlassSurface
import com.example.ui.theme.LocalBartaColors
import kotlinx.coroutines.delay

fun chatEnterTransition(config: ChatTransitionConfig): EnterTransition {
    val dur = config.speed.durationMs
    return when (config.style) {
        ChatTransitionStyle.SLIDE_GLIDE ->
            slideInHorizontally(
                animationSpec = tween(dur, easing = FastOutSlowInEasing),
                initialOffsetX = { it / 2 }
            ) + fadeIn(animationSpec = tween((dur * 0.8f).toInt()))
        ChatTransitionStyle.ZOOM_REVEAL ->
            scaleIn(
                animationSpec = tween(dur, easing = FastOutSlowInEasing),
                initialScale = 0.84f
            ) + fadeIn(animationSpec = tween((dur * 0.75f).toInt()))
        ChatTransitionStyle.BOTTOM_RISE ->
            slideInVertically(
                animationSpec = tween(dur, easing = FastOutSlowInEasing),
                initialOffsetY = { it / 3 }
            ) + fadeIn(animationSpec = tween((dur * 0.75f).toInt()))
        ChatTransitionStyle.LIQUID_FADE ->
            fadeIn(animationSpec = tween(dur, easing = FastOutSlowInEasing)) +
                scaleIn(
                    animationSpec = tween(dur, easing = FastOutSlowInEasing),
                    initialScale = 0.94f
                )
        ChatTransitionStyle.SPRING_POP ->
            scaleIn(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                initialScale = 0.82f
            ) + fadeIn(animationSpec = tween((dur * 0.65f).toInt()))
        ChatTransitionStyle.DEPTH_PUSH ->
            slideInHorizontally(
                animationSpec = tween(dur, easing = FastOutSlowInEasing),
                initialOffsetX = { it }
            ) + scaleIn(
                animationSpec = tween(dur, easing = FastOutSlowInEasing),
                initialScale = 0.92f
            ) + fadeIn(animationSpec = tween((dur * 0.7f).toInt()))
        ChatTransitionStyle.CURVED_GLIDE ->
            slideInHorizontally(
                animationSpec = tween(dur, easing = FastOutSlowInEasing),
                initialOffsetX = { it / 3 }
            ) + slideInVertically(
                animationSpec = tween(dur, easing = FastOutSlowInEasing),
                initialOffsetY = { it / 6 }
            ) + fadeIn(animationSpec = tween((dur * 0.75f).toInt()))
        ChatTransitionStyle.INSTANT -> EnterTransition.None
    }
}

fun chatExitTransition(config: ChatTransitionConfig): ExitTransition {
    val dur = config.speed.durationMs
    return when (config.style) {
        ChatTransitionStyle.SLIDE_GLIDE ->
            slideOutHorizontally(
                animationSpec = tween(dur, easing = FastOutSlowInEasing),
                targetOffsetX = { -it / 5 }
            ) + fadeOut(animationSpec = tween((dur * 0.7f).toInt()))
        ChatTransitionStyle.ZOOM_REVEAL ->
            scaleOut(
                animationSpec = tween(dur, easing = FastOutSlowInEasing),
                targetScale = 1.06f
            ) + fadeOut(animationSpec = tween((dur * 0.65f).toInt()))
        ChatTransitionStyle.BOTTOM_RISE ->
            scaleOut(
                animationSpec = tween(dur, easing = FastOutSlowInEasing),
                targetScale = 0.96f
            ) + fadeOut(animationSpec = tween((dur * 0.65f).toInt()))
        ChatTransitionStyle.LIQUID_FADE ->
            fadeOut(animationSpec = tween(dur, easing = FastOutSlowInEasing))
        ChatTransitionStyle.SPRING_POP ->
            scaleOut(
                animationSpec = tween((dur * 0.8f).toInt(), easing = FastOutSlowInEasing),
                targetScale = 0.94f
            ) + fadeOut(animationSpec = tween((dur * 0.65f).toInt()))
        ChatTransitionStyle.DEPTH_PUSH ->
            scaleOut(
                animationSpec = tween(dur, easing = FastOutSlowInEasing),
                targetScale = 0.88f
            ) + fadeOut(animationSpec = tween((dur * 0.75f).toInt()))
        ChatTransitionStyle.CURVED_GLIDE ->
            slideOutHorizontally(
                animationSpec = tween(dur, easing = FastOutSlowInEasing),
                targetOffsetX = { -it / 6 }
            ) + fadeOut(animationSpec = tween((dur * 0.7f).toInt()))
        ChatTransitionStyle.INSTANT -> ExitTransition.None
    }
}

fun chatPopEnterTransition(config: ChatTransitionConfig): EnterTransition {
    val dur = config.speed.durationMs
    return when (config.style) {
        ChatTransitionStyle.SLIDE_GLIDE ->
            slideInHorizontally(
                animationSpec = tween(dur, easing = FastOutSlowInEasing),
                initialOffsetX = { -it / 5 }
            ) + fadeIn(animationSpec = tween((dur * 0.8f).toInt()))
        ChatTransitionStyle.ZOOM_REVEAL ->
            scaleIn(
                animationSpec = tween(dur, easing = FastOutSlowInEasing),
                initialScale = 1.05f
            ) + fadeIn(animationSpec = tween((dur * 0.75f).toInt()))
        ChatTransitionStyle.BOTTOM_RISE ->
            scaleIn(
                animationSpec = tween(dur, easing = FastOutSlowInEasing),
                initialScale = 0.96f
            ) + fadeIn(animationSpec = tween((dur * 0.75f).toInt()))
        ChatTransitionStyle.LIQUID_FADE ->
            fadeIn(animationSpec = tween(dur, easing = FastOutSlowInEasing))
        ChatTransitionStyle.SPRING_POP ->
            scaleIn(
                animationSpec = tween(dur, easing = FastOutSlowInEasing),
                initialScale = 0.95f
            ) + fadeIn(animationSpec = tween((dur * 0.75f).toInt()))
        ChatTransitionStyle.DEPTH_PUSH ->
            scaleIn(
                animationSpec = tween(dur, easing = FastOutSlowInEasing),
                initialScale = 0.88f
            ) + fadeIn(animationSpec = tween((dur * 0.8f).toInt()))
        ChatTransitionStyle.CURVED_GLIDE ->
            slideInHorizontally(
                animationSpec = tween(dur, easing = FastOutSlowInEasing),
                initialOffsetX = { -it / 6 }
            ) + fadeIn(animationSpec = tween((dur * 0.75f).toInt()))
        ChatTransitionStyle.INSTANT -> EnterTransition.None
    }
}

fun chatPopExitTransition(config: ChatTransitionConfig): ExitTransition {
    val dur = config.speed.durationMs
    return when (config.style) {
        ChatTransitionStyle.SLIDE_GLIDE ->
            slideOutHorizontally(
                animationSpec = tween(dur, easing = FastOutSlowInEasing),
                targetOffsetX = { it / 2 }
            ) + fadeOut(animationSpec = tween((dur * 0.75f).toInt()))
        ChatTransitionStyle.ZOOM_REVEAL ->
            scaleOut(
                animationSpec = tween(dur, easing = FastOutSlowInEasing),
                targetScale = 0.84f
            ) + fadeOut(animationSpec = tween((dur * 0.7f).toInt()))
        ChatTransitionStyle.BOTTOM_RISE ->
            slideOutVertically(
                animationSpec = tween(dur, easing = FastOutSlowInEasing),
                targetOffsetY = { it / 3 }
            ) + fadeOut(animationSpec = tween((dur * 0.75f).toInt()))
        ChatTransitionStyle.LIQUID_FADE ->
            fadeOut(animationSpec = tween(dur, easing = FastOutSlowInEasing)) +
                scaleOut(
                    animationSpec = tween(dur, easing = FastOutSlowInEasing),
                    targetScale = 0.94f
                )
        ChatTransitionStyle.SPRING_POP ->
            scaleOut(
                animationSpec = tween((dur * 0.85f).toInt(), easing = FastOutSlowInEasing),
                targetScale = 0.82f
            ) + fadeOut(animationSpec = tween((dur * 0.65f).toInt()))
        ChatTransitionStyle.DEPTH_PUSH ->
            slideOutHorizontally(
                animationSpec = tween(dur, easing = FastOutSlowInEasing),
                targetOffsetX = { it }
            ) + scaleOut(
                animationSpec = tween(dur, easing = FastOutSlowInEasing),
                targetScale = 0.92f
            ) + fadeOut(animationSpec = tween((dur * 0.75f).toInt()))
        ChatTransitionStyle.CURVED_GLIDE ->
            slideOutHorizontally(
                animationSpec = tween(dur, easing = FastOutSlowInEasing),
                targetOffsetX = { it / 3 }
            ) + slideOutVertically(
                animationSpec = tween(dur, easing = FastOutSlowInEasing),
                targetOffsetY = { it / 6 }
            ) + fadeOut(animationSpec = tween((dur * 0.75f).toInt()))
        ChatTransitionStyle.INSTANT -> ExitTransition.None
    }
}

private fun iconForTransition(style: ChatTransitionStyle): ImageVector = when (style) {
    ChatTransitionStyle.SLIDE_GLIDE -> Icons.Filled.SwapHoriz
    ChatTransitionStyle.ZOOM_REVEAL -> Icons.Filled.ZoomIn
    ChatTransitionStyle.BOTTOM_RISE -> Icons.Filled.ArrowUpward
    ChatTransitionStyle.LIQUID_FADE -> Icons.Filled.AutoAwesome
    ChatTransitionStyle.SPRING_POP -> Icons.Filled.Animation
    ChatTransitionStyle.DEPTH_PUSH -> Icons.Filled.Layers
    ChatTransitionStyle.CURVED_GLIDE -> Icons.Filled.OpenWith
    ChatTransitionStyle.INSTANT -> Icons.Filled.Bolt
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatTransitionSettingsScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val bartaColors = LocalBartaColors.current
    val isDark = bartaColors.isDark
    val config by ChatTransitionStore.config.collectAsStateWithLifecycle()

    var showingPreviewChat by remember { mutableStateOf(false) }
    var replayTrigger by remember { mutableIntStateOf(0) }

    // Automatically run an open -> hold -> close preview whenever selection or Replay button changes
    LaunchedEffect(replayTrigger, config.style, config.speed) {
        if (replayTrigger == 0) return@LaunchedEffect
        showingPreviewChat = false
        delay(90L)
        showingPreviewChat = true
        delay((config.speed.durationMs + 1150L).coerceAtLeast(900L))
        showingPreviewChat = false
    }

    LiquidGlassBackdrop(isDark = isDark) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "Chat Open Transitions",
                            fontWeight = FontWeight.Bold
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("transitions_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent
                    )
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 640.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Live Interactive Preview Card
                    item(key = "preview_card") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassSurface(
                                    shape = RoundedCornerShape(22.dp),
                                    isDark = isDark,
                                    shadowElevation = 6.dp
                                )
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "Live Preview",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${config.style.title} • ${config.speed.title} (${config.speed.durationMs}ms)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(
                                    onClick = { replayTrigger += 1 },
                                    modifier = Modifier.testTag("transition_preview_button")
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Preview")
                                }
                            }

                            // Interactive mini phone stage
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(190.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(
                                        if (isDark) Color(0xFF0E1424) else Color(0xFFEEF3FF)
                                    )
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                        RoundedCornerShape(18.dp)
                                    )
                                    .clickable { showingPreviewChat = !showingPreviewChat }
                                    .testTag("transition_preview_stage")
                            ) {
                                AnimatedContent(
                                    targetState = showingPreviewChat,
                                    transitionSpec = {
                                        if (targetState) {
                                            ContentTransform(
                                                targetContentEnter = chatEnterTransition(config),
                                                initialContentExit = chatExitTransition(config)
                                            )
                                        } else {
                                            ContentTransform(
                                                targetContentEnter = chatPopEnterTransition(config),
                                                initialContentExit = chatPopExitTransition(config)
                                            )
                                        }
                                    },
                                    label = "chat_transition_live_preview"
                                ) { inChat ->
                                    if (!inChat) {
                                        PreviewChatListMock(isDark = isDark)
                                    } else {
                                        PreviewChatRoomMock(
                                            isDark = isDark,
                                            styleTitle = config.style.title
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "Tap the preview box or press Preview to see how chats open and close.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Speed Selector
                    item(key = "speed_selector") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassSurface(
                                    shape = RoundedCornerShape(18.dp),
                                    isDark = isDark,
                                    shadowElevation = 4.dp
                                )
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Transition Speed",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                ChatTransitionSpeed.entries.forEach { spd ->
                                    FilterChip(
                                        selected = config.speed == spd,
                                        onClick = {
                                            ChatTransitionStore.update(context) { it.copy(speed = spd) }
                                            replayTrigger += 1
                                        },
                                        label = { Text("${spd.title} (${spd.durationMs}ms)") },
                                        modifier = Modifier.testTag("transition_speed_${spd.raw}")
                                    )
                                }
                            }
                        }
                    }

                    item(key = "styles_header") {
                        Text(
                            text = "Transition Styles",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }

                    // Styles list
                    items(ChatTransitionStyle.entries, key = { it.raw }) { style ->
                        val selected = config.style == style
                        Surface(
                            onClick = {
                                ChatTransitionStore.update(context) { it.copy(style = style) }
                                replayTrigger += 1
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.5f else 0.72f)
                            } else {
                                MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.65f else 0.88f)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = if (selected) 1.6.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .testTag("transition_style_${style.raw}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = iconForTransition(style),
                                        contentDescription = null,
                                        tint = if (selected) Color.White else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = style.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = style.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = if (selected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                    contentDescription = if (selected) "Selected" else "Not selected",
                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }

                    item { Spacer(modifier = Modifier.height(24.dp)) }
                }
            }
        }
    }
}

@Composable
private fun PreviewChatListMock(isDark: Boolean) {
    val cardBg = if (isDark) Color(0xFF1A2238) else Color.White
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Chats",
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
        listOf(
            Triple("Meghla", "Tap to preview opening…", Color(0xFF6366F1)),
            Triple("Design Team", "Smooth transition ready ✨", Color(0xFF06B6D4))
        ).forEachIndexed { idx, (name, msg, tint) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(cardBg)
                    .border(
                        width = if (idx == 0) 1.dp else 0.dp,
                        color = if (idx == 0) LiquidGlass.Violet.copy(alpha = 0.45f) else Color.Transparent,
                        shape = RoundedCornerShape(14.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(tint),
                    contentAlignment = Alignment.Center
                ) {
                    Text(name.first().toString(), color = Color.White, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                    Text(msg, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                Text("Now", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PreviewChatRoomMock(isDark: Boolean, styleTitle: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    if (isDark) listOf(Color(0xFF151C32), Color(0xFF0F1629))
                    else listOf(Color(0xFFE7EEFF), Color(0xFFF4F7FF))
                )
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (isDark) Color(0xFF1F2A47) else Color.White)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(LiquidGlass.Violet),
                contentAlignment = Alignment.Center
            ) {
                Text("M", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text("Meghla", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface)
                Text(styleTitle, fontSize = 10.sp, color = LiquidGlass.Violet)
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp, 14.dp, 14.dp, 4.dp),
                color = if (isDark) Color(0xFF253252) else Color.White
            ) {
                Text(
                    text = "Hi! How smooth is this transition? ✨",
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                Surface(
                    shape = RoundedCornerShape(14.dp, 14.dp, 4.dp, 14.dp),
                    color = LiquidGlass.Violet
                ) {
                    Text(
                        text = "Super silky smooth! 😍",
                        fontSize = 12.sp,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}
