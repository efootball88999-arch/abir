package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.settings.AvatarVerticalPosition
import com.example.settings.BubbleGradientPreset
import com.example.settings.ChatAppearanceConfig
import com.example.settings.ChatColorPalette
import com.example.settings.ChatCustomizationStore
import com.example.settings.ChatWallpaperTheme
import com.example.settings.MessageBubbleStyle
import com.example.settings.MessageFontFamily
import com.example.ui.components.ChatLivePreviewCard
import com.example.ui.components.LiquidGlass
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.StyledBubbleContainer
import com.example.ui.components.liquidGlassSurface
import com.example.ui.components.parseColorSafe
import com.example.ui.components.resolveBubbleVisuals
import com.example.ui.theme.AppAppearanceStore
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalBartaColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatAppearanceScreen(
    chatId: String? = null,
    chatTitle: String = "",
    peerPhotoBase64: String = "",
    myName: String = "You",
    myColorHex: String = "#4F46E5",
    myPhotoBase64: String = "",
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val bartaColors = LocalBartaColors.current
    val appearance by AppAppearanceStore.settings.collectAsStateWithLifecycle()

    val isIndividualModeAvailable = !chatId.isNullOrBlank()
    var applyToThisChatOnly by remember(chatId) { mutableStateOf(isIndividualModeAvailable) }
    val hasChatOverride = remember(chatId) { ChatCustomizationStore.hasOverride(chatId) }

    var draft by remember(chatId) {
        mutableStateOf(
            if (isIndividualModeAvailable) {
                ChatCustomizationStore.effectiveConfig(chatId)
            } else {
                ChatCustomizationStore.globalConfig.value
            }
        )
    }

    LiquidGlassBackdrop(isDark = bartaColors.isDark) {
    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Chat Appearance & Themes",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isIndividualModeAvailable && chatTitle.isNotBlank()) {
                            Text(
                                text = if (applyToThisChatOnly) "Customizing: $chatTitle" else "Global Theme (All Chats)",
                                style = MaterialTheme.typography.labelSmall,
                                color = bartaColors.onHeaderContainer.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("appearance_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = bartaColors.headerContainer,
                    titleContentColor = bartaColors.onHeaderContainer,
                    navigationIconContentColor = bartaColors.onHeaderContainer
                )
            )
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .liquidGlassSurface(
                        shape = LiquidGlass.PillShape,
                        isDark = bartaColors.isDark,
                        shadowElevation = 10.dp,
                        iridescentBorder = true
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            draft = ChatAppearanceConfig()
                            if (isIndividualModeAvailable && applyToThisChatOnly) {
                                ChatCustomizationStore.clearChatOverride(context, chatId.orEmpty())
                            } else {
                                ChatCustomizationStore.resetGlobalToDefault(context)
                            }
                            scope.launch {
                                snackbarHostState.showSnackbar("Reset to Normal Chat Style")
                            }
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("appearance_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reset")
                    }
                    Button(
                        onClick = {
                            if (isIndividualModeAvailable && applyToThisChatOnly) {
                                ChatCustomizationStore.saveForChat(context, chatId.orEmpty(), draft)
                                scope.launch {
                                    snackbarHostState.showSnackbar("Saved theme for $chatTitle")
                                }
                            } else {
                                ChatCustomizationStore.saveGlobal(context, draft)
                                scope.launch {
                                    snackbarHostState.showSnackbar("Saved global chat theme for all chats")
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("appearance_save_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Save,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Save Changes", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
        ) {
            // Sticky Live Preview Card at the top so changes reflect instantaneously
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "LIVE PREVIEW",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (draft.useSeparateStyles) {
                                "In: ${draft.incomingBubbleStyle.displayName} • Out: ${draft.outgoingBubbleStyle.displayName}"
                            } else {
                                draft.bubbleStyle.displayName
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    ChatLivePreviewCard(
                        config = draft,
                        peerName = chatTitle.ifBlank { "Ayesha" },
                        peerPhotoBase64 = peerPhotoBase64,
                        myName = myName,
                        myColorHex = myColorHex,
                        myPhotoBase64 = myPhotoBase64
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Scope Toggle (Individual Chat vs Global Theme)
                if (isIndividualModeAvailable) {
                    item {
                        AppearanceCard(icon = Icons.Filled.AutoAwesome, title = "Theme Scope") {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                FilterChip(
                                    selected = applyToThisChatOnly,
                                    onClick = { applyToThisChatOnly = true },
                                    label = { Text("This Chat Only") },
                                    modifier = Modifier.testTag("scope_this_chat_chip")
                                )
                                FilterChip(
                                    selected = !applyToThisChatOnly,
                                    onClick = { applyToThisChatOnly = false },
                                    label = { Text("All Chats (Global)") },
                                    modifier = Modifier.testTag("scope_global_chip")
                                )
                            }
                            if (hasChatOverride && applyToThisChatOnly) {
                                TextButton(
                                    onClick = {
                                        ChatCustomizationStore.clearChatOverride(context, chatId.orEmpty())
                                        draft = ChatCustomizationStore.globalConfig.value
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Switched back to Global Theme")
                                        }
                                    }
                                ) {
                                    Text("Use Global Theme Instead")
                                }
                            }
                        }
                    }
                }

                // 1. Bubble Style Presets (10 requested styles)
                item {
                    AppearanceCard(icon = Icons.Filled.Brush, title = "Message Bubble Style") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(vertical = 4.dp)
                        ) {
                            items(MessageBubbleStyle.entries, key = { it.raw }) { style ->
                                val isSelected = !draft.useSeparateStyles && draft.bubbleStyle == style
                                BubblePresetMiniCard(
                                    style = style,
                                    gradientPreset = draft.gradientPreset,
                                    selected = isSelected,
                                    onClick = { draft = draft.applyStylePreset(style) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    draft = draft.copy(useSeparateStyles = !draft.useSeparateStyles)
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Separate Incoming & Outgoing Styles",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Pick a different bubble style for each side",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = draft.useSeparateStyles,
                                onCheckedChange = { enabled ->
                                    draft = draft.copy(useSeparateStyles = enabled)
                                }
                            )
                        }

                        AnimatedVisibility(visible = draft.useSeparateStyles) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "Incoming Bubble Style",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(MessageBubbleStyle.entries, key = { "in_${it.raw}" }) { style ->
                                        FilterChip(
                                            selected = draft.incomingBubbleStyle == style,
                                            onClick = { draft = draft.copy(incomingBubbleStyle = style) },
                                            label = { Text(style.displayName) }
                                        )
                                    }
                                }
                                Text(
                                    text = "Outgoing Bubble Style",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(MessageBubbleStyle.entries, key = { "out_${it.raw}" }) { style ->
                                        FilterChip(
                                            selected = draft.outgoingBubbleStyle == style,
                                            onClick = { draft = draft.copy(outgoingBubbleStyle = style) },
                                            label = { Text(style.displayName) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Profile Avatar Customization
                item {
                    AppearanceCard(icon = Icons.Filled.AccountCircle, title = "Profile Avatars") {
                        SwitchOptionRow(
                            title = "Show Sender Avatar (Incoming)",
                            subtitle = "Displays circular profile photo beside received messages",
                            checked = draft.showIncomingAvatar,
                            onCheckedChange = { draft = draft.copy(showIncomingAvatar = it) },
                            testTag = "toggle_incoming_avatar"
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        SwitchOptionRow(
                            title = "Show Own Avatar (Outgoing)",
                            subtitle = "Displays your profile photo beside sent messages",
                            checked = draft.showOutgoingAvatar,
                            onCheckedChange = { draft = draft.copy(showOutgoingAvatar = it) },
                            testTag = "toggle_outgoing_avatar"
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        LabeledSlider(
                            label = "Avatar Size",
                            valueLabel = "${draft.avatarSizeDp.roundToInt()} dp",
                            value = draft.avatarSizeDp,
                            valueRange = 20f..44f,
                            onValueChange = { draft = draft.copy(avatarSizeDp = it) }
                        )
                        Text(
                            text = "Avatar Position",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AvatarVerticalPosition.entries.forEach { pos ->
                                FilterChip(
                                    selected = draft.avatarPosition == pos,
                                    onClick = { draft = draft.copy(avatarPosition = pos) },
                                    label = { Text(pos.label) }
                                )
                            }
                        }
                    }
                }

                // 3. Colors, Theme Mode & Gradients
                item {
                    AppearanceCard(icon = Icons.Filled.Palette, title = "Colors & Theme Mode") {
                        Text(
                            text = "App Theme Mode",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = appearance.themeMode == mode,
                                    onClick = { AppAppearanceStore.setThemeMode(context, mode) },
                                    label = { Text(mode.labelBn) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        ColorSwatchPickerRow(
                            label = "Incoming Message Color",
                            swatches = ChatColorPalette.incomingSwatches,
                            selectedHex = draft.customIncomingColorHex,
                            onSelect = { hex -> draft = draft.copy(customIncomingColorHex = hex) }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        ColorSwatchPickerRow(
                            label = "Outgoing Message Color",
                            swatches = ChatColorPalette.outgoingSwatches,
                            selectedHex = draft.customOutgoingColorHex,
                            onSelect = { hex -> draft = draft.copy(customOutgoingColorHex = hex) }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        ColorSwatchPickerRow(
                            label = "Message Text Color",
                            swatches = ChatColorPalette.textSwatches,
                            selectedHex = draft.customTextColorHex,
                            onSelect = { hex -> draft = draft.copy(customTextColorHex = hex) }
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Gradient / Neon Accent Preset",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(BubbleGradientPreset.entries, key = { it.raw }) { preset ->
                                val selected = draft.gradientPreset == preset
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(width = 78.dp, height = 46.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Brush.linearGradient(preset.outgoingColors))
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.4f),
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                        .clickable { draft = draft.copy(gradientPreset = preset) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = preset.label,
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Typography
                item {
                    AppearanceCard(icon = Icons.Filled.FormatSize, title = "Message Typography") {
                        Text(
                            text = "Font Style",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(MessageFontFamily.entries, key = { it.raw }) { family ->
                                FilterChip(
                                    selected = draft.fontFamily == family,
                                    onClick = { draft = draft.copy(fontFamily = family) },
                                    label = { Text(family.label) }
                                )
                            }
                        }
                        LabeledSlider(
                            label = "Message Font Size",
                            valueLabel = "${draft.fontSizeSp.roundToInt()} sp",
                            value = draft.fontSizeSp,
                            valueRange = 12f..22f,
                            onValueChange = { draft = draft.copy(fontSizeSp = it) }
                        )
                    }
                }

                // 5. Bubble Geometry, Transparency, Shadow & Border
                item {
                    AppearanceCard(icon = Icons.Filled.Tune, title = "Bubble Shape & Effects") {
                        LabeledSlider(
                            label = "Corner Radius",
                            valueLabel = "${draft.cornerRadiusDp.roundToInt()} dp",
                            value = draft.cornerRadiusDp,
                            valueRange = 4f..28f,
                            onValueChange = { draft = draft.copy(cornerRadiusDp = it) }
                        )
                        LabeledSlider(
                            label = "Horizontal Padding",
                            valueLabel = "${draft.bubblePaddingH.roundToInt()} dp",
                            value = draft.bubblePaddingH,
                            valueRange = 6f..22f,
                            onValueChange = { draft = draft.copy(bubblePaddingH = it) }
                        )
                        LabeledSlider(
                            label = "Vertical Padding",
                            valueLabel = "${draft.bubblePaddingV.roundToInt()} dp",
                            value = draft.bubblePaddingV,
                            valueRange = 4f..16f,
                            onValueChange = { draft = draft.copy(bubblePaddingV = it) }
                        )
                        LabeledSlider(
                            label = "Message Spacing",
                            valueLabel = "${draft.messageSpacingDp.roundToInt()} dp",
                            value = draft.messageSpacingDp,
                            valueRange = 2f..18f,
                            onValueChange = { draft = draft.copy(messageSpacingDp = it) }
                        )
                        LabeledSlider(
                            label = "Bubble Opacity",
                            valueLabel = "${(draft.bubbleOpacity * 100).roundToInt()}%",
                            value = draft.bubbleOpacity,
                            valueRange = 0.35f..1.0f,
                            onValueChange = { draft = draft.copy(bubbleOpacity = it) }
                        )
                        LabeledSlider(
                            label = "Shadow Elevation",
                            valueLabel = "${draft.shadowElevationDp.roundToInt()} dp",
                            value = draft.shadowElevationDp,
                            valueRange = 0f..10f,
                            onValueChange = { draft = draft.copy(shadowElevationDp = it) }
                        )
                        LabeledSlider(
                            label = "Border Width",
                            valueLabel = String.format("%.1f dp", draft.borderWidthDp),
                            value = draft.borderWidthDp,
                            valueRange = 0f..3f,
                            onValueChange = { draft = draft.copy(borderWidthDp = it) }
                        )
                    }
                }

                // 6. Background Wallpaper Theme (Scenic Nature + Gradients)
                item {
                    AppearanceCard(icon = Icons.Filled.Wallpaper, title = "Chat Background Wallpaper") {
                        Text(
                            text = "Scenic Nature",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(ChatWallpaperTheme.scenicEntries, key = { it.id }) { theme ->
                                val isSelected = draft.globalWallpaperThemeId == theme.id
                                val imgRes = theme.imageRes
                                Surface(
                                    onClick = {
                                        draft = draft.copy(globalWallpaperThemeId = theme.id)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .size(width = 88.dp, height = 132.dp)
                                        .testTag("appearance_wp_${theme.id}")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Brush.verticalGradient(theme.colors))
                                    ) {
                                        if (imgRes != null) {
                                            val previewPainter = if (LocalInspectionMode.current) {
                                                painterResource(imgRes)
                                            } else {
                                                null
                                            }
                                            AsyncImage(
                                                model = imgRes,
                                                contentDescription = theme.label,
                                                placeholder = previewPainter,
                                                error = previewPainter,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(6.dp)
                                        ) {
                                            if (isSelected) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .size(22.dp)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.primary),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Check,
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                            }
                                            Surface(
                                                color = Color.Black.copy(alpha = 0.56f),
                                                shape = RoundedCornerShape(6.dp),
                                                modifier = Modifier.align(Alignment.BottomCenter)
                                            ) {
                                                Text(
                                                    text = theme.label,
                                                    color = Color.White,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Gradients & Sky",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(ChatWallpaperTheme.gradientEntries, key = { it.id }) { theme ->
                                val isSelected = if (theme == ChatWallpaperTheme.DEFAULT) {
                                    draft.globalWallpaperThemeId.isBlank() || draft.globalWallpaperThemeId == theme.id
                                } else {
                                    draft.globalWallpaperThemeId == theme.id
                                }
                                Surface(
                                    onClick = {
                                        draft = draft.copy(
                                            globalWallpaperThemeId = if (theme == ChatWallpaperTheme.DEFAULT) "" else theme.id
                                        )
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .size(width = 76.dp, height = 96.dp)
                                        .testTag("appearance_wp_${theme.id}")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Brush.verticalGradient(theme.colors))
                                            .padding(6.dp),
                                        contentAlignment = Alignment.BottomCenter
                                    ) {
                                        if (isSelected) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                        }
                                        Surface(
                                            color = Color.Black.copy(alpha = 0.48f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = theme.label,
                                                color = Color.White,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
        }
    }
    }
}

@Composable
private fun BubblePresetMiniCard(
    style: MessageBubbleStyle,
    gradientPreset: BubbleGradientPreset,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalBartaColors.current
    val primary = MaterialTheme.colorScheme.primary
    val sampleConfig = remember(style, gradientPreset) {
        ChatAppearanceConfig(gradientPreset = gradientPreset).applyStylePreset(style)
    }
    val outVisual = resolveBubbleVisuals(sampleConfig, isMine = true, colors = colors, primaryColor = primary)
    val inVisual = resolveBubbleVisuals(sampleConfig, isMine = false, colors = colors, primaryColor = primary)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .size(width = 112.dp, height = 96.dp)
            .testTag("bubble_style_card_${style.raw}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                StyledBubbleContainer(
                    visuals = inVisual,
                    modifier = Modifier.align(Alignment.Start)
                ) {
                    Text(
                        text = "Hi!",
                        color = inVisual.textColor,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                StyledBubbleContainer(
                    visuals = outVisual,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(
                        text = "Nice",
                        color = outVisual.textColor,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = style.displayName,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ColorSwatchPickerRow(
    label: String,
    swatches: List<String>,
    selectedHex: String,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium
            )
            if (selectedHex.isNotBlank()) {
                TextButton(onClick = { onSelect("") }) {
                    Text("Auto", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(swatches, key = { "$label-$it" }) { hex ->
                val color = parseColorSafe(hex)
                val selected = selectedHex.equals(hex, ignoreCase = true)
                val checkTint = if (color.luminance() > 0.55f) Color(0xFF111827) else Color.White
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            shape = CircleShape
                        )
                        .clickable { onSelect(hex) },
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = checkTint,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange
        )
    }
}

@Composable
private fun SwitchOptionRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun AppearanceCard(
    icon: ImageVector,
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = LocalBartaColors.current.isDark
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = LiquidGlass.CardShape,
                isDark = isDark,
                shadowElevation = 6.dp
            )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            content()
        }
    }
}
