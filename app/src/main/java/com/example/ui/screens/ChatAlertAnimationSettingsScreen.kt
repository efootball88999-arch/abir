package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Flare
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.ChatKind
import com.example.settings.ChatAlertAnimationStore
import com.example.settings.ChatCardAlertConfig
import com.example.settings.ChatCardAnimationMode
import com.example.settings.ChatCardAnimationSpeed
import com.example.settings.ChatCardAnimationStyle
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.PipFloatingChatCard
import com.example.ui.theme.LocalBartaColors
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatAlertAnimationSettingsScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalBartaColors.current
    val isDark = colors.isDark
    val config by ChatAlertAnimationStore.config.collectAsStateWithLifecycle()

    var previewTrigger by remember { mutableIntStateOf(0) }
    var isPreviewAnimating by remember { mutableStateOf(true) }

    LaunchedEffect(config.enabled, config.mode, config.durationSeconds, config.style, previewTrigger) {
        if (!config.enabled) {
            isPreviewAnimating = false
            return@LaunchedEffect
        }
        isPreviewAnimating = true
        if (config.mode == ChatCardAnimationMode.FIXED_DURATION) {
            delay(config.durationSeconds * 1000L)
            isPreviewAnimating = false
        }
    }

    LiquidGlassBackdrop(isDark = isDark) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("chat_alert_anim_back")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = {
                        Text(
                            text = "Chat Message Animation",
                            fontWeight = FontWeight.Bold
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colors.headerContainer,
                        titleContentColor = colors.onHeaderContainer,
                        navigationIconContentColor = colors.onHeaderContainer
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
                        .widthIn(max = 680.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Live Preview Section
                    item {
                        SettingsSectionHeader("Live Preview")
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            PipFloatingChatCard(
                                title = "Football Id",
                                preview = if (isPreviewAnimating) "New message! Tap to open chat..." else "Animation finished (read)",
                                timeLabel = "Now",
                                avatarColorHex = "#4F46E5",
                                avatarPhotoBase64 = "",
                                chatKind = ChatKind.DIRECT,
                                isOnline = true,
                                isHighlighted = true,
                                isPinned = false,
                                isTyping = false,
                                isSentByMe = false,
                                unreadCount = if (isPreviewAnimating) 2 else 0,
                                isAlertAnimating = isPreviewAnimating,
                                alertConfig = config,
                                isDark = isDark,
                                onClick = { previewTrigger++ },
                                onLongClick = {},
                                testTag = "chat_alert_preview_card"
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = when {
                                        !config.enabled -> "Animation is turned off"
                                        config.mode == ChatCardAnimationMode.UNTIL_SEEN ->
                                            "Playing continuously until seen"
                                        isPreviewAnimating ->
                                            "Playing for ${config.durationSeconds}s..."
                                        else -> "Preview finished"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 4.dp)
                                )
                                OutlinedButton(
                                    onClick = { previewTrigger++ },
                                    enabled = config.enabled,
                                    modifier = Modifier.testTag("chat_alert_replay_preview")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Replay Preview")
                                }
                            }
                        }
                    }

                    // Master Switch
                    item {
                        SettingsSectionHeader("General")
                        SettingsGroupCard {
                            SettingsSwitchRow(
                                icon = Icons.Filled.Animation,
                                title = "Animate Chat Card on New Message",
                                subtitle = "Highlight the chat row on your Home list when a message arrives",
                                checked = config.enabled,
                                onCheckedChange = { checked ->
                                    ChatAlertAnimationStore.update(context) { it.copy(enabled = checked) }
                                },
                                testTag = "chat_alert_enable_switch"
                            )
                        }
                    }

                    // Duration Mode (Until Seen vs Fixed Seconds)
                    item {
                        SettingsSectionHeader("How Long Should It Animate?")
                        SettingsGroupCard {
                            ChatCardAnimationMode.entries.forEachIndexed { idx, mode ->
                                val selected = config.mode == mode
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = config.enabled) {
                                            ChatAlertAnimationStore.update(context) { it.copy(mode = mode) }
                                            previewTrigger++
                                        }
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                        .testTag("chat_alert_mode_${mode.raw}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = if (mode == ChatCardAnimationMode.UNTIL_SEEN) {
                                            Icons.Filled.Visibility
                                        } else {
                                            Icons.Filled.Timer
                                        },
                                        contentDescription = null,
                                        tint = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = mode.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                        Text(
                                            text = mode.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    RadioButton(
                                        selected = selected,
                                        enabled = config.enabled,
                                        onClick = {
                                            ChatAlertAnimationStore.update(context) { it.copy(mode = mode) }
                                            previewTrigger++
                                        }
                                    )
                                }
                                if (idx < ChatCardAnimationMode.entries.lastIndex) {
                                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                }
                            }

                            if (config.mode == ChatCardAnimationMode.FIXED_DURATION) {
                                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Animation Duration",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        ChatCardAlertConfig.DURATION_OPTIONS.forEach { sec ->
                                            FilterChip(
                                                selected = config.durationSeconds == sec,
                                                enabled = config.enabled,
                                                onClick = {
                                                    ChatAlertAnimationStore.update(context) {
                                                        it.copy(durationSeconds = sec)
                                                    }
                                                    previewTrigger++
                                                },
                                                label = { Text("${sec}s") },
                                                modifier = Modifier.testTag("chat_alert_dur_$sec")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Multiple Animation Styles
                    item {
                        SettingsSectionHeader("Animation Style (${ChatCardAnimationStyle.entries.size} Styles)")
                        SettingsGroupCard {
                            ChatCardAnimationStyle.entries.forEachIndexed { idx, style ->
                                val selected = config.style == style
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = config.enabled) {
                                            ChatAlertAnimationStore.update(context) { it.copy(style = style) }
                                            previewTrigger++
                                        }
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                        .testTag("chat_alert_style_${style.raw}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = styleIconFor(style),
                                        contentDescription = null,
                                        tint = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = style.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                        Text(
                                            text = style.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    RadioButton(
                                        selected = selected,
                                        enabled = config.enabled,
                                        onClick = {
                                            ChatAlertAnimationStore.update(context) { it.copy(style = style) }
                                            previewTrigger++
                                        }
                                    )
                                }
                                if (idx < ChatCardAnimationStyle.entries.lastIndex) {
                                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                }
                            }
                        }
                    }

                    // Animation Speed
                    item {
                        SettingsSectionHeader("Animation Speed")
                        SettingsGroupCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Filled.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text(
                                        text = "Tempo",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ChatCardAnimationSpeed.entries.forEach { spd ->
                                        FilterChip(
                                            selected = config.speed == spd,
                                            enabled = config.enabled,
                                            onClick = {
                                                ChatAlertAnimationStore.update(context) { it.copy(speed = spd) }
                                                previewTrigger++
                                            },
                                            label = { Text(spd.title) },
                                            modifier = Modifier.testTag("chat_alert_speed_${spd.raw}")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            text = "Settings save automatically. New or unread messages on your Chats list will animate using your chosen style.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

private fun styleIconFor(style: ChatCardAnimationStyle): ImageVector = when (style) {
    ChatCardAnimationStyle.GLOW_PULSE -> Icons.Filled.Flare
    ChatCardAnimationStyle.SOFT_BOUNCE -> Icons.Filled.Bolt
    ChatCardAnimationStyle.LIQUID_SHIMMER -> Icons.Filled.AutoAwesome
    ChatCardAnimationStyle.SHAKE_NUDGE -> Icons.Filled.Vibration
    ChatCardAnimationStyle.COLOR_BREATHE -> Icons.Filled.Waves
    ChatCardAnimationStyle.BORDER_WAVE -> Icons.Filled.BorderColor
    ChatCardAnimationStyle.FLOAT_LIFT -> Icons.Filled.Layers
}
