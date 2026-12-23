package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.ReactionAnimSize
import com.example.model.ReactionSettings
import com.example.model.SupportedReactions
import com.example.reactions.ReactionSoundEngine
import com.example.settings.ReactionSettingsStore
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.ReactionBurstEvent
import com.example.ui.components.ReactionPreviewStage
import com.example.ui.theme.LocalBartaColors
import com.google.firebase.firestore.FirebaseFirestore

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReactionSettingsScreen(
    firestore: FirebaseFirestore,
    currentUserId: String,
    onBack: () -> Unit,
    onOpenChatAlertAnimation: () -> Unit = {}
) {
    val context = LocalContext.current
    val colors = LocalBartaColors.current
    val settings by ReactionSettingsStore.settings.collectAsStateWithLifecycle()
    var previewEvent by remember { mutableStateOf<ReactionBurstEvent?>(null) }

    fun updateSettings(transform: (ReactionSettings) -> ReactionSettings) {
        ReactionSettingsStore.update(context, firestore, currentUserId, transform)
    }

    fun triggerPreview(emoji: String) {
        previewEvent = ReactionBurstEvent(emoji = emoji)
        ReactionSoundEngine.playReactionSound(emoji, settings, forcePreview = true, context = context)
    }

    LiquidGlassBackdrop(isDark = colors.isDark) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("reaction_settings_back")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = { Text("Reaction & Animation Settings", fontWeight = FontWeight.Bold) },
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
                        .widthIn(max = 640.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Live Preview Section
                    item {
                        SettingsSectionHeader("Live Preview")
                        ReactionPreviewStage(
                            event = previewEvent,
                            settings = settings,
                            onFinished = { previewEvent = null }
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            SupportedReactions.PRIMARY.forEach { emoji ->
                                Surface(
                                    onClick = { triggerPreview(emoji) },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .size(50.dp)
                                        .testTag("preview_emoji_${SupportedReactions.keyFor(emoji)}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(text = emoji, fontSize = 24.sp)
                                    }
                                }
                            }
                        }
                    }

                    // Master Controls
                    item {
                        SettingsSectionHeader("General Controls")
                        SettingsGroupCard {
                            SettingsSwitchRow(
                                icon = Icons.Filled.AutoAwesome,
                                title = "Reaction Animations",
                                subtitle = "Show animated effects when reacting to messages",
                                checked = settings.animationsEnabled,
                                onCheckedChange = { checked ->
                                    updateSettings { it.copy(animationsEnabled = checked) }
                                },
                                testTag = "reaction_anim_master_switch"
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            SettingsSwitchRow(
                                icon = Icons.Filled.VolumeUp,
                                title = "Reaction Sound Effects",
                                subtitle = "Play distinct audio cues synced with emoji animations",
                                checked = settings.soundEnabled,
                                onCheckedChange = { checked ->
                                    updateSettings { it.copy(soundEnabled = checked) }
                                },
                                testTag = "reaction_sound_master_switch"
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Sound Volume", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                    Text(
                                        text = "${(settings.soundVolume * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Slider(
                                    value = settings.soundVolume,
                                    onValueChange = { vol ->
                                        ReactionSettingsStore.update(context) {
                                            it.copy(soundVolume = vol.coerceIn(0f, 1f))
                                        }
                                    },
                                    onValueChangeFinished = {
                                        updateSettings { it }
                                    },
                                    enabled = settings.soundEnabled,
                                    modifier = Modifier.testTag("reaction_volume_slider")
                                )
                            }
                        }
                    }

                    // Duration & Size
                    item {
                        SettingsSectionHeader("Duration & Size")
                        SettingsGroupCard {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text("Animation Duration", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ReactionSettings.DURATION_OPTIONS.forEach { sec ->
                                        val label = if (sec == 0.5f) "0.5s" else "${sec.toInt()}s"
                                        FilterChip(
                                            selected = settings.durationSeconds == sec,
                                            onClick = { updateSettings { it.copy(durationSeconds = sec) } },
                                            label = { Text(label) },
                                            modifier = Modifier.testTag("duration_chip_$label")
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Animation Size", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ReactionAnimSize.entries.forEach { size ->
                                        FilterChip(
                                            selected = settings.size == size,
                                            onClick = { updateSettings { it.copy(size = size) } },
                                            label = { Text(size.label) },
                                            modifier = Modifier.testTag("anim_size_${size.raw}")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Per-Emoji Toggles
                    item {
                        SettingsSectionHeader("Individual Emoji Animations")
                        SettingsGroupCard {
                            SupportedReactions.PRIMARY.forEachIndexed { idx, emoji ->
                                val key = SupportedReactions.keyFor(emoji)
                                val isOn = settings.enabledEmojis[key] ?: true
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(text = emoji, fontSize = 24.sp)
                                        Column {
                                            Text(
                                                text = SupportedReactions.labelFor(emoji),
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = if (isOn) "Animation & sound enabled" else "Disabled",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = isOn,
                                        enabled = settings.animationsEnabled || settings.soundEnabled,
                                        onCheckedChange = { checked ->
                                            updateSettings { s ->
                                                val updated = s.enabledEmojis.toMutableMap().apply { put(key, checked) }
                                                s.copy(enabledEmojis = updated)
                                            }
                                        },
                                        modifier = Modifier.testTag("emoji_toggle_$key")
                                    )
                                }
                                if (idx < SupportedReactions.PRIMARY.lastIndex) {
                                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                }
                            }
                        }
                    }

                    item {
                        SettingsSectionHeader("Home Chat List Animation")
                        SettingsGroupCard {
                            SettingsActionRow(
                                icon = Icons.Filled.AutoAwesome,
                                title = "Chat Card Message Animation",
                                subtitle = "Choose animation style, speed, fixed seconds or until seen",
                                onClick = onOpenChatAlertAnimation,
                                testTag = "reaction_open_chat_alert_anim_row"
                            )
                        }
                    }

                    item {
                        Text(
                            text = "All changes save automatically and sync to your PipVoice account.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
            }
        }
    }
}
