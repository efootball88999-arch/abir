package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.model.PrivacyVisibility
import com.example.model.ReactionAnimSize
import com.example.model.ReactionSettings
import com.example.settings.AppFontSize
import com.example.settings.AppLanguage
import com.example.settings.AppSettingsStore
import com.example.settings.DeviceSessionManager
import com.example.settings.PrivacySecurityStore
import com.example.settings.ReactionSettingsStore
import com.example.ui.components.LiquidGlassDialog
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.example.data.AccountAuthProviderKind
import org.json.JSONObject

@Composable
fun BackupRestoreDialog(
    firestore: FirebaseFirestore,
    currentUserId: String,
    userEmail: String,
    onResultMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Unable to read backup file")
                val obj = JSONObject(text)
                obj.optJSONObject("reactionSettings")?.let { rx ->
                    ReactionSettingsStore.update(context, firestore, currentUserId) { cur ->
                        val emojiMap = cur.enabledEmojis.toMutableMap()
                        rx.optJSONObject("enabledEmojis")?.let { eo ->
                            eo.keys().forEach { k -> emojiMap[k] = eo.optBoolean(k, true) }
                        }
                        ReactionSettings(
                            animationsEnabled = rx.optBoolean("animationsEnabled", cur.animationsEnabled),
                            soundEnabled = rx.optBoolean("soundEnabled", cur.soundEnabled),
                            durationSeconds = rx.optDouble("durationSeconds", cur.durationSeconds.toDouble()).toFloat().coerceIn(0.5f, 10f),
                            size = ReactionAnimSize.fromRaw(rx.optString("size", cur.size.raw)),
                            soundVolume = rx.optDouble("soundVolume", cur.soundVolume.toDouble()).toFloat().coerceIn(0f, 1f),
                            enabledEmojis = emojiMap
                        )
                    }
                }
                obj.optJSONObject("privacy")?.let { pv ->
                    PrivacySecurityStore.update(context) { cur ->
                        cur.copy(
                            lastSeenPrivacy = PrivacyVisibility.fromRaw(pv.optString("lastSeenPrivacy", cur.lastSeenPrivacy.raw)),
                            onlinePrivacy = PrivacyVisibility.fromRaw(pv.optString("onlinePrivacy", cur.onlinePrivacy.raw)),
                            photoPrivacy = PrivacyVisibility.fromRaw(pv.optString("photoPrivacy", cur.photoPrivacy.raw)),
                            bioPrivacy = PrivacyVisibility.fromRaw(pv.optString("bioPrivacy", cur.bioPrivacy.raw)),
                            messagePermission = PrivacyVisibility.fromRaw(pv.optString("messagePermission", cur.messagePermission.raw)),
                            screenshotProtectionEnabled = pv.optBoolean("screenshotProtectionEnabled", cur.screenshotProtectionEnabled),
                            customNotificationSound = pv.optString("customNotificationSound", cur.customNotificationSound)
                        )
                    }
                }
                obj.optJSONObject("appSettings")?.let { ap ->
                    AppSettingsStore.update(context) { cur ->
                        cur.copy(
                            language = AppLanguage.fromCode(ap.optString("language", cur.language.code)),
                            fontSize = AppFontSize.fromRaw(ap.optString("fontSize", cur.fontSize.raw)),
                            enterToSend = ap.optBoolean("enterToSend", cur.enterToSend),
                            autoDownloadMedia = ap.optBoolean("autoDownloadMedia", cur.autoDownloadMedia)
                        )
                    }
                }
            }.onSuccess {
                onResultMessage("Backup restored successfully!")
                onDismiss()
            }.onFailure { err ->
                onResultMessage("Restore failed: ${err.localizedMessage ?: "Invalid backup JSON"}")
            }
        }
    }

    LiquidGlassDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.CloudUpload, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Account Backup & Restore", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Export your PipVoice preferences, privacy rules, and reaction animation settings as a JSON backup, or restore from a previous backup file.",
                    style = MaterialTheme.typography.bodySmall
                )
                Button(
                    onClick = {
                        val backupJson = JSONObject().apply {
                            put("app", "PipVoice")
                            put("version", BuildConfig.VERSION_NAME)
                            put("exportedAtMs", System.currentTimeMillis())
                            put("accountEmail", userEmail)
                            put("reactionSettings", JSONObject(ReactionSettingsStore.toJson(ReactionSettingsStore.settings.value)))
                            put("privacy", JSONObject(PrivacySecurityStore.toJson(PrivacySecurityStore.config.value)))
                            val app = AppSettingsStore.settings.value
                            put("appSettings", JSONObject().apply {
                                put("language", app.language.code)
                                put("fontSize", app.fontSize.raw)
                                put("enterToSend", app.enterToSend)
                                put("autoDownloadMedia", app.autoDownloadMedia)
                            })
                        }.toString(2)
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/json"
                            putExtra(Intent.EXTRA_SUBJECT, "PipVoice Backup")
                            putExtra(Intent.EXTRA_TEXT, backupJson)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(shareIntent, "Export PipVoice Backup"))
                            onResultMessage("Backup ready to save or share!")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.CloudUpload, contentDescription = null)
                    Text("  Export Settings Backup (JSON)")
                }
                OutlinedButton(
                    onClick = {
                        restoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.CloudDownload, contentDescription = null)
                    Text("  Restore From Backup File")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun HelpSupportDialog(onCopied: () -> Unit, onDismiss: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val diag = "PipVoice ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • ${DeviceSessionManager.getDeviceDisplayName()} • ${DeviceSessionManager.getOsVersionLabel()}"
    LiquidGlassDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.SupportAgent, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Help & Support", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Frequently Asked Questions", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text("• How do I react with sound? Tap or long-press any message and pick Like, Love, Haha, Wow, Sad, or Angry. Customize sounds under Reaction & Animation Settings.", style = MaterialTheme.typography.bodySmall)
                Text("• How do I open Profile & Chat Info? Tap the user's avatar or name at the top of any chat.", style = MaterialTheme.typography.bodySmall)
                Text("• How do Secret Chats work? Type (PIN) CONFIRM inside any chat to start an encrypted session.", style = MaterialTheme.typography.bodySmall)
                Text("Diagnostics: $diag", style = MaterialTheme.typography.labelSmall)
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(diag))
                        onCopied()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Copy Diagnostics Info") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun LegalInfoDialog(
    title: String,
    bodyParagraphs: List<String>,
    onDismiss: () -> Unit
) {
    LiquidGlassDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Policy, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                bodyParagraphs.forEach { p ->
                    Text(text = p, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } }
    )
}

@Composable
fun AboutPipVoiceDialog(
    onCheckUpdates: () -> Unit,
    onDismiss: () -> Unit
) {
    LiquidGlassDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("About PipVoice", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("PipVoice Messaging App", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text("Version ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "Modern, secure messaging with animated emoji reactions, real-time audio/video calling, live translation, and end-to-end encrypted Secret Chats.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            Button(onClick = { onDismiss(); onCheckUpdates() }) { Text("Check Updates") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun DeleteAccountConfirmDialog(
    isDeleting: Boolean,
    reauthRequiredProvider: AccountAuthProviderKind? = null,
    errorMessage: String? = null,
    onConfirmDelete: (passwordForReauth: String?) -> Unit,
    onVerifyWithGoogle: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var password by remember(reauthRequiredProvider) { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val dismissSafely = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        onDismiss()
    }

    LiquidGlassDialog(
        onDismissRequest = { if (!isDeleting) dismissSafely() },
        icon = { Icon(Icons.Filled.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = {
            Text(
                text = if (reauthRequiredProvider != null) "Verify to Delete Account" else "Delete Account?",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (reauthRequiredProvider == AccountAuthProviderKind.PASSWORD) {
                        "For your security, please enter your account password to permanently delete your PipVoice account."
                    } else if (reauthRequiredProvider == AccountAuthProviderKind.GOOGLE) {
                        "For your security, please verify with your Google account to permanently delete your PipVoice account."
                    } else {
                        "This permanently deletes your PipVoice profile, public handle, contacts, sessions, blocked list, and preferences. This action cannot be undone."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
                if (reauthRequiredProvider == AccountAuthProviderKind.PASSWORD) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Account Password") },
                        singleLine = true,
                        enabled = !isDeleting,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showPassword) "Hide password" else "Show password"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_account_password_input")
                    )
                }
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            val isPasswordStep = reauthRequiredProvider == AccountAuthProviderKind.PASSWORD
            val isGoogleStep = reauthRequiredProvider == AccountAuthProviderKind.GOOGLE
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                enabled = !isDeleting && (!isPasswordStep || password.isNotBlank()),
                onClick = {
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                    if (isGoogleStep) {
                        onVerifyWithGoogle()
                    } else {
                        onConfirmDelete(if (isPasswordStep) password else null)
                    }
                },
                modifier = Modifier.testTag("delete_account_confirm_button")
            ) {
                if (isDeleting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onError,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    when {
                        isDeleting -> "Deleting..."
                        isGoogleStep -> "Verify & Delete"
                        isPasswordStep -> "Confirm & Delete"
                        else -> "Delete Permanently"
                    }
                )
            }
        },
        dismissButton = {
            Row {
                TextButton(enabled = !isDeleting, onClick = dismissSafely) { Text("Cancel") }
            }
        }
    )
}
