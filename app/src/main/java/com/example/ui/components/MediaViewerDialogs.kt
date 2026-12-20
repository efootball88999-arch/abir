package com.example.ui.components

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.media.MediaAttachmentHelper
import com.example.media.MediaDownloadHelper
import com.example.media.PreparedMedia
import com.example.model.ChatMessage
import kotlinx.coroutines.launch

@Composable
fun MediaPreviewSendDialog(
    media: PreparedMedia,
    isSending: Boolean = false,
    uploadProgressPercent: Int = 0,
    onDismiss: () -> Unit,
    onSend: (String) -> Unit
) {
    var caption by remember(media) { mutableStateOf("") }
    val previewBitmap = remember(media.mediaBase64, media.thumbBase64) {
        val raw = if (media.thumbBase64.isNotBlank()) media.thumbBase64 else media.mediaBase64
        MediaAttachmentHelper.decodeBase64Bitmap(raw)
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
                    Text(
                        text = stringResource(R.string.media_preview_title),
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap.asImageBitmap(),
                            contentDescription = media.previewLabel,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(16.dp))
                        )
                    } else {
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

                    if (media.messageType == "video") {
                        Surface(
                            color = Color.Black.copy(alpha = 0.65f),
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
                                if (media.isVideoTooLarge) {
                                    Text(
                                        text = "• ${stringResource(R.string.media_video_too_large)}",
                                        color = Color(0xFFFFB74D),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                } else if (media.requiresChunkUpload) {
                                    Text(
                                        text = "• ${stringResource(R.string.media_hd_chunked_note)}",
                                        color = Color(0xFF2CE0D5),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                    if (isSending && uploadProgressPercent > 0) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.78f),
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
                                    text = stringResource(R.string.media_uploading_video, uploadProgressPercent),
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
                        onClick = { if (!isSending && !media.isVideoTooLarge) onSend(caption) },
                        enabled = !isSending && !media.isVideoTooLarge,
                        shape = CircleShape,
                        color = if (media.isVideoTooLarge) Color.Gray else MaterialTheme.colorScheme.primary,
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
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var resolvedVideoUri by remember(message.id) { mutableStateOf<Uri?>(null) }
    var videoResolved by remember(message.id) { mutableStateOf(false) }
    var downloadProgressPercent by remember(message.id) { mutableStateOf(0) }
    var isSavingVideo by remember(message.id) { mutableStateOf(false) }
    var saveFeedbackText by remember(message.id) { mutableStateOf<String?>(null) }
    val videoSavedToast = stringResource(R.string.media_saved_video_toast)
    val downloadFailedToast = stringResource(R.string.media_download_failed_toast)

    val imageBitmap = remember(message.mediaBase64, message.thumbBase64) {
        val raw = if (message.mediaBase64.isNotBlank() && message.messageType == "image") {
            message.mediaBase64
        } else {
            message.thumbBase64
        }
        MediaAttachmentHelper.decodeBase64Bitmap(raw)
    }

    LaunchedEffect(message.id, message.messageType, message.videoChunkCount) {
        if (message.messageType == "video") {
            // 1. Check inline Base64 or local sender file or cached reassembled file
            val cached = MediaAttachmentHelper.getCachedVideoUriIfPresent(context, message.id)
            if (cached != null) {
                resolvedVideoUri = cached
                videoResolved = true
                return@LaunchedEffect
            }
            val direct = MediaAttachmentHelper.getPlayableVideoUri(
                context = context,
                messageId = message.id,
                mediaBase64 = message.mediaBase64,
                localMediaUri = message.localMediaUri
            )
            if (direct != null) {
                resolvedVideoUri = direct
                videoResolved = true
                return@LaunchedEffect
            }
            // 2. Download & reassemble chunked video from Firestore for remote playback
            if (message.videoChunkCount > 0 && onLoadVideoChunks != null) {
                downloadProgressPercent = 5
                resolvedVideoUri = onLoadVideoChunks(message) { percent ->
                    downloadProgressPercent = percent.coerceIn(0, 100)
                }
            }
            videoResolved = true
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.6f))
                        .padding(horizontal = 8.dp, vertical = 8.dp),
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
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = message.senderName,
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = formatMessageTimeOnly(message.createdAt),
                            color = Color.White.copy(alpha = 0.75f),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (message.messageType == "video") {
                        IconButton(
                            onClick = {
                                if (isSavingVideo) return@IconButton
                                isSavingVideo = true
                                saveFeedbackText = null
                                scope.launch {
                                    MediaDownloadHelper.saveVideoMessage(
                                        context = context,
                                        message = message,
                                        onLoadVideoChunks = onLoadVideoChunks,
                                        onProgress = { pct -> downloadProgressPercent = pct }
                                    )
                                        .onSuccess { saveFeedbackText = videoSavedToast }
                                        .onFailure { err ->
                                            saveFeedbackText = err.localizedMessage ?: downloadFailedToast
                                        }
                                    isSavingVideo = false
                                }
                            },
                            enabled = !isSavingVideo,
                            modifier = Modifier.testTag("viewer_download_video_button")
                        ) {
                            if (isSavingVideo) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Download,
                                    contentDescription = stringResource(R.string.media_download_cd),
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }

                saveFeedbackText?.let { feedback ->
                    Surface(
                        color = Color(0xFF10B981).copy(alpha = 0.92f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = feedback,
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    if (message.messageType == "video") {
                        when {
                            !videoResolved -> Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(color = Color.White)
                                if (downloadProgressPercent > 0) {
                                    Text(
                                        text = stringResource(R.string.media_downloading_video, downloadProgressPercent),
                                        color = Color.White.copy(alpha = 0.9f),
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                            resolvedVideoUri != null -> {
                                val targetUri = resolvedVideoUri!!
                                AndroidView(
                                    factory = { ctx ->
                                        VideoView(ctx).apply {
                                            val controller = MediaController(ctx)
                                            controller.setAnchorView(this)
                                            setMediaController(controller)
                                            setVideoURI(targetUri)
                                            setOnPreparedListener { mp ->
                                                mp.isLooping = false
                                                start()
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            else -> {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(24.dp)
                                ) {
                                    if (imageBitmap != null) {
                                        Image(
                                            bitmap = imageBitmap.asImageBitmap(),
                                            contentDescription = message.text,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(260.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                        )
                                        Spacer(modifier = Modifier.height(14.dp))
                                    }
                                    Text(
                                        text = stringResource(R.string.media_video_unavailable),
                                        color = Color.White.copy(alpha = 0.85f),
                                        style = MaterialTheme.typography.bodyMedium,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else if (imageBitmap != null) {
                        Image(
                            bitmap = imageBitmap.asImageBitmap(),
                            contentDescription = message.text,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                if (message.text.isNotBlank() &&
                    message.text != "📷 ছবি" &&
                    message.text != "📷 Photo" &&
                    message.text != "🎥 ভিডিও" &&
                    message.text != "🎥 Video"
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = message.text,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 14.dp)
                        )
                    }
                }
            }
        }
    }
}
