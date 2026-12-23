package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.auth.PendingRegistrationStore
import com.example.auth.PhonePasswordAuthHelper
import com.example.auth.SavedAccountEntry
import com.example.auth.SavedAccountsStore
import com.example.auth.attemptAutoSignIn
import com.example.auth.onGoogleSignInClicked
import com.example.ui.components.LiquidGlass
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.LiquidGlassPillButton
import com.example.ui.components.PipChatLogoMark
import com.example.ui.components.SavedAccountPasswordDialog
import com.example.ui.components.SavedAccountRowCard
import com.example.ui.components.iridescentGlassBrush
import com.example.ui.components.liquidGlassSurface
import com.example.ui.theme.LocalBartaColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
    isAddAccountMode: Boolean = false,
    onCancelAddAccount: () -> Unit = {}
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val isDark = LocalBartaColors.current.isDark

    LaunchedEffect(Unit) {
        SavedAccountsStore.init(context)
    }
    val savedAccounts by SavedAccountsStore.accounts.collectAsStateWithLifecycle()

    var isCreateAccountMode by rememberSaveable { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var quickSwitchAccount by remember { mutableStateOf<SavedAccountEntry?>(null) }

    val dismissKeyboard: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    BackHandler(enabled = isAddAccountMode) {
        if (!isLoading) {
            dismissKeyboard()
            onCancelAddAccount()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            dismissKeyboard()
        }
    }

    LaunchedEffect(isAddAccountMode) {
        delay(400L)
        if (!isAddAccountMode && !isCreateAccountMode) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    dismissKeyboard()
                    onAuthSuccess()
                },
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val launchGoogleAuth: () -> Unit = {
        dismissKeyboard()
        errorMessage = null
        infoMessage = null
        isLoading = true
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                dismissKeyboard()
                isLoading = false
                onAuthSuccess()
            },
            onAuthError = { msg ->
                isLoading = false
                PendingRegistrationStore.clear()
                errorMessage = msg
            },
            scope = scope,
            onAuthCancelled = {
                isLoading = false
                PendingRegistrationStore.clear()
            },
            clearCredentialsFirst = isAddAccountMode || savedAccounts.isNotEmpty()
        )
    }

    LiquidGlassBackdrop(isDark = isDark) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (isAddAccountMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (!isLoading) {
                                    dismissKeyboard()
                                    onCancelAddAccount()
                                }
                            },
                            modifier = Modifier.testTag("add_account_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = if (isDark) LiquidGlass.DarkInk else LiquidGlass.Graphite
                            )
                        }
                        Text(
                            text = "Add Another Account",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isDark) LiquidGlass.DarkInk else LiquidGlass.Graphite
                        )
                    }
                }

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
                    PipChatLogoMark(size = 36.dp)
                    Text(
                        text = stringResource(R.string.brand_title_bn),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isDark) LiquidGlass.DarkInk else LiquidGlass.Graphite
                    )
                }

                // Segmented Liquid Glass switcher: Sign In | Create Account
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassSurface(
                            shape = LiquidGlass.PillShape,
                            isDark = isDark,
                            borderWidth = 1.1.dp,
                            shadowElevation = 6.dp
                        )
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AuthModeTab(
                        label = stringResource(R.string.auth_tab_sign_in),
                        selected = !isCreateAccountMode,
                        isDark = isDark,
                        onClick = {
                            if (!isLoading) {
                                dismissKeyboard()
                                isCreateAccountMode = false
                                errorMessage = null
                                infoMessage = null
                            }
                        },
                        testTag = "auth_tab_sign_in",
                        modifier = Modifier.weight(1f)
                    )
                    AuthModeTab(
                        label = stringResource(R.string.auth_tab_create_account),
                        selected = isCreateAccountMode,
                        isDark = isDark,
                        onClick = {
                            if (!isLoading) {
                                dismissKeyboard()
                                isCreateAccountMode = true
                                errorMessage = null
                                infoMessage = null
                            }
                        },
                        testTag = "auth_tab_create_account",
                        modifier = Modifier.weight(1f)
                    )
                }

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

                if (infoMessage != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassSurface(
                                shape = LiquidGlass.CardShape,
                                isDark = isDark,
                                causticColor = LiquidGlass.Aqua
                            )
                            .padding(12.dp)
                    ) {
                        Text(
                            text = infoMessage.orEmpty(),
                            color = if (isDark) LiquidGlass.AquaSoft else LiquidGlass.AquaDeep,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                AnimatedContent(
                    targetState = isCreateAccountMode,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "auth_mode_content"
                ) { createMode ->
                    if (createMode) {
                        CreateAccountForm(
                            isDark = isDark,
                            isLoading = isLoading,
                            onCreateWithPhonePassword = { draft, password ->
                                dismissKeyboard()
                                errorMessage = null
                                infoMessage = null
                                isLoading = true
                                scope.launch {
                                    PhonePasswordAuthHelper.createAccountWithPhone(draft, password)
                                        .onSuccess {
                                            dismissKeyboard()
                                            isLoading = false
                                            onAuthSuccess()
                                        }
                                        .onFailure { err ->
                                            isLoading = false
                                            errorMessage = err.localizedMessage
                                                ?: "Failed to create account."
                                        }
                                }
                            },
                            onCreateWithGoogle = { draft ->
                                dismissKeyboard()
                                if (draft != null) PendingRegistrationStore.save(draft)
                                else PendingRegistrationStore.clear()
                                launchGoogleAuth()
                            },
                            onSwitchToSignIn = {
                                dismissKeyboard()
                                isCreateAccountMode = false
                                errorMessage = null
                                infoMessage = null
                            }
                        )
                    } else {
                        SignInContent(
                            isDark = isDark,
                            isLoading = isLoading,
                            savedAccounts = if (isAddAccountMode) emptyList() else savedAccounts,
                            onSelectSavedAccount = { entry ->
                                dismissKeyboard()
                                errorMessage = null
                                infoMessage = null
                                if (entry.isGoogleAccount) {
                                    PendingRegistrationStore.clear()
                                    launchGoogleAuth()
                                } else {
                                    quickSwitchAccount = entry
                                }
                            },
                            onRemoveSavedAccount = { entry ->
                                SavedAccountsStore.removeAccount(context, entry.uid)
                            },
                            onSignInWithPassword = { dialCode, identifier, password ->
                                dismissKeyboard()
                                errorMessage = null
                                infoMessage = null
                                isLoading = true
                                scope.launch {
                                    PhonePasswordAuthHelper.signInWithIdentifier(dialCode, identifier, password)
                                        .onSuccess {
                                            dismissKeyboard()
                                            isLoading = false
                                            onAuthSuccess()
                                        }
                                        .onFailure { err ->
                                            isLoading = false
                                            errorMessage = err.localizedMessage ?: "Sign in failed."
                                        }
                                }
                            },
                            onSendPasswordReset = { email, onDone ->
                                errorMessage = null
                                infoMessage = null
                                scope.launch {
                                    PhonePasswordAuthHelper.sendPasswordReset(email)
                                        .onSuccess {
                                            infoMessage = context.getString(R.string.auth_forgot_password_sent)
                                            onDone()
                                        }
                                        .onFailure { err ->
                                            errorMessage = err.localizedMessage
                                                ?: "Could not send reset email."
                                            onDone()
                                        }
                                }
                            },
                            onGoogleSignIn = {
                                PendingRegistrationStore.clear()
                                launchGoogleAuth()
                            },
                            onSwitchToCreateAccount = {
                                isCreateAccountMode = true
                                errorMessage = null
                                infoMessage = null
                            }
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(bottom = 8.dp)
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

    quickSwitchAccount?.let { entry ->
        SavedAccountPasswordDialog(
            account = entry,
            onDismiss = { quickSwitchAccount = null },
            onSwitched = {
                quickSwitchAccount = null
                dismissKeyboard()
                onAuthSuccess()
            }
        )
    }
}

@Composable
private fun AuthModeTab(
    label: String,
    selected: Boolean,
    isDark: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val activeBrush = Brush.linearGradient(listOf(LiquidGlass.Aqua, LiquidGlass.Violet))
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(48.dp)
            .clip(LiquidGlass.PillShape)
            .then(
                if (selected) Modifier.background(activeBrush)
                else Modifier.background(Color.Transparent)
            )
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = when {
                selected -> Color.White
                isDark -> LiquidGlass.DarkMuted
                else -> LiquidGlass.SlateMuted
            }
        )
    }
}

@Composable
private fun SignInContent(
    isDark: Boolean,
    isLoading: Boolean,
    savedAccounts: List<SavedAccountEntry> = emptyList(),
    onSelectSavedAccount: (SavedAccountEntry) -> Unit = {},
    onRemoveSavedAccount: (SavedAccountEntry) -> Unit = {},
    onSignInWithPassword: (countryCode: String, identifier: String, password: String) -> Unit,
    onSendPasswordReset: (email: String, onDone: () -> Unit) -> Unit,
    onGoogleSignIn: () -> Unit,
    onSwitchToCreateAccount: () -> Unit
) {
    var selectedDialCode by rememberSaveable { mutableStateOf(DIAL_CODES.first().code) }
    var showDialMenu by remember { mutableStateOf(false) }
    var identifier by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var validationError by rememberSaveable { mutableStateOf<String?>(null) }
    var showResetDialog by remember { mutableStateOf(false) }
    var resetEmail by rememberSaveable { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val errIdentifier = stringResource(R.string.auth_err_identifier)
    val errPassword = stringResource(R.string.auth_err_password_login)

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = LiquidGlass.Aqua,
        unfocusedBorderColor = if (isDark) Color.White.copy(alpha = 0.24f) else Color(0xFF94A3B8).copy(alpha = 0.55f),
        focusedLabelColor = if (isDark) LiquidGlass.AquaSoft else LiquidGlass.AquaDeep,
        cursorColor = LiquidGlass.Aqua
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Compact iridescent Liquid Glass hero banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassSurface(
                    shape = LiquidGlass.CardShape,
                    isDark = isDark,
                    tintBrush = iridescentGlassBrush(isDark),
                    borderWidth = 1.4.dp,
                    shadowElevation = 12.dp,
                    causticColor = LiquidGlass.Violet,
                    iridescentBorder = true
                )
                .padding(12.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_welcome_hero),
                    contentDescription = stringResource(R.string.auth_welcome_title),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(LiquidGlass.CardShape)
                )
                Text(
                    text = stringResource(R.string.auth_welcome_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = if (isDark) LiquidGlass.DarkInk else LiquidGlass.Graphite
                )
            }
        }

        if (savedAccounts.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassSurface(
                        shape = LiquidGlass.CardShape,
                        isDark = isDark,
                        borderWidth = 1.2.dp,
                        shadowElevation = 10.dp,
                        causticColor = LiquidGlass.Violet,
                        iridescentBorder = true
                    )
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Saved Accounts",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isDark) LiquidGlass.DarkInk else LiquidGlass.Graphite
                )
                savedAccounts.forEach { entry ->
                    SavedAccountRowCard(
                        entry = entry,
                        isActive = false,
                        isDark = isDark,
                        enabled = !isLoading,
                        onClick = { onSelectSavedAccount(entry) },
                        onRemove = { onRemoveSavedAccount(entry) }
                    )
                }
            }
        }

        // Mobile Number / Email + Password login form card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassSurface(
                    shape = LiquidGlass.CardShape,
                    isDark = isDark,
                    borderWidth = 1.3.dp,
                    shadowElevation = 12.dp,
                    causticColor = LiquidGlass.Aqua,
                    iridescentBorder = true
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!identifier.contains("@")) {
                    Box {
                        Surface(
                            onClick = {
                                if (!isLoading) {
                                    focusManager.clearFocus(force = true)
                                    keyboardController?.hide()
                                    showDialMenu = true
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.72f),
                            modifier = Modifier
                                .height(56.dp)
                                .border(
                                    1.dp,
                                    if (isDark) Color.White.copy(alpha = 0.24f) else Color(0xFF94A3B8).copy(alpha = 0.55f),
                                    RoundedCornerShape(14.dp)
                                )
                                .testTag("login_country_code_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = selectedDialCode,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isDark) LiquidGlass.DarkInk else LiquidGlass.Graphite
                                )
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = "Select country code",
                                    tint = if (isDark) LiquidGlass.DarkMuted else LiquidGlass.SlateMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showDialMenu,
                            onDismissRequest = { showDialMenu = false },
                            shape = com.example.ui.theme.AppPopupShape.Menu
                        ) {
                            DIAL_CODES.forEach { item ->
                                DropdownMenuItem(
                                    text = { Text(item.label) },
                                    onClick = {
                                        selectedDialCode = item.code
                                        showDialMenu = false
                                    }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = identifier,
                    onValueChange = {
                        identifier = it.take(120)
                        validationError = null
                    },
                    label = { Text(stringResource(R.string.auth_login_identifier_label)) },
                    leadingIcon = {
                        Icon(
                            imageVector = if (identifier.contains("@")) Icons.Filled.MailOutline else Icons.Filled.Phone,
                            contentDescription = null
                        )
                    },
                    singleLine = true,
                    enabled = !isLoading,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (identifier.contains("@")) KeyboardType.Email else KeyboardType.Text
                    ),
                    colors = fieldColors,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("login_identifier_input")
                )
            }

            OutlinedTextField(
                value = password,
                onValueChange = {
                    password = it.take(64)
                    validationError = null
                },
                label = { Text(stringResource(R.string.auth_password_login_label)) },
                leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = stringResource(
                                if (showPassword) R.string.auth_hide_password_cd else R.string.auth_show_password_cd
                            )
                        )
                    }
                },
                singleLine = true,
                enabled = !isLoading,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("login_password_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = {
                        focusManager.clearFocus(force = true)
                        keyboardController?.hide()
                        resetEmail = if (identifier.contains("@")) identifier.trim() else ""
                        showResetDialog = true
                    },
                    enabled = !isLoading,
                    modifier = Modifier.testTag("forgot_password_button")
                ) {
                    Text(
                        text = stringResource(R.string.auth_forgot_password),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isDark) LiquidGlass.AquaSoft else LiquidGlass.AquaDeep
                    )
                }
            }

            if (validationError != null) {
                Text(
                    text = validationError.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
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
                    text = stringResource(R.string.auth_sign_in_button),
                    isPrimary = true,
                    onClick = {
                        val trimmed = identifier.trim()
                        val error = when {
                            trimmed.isBlank() -> errIdentifier
                            password.isBlank() -> errPassword
                            else -> null
                        }
                        if (error != null) {
                            validationError = error
                        } else {
                            validationError = null
                            onSignInWithPassword(selectedDialCode, trimmed, password)
                        }
                    },
                    testTag = "login_submit_button",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        color = if (isDark) Color.White.copy(alpha = 0.2f) else Color(0xFF94A3B8).copy(alpha = 0.45f)
                    )
                    Text(
                        text = stringResource(R.string.auth_or_divider),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isDark) LiquidGlass.DarkMuted else LiquidGlass.SlateMuted
                    )
                    HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        color = if (isDark) Color.White.copy(alpha = 0.2f) else Color(0xFF94A3B8).copy(alpha = 0.45f)
                    )
                }

                LiquidGlassPillButton(
                    text = stringResource(R.string.auth_google_sign_in_button),
                    isPrimary = false,
                    onClick = onGoogleSignIn,
                    testTag = "google_sign_in_button",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                )
            }
        }

        TextButton(
            onClick = onSwitchToCreateAccount,
            enabled = !isLoading,
            modifier = Modifier.testTag("switch_to_create_account_button")
        ) {
            Text(
                text = stringResource(R.string.auth_switch_to_create),
                color = if (isDark) LiquidGlass.AquaSoft else LiquidGlass.AquaDeep,
                fontWeight = FontWeight.SemiBold
            )
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = {
                focusManager.clearFocus(force = true)
                keyboardController?.hide()
                showResetDialog = false
            },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            title = { Text(stringResource(R.string.auth_forgot_password_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.auth_forgot_password_desc),
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = resetEmail,
                        onValueChange = { resetEmail = it.trim().take(120) },
                        label = { Text(stringResource(R.string.auth_email_label)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        focusManager.clearFocus(force = true)
                        keyboardController?.hide()
                        onSendPasswordReset(resetEmail) {
                            showResetDialog = false
                        }
                    }
                ) {
                    Text(stringResource(R.string.auth_send_reset_link))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        focusManager.clearFocus(force = true)
                        keyboardController?.hide()
                        showResetDialog = false
                    }
                ) {
                    Text(stringResource(R.string.cancel_button))
                }
            }
        )
    }
}
