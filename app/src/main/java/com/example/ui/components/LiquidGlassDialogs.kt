package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.AppPopupShape
import com.example.ui.theme.LocalBartaColors

/**
 * Glossy frosted Liquid Glass dialog matching PipVoice's studio-lit aesthetic
 * across both Light and Dark themes.
 */
@Composable
fun LiquidGlassDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null
) {
    val isDark = LocalBartaColors.current.isDark
    val fillBrush = if (isDark) {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFF282E4A).copy(alpha = 0.94f),
                Color(0xFF1A1F34).copy(alpha = 0.96f),
                Color(0xFF1E2B3E).copy(alpha = 0.95f)
            ),
            start = Offset(0f, 0f),
            end = Offset(700f, 900f)
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.95f),
                Color(0xFFF3EEFD).copy(alpha = 0.92f),
                Color(0xFFE7F7F8).copy(alpha = 0.93f)
            ),
            start = Offset(0f, 0f),
            end = Offset(700f, 900f)
        )
    }

    val rimBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isDark) 0.56f else 0.98f),
            LiquidGlass.Peach.copy(alpha = if (isDark) 0.34f else 0.72f),
            LiquidGlass.VioletSoft.copy(alpha = if (isDark) 0.42f else 0.72f),
            LiquidGlass.AquaSoft.copy(alpha = if (isDark) 0.46f else 0.86f)
        ),
        start = Offset(0f, 0f),
        end = Offset(700f, 700f)
    )

    val contentColor = if (isDark) LiquidGlass.DarkInk else LiquidGlass.Graphite
    val mutedColor = if (isDark) LiquidGlass.DarkMuted else LiquidGlass.SlateMuted

    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .shadow(
                    elevation = 24.dp,
                    shape = AppPopupShape.Dialog,
                    ambientColor = LiquidGlass.Violet.copy(alpha = if (isDark) 0.42f else 0.25f),
                    spotColor = LiquidGlass.Aqua.copy(alpha = if (isDark) 0.36f else 0.22f)
                )
                .clip(AppPopupShape.Dialog)
                .background(fillBrush, AppPopupShape.Dialog)
                .border(1.5.dp, rimBrush, AppPopupShape.Dialog)
                .drawWithContent {
                    drawContent()
                    // Glossy specular top highlight sheen
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDark) 0.22f else 0.65f),
                                Color.Transparent
                            ),
                            startY = 0f,
                            endY = 64f
                        ),
                        topLeft = Offset(10f, 2f),
                        size = Size((size.width - 20f).coerceAtLeast(0f), 42f),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                    )
                }
                .padding(horizontal = 22.dp, vertical = 20.dp)
        ) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (icon != null) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                LiquidGlass.Violet.copy(alpha = if (isDark) 0.28f else 0.14f),
                                                LiquidGlass.Aqua.copy(alpha = if (isDark) 0.24f else 0.16f)
                                            )
                                        )
                                    )
                                    .border(
                                        1.dp,
                                        Color.White.copy(alpha = if (isDark) 0.32f else 0.85f),
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                icon()
                            }
                        }
                    }

                    if (title != null) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = if (icon != null) Alignment.Center else Alignment.CenterStart
                        ) {
                            title()
                        }
                    }

                    if (text != null) {
                        CompositionLocalProvider(LocalContentColor provides mutedColor) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 420.dp)
                            ) {
                                text()
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (dismissButton != null) {
                            dismissButton()
                            Spacer(modifier = Modifier.size(8.dp))
                        }
                        confirmButton()
                    }
                }
            }
        }
    }
}

/**
 * Glossy Liquid Glass card surface helper for inline blocks inside dialogs.
 */
@Composable
fun LiquidGlassInsetBox(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = LocalBartaColors.current.isDark
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(LiquidGlass.SmallShape)
            .background(
                if (isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.62f)
            )
            .border(
                1.dp,
                Color.White.copy(alpha = if (isDark) 0.18f else 0.85f),
                LiquidGlass.SmallShape
            )
            .padding(12.dp),
        content = content
    )
}

@Composable
fun <T> LiquidGlassOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val isDark = LocalBartaColors.current.isDark
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(LiquidGlass.SmallShape)
            .background(
                if (selected) {
                    Brush.horizontalGradient(
                        listOf(
                            LiquidGlass.Violet.copy(alpha = if (isDark) 0.30f else 0.16f),
                            LiquidGlass.Aqua.copy(alpha = if (isDark) 0.22f else 0.14f)
                        )
                    )
                } else {
                    Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                }
            )
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) LiquidGlass.VioletSoft.copy(alpha = 0.65f) else Color.Transparent,
                shape = LiquidGlass.SmallShape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(start = 6.dp)
        )
    }
}
