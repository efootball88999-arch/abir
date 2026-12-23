package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.os.Build
import android.view.Surface
import android.view.TextureView
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.media.DownloadState
import com.example.media.MediaAttachmentHelper
import com.example.media.MediaDownloadHelper
import com.example.media.PreparedMedia
import com.example.media.UploadResumeStore
import com.example.model.ChatMessage
import com.example.settings.MediaUploadQuality
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun Context.findActivity(): Activity? {
    var cur: Context? = this
    while (cur is ContextWrapper) {
        if (cur is Activity) return cur
        cur = cur.baseContext
    }
    return null
}

fun fileIconForMimeOrName(mimeType: String, fileName: String): ImageVector {
    val lowerMime = mimeType.lowercase()
    val lowerName = fileName.lowercase()
    return when {
        lowerMime.contains("pdf") || lowerName.endsWith(".pdf") -> Icons.Filled.PictureAsPdf
        lowerMime.contains("word") || lowerName.endsWith(".doc") || lowerName.endsWith(".docx") -> Icons.Filled.Description
        lowerMime.contains("excel") || lowerMime.contains("spreadsheet") || lowerName.endsWith(".xls") || lowerName.endsWith(".xlsx") || lowerName.endsWith(".csv") -> Icons.Filled.TableChart
        lowerMime.contains("zip") || lowerMime.contains("rar") || lowerMime.contains("7z") || lowerName.endsWith(".zip") || lowerName.endsWith(".rar") -> Icons.Filled.Archive
        else -> Icons.AutoMirrored.Filled.InsertDriveFile
    }
}

@Composable
fun MediaPreviewSendDialog(
    media: PreparedMedia,
    isSending: Boolean = false,
    uploadProgressPercent: Int = 0,
    onSwitchQuality: ((MediaUploadQuality) -> Unit)? = null,
    onEditPhoto: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSend: (String) -> Unit
) {
    var caption by remember(media.localUri, media.fileName) { mutableStateOf("") }
    val previewBitmap = remember(media.mediaBase64, media.thumbBase64, media.messageType) {
        if (media.messageType == "file") null
        else {
            val raw = if (media.thumbBase64.isNotBlank()) media.thumbBase64 else media.mediaBase64
            if (raw.isNotBlank()) MediaAttachmentHelper.decodeBase64Bitmap(raw) else null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF0B141A)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_media_preview_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cancel_button),
                            tint = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (media.messageType) {
                                "file" -> "Send File"
                                "video" -> "Preview Video"
                                else -> stringResource(R.string.media_preview_title)
                            },
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        val sizeStr = if (media.rawFileSizeBytes > 0L) {
                            MediaAttachmentHelper.formatFileSize(media.rawFileSizeBytes)
                        } else ""
                        val dimStr = if (media.mediaWidth > 0 && media.mediaHeight > 0) {
                            "${media.mediaWidth}×${media.mediaHeight}"
                        } else ""
                        val sub = listOfNotNull(
                            dimStr.takeIf { it.isNotBlank() },
                            sizeStr.takeIf { it.isNotBlank() },
                            if (media.isOriginalQuality) "Original" else "Compressed"
                        ).joinToString(" • ")
                        if (sub.isNotBlank()) {
                            Text(
                                text = sub,
                                color = if (media.isOriginalQuality) Color(0xFF2CE0D5) else Color.White.copy(alpha = 0.7f),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (media.messageType == "image" && onEditPhoto != null) {
                        TextButton(
                            onClick = onEditPhoto,
                            modifier = Modifier.testTag("media_preview_edit_photo_button")
                        ) {
                            Text("Edit", color = Color(0xFF2CE0D5), fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Original vs Compressed quality toggle for photos
                if (media.messageType == "image" && onSwitchQuality != null && media.sourceUri.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = media.isOriginalQuality,
                            onClick = { if (!isSending && !media.isOriginalQuality) onSwitchQuality(MediaUploadQuality.ORIGINAL) },
                            label = { Text("Original (No Compression)") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.HighQuality,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF00A884),
                                selectedLabelColor = Color.White,
                                selectedLeadingIconColor = Color.White,
                                labelColor = Color.White.copy(alpha = 0.85f)
                            ),
                            modifier = Modifier.testTag("quality_chip_original")
                        )
                        FilterChip(
                            selected = !media.isOriginalQuality,
                            onClick = { if (!isSending && media.isOriginalQuality) onSwitchQuality(MediaUploadQuality.COMPRESSED) },
                            label = { Text("Compressed") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF4F46E5),
                                selectedLabelColor = Color.White,
                                labelColor = Color.White.copy(alpha = 0.85f)
                            ),
                            modifier = Modifier.testTag("quality_chip_compressed")
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        media.messageType == "file" -> {
                            Surface(
                                color = Color(0xFF1F2C34),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = fileIconForMimeOrName(media.mimeType, media.fileName),
                                        contentDescription = null,
                                        tint = Color(0xFF2CE0D5),
                                        modifier = Modifier.size(64.dp)
                                    )
                                    Text(
                                        text = media.fileName.ifBlank { media.previewLabel },
                                        color = Color.White,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = listOf(
                                            media.mimeType.substringAfterLast('/').uppercase(Locale.getDefault()),
                                            MediaAttachmentHelper.formatFileSize(media.rawFileSizeBytes),
                                            "Original"
                                        ).joinToString(" • "),
                                        color = Color.White.copy(alpha = 0.72f),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    if (media.isTooLarge) {
                                        Text(
                                            text = "Exceeds max 25 MB transfer limit",
                                            color = Color(0xFFFFB74D),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    } else if (media.requiresChunkUpload) {
                                        Text(
                                            text = "Large file • Chunked upload with auto-resume",
                                            color = Color(0xFF2CE0D5),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                        }
                        previewBitmap != null -> {
                            Image(
                                bitmap = previewBitmap.asImageBitmap(),
                                contentDescription = media.previewLabel,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(16.dp))
                            )
                        }
                        else -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Filled.Videocam,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(64.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = media.previewLabel,
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        }
                    }

                    // Bottom info chip for video/original photos
                    if (media.messageType == "video" || (media.messageType == "image" && (media.isTooLarge || media.requiresChunkUpload))) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.70f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (media.messageType == "video") {
                                    Icon(
                                        imageVector = Icons.Filled.Videocam,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = MediaAttachmentHelper.formatDuration(media.durationMs),
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    if (media.mediaFps > 0f) {
                                        Text(
                                            text = "• ${"%.0f".format(media.mediaFps)}fps",
                                            color = Color.White.copy(alpha = 0.85f),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                                if (media.isTooLarge) {
                                    Text(
                                        text = "• Exceeds 25 MB limit",
                                        color = Color(0xFFFFB74D),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                } else if (media.requiresChunkUpload) {
                                    Text(
                                        text = "• Original • Chunked Resume",
                                        color = Color(0xFF2CE0D5),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }

                    if (isSending && uploadProgressPercent > 0) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.82f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.align(Alignment.Center)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    progress = { (uploadProgressPercent / 100f).coerceIn(0f, 1f) },
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = "Uploading original… $uploadProgressPercent%",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = Color(0xFF1F2C34),
                        modifier = Modifier.weight(1f)
                    ) {
                        TextField(
                            value = caption,
                            onValueChange = { if (it.length <= 1500) caption = it },
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.media_caption_hint),
                                    color = Color.White.copy(alpha = 0.6f)
                                )
                            },
                            maxLines = 3,
                            colors = TextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("media_caption_input")
                        )
                    }

                    Surface(
                        onClick = { if (!isSending && !media.isTooLarge) onSend(caption) },
                        enabled = !isSending && !media.isTooLarge,
                        shape = CircleShape,
                        color = if (media.isTooLarge) Color.Gray else MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("confirm_send_media_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isSending) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = stringResource(R.string.media_send_button),
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FullScreenMediaViewerDialog(
    message: ChatMessage,
    onLoadVideoChunks: (suspend (ChatMessage, (Int) -> Unit) -> Uri?)? = null,
    galleryMessages: List<ChatMessage> = listOf(message),
    onRequestPip: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }

    // Restore screen orientation when leaving the full-screen viewer
    DisposableEffect(activity) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black
        ) {
            if (message.messageType == "video") {
                ProVideoPlayerContent(
                    message = message,
                    onLoadVideoChunks = onLoadVideoChunks,
                    onRequestPip = onRequestPip,
                    onToggleOrientation = {
                        activity?.let { act ->
                            val isLandscape = act.resources.configuration.orientation ==
                                android.content.res.Configuration.ORIENTATION_LANDSCAPE
                            act.requestedOrientation = if (isLandscape) {
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            }
                        }
                    },
                    onDismiss = onDismiss
                )
            } else {
                val photoItems = remember(galleryMessages, message.id) {
                    val onlyPhotos = galleryMessages.filter { it.messageType == "image" && !it.deleted }
                    if (onlyPhotos.any { it.id == message.id }) onlyPhotos else listOf(message)
                }
                SwipeablePhotoViewerContent(
                    photos = photoItems,
                    initialMessageId = message.id,
                    onLoadChunks = onLoadVideoChunks,
                    onDismiss = onDismiss
                )
            }
        }
    }
}

@Composable
private fun SwipeablePhotoViewerContent(
    photos: List<ChatMessage>,
    initialMessageId: String,
    onLoadChunks: (suspend (ChatMessage, (Int) -> Unit) -> Uri?)?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val startIndex = remember(photos, initialMessageId) {
        photos.indexOfFirst { it.id == initialMessageId }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = startIndex) { photos.size.coerceAtLeast(1) }
    val currentPhoto = photos.getOrNull(pagerState.currentPage) ?: photos.first()
    var currentZoom by remember(pagerState.currentPage) { mutableFloatStateOf(1f) }
    var showChrome by remember { mutableStateOf(true) }
    var showInfoDialog by remember { mutableStateOf(false) }

    val downloadMap by MediaDownloadHelper.downloadStates.collectAsStateWithLifecycle()
    val dlState = downloadMap[currentPhoto.id] ?: DownloadState.Idle

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        AnimatedVisibility(visible = showChrome, enter = fadeIn(), exit = fadeOut()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_media_viewer_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.cancel_button),
                        tint = Color.White
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentPhoto.senderName,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildList {
                        if (photos.size > 1) add("${pagerState.currentPage + 1} / ${photos.size}")
                        add(formatMessageTimeOnly(currentPhoto.createdAt))
                        if (currentPhoto.isOriginalQuality) add("Original")
                    }.joinToString(" • ")
                    Text(
                        text = meta,
                        color = Color.White.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1
                    )
                }
                IconButton(
                    onClick = { showInfoDialog = true },
                    modifier = Modifier.testTag("photo_info_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = "Photo details",
                        tint = Color.White
                    )
                }
                IconButton(
                    onClick = {
                        scope.launch {
                            val file = MediaDownloadHelper.resolveOriginalFile(context, currentPhoto, onLoadChunks)
                            if (file != null) {
                                MediaDownloadHelper.shareFileDirectly(
                                    context = context,
                                    file = file,
                                    mimeType = currentPhoto.mediaMimeType.ifBlank { "image/jpeg" },
                                    title = currentPhoto.fileName.ifBlank { "PipVoice_Photo.jpg" }
                                ).onFailure {
                                    Toast.makeText(context, it.localizedMessage ?: "Share failed", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                Toast.makeText(context, "Original photo not ready yet", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier.testTag("photo_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = "Share original photo",
                        tint = Color.White
                    )
                }
                IconButton(
                    onClick = {
                        if (dlState is DownloadState.Downloading) return@IconButton
                        scope.launch {
                            MediaDownloadHelper.saveOriginalPhoto(context, currentPhoto, onLoadChunks)
                                .onSuccess { done ->
                                    Toast.makeText(context, "Saved to ${done.savedLocation}", Toast.LENGTH_SHORT).show()
                                }
                                .onFailure { err ->
                                    Toast.makeText(context, err.localizedMessage ?: "Download failed", Toast.LENGTH_SHORT).show()
                                }
                        }
                    },
                    modifier = Modifier.testTag("photo_download_original_button")
                ) {
                    when (dlState) {
                        is DownloadState.Downloading -> CircularProgressIndicator(
                            progress = { (dlState.percent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.size(22.dp),
                            color = Color(0xFF2CE0D5),
                            strokeWidth = 2.dp
                        )
                        is DownloadState.Complete -> Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Downloaded",
                            tint = Color(0xFF10B981)
                        )
                        else -> Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = "Download Original",
                            tint = Color.White
                        )
                    }
                }
            }
        }

        if (dlState is DownloadState.Complete && showChrome) {
            Surface(
                color = Color(0xFF065F46),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Saved original (${dlState.savedLocation})",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    TextButton(
                        onClick = {
                            MediaDownloadHelper.openDownloadedFile(context, dlState)
                        }
                    ) {
                        Text("Open", color = Color(0xFF6EE7B7))
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = currentZoom <= 1.02f,
                modifier = Modifier.fillMaxSize()
            ) { pageIndex ->
                val item = photos[pageIndex]
                ZoomablePhotoPage(
                    message = item,
                    onLoadChunks = onLoadChunks,
                    onSingleTap = { showChrome = !showChrome },
                    onZoomChanged = { z ->
                        if (pageIndex == pagerState.currentPage) currentZoom = z
                    }
                )
            }
        }

        AnimatedVisibility(
            visible = showChrome && currentPhoto.text.isNotBlank() &&
                currentPhoto.text != "📷 Photo" && currentPhoto.text != "📷 ছবি",
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.72f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = currentPhoto.text,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        }
    }

    if (showInfoDialog) {
        MediaInfoDialog(
            message = currentPhoto,
            onDismiss = { showInfoDialog = false }
        )
    }
}

@Composable
private fun ZoomablePhotoPage(
    message: ChatMessage,
    onLoadChunks: (suspend (ChatMessage, (Int) -> Unit) -> Uri?)?,
    onSingleTap: () -> Unit,
    onZoomChanged: (Float) -> Unit
) {
    val context = LocalContext.current
    val thumbBitmap = remember(message.id, message.thumbBase64, message.mediaBase64) {
        val raw = if (message.mediaBase64.isNotBlank()) message.mediaBase64 else message.thumbBase64
        if (raw.isNotBlank()) MediaAttachmentHelper.decodeBase64Bitmap(raw) else null
    }
    var fullBitmap by remember(message.id) { mutableStateOf<Bitmap?>(null) }
    var isLoadingOriginal by remember(message.id) { mutableStateOf(false) }
    var loadProgress by remember(message.id) { mutableIntStateOf(0) }

    LaunchedEffect(message.id, message.videoChunkCount) {
        if (message.videoChunkCount > 0 || message.localMediaUri.isNotBlank()) {
            isLoadingOriginal = true
            val file = MediaDownloadHelper.resolveOriginalFile(context, message, onLoadChunks) { pct ->
                loadProgress = pct
            }
            if (file != null) {
                fullBitmap = MediaAttachmentHelper.decodeFileBitmapSafe(file, maxDim = 2048)
            }
            isLoadingOriginal = false
        }
    }

    var scale by remember(message.id) { mutableFloatStateOf(1f) }
    var offset by remember(message.id) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(scale) { onZoomChanged(scale) }

    val displayBitmap = fullBitmap ?: thumbBitmap

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(message.id) {
                detectTapGestures(
                    onTap = { onSingleTap() },
                    onDoubleTap = {
                        if (scale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.75f
                        }
                    }
                )
            }
            .pointerInput(message.id) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val nextScale = (scale * zoom).coerceIn(1f, 5f)
                    scale = nextScale
                    offset = if (nextScale > 1.02f) {
                        Offset(
                            x = (offset.x + pan.x).coerceIn(-1200f, 1200f),
                            y = (offset.y + pan.y).coerceIn(-1600f, 1600f)
                        )
                    } else {
                        Offset.Zero
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (displayBitmap != null) {
            Image(
                bitmap = displayBitmap.asImageBitmap(),
                contentDescription = message.text.ifBlank { "Photo" },
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
            )
        } else {
            Text(
                text = "Photo unavailable",
                color = Color.White.copy(alpha = 0.7f),
                style = MaterialTheme.typography.bodyMedium
            )
        }

        if (isLoadingOriginal && fullBitmap == null && message.videoChunkCount > 0) {
            Surface(
                color = Color.Black.copy(alpha = 0.72f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = Color(0xFF2CE0D5),
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = if (loadProgress > 0) "Loading original… $loadProgress%" else "Loading original…",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

@Composable
private fun ProVideoPlayerContent(
    message: ChatMessage,
    onLoadVideoChunks: (suspend (ChatMessage, (Int) -> Unit) -> Uri?)?,
    onRequestPip: (() -> Unit)?,
    onToggleOrientation: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val downloadMap by MediaDownloadHelper.downloadStates.collectAsStateWithLifecycle()
    val dlState = downloadMap[message.id] ?: DownloadState.Idle

    var resolvedVideoUri by remember(message.id) { mutableStateOf<Uri?>(null) }
    var videoResolved by remember(message.id) { mutableStateOf(false) }
    var chunkLoadPct by remember(message.id) { mutableIntStateOf(0) }

    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var surfaceRef by remember { mutableStateOf<Surface?>(null) }
    var isPrepared by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(message.mediaDurationMs.coerceAtLeast(0L)) }
    var videoAspectRatio by remember { mutableFloatStateOf(16f / 9f) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var volume by remember { mutableFloatStateOf(1f) }
    var isMuted by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showVolumeBar by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var userDraggingSeek by remember { mutableStateOf(false) }
    var dragSeekFraction by remember { mutableFloatStateOf(0f) }

    val thumbBitmap = remember(message.id, message.thumbBase64) {
        if (message.thumbBase64.isNotBlank()) MediaAttachmentHelper.decodeBase64Bitmap(message.thumbBase64) else null
    }

    LaunchedEffect(message.id, message.videoChunkCount) {
        val file = MediaDownloadHelper.resolveOriginalFile(context, message, onLoadVideoChunks) { pct ->
            chunkLoadPct = pct
        }
        resolvedVideoUri = if (file != null) {
            Uri.fromFile(file)
        } else {
            MediaAttachmentHelper.getPlayableVideoUri(
                context = context,
                messageId = message.id,
                mediaBase64 = message.mediaBase64,
                localMediaUri = message.localMediaUri
            )
        }
        videoResolved = true
    }

    // Release & save playback resume position
    DisposableEffect(message.id) {
        onDispose {
            runCatching {
                val mp = mediaPlayer
                if (mp != null && isPrepared) {
                    val pos = mp.currentPosition.toLong()
                    val dur = mp.duration.toLong()
                    val toSave = if (dur > 0L && pos >= dur - 2000L) 0L else pos
                    UploadResumeStore.saveVideoPositionMs(context, message.id, toSave)
                }
            }
            runCatching { mediaPlayer?.stop() }
            runCatching { mediaPlayer?.release() }
            mediaPlayer = null
            runCatching { surfaceRef?.release() }
            surfaceRef = null
        }
    }

    // Prepare MediaPlayer when URI and Surface are both available
    LaunchedEffect(resolvedVideoUri, surfaceRef) {
        val uri = resolvedVideoUri ?: return@LaunchedEffect
        val surface = surfaceRef ?: return@LaunchedEffect
        if (mediaPlayer != null) {
            runCatching { mediaPlayer?.setSurface(surface) }
            return@LaunchedEffect
        }
        isBuffering = true
        val mp = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build()
            )
            setSurface(surface)
            setDataSource(context, uri)
            setOnVideoSizeChangedListener { _, width, height ->
                if (width > 0 && height > 0) {
                    videoAspectRatio = width.toFloat() / height.toFloat()
                }
            }
            setOnInfoListener { _, what, _ ->
                when (what) {
                    MediaPlayer.MEDIA_INFO_BUFFERING_START -> isBuffering = true
                    MediaPlayer.MEDIA_INFO_BUFFERING_END,
                    MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START -> isBuffering = false
                }
                false
            }
            setOnPreparedListener { player ->
                isPrepared = true
                isBuffering = false
                durationMs = player.duration.toLong().coerceAtLeast(durationMs)
                if (player.videoWidth > 0 && player.videoHeight > 0) {
                    videoAspectRatio = player.videoWidth.toFloat() / player.videoHeight.toFloat()
                }
                val savedPos = UploadResumeStore.getVideoPositionMs(context, message.id)
                if (savedPos in 1500L until (durationMs - 2000L).coerceAtLeast(1500L)) {
                    runCatching { player.seekTo(savedPos.toInt()) }
                    positionMs = savedPos
                }
                val vol = if (isMuted) 0f else volume
                player.setVolume(vol, vol)
                runCatching {
                    player.playbackParams = PlaybackParams().setSpeed(playbackSpeed)
                }
                player.start()
                isPlaying = true
            }
            setOnCompletionListener {
                isPlaying = false
                positionMs = durationMs
                UploadResumeStore.saveVideoPositionMs(context, message.id, 0L)
                showControls = true
            }
            setOnErrorListener { _, _, _ ->
                isBuffering = false
                isPlaying = false
                Toast.makeText(context, "Unable to play this video format", Toast.LENGTH_SHORT).show()
                true
            }
            prepareAsync()
        }
        mediaPlayer = mp
    }

    // Track position while playing
    LaunchedEffect(isPlaying, isPrepared, userDraggingSeek) {
        while (isPlaying && isPrepared && !userDraggingSeek) {
            runCatching {
                positionMs = (mediaPlayer?.currentPosition ?: 0).toLong().coerceAtLeast(0L)
            }
            delay(250L)
        }
    }

    // Auto-hide controls during active playback
    LaunchedEffect(showControls, isPlaying, showSpeedMenu, showVolumeBar, showInfoDialog, userDraggingSeek) {
        if (showControls && isPlaying && !showSpeedMenu && !showVolumeBar && !showInfoDialog && !userDraggingSeek) {
            delay(3500L)
            showControls = false
        }
    }

    val appliedVolume = if (isMuted) 0f else volume
    LaunchedEffect(appliedVolume, mediaPlayer) {
        runCatching { mediaPlayer?.setVolume(appliedVolume, appliedVolume) }
    }

    val seekRelative: (Long) -> Unit = { deltaMs ->
        val mp = mediaPlayer
        if (mp != null && isPrepared) {
            val target = (positionMs + deltaMs).coerceIn(0L, durationMs.coerceAtLeast(0L))
            runCatching { mp.seekTo(target.toInt()) }
            positionMs = target
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { showControls = !showControls }
    ) {
        when {
            !videoResolved -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (thumbBitmap != null) {
                        Image(
                            bitmap = thumbBitmap.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth(0.7f)
                                .height(200.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                    CircularProgressIndicator(color = Color(0xFF2CE0D5))
                    Text(
                        text = if (chunkLoadPct > 0) "Downloading original video… $chunkLoadPct%" else "Preparing video…",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            resolvedVideoUri == null -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (thumbBitmap != null) {
                        Image(
                            bitmap = thumbBitmap.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                    Text(
                        text = stringResource(R.string.media_video_unavailable),
                        color = Color.White.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center
                    )
                }
            }
            else -> {
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                                    surfaceRef = Surface(st)
                                }
                                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {}
                                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                    runCatching { mediaPlayer?.setSurface(null) }
                                    runCatching { surfaceRef?.release() }
                                    surfaceRef = null
                                    return true
                                }
                                override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                            }
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .aspectRatio(videoAspectRatio.coerceIn(0.45f, 2.5f))
                        .testTag("pro_video_surface")
                )
            }
        }

        if (isBuffering && videoResolved && resolvedVideoUri != null) {
            CircularProgressIndicator(
                color = Color(0xFF2CE0D5),
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Top & Bottom Player Chrome
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent)
                            )
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_media_viewer_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = message.fileName.ifBlank { message.senderName },
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = buildList {
                            if (message.mediaWidth > 0 && message.mediaHeight > 0) {
                                add("${message.mediaWidth}×${message.mediaHeight}")
                            }
                            if (message.fileSizeBytes > 0L) {
                                add(MediaAttachmentHelper.formatFileSize(message.fileSizeBytes))
                            }
                            if (message.mediaFps > 0f) {
                                add("${"%.0f".format(message.mediaFps)}fps")
                            }
                            if (message.isOriginalQuality) add("Original")
                        }.joinToString(" • ")
                        Text(
                            text = meta.ifBlank { formatMessageTimeOnly(message.createdAt) },
                            color = Color(0xFF2CE0D5),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { showInfoDialog = true },
                        modifier = Modifier.testTag("video_info_button")
                    ) {
                        Icon(Icons.Filled.Info, contentDescription = "Video details", tint = Color.White)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && onRequestPip != null) {
                        IconButton(
                            onClick = onRequestPip,
                            modifier = Modifier.testTag("video_pip_button")
                        ) {
                            Icon(Icons.Filled.PictureInPictureAlt, contentDescription = "Picture in picture", tint = Color.White)
                        }
                    }
                    IconButton(
                        onClick = onToggleOrientation,
                        modifier = Modifier.testTag("video_rotate_button")
                    ) {
                        Icon(Icons.Filled.ScreenRotation, contentDescription = "Rotate screen", tint = Color.White)
                    }
                    IconButton(
                        onClick = {
                            if (dlState is DownloadState.Downloading) return@IconButton
                            scope.launch {
                                MediaDownloadHelper.saveVideoMessage(context, message, onLoadVideoChunks)
                                    .onSuccess { loc ->
                                        Toast.makeText(context, "Saved video to $loc", Toast.LENGTH_SHORT).show()
                                    }
                                    .onFailure { err ->
                                        Toast.makeText(context, err.localizedMessage ?: "Download failed", Toast.LENGTH_SHORT).show()
                                    }
                            }
                        },
                        modifier = Modifier.testTag("viewer_download_video_button")
                    ) {
                        when (dlState) {
                            is DownloadState.Downloading -> CircularProgressIndicator(
                                progress = { (dlState.percent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.size(22.dp),
                                color = Color(0xFF2CE0D5),
                                strokeWidth = 2.dp
                            )
                            is DownloadState.Complete -> Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = "Downloaded",
                                tint = Color(0xFF10B981)
                            )
                            else -> Icon(Icons.Filled.Download, contentDescription = "Download Original", tint = Color.White)
                        }
                    }
                }

                // Center Transport Controls
                if (resolvedVideoUri != null && isPrepared) {
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = { seekRelative(-10_000L) },
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.58f),
                            modifier = Modifier
                                .size(52.dp)
                                .testTag("video_replay_10_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Replay10, contentDescription = "Rewind 10s", tint = Color.White, modifier = Modifier.size(28.dp))
                            }
                        }
                        Surface(
                            onClick = {
                                val mp = mediaPlayer ?: return@Surface
                                if (isPlaying) {
                                    runCatching { mp.pause() }
                                    isPlaying = false
                                } else {
                                    runCatching { mp.start() }
                                    isPlaying = true
                                }
                            },
                            shape = CircleShape,
                            color = Color(0xFF00A884).copy(alpha = 0.92f),
                            modifier = Modifier
                                .size(68.dp)
                                .testTag("video_play_pause_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(38.dp)
                                )
                            }
                        }
                        Surface(
                            onClick = { seekRelative(10_000L) },
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.58f),
                            modifier = Modifier
                                .size(52.dp)
                                .testTag("video_forward_10_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Forward10, contentDescription = "Forward 10s", tint = Color.White, modifier = Modifier.size(28.dp))
                            }
                        }
                    }
                }

                // Bottom Controls (SeekBar, Time, Volume, Speed, Open/Share)
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.90f))
                            )
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    if (showVolumeBar) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp)
                        ) {
                            Icon(
                                imageVector = if (isMuted || volume == 0f) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Slider(
                                value = if (isMuted) 0f else volume,
                                onValueChange = {
                                    volume = it
                                    isMuted = it <= 0.01f
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = Color(0xFF2CE0D5),
                                    activeTrackColor = Color(0xFF2CE0D5)
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    val displayedPosMs = if (userDraggingSeek) {
                        (dragSeekFraction * durationMs).toLong()
                    } else {
                        positionMs
                    }
                    val sliderFraction = if (durationMs > 0L) {
                        (displayedPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f

                    Slider(
                        value = sliderFraction,
                        onValueChange = { frac ->
                            userDraggingSeek = true
                            dragSeekFraction = frac
                        },
                        onValueChangeFinished = {
                            val targetMs = (dragSeekFraction * durationMs).toLong()
                            runCatching { mediaPlayer?.seekTo(targetMs.toInt()) }
                            positionMs = targetMs
                            userDraggingSeek = false
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFF2CE0D5),
                            activeTrackColor = Color(0xFF2CE0D5),
                            inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("video_seek_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${MediaAttachmentHelper.formatDuration(displayedPosMs)} / ${MediaAttachmentHelper.formatDuration(durationMs)}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    showVolumeBar = !showVolumeBar
                                    if (!showVolumeBar) isMuted = !isMuted
                                },
                                modifier = Modifier.testTag("video_mute_button")
                            ) {
                                Icon(
                                    imageVector = if (isMuted || volume == 0f) {
                                        Icons.AutoMirrored.Filled.VolumeOff
                                    } else {
                                        Icons.AutoMirrored.Filled.VolumeUp
                                    },
                                    contentDescription = "Volume",
                                    tint = Color.White
                                )
                            }
                            Box {
                                TextButton(
                                    onClick = { showSpeedMenu = true },
                                    modifier = Modifier.testTag("video_speed_button")
                                ) {
                                    Icon(
                                        Icons.Filled.Speed,
                                        contentDescription = null,
                                        tint = Color(0xFF2CE0D5),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (playbackSpeed == 1f) "1x" else "${playbackSpeed}x",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                                DropdownMenu(
                                    expanded = showSpeedMenu,
                                    onDismissRequest = { showSpeedMenu = false },
                                    shape = com.example.ui.theme.AppPopupShape.Menu
                                ) {
                                    listOf(0.5f, 1.0f, 1.5f, 2.0f).forEach { spd ->
                                        DropdownMenuItem(
                                            text = { Text("${spd}x") },
                                            onClick = {
                                                playbackSpeed = spd
                                                showSpeedMenu = false
                                                runCatching {
                                                    val mp = mediaPlayer
                                                    if (mp != null && isPrepared) {
                                                        val params = PlaybackParams().setSpeed(spd)
                                                        mp.playbackParams = params
                                                        if (!isPlaying) mp.pause()
                                                    }
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                            if (dlState is DownloadState.Complete) {
                                IconButton(
                                    onClick = { MediaDownloadHelper.openDownloadedFile(context, dlState) }
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = "Open saved video",
                                        tint = Color(0xFF6EE7B7)
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        val file = MediaDownloadHelper.resolveOriginalFile(context, message, onLoadVideoChunks)
                                        if (file != null) {
                                            MediaDownloadHelper.shareFileDirectly(
                                                context = context,
                                                file = file,
                                                mimeType = message.mediaMimeType.ifBlank { "video/mp4" },
                                                title = message.fileName.ifBlank { "PipVoice_Video.mp4" }
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("video_share_button")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = "Share video", tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showInfoDialog) {
        MediaInfoDialog(
            message = message,
            onDismiss = { showInfoDialog = false }
        )
    }
}

@Composable
private fun MediaInfoDialog(
    message: ChatMessage,
    onDismiss: () -> Unit
) {
    val dateStr = remember(message.createdAt) {
        val d = message.createdAt?.toDate() ?: return@remember "Unknown"
        SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault()).format(d)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = com.example.ui.theme.AppPopupShape.Dialog,
        title = {
            Text(
                text = when (message.messageType) {
                    "video" -> "Video Details"
                    "image" -> "Photo Details"
                    else -> "File Details"
                },
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (message.fileName.isNotBlank()) InfoLine("File name", message.fileName)
                InfoLine("Quality", if (message.isOriginalQuality) "Original (Lossless)" else "Compressed")
                if (message.mediaWidth > 0 && message.mediaHeight > 0) {
                    InfoLine("Resolution", "${message.mediaWidth} × ${message.mediaHeight} px")
                }
                if (message.fileSizeBytes > 0L) {
                    InfoLine("File size", MediaAttachmentHelper.formatFileSize(message.fileSizeBytes))
                }
                if (message.mediaDurationMs > 0L) {
                    InfoLine("Duration", MediaAttachmentHelper.formatDuration(message.mediaDurationMs))
                }
                if (message.mediaFps > 0f) {
                    InfoLine("Frame rate", "${"%.1f".format(message.mediaFps)} FPS")
                }
                if (message.mediaBitrate > 0L) {
                    val kbps = message.mediaBitrate / 1000L
                    InfoLine("Bitrate", if (kbps >= 1000L) "${"%.1f".format(kbps / 1000.0)} Mbps" else "$kbps kbps")
                }
                InfoLine("Format", message.mediaMimeType.ifBlank { message.messageType })
                InfoLine("Sent by", message.senderName)
                InfoLine("Date", dateStr)
                if (message.videoChunkCount > 0) {
                    InfoLine("Chunks", "${message.videoChunkCount} (${if (message.uploadComplete) "Complete" else "Incomplete"})")
                }
                if (message.mediaChecksumSha256.isNotBlank()) {
                    InfoLine("SHA-256", message.mediaChecksumSha256.take(24) + "…")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("OK")
            }
        }
    )
}

@Composable
private fun InfoLine(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
    }
}
