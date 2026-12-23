package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import android.widget.Toast
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.call.CallSpeechCapture
import com.example.call.CallTtsSpeaker
import com.example.call.FirestoreMediaRelay
import com.example.call.MediaTransportState
import com.example.call.WebRtcCallEngine
import com.example.model.CallKind
import com.example.model.CallSession
import com.example.model.CallStatus
import com.example.model.UiState
import com.example.settings.AppSettingsStore
import com.example.settings.PrivacySecurityStore
import com.example.settings.TranslateLanguage
import com.example.settings.VideoCallResolution
import com.example.ui.components.BartaAvatar
import com.example.ui.components.CameraXPreviewAndRelaySurface
import com.example.ui.components.WebRtcVideoSurface
import com.example.viewmodel.CallViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.webrtc.VideoTrack
import kotlin.math.roundToInt

@Composable
fun CallScreen(
    currentUserId: String,
    viewModel: CallViewModel,
    availableContacts: List<Pair<String, String>> = emptyList(),
    isInPipMode: Boolean = false,
    isMinimized: Boolean = false,
    onMinimize: () -> Unit = {},
    onExpand: () -> Unit = {},
    onCallFinished: () -> Unit
) {
    val context = LocalContext.current
    val callState by viewModel.callState.collectAsStateWithLifecycle()
    val elapsedSeconds by viewModel.elapsedSeconds.collectAsStateWithLifecycle()
    val isSpeakerOn by viewModel.isSpeakerOn.collectAsStateWithLifecycle()
    val isFrontCamera by viewModel.isFrontCamera.collectAsStateWithLifecycle()
    val remoteRelayFrame by viewModel.remoteRelayFrame.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasCameraPermission = result[Manifest.permission.CAMERA] ?: hasCameraPermission
        hasMicPermission = result[Manifest.permission.RECORD_AUDIO] ?: hasMicPermission
    }

    LaunchedEffect(Unit) {
        val needed = mutableListOf<String>()
        if (!hasMicPermission) needed.add(Manifest.permission.RECORD_AUDIO)
        if (!hasCameraPermission) needed.add(Manifest.permission.CAMERA)
        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    val dataUsage by viewModel.dataUsage.collectAsStateWithLifecycle()
    val appSettingsGlobal by AppSettingsStore.settings.collectAsStateWithLifecycle()
    var showDataReportDialog by remember { mutableStateOf(false) }
    var finishDispatched by remember { mutableStateOf(false) }

    val activeSession = (callState as? UiState.Success)?.data
    val isTerminal = activeSession?.status in listOf(
        CallStatus.ENDED.raw,
        CallStatus.DECLINED.raw,
        CallStatus.MISSED.raw
    )

    val latestActiveSession by rememberUpdatedState(activeSession)
    val latestElapsedSeconds by rememberUpdatedState(elapsedSeconds)
    val latestDataUsage by rememberUpdatedState(dataUsage)
    val latestShowDataUsage by rememberUpdatedState(appSettingsGlobal.showCallDataUsage)

    fun handleCallComplete() {
        if (finishDispatched) return
        val shouldShowReport = latestActiveSession?.kind() == CallKind.VIDEO &&
            latestShowDataUsage &&
            (latestElapsedSeconds > 0 || latestDataUsage.totalBytes > 0L)
        finishDispatched = true
        if (shouldShowReport) {
            showDataReportDialog = true
        } else {
            onCallFinished()
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.callFinished.collect {
            handleCallComplete()
        }
    }

    LaunchedEffect(isTerminal) {
        if (isTerminal) {
            viewModel.stopObservingRelayVideo()
            if (!finishDispatched) {
                delay(900L)
                handleCallComplete()
            }
        }
    }

    if (showDataReportDialog) {
        val mins = elapsedSeconds / 60
        val secs = elapsedSeconds % 60
        val isSecretReport = activeSession?.chatId?.startsWith(com.example.data.BartaRepository.SECRET_CALL_CHAT_PREFIX) == true
        AlertDialog(
            onDismissRequest = {
                showDataReportDialog = false
                onCallFinished()
            },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            title = {
                Text(
                    text = if (isSecretReport) "Private Call Data Report" else "Video Call Data Report",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total Used", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = com.example.viewmodel.CallDataUsage.formatMb(dataUsage.totalBytes),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("↑ Uploaded", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(com.example.viewmodel.CallDataUsage.formatMb(dataUsage.uploadBytes), fontWeight = FontWeight.SemiBold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("↓ Downloaded", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(com.example.viewmodel.CallDataUsage.formatMb(dataUsage.downloadBytes), fontWeight = FontWeight.SemiBold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Duration", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(String.format(java.util.Locale.US, "%d:%02d", mins, secs), fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDataReportDialog = false
                        onCallFinished()
                    },
                    modifier = Modifier.testTag("call_data_report_done_btn")
                ) {
                    Text("Done")
                }
            }
        )
    }

    BackHandler(enabled = !isMinimized && !isInPipMode) {
        val status = activeSession?.status
        if (status == CallStatus.CONNECTED.raw || status == CallStatus.RINGING.raw) {
            onMinimize()
        } else {
            viewModel.endCall()
        }
    }

    // Proper communication audio focus & speaker/earpiece routing (API 24..37)
    // Uses MAY_DUCK so TextToSpeech translated voice is never silenced during audio calls.
    DisposableEffect(isSpeakerOn) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        var focusRequest: AudioFocusRequest? = null
        try {
            if (audioManager != null) {
                audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val attrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                    val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                        .setAudioAttributes(attrs)
                        .build()
                    focusRequest = req
                    audioManager.requestAudioFocus(req)
                } else {
                    @Suppress("DEPRECATION")
                    audioManager.requestAudioFocus(
                        null,
                        AudioManager.STREAM_VOICE_CALL,
                        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                    )
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val desiredType = if (isSpeakerOn) {
                        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                    } else {
                        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                    }
                    val targetDevice = audioManager.availableCommunicationDevices
                        .firstOrNull { it.type == desiredType }
                    if (targetDevice != null) {
                        audioManager.setCommunicationDevice(targetDevice)
                    } else if (!isSpeakerOn) {
                        audioManager.clearCommunicationDevice()
                    }
                } else {
                    @Suppress("DEPRECATION")
                    audioManager.isSpeakerphoneOn = isSpeakerOn
                }
            }
        } catch (_: Exception) {
        }
        onDispose {
            try {
                if (audioManager != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        audioManager.clearCommunicationDevice()
                    } else {
                        @Suppress("DEPRECATION")
                        audioManager.isSpeakerphoneOn = false
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusRequest != null) {
                        audioManager.abandonAudioFocusRequest(focusRequest)
                    } else {
                        @Suppress("DEPRECATION")
                        audioManager.abandonAudioFocus(null)
                    }
                    audioManager.mode = AudioManager.MODE_NORMAL
                }
            } catch (_: Exception) {
            }
        }
    }

    // Ringtone for incoming ringing call
    val isIncomingRinging = activeSession != null &&
        activeSession.calleeId == currentUserId &&
        activeSession.callerId != currentUserId &&
        activeSession.status == CallStatus.RINGING.raw

    DisposableEffect(isIncomingRinging) {
        val ringtone = if (isIncomingRinging) {
            try {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                RingtoneManager.getRingtone(context, uri)?.apply { play() }
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
        onDispose {
            try {
                ringtone?.stop()
            } catch (_: Exception) {
            }
        }
    }

    val hideUiForMinimize = isMinimized && !isInPipMode
    val isMinimizedVideoPiP = hideUiForMinimize && activeSession?.kind() == CallKind.VIDEO
    Surface(
        modifier = when {
            isMinimizedVideoPiP -> Modifier.fillMaxSize()
            hideUiForMinimize -> Modifier.size(0.dp)
            else -> Modifier.fillMaxSize()
        },
        color = if (isMinimizedVideoPiP) Color.Transparent else Color(0xFF0E0D24)
    ) {
        when (val state = callState) {
            is UiState.Loading -> if (!isMinimizedVideoPiP) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
            is UiState.Error -> if (!isMinimizedVideoPiP) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = state.message,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = onCallFinished) {
                            Text(stringResource(R.string.action_back))
                        }
                    }
                }
            }
            is UiState.Success -> {
                val call = state.data
                if (call == null) {
                    if (!isMinimizedVideoPiP) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Button(onClick = onCallFinished) {
                                Text(stringResource(R.string.action_back))
                            }
                        }
                    }
                } else {
                    ActiveCallContent(
                        call = call,
                        currentUserId = currentUserId,
                        elapsedSeconds = elapsedSeconds,
                        isSpeakerOn = isSpeakerOn,
                        isFrontCamera = isFrontCamera,
                        hasCameraPermission = hasCameraPermission,
                        hasMicPermission = hasMicPermission,
                        remoteRelayFrame = remoteRelayFrame,
                        viewModel = viewModel,
                        availableContacts = availableContacts,
                        isInPipMode = isInPipMode,
                        isMinimized = isMinimized,
                        onMinimize = onMinimize,
                        onExpand = onExpand,
                        onRequestPermissions = {
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.CAMERA,
                                    Manifest.permission.RECORD_AUDIO
                                )
                            )
                        },
                        onAccept = viewModel::acceptCall,
                        onDecline = viewModel::declineCall,
                        onEndCall = viewModel::endCall,
                        onToggleMute = viewModel::toggleMute,
                        onToggleVideo = viewModel::toggleVideo,
                        onToggleSpeaker = viewModel::toggleSpeaker,
                        onFlipCamera = viewModel::flipCamera
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveCallContent(
    call: CallSession,
    currentUserId: String,
    elapsedSeconds: Int,
    isSpeakerOn: Boolean,
    isFrontCamera: Boolean,
    hasCameraPermission: Boolean,
    hasMicPermission: Boolean,
    remoteRelayFrame: Bitmap?,
    viewModel: CallViewModel,
    availableContacts: List<Pair<String, String>>,
    isInPipMode: Boolean,
    isMinimized: Boolean,
    onMinimize: () -> Unit,
    onExpand: () -> Unit,
    onRequestPermissions: () -> Unit,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onEndCall: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleVideo: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onFlipCamera: () -> Unit
) {
    val context = LocalContext.current
    val appSettings by AppSettingsStore.settings.collectAsStateWithLifecycle()
    var showAddParticipantDialog by remember { mutableStateOf(false) }
    val isCaller = call.callerId == currentUserId
    val myRole = if (isCaller) "caller" else "callee"
    val peerRole = if (isCaller) "callee" else "caller"
    val isIncomingRinging = !isCaller && call.status == CallStatus.RINGING.raw
    val localMuted = if (isCaller) call.callerMuted else call.calleeMuted
    val peerMuted = if (isCaller) call.calleeMuted else call.callerMuted
    val localVideoOn = if (isCaller) call.callerVideoOn else call.calleeVideoOn
    val peerVideoOn = if (isCaller) call.calleeVideoOn else call.callerVideoOn
    val isVideoCall = call.kind() == CallKind.VIDEO
    val isCallConnected = call.status == CallStatus.CONNECTED.raw
    val isSelfCall = call.isSelfCall()
    val isTwoPartyConnected = isCallConnected && !isSelfCall
    val isRelayMode = call.mediaMode == "relay"

    // Clean fullscreen video call mode: zero text overlays, only remote video + movable/resizable PiP
    val isCleanVideoMode = isTwoPartyConnected && isVideoCall && !isIncomingRinging
    var showVideoControls by remember { mutableStateOf(false) }
    var showResolutionDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    val privacyConfig by PrivacySecurityStore.config.collectAsStateWithLifecycle()
    val myProtected = call.isPrivacyProtectedBy(currentUserId)
    val peerProtected = call.memberUids.any { it != currentUserId && call.isPrivacyProtectedBy(it) }
    val anyProtected = call.isPrivacyProtected()
    var hasSyncedInitialPrivacy by remember(call.id) { mutableStateOf(false) }

    LaunchedEffect(call.id, isVideoCall, isCallConnected) {
        if (isVideoCall && isCallConnected && !hasSyncedInitialPrivacy) {
            hasSyncedInitialPrivacy = true
            if (privacyConfig.videoCallScreenshotProtectionEnabled && !myProtected) {
                viewModel.setPrivacyProtection(true)
            }
        }
    }

    LaunchedEffect(isCleanVideoMode) {
        if (isCleanVideoMode) {
            showVideoControls = false
        }
    }
    LaunchedEffect(showVideoControls, isCleanVideoMode, showResolutionDialog, showPrivacyDialog) {
        if (isCleanVideoMode && showVideoControls && !showResolutionDialog && !showPrivacyDialog) {
            delay(3500L)
            showVideoControls = false
        }
    }

    // Video call resolution state (Auto / 1080p / 360p)
    var selectedResolution by remember { mutableStateOf(appSettings.videoResolution) }
    LaunchedEffect(appSettings.videoResolution) {
        selectedResolution = appSettings.videoResolution
    }

    // Audio call Live Voice Translation state
    val isTranslating by viewModel.isTranslating.collectAsStateWithLifecycle()
    val translationError by viewModel.translationError.collectAsStateWithLifecycle()
    var translateEnabled by remember { mutableStateOf(appSettings.liveTranslateEnabled) }
    var speakLang by remember { mutableStateOf(appSettings.translateSpeakLang) }
    var hearLang by remember { mutableStateOf(appSettings.translateHearLang) }
    var isListeningSpeech by remember { mutableStateOf(false) }
    var speechError by remember { mutableStateOf<String?>(null) }
    var lastLocalUtterance by remember { mutableStateOf("") }
    var lastLocalTranslated by remember { mutableStateOf("") }
    var lastPeerTranslated by remember { mutableStateOf("") }
    var lastPeerSender by remember { mutableStateOf("") }

    val ttsSpeaker = remember(context) { CallTtsSpeaker(context) }
    DisposableEffect(ttsSpeaker) {
        onDispose { ttsSpeaker.release() }
    }

    val latestSpeakLang by rememberUpdatedState(speakLang)
    val latestHearLang by rememberUpdatedState(hearLang)
    DisposableEffect(
        isTwoPartyConnected,
        isVideoCall,
        translateEnabled,
        hasMicPermission,
        localMuted,
        speakLang
    ) {
        if (!isTwoPartyConnected || isVideoCall || !translateEnabled || !hasMicPermission || localMuted) {
            isListeningSpeech = false
            return@DisposableEffect onDispose {}
        }
        speechError = null
        val capture = CallSpeechCapture(
            context = context,
            onResult = { spoken ->
                lastLocalUtterance = spoken
                speechError = null
                viewModel.translateAndSendUtterance(
                    text = spoken,
                    sourceLang = latestSpeakLang,
                    targetLang = latestHearLang
                )
            },
            onListeningChanged = { listening -> isListeningSpeech = listening },
            onError = { err -> speechError = err }
        )
        capture.start(speakLang.bcp47)
        onDispose {
            capture.stop()
            isListeningSpeech = false
        }
    }

    LaunchedEffect(call.id, isTwoPartyConnected, isVideoCall) {
        if (!isTwoPartyConnected || isVideoCall) return@LaunchedEffect
        val seenIds = mutableSetOf<String>()
        var initialLoaded = false
        try {
            viewModel.observeCallTranslations().collect { items ->
                if (!initialLoaded) {
                    items.forEach { seenIds.add(it.id) }
                    initialLoaded = true
                    return@collect
                }
                items.sortedBy { it.createdAt?.toDate()?.time ?: 0L }.forEach { item ->
                    if (seenIds.add(item.id)) {
                        if (item.senderId == currentUserId) {
                            lastLocalTranslated = item.translatedText
                        } else {
                            lastPeerSender = item.senderName
                            lastPeerTranslated = item.translatedText
                            ttsSpeaker.speak(item.translatedText, item.targetLang)
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.w("CallScreen", "Translation observe error", t)
        }
    }

    val latestCall by rememberUpdatedState(call)
    val latestHasMic by rememberUpdatedState(hasMicPermission)
    val latestHasCam by rememberUpdatedState(hasCameraPermission)
    val latestLocalMuted by rememberUpdatedState(localMuted)
    val latestLocalVideoOn by rememberUpdatedState(localVideoOn)
    val latestResolution by rememberUpdatedState(selectedResolution)

    // --- 1. Primary Transport: WebRTC P2P Engine ---
    var webrtcEngine by remember { mutableStateOf<WebRtcCallEngine?>(null) }
    var webrtcState by remember { mutableStateOf(MediaTransportState.IDLE) }

    DisposableEffect(call.id, isTwoPartyConnected, isRelayMode, isVideoCall) {
        if (!isTwoPartyConnected || isRelayMode) {
            webrtcEngine = null
            webrtcState = MediaTransportState.IDLE
            return@DisposableEffect onDispose {}
        }

        val engine = WebRtcCallEngine(
            context = context,
            isVideoCall = isVideoCall,
            isCaller = isCaller,
            initialResolution = latestResolution,
            onLocalOffer = { sdp -> viewModel.sendOfferSdp(sdp) },
            onLocalAnswer = { sdp -> viewModel.sendAnswerSdp(sdp) },
            onLocalIceCandidate = { cand ->
                viewModel.sendIceCandidate(
                    memberUids = latestCall.memberUids,
                    role = myRole,
                    sdpMid = cand.sdpMid ?: "0",
                    sdpMLineIndex = cand.sdpMLineIndex,
                    candidate = cand.sdp
                )
            },
            onConnectionStateChanged = { next ->
                if (next == MediaTransportState.FAILED) {
                    viewModel.switchToRelayMode()
                }
            }
        )
        webrtcEngine = engine
        val started = engine.start(
            hasMicPermission = latestHasMic && !latestLocalMuted,
            hasCameraPermission = latestHasCam && latestLocalVideoOn
        )
        if (!started) {
            viewModel.switchToRelayMode()
        }

        onDispose {
            webrtcEngine = null
            webrtcState = MediaTransportState.IDLE
            engine.release()
        }
    }

    LaunchedEffect(webrtcEngine, selectedResolution) {
        webrtcEngine?.applyVideoResolution(selectedResolution)
    }

    var localRtcTrack by remember { mutableStateOf<VideoTrack?>(null) }
    var remoteRtcTrack by remember { mutableStateOf<VideoTrack?>(null) }
    var videoQualityLabel by remember { mutableStateOf(selectedResolution.label) }

    LaunchedEffect(webrtcEngine) {
        val engine = webrtcEngine
        if (engine == null) {
            localRtcTrack = null
            return@LaunchedEffect
        }
        engine.localVideoTrack.collect { localRtcTrack = it }
    }
    LaunchedEffect(webrtcEngine) {
        val engine = webrtcEngine
        if (engine == null) {
            remoteRtcTrack = null
            return@LaunchedEffect
        }
        engine.remoteVideoTrack.collect { remoteRtcTrack = it }
    }
    LaunchedEffect(webrtcEngine) {
        val engine = webrtcEngine
        if (engine == null) {
            webrtcState = MediaTransportState.IDLE
            return@LaunchedEffect
        }
        engine.transportState.collect { webrtcState = it }
    }
    LaunchedEffect(webrtcEngine) {
        val engine = webrtcEngine ?: return@LaunchedEffect
        engine.videoQualityLabel.collect { videoQualityLabel = it }
    }

    // Poll real-time WebRTC RTP data usage every 1 second during video/audio calls
    val liveDataUsage by viewModel.dataUsage.collectAsStateWithLifecycle()
    var expandDataHud by remember { mutableStateOf(false) }
    LaunchedEffect(webrtcEngine, isCallConnected) {
        val engine = webrtcEngine ?: return@LaunchedEffect
        while (isActive && isCallConnected) {
            runCatching {
                engine.queryDataUsageBytes { up, down ->
                    viewModel.updateWebRtcDataUsage(up, down)
                }
            }
            delay(1000L)
        }
    }

    // Apply WebRTC signaling messages (offer / answer)
    LaunchedEffect(webrtcEngine, call.offerSdp, call.answerSdp) {
        val engine = webrtcEngine ?: return@LaunchedEffect
        if (!isCaller && call.offerSdp.isNotBlank()) {
            engine.onRemoteOfferReceived(call.offerSdp)
        }
        if (isCaller && call.answerSdp.isNotBlank()) {
            engine.onRemoteAnswerReceived(call.answerSdp)
        }
    }

    // Observe remote WebRTC ICE candidates
    LaunchedEffect(webrtcEngine, call.id) {
        val engine = webrtcEngine ?: return@LaunchedEffect
        try {
            viewModel.observeIceCandidates().collect { candidates ->
                candidates.forEach { cand ->
                    if (cand.role != myRole && cand.candidate.isNotBlank()) {
                        engine.addRemoteIceCandidate(
                            sdpMid = cand.sdpMid,
                            sdpMLineIndex = cand.sdpMLineIndex,
                            candidateSdp = cand.candidate
                        )
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.w("CallScreen", "ICE observe error", t)
        }
    }

    // Sync local mute, camera enable, and front/rear camera changes into WebRTC
    LaunchedEffect(webrtcEngine, localMuted, hasMicPermission) {
        webrtcEngine?.setAudioEnabled(hasMicPermission && !localMuted)
    }
    LaunchedEffect(webrtcEngine, localVideoOn, hasCameraPermission) {
        webrtcEngine?.setVideoEnabled(localVideoOn, hasCameraPermission)
    }
    LaunchedEffect(webrtcEngine, isFrontCamera) {
        webrtcEngine?.setFrontCamera(isFrontCamera)
    }

    // Auto-fallback to Firestore Real-Time Media Relay if WebRTC STUN cannot connect in 6.5s
    LaunchedEffect(webrtcEngine, isTwoPartyConnected, isRelayMode) {
        if (webrtcEngine != null && isTwoPartyConnected && !isRelayMode) {
            delay(6500L)
            if (webrtcState != MediaTransportState.CONNECTED) {
                viewModel.switchToRelayMode()
            }
        }
    }

    // --- 2. Fallback Transport: Firestore Real-Time Media Relay (Audio + Video) ---
    val isRelayActive = isTwoPartyConnected && isRelayMode
    var micLevel by remember { mutableFloatStateOf(0f) }

    // Observe peer video frames in relay mode
    DisposableEffect(isRelayActive, isVideoCall, peerRole) {
        if (isRelayActive && isVideoCall) {
            viewModel.startObservingRelayVideo(peerRole)
        } else {
            viewModel.stopObservingRelayVideo()
        }
        onDispose {
            viewModel.stopObservingRelayVideo()
        }
    }

    // Relay Audio Tx (yield mic to SpeechRecognizer when Live Translate is ON during an audio call)
    val shouldRunLocalAudioRecord = hasMicPermission && !localMuted &&
        !(translateEnabled && !isVideoCall && isTwoPartyConnected) && (
        isRelayActive ||
            (call.status == CallStatus.RINGING.raw && !isTwoPartyConnected) ||
            (isSelfCall && isCallConnected)
        )

    LaunchedEffect(shouldRunLocalAudioRecord, isRelayActive) {
        if (!shouldRunLocalAudioRecord) {
            micLevel = 0f
            return@LaunchedEffect
        }
        withContext(Dispatchers.IO) {
            val created = FirestoreMediaRelay.createVoiceRecorder() ?: return@withContext
            val recorder = created.first
            val effects = created.second
            var sentWarmup = false
            try {
                recorder.startRecording()
                val chunkBuf = ShortArray(FirestoreMediaRelay.AUDIO_CHUNK_SAMPLES)
                while (isActive) {
                    var filled = 0
                    while (filled < chunkBuf.size && isActive) {
                        val read = recorder.read(chunkBuf, filled, chunkBuf.size - filled)
                        if (read <= 0) break
                        filled += read
                    }
                    if (filled <= 0) {
                        delay(40L)
                        continue
                    }
                    val rms = FirestoreMediaRelay.computeRmsNormalized(chunkBuf, filled)
                    micLevel = rms

                    if (isRelayActive && !latestLocalMuted && (rms > 0.006f || !sentWarmup)) {
                        sentWarmup = true
                        val encoded = FirestoreMediaRelay.encodePcm16ToMuLawBase64(chunkBuf, filled)
                        viewModel.sendRelayAudioChunk(
                            role = myRole,
                            memberUids = latestCall.memberUids,
                            audioBase64 = encoded,
                            sampleRate = FirestoreMediaRelay.AUDIO_SAMPLE_RATE
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w("CallScreen", "Relay AudioRecord error", t)
            } finally {
                try {
                    recorder.stop()
                } catch (_: Throwable) {
                }
                try {
                    recorder.release()
                } catch (_: Throwable) {
                }
                effects.forEach { effect ->
                    try {
                        effect.close()
                    } catch (_: Throwable) {
                    }
                }
                micLevel = 0f
            }
        }
    }

    // Relay Audio Rx (play peer audio chunks through AudioTrack)
    LaunchedEffect(isRelayActive, call.id) {
        if (!isRelayActive) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            val player = FirestoreMediaRelay.createVoicePlayer() ?: return@withContext
            var lastPlayedSeq = -1L
            try {
                viewModel.observeRelayAudioChunks().collect { chunks ->
                    val peerChunks = chunks
                        .filter { it.senderId != currentUserId && it.audioBase64.isNotBlank() && it.seq > lastPlayedSeq }
                        .sortedBy { it.seq }
                    if (peerChunks.isEmpty()) return@collect
                    // Drop overly stale chunks if catching up after joining/network blip
                    val maxSeq = peerChunks.last().seq
                    val toPlay = if (peerChunks.size > 6) {
                        peerChunks.filter { it.seq >= maxSeq - 4 }
                    } else {
                        peerChunks
                    }
                    for (chunk in toPlay) {
                        val pcm = FirestoreMediaRelay.decodeMuLawBase64ToPcm16(chunk.audioBase64)
                        if (pcm != null && pcm.isNotEmpty()) {
                            player.write(pcm, 0, pcm.size)
                            lastPlayedSeq = chunk.seq
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w("CallScreen", "Relay AudioTrack error", t)
            } finally {
                try {
                    player.stop()
                } catch (_: Throwable) {
                }
                try {
                    player.release()
                } catch (_: Throwable) {
                }
            }
        }
    }

    val pulseScale by animateFloatAsState(
        targetValue = 1f + micLevel * 0.22f,
        label = "mic_pulse"
    )

    val peerName = call.peerNameFor(currentUserId)
    val peerColor = call.peerColorFor(currentUserId)

    val statusText = when (call.callStatus()) {
        CallStatus.RINGING -> if (isIncomingRinging) {
            if (isVideoCall) stringResource(R.string.call_incoming_video)
            else stringResource(R.string.call_incoming_audio)
        } else {
            stringResource(R.string.call_status_ringing)
        }
        CallStatus.CONNECTED -> {
            val mins = elapsedSeconds / 60
            val secs = elapsedSeconds % 60
            "%02d:%02d".format(mins, secs)
        }
        CallStatus.ENDED -> stringResource(R.string.call_status_ended)
        CallStatus.DECLINED -> stringResource(R.string.call_status_declined)
        CallStatus.MISSED -> stringResource(R.string.call_status_missed)
    }

    val showRemoteWebRtcVideo = isTwoPartyConnected && !isRelayMode && isVideoCall &&
        peerVideoOn && remoteRtcTrack != null && webrtcEngine != null
    val showRemoteRelayVideo = isRelayActive && isVideoCall && peerVideoOn && remoteRelayFrame != null
    val showRemoteVideo = showRemoteWebRtcVideo || showRemoteRelayVideo

    val showLocalFullScreenPreview = !isTwoPartyConnected && localVideoOn && hasCameraPermission &&
        call.status in listOf(CallStatus.RINGING.raw, CallStatus.CONNECTED.raw)
    val showLocalPip = isTwoPartyConnected && localVideoOn && hasCameraPermission && isVideoCall

    if (isMinimized && !isInPipMode) {
        if (!isVideoCall) return
        MinimizedFloatingVideoWindow(
            peerName = peerName,
            peerColor = peerColor,
            statusLabel = statusText,
            localMuted = localMuted,
            anyProtected = anyProtected,
            isFrontCamera = isFrontCamera,
            hasCameraPermission = hasCameraPermission,
            localVideoOn = localVideoOn,
            isRelayActive = isRelayActive,
            selectedResolution = selectedResolution,
            showRemoteWebRtcVideo = showRemoteWebRtcVideo,
            remoteRtcTrack = remoteRtcTrack,
            webrtcEngine = webrtcEngine,
            showRemoteRelayVideo = showRemoteRelayVideo,
            remoteRelayFrame = remoteRelayFrame,
            onUploadRelayFrame = { b64 ->
                viewModel.sendRelayVideoFrame(myRole, latestCall.memberUids, b64)
            },
            onExpand = onExpand,
            onToggleMute = onToggleMute,
            onEndCall = onEndCall
        )
        return
    }

    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(isCleanVideoMode) {
                if (isCleanVideoMode) {
                    detectTapGestures {
                        showVideoControls = !showVideoControls
                    }
                }
            }
    ) {
        val containerWpx = with(density) { maxWidth.toPx() }
        val containerHpx = with(density) { maxHeight.toPx() }
        val defaultMarginPx = with(density) { 16.dp.toPx() }
        val defaultTopPx = with(density) { 48.dp.toPx() }

        var pipWidthDp by remember { mutableFloatStateOf(112f) }
        val pipHeightDp = pipWidthDp * 1.38f
        val pipWpx = with(density) { pipWidthDp.dp.toPx() }
        val pipHpx = with(density) { pipHeightDp.dp.toPx() }

        var pipOffsetX by remember { mutableFloatStateOf(Float.NaN) }
        var pipOffsetY by remember { mutableFloatStateOf(Float.NaN) }

        val maxPipX = (containerWpx - pipWpx).coerceAtLeast(0f)
        val maxPipY = (containerHpx - pipHpx).coerceAtLeast(0f)
        val resolvedPipX = if (pipOffsetX.isNaN()) {
            (containerWpx - pipWpx - defaultMarginPx).coerceIn(0f, maxPipX)
        } else {
            pipOffsetX.coerceIn(0f, maxPipX)
        }
        val resolvedPipY = if (pipOffsetY.isNaN()) {
            defaultTopPx.coerceIn(0f, maxPipY)
        } else {
            pipOffsetY.coerceIn(0f, maxPipY)
        }

        // --- Full-screen Video or Background ---
        when {
            showRemoteWebRtcVideo -> {
                WebRtcVideoSurface(
                    videoTrack = remoteRtcTrack,
                    eglBase = webrtcEngine!!.eglBase,
                    mirror = false,
                    isOverlay = false,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("remote_webrtc_video")
                )
            }
            showRemoteRelayVideo && remoteRelayFrame != null -> {
                Image(
                    bitmap = remoteRelayFrame.asImageBitmap(),
                    contentDescription = stringResource(R.string.call_remote_video_cd),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("remote_relay_video")
                )
            }
            showLocalFullScreenPreview -> {
                CameraXPreviewAndRelaySurface(
                    isFrontCamera = isFrontCamera,
                    enableRelayFrameCapture = false,
                    relayMaxDimension = selectedResolution.relayMaxDimension,
                    relayQuality = selectedResolution.relayQuality,
                    onFrameEncoded = {},
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF282068),
                                    Color(0xFF141232),
                                    Color(0xFF0B0D1F)
                                )
                            )
                        )
                )
            }
        }

        // --- System Picture-in-Picture Mode (when user leaves app during an active call) ---
        if (isInPipMode) {
            if (!showRemoteVideo && !showLocalFullScreenPreview) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    BartaAvatar(
                        name = peerName,
                        colorHex = peerColor,
                        size = 72.dp
                    )
                }
            }
            return@BoxWithConstraints
        }

        // --- Clean Video Call Mode: zero text overlays by default; tap for icon-only controls ---
        if (isCleanVideoMode) {
            val isSecretCall = call.chatId.startsWith(com.example.data.BartaRepository.SECRET_CALL_CHAT_PREFIX)
            // Compact real-time Data Usage HUD pill in top-end corner (toggleable from Settings or tap)
            if (appSettings.showCallDataUsage) {
                Surface(
                    color = Color.Black.copy(alpha = 0.56f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = 12.dp, end = 12.dp)
                        .border(0.75.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(14.dp))
                        .clickable { expandDataHud = !expandDataHud }
                        .testTag("call_data_usage_hud")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (isSecretCall) {
                                Icon(
                                    imageVector = Icons.Filled.Shield,
                                    contentDescription = "Encrypted private call",
                                    tint = Color(0xFF2CE0D5),
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                            Text(
                                text = com.example.viewmodel.CallDataUsage.formatMb(liveDataUsage.totalBytes),
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (expandDataHud) {
                            Text(
                                text = "↑${com.example.viewmodel.CallDataUsage.formatMb(liveDataUsage.uploadBytes)}  ↓${com.example.viewmodel.CallDataUsage.formatMb(liveDataUsage.downloadBytes)}",
                                color = Color.White.copy(alpha = 0.85f),
                                style = MaterialTheme.typography.labelSmall
                            )
                            Text(
                                text = "Hide HUD",
                                color = Color(0xFF93C5FD),
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .clickable {
                                        AppSettingsStore.update(context) {
                                            it.copy(showCallDataUsage = false)
                                        }
                                    }
                            )
                        }
                    }
                }
            }
            if (!hasMicPermission || !hasCameraPermission) {
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.call_permission_rationale),
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = onRequestPermissions,
                            modifier = Modifier.testTag("grant_call_permissions_button")
                        ) {
                            Text(stringResource(R.string.call_grant_permission))
                        }
                    }
                }
            }

            // Icon-only top minimize + add person + live privacy protection badge
            AnimatedVisibility(
                visible = showVideoControls,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallControlButton(
                        icon = Icons.Filled.PictureInPictureAlt,
                        contentDescription = stringResource(R.string.call_minimize_cd),
                        isActive = false,
                        onClick = onMinimize,
                        testTag = "call_minimize_button"
                    )
                    CallControlButton(
                        icon = Icons.Filled.PersonAdd,
                        contentDescription = stringResource(R.string.call_add_person_cd),
                        isActive = false,
                        onClick = { showAddParticipantDialog = true },
                        testTag = "call_add_person_button"
                    )
                    Surface(
                        color = if (anyProtected) Color(0xFF10B981).copy(alpha = 0.88f) else Color.Black.copy(alpha = 0.58f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .border(
                                1.dp,
                                if (anyProtected) Color(0xFF6EE7B7) else Color.White.copy(alpha = 0.3f),
                                RoundedCornerShape(16.dp)
                            )
                            .clickable { showPrivacyDialog = true }
                            .testTag("call_privacy_status_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (anyProtected) Icons.Filled.Shield else Icons.Outlined.Shield,
                                contentDescription = "Privacy protection status",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (anyProtected) "Protected" else "Unprotected",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showVideoControls,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 20.dp)
            ) {
                Surface(
                    color = Color(0xFF1F2C34).copy(alpha = 0.88f),
                    shape = RoundedCornerShape(32.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CallControlButton(
                            icon = if (isSpeakerOn) Icons.Filled.VolumeUp else Icons.Outlined.VolumeUp,
                            contentDescription = stringResource(R.string.call_speaker_cd),
                            isActive = isSpeakerOn,
                            onClick = onToggleSpeaker,
                            testTag = "call_speaker_button"
                        )
                        CallControlButton(
                            icon = if (localVideoOn) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                            contentDescription = stringResource(R.string.call_video_toggle_cd),
                            isActive = localVideoOn,
                            onClick = onToggleVideo,
                            testTag = "call_video_toggle_button"
                        )
                        if (localVideoOn && hasCameraPermission) {
                            CallControlButton(
                                icon = Icons.Filled.Cameraswitch,
                                contentDescription = stringResource(R.string.call_camera_switch_cd),
                                isActive = false,
                                onClick = onFlipCamera,
                                testTag = "call_flip_camera_button"
                            )
                        }
                        CallControlButton(
                            icon = Icons.Filled.HighQuality,
                            contentDescription = stringResource(R.string.call_resolution_cd),
                            isActive = selectedResolution != VideoCallResolution.AUTO,
                            onClick = { showResolutionDialog = true },
                            testTag = "call_resolution_button"
                        )
                        CallControlButton(
                            icon = if (myProtected) Icons.Filled.Shield else Icons.Outlined.Shield,
                            contentDescription = "Toggle screenshot protection",
                            isActive = myProtected,
                            onClick = {
                                val next = !myProtected
                                viewModel.setPrivacyProtection(next)
                                PrivacySecurityStore.update(context) {
                                    it.copy(videoCallScreenshotProtectionEnabled = next)
                                }
                            },
                            testTag = "call_privacy_toggle_button"
                        )
                        CallControlButton(
                            icon = if (localMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                            contentDescription = stringResource(R.string.call_mute_cd),
                            isActive = localMuted,
                            onClick = onToggleMute,
                            testTag = "call_mute_button"
                        )
                        Surface(
                            onClick = onEndCall,
                            shape = CircleShape,
                            color = Color(0xFFE53935),
                            modifier = Modifier
                                .size(50.dp)
                                .testTag("call_end_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.CallEnd,
                                    contentDescription = stringResource(R.string.call_end_cd),
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Subtle readability scrim over full-screen preview while ringing/self-test
            if (showRemoteVideo || showLocalFullScreenPreview) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.58f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.72f)
                                )
                            )
                        )
                )
            }

            // --- Foreground Controls Overlay (Audio calls, ringing, self-test) ---
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Peer Info + Minimize + Add Participant + Direction Badge
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = onMinimize,
                            modifier = Modifier.testTag("call_minimize_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PictureInPictureAlt,
                                contentDescription = stringResource(R.string.call_minimize_cd),
                                tint = Color.White
                            )
                        }
                        Surface(
                            color = Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = if (isCaller) {
                                        Icons.AutoMirrored.Filled.CallMade
                                    } else {
                                        Icons.AutoMirrored.Filled.CallReceived
                                    },
                                    contentDescription = null,
                                    tint = Color(0xFF8CF8F0),
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "${if (isCaller) "Outgoing" else "Incoming"} ${if (isVideoCall) "Video Call" else "Audio Call"}",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.testTag("call_direction_badge")
                                )
                            }
                        }
                        IconButton(
                            onClick = { showAddParticipantDialog = true },
                            modifier = Modifier.testTag("call_add_person_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PersonAdd,
                                contentDescription = stringResource(R.string.call_add_person_cd),
                                tint = Color.White
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.call_from_to, call.callerName, call.calleeName),
                        color = Color.White.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isVideoCall) {
                            Surface(
                                color = Color(0xFF00D4C8).copy(alpha = 0.24f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .border(
                                        1.dp,
                                        Color(0xFF2CE0D5).copy(alpha = 0.7f),
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { showResolutionDialog = true }
                            ) {
                                Text(
                                    text = videoQualityLabel.ifBlank { selectedResolution.label },
                                    color = Color(0xFF8CF8F0),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                        .testTag("call_full_hd_badge")
                                )
                            }
                            Surface(
                                color = if (anyProtected) Color(0xFF10B981).copy(alpha = 0.34f) else Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .border(
                                        1.dp,
                                        if (anyProtected) Color(0xFF6EE7B7) else Color.White.copy(alpha = 0.35f),
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { showPrivacyDialog = true }
                                    .testTag("call_privacy_status_badge")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (anyProtected) Icons.Filled.Shield else Icons.Outlined.Shield,
                                        contentDescription = "Privacy protection status",
                                        tint = if (anyProtected) Color(0xFF6EE7B7) else Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = if (anyProtected) "Protected" else "Unprotected",
                                        color = if (anyProtected) Color(0xFF6EE7B7) else Color.White.copy(alpha = 0.85f),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = peerName,
                        color = Color.White,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = statusText,
                        color = Color(0xFF2CE0D5),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("call_status_text")
                    )

                    if (isTwoPartyConnected) {
                        Spacer(modifier = Modifier.height(8.dp))
                        val badgeText = when {
                            isRelayActive -> stringResource(R.string.call_relay_mode_badge)
                            webrtcState == MediaTransportState.CONNECTED -> stringResource(R.string.call_direct_mode_badge)
                            else -> stringResource(R.string.call_connecting_media)
                        }
                        Surface(
                            color = Color.Black.copy(alpha = 0.52f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = badgeText,
                                color = Color.White.copy(alpha = 0.9f),
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                    .testTag("call_transport_badge")
                            )
                        }
                    } else if (isSelfCall && isCallConnected) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            color = Color.Black.copy(alpha = 0.52f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.call_self_test_note),
                                color = Color.White.copy(alpha = 0.9f),
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (peerMuted) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            color = Color.Black.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.call_peer_muted),
                                color = Color.White.copy(alpha = 0.88f),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // Center Avatar / Live Translate Card / Permission Prompt
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!showRemoteVideo && !showLocalFullScreenPreview) {
                        Box(contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .size(134.dp)
                                    .graphicsLayer(scaleX = pulseScale, scaleY = pulseScale)
                                    .clip(CircleShape)
                                    .background(Color(0xFF25D366).copy(alpha = 0.22f))
                                    .border(2.dp, Color(0xFF25D366).copy(alpha = 0.55f), CircleShape)
                            )
                            BartaAvatar(
                                name = peerName,
                                colorHex = peerColor,
                                size = 112.dp
                            )
                        }
                    }

                    if (!hasMicPermission || (isVideoCall && !hasCameraPermission)) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.call_permission_rationale),
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center
                                )
                                Button(
                                    onClick = onRequestPermissions,
                                    modifier = Modifier.testTag("grant_call_permissions_button")
                                ) {
                                    Text(stringResource(R.string.call_grant_permission))
                                }
                            }
                        }
                    } else {
                        Surface(
                            color = Color.Black.copy(alpha = 0.48f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text(
                                text = if (localMuted) {
                                    stringResource(R.string.call_mic_muted)
                                } else {
                                    stringResource(R.string.call_mic_active)
                                },
                                color = Color.White.copy(alpha = 0.88f),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    if (!isVideoCall && isTwoPartyConnected && (translateEnabled || lastPeerTranslated.isNotBlank())) {
                        LiveTranslateCard(
                            translateEnabled = translateEnabled,
                            speakLang = speakLang,
                            hearLang = hearLang,
                            isListening = isListeningSpeech,
                            isTranslating = isTranslating,
                            lastLocalUtterance = lastLocalUtterance,
                            lastLocalTranslated = lastLocalTranslated,
                            lastPeerSender = lastPeerSender,
                            lastPeerTranslated = lastPeerTranslated,
                            errorMessage = speechError ?: translationError,
                            onCycleSpeakLang = {
                                val next = TranslateLanguage.entries[
                                    (TranslateLanguage.entries.indexOf(speakLang) + 1) %
                                        TranslateLanguage.entries.size
                                ]
                                speakLang = next
                                AppSettingsStore.update(context) { it.copy(translateSpeakLang = next) }
                            },
                            onCycleHearLang = {
                                val next = TranslateLanguage.entries[
                                    (TranslateLanguage.entries.indexOf(hearLang) + 1) %
                                        TranslateLanguage.entries.size
                                ]
                                hearLang = next
                                AppSettingsStore.update(context) { it.copy(translateHearLang = next) }
                            },
                            onSendTextTranslate = { text ->
                                lastLocalUtterance = text
                                viewModel.clearTranslationError()
                                viewModel.translateAndSendUtterance(
                                    text = text,
                                    sourceLang = speakLang,
                                    targetLang = hearLang
                                )
                            }
                        )
                    }
                }

                // Bottom Call Controls
                if (isIncomingRinging) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Surface(
                                onClick = onDecline,
                                shape = CircleShape,
                                color = Color(0xFFE53935),
                                modifier = Modifier
                                    .size(68.dp)
                                    .testTag("call_decline_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.CallEnd,
                                        contentDescription = stringResource(R.string.call_decline_button),
                                        tint = Color.White,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.call_decline_button),
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Surface(
                                onClick = onAccept,
                                shape = CircleShape,
                                color = Color(0xFF25D366),
                                modifier = Modifier
                                    .size(68.dp)
                                    .testTag("call_accept_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Call,
                                        contentDescription = stringResource(R.string.call_accept_button),
                                        tint = Color.White,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.call_accept_button),
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                } else {
                    Surface(
                        color = Color(0xFF1F2C34).copy(alpha = 0.92f),
                        shape = RoundedCornerShape(32.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CallControlButton(
                                icon = if (isSpeakerOn) Icons.Filled.VolumeUp else Icons.Outlined.VolumeUp,
                                contentDescription = stringResource(R.string.call_speaker_cd),
                                isActive = isSpeakerOn,
                                onClick = onToggleSpeaker,
                                testTag = "call_speaker_button"
                            )
                            if (!isVideoCall && isTwoPartyConnected) {
                                CallControlButton(
                                    icon = Icons.Filled.Translate,
                                    contentDescription = stringResource(R.string.call_translate_cd),
                                    isActive = translateEnabled,
                                    onClick = {
                                        val next = !translateEnabled
                                        translateEnabled = next
                                        if (!next) viewModel.clearTranslationError()
                                        AppSettingsStore.update(context) { it.copy(liveTranslateEnabled = next) }
                                    },
                                    testTag = "call_translate_button"
                                )
                            } else {
                                CallControlButton(
                                    icon = if (localVideoOn) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                                    contentDescription = stringResource(R.string.call_video_toggle_cd),
                                    isActive = localVideoOn,
                                    onClick = onToggleVideo,
                                    testTag = "call_video_toggle_button"
                                )
                            }
                            if (isVideoCall && localVideoOn && hasCameraPermission) {
                                CallControlButton(
                                    icon = Icons.Filled.Cameraswitch,
                                    contentDescription = stringResource(R.string.call_camera_switch_cd),
                                    isActive = false,
                                    onClick = onFlipCamera,
                                    testTag = "call_flip_camera_button"
                                )
                            }
                            if (isVideoCall) {
                                CallControlButton(
                                    icon = if (myProtected) Icons.Filled.Shield else Icons.Outlined.Shield,
                                    contentDescription = "Toggle screenshot protection",
                                    isActive = myProtected,
                                    onClick = {
                                        val next = !myProtected
                                        viewModel.setPrivacyProtection(next)
                                        PrivacySecurityStore.update(context) {
                                            it.copy(videoCallScreenshotProtectionEnabled = next)
                                        }
                                    },
                                    testTag = "call_privacy_toggle_button_normal"
                                )
                            }
                            CallControlButton(
                                icon = if (localMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                                contentDescription = stringResource(R.string.call_mute_cd),
                                isActive = localMuted,
                                onClick = onToggleMute,
                                testTag = "call_mute_button"
                            )
                            Surface(
                                onClick = onEndCall,
                                shape = CircleShape,
                                color = Color(0xFFE53935),
                                modifier = Modifier
                                    .size(54.dp)
                                    .testTag("call_end_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.CallEnd,
                                        contentDescription = stringResource(R.string.call_end_cd),
                                        tint = Color.White,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- Movable & Resizable Local Self-Preview PiP (connected video call) ---
        if (showLocalPip) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(resolvedPipX.roundToInt(), resolvedPipY.roundToInt()) }
                    .width(pipWidthDp.dp)
                    .height(pipHeightDp.dp)
                    .shadow(10.dp, RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black)
                    .border(1.5.dp, Color.White.copy(alpha = 0.78f), RoundedCornerShape(16.dp))
                    .pointerInput(containerWpx, containerHpx, pipWpx, pipHpx) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val curX = if (pipOffsetX.isNaN()) resolvedPipX else pipOffsetX
                            val curY = if (pipOffsetY.isNaN()) resolvedPipY else pipOffsetY
                            if (zoom != 1f) {
                                pipWidthDp = (pipWidthDp * zoom).coerceIn(84f, 220f)
                            }
                            val nextMaxX = (containerWpx - with(density) { pipWidthDp.dp.toPx() }).coerceAtLeast(0f)
                            val nextMaxY = (containerHpx - with(density) { (pipWidthDp * 1.38f).dp.toPx() }).coerceAtLeast(0f)
                            pipOffsetX = (curX + pan.x).coerceIn(0f, nextMaxX)
                            pipOffsetY = (curY + pan.y).coerceIn(0f, nextMaxY)
                        }
                    }
                    .testTag("local_video_pip")
            ) {
                if (isRelayActive) {
                    CameraXPreviewAndRelaySurface(
                        isFrontCamera = isFrontCamera,
                        enableRelayFrameCapture = true,
                        relayMaxDimension = selectedResolution.relayMaxDimension,
                        relayQuality = selectedResolution.relayQuality,
                        relayIntervalMs = selectedResolution.relayIntervalMs,
                        onFrameEncoded = { b64 ->
                            viewModel.sendRelayVideoFrame(myRole, latestCall.memberUids, b64)
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (webrtcEngine != null && localRtcTrack != null) {
                    WebRtcVideoSurface(
                        videoTrack = localRtcTrack,
                        eglBase = webrtcEngine!!.eglBase,
                        mirror = isFrontCamera,
                        isOverlay = true,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Smooth single-finger drag resize handle on bottom-end corner
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .minimumInteractiveComponentSize()
                        .size(30.dp)
                        .padding(3.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.62f))
                        .pointerInput(containerWpx, containerHpx) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                val deltaDp = with(density) {
                                    ((dragAmount.x + dragAmount.y) * 0.55f).toDp().value
                                }
                                val nextWidth = (pipWidthDp + deltaDp).coerceIn(76f, 240f)
                                pipWidthDp = nextWidth
                                val nextMaxX = (containerWpx - with(density) { nextWidth.dp.toPx() }).coerceAtLeast(0f)
                                val nextMaxY = (containerHpx - with(density) { (nextWidth * 1.38f).dp.toPx() }).coerceAtLeast(0f)
                                val curX = if (pipOffsetX.isNaN()) resolvedPipX else pipOffsetX
                                val curY = if (pipOffsetY.isNaN()) resolvedPipY else pipOffsetY
                                pipOffsetX = curX.coerceIn(0f, nextMaxX)
                                pipOffsetY = curY.coerceIn(0f, nextMaxY)
                            }
                        }
                        .testTag("pip_resize_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.OpenInFull,
                        contentDescription = stringResource(R.string.call_pip_resize_cd),
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }

    if (showResolutionDialog) {
        AlertDialog(
            onDismissRequest = { showResolutionDialog = false },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            title = { Text(stringResource(R.string.settings_video_resolution)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    VideoCallResolution.entries.forEach { res ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedResolution = res
                                    videoQualityLabel = res.label
                                    AppSettingsStore.update(context) { it.copy(videoResolution = res) }
                                    showResolutionDialog = false
                                }
                                .padding(vertical = 8.dp)
                                .testTag("call_res_option_${res.raw}")
                        ) {
                            RadioButton(
                                selected = selectedResolution == res,
                                onClick = {
                                    selectedResolution = res
                                    videoQualityLabel = res.label
                                    AppSettingsStore.update(context) { it.copy(videoResolution = res) }
                                    showResolutionDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(res.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showResolutionDialog = false }) {
                    Text(stringResource(R.string.cancel_button))
                }
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (anyProtected) Icons.Filled.Shield else Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = if (anyProtected) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Call Screenshot Protection",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Protect this video call",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (myProtected) {
                                    "FLAG_SECURE active on your screen"
                                } else {
                                    "Screenshots & recordings allowed"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = myProtected,
                            onCheckedChange = { enabled ->
                                viewModel.setPrivacyProtection(enabled)
                                PrivacySecurityStore.update(context) {
                                    it.copy(videoCallScreenshotProtectionEnabled = enabled)
                                }
                            },
                            modifier = Modifier.testTag("call_privacy_dialog_switch")
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        shape = RectangleShape,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Live Status",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "You: ${if (myProtected) "Protected (ON)" else "Unprotected (OFF)"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (myProtected) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "$peerName: ${if (peerProtected) "Protected (ON)" else "Unprotected (OFF)"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (peerProtected) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Overall Call: ${if (anyProtected) "Protected" else "Standard"}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (anyProtected) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Text(
                        text = "When enabled, Android blocks screenshots and screen recordings inside the call screen and alerts the other participant when supported (Android 14+). Captures made with external cameras, rooted devices, or unsupported OS versions cannot be 100% blocked.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) {
                    Text("OK")
                }
            }
        )
    }

    if (showAddParticipantDialog) {
        val candidates = availableContacts.filter { (uid, _) -> uid !in call.memberUids }
        AlertDialog(
            onDismissRequest = { showAddParticipantDialog = false },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            title = { Text(stringResource(R.string.call_add_person_title)) },
            text = {
                if (candidates.isEmpty()) {
                    Text(
                        text = stringResource(R.string.call_add_person_empty),
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        candidates.forEach { (uid, name) ->
                            Surface(
                                onClick = {
                                    viewModel.addParticipant(uid, name) { res ->
                                        if (res.isSuccess) {
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.call_added_toast, name),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                    showAddParticipantDialog = false
                                },
                                shape = RectangleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("add_person_$uid")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    BartaAvatar(name = name, colorHex = "#00A884", size = 36.dp)
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Icon(
                                        imageVector = Icons.Filled.PersonAdd,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddParticipantDialog = false }) {
                    Text(stringResource(R.string.cancel_button))
                }
            }
        )
    }
}

@Composable
private fun LiveTranslateCard(
    translateEnabled: Boolean,
    speakLang: TranslateLanguage,
    hearLang: TranslateLanguage,
    isListening: Boolean,
    isTranslating: Boolean,
    lastLocalUtterance: String,
    lastLocalTranslated: String,
    lastPeerSender: String,
    lastPeerTranslated: String,
    errorMessage: String?,
    onCycleSpeakLang: () -> Unit,
    onCycleHearLang: () -> Unit,
    onSendTextTranslate: (String) -> Unit
) {
    var draft by remember { mutableStateOf("") }

    Surface(
        color = Color.Black.copy(alpha = 0.68f),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color(0xFF2CE0D5).copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .testTag("live_translate_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = onCycleSpeakLang,
                    color = Color(0xFF2CE0D5).copy(alpha = 0.22f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("translate_speak_lang_chip")
                ) {
                    Text(
                        text = speakLang.nativeLabel,
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                Icon(
                    imageVector = Icons.Filled.SwapHoriz,
                    contentDescription = null,
                    tint = Color(0xFF2CE0D5),
                    modifier = Modifier.size(18.dp)
                )
                Surface(
                    onClick = onCycleHearLang,
                    color = Color(0xFF7C4DFF).copy(alpha = 0.28f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("translate_hear_lang_chip")
                ) {
                    Text(
                        text = hearLang.nativeLabel,
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                if (isTranslating) {
                    CircularProgressIndicator(
                        color = Color(0xFF2CE0D5),
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (translateEnabled) {
                Text(
                    text = when {
                        isTranslating -> stringResource(R.string.call_translate_translating)
                        isListening -> stringResource(R.string.call_translate_listening, speakLang.nativeLabel)
                        else -> stringResource(R.string.call_translate_hint)
                    },
                    color = Color(0xFF8CF8F0),
                    style = MaterialTheme.typography.labelSmall
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.call_translate_type_hint),
                                color = Color.White.copy(alpha = 0.5f),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF2CE0D5),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("translate_text_input")
                    )
                    Surface(
                        onClick = {
                            val text = draft.trim()
                            if (text.isNotEmpty()) {
                                draft = ""
                                onSendTextTranslate(text)
                            }
                        },
                        shape = CircleShape,
                        color = Color(0xFF2CE0D5),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("translate_send_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = stringResource(R.string.call_translate_send_cd),
                                tint = Color(0xFF0E0D24),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            if (lastLocalUtterance.isNotBlank()) {
                Text(
                    text = "${stringResource(R.string.call_translate_you_said)} $lastLocalUtterance",
                    color = Color.White.copy(alpha = 0.78f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (lastLocalTranslated.isNotBlank()) {
                Text(
                    text = "${stringResource(R.string.call_translate_peer_hears)} $lastLocalTranslated",
                    color = Color(0xFF2CE0D5),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (lastPeerTranslated.isNotBlank()) {
                Text(
                    text = "${lastPeerSender.ifBlank { stringResource(R.string.call_translate_received) }}: $lastPeerTranslated",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    color = Color(0xFFFF8A80),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CallControlButton(
    icon: ImageVector,
    contentDescription: String,
    isActive: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (isActive) Color.White else Color.White.copy(alpha = 0.14f),
        modifier = Modifier
            .size(52.dp)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (isActive) Color(0xFF0B141A) else Color.White,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun MinimizedFloatingVideoWindow(
    peerName: String,
    peerColor: String,
    statusLabel: String,
    localMuted: Boolean,
    anyProtected: Boolean,
    isFrontCamera: Boolean,
    hasCameraPermission: Boolean,
    localVideoOn: Boolean,
    isRelayActive: Boolean,
    selectedResolution: VideoCallResolution,
    showRemoteWebRtcVideo: Boolean,
    remoteRtcTrack: VideoTrack?,
    webrtcEngine: WebRtcCallEngine?,
    showRemoteRelayVideo: Boolean,
    remoteRelayFrame: Bitmap?,
    onUploadRelayFrame: (String) -> Unit,
    onExpand: () -> Unit,
    onToggleMute: () -> Unit,
    onEndCall: () -> Unit
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var showControls by remember { mutableStateOf(true) }

    LaunchedEffect(showControls) {
        if (showControls) {
            delay(3200L)
            showControls = false
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        val cardW = 148.dp
        val cardH = 206.dp
        val marginDp = 12.dp
        val containerWpx = with(density) { maxWidth.toPx() }
        val containerHpx = with(density) { maxHeight.toPx() }
        val cardWpx = with(density) { cardW.toPx() }
        val cardHpx = with(density) { cardH.toPx() }
        val marginPx = with(density) { marginDp.toPx() }
        val maxX = (containerWpx - cardWpx - marginPx).coerceAtLeast(marginPx)
        val maxY = (containerHpx - cardHpx - marginPx).coerceAtLeast(marginPx)

        val xAnim = remember { Animatable(0f) }
        val yAnim = remember { Animatable(0f) }
        var initialized by remember { mutableStateOf(false) }

        LaunchedEffect(maxX, maxY) {
            if (!initialized && containerWpx > 0f && containerHpx > 0f) {
                xAnim.snapTo(maxX)
                yAnim.snapTo(marginPx)
                initialized = true
            } else if (initialized) {
                xAnim.snapTo(xAnim.value.coerceIn(marginPx, maxX))
                yAnim.snapTo(yAnim.value.coerceIn(marginPx, maxY))
            }
        }

        val shape = RoundedCornerShape(22.dp)
        val borderColor = if (anyProtected) Color(0xFF34D399) else Color.White.copy(alpha = 0.55f)

        Box(
            modifier = Modifier
                .offset { IntOffset(xAnim.value.roundToInt(), yAnim.value.roundToInt()) }
                .size(width = cardW, height = cardH)
                .shadow(18.dp, shape, clip = false)
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF282068), Color(0xFF141232), Color(0xFF0B0D1F))
                    )
                )
                .border(1.5.dp, borderColor, shape)
                .pointerInput(maxX, maxY, containerWpx) {
                    detectDragGestures(
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val nextX = (xAnim.value + dragAmount.x).coerceIn(marginPx, maxX)
                            val nextY = (yAnim.value + dragAmount.y).coerceIn(marginPx, maxY)
                            scope.launch {
                                xAnim.snapTo(nextX)
                                yAnim.snapTo(nextY)
                            }
                        },
                        onDragEnd = {
                            val centerX = xAnim.value + cardWpx / 2f
                            val snapTargetX = if (centerX < containerWpx / 2f) marginPx else maxX
                            scope.launch {
                                xAnim.animateTo(
                                    targetValue = snapTargetX,
                                    animationSpec = spring(
                                        dampingRatio = 0.78f,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                )
                            }
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { showControls = !showControls },
                        onDoubleTap = { onExpand() }
                    )
                }
                .testTag("minimized_video_pip_window")
        ) {
            // Keep relay camera sending in background while viewing remote relay frame
            if (isRelayActive && showRemoteRelayVideo && localVideoOn && hasCameraPermission) {
                CameraXPreviewAndRelaySurface(
                    isFrontCamera = isFrontCamera,
                    enableRelayFrameCapture = true,
                    relayMaxDimension = selectedResolution.relayMaxDimension,
                    relayQuality = selectedResolution.relayQuality,
                    relayIntervalMs = selectedResolution.relayIntervalMs,
                    onFrameEncoded = onUploadRelayFrame,
                    modifier = Modifier.size(1.dp)
                )
            }

            when {
                showRemoteWebRtcVideo && webrtcEngine != null -> {
                    WebRtcVideoSurface(
                        videoTrack = remoteRtcTrack,
                        eglBase = webrtcEngine.eglBase,
                        mirror = false,
                        isOverlay = true,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("minimized_remote_webrtc_video")
                    )
                }
                showRemoteRelayVideo && remoteRelayFrame != null -> {
                    Image(
                        bitmap = remoteRelayFrame.asImageBitmap(),
                        contentDescription = stringResource(R.string.call_remote_video_cd),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("minimized_remote_relay_video")
                    )
                }
                localVideoOn && hasCameraPermission -> {
                    CameraXPreviewAndRelaySurface(
                        isFrontCamera = isFrontCamera,
                        enableRelayFrameCapture = isRelayActive,
                        relayMaxDimension = selectedResolution.relayMaxDimension,
                        relayQuality = selectedResolution.relayQuality,
                        relayIntervalMs = selectedResolution.relayIntervalMs,
                        onFrameEncoded = if (isRelayActive) onUploadRelayFrame else ({}),
                        modifier = Modifier.fillMaxSize()
                    )
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        BartaAvatar(
                            name = peerName,
                            colorHex = peerColor,
                            size = 58.dp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = peerName,
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Top status badge (timer + live dot + optional protection shield)
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.52f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF34D399))
                        )
                        Text(
                            text = statusLabel,
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (anyProtected) {
                    Surface(
                        color = Color(0xFF10B981).copy(alpha = 0.85f),
                        shape = CircleShape
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = "Protected",
                            tint = Color.White,
                            modifier = Modifier
                                .padding(4.dp)
                                .size(12.dp)
                        )
                    }
                }
            }

            // Tap-to-toggle compact control strip (48.dp touch targets fit evenly across 148.dp)
            AnimatedVisibility(
                visible = showControls,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.74f))
                            )
                        )
                        .padding(horizontal = 2.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable(onClick = onToggleMute)
                            .testTag("minimized_video_mute")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(if (localMuted) Color.White else Color.Black.copy(alpha = 0.45f))
                        ) {
                            Icon(
                                imageVector = if (localMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                                contentDescription = stringResource(R.string.call_mute_cd),
                                tint = if (localMuted) Color(0xFF0B141A) else Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable(onClick = onExpand)
                            .testTag("minimized_video_expand")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                        ) {
                            Icon(
                                imageVector = Icons.Filled.OpenInFull,
                                contentDescription = "Expand video call",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable(onClick = onEndCall)
                            .testTag("minimized_video_end")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFE53935))
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CallEnd,
                                contentDescription = stringResource(R.string.call_end_cd),
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

