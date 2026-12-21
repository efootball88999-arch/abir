package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
                    text = "Modern, secure messaging with animated emoji reactions, My Status stories, real-time audio/video calling, live translation, and end-to-end encrypted Secret Chats.",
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
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    LiquidGlassDialog(
        onDismissRequest = { if (!isDeleting) onDismiss() },
        icon = { Icon(Icons.Filled.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text("Delete Account?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error) },
        text = {
            Text(
                "This permanently deletes your PipVoice profile, public handle, contacts, sessions, blocked list, and preferences. This action cannot be undone.",
                style = MaterialTheme.typography.bodySmall
            )
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                enabled = !isDeleting,
                onClick = onConfirmDelete
            ) {
                if (isDeleting) {
                    CircularProgressIndicator(modifier = Modifier.padding(end = 6.dp), strokeWidth = 2.dp)
                }
                Text(if (isDeleting) "Deleting..." else "Delete Permanently")
            }
        },
        dismissButton = {
            Row {
                TextButton(enabled = !isDeleting, onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
