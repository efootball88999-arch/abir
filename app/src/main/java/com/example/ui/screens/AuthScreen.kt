package com.example.ui.screens

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.auth.PendingRegistrationStore
import com.example.auth.PhonePasswordAuthHelper
import com.example.auth.SavedAccountEntry
import com.example.auth.SavedAccountsStore
import com.example.auth.attemptAutoSignIn
import com.example.auth.onGoogleSignInClicked
import com.example.ui.components.AcidLimePrimaryButton
import com.example.ui.components.AuthOrbTopHeader
import com.example.ui.components.AuthThemePalette
import com.example.ui.components.ObsidianAuthBanner
import com.example.ui.components.ObsidianAuthFieldLabel
import com.example.ui.components.ObsidianAuthFooterLink
import com.example.ui.components.ObsidianAuthTextField
import com.example.ui.components.ObsidianCheckboxRow
import com.example.ui.components.ObsidianGoogleButton
import com.example.ui.components.ObsidianLimeAuthBackdrop
import com.example.ui.components.ObsidianOrDivider
import com.example.ui.components.SavedAccountPasswordDialog
import com.example.ui.components.SavedAccountRowCard
import com.example.ui.theme.AppPopupShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class AuthPage {
    LOGIN,
    REGISTER,
    FORGOT_PASSWORD
}

private const val AUTH_PREFS = "pipvoice_auth_ui_prefs"
private const val KEY_REMEMBER_ME = "remember_me"
private const val KEY_REMEMBERED_ID = "remembered_identifier"
private const val KEY_REMEMBERED_DIAL_CODE = "remembered_dial_code"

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

    val savedAccounts by SavedAccountsStore.accounts.collectAsStateWithLifecycle()

    var currentPageName by rememberSaveable { mutableStateOf(AuthPage.LOGIN.name) }
    val currentPage = AuthPage.valueOf(currentPageName)
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var quickSwitchAccount by remember { mutableStateOf<SavedAccountEntry?>(null) }

    var rememberMe by remember { mutableStateOf(true) }
    var loginIdentifier by rememberSaveable { mutableStateOf("") }
    var loginDialCode by rememberSaveable { mutableStateOf(DIAL_CODES.first().code) }
    var forgotEmail by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val (savedRemember, savedId, savedDial) = withContext(Dispatchers.IO) {
            SavedAccountsStore.init(context)
            val prefs = context.applicationContext.getSharedPreferences(AUTH_PREFS, Context.MODE_PRIVATE)
            val rem = prefs.getBoolean(KEY_REMEMBER_ME, true)
            val id = if (rem) prefs.getString(KEY_REMEMBERED_ID, "").orEmpty() else ""
            val dial = if (rem) prefs.getString(KEY_REMEMBERED_DIAL_CODE, "").orEmpty() else ""
            Triple(rem, id, dial)
        }
        rememberMe = savedRemember
        if (loginIdentifier.isEmpty() && savedId.isNotEmpty()) {
            loginIdentifier = savedId
        }
        if (savedDial.isNotEmpty() && DIAL_CODES.any { it.code == savedDial }) {
            loginDialCode = savedDial
        }
    }

    val dismissKeyboard: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    val switchPage: (AuthPage) -> Unit = { target ->
        if (!isLoading) {
            dismissKeyboard()
            errorMessage = null
            infoMessage = null
            if (target == AuthPage.FORGOT_PASSWORD && loginIdentifier.contains("@")) {
                forgotEmail = loginIdentifier.trim()
            }
            currentPageName = target.name
        }
    }

    BackHandler(enabled = currentPage != AuthPage.LOGIN || isAddAccountMode) {
        if (isLoading) return@BackHandler
        when {
            currentPage != AuthPage.LOGIN -> switchPage(AuthPage.LOGIN)
            isAddAccountMode -> {
                dismissKeyboard()
                onCancelAddAccount()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { dismissKeyboard() }
    }

    LaunchedEffect(isAddAccountMode) {
        delay(750L)
        if (!isAddAccountMode && currentPage == AuthPage.LOGIN) {
            attemptAutoSignIn(
                context = context,
                credentialManager = CredentialManager.create(context),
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
            credentialManager = CredentialManager.create(context),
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

    ObsidianLimeAuthBackdrop {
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
                    .widthIn(max = 460.dp)
                    .padding(horizontal = 22.dp)
            ) {
                AnimatedContent(
                    targetState = currentPage,
                    transitionSpec = {
                        val forward = targetState.ordinal >= initialState.ordinal
                        val slideIn = slideInHorizontally(tween(220)) { w -> if (forward) w / 6 else -w / 6 }
                        val slideOut = slideOutHorizontally(tween(180)) { w -> if (forward) -w / 8 else w / 8 }
                        (slideIn + fadeIn(tween(200))) togetherWith (slideOut + fadeOut(tween(140)))
                    },
                    label = "obsidian_auth_page",
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    when (page) {
                        AuthPage.LOGIN -> LoginAuthPage(
                            showBackButton = isAddAccountMode,
                            identifier = loginIdentifier,
                            onIdentifierChange = { loginIdentifier = it.take(120) },
                            selectedDialCode = loginDialCode,
                            onDialCodeChange = { loginDialCode = it },
                            rememberMe = rememberMe,
                            onRememberMeChange = { checked ->
                                rememberMe = checked
                                scope.launch(Dispatchers.IO) {
                                    val editor = context.applicationContext
                                        .getSharedPreferences(AUTH_PREFS, Context.MODE_PRIVATE)
                                        .edit()
                                        .putBoolean(KEY_REMEMBER_ME, checked)
                                    if (!checked) {
                                        editor.remove(KEY_REMEMBERED_ID)
                                        editor.remove(KEY_REMEMBERED_DIAL_CODE)
                                    }
                                    editor.apply()
                                }
                            },
                            isLoading = isLoading,
                            errorMessage = errorMessage,
                            infoMessage = infoMessage,
                            savedAccounts = if (isAddAccountMode) emptyList() else savedAccounts,
                            onBack = {
                                dismissKeyboard()
                                onCancelAddAccount()
                            },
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
                            onSubmitSignIn = { id, password ->
                                dismissKeyboard()
                                errorMessage = null
                                infoMessage = null
                                isLoading = true
                                scope.launch {
                                    PhonePasswordAuthHelper.signInWithIdentifier(loginDialCode, id, password)
                                        .onSuccess {
                                            if (rememberMe) {
                                                val savedId = id.trim()
                                                scope.launch(Dispatchers.IO) {
                                                    context.applicationContext
                                                        .getSharedPreferences(AUTH_PREFS, Context.MODE_PRIVATE)
                                                        .edit()
                                                        .putBoolean(KEY_REMEMBER_ME, true)
                                                        .putString(KEY_REMEMBERED_ID, savedId)
                                                        .putString(KEY_REMEMBERED_DIAL_CODE, loginDialCode)
                                                        .apply()
                                                }
                                            }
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
                            onForgotPassword = { switchPage(AuthPage.FORGOT_PASSWORD) },
                            onGoogleSignIn = {
                                PendingRegistrationStore.clear()
                                launchGoogleAuth()
                            },
                            onGoToRegister = { switchPage(AuthPage.REGISTER) }
                        )

                        AuthPage.REGISTER -> RegisterAuthPage(
                            isLoading = isLoading,
                            errorMessage = errorMessage,
                            infoMessage = infoMessage,
                            onBack = { switchPage(AuthPage.LOGIN) },
                            onSubmitRegister = { dialCode, fullName, id, password ->
                                dismissKeyboard()
                                errorMessage = null
                                infoMessage = null
                                isLoading = true
                                scope.launch {
                                    PhonePasswordAuthHelper.createAccountWithIdentifier(
                                        countryCode = dialCode,
                                        fullName = fullName,
                                        identifier = id,
                                        password = password
                                    ).onSuccess {
                                        if (rememberMe) {
                                            val savedId = id.trim()
                                            scope.launch(Dispatchers.IO) {
                                                context.applicationContext
                                                    .getSharedPreferences(AUTH_PREFS, Context.MODE_PRIVATE)
                                                    .edit()
                                                    .putString(KEY_REMEMBERED_ID, savedId)
                                                    .putString(KEY_REMEMBERED_DIAL_CODE, dialCode)
                                                    .apply()
                                            }
                                        }
                                        dismissKeyboard()
                                        isLoading = false
                                        onAuthSuccess()
                                    }.onFailure { err ->
                                        isLoading = false
                                        errorMessage = err.localizedMessage ?: "Failed to create account."
                                    }
                                }
                            },
                            onGoogleSignIn = {
                                PendingRegistrationStore.clear()
                                launchGoogleAuth()
                            },
                            onGoToSignIn = { switchPage(AuthPage.LOGIN) }
                        )

                        AuthPage.FORGOT_PASSWORD -> ForgotPasswordAuthPage(
                            email = forgotEmail,
                            onEmailChange = { forgotEmail = it.trim().take(120) },
                            isLoading = isLoading,
                            errorMessage = errorMessage,
                            infoMessage = infoMessage,
                            onBack = { switchPage(AuthPage.LOGIN) },
                            onSendResetLink = { targetEmail ->
                                dismissKeyboard()
                                errorMessage = null
                                infoMessage = null
                                isLoading = true
                                scope.launch {
                                    PhonePasswordAuthHelper.sendPasswordReset(targetEmail)
                                        .onSuccess {
                                            isLoading = false
                                            infoMessage = context.getString(R.string.auth_forgot_password_sent)
                                        }
                                        .onFailure { err ->
                                            isLoading = false
                                            errorMessage = err.localizedMessage ?: "Could not send reset email."
                                        }
                                }
                            },
                            onGoToSignIn = { switchPage(AuthPage.LOGIN) }
                        )
                    }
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
private fun LoginAuthPage(
    showBackButton: Boolean,
    identifier: String,
    onIdentifierChange: (String) -> Unit,
    selectedDialCode: String,
    onDialCodeChange: (String) -> Unit,
    rememberMe: Boolean,
    onRememberMeChange: (Boolean) -> Unit,
    isLoading: Boolean,
    errorMessage: String?,
    infoMessage: String?,
    savedAccounts: List<SavedAccountEntry>,
    onBack: () -> Unit,
    onSelectSavedAccount: (SavedAccountEntry) -> Unit,
    onRemoveSavedAccount: (SavedAccountEntry) -> Unit,
    onSubmitSignIn: (String, String) -> Unit,
    onForgotPassword: () -> Unit,
    onGoogleSignIn: () -> Unit,
    onGoToRegister: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var validationError by rememberSaveable { mutableStateOf<String?>(null) }
    val showDialPicker = remember(identifier) {
        identifier.isNotBlank() && !identifier.contains("@") && identifier.first().let { it.isDigit() || it == '+' }
    }

    val errIdentifier = stringResource(R.string.auth_err_identifier)
    val errPassword = stringResource(R.string.auth_err_password_login)
    val isDark = AuthThemePalette.isDark()

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AuthOrbTopHeader(
                showBackButton = showBackButton,
                onBackClick = onBack,
                backTestTag = "add_account_back_button"
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = "Welcome Back!",
                color = AuthThemePalette.inkPrimary(),
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Sign in to access PipVoice chats, HD calls &\nlive AI translation made for you.",
                color = AuthThemePalette.inkMuted(),
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(26.dp))

            if (errorMessage != null) {
                ObsidianAuthBanner(message = errorMessage, isError = true)
                Spacer(modifier = Modifier.height(14.dp))
            }
            if (infoMessage != null) {
                ObsidianAuthBanner(message = infoMessage, isError = false)
                Spacer(modifier = Modifier.height(14.dp))
            }

            ObsidianAuthFieldLabel(text = "Email or Mobile*")
            ObsidianAuthTextField(
                value = identifier,
                onValueChange = {
                    onIdentifierChange(it)
                    validationError = null
                },
                placeholder = "example@gmail.com",
                enabled = !isLoading,
                keyboardType = if (showDialPicker) KeyboardType.Phone else KeyboardType.Email,
                leadingContent = if (showDialPicker) {
                    {
                        CompactDialCodePicker(
                            selectedDialCode = selectedDialCode,
                            enabled = !isLoading,
                            onSelect = onDialCodeChange,
                            testTag = "login_country_code_button"
                        )
                    }
                } else null,
                testTag = "login_identifier_input"
            )

            Spacer(modifier = Modifier.height(16.dp))

            ObsidianAuthFieldLabel(text = "Password*")
            ObsidianAuthTextField(
                value = password,
                onValueChange = {
                    password = it.take(64)
                    validationError = null
                },
                placeholder = "Enter your password",
                enabled = !isLoading,
                isPassword = true,
                showPassword = showPassword,
                onTogglePassword = { showPassword = !showPassword },
                keyboardType = KeyboardType.Password,
                testTag = "login_password_input"
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ObsidianCheckboxRow(
                    checked = rememberMe,
                    label = "Remember me",
                    onCheckedChange = onRememberMeChange
                )
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !isLoading, onClick = onForgotPassword)
                        .padding(horizontal = 6.dp, vertical = 8.dp)
                        .testTag("forgot_password_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Forgot Password?",
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (validationError != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = validationError.orEmpty(),
                    color = AuthThemePalette.errorText(),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            AcidLimePrimaryButton(
                text = "Sign in",
                isLoading = isLoading,
                enabled = !isLoading,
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
                        onSubmitSignIn(trimmed, password)
                    }
                },
                testTag = "login_submit_button"
            )

            Spacer(modifier = Modifier.height(22.dp))

            ObsidianOrDivider(text = "Or continue with")

            Spacer(modifier = Modifier.height(18.dp))

            ObsidianGoogleButton(
                text = "Continue with Google",
                enabled = !isLoading,
                onClick = onGoogleSignIn,
                testTag = "google_sign_in_button"
            )

            if (savedAccounts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(22.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(AuthThemePalette.fieldBackground())
                        .border(1.dp, AuthThemePalette.fieldBorder(), RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Saved Accounts",
                        color = AuthThemePalette.inkLabel(),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 4.dp)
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

            Spacer(modifier = Modifier.height(14.dp))
        }

        ObsidianAuthFooterLink(
            prefixText = "Don't have an account?",
            actionText = "Sign up",
            enabled = !isLoading,
            onClick = onGoToRegister,
            testTag = "switch_to_create_account_button",
            modifier = Modifier.padding(bottom = 10.dp)
        )
    }
}

@Composable
private fun RegisterAuthPage(
    isLoading: Boolean,
    errorMessage: String?,
    infoMessage: String?,
    onBack: () -> Unit,
    onSubmitRegister: (dialCode: String, fullName: String, identifier: String, password: String) -> Unit,
    onGoogleSignIn: () -> Unit,
    onGoToSignIn: () -> Unit
) {
    var fullName by rememberSaveable { mutableStateOf("") }
    var identifier by rememberSaveable { mutableStateOf("") }
    var selectedDialCode by rememberSaveable { mutableStateOf(DIAL_CODES.first().code) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var validationError by rememberSaveable { mutableStateOf<String?>(null) }

    val showDialPicker = remember(identifier) {
        identifier.isNotBlank() && !identifier.contains("@") && identifier.first().let { it.isDigit() || it == '+' }
    }
    val errName = stringResource(R.string.auth_err_name)
    val errIdentifier = stringResource(R.string.auth_err_identifier)
    val errPassword = stringResource(R.string.auth_err_password)

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AuthOrbTopHeader(
                showBackButton = true,
                onBackClick = onBack,
                backTestTag = "register_back_button"
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = "Create Your Account",
                color = AuthThemePalette.inkPrimary(),
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Create your account to enjoy private chats,\ncrystal HD calls & instant translation.",
                color = AuthThemePalette.inkMuted(),
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(26.dp))

            if (errorMessage != null) {
                ObsidianAuthBanner(message = errorMessage, isError = true)
                Spacer(modifier = Modifier.height(14.dp))
            }
            if (infoMessage != null) {
                ObsidianAuthBanner(message = infoMessage, isError = false)
                Spacer(modifier = Modifier.height(14.dp))
            }

            ObsidianAuthFieldLabel(text = "Full Name*")
            ObsidianAuthTextField(
                value = fullName,
                onValueChange = {
                    fullName = it.take(60)
                    validationError = null
                },
                placeholder = "Alex Smith",
                enabled = !isLoading,
                keyboardType = KeyboardType.Text,
                testTag = "register_full_name_input"
            )

            Spacer(modifier = Modifier.height(16.dp))

            ObsidianAuthFieldLabel(text = "Email address*")
            ObsidianAuthTextField(
                value = identifier,
                onValueChange = {
                    identifier = it.take(120)
                    validationError = null
                },
                placeholder = "example@gmail.com",
                enabled = !isLoading,
                keyboardType = if (showDialPicker) KeyboardType.Phone else KeyboardType.Email,
                leadingContent = if (showDialPicker) {
                    {
                        CompactDialCodePicker(
                            selectedDialCode = selectedDialCode,
                            enabled = !isLoading,
                            onSelect = { selectedDialCode = it },
                            testTag = "register_country_code_button"
                        )
                    }
                } else null,
                testTag = "register_identifier_input"
            )

            Spacer(modifier = Modifier.height(16.dp))

            ObsidianAuthFieldLabel(text = "Password*")
            ObsidianAuthTextField(
                value = password,
                onValueChange = {
                    password = it.take(64)
                    validationError = null
                },
                placeholder = "Minimum 6 characters",
                enabled = !isLoading,
                isPassword = true,
                showPassword = showPassword,
                onTogglePassword = { showPassword = !showPassword },
                keyboardType = KeyboardType.Password,
                testTag = "register_password_input"
            )

            if (validationError != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = validationError.orEmpty(),
                    color = AuthThemePalette.errorText(),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            AcidLimePrimaryButton(
                text = "Register",
                isLoading = isLoading,
                enabled = !isLoading,
                onClick = {
                    val cleanName = fullName.trim()
                    val cleanId = identifier.trim()
                    val error = when {
                        cleanName.isBlank() -> errName
                        cleanId.isBlank() -> errIdentifier
                        password.length < 6 -> errPassword
                        else -> null
                    }
                    if (error != null) {
                        validationError = error
                    } else {
                        validationError = null
                        onSubmitRegister(selectedDialCode, cleanName, cleanId, password)
                    }
                },
                testTag = "register_submit_button"
            )

            Spacer(modifier = Modifier.height(22.dp))

            ObsidianOrDivider(text = "Or continue with")

            Spacer(modifier = Modifier.height(18.dp))

            ObsidianGoogleButton(
                text = "Continue with Google",
                enabled = !isLoading,
                onClick = onGoogleSignIn,
                testTag = "register_google_button"
            )

            Spacer(modifier = Modifier.height(14.dp))
        }

        ObsidianAuthFooterLink(
            prefixText = "Already have an account?",
            actionText = "Sign In",
            enabled = !isLoading,
            onClick = onGoToSignIn,
            testTag = "switch_to_sign_in_button",
            modifier = Modifier.padding(bottom = 10.dp)
        )
    }
}

@Composable
private fun ForgotPasswordAuthPage(
    email: String,
    onEmailChange: (String) -> Unit,
    isLoading: Boolean,
    errorMessage: String?,
    infoMessage: String?,
    onBack: () -> Unit,
    onSendResetLink: (String) -> Unit,
    onGoToSignIn: () -> Unit
) {
    var validationError by rememberSaveable { mutableStateOf<String?>(null) }
    val errEmail = stringResource(R.string.auth_err_email)

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AuthOrbTopHeader(
                showBackButton = true,
                onBackClick = onBack,
                backTestTag = "forgot_back_button"
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Forgot Password?",
                color = AuthThemePalette.inkPrimary(),
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Enter your email and we'll send a\npassword reset link instantly.",
                color = AuthThemePalette.inkMuted(),
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(30.dp))

            if (errorMessage != null) {
                ObsidianAuthBanner(message = errorMessage, isError = true)
                Spacer(modifier = Modifier.height(14.dp))
            }
            if (infoMessage != null) {
                ObsidianAuthBanner(message = infoMessage, isError = false)
                Spacer(modifier = Modifier.height(14.dp))
            }

            ObsidianAuthFieldLabel(text = "Email address*")
            ObsidianAuthTextField(
                value = email,
                onValueChange = {
                    onEmailChange(it)
                    validationError = null
                },
                placeholder = "example@gmail.com",
                enabled = !isLoading,
                keyboardType = KeyboardType.Email,
                testTag = "forgot_email_input"
            )

            if (validationError != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = validationError.orEmpty(),
                    color = AuthThemePalette.errorText(),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            AcidLimePrimaryButton(
                text = "Send Link",
                isLoading = isLoading,
                enabled = !isLoading,
                onClick = {
                    val clean = email.trim()
                    if (clean.isBlank() || !android.util.Patterns.EMAIL_ADDRESS.matcher(clean).matches()) {
                        validationError = errEmail
                    } else {
                        validationError = null
                        onSendResetLink(clean)
                    }
                },
                testTag = "forgot_submit_button"
            )
        }

        ObsidianAuthFooterLink(
            prefixText = "Already have an account?",
            actionText = "Sign In",
            enabled = !isLoading,
            onClick = onGoToSignIn,
            testTag = "forgot_back_to_sign_in_button",
            modifier = Modifier.padding(bottom = 10.dp)
        )
    }
}

@Composable
private fun CompactDialCodePicker(
    selectedDialCode: String,
    enabled: Boolean,
    onSelect: (String) -> Unit,
    testTag: String
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .height(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = enabled) { expanded = true }
                .padding(horizontal = 8.dp)
                .testTag(testTag),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = selectedDialCode,
                color = AuthThemePalette.inkPrimary(),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium
            )
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = "Select country code",
                tint = AuthThemePalette.inkMuted(),
                modifier = Modifier.size(16.dp)
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = AppPopupShape.Menu
        ) {
            DIAL_CODES.forEach { item ->
                DropdownMenuItem(
                    text = { Text(item.label) },
                    onClick = {
                        onSelect(item.code)
                        expanded = false
                    }
                )
            }
        }
    }
}
