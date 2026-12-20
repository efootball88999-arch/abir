package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.auth.attemptAutoSignIn
import com.example.auth.onGoogleSignInClicked
import com.example.ui.components.LiquidGlass
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.LiquidGlassPillButton
import com.example.ui.components.PipChatLogoMark
import com.example.ui.components.iridescentGlassBrush
import com.example.ui.components.liquidGlassSurface
import com.example.ui.theme.LocalBartaColors

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val isDark = LocalBartaColors.current.isDark

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = {},
            scope = scope
        )
    }

    LiquidGlassBackdrop(isDark = isDark) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .liquidGlassSurface(
                                shape = LiquidGlass.PillShape,
                                isDark = isDark,
                                shadowElevation = 8.dp,
                                causticColor = LiquidGlass.Violet,
                                iridescentBorder = true
                            )
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                        PipChatLogoMark(size = 38.dp)
                        Text(
                            text = stringResource(R.string.brand_title_bn),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isDark) LiquidGlass.DarkInk else LiquidGlass.Graphite
                        )
                    }

                    // Iridescent Liquid Glass hero showcase card
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassSurface(
                                shape = LiquidGlass.CardShape,
                                isDark = isDark,
                                tintBrush = iridescentGlassBrush(isDark),
                                borderWidth = 1.4.dp,
                                shadowElevation = 14.dp,
                                causticColor = LiquidGlass.Violet,
                                iridescentBorder = true
                            )
                            .padding(14.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_welcome_hero),
                                contentDescription = stringResource(R.string.auth_welcome_title),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(225.dp)
                                    .clip(LiquidGlass.CardShape)
                            )

                            Text(
                                text = stringResource(R.string.auth_welcome_title),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                color = if (isDark) LiquidGlass.DarkInk else LiquidGlass.Graphite
                            )

                            Text(
                                text = stringResource(R.string.auth_welcome_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isDark) LiquidGlass.DarkMuted else Color(0xFF3E4558),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (errorMessage != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassSurface(
                                    shape = LiquidGlass.CardShape,
                                    isDark = isDark,
                                    causticColor = MaterialTheme.colorScheme.error
                                )
                                .padding(12.dp)
                        ) {
                            Text(
                                text = errorMessage.orEmpty(),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    if (isLoading) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .liquidGlassSurface(
                                    shape = LiquidGlass.PillShape,
                                    isDark = isDark,
                                    causticColor = LiquidGlass.Violet,
                                    iridescentBorder = true
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = LiquidGlass.Violet,
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = stringResource(R.string.auth_signing_in),
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDark) LiquidGlass.DarkInk else LiquidGlass.Graphite
                                )
                            }
                        }
                    } else {
                        LiquidGlassPillButton(
                            text = stringResource(R.string.auth_google_sign_in_button),
                            isPrimary = true,
                            onClick = {
                                errorMessage = null
                                isLoading = true
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        isLoading = false
                                        onAuthSuccess()
                                    },
                                    onAuthError = { msg ->
                                        isLoading = false
                                        errorMessage = msg
                                    },
                                    scope = scope,
                                    onAuthCancelled = {
                                        isLoading = false
                                    }
                                )
                            },
                            testTag = "google_sign_in_button",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = if (isDark) LiquidGlass.DarkMuted else LiquidGlass.SlateMuted,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.auth_privacy_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isDark) LiquidGlass.DarkMuted else LiquidGlass.SlateMuted,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}
