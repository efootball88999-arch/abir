package com.example.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.R
import com.example.update.AppRelease
import com.example.update.isValidHttpsUpdateUrl

@Composable
fun UpdateAvailableDialog(
    release: AppRelease,
    mandatory: Boolean,
    onDownloadAndInstall: () -> Unit,
    onLater: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!mandatory) onLater() },
        shape = RectangleShape,
        properties = DialogProperties(
            dismissOnBackPress = !mandatory,
            dismissOnClickOutside = !mandatory
        ),
        icon = {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(LiquidGlass.Violet, LiquidGlass.Aqua)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.SystemUpdate,
                    contentDescription = stringResource(R.string.update_available_title),
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (mandatory) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RectangleShape
                    ) {
                        Text(
                            text = stringResource(R.string.update_mandatory_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
                Text(
                    text = release.title.ifBlank { stringResource(R.string.update_available_title) },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Version comparison pill
                Surface(
                    shape = RectangleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = LiquidGlass.Violet,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "v${release.versionName} (${release.versionCode})",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = LiquidGlass.Violet
                        )
                    }
                }

                if (release.releaseNotes.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.update_whats_new_label),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = release.releaseNotes,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = stringResource(R.string.update_safe_install_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDownloadAndInstall,
                modifier = Modifier.testTag("update_download_install_button")
            ) {
                Text(stringResource(R.string.update_download_install_btn))
            }
        },
        dismissButton = if (!mandatory) {
            {
                TextButton(
                    onClick = onLater,
                    modifier = Modifier.testTag("update_later_button")
                ) {
                    Text(stringResource(R.string.update_later_btn))
                }
            }
        } else null
    )
}

@Composable
fun PublishUpdateDialog(
    currentRelease: AppRelease?,
    isPublishing: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onPublish: (
        versionCode: Int,
        versionName: String,
        title: String,
        releaseNotes: String,
        downloadUrl: String,
        mandatory: Boolean
    ) -> Unit
) {
    val defaultNextCode = maxOf(BuildConfig.VERSION_CODE, currentRelease?.versionCode ?: 0) + 1
    var versionCodeText by remember { mutableStateOf(defaultNextCode.toString()) }
    var versionName by remember { mutableStateOf(currentRelease?.versionName?.takeIf { it.isNotBlank() } ?: "2.2") }
    var title by remember { mutableStateOf("New Update Available") }
    var releaseNotes by remember { mutableStateOf(currentRelease?.releaseNotes.orEmpty()) }
    var downloadUrl by remember {
        mutableStateOf(
            currentRelease?.downloadUrl?.takeIf { it.isNotBlank() }
                ?: "https://github.com/efootball88999-arch/abir/releases/latest"
        )
    }
    var mandatory by remember { mutableStateOf(false) }

    val parsedCode = versionCodeText.trim().toIntOrNull()
    val urlValid = isValidHttpsUpdateUrl(downloadUrl)
    val canSubmit = !isPublishing &&
        parsedCode != null && parsedCode >= 1 &&
        versionName.isNotBlank() &&
        urlValid

    AlertDialog(
        onDismissRequest = { if (!isPublishing) onDismiss() },
        shape = RectangleShape,
        icon = {
            Icon(
                imageVector = Icons.Filled.CloudUpload,
                contentDescription = stringResource(R.string.update_publish_title),
                tint = LiquidGlass.Violet
            )
        },
        title = {
            Text(
                text = stringResource(R.string.update_publish_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.update_publish_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = versionCodeText,
                        onValueChange = { input ->
                            versionCodeText = input.filter { it.isDigit() }.take(7)
                        },
                        label = { Text(stringResource(R.string.update_version_code_label)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("publish_version_code_input")
                    )
                    OutlinedTextField(
                        value = versionName,
                        onValueChange = { versionName = it.take(32) },
                        label = { Text(stringResource(R.string.update_version_name_label)) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("publish_version_name_input")
                    )
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(80) },
                    label = { Text(stringResource(R.string.update_title_field_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = downloadUrl,
                    onValueChange = { downloadUrl = it.take(500) },
                    label = { Text(stringResource(R.string.update_download_url_label)) },
                    supportingText = if (downloadUrl.isNotBlank() && !urlValid) {
                        { Text(stringResource(R.string.update_url_https_error)) }
                    } else null,
                    isError = downloadUrl.isNotBlank() && !urlValid,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("publish_download_url_input")
                )
                OutlinedTextField(
                    value = releaseNotes,
                    onValueChange = { releaseNotes = it.take(1500) },
                    label = { Text(stringResource(R.string.update_notes_field_label)) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("publish_release_notes_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.update_mandatory_switch_label),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = mandatory,
                        onCheckedChange = { mandatory = it },
                        modifier = Modifier.testTag("publish_mandatory_switch")
                    )
                }
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    parsedCode?.let { code ->
                        onPublish(code, versionName, title, releaseNotes, downloadUrl, mandatory)
                    }
                },
                enabled = canSubmit,
                modifier = Modifier.testTag("publish_update_submit_button")
            ) {
                if (isPublishing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text(stringResource(R.string.update_publish_btn))
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isPublishing
            ) {
                Text(stringResource(R.string.cancel_button))
            }
        }
    )
}
