package com.example.call

import android.content.Context
import android.util.Log
import com.example.settings.VideoCallResolution
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.atomic.AtomicBoolean

enum class MediaTransportState {
    IDLE,
    CONNECTING,
    CONNECTED,
    FAILED
}

/**
 * Real peer-to-peer WebRTC audio & video engine using Stream WebRTC Android.
 * Uses hardware acoustic echo cancellation, noise suppression, Camera2 capture,
 * Google public STUN servers, and Unified Plan SDP signaling over Firestore.
 */
class WebRtcCallEngine(
    private val context: Context,
    private val isVideoCall: Boolean,
    private val isCaller: Boolean,
    private val initialResolution: VideoCallResolution = VideoCallResolution.AUTO,
    private val onLocalOffer: (String) -> Unit,
    private val onLocalAnswer: (String) -> Unit,
    private val onLocalIceCandidate: (IceCandidate) -> Unit,
    private val onConnectionStateChanged: (MediaTransportState) -> Unit
) {
    val eglBase: EglBase = EglBase.create()

    private var factory: PeerConnectionFactory? = null
    private var audioDeviceModule: JavaAudioDeviceModule? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrackInternal: VideoTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    private val _localVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = _localVideoTrack.asStateFlow()

    private val _remoteVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrack: StateFlow<VideoTrack?> = _remoteVideoTrack.asStateFlow()

    private val _transportState = MutableStateFlow(MediaTransportState.IDLE)
    val transportState: StateFlow<MediaTransportState> = _transportState.asStateFlow()

    private var videoSender: org.webrtc.RtpSender? = null
    private var currentResolution: VideoCallResolution = initialResolution
    private val _videoQualityLabel = MutableStateFlow(initialResolution.label)
    val videoQualityLabel: StateFlow<String> = _videoQualityLabel.asStateFlow()

    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    private val seenRemoteCandidates = mutableSetOf<String>()
    private var remoteDescriptionSet = false
    private var offerSent = false
    private var answerSent = false
    private var capturerRunning = false
    private var currentFrontCamera = true
    private var desiredAudioEnabled = true
    private var desiredVideoEnabled = isVideoCall
    private val isReleased = AtomicBoolean(false)

    private val lock = Any()

    fun start(hasMicPermission: Boolean, hasCameraPermission: Boolean): Boolean {
        if (isReleased.get()) return false
        return try {
            ensureFactoryInitialized(context.applicationContext)
            _transportState.value = MediaTransportState.CONNECTING
            onConnectionStateChanged(MediaTransportState.CONNECTING)

            val adm = JavaAudioDeviceModule.builder(context.applicationContext)
                .setUseHardwareAcousticEchoCanceler(true)
                .setUseHardwareNoiseSuppressor(true)
                .setAudioRecordErrorCallback(object : JavaAudioDeviceModule.AudioRecordErrorCallback {
                    override fun onWebRtcAudioRecordInitError(errorMessage: String?) {
                        Log.w(TAG, "AudioRecord init error: $errorMessage")
                    }

                    override fun onWebRtcAudioRecordStartError(
                        errorCode: JavaAudioDeviceModule.AudioRecordStartErrorCode?,
                        errorMessage: String?
                    ) {
                        Log.w(TAG, "AudioRecord start error ($errorCode): $errorMessage")
                    }

                    override fun onWebRtcAudioRecordError(errorMessage: String?) {
                        Log.w(TAG, "AudioRecord error: $errorMessage")
                    }
                })
                .createAudioDeviceModule()
            audioDeviceModule = adm

            val encoderFactory = DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true)
            val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)
            val pcf = PeerConnectionFactory.builder()
                .setAudioDeviceModule(adm)
                .setVideoEncoderFactory(encoderFactory)
                .setVideoDecoderFactory(decoderFactory)
                .createPeerConnectionFactory()
            factory = pcf

            val iceServers = listOf(
                PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:stun3.l.google.com:19302").createIceServer()
            )
            val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
                iceCandidatePoolSize = 4
            }

            val pc = pcf.createPeerConnection(rtcConfig, peerObserver)
            if (pc == null) {
                Log.e(TAG, "Failed to create PeerConnection")
                failTransport()
                return false
            }
            peerConnection = pc

            // Always create and attach audio track (even if permission denied initially, enables receiving audio!)
            val audioConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
            }
            val aSource = pcf.createAudioSource(audioConstraints)
            audioSource = aSource
            val aTrack = pcf.createAudioTrack("barta_audio_0", aSource).apply {
                setEnabled(hasMicPermission && desiredAudioEnabled)
            }
            localAudioTrack = aTrack
            pc.addTrack(aTrack, listOf("barta_stream_0"))

            // Create and attach video track for video calls (receive-only still works if camera permission missing)
            if (isVideoCall) {
                val vSource = pcf.createVideoSource(false)
                videoSource = vSource
                val vTrack = pcf.createVideoTrack("barta_video_0", vSource).apply {
                    setEnabled(hasCameraPermission && desiredVideoEnabled)
                }
                localVideoTrackInternal = vTrack
                _localVideoTrack.value = vTrack
                val sender = pc.addTrack(vTrack, listOf("barta_stream_0"))
                videoSender = sender
                tuneVideoSender(sender, currentResolution)

                if (hasCameraPermission && desiredVideoEnabled) {
                    startCameraCapturer(vSource, currentFrontCamera)
                }
            }

            // Ensure both directions are negotiated cleanly even when one side has no mic/cam permission
            if (isCaller) {
                createAndSendOffer()
            }
            true
        } catch (t: Throwable) {
            Log.e(TAG, "WebRTC start failed", t)
            failTransport()
            false
        }
    }

    private var supportedFormats: List<org.webrtc.CameraEnumerationAndroid.CaptureFormat> = emptyList()

    private fun startCameraCapturer(vSource: VideoSource, useFront: Boolean) {
        if (isReleased.get() || capturerRunning) return
        try {
            val (capturer, quality) = createVideoCapturerWithQuality(useFront) ?: return
            val textureHelper = SurfaceTextureHelper.create("AlaapCaptureThread", eglBase.eglBaseContext)
            surfaceTextureHelper = textureHelper
            capturer.initialize(textureHelper, context.applicationContext, vSource.capturerObserver)
            capturer.startCapture(quality.first, quality.second, quality.third)
            _videoQualityLabel.value = formatQualityLabel(currentResolution, quality.first, quality.second)
            videoCapturer = capturer
            currentFrontCamera = useFront
            capturerRunning = true
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to start WebRTC camera capturer", t)
        }
    }

    private fun formatQualityLabel(resolution: VideoCallResolution, actualW: Int, actualH: Int): String {
        val shortDim = minOf(actualW, actualH)
        return when {
            resolution == VideoCallResolution.AUTO -> "Auto (${shortDim}p)"
            shortDim >= resolution.maxHeight - 20 -> resolution.label
            else -> "${resolution.label} (${actualW}×${actualH})"
        }
    }

    private fun createVideoCapturerWithQuality(preferFront: Boolean): Pair<CameraVideoCapturer, Triple<Int, Int, Int>>? {
        val enumerators = buildList {
            if (Camera2Enumerator.isSupported(context)) {
                add(Camera2Enumerator(context))
            }
            add(Camera1Enumerator(true))
        }
        for (enumerator in enumerators) {
            val names = enumerator.deviceNames
            val primary = names.firstOrNull {
                if (preferFront) enumerator.isFrontFacing(it) else enumerator.isBackFacing(it)
            }
            val fallback = names.firstOrNull()
            val selected = primary ?: fallback ?: continue
            val capturer = enumerator.createCapturer(selected, null) ?: continue

            val formats = try {
                enumerator.getSupportedFormats(selected).orEmpty()
            } catch (_: Throwable) {
                emptyList()
            }
            supportedFormats = formats
            val picked = pickCaptureFormat(formats, currentResolution)
            return capturer to picked
        }
        return null
    }

    private fun pickCaptureFormat(
        formats: List<org.webrtc.CameraEnumerationAndroid.CaptureFormat>,
        resolution: VideoCallResolution
    ): Triple<Int, Int, Int> {
        if (formats.isEmpty()) {
            return Triple(resolution.maxWidth, resolution.maxHeight, resolution.maxFps)
        }
        val targetLong = maxOf(resolution.maxWidth, resolution.maxHeight)
        val targetShort = minOf(resolution.maxWidth, resolution.maxHeight)
        val targetArea = targetLong.toLong() * targetShort.toLong()

        val exactOrClose = formats
            .filter { f ->
                val fLong = maxOf(f.width, f.height)
                val fShort = minOf(f.width, f.height)
                fLong <= targetLong + 64 && fShort <= targetShort + 64
            }
            .maxByOrNull { f -> f.width.toLong() * f.height.toLong() }

        val chosen = exactOrClose ?: formats.minByOrNull { f ->
            kotlin.math.abs(f.width.toLong() * f.height.toLong() - targetArea)
        }
        return if (chosen != null) {
            Triple(chosen.width, chosen.height, resolution.maxFps)
        } else {
            Triple(resolution.maxWidth, resolution.maxHeight, resolution.maxFps)
        }
    }

    private fun tuneVideoSender(sender: org.webrtc.RtpSender?, resolution: VideoCallResolution) {
        if (sender == null) return
        try {
            val params = sender.parameters ?: return
            params.degradationPreference = when (resolution) {
                VideoCallResolution.P144,
                VideoCallResolution.P240,
                VideoCallResolution.SD_360P -> org.webrtc.RtpParameters.DegradationPreference.MAINTAIN_FRAMERATE
                VideoCallResolution.HD_1080P,
                VideoCallResolution.QHD_1440P,
                VideoCallResolution.UHD_4K -> org.webrtc.RtpParameters.DegradationPreference.MAINTAIN_RESOLUTION
                else -> org.webrtc.RtpParameters.DegradationPreference.BALANCED
            }
            params.encodings?.forEach { encoding ->
                encoding.maxBitrateBps = resolution.maxBitrateBps
                encoding.minBitrateBps = resolution.minBitrateBps
                encoding.maxFramerate = resolution.maxFps
                encoding.scaleResolutionDownBy = resolution.scaleResolutionDownBy
            }
            sender.parameters = params
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to tune RTP parameters for ${resolution.label}", t)
        }
    }

    fun applyVideoResolution(resolution: VideoCallResolution) {
        if (isReleased.get()) return
        currentResolution = resolution
        val picked = pickCaptureFormat(supportedFormats, resolution)
        _videoQualityLabel.value = formatQualityLabel(resolution, picked.first, picked.second)
        tuneVideoSender(videoSender, resolution)
        if (capturerRunning) {
            try {
                videoCapturer?.changeCaptureFormat(picked.first, picked.second, picked.third)
            } catch (t: Throwable) {
                Log.w(TAG, "changeCaptureFormat failed for ${resolution.label}", t)
            }
        }
    }

    private fun createAndSendOffer() {
        val pc = peerConnection ?: return
        synchronized(lock) {
            if (offerSent || isReleased.get()) return
            offerSent = true
        }
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideoCall) "true" else "false"))
        }
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(desc: SessionDescription?) {
                if (desc == null || isReleased.get()) return
                pc.setLocalDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        if (!isReleased.get()) {
                            onLocalOffer(desc.description)
                        }
                    }

                    override fun onSetFailure(error: String?) {
                        Log.w(TAG, "setLocalDescription(offer) failed: $error")
                    }
                }, desc)
            }

            override fun onCreateFailure(error: String?) {
                Log.w(TAG, "createOffer failed: $error")
                failTransport()
            }
        }, constraints)
    }

    fun onRemoteOfferReceived(offerSdp: String) {
        if (isCaller || offerSdp.isBlank() || isReleased.get()) return
        val pc = peerConnection ?: return
        synchronized(lock) {
            if (answerSent || remoteDescriptionSet) return
            answerSent = true
        }
        val desc = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                if (isReleased.get()) return
                synchronized(lock) {
                    remoteDescriptionSet = true
                }
                drainPendingRemoteCandidates()
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideoCall) "true" else "false"))
                }
                pc.createAnswer(object : SimpleSdpObserver() {
                    override fun onCreateSuccess(answer: SessionDescription?) {
                        if (answer == null || isReleased.get()) return
                        pc.setLocalDescription(object : SimpleSdpObserver() {
                            override fun onSetSuccess() {
                                if (!isReleased.get()) {
                                    onLocalAnswer(answer.description)
                                }
                            }

                            override fun onSetFailure(error: String?) {
                                Log.w(TAG, "setLocalDescription(answer) failed: $error")
                            }
                        }, answer)
                    }

                    override fun onCreateFailure(error: String?) {
                        Log.w(TAG, "createAnswer failed: $error")
                        failTransport()
                    }
                }, constraints)
            }

            override fun onSetFailure(error: String?) {
                Log.w(TAG, "setRemoteDescription(offer) failed: $error")
                synchronized(lock) { answerSent = false }
            }
        }, desc)
    }

    fun onRemoteAnswerReceived(answerSdp: String) {
        if (!isCaller || answerSdp.isBlank() || isReleased.get()) return
        val pc = peerConnection ?: return
        synchronized(lock) {
            if (remoteDescriptionSet) return
        }
        val desc = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                if (isReleased.get()) return
                synchronized(lock) {
                    remoteDescriptionSet = true
                }
                drainPendingRemoteCandidates()
            }

            override fun onSetFailure(error: String?) {
                Log.w(TAG, "setRemoteDescription(answer) failed: $error")
            }
        }, desc)
    }

    fun addRemoteIceCandidate(sdpMid: String, sdpMLineIndex: Int, candidateSdp: String) {
        if (isReleased.get() || candidateSdp.isBlank()) return
        val key = "$sdpMid|$sdpMLineIndex|$candidateSdp"
        val candidate = IceCandidate(sdpMid, sdpMLineIndex, candidateSdp)
        synchronized(lock) {
            if (!seenRemoteCandidates.add(key)) return
            if (!remoteDescriptionSet) {
                pendingRemoteCandidates.add(candidate)
                return
            }
        }
        try {
            peerConnection?.addIceCandidate(candidate)
        } catch (t: Throwable) {
            Log.w(TAG, "addIceCandidate error", t)
        }
    }

    private fun drainPendingRemoteCandidates() {
        val toAdd: List<IceCandidate>
        synchronized(lock) {
            toAdd = pendingRemoteCandidates.toList()
            pendingRemoteCandidates.clear()
        }
        toAdd.forEach { candidate ->
            try {
                peerConnection?.addIceCandidate(candidate)
            } catch (t: Throwable) {
                Log.w(TAG, "drainPendingRemoteCandidates error", t)
            }
        }
    }

    fun setAudioEnabled(enabled: Boolean) {
        desiredAudioEnabled = enabled
        try {
            localAudioTrack?.setEnabled(enabled)
        } catch (_: Throwable) {
        }
    }

    fun setVideoEnabled(enabled: Boolean, hasCameraPermission: Boolean) {
        desiredVideoEnabled = enabled
        try {
            localVideoTrackInternal?.setEnabled(enabled && hasCameraPermission)
            if (isVideoCall && enabled && hasCameraPermission && !capturerRunning) {
                videoSource?.let { startCameraCapturer(it, currentFrontCamera) }
            }
        } catch (_: Throwable) {
        }
    }

    fun setFrontCamera(useFront: Boolean) {
        if (useFront == currentFrontCamera) return
        currentFrontCamera = useFront
        try {
            videoCapturer?.switchCamera(null)
        } catch (t: Throwable) {
            Log.w(TAG, "switchCamera failed", t)
        }
    }

    /**
     * Queries real-time outbound (upload) and inbound (download) RTP bytes from WebRTC stats.
     */
    fun queryDataUsageBytes(onResult: (uploadBytes: Long, downloadBytes: Long) -> Unit) {
        val pc = peerConnection ?: return
        if (isReleased.get()) return
        try {
            pc.getStats { report ->
                var sent = 0L
                var received = 0L
                report.statsMap.values.forEach { stats ->
                    when (stats.type) {
                        "outbound-rtp" -> {
                            val v = stats.members["bytesSent"]
                            if (v is Number) sent += v.toLong().coerceAtLeast(0L)
                        }
                        "inbound-rtp" -> {
                            val v = stats.members["bytesReceived"]
                            if (v is Number) received += v.toLong().coerceAtLeast(0L)
                        }
                    }
                }
                onResult(sent, received)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "queryDataUsageBytes failed", t)
        }
    }

    private fun failTransport() {
        if (isReleased.get()) return
        if (_transportState.value != MediaTransportState.FAILED) {
            _transportState.value = MediaTransportState.FAILED
            onConnectionStateChanged(MediaTransportState.FAILED)
        }
    }

    private val peerObserver = object : PeerConnection.Observer {
        override fun onSignalingChange(state: PeerConnection.SignalingState?) {}

        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
            if (isReleased.get()) return
            Log.d(TAG, "ICE connection state: $state")
            when (state) {
                PeerConnection.IceConnectionState.CONNECTED,
                PeerConnection.IceConnectionState.COMPLETED -> {
                    _transportState.value = MediaTransportState.CONNECTED
                    onConnectionStateChanged(MediaTransportState.CONNECTED)
                }
                PeerConnection.IceConnectionState.FAILED -> {
                    failTransport()
                }
                PeerConnection.IceConnectionState.DISCONNECTED -> {
                    if (_transportState.value == MediaTransportState.CONNECTED) {
                        _transportState.value = MediaTransportState.CONNECTING
                        onConnectionStateChanged(MediaTransportState.CONNECTING)
                    }
                }
                else -> Unit
            }
        }

        override fun onIceConnectionReceivingChange(receiving: Boolean) {}
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}

        override fun onIceCandidate(candidate: IceCandidate?) {
            if (candidate != null && !isReleased.get()) {
                onLocalIceCandidate(candidate)
            }
        }

        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
        override fun onAddStream(stream: MediaStream?) {
            val video = stream?.videoTracks?.firstOrNull()
            if (video != null) {
                video.setEnabled(true)
                _remoteVideoTrack.value = video
            }
        }

        override fun onRemoveStream(stream: MediaStream?) {}
        override fun onDataChannel(channel: DataChannel?) {}
        override fun onRenegotiationNeeded() {}

        override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
            val track = receiver?.track()
            if (track is VideoTrack) {
                track.setEnabled(true)
                _remoteVideoTrack.value = track
            } else if (track is AudioTrack) {
                track.setEnabled(true)
            }
        }
    }

    fun release() {
        if (!isReleased.compareAndSet(false, true)) return
        _localVideoTrack.value = null
        _remoteVideoTrack.value = null
        try {
            videoCapturer?.stopCapture()
        } catch (_: Throwable) {
        }
        try {
            videoCapturer?.dispose()
        } catch (_: Throwable) {
        }
        videoCapturer = null
        capturerRunning = false
        try {
            surfaceTextureHelper?.dispose()
        } catch (_: Throwable) {
        }
        surfaceTextureHelper = null
        try {
            localVideoTrackInternal?.dispose()
        } catch (_: Throwable) {
        }
        localVideoTrackInternal = null
        try {
            videoSource?.dispose()
        } catch (_: Throwable) {
        }
        videoSource = null
        try {
            localAudioTrack?.dispose()
        } catch (_: Throwable) {
        }
        localAudioTrack = null
        try {
            audioSource?.dispose()
        } catch (_: Throwable) {
        }
        audioSource = null
        try {
            peerConnection?.close()
            peerConnection?.dispose()
        } catch (_: Throwable) {
        }
        peerConnection = null
        try {
            audioDeviceModule?.release()
        } catch (_: Throwable) {
        }
        audioDeviceModule = null
        try {
            factory?.dispose()
        } catch (_: Throwable) {
        }
        factory = null
        try {
            eglBase.release()
        } catch (_: Throwable) {
        }
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {}
        override fun onSetFailure(error: String?) {}
    }

    companion object {
        private const val TAG = "WebRtcCallEngine"
        private val initDone = AtomicBoolean(false)

        private fun ensureFactoryInitialized(appContext: Context) {
            if (initDone.compareAndSet(false, true)) {
                val options = PeerConnectionFactory.InitializationOptions.builder(appContext)
                    .setEnableInternalTracer(false)
                    .createInitializationOptions()
                PeerConnectionFactory.initialize(options)
            }
        }
    }
}
