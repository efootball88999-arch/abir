package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatAlignLeft
import androidx.compose.material.icons.filled.FormatAlignRight
import androidx.compose.material.icons.filled.Gif
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.media.MediaAttachmentHelper
import com.example.media.VoiceNoteRecorder
import com.example.model.Contact
import com.example.model.UserProfile
import com.example.status.DrawStroke
import com.example.status.DrawStrokePoint
import com.example.status.StatusCropAspect
import com.example.status.StatusExpiration
import com.example.status.StatusFilterPreset
import com.example.status.StatusFontStyle
import com.example.status.StatusMediaProcessor
import com.example.status.StatusMediaType
import com.example.status.StatusPalette
import com.example.status.StatusPhotoEditState
import com.example.status.StatusPrivacy
import com.example.status.StatusRepository
import com.example.status.StatusSettingsStore
import com.example.status.StatusTextAlign
import com.example.status.StatusTextAnim
import com.example.status.StatusTextBgStyle
import com.example.status.StatusUploadProgress
import com.example.ui.components.LiquidGlass
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.LiquidGlassDialog
import com.example.ui.components.LiquidGlassOptionRow
import com.example.ui.components.liquidGlassSurface
import com.example.ui.theme.LocalBartaColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.io.File

private val STATUS_EMOJIS = listOf("😊", "🔥", "❤️", "✨", "🎉", "😂", "😍", "🌟", "💯", "🙌", "😎", "🎶")
private val BRUSH_COLORS = listOf(Color.White, Color(0xFFFF4D6D), Color(0xFFFACC15), Color(0xFF4CCDC1), Color(0xFF745AF6), Color.Black)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusCreatorScreen(
    myProfile: UserProfile?,
    contacts: List<Contact>,
    statusRepository: StatusRepository,
    initialMode: StatusMediaType = StatusMediaType.TEXT,
    onBack: () -> Unit,
    onPosted: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalBartaColors.current
    val isDark = colors.isDark
    val snackbarHostState = remember { SnackbarHostState() }
    val defaultCfg by StatusSettingsStore.config.collectAsStateWithLifecycle()

    var mode by remember { mutableStateOf(initialMode) }
    var caption by remember { mutableStateOf("") }
    var selectedGradient by remember { mutableStateOf(StatusPalette.GRADIENTS.first()) }
    var fontStyle by remember { mutableStateOf(StatusFontStyle.SANS) }
    var fontSizeSp by remember { mutableFloatStateOf(26f) }
    var textAlign by remember { mutableStateOf(StatusTextAlign.CENTER) }
    var textAnim by remember { mutableStateOf(StatusTextAnim.NONE) }
    var textBgStyle by remember { mutableStateOf(StatusTextBgStyle.NONE) }

    var privacy by remember { mutableStateOf(defaultCfg.defaultPrivacy) }
    var expiration by remember { mutableStateOf(defaultCfg.defaultExpiration) }
    var selectedPrivacyUids by remember { mutableStateOf(setOf<String>()) }
    var mentionedUids by remember { mutableStateOf(setOf<String>()) }
    var allowDownload by remember { mutableStateOf(true) }
    var isOriginalQuality by remember { mutableStateOf(defaultCfg.originalQualityDefault) }

    // Photo & Multi-Photo editing state
    var photoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val extraPhotoBase64s = remember { mutableStateListOf<String>() }
    var editState by remember { mutableStateOf(StatusPhotoEditState()) }
    val redoStack = remember { mutableStateListOf<DrawStroke>() }
    var brushMode by remember { mutableStateOf(false) }
    var selectedBrushColor by remember { mutableStateOf(BRUSH_COLORS.first()) }
    var activeStrokePoints by remember { mutableStateOf<List<DrawStrokePoint>>(emptyList()) }

    // Video / Voice / Music / GIF state
    var pendingVideoUri by remember { mutableStateOf<Uri?>(null) }
    var videoMuted by remember { mutableStateOf(false) }
    var videoTrimRange by remember { mutableStateOf(0f..1f) }
    var pendingAudioUri by remember { mutableStateOf<Uri?>(null) }
    var pendingAudioTitle by remember { mutableStateOf("") }
    var pendingAudioBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingAudioMime by remember { mutableStateOf("audio/mp4") }
    var pendingAudioDurationMs by remember { mutableStateOf(0L) }
    var pendingGifUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    // Voice recorder
    val recorder = remember(context) { VoiceNoteRecorder(context) }
    var isRecording by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { recorder.stopAndDiscard() } }

    // Dialogs & upload progress
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showExpiryDialog by remember { mutableStateOf(false) }
    var showMentionDialog by remember { mutableStateOf(false) }
    var showOverlayTextDialog by remember { mutableStateOf(false) }
    var overlayTextDraft by remember { mutableStateOf("") }
    var uploadJob by remember { mutableStateOf<Job?>(null) }
    var uploadProgress by remember { mutableStateOf<StatusUploadProgress?>(null) }

    // Launchers (Play Policy compliant — Photo Picker + OpenDocument)
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = StatusMediaProcessor.decodeBitmapFromUri(context, uri)
                if (bmp != null) {
                    photoBitmap = bmp
                    editState = StatusPhotoEditState()
                    redoStack.clear()
                    mode = if (context.contentResolver.getType(uri)?.contains("gif", true) == true) {
                        pendingGifUri = uri
                        StatusMediaType.GIF
                    } else {
                        StatusMediaType.PHOTO
                    }
                } else {
                    snackbarHostState.showSnackbar("Could not open image")
                }
            }
        }
    }

    val multiPhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(6)) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                extraPhotoBase64s.clear()
                val first = StatusMediaProcessor.decodeBitmapFromUri(context, uris.first())
                photoBitmap = first
                uris.drop(1).take(5).forEach { u ->
                    StatusMediaProcessor.decodeBitmapFromUri(context, u, maxDimension = 720)?.let { b ->
                        extraPhotoBase64s.add(StatusMediaProcessor.makeThumbnailBase64(b, maxDim = 640))
                    }
                }
                mode = StatusMediaType.MULTI_PHOTO
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            pendingVideoUri = uri
            mode = StatusMediaType.VIDEO
        }
    }

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                StatusMediaProcessor.readUriMediaBytes(context, uri, "audio/mpeg")
                    .onSuccess { res ->
                        pendingAudioUri = uri
                        pendingAudioBytes = res.bytes
                        pendingAudioMime = res.mimeType
                        pendingAudioDurationMs = res.durationMs
                        pendingAudioTitle = res.fileName
                        mode = StatusMediaType.MUSIC
                    }
                    .onFailure { snackbarHostState.showSnackbar(it.localizedMessage ?: "Audio load failed") }
            }
        }
    }

    val cameraPhotoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = pendingCameraUri
        pendingCameraUri = null
        if (ok && u != null) {
            scope.launch {
                photoBitmap = StatusMediaProcessor.decodeBitmapFromUri(context, u)
                editState = StatusPhotoEditState()
                mode = StatusMediaType.PHOTO
            }
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            val u = MediaAttachmentHelper.createTempCameraFileUri(context, isVideo = false)
            pendingCameraUri = u
            cameraPhotoLauncher.launch(u)
        } else {
            scope.launch { snackbarHostState.showSnackbar("Camera permission denied") }
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            recorder.startRecording()
                .onSuccess { isRecording = true }
                .onFailure { scope.launch { snackbarHostState.showSnackbar("Could not start microphone") } }
        } else {
            scope.launch { snackbarHostState.showSnackbar("Microphone permission denied") }
        }
    }

    fun submitStatus() {
        val profile = myProfile ?: run {
            scope.launch { snackbarHostState.showSnackbar("Profile still loading") }
            return
        }
        val mNames = contacts.filter { it.contactUid in mentionedUids }.map { it.displayName }
        uploadJob?.cancel()
        uploadJob = scope.launch {
            uploadProgress = StatusUploadProgress(label = "Preparing...", fraction = 0.05f)
            val result = when (mode) {
                StatusMediaType.TEXT -> statusRepository.postTextStatus(
                    profile = profile,
                    contacts = contacts,
                    text = caption,
                    gradient = selectedGradient,
                    fontStyle = fontStyle,
                    fontSizeSp = fontSizeSp.toInt(),
                    textAlign = textAlign,
                    textAnim = textAnim,
                    textBgStyle = textBgStyle,
                    privacy = privacy,
                    selectedUids = selectedPrivacyUids,
                    expiration = expiration,
                    mentionedUids = mentionedUids.toList(),
                    mentionedNames = mNames,
                    allowDownload = allowDownload
                )
                StatusMediaType.PHOTO, StatusMediaType.MULTI_PHOTO -> {
                    val bmp = photoBitmap ?: return@launch run {
                        uploadProgress = null
                        snackbarHostState.showSnackbar("Pick a photo first")
                    }
                    val rendered = StatusMediaProcessor.renderEditedPhoto(bmp, editState, isOriginalQuality)
                    val extraJson = if (mode == StatusMediaType.MULTI_PHOTO && extraPhotoBase64s.isNotEmpty()) {
                        JSONArray(extraPhotoBase64s.toList()).toString()
                    } else ""
                    statusRepository.postMediaStatus(
                        context = context,
                        profile = profile,
                        contacts = contacts,
                        mediaType = mode,
                        mediaBytes = rendered.bytes,
                        thumbBase64 = rendered.thumbBase64,
                        extraPhotosJson = extraJson,
                        mimeType = rendered.mimeType,
                        fileName = rendered.fileName,
                        durationMs = 0L,
                        width = rendered.width,
                        height = rendered.height,
                        caption = caption,
                        musicTitle = pendingAudioTitle,
                        privacy = privacy,
                        selectedUids = selectedPrivacyUids,
                        expiration = expiration,
                        mentionedUids = mentionedUids.toList(),
                        mentionedNames = mNames,
                        allowDownload = allowDownload,
                        isOriginalQuality = isOriginalQuality,
                        onProgress = { uploadProgress = it }
                    )
                }
                StatusMediaType.VIDEO -> {
                    val u = pendingVideoUri ?: return@launch run {
                        uploadProgress = null
                        snackbarHostState.showSnackbar("Pick a video first")
                    }
                    val data = StatusMediaProcessor.readUriMediaBytes(context, u, "video/mp4").getOrElse {
                        uploadProgress = StatusUploadProgress(failed = true, errorMessage = it.localizedMessage)
                        return@launch
                    }
                    val trimLabel = if (videoMuted) " [Muted]" else ""
                    statusRepository.postMediaStatus(
                        context = context,
                        profile = profile,
                        contacts = contacts,
                        mediaType = StatusMediaType.VIDEO,
                        mediaBytes = data.bytes,
                        thumbBase64 = data.thumbBase64,
                        extraPhotosJson = "",
                        mimeType = data.mimeType,
                        fileName = data.fileName,
                        durationMs = (data.durationMs * (videoTrimRange.endInclusive - videoTrimRange.start)).toLong().coerceAtLeast(1000L),
                        width = data.width,
                        height = data.height,
                        caption = (caption + trimLabel).trim(),
                        musicTitle = pendingAudioTitle,
                        privacy = privacy,
                        selectedUids = selectedPrivacyUids,
                        expiration = expiration,
                        mentionedUids = mentionedUids.toList(),
                        mentionedNames = mNames,
                        allowDownload = allowDownload,
                        isOriginalQuality = isOriginalQuality,
                        onProgress = { uploadProgress = it }
                    )
                }
                StatusMediaType.VOICE, StatusMediaType.MUSIC -> {
                    val bytes = pendingAudioBytes ?: return@launch run {
                        uploadProgress = null
                        snackbarHostState.showSnackbar("Record a voice note or pick an audio track first")
                    }
                    statusRepository.postMediaStatus(
                        context = context,
                        profile = profile,
                        contacts = contacts,
                        mediaType = mode,
                        mediaBytes = bytes,
                        thumbBase64 = "",
                        extraPhotosJson = "",
                        mimeType = pendingAudioMime,
                        fileName = pendingAudioTitle.ifBlank { "status_audio.m4a" },
                        durationMs = pendingAudioDurationMs,
                        width = 0,
                        height = 0,
                        caption = caption,
                        musicTitle = pendingAudioTitle,
                        privacy = privacy,
                        selectedUids = selectedPrivacyUids,
                        expiration = expiration,
                        mentionedUids = mentionedUids.toList(),
                        mentionedNames = mNames,
                        allowDownload = allowDownload,
                        isOriginalQuality = isOriginalQuality,
                        onProgress = { uploadProgress = it }
                    )
                }
                StatusMediaType.GIF -> {
                    val u = pendingGifUri ?: return@launch run {
                        uploadProgress = null
                        snackbarHostState.showSnackbar("Pick a GIF first")
                    }
                    val data = StatusMediaProcessor.readUriMediaBytes(context, u, "image/gif").getOrElse {
                        uploadProgress = StatusUploadProgress(failed = true, errorMessage = it.localizedMessage)
                        return@launch
                    }
                    statusRepository.postMediaStatus(
                        context = context,
                        profile = profile,
                        contacts = contacts,
                        mediaType = StatusMediaType.GIF,
                        mediaBytes = data.bytes,
                        thumbBase64 = data.thumbBase64,
                        extraPhotosJson = "",
                        mimeType = "image/gif",
                        fileName = data.fileName,
                        durationMs = 0L,
                        width = data.width,
                        height = data.height,
                        caption = caption,
                        musicTitle = "",
                        privacy = privacy,
                        selectedUids = selectedPrivacyUids,
                        expiration = expiration,
                        mentionedUids = mentionedUids.toList(),
                        mentionedNames = mNames,
                        allowDownload = allowDownload,
                        isOriginalQuality = isOriginalQuality,
                        onProgress = { uploadProgress = it }
                    )
                }
            }
            result.onSuccess {
                uploadProgress = null
                onPosted()
            }.onFailure { err ->
                uploadProgress = StatusUploadProgress(
                    label = "Upload failed",
                    failed = true,
                    errorMessage = err.localizedMessage ?: "Failed to post status"
                )
            }
        }
    }

    LiquidGlassBackdrop(isDark = isDark) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("status_creator_back")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = { Text("Create Status", fontWeight = FontWeight.Bold) },
                    actions = {
                        IconButton(
                            onClick = { showPrivacyDialog = true },
                            modifier = Modifier.testTag("status_creator_privacy_btn")
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = "Privacy")
                        }
                        IconButton(
                            onClick = { showExpiryDialog = true },
                            modifier = Modifier.testTag("status_creator_expiry_btn")
                        ) {
                            Icon(Icons.Filled.Schedule, contentDescription = "Expiration")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colors.headerContainer,
                        titleContentColor = colors.onHeaderContainer,
                        navigationIconContentColor = colors.onHeaderContainer,
                        actionIconContentColor = colors.onHeaderContainer
                    )
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Mode switcher row
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = mode == StatusMediaType.TEXT,
                        onClick = { mode = StatusMediaType.TEXT },
                        label = { Text("Text") },
                        leadingIcon = { Icon(Icons.Filled.TextFields, null, Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = mode == StatusMediaType.PHOTO,
                        onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        label = { Text("Photo") },
                        leadingIcon = { Icon(Icons.Filled.PhotoLibrary, null, Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = mode == StatusMediaType.MULTI_PHOTO,
                        onClick = { multiPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        label = { Text("Multi") },
                        leadingIcon = { Icon(Icons.Filled.Collections, null, Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = mode == StatusMediaType.VIDEO,
                        onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                        label = { Text("Video") },
                        leadingIcon = { Icon(Icons.Filled.Videocam, null, Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = mode == StatusMediaType.VOICE,
                        onClick = { mode = StatusMediaType.VOICE },
                        label = { Text("Voice") },
                        leadingIcon = { Icon(Icons.Filled.Mic, null, Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = mode == StatusMediaType.MUSIC,
                        onClick = { audioPicker.launch(arrayOf("audio/*")) },
                        label = { Text("Music") },
                        leadingIcon = { Icon(Icons.Filled.MusicNote, null, Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = mode == StatusMediaType.GIF,
                        onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        label = { Text("GIF") },
                        leadingIcon = { Icon(Icons.Filled.Gif, null, Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                val u = MediaAttachmentHelper.createTempCameraFileUri(context, isVideo = false)
                                pendingCameraUri = u
                                cameraPhotoLauncher.launch(u)
                            } else {
                                cameraPermLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        label = { Text("Camera") },
                        leadingIcon = { Icon(Icons.Filled.CameraAlt, null, Modifier.size(16.dp)) }
                    )
                }

                // Live Preview Stage
                when (mode) {
                    StatusMediaType.TEXT -> {
                        val animScale = if (textAnim == StatusTextAnim.PULSE || textAnim == StatusTextAnim.POP) {
                            val inf = rememberInfiniteTransition(label = "txtAnim")
                            inf.animateFloat(
                                initialValue = 0.94f,
                                targetValue = 1.05f,
                                animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
                                label = "scale"
                            ).value
                        } else 1f

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(290.dp)
                                .clip(RoundedCornerShape(26.dp))
                                .background(Brush.linearGradient(listOf(selectedGradient.startColor, selectedGradient.endColor)))
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val bgModifier = when (textBgStyle) {
                                StatusTextBgStyle.NONE -> Modifier
                                StatusTextBgStyle.FROSTED -> Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White.copy(alpha = 0.24f))
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                StatusTextBgStyle.SOLID_DARK -> Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.Black.copy(alpha = 0.65f))
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                StatusTextBgStyle.SOLID_LIGHT -> Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White.copy(alpha = 0.88f))
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            }
                            Text(
                                text = caption.ifBlank { "Type your status..." },
                                color = if (textBgStyle == StatusTextBgStyle.SOLID_LIGHT) Color(0xFF0F172A) else Color.White,
                                fontSize = fontSizeSp.sp,
                                fontWeight = if (fontStyle == StatusFontStyle.BOLD_DISPLAY) FontWeight.ExtraBold else FontWeight.SemiBold,
                                fontFamily = when (fontStyle) {
                                    StatusFontStyle.SERIF -> FontFamily.Serif
                                    StatusFontStyle.MONO -> FontFamily.Monospace
                                    StatusFontStyle.CURSIVE -> FontFamily.Cursive
                                    else -> FontFamily.SansSerif
                                },
                                textAlign = when (textAlign) {
                                    StatusTextAlign.LEFT -> TextAlign.Start
                                    StatusTextAlign.RIGHT -> TextAlign.End
                                    StatusTextAlign.CENTER -> TextAlign.Center
                                },
                                modifier = bgModifier.scale(animScale)
                            )
                        }

                        // Gradient picker
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusPalette.GRADIENTS.forEach { preset ->
                                val selected = preset.id == selectedGradient.id
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(listOf(preset.startColor, preset.endColor)))
                                        .border(if (selected) 3.dp else 1.dp, if (selected) Color.White else Color.Transparent, CircleShape)
                                        .clickable { selectedGradient = preset },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        // Font & alignment & text bg controls
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StatusFontStyle.entries.forEach { fs ->
                                FilterChip(selected = fontStyle == fs, onClick = { fontStyle = fs }, label = { Text(fs.label) })
                            }
                            StatusTextBgStyle.entries.forEach { bg ->
                                FilterChip(selected = textBgStyle == bg, onClick = { textBgStyle = bg }, label = { Text(bg.label) })
                            }
                            StatusTextAnim.entries.forEach { an ->
                                FilterChip(selected = textAnim == an, onClick = { textAnim = an }, label = { Text(an.label) })
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = {
                                textAlign = when (textAlign) {
                                    StatusTextAlign.CENTER -> StatusTextAlign.LEFT
                                    StatusTextAlign.LEFT -> StatusTextAlign.RIGHT
                                    StatusTextAlign.RIGHT -> StatusTextAlign.CENTER
                                }
                            }) {
                                Icon(
                                    when (textAlign) {
                                        StatusTextAlign.LEFT -> Icons.Filled.FormatAlignLeft
                                        StatusTextAlign.RIGHT -> Icons.Filled.FormatAlignRight
                                        StatusTextAlign.CENTER -> Icons.Filled.FormatAlignCenter
                                    },
                                    contentDescription = "Alignment"
                                )
                            }
                            Text("Size ${fontSizeSp.toInt()}sp", style = MaterialTheme.typography.labelMedium)
                            Slider(
                                value = fontSizeSp,
                                onValueChange = { fontSizeSp = it },
                                valueRange = 16f..42f,
                                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                            )
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            STATUS_EMOJIS.forEach { em ->
                                TextButton(onClick = { caption += em }) { Text(em, fontSize = 20.sp) }
                            }
                        }
                    }

                    StatusMediaType.PHOTO, StatusMediaType.MULTI_PHOTO, StatusMediaType.GIF -> {
                        val bmp = photoBitmap
                        if (bmp != null) {
                            val colorMatrix = remember(editState.filter, editState.brightness, editState.contrast, editState.saturation) {
                                StatusMediaProcessor.buildColorMatrix(
                                    editState.filter, editState.brightness, editState.contrast, editState.saturation
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(editState.cropAspect.ratio ?: 0.85f)
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(Color.Black)
                                    .pointerInput(brushMode, selectedBrushColor) {
                                        if (brushMode) {
                                            detectDragGestures(
                                                onDragStart = { offset ->
                                                    activeStrokePoints = listOf(
                                                        DrawStrokePoint(
                                                            (offset.x / size.width).coerceIn(0f, 1f),
                                                            (offset.y / size.height).coerceIn(0f, 1f)
                                                        )
                                                    )
                                                },
                                                onDrag = { change, _ ->
                                                    change.consume()
                                                    activeStrokePoints = activeStrokePoints + DrawStrokePoint(
                                                        (change.position.x / size.width).coerceIn(0f, 1f),
                                                        (change.position.y / size.height).coerceIn(0f, 1f)
                                                    )
                                                },
                                                onDragEnd = {
                                                    if (activeStrokePoints.size >= 2) {
                                                        editState = editState.copy(
                                                            strokes = editState.strokes + DrawStroke(selectedBrushColor.toArgb(), 4.5f, activeStrokePoints)
                                                        )
                                                        redoStack.clear()
                                                    }
                                                    activeStrokePoints = emptyList()
                                                }
                                            )
                                        }
                                    }
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Status photo preview",
                                    contentScale = ContentScale.Crop,
                                    colorFilter = ColorFilter.colorMatrix(
                                        androidx.compose.ui.graphics.ColorMatrix(colorMatrix.array)
                                    ),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer { rotationZ = editState.rotationDeg }
                                )
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    fun drawStroke(stroke: DrawStroke) {
                                        if (stroke.points.size < 2) return
                                        val path = Path().apply {
                                            moveTo(stroke.points[0].nx * size.width, stroke.points[0].ny * size.height)
                                            for (i in 1 until stroke.points.size) {
                                                lineTo(stroke.points[i].nx * size.width, stroke.points[i].ny * size.height)
                                            }
                                        }
                                        drawPath(
                                            path = path,
                                            color = Color(stroke.colorArgb),
                                            style = Stroke(width = stroke.widthDp * 3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                        )
                                    }
                                    editState.strokes.forEach(::drawStroke)
                                    if (activeStrokePoints.size >= 2) {
                                        drawStroke(DrawStroke(selectedBrushColor.toArgb(), 4.5f, activeStrokePoints))
                                    }
                                }
                                if (editState.overlayEmoji.isNotBlank()) {
                                    Text(editState.overlayEmoji, fontSize = 48.sp, modifier = Modifier.align(Alignment.TopCenter).padding(top = 48.dp))
                                }
                                if (editState.overlayText.isNotBlank()) {
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.58f),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp)
                                    ) {
                                        Text(editState.overlayText, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
                                    }
                                }
                                if (mode == StatusMediaType.MULTI_PHOTO && extraPhotoBase64s.isNotEmpty()) {
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.65f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
                                    ) {
                                        Text("+${extraPhotoBase64s.size} more", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                    }
                                }
                            }

                            // Photo Editing Toolbar
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                IconButton(onClick = { editState = editState.copy(rotationDeg = (editState.rotationDeg + 90f) % 360f) }) {
                                    Icon(Icons.Filled.RotateRight, "Rotate")
                                }
                                IconButton(onClick = {
                                    val next = when (editState.cropAspect) {
                                        StatusCropAspect.FIT -> StatusCropAspect.PORTRAIT_9_16
                                        StatusCropAspect.PORTRAIT_9_16 -> StatusCropAspect.SQUARE
                                        StatusCropAspect.SQUARE -> StatusCropAspect.FIT
                                    }
                                    editState = editState.copy(cropAspect = next)
                                }) {
                                    Icon(Icons.Filled.Crop, "Crop ${editState.cropAspect.label}")
                                }
                                IconButton(onClick = { brushMode = !brushMode }) {
                                    Icon(Icons.Filled.Brush, "Draw", tint = if (brushMode) LiquidGlass.Violet else MaterialTheme.colorScheme.onSurface)
                                }
                                IconButton(onClick = {
                                    overlayTextDraft = editState.overlayText
                                    showOverlayTextDialog = true
                                }) {
                                    Icon(Icons.Filled.TextFields, "Add overlay text")
                                }
                                IconButton(
                                    enabled = editState.strokes.isNotEmpty(),
                                    onClick = {
                                        val last = editState.strokes.lastOrNull() ?: return@IconButton
                                        redoStack.add(last)
                                        editState = editState.copy(strokes = editState.strokes.dropLast(1))
                                    }
                                ) { Icon(Icons.AutoMirrored.Filled.Undo, "Undo") }
                                IconButton(
                                    enabled = redoStack.isNotEmpty(),
                                    onClick = {
                                        val last = redoStack.removeAt(redoStack.lastIndex)
                                        editState = editState.copy(strokes = editState.strokes + last)
                                    }
                                ) { Icon(Icons.AutoMirrored.Filled.Redo, "Redo") }
                            }
                            if (brushMode) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    BRUSH_COLORS.forEach { c ->
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(c)
                                                .border(if (selectedBrushColor == c) 3.dp else 1.dp, LiquidGlass.Violet, CircleShape)
                                                .clickable { selectedBrushColor = c }
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                StatusFilterPreset.entries.forEach { preset ->
                                    FilterChip(
                                        selected = editState.filter == preset,
                                        onClick = { editState = editState.copy(filter = preset) },
                                        label = { Text(preset.label) }
                                    )
                                }
                            }
                            Text("Brightness / Contrast / Saturation", style = MaterialTheme.typography.labelSmall)
                            Slider(value = editState.brightness, onValueChange = { editState = editState.copy(brightness = it) }, valueRange = -0.4f..0.4f)
                            Slider(value = editState.contrast, onValueChange = { editState = editState.copy(contrast = it) }, valueRange = 0.6f..1.6f)
                            Slider(value = editState.saturation, onValueChange = { editState = editState.copy(saturation = it) }, valueRange = 0f..2f)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                STATUS_EMOJIS.forEach { em ->
                                    TextButton(onClick = { editState = editState.copy(overlayEmoji = if (editState.overlayEmoji == em) "" else em) }) {
                                        Text(em, fontSize = 20.sp)
                                    }
                                }
                            }
                        } else {
                            OutlinedButton(
                                onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                modifier = Modifier.fillMaxWidth().height(120.dp)
                            ) {
                                Icon(Icons.Filled.PhotoLibrary, null)
                                Spacer(Modifier.width(8.dp))
                                Text("Select Photo from Gallery")
                            }
                        }
                    }

                    StatusMediaType.VIDEO -> {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = Color.Transparent,
                            modifier = Modifier.fillMaxWidth().liquidGlassSurface(RoundedCornerShape(22.dp), isDark = isDark)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = if (pendingVideoUri != null) "Video selected and ready" else "No video selected",
                                    fontWeight = FontWeight.Bold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }) {
                                        Text("Pick Video")
                                    }
                                    FilterChip(
                                        selected = videoMuted,
                                        onClick = { videoMuted = !videoMuted },
                                        label = { Text(if (videoMuted) "Muted" else "Audio On") },
                                        leadingIcon = { Icon(if (videoMuted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp, null, Modifier.size(16.dp)) }
                                    )
                                    FilterChip(
                                        selected = pendingAudioTitle.isNotBlank(),
                                        onClick = { audioPicker.launch(arrayOf("audio/*")) },
                                        label = { Text(if (pendingAudioTitle.isNotBlank()) "Music Added" else "Add Music") },
                                        leadingIcon = { Icon(Icons.Filled.MusicNote, null, Modifier.size(16.dp)) }
                                    )
                                }
                                Text("Trim range: ${(videoTrimRange.start * 100).toInt()}% – ${(videoTrimRange.endInclusive * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                                RangeSlider(value = videoTrimRange, onValueChange = { videoTrimRange = it }, valueRange = 0f..1f)
                            }
                        }
                    }

                    StatusMediaType.VOICE, StatusMediaType.MUSIC -> {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = Color.Transparent,
                            modifier = Modifier.fillMaxWidth().liquidGlassSurface(RoundedCornerShape(22.dp), isDark = isDark)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (mode == StatusMediaType.MUSIC) Icons.Filled.MusicNote else Icons.Filled.Mic,
                                    contentDescription = null,
                                    tint = LiquidGlass.Violet,
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = pendingAudioTitle.ifBlank {
                                        if (isRecording) "Recording voice status..." else "Record a voice note or pick music"
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(onClick = {
                                        if (isRecording) {
                                            recorder.stopAndPrepare()
                                                .onSuccess { prep ->
                                                    val f = File(prep.localFilePath)
                                                    pendingAudioBytes = if (f.exists()) f.readBytes() else Base64.decode(prep.mediaBase64, Base64.DEFAULT)
                                                    pendingAudioMime = prep.mimeType
                                                    pendingAudioDurationMs = prep.durationMs
                                                    pendingAudioTitle = "Voice Note (${prep.durationMs / 1000}s)"
                                                    mode = StatusMediaType.VOICE
                                                }
                                                .onFailure { scope.launch { snackbarHostState.showSnackbar(it.localizedMessage ?: "Recording failed") } }
                                            isRecording = false
                                        } else {
                                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                                recorder.startRecording().onSuccess { isRecording = true }
                                            } else {
                                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        }
                                    }) {
                                        Icon(if (isRecording) Icons.Filled.Stop else Icons.Filled.Mic, null)
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (isRecording) "Stop" else "Record")
                                    }
                                    OutlinedButton(onClick = { audioPicker.launch(arrayOf("audio/*")) }) {
                                        Icon(Icons.Filled.MusicNote, null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Pick Audio")
                                    }
                                }
                            }
                        }
                    }
                }

                // Caption / Text input
                OutlinedTextField(
                    value = caption,
                    onValueChange = { if (it.length <= 300) caption = it },
                    label = { Text(if (mode == StatusMediaType.TEXT) "Status text" else "Caption (optional)") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("status_creator_caption_input")
                )

                // Quick options row
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(selected = true, onClick = { showPrivacyDialog = true }, label = { Text(privacy.label) }, leadingIcon = { Icon(Icons.Filled.Lock, null, Modifier.size(16.dp)) })
                    FilterChip(selected = true, onClick = { showExpiryDialog = true }, label = { Text(expiration.label) }, leadingIcon = { Icon(Icons.Filled.Schedule, null, Modifier.size(16.dp)) })
                    FilterChip(selected = mentionedUids.isNotEmpty(), onClick = { showMentionDialog = true }, label = { Text("@Mention (${mentionedUids.size})") }, leadingIcon = { Icon(Icons.Filled.AlternateEmail, null, Modifier.size(16.dp)) })
                    FilterChip(selected = allowDownload, onClick = { allowDownload = !allowDownload }, label = { Text(if (allowDownload) "Allow Save" else "No Save") }, leadingIcon = { Icon(Icons.Filled.Download, null, Modifier.size(16.dp)) })
                    FilterChip(selected = isOriginalQuality, onClick = { isOriginalQuality = !isOriginalQuality }, label = { Text(if (isOriginalQuality) "Original" else "Data Saver") })
                }

                // Upload Progress bar with Cancel / Retry
                uploadProgress?.let { prog ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.Transparent,
                        modifier = Modifier.fillMaxWidth().liquidGlassSurface(RoundedCornerShape(16.dp), isDark = isDark)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(prog.errorMessage ?: prog.label, fontWeight = FontWeight.SemiBold, color = if (prog.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                            if (!prog.failed) {
                                LinearProgressIndicator(progress = { prog.fraction.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                                TextButton(onClick = { uploadJob?.cancel(); uploadProgress = null }) { Text("Cancel Upload") }
                            } else {
                                TextButton(onClick = ::submitStatus) { Text("Retry Upload") }
                            }
                        }
                    }
                }

                Button(
                    onClick = ::submitStatus,
                    enabled = uploadProgress == null || uploadProgress?.failed == true,
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("status_creator_post_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Post Status", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showPrivacyDialog) {
        LiquidGlassDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Status Privacy", fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPrivacy.entries.forEach { p ->
                        LiquidGlassOptionRow<StatusPrivacy>(
                            label = p.label,
                            selected = privacy == p,
                            onClick = { privacy = p }
                        )
                    }
                    if (privacy == StatusPrivacy.EXCEPT || privacy == StatusPrivacy.ONLY_SHARE_WITH) {
                        Text("Select friends:", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
                        contacts.forEach { ct ->
                            val checked = ct.contactUid in selectedPrivacyUids
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().clickable {
                                    selectedPrivacyUids = if (checked) selectedPrivacyUids - ct.contactUid else selectedPrivacyUids + ct.contactUid
                                }
                            ) {
                                Checkbox(checked = checked, onCheckedChange = {
                                    selectedPrivacyUids = if (it) selectedPrivacyUids + ct.contactUid else selectedPrivacyUids - ct.contactUid
                                })
                                Text(ct.displayName)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPrivacyDialog = false }) { Text("Done") } }
        )
    }

    if (showExpiryDialog) {
        LiquidGlassDialog(
            onDismissRequest = { showExpiryDialog = false },
            title = { Text("Status Expiration", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusExpiration.entries.forEach { exp ->
                        LiquidGlassOptionRow<StatusExpiration>(label = exp.label, selected = expiration == exp, onClick = { expiration = exp; showExpiryDialog = false })
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showExpiryDialog = false }) { Text("Close") } }
        )
    }

    if (showMentionDialog) {
        LiquidGlassDialog(
            onDismissRequest = { showMentionDialog = false },
            title = { Text("Mention Friends", fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    if (contacts.isEmpty()) Text("No contacts available to mention.")
                    contacts.forEach { ct ->
                        val checked = ct.contactUid in mentionedUids
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable {
                                mentionedUids = if (checked) mentionedUids - ct.contactUid else mentionedUids + ct.contactUid
                            }
                        ) {
                            Checkbox(checked = checked, onCheckedChange = {
                                mentionedUids = if (it) mentionedUids + ct.contactUid else mentionedUids - ct.contactUid
                            })
                            Text("@${ct.displayName}")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMentionDialog = false }) { Text("Done") } }
        )
    }

    if (showOverlayTextDialog) {
        LiquidGlassDialog(
            onDismissRequest = { showOverlayTextDialog = false },
            title = { Text("Photo Overlay Text", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = overlayTextDraft,
                    onValueChange = { if (it.length <= 60) overlayTextDraft = it },
                    label = { Text("Short label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    editState = editState.copy(overlayText = overlayTextDraft.trim())
                    showOverlayTextDialog = false
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { showOverlayTextDialog = false }) { Text("Cancel") } }
        )
    }
}
