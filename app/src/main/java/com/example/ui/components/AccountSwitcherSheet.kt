package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.PhonePasswordAuthHelper
import com.example.auth.SavedAccountEntry
import com.example.auth.SavedAccountsStore
import com.example.auth.onGoogleSignInClicked
import com.example.ui.theme.LocalBartaColors
import kotlinx.coroutines.launch

/**
 * Glossy Liquid Glass bottom sheet listing all saved PipVoice accounts on this device.
 * Supports switching via real Firebase Auth verification (Google account chooser or
 * inline password prompt — passwords are never stored) and launching Add Another Account.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSwitcherSheet(
    currentUserId: String,
    onDismiss: () -> Unit,
    onAddAccount: () -> Unit,
    onAccountMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalBartaColors.current.isDark
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(Unit) {
        SavedAccountsStore.init(context)
    }
    val savedAccounts by SavedAccountsStore.accounts.collectAsStateWithLifecycle()

    var pendingPasswordAccount by remember { mutableStateOf<SavedAccountEntry?>(null) }
    var isSwitchingGoogle by remember { mutableStateOf(false) }
    var sheetError by remember { mutableStateOf<String?>(null) }

    val textColor = if (isDark) LiquidGlass.DarkInk else LiquidGlass.Graphite
    val subColor = if (isDark) LiquidGlass.DarkMuted else LiquidGlass.SlateMuted
    val sheetBg = if (isDark) Color(0xFF1A1F34) else Color(0xFFF7F5FC)

    ModalBottomSheet(
        onDismissRequest = {
            if (!isSwitchingGoogle) onDismiss()
        },
        sheetState = sheetState,
        shape = com.example.ui.theme.AppPopupShape.Sheet,
        containerColor = sheetBg,
        contentColor = textColor,
        modifier = Modifier.testTag("account_switcher_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(LiquidGlass.Violet.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.SwitchAccount,
                        contentDescription = null,
                        tint = if (isDark) LiquidGlass.VioletSoft else LiquidGlass.VioletDeep
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Accounts",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = textColor
                    )
                    Text(
                        text = "Switch between your PipVoice accounts or add a new one",
                        style = MaterialTheme.typography.bodySmall,
                        color = subColor
                    )
                }
            }

            if (sheetError != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = sheetError.orEmpty(),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            if (isSwitchingGoogle) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = LiquidGlass.Aqua
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Opening Google account picker…",
                        style = MaterialTheme.typography.bodySmall,
                        color = subColor
                    )
                }
            }

            if (savedAccounts.isEmpty()) {
                Text(
                    text = "No saved accounts found yet. Add another account below.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = subColor,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(savedAccounts, key = { it.uid }) { entry ->
                        val isActive = entry.uid == currentUserId
                        SavedAccountRowCard(
                            entry = entry,
                            isActive = isActive,
                            isDark = isDark,
                            enabled = !isSwitchingGoogle,
                            onClick = {
                                if (isActive) {
                                    onDismiss()
                                } else if (entry.isGoogleAccount) {
                                    sheetError = null
                                    isSwitchingGoogle = true
                                    onGoogleSignInClicked(
                                        context = context,
                                        credentialManager = credentialManager,
                                        clearCredentialsFirst = true,
                                        onAuthSuccess = {
                                            isSwitchingGoogle = false
                                            onDismiss()
                                            onAccountMessage("Switched account successfully")
                                        },
                                        onAuthError = { msg ->
                                            isSwitchingGoogle = false
                                            sheetError = msg
                                        },
                                        onAuthCancelled = {
                                            isSwitchingGoogle = false
                                        },
                                        scope = scope
                                    )
                                } else {
                                    sheetError = null
                                    pendingPasswordAccount = entry
                                }
                            },
                            onRemove = if (!isActive) {
                                {
                                    SavedAccountsStore.removeAccount(context, entry.uid)
                                    onAccountMessage("Removed ${entry.displayName} from this device")
                                }
                            } else null
                        )
                    }
                }
            }

            HorizontalDivider(
                color = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)
            )

            LiquidGlassPillButton(
                text = "Add Another Account",
                leadingIcon = Icons.Filled.PersonAdd,
                isPrimary = true,
                enabled = !isSwitchingGoogle,
                onClick = {
                    onDismiss()
                    onAddAccount()
                },
                testTag = "add_another_account_button",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            )
        }
    }

    pendingPasswordAccount?.let { target ->
        SavedAccountPasswordDialog(
            account = target,
            onDismiss = { pendingPasswordAccount = null },
            onSwitched = {
                pendingPasswordAccount = null
                onDismiss()
                onAccountMessage("Switched to ${target.displayName}")
            }
        )
    }
}

@Composable
fun SavedAccountRowCard(
    entry: SavedAccountEntry,
    isActive: Boolean,
    isDark: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    onRemove: (() -> Unit)? = null
) {
    val textColor = if (isDark) LiquidGlass.DarkInk else LiquidGlass.Graphite
    val subColor = if (isDark) LiquidGlass.DarkMuted else LiquidGlass.SlateMuted
    val bgColor = when {
        isActive && isDark -> LiquidGlass.Aqua.copy(alpha = 0.16f)
        isActive -> LiquidGlass.Aqua.copy(alpha = 0.14f)
        isDark -> Color.White.copy(alpha = 0.06f)
        else -> Color.White.copy(alpha = 0.85f)
    }
    val borderColor = when {
        isActive -> LiquidGlass.Aqua.copy(alpha = 0.72f)
        isDark -> Color.White.copy(alpha = 0.14f)
        else -> Color(0xFFCBD5E1).copy(alpha = 0.7f)
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        modifier = Modifier
            .fillMaxWidth()
            .border(if (isActive) 1.4.dp else 1.dp, borderColor, RoundedCornerShape(16.dp))
            .testTag("saved_account_row_${entry.uid}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BartaAvatar(
                name = entry.displayName,
                colorHex = entry.avatarColorHex,
                photoBase64 = entry.photoBase64,
                isOnline = isActive,
                size = 44.dp
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = entry.displayName,
                        color = textColor,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (entry.isGoogleAccount) {
                            LiquidGlass.Violet.copy(alpha = if (isDark) 0.28f else 0.14f)
                        } else {
                            LiquidGlass.Aqua.copy(alpha = if (isDark) 0.24f else 0.16f)
                        }
                    ) {
                        Text(
                            text = entry.providerLabel(),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (entry.isGoogleAccount) {
                                if (isDark) LiquidGlass.VioletSoft else LiquidGlass.VioletDeep
                            } else {
                                if (isDark) LiquidGlass.AquaSoft else LiquidGlass.AquaDeep
                            },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = entry.subtitle(),
                    color = subColor,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isActive) {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Active account",
                        tint = LiquidGlass.AquaDeep,
                        modifier = Modifier.size(22.dp)
                    )
                }
            } else if (onRemove != null) {
                IconButton(
                    onClick = onRemove,
                    enabled = enabled,
                    modifier = Modifier.testTag("remove_saved_account_${entry.uid}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Remove saved account",
                        tint = subColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Re-verifies password directly against Firebase Auth to switch into a saved Mobile/Email account.
 * Passwords are never saved or cached locally.
 */
@Composable
fun SavedAccountPasswordDialog(
    account: SavedAccountEntry,
    onDismiss: () -> Unit,
    onSwitched: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isDark = LocalBartaColors.current.isDark

    var identifier by remember(account.uid) { mutableStateOf(account.identifier) }
    var password by remember(account.uid) { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val hideKeyboard: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    LiquidGlassDialog(
        onDismissRequest = {
            if (!isSubmitting) {
                hideKeyboard()
                onDismiss()
            }
        },
        icon = {
            BartaAvatar(
                name = account.displayName,
                colorHex = account.avatarColorHex,
                photoBase64 = account.photoBase64,
                size = 48.dp
            )
        },
        title = {
            Text(
                text = "Switch to ${account.displayName}",
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter your password to switch into this account.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = identifier,
                    onValueChange = {
                        identifier = it.take(120)
                        errorText = null
                    },
                    label = { Text("Mobile number or Email") },
                    singleLine = true,
                    enabled = !isSubmitting,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("switch_account_identifier_input")
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it.take(64)
                        errorText = null
                    },
                    label = { Text("Password") },
                    leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (showPassword) "Hide password" else "Show password"
                            )
                        }
                    },
                    singleLine = true,
                    enabled = !isSubmitting,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LiquidGlass.Aqua,
                        cursorColor = LiquidGlass.Aqua
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("switch_account_password_input")
                )
                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting && identifier.isNotBlank() && password.isNotBlank(),
                onClick = {
                    hideKeyboard()
                    isSubmitting = true
                    errorText = null
                    scope.launch {
                        val cleanId = identifier.trim()
                        val fallbackCode = if (cleanId.startsWith("+") || cleanId.contains("@")) "" else "+880"
                        PhonePasswordAuthHelper.signInWithIdentifier(
                            countryCode = fallbackCode,
                            identifier = cleanId,
                            password = password
                        ).onSuccess {
                            isSubmitting = false
                            onSwitched()
                        }.onFailure { err ->
                            isSubmitting = false
                            errorText = err.localizedMessage ?: "Incorrect password."
                        }
                    }
                },
                modifier = Modifier.testTag("switch_account_confirm_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = if (isSubmitting) "Switching…" else "Switch",
                    color = if (isDark) Color.White else MaterialTheme.colorScheme.onPrimary
                )
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isSubmitting,
                onClick = {
                    hideKeyboard()
                    onDismiss()
                },
                modifier = Modifier.testTag("switch_account_cancel_button")
            ) {
                Text("Cancel")
            }
        }
    )
}
