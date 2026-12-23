package com.example.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.call.FirestoreMediaRelay
import com.example.call.LiveVoiceTranslator
import com.example.data.BartaRepository
import com.example.model.CallAudioChunk
import com.example.model.CallIceCandidate
import com.example.model.CallSession
import com.example.model.CallStatus
import com.example.model.CallTranslation
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.settings.TranslateLanguage
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class CallViewModel(
    private val repository: BartaRepository,
    private val callId: String,
    private val currentUserId: String
) : ViewModel() {

    val callState: StateFlow<UiState<CallSession?>> = repository.observeCall(callId, currentUserId)
        .map<CallSession?, UiState<CallSession?>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing call", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load call"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = UiState.Loading
        )

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeMyProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(UiState.Success(null))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = UiState.Loading
        )

    private val _elapsedSeconds = MutableStateFlow(0)
    val elapsedSeconds: StateFlow<Int> = _elapsedSeconds.asStateFlow()

    private val _isSpeakerOn = MutableStateFlow(false)
    val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn.asStateFlow()

    private val _isFrontCamera = MutableStateFlow(true)
    val isFrontCamera: StateFlow<Boolean> = _isFrontCamera.asStateFlow()

    private val _remoteRelayFrame = MutableStateFlow<Bitmap?>(null)
    val remoteRelayFrame: StateFlow<Bitmap?> = _remoteRelayFrame.asStateFlow()

    private val _isTranslating = MutableStateFlow(false)
    val isTranslating: StateFlow<Boolean> = _isTranslating.asStateFlow()

    private val _translationError = MutableStateFlow<String?>(null)
    val translationError: StateFlow<String?> = _translationError.asStateFlow()

    private val _callFinished = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val callFinished = _callFinished.asSharedFlow()

    private val _dataUsage = MutableStateFlow(CallDataUsage())
    val dataUsage: StateFlow<CallDataUsage> = _dataUsage.asStateFlow()

    private val relayUploadedBytes = AtomicLong(0L)
    private val relayDownloadedBytes = AtomicLong(0L)
    private var webrtcUploadedBytes = 0L
    private var webrtcDownloadedBytes = 0L

    private var timerStarted = false
    private var speakerInitialized = false
    private var relayVideoJob: Job? = null
    private var lastDecodedFrameSeq = -1L
    private val frameUploadInFlight = AtomicBoolean(false)
    private val videoFrameSeq = AtomicLong(0L)
    private val audioChunkSeq = AtomicLong(0L)
    private val relaySwitchSent = AtomicBoolean(false)

    init {
        viewModelScope.launch {
            callState.collectLatest { state ->
                val session = (state as? UiState.Success)?.data
                if (session != null) {
                    if (!speakerInitialized) {
                        speakerInitialized = true
                        if (session.callType == "video") {
                            _isSpeakerOn.value = true
                        }
                    }
                    if (session.status == CallStatus.CONNECTED.raw) {
                        timerStarted = true
                        while (true) {
                            delay(1000L)
                            _elapsedSeconds.value += 1
                        }
                    }
                }
            }
        }
    }

    fun toggleSpeaker() {
        _isSpeakerOn.value = !_isSpeakerOn.value
    }

    fun flipCamera() {
        _isFrontCamera.value = !_isFrontCamera.value
    }

    fun acceptCall() {
        viewModelScope.launch {
            repository.updateCallState(
                callId = callId,
                status = CallStatus.CONNECTED.raw,
                removeInvitedUid = currentUserId
            )
        }
    }

    fun addParticipant(targetUid: String, targetName: String, onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            val result = repository.addParticipantToCall(callId, targetUid, targetName)
            onResult(result)
        }
    }

    fun declineCall() {
        val call = (callState.value as? UiState.Success)?.data
        val profile = (profileState.value as? UiState.Success)?.data
            ?: UserProfile(userId = currentUserId, displayName = "Me")
        stopObservingRelayVideo()
        viewModelScope.launch {
            if (call != null && call.status in listOf(CallStatus.RINGING.raw, CallStatus.CONNECTED.raw)) {
                repository.updateCallState(
                    callId = callId,
                    status = CallStatus.DECLINED.raw,
                    durationSeconds = 0
                )
                repository.logCallMessage(call, profile, 0, CallStatus.DECLINED.raw)
            }
            _callFinished.emit(Unit)
        }
    }

    fun endCall() {
        val call = (callState.value as? UiState.Success)?.data
        val profile = (profileState.value as? UiState.Success)?.data
            ?: UserProfile(userId = currentUserId, displayName = "Me")
        val duration = _elapsedSeconds.value
        stopObservingRelayVideo()
        viewModelScope.launch {
            if (call != null && call.status in listOf(CallStatus.RINGING.raw, CallStatus.CONNECTED.raw)) {
                val finalStatus = if (call.status == CallStatus.CONNECTED.raw || duration > 0) {
                    CallStatus.ENDED.raw
                } else {
                    CallStatus.MISSED.raw
                }
                repository.updateCallState(
                    callId = callId,
                    status = finalStatus,
                    durationSeconds = duration
                )
                repository.logCallMessage(call, profile, duration, finalStatus)
            }
            _callFinished.emit(Unit)
        }
    }

    fun toggleMute() {
        val call = (callState.value as? UiState.Success)?.data ?: return
        if (call.status !in listOf(CallStatus.RINGING.raw, CallStatus.CONNECTED.raw)) return
        val isCaller = call.callerId == currentUserId
        viewModelScope.launch {
            if (isCaller) {
                repository.updateCallState(callId = callId, callerMuted = !call.callerMuted)
            } else {
                repository.updateCallState(callId = callId, calleeMuted = !call.calleeMuted)
            }
        }
    }

    fun toggleVideo() {
        val call = (callState.value as? UiState.Success)?.data ?: return
        if (call.status !in listOf(CallStatus.RINGING.raw, CallStatus.CONNECTED.raw)) return
        val isCaller = call.callerId == currentUserId
        viewModelScope.launch {
            if (isCaller) {
                repository.updateCallState(callId = callId, callerVideoOn = !call.callerVideoOn)
            } else {
                repository.updateCallState(callId = callId, calleeVideoOn = !call.calleeVideoOn)
            }
        }
    }

    fun setPrivacyProtection(enabled: Boolean) {
        val call = (callState.value as? UiState.Success)?.data ?: return
        if (call.status !in listOf(CallStatus.RINGING.raw, CallStatus.CONNECTED.raw)) return
        if (call.privacyProtectionByUid[currentUserId] == enabled) return
        viewModelScope.launch {
            repository.updateCallPrivacyProtection(callId, currentUserId, enabled)
        }
    }

    fun reportScreenshotAttempt() {
        val call = (callState.value as? UiState.Success)?.data ?: return
        if (call.status !in listOf(CallStatus.RINGING.raw, CallStatus.CONNECTED.raw)) return
        val myName = (profileState.value as? UiState.Success)?.data?.displayName.orEmpty()
            .ifBlank { if (call.callerId == currentUserId) call.callerName else call.calleeName }
            .ifBlank { "Participant" }
        viewModelScope.launch {
            repository.reportCallScreenshotAttempt(callId, currentUserId, myName)
        }
    }

    // --- WebRTC Signaling ---

    fun sendOfferSdp(sdp: String) {
        viewModelScope.launch {
            repository.updateCallSignaling(callId = callId, offerSdp = sdp)
        }
    }

    fun sendAnswerSdp(sdp: String) {
        viewModelScope.launch {
            repository.updateCallSignaling(callId = callId, answerSdp = sdp)
        }
    }

    fun sendIceCandidate(
        memberUids: List<String>,
        role: String,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidate: String
    ) {
        viewModelScope.launch {
            repository.addIceCandidate(callId, memberUids, role, sdpMid, sdpMLineIndex, candidate)
        }
    }

    fun observeIceCandidates(): Flow<List<CallIceCandidate>> =
        repository.observeIceCandidates(callId, currentUserId)

    fun switchToRelayMode() {
        if (!relaySwitchSent.compareAndSet(false, true)) return
        val call = (callState.value as? UiState.Success)?.data ?: return
        if (call.status != CallStatus.CONNECTED.raw || call.mediaMode == "relay") return
        Log.i(TAG, "Switching call $callId to Firestore relay fallback mode")
        viewModelScope.launch {
            repository.updateCallSignaling(callId = callId, mediaMode = "relay")
        }
    }

    // --- Firestore Real-Time Media Relay Fallback ---

    fun updateWebRtcDataUsage(uploadBytes: Long, downloadBytes: Long) {
        webrtcUploadedBytes = uploadBytes.coerceAtLeast(webrtcUploadedBytes)
        webrtcDownloadedBytes = downloadBytes.coerceAtLeast(webrtcDownloadedBytes)
        publishDataUsage()
    }

    fun recordRelayBytesDownloaded(bytes: Long) {
        if (bytes <= 0L) return
        relayDownloadedBytes.addAndGet(bytes)
        publishDataUsage()
    }

    private fun publishDataUsage() {
        _dataUsage.value = CallDataUsage(
            uploadBytes = webrtcUploadedBytes + relayUploadedBytes.get(),
            downloadBytes = webrtcDownloadedBytes + relayDownloadedBytes.get()
        )
    }

    fun sendRelayVideoFrame(role: String, memberUids: List<String>, frameBase64: String) {
        if (!frameUploadInFlight.compareAndSet(false, true)) return
        val seq = videoFrameSeq.incrementAndGet()
        relayUploadedBytes.addAndGet(frameBase64.length.toLong())
        publishDataUsage()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repository.sendVideoFrame(callId, role, memberUids, frameBase64, seq)
            } finally {
                frameUploadInFlight.set(false)
            }
        }
    }

    suspend fun sendRelayAudioChunk(
        role: String,
        memberUids: List<String>,
        audioBase64: String,
        sampleRate: Int
    ) {
        val seq = audioChunkSeq.incrementAndGet()
        val slot = (seq % FirestoreMediaRelay.AUDIO_RING_SLOTS).toInt()
        relayUploadedBytes.addAndGet(audioBase64.length.toLong())
        publishDataUsage()
        repository.sendAudioChunk(callId, role, memberUids, slot, audioBase64, sampleRate, seq)
    }

    fun observeRelayAudioChunks(): Flow<List<CallAudioChunk>> =
        repository.observeAudioChunks(callId, currentUserId)

    fun startObservingRelayVideo(peerRole: String) {
        if (relayVideoJob?.isActive == true) return
        lastDecodedFrameSeq = -1L
        relayVideoJob = viewModelScope.launch {
            repository.observeVideoFrame(callId, peerRole, currentUserId)
                .catch { error ->
                    if (error is CancellationException) throw error
                    Log.w(TAG, "Relay video observe error", error)
                }
                .collect { frame ->
                    if (frame != null && frame.frameBase64.isNotBlank() && frame.seq > lastDecodedFrameSeq) {
                        lastDecodedFrameSeq = frame.seq
                        relayDownloadedBytes.addAndGet(frame.frameBase64.length.toLong())
                        publishDataUsage()
                        val decoded = withContext(Dispatchers.Default) {
                            FirestoreMediaRelay.decodeFrameBase64(frame.frameBase64)
                        }
                        if (decoded != null) {
                            _remoteRelayFrame.value = decoded
                        }
                    }
                }
        }
    }

    fun stopObservingRelayVideo() {
        relayVideoJob?.cancel()
        relayVideoJob = null
        _remoteRelayFrame.value = null
        lastDecodedFrameSeq = -1L
    }

    fun observeCallTranslations(): Flow<List<CallTranslation>> =
        repository.observeCallTranslations(callId, currentUserId)

    fun clearTranslationError() {
        _translationError.value = null
    }

    fun translateAndSendUtterance(
        text: String,
        sourceLang: TranslateLanguage,
        targetLang: TranslateLanguage
    ) {
        val call = (callState.value as? UiState.Success)?.data ?: return
        val myName = (profileState.value as? UiState.Success)?.data?.displayName.orEmpty()
            .ifBlank { "PipChat" }
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return

        viewModelScope.launch {
            _isTranslating.value = true
            _translationError.value = null
            val result = LiveVoiceTranslator.translate(trimmed, sourceLang, targetLang)
            result.onSuccess { translated ->
                repository.sendCallTranslation(
                    callId = callId,
                    senderName = myName,
                    memberUids = call.memberUids,
                    sourceLang = sourceLang.code,
                    targetLang = targetLang.code,
                    originalText = trimmed,
                    translatedText = translated
                ).onFailure { err ->
                    _translationError.value = err.localizedMessage
                }
            }.onFailure { err ->
                _translationError.value = err.localizedMessage ?: "Translation failed"
            }
            _isTranslating.value = false
        }
    }

    override fun onCleared() {
        stopObservingRelayVideo()
        super.onCleared()
    }

    private companion object {
        const val TAG = "CallVM"
    }
}

data class CallDataUsage(
    val uploadBytes: Long = 0L,
    val downloadBytes: Long = 0L
) {
    val totalBytes: Long get() = uploadBytes + downloadBytes

    companion object {
        fun formatMb(bytes: Long): String {
            val mb = bytes.toDouble() / (1024.0 * 1024.0)
            return if (mb >= 10.0) {
                String.format(java.util.Locale.US, "%.1f MB", mb)
            } else {
                String.format(java.util.Locale.US, "%.2f MB", mb)
            }
        }
    }
}
