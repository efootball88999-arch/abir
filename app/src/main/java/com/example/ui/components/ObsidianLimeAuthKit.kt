package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.LocalBartaColors
import kotlin.math.hypot

/**
 * Adaptive Auth palette aligned 1:1 with the app's Liquid Glass Violet + Aqua theme
 * for both Light and Dark mode.
 */
object AuthThemePalette {
    @Composable
    fun isDark(): Boolean = LocalBartaColors.current.isDark

    @Composable
    fun inkPrimary(): Color = if (isDark()) LiquidGlass.DarkInk else LiquidGlass.Graphite

    @Composable
    fun inkLabel(): Color = if (isDark()) Color(0xFFE6E9F4) else Color(0xFF232736)

    @Composable
    fun inkMuted(): Color = if (isDark()) LiquidGlass.DarkMuted else LiquidGlass.SlateMuted

    @Composable
    fun fieldBackground(): Color = if (isDark()) {
        Color(0xFF1A2033).copy(alpha = 0.78f)
    } else {
        Color.White.copy(alpha = 0.80f)
    }

    @Composable
    fun fieldBorder(): Color = if (isDark()) {
        Color.White.copy(alpha = 0.16f)
    } else {
        Color(0xFFCBD5E1).copy(alpha = 0.90f)
    }

    @Composable
    fun fieldBorderFocused(): Color = MaterialTheme.colorScheme.primary

    @Composable
    fun placeholder(): Color = if (isDark()) {
        Color(0xFF7D87A3)
    } else {
        Color(0xFF7B8499)
    }

    @Composable
    fun buttonSurface(): Color = if (isDark()) {
        Color(0xFF1A2033).copy(alpha = 0.82f)
    } else {
        Color.White.copy(alpha = 0.86f)
    }

    @Composable
    fun topCircleFill(): Color = if (isDark()) {
        Color.White.copy(alpha = 0.12f)
    } else {
        Color.White.copy(alpha = 0.78f)
    }

    @Composable
    fun topCircleBorder(): Color = if (isDark()) {
        Color.White.copy(alpha = 0.24f)
    } else {
        Color.White.copy(alpha = 0.95f)
    }

    @Composable
    fun divider(): Color = if (isDark()) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color(0xFF94A3B8).copy(alpha = 0.35f)
    }

    @Composable
    fun errorBg(): Color = if (isDark()) Color(0xFF33151B) else Color(0xFFFEECEE)

    @Composable
    fun errorBorder(): Color = if (isDark()) Color(0xFF933746) else Color(0xFFF5AEB6)

    @Composable
    fun errorText(): Color = if (isDark()) Color(0xFFFF98A1) else Color(0xFFC52233)

    @Composable
    fun successBg(): Color = if (isDark()) Color(0xFF102A28) else Color(0xFFE6FAF7)

    @Composable
    fun successBorder(): Color = if (isDark()) LiquidGlass.Aqua.copy(alpha = 0.55f) else LiquidGlass.Aqua

    @Composable
    fun successText(): Color = if (isDark()) LiquidGlass.AquaSoft else LiquidGlass.AquaDeep
}

/**
 * Full-screen Liquid Glass auth backdrop matching the rest of PipVoice,
 * featuring soft Violet & Aqua atmospheric glows and a subtle upper halftone dot grid.
 */
@Composable
fun ObsidianLimeAuthBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = AuthThemePalette.isDark()
    val primary = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width
                val h = size.height
                val baseBrush = if (isDark) {
                    Brush.verticalGradient(
                        colors = listOf(
                            LiquidGlass.DarkCanvasTop,
                            LiquidGlass.DarkCanvasMid,
                            LiquidGlass.DarkCanvasBottom
                        ),
                        startY = 0f,
                        endY = h
                    )
                } else {
                    Brush.verticalGradient(
                        colors = listOf(
                            LiquidGlass.LightCanvasTop,
                            LiquidGlass.LightCanvasMid,
                            LiquidGlass.LightCanvasBottom
                        ),
                        startY = 0f,
                        endY = h
                    )
                }
                val center = Offset(w * 0.5f, h * 0.165f)
                val violetAura = Brush.radialGradient(
                    colors = listOf(
                        primary.copy(alpha = if (isDark) 0.34f else 0.22f),
                        LiquidGlass.VioletSoft.copy(alpha = if (isDark) 0.16f else 0.10f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = w * 0.72f
                )
                val aquaAura = Brush.radialGradient(
                    colors = listOf(
                        LiquidGlass.Aqua.copy(alpha = if (isDark) 0.20f else 0.18f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.86f, h * 0.26f),
                    radius = w * 0.58f
                )
                val peachAura = Brush.radialGradient(
                    colors = listOf(
                        LiquidGlass.Peach.copy(alpha = if (isDark) 0.10f else 0.20f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.16f, h * 0.82f),
                    radius = w * 0.60f
                )

                val dotSpacing = 14.dp.toPx()
                val dotDiameter = 2.3.dp.toPx()
                val maxDotY = h * 0.36f
                val maxDist = w * 0.68f
                val dotBase = if (isDark) LiquidGlass.VioletSoft else primary
                val maxAlpha = if (isDark) 0.22f else 0.14f

                // Batch dots into 5 alpha buckets so the entire halftone grid draws in 5 GPU calls
                val bucketCount = 5
                val buckets = Array(bucketCount) { ArrayList<Offset>() }
                var y = dotSpacing * 0.7f
                while (y < maxDotY) {
                    val vFade = (1f - (y / maxDotY)).coerceIn(0f, 1f)
                    var x = dotSpacing * 0.5f
                    while (x < w) {
                        val dist = hypot(x - center.x, y - center.y)
                        val hFade = (1f - (dist / maxDist)).coerceIn(0f, 1f)
                        val intensity = vFade * (0.45f + 0.55f * hFade)
                        if (intensity > 0.12f) {
                            val idx = (intensity * bucketCount).toInt().coerceIn(0, bucketCount - 1)
                            buckets[idx].add(Offset(x, y))
                        }
                        x += dotSpacing
                    }
                    y += dotSpacing
                }
                val bucketColors = Array(bucketCount) { idx ->
                    val frac = (idx + 0.5f) / bucketCount
                    dotBase.copy(alpha = maxAlpha * frac)
                }

                onDrawBehind {
                    drawRect(brush = baseBrush)
                    drawRect(brush = violetAura)
                    drawRect(brush = aquaAura)
                    drawRect(brush = peachAura)

                    for (idx in 0 until bucketCount) {
                        val pts = buckets[idx]
                        if (pts.isNotEmpty()) {
                            drawPoints(
                                points = pts,
                                pointMode = PointMode.Points,
                                color = bucketColors[idx],
                                strokeWidth = dotDiameter,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }
            },
        content = content
    )
}

/**
 * Top action bar with circular glass back button & app badge flanking
 * the real PipVoice app logo framed by glowing concentric rings.
 */
@Composable
fun AuthOrbTopHeader(
    showBackButton: Boolean,
    onBackClick: () -> Unit,
    backTestTag: String = "auth_back_button",
    modifier: Modifier = Modifier
) {
    val isDark = AuthThemePalette.isDark()
    val primary = MaterialTheme.colorScheme.primary
    val ink = AuthThemePalette.inkPrimary()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showBackButton) {
                AuthCircleIconButton(
                    onClick = onBackClick,
                    testTag = backTestTag
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = ink,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(48.dp))
            }

            // Right mini app-logo glass badge matching the circular reference balance
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .shadow(
                            elevation = 6.dp,
                            shape = CircleShape,
                            ambientColor = primary.copy(alpha = 0.25f),
                            spotColor = LiquidGlass.Aqua.copy(alpha = 0.25f)
                        )
                        .clip(CircleShape)
                        .background(AuthThemePalette.topCircleFill())
                        .border(1.dp, AuthThemePalette.topCircleBorder(), CircleShape)
                        .padding(5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_launcher_foreground_img),
                        contentDescription = stringResource(R.string.app_name),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )
                }
            }
        }

        // Centered real PipVoice app logo with glowing Liquid Glass concentric rings
        AuthAppLogoHero(
            isDark = isDark,
            primary = primary,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 18.dp)
                .size(164.dp)
        )
    }
}

@Composable
private fun AuthCircleIconButton(
    onClick: () -> Unit,
    testTag: String,
    content: @Composable () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = primary),
                onClick = onClick
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(AuthThemePalette.topCircleFill())
                .border(1.dp, AuthThemePalette.topCircleBorder(), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}

/**
 * Real PipVoice app logo centerpiece surrounded by concentric Violet/Aqua aura rings.
 */
@Composable
fun AuthAppLogoHero(
    isDark: Boolean,
    primary: Color,
    modifier: Modifier = Modifier
) {
    val logoSize = 90.dp
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val baseR = size.minDimension * 0.285f
                    val glow = Brush.radialGradient(
                        colors = listOf(
                            primary.copy(alpha = if (isDark) 0.40f else 0.26f),
                            LiquidGlass.Aqua.copy(alpha = if (isDark) 0.18f else 0.14f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = size.minDimension * 0.50f
                    )
                    val stroke1 = Stroke(width = 1.2.dp.toPx())
                    val stroke2 = Stroke(width = 1.dp.toPx())
                    val stroke3 = Stroke(width = 0.85.dp.toPx())
                    onDrawBehind {
                        drawCircle(brush = glow, radius = size.minDimension * 0.50f, center = center)
                        drawCircle(
                            color = primary.copy(alpha = if (isDark) 0.26f else 0.22f),
                            radius = baseR * 1.24f,
                            center = center,
                            style = stroke1
                        )
                        drawCircle(
                            color = LiquidGlass.Aqua.copy(alpha = if (isDark) 0.18f else 0.20f),
                            radius = baseR * 1.54f,
                            center = center,
                            style = stroke2
                        )
                        drawCircle(
                            color = primary.copy(alpha = if (isDark) 0.10f else 0.11f),
                            radius = baseR * 1.84f,
                            center = center,
                            style = stroke3
                        )
                    }
                }
        )

        // Iridescent glowing ring framing the real app icon
        Box(
            modifier = Modifier
                .size(logoSize)
                .shadow(
                    elevation = 14.dp,
                    shape = RoundedCornerShape(24.dp),
                    ambientColor = primary.copy(alpha = 0.42f),
                    spotColor = LiquidGlass.Aqua.copy(alpha = 0.40f)
                )
                .clip(RoundedCornerShape(24.dp))
                .background(Color.White.copy(alpha = if (isDark) 0.12f else 0.80f))
                .border(
                    width = 2.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White,
                            LiquidGlass.VioletSoft,
                            LiquidGlass.AquaSoft
                        )
                    ),
                    shape = RoundedCornerShape(24.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_launcher_foreground_img),
                contentDescription = stringResource(R.string.app_name),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(24.dp))
            )
        }
    }
}

@Composable
fun ObsidianAuthFieldLabel(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        color = AuthThemePalette.inkLabel(),
        fontSize = 13.5.sp,
        fontWeight = FontWeight.Medium,
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 7.dp)
    )
}

@Composable
fun ObsidianAuthTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isPassword: Boolean = false,
    showPassword: Boolean = false,
    onTogglePassword: (() -> Unit)? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    leadingContent: (@Composable () -> Unit)? = null,
    testTag: String? = null
) {
    var isFocused by remember { mutableStateOf(false) }
    val borderColor = if (isFocused) AuthThemePalette.fieldBorderFocused() else AuthThemePalette.fieldBorder()
    val borderWidth = if (isFocused) 1.4.dp else 1.dp
    val ink = AuthThemePalette.inkPrimary()
    val muted = AuthThemePalette.inkMuted()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(AuthThemePalette.fieldBackground())
            .border(borderWidth, borderColor, RoundedCornerShape(12.dp))
            .padding(start = if (leadingContent != null) 4.dp else 15.dp, end = if (isPassword) 4.dp else 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingContent != null) {
            leadingContent()
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = if (leadingContent != null) 6.dp else 0.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = AuthThemePalette.placeholder(),
                    fontSize = 14.5.sp,
                    maxLines = 1
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = true,
                textStyle = TextStyle(
                    color = ink,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Normal
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                visualTransformation = if (isPassword && !showPassword) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { isFocused = it.isFocused }
                    .let { base -> if (testTag != null) base.testTag(testTag) else base }
            )
        }
        if (isPassword && onTogglePassword != null) {
            IconButton(
                onClick = onTogglePassword,
                enabled = enabled
            ) {
                Icon(
                    imageVector = if (showPassword) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                    contentDescription = if (showPassword) "Hide password" else "Show password",
                    tint = muted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun ObsidianCheckboxRow(
    checked: Boolean,
    label: String,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(19.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(if (checked) primary else Color.Transparent)
                .border(
                    width = 1.3.dp,
                    color = if (checked) primary else AuthThemePalette.inkMuted().copy(alpha = 0.8f),
                    shape = RoundedCornerShape(5.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Text(
            text = label,
            color = AuthThemePalette.inkLabel(),
            fontSize = 13.sp,
            fontWeight = FontWeight.Normal
        )
    }
}

/**
 * Primary pill button matching the app's signature glossy Violet -> Aqua gradient.
 */
@Composable
fun AcidLimePrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    enabled: Boolean = true,
    showMagicIcon: Boolean = true,
    testTag: String? = null
) {
    val primary = MaterialTheme.colorScheme.primary
    val brush = Brush.horizontalGradient(
        colors = listOf(
            LiquidGlass.VioletDeep,
            primary,
            LiquidGlass.VioletSoft
        )
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .shadow(
                elevation = if (enabled) 10.dp else 0.dp,
                shape = RoundedCornerShape(27.dp),
                ambientColor = primary.copy(alpha = 0.36f),
                spotColor = LiquidGlass.Aqua.copy(alpha = 0.28f)
            )
            .clip(RoundedCornerShape(27.dp))
            .background(if (enabled || isLoading) brush else SolidColor(primary.copy(alpha = 0.45f)))
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = 0.32f),
                shape = RoundedCornerShape(27.dp)
            )
            .clickable(
                enabled = enabled && !isLoading,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = Color.White.copy(alpha = 0.28f)),
                onClick = onClick
            )
            .let { base -> if (testTag != null) base.testTag(testTag) else base },
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(19.dp),
                    color = Color.White,
                    strokeWidth = 2.2.dp
                )
                Text(
                    text = "Please wait...",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (showMagicIcon) {
                    Icon(
                        imageVector = Icons.Rounded.AutoFixHigh,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = text,
                    color = Color.White,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun ObsidianOrDivider(
    text: String = "Or continue with",
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HorizontalDivider(modifier = Modifier.weight(1f), color = AuthThemePalette.divider())
        Text(
            text = text,
            color = AuthThemePalette.inkMuted(),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Normal
        )
        HorizontalDivider(modifier = Modifier.weight(1f), color = AuthThemePalette.divider())
    }
}

@Composable
fun ObsidianGoogleButton(
    text: String = "Continue with Google",
    onClick: () -> Unit,
    enabled: Boolean = true,
    testTag: String = "google_sign_in_button",
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(26.dp),
        color = AuthThemePalette.buttonSurface(),
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .border(1.dp, AuthThemePalette.fieldBorder(), RoundedCornerShape(26.dp))
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            GoogleColorGLogo(modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = text,
                color = AuthThemePalette.inkPrimary(),
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun GoogleColorGLogo(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.21f
        val pad = stroke / 2f
        val arcSize = Size(w - stroke, h - stroke)
        val tl = Offset(pad, pad)

        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -35f,
            sweepAngle = 82f,
            useCenter = false,
            topLeft = tl,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 45f,
            sweepAngle = 92f,
            useCenter = false,
            topLeft = tl,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 135f,
            sweepAngle = 92f,
            useCenter = false,
            topLeft = tl,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        drawArc(
            color = Color(0xFFEA4335),
            startAngle = 225f,
            sweepAngle = 98f,
            useCenter = false,
            topLeft = tl,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        drawRect(
            color = Color(0xFF4285F4),
            topLeft = Offset(w * 0.49f, h * 0.405f),
            size = Size(w * 0.48f, stroke)
        )
    }
}

@Composable
fun ObsidianAuthBanner(
    message: String,
    isError: Boolean,
    modifier: Modifier = Modifier
) {
    val bg = if (isError) AuthThemePalette.errorBg() else AuthThemePalette.successBg()
    val border = if (isError) AuthThemePalette.errorBorder() else AuthThemePalette.successBorder()
    val fg = if (isError) AuthThemePalette.errorText() else AuthThemePalette.successText()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 11.dp)
    ) {
        Text(
            text = message,
            color = fg,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun ObsidianAuthFooterLink(
    prefixText: String,
    actionText: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val muted = AuthThemePalette.inkMuted()
    val accent = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = muted)) {
                    append(prefixText)
                    append(" ")
                }
                withStyle(SpanStyle(color = accent, fontWeight = FontWeight.Bold)) {
                    append(actionText)
                }
            },
            fontSize = 13.5.sp,
            textAlign = TextAlign.Center
        )
    }
}
