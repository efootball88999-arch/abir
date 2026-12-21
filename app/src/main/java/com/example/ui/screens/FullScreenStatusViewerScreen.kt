package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.view.WindowManager
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BartaAccountRepository
import com.example.data.BartaRepository
import com.example.media.MediaAttachmentHelper
import com.example.media.MediaDownloadHelper
import com.example.model.SupportedReactions
import com.example.model.UserProfile
import com.example.reactions.ReactionSoundEngine
import com.example.settings.ReactionSettingsStore
import com.example.status.StatusFontStyle
import com.example.status.StatusItem
import com.example.status.StatusMediaType
import com.example.status.StatusPalette
import com.example.status.StatusRepository
import com.example.status.StatusSettingsStore
import com.example.status.StatusTextAlign
import com.example.status.StatusTextAnim
import com.example.status.StatusTextBgStyle
import com.example.ui.components.BartaAvatar
import com.example.ui.components.LiquidGlassDialog
import com.example.ui.components.LiquidGlassInsetBox
import com.example.ui.components.ReactionAnimationOverlay
import com.example.ui.components.ReactionBurstEvent
import com.example.ui.components.formatTimestampClock
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.io.File

@Composable
fun FullScreenStatusViewerScreen(
    currentUserId: String,
    myProfile: UserProfile?,
    statuses: List<StatusItem>,
    initialIndex: Int,
    firestore: FirebaseFirestore,
    statusRepository: StatusRepository,
    bartaRepository: BartaRepository,
    accountRepository: BartaAccountRepository,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val statusCfg by StatusSettingsStore.config.collectAsStateWithLifecycle()
    val reactionSettings by ReactionSettingsStore.settings.collectAsStateWithLifecycle()

    if (statuses.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    var index by remember { mutableIntStateOf(initialIndex.coerceIn(0, statuses.lastIndex)) }
    val status = statuses[index.coerceIn(0, statuses.lastIndex)]
    val isOwner = status.authorId == currentUserId

    var isPaused by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var progress by remember(status.id) { mutableFloatStateOf(0f) }
    var replyText by remember { mutableStateOf("") }
    var activeBurst by remember { mutableStateOf<ReactionBurstEvent?>(null) }
    var showViewersSheet by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var reportReason by remember { mutableStateOf("Inappropriate content") }
    var localMediaFile by remember(status.id) { mutableStateOf<File?>(null) }
    var mediaLoading by remember(status.id) { mutableStateOf(false) }
    var multiPhotoIndex by remember(status.id) { mutableIntStateOf(0) }

    val viewers by remember(status.id, isOwner) {
        if (isOwner) statusRepository.observeViewers(status.id)
        else kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val reactions by remember(status.id) { statusRepository.observeReactions(status.id) }
        .collectAsStateWithLifecycle(initialValue = emptyList())

    BackHandler(onBack = onDismiss)

    // Apply FLAG_SECURE while viewing statuses if enabled in Status Settings
    DisposableEffect(statusCfg.screenshotProtectionEnabled) {
        val act = context as? Activity
        if (statusCfg.screenshotProtectionEnabled && act != null) {
            act.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            if (statusCfg.screenshotProtectionEnabled && act != null) {
                act.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    // Record view respecting Read Receipts
    LaunchedEffect(status.id) {
        val prof = myProfile ?: return@LaunchedEffect
        statusRepository.recordView(status, prof, sendReadReceipt = statusCfg.readReceiptsEnabled)
    }

    // Load media file if not plain text
    LaunchedEffect(status.id) {
        if (status.typeEnum() != StatusMediaType.TEXT) {
            mediaLoading = true
            localMediaFile = statusRepository.loadMediaToCacheFile(context, status).getOrNull()
            mediaLoading = false
        }
    }

    // Audio player for VOICE / MUSIC statuses
    val audioPlayer = remember(status.id, localMediaFile?.absolutePath) {
        val f = localMediaFile
        if (f != null && (status.typeEnum() == StatusMediaType.VOICE || status.typeEnum() == StatusMediaType.MUSIC)) {
            runCatching {
                MediaPlayer().apply {
                    setDataSource(f.absolutePath)
                    prepare()
                    setVolume(if (isMuted) 0f else 1f, if (isMuted) 0f else 1f)
                    start()
                }
            }.getOrNull()
        } else null
    }
    LaunchedEffect(isMuted, audioPlayer) {
        audioPlayer?.setVolume(if (isMuted) 0f else 1f, if (isMuted) 0f else 1f)
    }
    LaunchedEffect(isPaused, audioPlayer) {
        if (audioPlayer != null) {
            if (isPaused && audioPlayer.isPlaying) runCatching { audioPlayer.pause() }
            else if (!isPaused && !audioPlayer.isPlaying) runCatching { audioPlayer.start() }
        }
    }
    DisposableEffect(audioPlayer) {
        onDispose { runCatching { audioPlayer?.release() } }
    }

    // Auto-advance progress bar
    val durationMs = remember(status.id) {
        when (status.typeEnum()) {
            StatusMediaType.VIDEO, StatusMediaType.VOICE, StatusMediaType.MUSIC ->
                status.mediaDurationMs.coerceIn(4_000L, 60_000L)
            else -> 6_500L
        }
    }
    LaunchedEffect(status.id, isPaused, showViewersSheet, showMoreMenu, showReportDialog) {
        if (isPaused || showViewersSheet || showMoreMenu || showReportDialog) return@LaunchedEffect
        val stepMs = 50L
        while (progress < 1f) {
            delay(stepMs)
            progress += stepMs.toFloat() / durationMs.toFloat()
        }
        if (index < statuses.lastIndex) {
            index++
        } else {
            onDismiss()
        }
    }

    val extraPhotos = remember(status.extraPhotosJson) {
        if (status.extraPhotosJson.isBlank()) emptyList()
        else runCatching {
            val arr = JSONArray(status.extraPhotosJson)
            List(arr.length()) { arr.optString(it) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0E1A))
            .pointerInput(index, statuses.size) {
                detectVerticalDragGestures { _, dragAmount ->
                    if (dragAmount > 35f) onDismiss()
                    else if (dragAmount < -35f && isOwner) showViewersSheet = true
                }
            }
            .pointerInput(index, statuses.size) {
                detectTapGestures(
                    onPress = {
                        isPaused = true
                        tryAwaitRelease()
                        isPaused = false
                    },
                    onTap = { offset ->
                        if (offset.x < size.width * 0.30f) {
                            if (index > 0) index--
                            else progress = 0f
                        } else if (offset.x > size.width * 0.70f) {
                            if (index < statuses.lastIndex) index++
                            else onDismiss()
                        }
                    }
                )
            }
    ) {
        // Content Layer
        when (status.typeEnum()) {
            StatusMediaType.TEXT -> {
                val preset = remember(status.gradientId) { StatusPalette.byId(status.gradientId) }
                val textAnim = remember(status.textAnim) { StatusTextAnim.fromRaw(status.textAnim) }
                val scale = if (textAnim == StatusTextAnim.PULSE || textAnim == StatusTextAnim.POP) {
                    val inf = rememberInfiniteTransition(label = "viewTxtAnim")
                    inf.animateFloat(
                        initialValue = 0.94f,
                        targetValue = 1.05f,
                        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
                        label = "scale"
                    ).value
                } else 1f
                val bgStyle = StatusTextBgStyle.fromRaw(status.textBgStyle)
                val align = StatusTextAlign.fromRaw(status.textAlign)
                val font = StatusFontStyle.fromRaw(status.fontStyle)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(preset.startColor, preset.endColor)))
                        .padding(horizontal = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val mod = when (bgStyle) {
                        StatusTextBgStyle.NONE -> Modifier
                        StatusTextBgStyle.FROSTED -> Modifier.clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.24f)).padding(18.dp)
                        StatusTextBgStyle.SOLID_DARK -> Modifier.clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(alpha = 0.65f)).padding(18.dp)
                        StatusTextBgStyle.SOLID_LIGHT -> Modifier.clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.90f)).padding(18.dp)
                    }
                    Text(
                        text = status.effectiveCaption(),
                        color = if (bgStyle == StatusTextBgStyle.SOLID_LIGHT) Color(0xFF0F172A) else Color.White,
                        fontSize = status.fontSizeSp.coerceIn(16, 44).sp,
                        fontWeight = if (font == StatusFontStyle.BOLD_DISPLAY) FontWeight.ExtraBold else FontWeight.SemiBold,
                        fontFamily = when (font) {
                            StatusFontStyle.SERIF -> FontFamily.Serif
                            StatusFontStyle.MONO -> FontFamily.Monospace
                            StatusFontStyle.CURSIVE -> FontFamily.Cursive
                            else -> FontFamily.SansSerif
                        },
                        textAlign = when (align) {
                            StatusTextAlign.LEFT -> TextAlign.Start
                            StatusTextAlign.RIGHT -> TextAlign.End
                            StatusTextAlign.CENTER -> TextAlign.Center
                        },
                        modifier = mod.scale(scale)
                    )
                }
            }

            StatusMediaType.PHOTO, StatusMediaType.MULTI_PHOTO, StatusMediaType.GIF -> {
                val bmp = remember(localMediaFile?.absolutePath, status.thumbBase64, multiPhotoIndex) {
                    if (multiPhotoIndex > 0 && multiPhotoIndex - 1 < extraPhotos.size) {
                        MediaAttachmentHelper.decodeBase64Bitmap(extraPhotos[multiPhotoIndex - 1])
                    } else {
                        localMediaFile?.let { MediaAttachmentHelper.decodeFileBitmapSafe(it, maxDim = 2000) }
                            ?: if (status.thumbBase64.isNotBlank()) MediaAttachmentHelper.decodeBase64Bitmap(status.thumbBase64) else null
                    }
                }
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = status.effectiveCaption(),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (mediaLoading) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.Center))
                }
                if (extraPhotos.isNotEmpty()) {
                    Row(
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 148.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (i in 0..extraPhotos.size) {
                            Box(
                                modifier = Modifier
                                    .size(if (i == multiPhotoIndex) 10.dp else 7.dp)
                                    .clip(CircleShape)
                                    .background(if (i == multiPhotoIndex) Color.White else Color.White.copy(alpha = 0.4f))
                                    .clickable { multiPhotoIndex = i }
                            )
                        }
                    }
                }
            }

            StatusMediaType.VIDEO -> {
                val f = localMediaFile
                if (f != null) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                setVideoURI(Uri.fromFile(f))
                                setOnPreparedListener { mp ->
                                    mp.isLooping = true
                                    mp.setVolume(if (isMuted) 0f else 1f, if (isMuted) 0f else 1f)
                                    start()
                                }
                            }
                        },
                        update = { vv ->
                            if (isPaused && vv.isPlaying) vv.pause()
                            else if (!isPaused && !vv.isPlaying) vv.start()
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.Center))
                }
            }

            StatusMediaType.VOICE, StatusMediaType.MUSIC -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(Color(0xFF1F223D), Color(0xFF4F46E5), Color(0xFF0E7490)))),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.2f), modifier = Modifier.size(96.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.MusicNote, null, tint = Color.White, modifier = Modifier.size(48.dp))
                            }
                        }
                        Text(
                            text = status.musicTitle.ifBlank { status.effectiveCaption().ifBlank { "Audio Status" } },
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )
                        if (mediaLoading) CircularProgressIndicator(color = Color.White)
                    }
                }
            }
        }

        // Caption & @Mention chips for media statuses
        if (status.typeEnum() != StatusMediaType.TEXT && (status.caption.isNotBlank() || status.mentionedNames.isNotEmpty())) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (isOwner) 104.dp else 132.dp, start = 18.dp, end = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (status.mentionedNames.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        status.mentionedNames.forEach { name ->
                            Surface(color = Color.Black.copy(alpha = 0.55f), shape = RoundedCornerShape(50)) {
                                Text("@$name", color = Color(0xFF5EEAD4), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                            }
                        }
                    }
                }
                if (status.caption.isNotBlank()) {
                    Surface(color = Color.Black.copy(alpha = 0.52f), shape = RoundedCornerShape(14.dp)) {
                        Text(status.caption, color = Color.White, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
                    }
                }
            }
        }

        // Top Progress Bars & Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                statuses.forEachIndexed { idx, _ ->
                    val segProgress = when {
                        idx < index -> 1f
                        idx == index -> progress.coerceIn(0f, 1f)
                        else -> 0f
                    }
                    LinearProgressIndicator(
                        progress = { segProgress },
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.3f),
                        modifier = Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(4.dp))
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                BartaAvatar(name = status.authorName, colorHex = status.authorAvatarColor, photoBase64 = status.authorPhotoBase64, size = 40.dp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(status.authorName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(formatTimestampClock(status.createdAt), color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp)
                }
                IconButton(onClick = { isPaused = !isPaused }) {
                    Icon(if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause, "Pause/Resume", tint = Color.White)
                }
                if (status.typeEnum() in listOf(StatusMediaType.VIDEO, StatusMediaType.VOICE, StatusMediaType.MUSIC)) {
                    IconButton(onClick = { isMuted = !isMuted }) {
                        Icon(if (isMuted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp, "Mute", tint = Color.White)
                    }
                }
                IconButton(onClick = { showMoreMenu = true }) {
                    Icon(Icons.Filled.MoreVert, "More", tint = Color.White)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("status_viewer_close")) {
                    Icon(Icons.Filled.Close, "Close", tint = Color.White)
                }
            }
        }

        // Bottom Owner Controls OR Viewer Reactions & Reply
        if (isOwner) {
            Surface(
                onClick = { showViewersSheet = true },
                color = Color.Black.copy(alpha = 0.56f),
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 18.dp)
                    .testTag("status_owner_viewers_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Visibility, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Text("${viewers.size} views • ${reactions.size} reactions", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Emoji Reaction Bar with synchronized Animation + ReactionSoundEngine
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    SupportedReactions.PRIMARY.forEach { emoji ->
                        TextButton(
                            onClick = {
                                activeBurst = ReactionBurstEvent(emoji = emoji)
                                ReactionSoundEngine.playReactionSound(emoji, reactionSettings, forcePreview = true)
                                val prof = myProfile ?: return@TextButton
                                scope.launch {
                                    statusRepository.setReaction(status, prof, emoji)
                                }
                            },
                            modifier = Modifier.testTag("status_react_$emoji")
                        ) {
                            Text(emoji, fontSize = 22.sp)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = replyText,
                        onValueChange = { replyText = it },
                        placeholder = { Text("Reply to ${status.authorName}...", color = Color.White.copy(alpha = 0.7f)) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color.White.copy(alpha = 0.8f),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.4f)
                        ),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f).testTag("status_reply_input")
                    )
                    Surface(
                        onClick = {
                            val txt = replyText.trim()
                            val prof = myProfile ?: return@Surface
                            if (txt.isEmpty()) return@Surface
                            scope.launch {
                                statusRepository.replyToStatus(bartaRepository, prof, status, txt)
                                    .onSuccess {
                                        replyText = ""
                                        snackbarHostState.showSnackbar("Reply sent to chat")
                                    }
                                    .onFailure {
                                        snackbarHostState.showSnackbar(it.localizedMessage ?: "Reply failed")
                                    }
                            }
                        },
                        shape = CircleShape,
                        color = Color(0xFF745AF6),
                        modifier = Modifier.size(48.dp).testTag("status_reply_send")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Filled.Send, "Send reply", tint = Color.White)
                        }
                    }
                }
            }
        }

        // Synchronized Animated Emoji Reaction Overlay
        ReactionAnimationOverlay(
            event = activeBurst,
            settings = reactionSettings,
            onFinished = { activeBurst = null },
            modifier = Modifier.fillMaxSize()
        )

        SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 64.dp))
    }

    // Owner Viewers & Reactions Glossy Sheet Dialog
    if (showViewersSheet) {
        LiquidGlassDialog(
            onDismissRequest = { showViewersSheet = false },
            title = { Text("Viewed by (${viewers.size})", fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(modifier = Modifier.height(280.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (viewers.isEmpty() && reactions.isEmpty()) {
                        item { Text("No views or reactions yet.") }
                    }
                    items(viewers, key = { "v_${it.viewerUid}" }) { v ->
                        val reactionEmoji = reactions.firstOrNull { it.reactorUid == v.viewerUid }?.emoji.orEmpty()
                        LiquidGlassInsetBox {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                BartaAvatar(name = v.viewerName, colorHex = v.viewerColorHex, photoBase64 = v.viewerPhotoBase64, size = 38.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(v.viewerName, fontWeight = FontWeight.SemiBold)
                                    Text(formatTimestampClock(v.viewedAt), style = MaterialTheme.typography.labelSmall)
                                }
                                if (reactionEmoji.isNotBlank()) Text(reactionEmoji, fontSize = 20.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showViewersSheet = false }) { Text("Close") } }
        )
    }

    // More Actions Glossy Pop-up
    if (showMoreMenu) {
        LiquidGlassDialog(
            onDismissRequest = { showMoreMenu = false },
            title = { Text("Status Options", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (status.allowDownload && localMediaFile != null) {
                        TextButton(onClick = {
                            showMoreMenu = false
                            scope.launch {
                                statusRepository.saveStatusToGallery(context, status)
                                    .onSuccess { snackbarHostState.showSnackbar(it) }
                                    .onFailure { snackbarHostState.showSnackbar(it.localizedMessage ?: "Download failed") }
                            }
                        }) { Icon(Icons.Filled.Download, null); Spacer(Modifier.width(8.dp)); Text("Download") }
                    }
                    TextButton(onClick = {
                        showMoreMenu = false
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "${status.authorName} on PipVoice Status: ${status.effectiveCaption()}")
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Status"))
                    }) { Icon(Icons.Filled.Share, null); Spacer(Modifier.width(8.dp)); Text("Share / Forward") }
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString("pipvoice://status/${status.id}"))
                        showMoreMenu = false
                        scope.launch { snackbarHostState.showSnackbar("Status link copied") }
                    }) { Icon(Icons.Filled.ContentCopy, null); Spacer(Modifier.width(8.dp)); Text("Copy Link") }
                    if (isOwner) {
                        TextButton(onClick = {
                            showMoreMenu = false
                            scope.launch {
                                statusRepository.setHighlighted(status.id, !status.isHighlighted)
                                snackbarHostState.showSnackbar(if (status.isHighlighted) "Removed from Highlights" else "Pinned to Profile Highlights!")
                            }
                        }) { Icon(Icons.Filled.PushPin, null); Spacer(Modifier.width(8.dp)); Text(if (status.isHighlighted) "Unpin Highlight" else "Pin to Profile Highlights") }
                        TextButton(onClick = {
                            showMoreMenu = false
                            scope.launch {
                                statusRepository.setArchived(status.id, !status.isArchived)
                                snackbarHostState.showSnackbar(if (status.isArchived) "Unarchived" else "Moved to Archive")
                            }
                        }) { Icon(Icons.Filled.Archive, null); Spacer(Modifier.width(8.dp)); Text(if (status.isArchived) "Unarchive" else "Archive Status") }
                        TextButton(onClick = {
                            showMoreMenu = false
                            scope.launch {
                                statusRepository.deleteStatus(status.id)
                                onDismiss()
                            }
                        }) { Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error); Spacer(Modifier.width(8.dp)); Text("Delete Status", color = MaterialTheme.colorScheme.error) }
                    } else {
                        TextButton(onClick = {
                            showMoreMenu = false
                            StatusSettingsStore.update(context, firestore, currentUserId) {
                                it.copy(mutedUserIds = it.mutedUserIds + status.authorId)
                            }
                            scope.launch { snackbarHostState.showSnackbar("Muted ${status.authorName}'s statuses") }
                        }) { Icon(Icons.Filled.VolumeOff, null); Spacer(Modifier.width(8.dp)); Text("Mute ${status.authorName}") }
                        TextButton(onClick = { showMoreMenu = false; showReportDialog = true }) {
                            Icon(Icons.Filled.Flag, null, tint = MaterialTheme.colorScheme.error); Spacer(Modifier.width(8.dp)); Text("Report Status", color = MaterialTheme.colorScheme.error)
                        }
                        TextButton(onClick = {
                            showMoreMenu = false
                            scope.launch {
                                accountRepository.blockOrRestrictUser(
                                    targetUid = status.authorId,
                                    displayName = status.authorName,
                                    handle = "",
                                    avatarColorHex = status.authorAvatarColor,
                                    restrictedOnly = false
                                )
                                snackbarHostState.showSnackbar("Blocked ${status.authorName}")
                                onDismiss()
                            }
                        }) { Text("Block ${status.authorName}", color = MaterialTheme.colorScheme.error) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMoreMenu = false }) { Text("Close") } }
        )
    }

    if (showReportDialog) {
        LiquidGlassDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("Report Status", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = reportReason,
                    onValueChange = { reportReason = it },
                    label = { Text("Reason") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showReportDialog = false
                    scope.launch {
                        statusRepository.reportStatus(status, reportReason)
                        snackbarHostState.showSnackbar("Report submitted")
                    }
                }) { Text("Submit") }
            },
            dismissButton = { TextButton(onClick = { showReportDialog = false }) { Text("Cancel") } }
        )
    }
}
