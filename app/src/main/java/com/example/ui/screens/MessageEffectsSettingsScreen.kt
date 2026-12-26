package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.example.effects.MessageBubbleBoundsRegistry
import com.example.effects.MessageEffectEvent
import com.example.effects.MessageEffectOverlay
import com.example.effects.MessageEffectRevealState
import com.example.effects.MessageEffectSoundEngine
import com.example.effects.MessageEffectSpeed
import com.example.effects.MessageEffectType
import com.example.effects.MessageEffectsStore
import com.example.ui.components.LiquidGlass
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.liquidGlassSurface
import com.example.ui.theme.LocalBartaColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageEffectsSettingsScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val isDark = LocalBartaColors.current.isDark
    val config by MessageEffectsStore.config.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        MessageEffectsStore.load(context)
        MessageEffectSoundEngine.init(context)
    }

    val previewBoundsRegistry = remember { MessageBubbleBoundsRegistry() }
    val previewRevealState = remember { MessageEffectRevealState() }
    var activePreviewEvent by remember { mutableStateOf<MessageEffectEvent?>(null) }
    var previewSampleEffect by remember { mutableStateOf(config.sentEffect) }
    var selectingForSent by remember { mutableStateOf(true) }

    fun triggerPreview(effect: MessageEffectType) {
        previewSampleEffect = effect
        val dur = config.resolveDurationMs(effect)
        val targetId = if (selectingForSent) "sample_sent" else "sample_received"
        previewRevealState.begin(targetId, config.reduceMotion)
        activePreviewEvent = MessageEffectEvent(
            id = System.nanoTime(),
            effect = effect,
            isSentByMe = selectingForSent,
            durationMs = dur,
            reduceMotion = config.reduceMotion,
            targetMessageId = targetId
        )
        MessageEffectSoundEngine.play(
            context = context,
            effect = effect,
            config = config,
            forcePlay = config.soundEnabled
        )
    }

    LiquidGlassBackdrop(isDark = isDark) {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = Color.Transparent,
                topBar = {
                    TopAppBar(
                        title = {
                            Text(
                                text = "Message Effects",
                                fontWeight = FontWeight.Bold
                            )
                        },
                        navigationIcon = {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.testTag("message_effects_back_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = {
                                    MessageEffectsStore.resetDefaults(context)
                                    triggerPreview(MessageEffectsStore.config.value.sentEffect)
                                },
                                modifier = Modifier.testTag("message_effects_reset_icon")
                            ) {
                                Icon(Icons.Filled.RestartAlt, contentDescription = "Reset defaults")
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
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
                            .widthIn(max = 680.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Live Sample Preview Stage
                        item(key = "live_preview_stage") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .liquidGlassSurface(
                                        shape = RoundedCornerShape(22.dp),
                                        isDark = isDark,
                                        shadowElevation = 6.dp
                                    )
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${previewSampleEffect.emoji} ${previewSampleEffect.title}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Default: Rocket Launch • ${config.speed.title} • ${config.resolveDurationMs(previewSampleEffect)}ms",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Button(
                                        onClick = { triggerPreview(previewSampleEffect) },
                                        modifier = Modifier.testTag("effects_main_preview_btn")
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Preview")
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(148.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(
                                            Brush.verticalGradient(
                                                if (isDark) listOf(Color(0xFF0E1426), Color(0xFF1A2238))
                                                else listOf(Color(0xFFECF2FF), Color(0xFFF8FAFF))
                                            )
                                        )
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                            RoundedCornerShape(18.dp)
                                        )
                                        .clickable { triggerPreview(previewSampleEffect) }
                                        .padding(14.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp),
                                            color = if (isDark) Color(0xFF253252) else Color.White,
                                            shadowElevation = 2.dp,
                                            modifier = Modifier
                                                .onGloballyPositioned { coords ->
                                                    previewBoundsRegistry.update("sample_received", coords.boundsInRoot())
                                                }
                                                .graphicsLayer {
                                                    alpha = previewRevealState.alphaFor("sample_received")
                                                    val s = previewRevealState.scaleFor("sample_received")
                                                    scaleX = s
                                                    scaleY = s
                                                }
                                        ) {
                                            Text(
                                                text = "Tap any Preview button to test effects! ✨",
                                                style = MaterialTheme.typography.bodySmall,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                            )
                                        }
                                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                                            Surface(
                                                shape = RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp),
                                                color = previewSampleEffect.primaryColor.copy(alpha = 0.92f),
                                                shadowElevation = 3.dp,
                                                modifier = Modifier
                                                    .onGloballyPositioned { coords ->
                                                        previewBoundsRegistry.update("sample_sent", coords.boundsInRoot())
                                                    }
                                                    .graphicsLayer {
                                                        alpha = previewRevealState.alphaFor("sample_sent")
                                                        val s = previewRevealState.scaleFor("sample_sent")
                                                        scaleX = s
                                                        scaleY = s
                                                    }
                                            ) {
                                                Text(
                                                    text = "${previewSampleEffect.emoji} Sample message with ${previewSampleEffect.title}!",
                                                    color = Color.White,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // General Controls Card
                        item(key = "controls_card") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .liquidGlassSurface(
                                        shape = RoundedCornerShape(20.dp),
                                        isDark = isDark,
                                        shadowElevation = 4.dp
                                    )
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Enable / Disable
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Enable Message Effects", fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "Play animated visual effects when sending or receiving messages",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = config.enabled,
                                        onCheckedChange = { checked ->
                                            MessageEffectsStore.update(context) { it.copy(enabled = checked) }
                                        },
                                        modifier = Modifier.testTag("effects_enable_switch")
                                    )
                                }

                                HorizontalDivider()

                                // Speed selector
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    Text("Animation Speed", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MessageEffectSpeed.entries.forEach { spd ->
                                        FilterChip(
                                            selected = config.speed == spd,
                                            onClick = {
                                                MessageEffectsStore.update(context) { it.copy(speed = spd) }
                                                triggerPreview(previewSampleEffect)
                                            },
                                            label = { Text(spd.title) },
                                            modifier = Modifier.testTag("effects_speed_${spd.raw}")
                                        )
                                    }
                                }

                                HorizontalDivider()

                                // Duration control (Auto or 100ms–2000ms)
                                val isAutoDuration = config.durationOverrideMs !in 100..2000
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Filled.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = if (isAutoDuration) "Duration: Auto (per effect)" else "Duration: ${config.durationOverrideMs}ms",
                                            fontWeight = FontWeight.SemiBold,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                    FilterChip(
                                        selected = isAutoDuration,
                                        onClick = {
                                            MessageEffectsStore.update(context) {
                                                it.copy(durationOverrideMs = if (isAutoDuration) 1200 else 0)
                                            }
                                        },
                                        label = { Text("Auto") }
                                    )
                                }
                                AnimatedVisibility(visible = !isAutoDuration) {
                                    Column {
                                        Slider(
                                            value = config.durationOverrideMs.coerceIn(100, 2000).toFloat(),
                                            onValueChange = { v ->
                                                MessageEffectsStore.update(context) {
                                                    it.copy(durationOverrideMs = v.roundToInt().coerceIn(100, 2000))
                                                }
                                            },
                                            valueRange = 100f..2000f,
                                            modifier = Modifier.testTag("effects_duration_slider")
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("100ms", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text("2000ms", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }

                                HorizontalDivider()

                                // Sound toggle + Volume slider
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.VolumeUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Sound Effects", fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "Volume: ${(config.soundVolume * 100).roundToInt()}%",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = config.soundEnabled,
                                        onCheckedChange = { checked ->
                                            MessageEffectsStore.update(context) { it.copy(soundEnabled = checked) }
                                        },
                                        modifier = Modifier.testTag("effects_sound_switch")
                                    )
                                }
                                AnimatedVisibility(visible = config.soundEnabled) {
                                    Slider(
                                        value = config.soundVolume,
                                        onValueChange = { v ->
                                            MessageEffectsStore.update(context) { it.copy(soundVolume = v.coerceIn(0f, 1f)) }
                                        },
                                        valueRange = 0f..1f,
                                        modifier = Modifier.testTag("effects_volume_slider")
                                    )
                                }

                                HorizontalDivider()

                                // Reduce Motion Mode
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.AccessibilityNew, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Reduce Motion Mode", fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "Replace fast particles with a calm, gentle glow fade",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = config.reduceMotion,
                                        onCheckedChange = { checked ->
                                            MessageEffectsStore.update(context) { it.copy(reduceMotion = checked) }
                                        },
                                        modifier = Modifier.testTag("effects_reduce_motion_switch")
                                    )
                                }
                            }
                        }

                        // Target Selector (Sent vs Received)
                        item(key = "target_selector") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Select Animation Effect (18 Effects)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = selectingForSent,
                                        onClick = {
                                            selectingForSent = true
                                            previewSampleEffect = config.sentEffect
                                        },
                                        label = { Text("Sent: ${config.sentEffect.emoji} ${config.sentEffect.title}") },
                                        modifier = Modifier.testTag("effects_tab_sent")
                                    )
                                    FilterChip(
                                        selected = !selectingForSent,
                                        onClick = {
                                            selectingForSent = false
                                            previewSampleEffect = config.receivedEffect
                                        },
                                        label = { Text("Received: ${config.receivedEffect.emoji} ${config.receivedEffect.title}") },
                                        modifier = Modifier.testTag("effects_tab_received")
                                    )
                                }
                            }
                        }

                        // All 18 Effects with live Preview Button beside each one
                        items(MessageEffectType.entries, key = { it.id }) { effect ->
                            val isSelected = if (selectingForSent) config.sentEffect == effect else config.receivedEffect == effect
                            Surface(
                                onClick = {
                                    MessageEffectsStore.update(context) {
                                        if (selectingForSent) it.copy(sentEffect = effect)
                                        else it.copy(receivedEffect = effect)
                                    }
                                    triggerPreview(effect)
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) {
                                    effect.primaryColor.copy(alpha = if (isDark) 0.24f else 0.14f)
                                } else {
                                    MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.65f else 0.90f)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        width = if (isSelected) 1.6.dp else 1.dp,
                                        color = if (isSelected) effect.primaryColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .testTag("effect_row_${effect.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(effect.primaryColor.copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(effect.emoji, fontSize = 20.sp)
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = effect.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (isSelected) {
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = "Selected",
                                                    tint = effect.primaryColor,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = "${effect.description} • ${effect.defaultDurationMs}ms",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    OutlinedButton(
                                        onClick = { triggerPreview(effect) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("effect_preview_${effect.id}")
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(2.dp))
                                        Text("Preview", fontSize = 12.sp)
                                    }
                                }
                            }
                        }

                        // Reset Default Settings button at bottom
                        item(key = "reset_button") {
                            OutlinedButton(
                                onClick = {
                                    MessageEffectsStore.resetDefaults(context)
                                    previewSampleEffect = MessageEffectType.ROCKET_LAUNCH
                                    triggerPreview(MessageEffectType.ROCKET_LAUNCH)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp)
                                    .testTag("effects_reset_defaults_button")
                            ) {
                                Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Reset Default Settings (Rocket Launch)")
                            }
                        }

                        item { Spacer(modifier = Modifier.height(24.dp)) }
                    }
                }
            }

            // Full-screen live Canvas animation overlay during Preview (non-blocking!)
            MessageEffectOverlay(
                event = activePreviewEvent,
                onFinished = { activePreviewEvent = null },
                resolveTargetRectInRoot = { id -> previewBoundsRegistry.get(id) },
                revealState = previewRevealState,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
