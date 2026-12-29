package com.example.call

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import com.example.ai.JustUsAiService
import com.example.data.CallSession
import com.example.data.CallStatus
import com.example.data.CallType
import com.example.data.CoupleMember
import com.example.data.CoupleSpace
import com.example.data.JustUsRepository
import com.example.data.LocalPrefs
import com.example.data.MediaUtils
import com.example.data.MemorySource
import com.example.data.MemoryType
import com.example.data.friendlyFirestoreMessage
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.webrtc.PeerConnection
import org.webrtc.SessionDescription
import org.webrtc.VideoSink

data class FloatingReactionEvent(
    val id: Long,
    val emoji: String,
    val fromPartner: Boolean
)

data class CallUiState(
    val activeCall: CallSession? = null,
    val incomingCall: CallSession? = null,
    val isOutgoing: Boolean = false,
    val isConnected: Boolean = false,
    val connectionLabel: String = "",
    val isMinimized: Boolean = false,
    val isMicMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isCameraEnabled: Boolean = false,
    val isScreenSharing: Boolean = false,
    val hasRemoteVideo: Boolean = false,
    val partnerAudioMuted: Boolean = false,
    val partnerCameraMuted: Boolean = false,
    val partnerScreenSharing: Boolean = false,
    val myRecordingConsent: Boolean = false,
    val partnerRecordingConsent: Boolean = false,
    val isRecordingVoiceMoment: Boolean = false,
    val voiceRecordingSeconds: Long = 0L,
    val callElapsedSeconds: Long = 0L,
    val autoSnapshotSaved: Boolean = false,
    val manualSnapshotsCount: Int = 0,
    val aiMomentsSavedCount: Int = 0,
    val aiAnalyzingMoment: Boolean = false,
    val isFrontCamera: Boolean = true,
    val floatingReaction: FloatingReactionEvent? = null
)

class CallSessionCoordinator(
    context: Context,
    private val repository: JustUsRepository,
    private val currentUserId: String,
    private val scope: CoroutineScope,
    private val onToast: (String) -> Unit
) {
    private val appContext = context.applicationContext

    private val _state = MutableStateFlow(CallUiState())
    val state: StateFlow<CallUiState> = _state.asStateFlow()

    val localVideoSink: VideoSink get() = webRtcManager.localVideoSink
    val remoteVideoSink: VideoSink get() = webRtcManager.remoteVideoSink
    val eglContext get() = webRtcManager.eglContext

    private var webRtcManager: WebRtcCallManager = createWebRtcManager()
    private val audioMomentRecorder = CallAudioMomentRecorder(appContext)

    private var activeCallJob: Job? = null
    private var iceCandidatesJob: Job? = null
    private var timerJob: Job? = null
    private var voiceTimerJob: Job? = null
    private var autoSnapshotJob: Job? = null
    private var ringTimeoutJob: Job? = null

    private var currentCouple: CoupleSpace? = null
    private var currentMyName: String = "My Love"
    private var currentPartner: CoupleMember? = null
    private var currentPrefs: LocalPrefs = LocalPrefs()

    private var activeCallId: String? = null
    private var lastAppliedOfferSeq: Long = 0L
    private var lastAppliedAnswerSeq: Long = 0L
    private var sentOfferSeq: Long = 0L
    private var lastReactionSeq: Long = 0L
    private var processedIceIds = mutableSetOf<String>()
    private var suppressRenegotiation = false
    private var isNegotiating = false
    private var wasCameraOnBeforeShare = false
    private var wasRecordingActive = false
    private var summarySavedCallIds = mutableSetOf<String>()
    private var autoSnapSavedCallIds = mutableSetOf<String>()
    private var dismissedCallIds = mutableSetOf<String>()
    private var aiAutoMomentCountByCall = mutableMapOf<String, Int>()

    init {
        JustUsCallService.onHangUpRequested = {
            scope.launch { hangUp() }
        }
        scope.launch {
            webRtcManager.isFrontCamera.collect { front ->
                _state.update { it.copy(isFrontCamera = front) }
            }
        }
    }

    fun acceptIncomingCallById(callId: String) {
        val candidate = _state.value.incomingCall?.takeIf { it.id == callId }
            ?: _state.value.incomingCall
        if (candidate != null) {
            acceptIncomingCall(candidate, withVideo = candidate.parsedCallType == CallType.VIDEO)
        }
    }

    fun updateContext(
        couple: CoupleSpace?,
        myName: String,
        partner: CoupleMember?,
        localPrefs: LocalPrefs
    ) {
        currentCouple = couple
        currentMyName = myName
        currentPartner = partner
        currentPrefs = localPrefs
    }

    fun onActiveCallsSnapshot(calls: List<CallSession>) {
        val currentId = activeCallId
        val ringingForMe = calls.firstOrNull { call ->
            call.id != currentId &&
                call.id !in dismissedCallIds &&
                call.parsedStatus == CallStatus.RINGING &&
                call.callerUid != currentUserId &&
                isCallRecent(call)
        }
        _state.update {
            if (currentId != null) it.copy(incomingCall = null)
            else it.copy(incomingCall = ringingForMe)
        }
    }

    private fun isCallRecent(call: CallSession): Boolean {
        val createdMs = call.createdAt?.toDate()?.time ?: return true
        return (System.currentTimeMillis() - createdMs) <= 180_000L
    }

    fun startOutgoingCall(callType: CallType) {
        val couple = currentCouple ?: run {
            onToast("Create or join your private space first.")
            return
        }
        if (couple.memberUids.size < 2) {
            onToast("Wait for your partner to join your space to call.")
            return
        }
        if (activeCallId != null) {
            _state.update { it.copy(isMinimized = false) }
            return
        }

        val isVideo = callType == CallType.VIDEO
        scope.launch {
            try {
                resetSessionTracking()
                suppressRenegotiation = true
                val initOk = webRtcManager.initializePeerConnection(
                    withCameraVideo = false,
                    audioConfig = buildAudioConfig(),
                    speakerOn = isVideo
                )
                if (!initOk) {
                    suppressRenegotiation = false
                    webRtcManager.releasePeerResources()
                    onToast("Could not initialize call audio/video on this device.")
                    return@launch
                }
                val cameraStarted = if (isVideo) {
                    val ok = webRtcManager.startCameraTrack()
                    if (!ok) {
                        onToast("Camera could not open — starting with voice only.")
                    }
                    ok
                } else {
                    false
                }
                val offerSdp = webRtcManager.createOfferSdp()
                suppressRenegotiation = false
                if (offerSdp.isNullOrBlank()) {
                    webRtcManager.releasePeerResources()
                    onToast("Could not initialize call audio/video.")
                    return@launch
                }

                sentOfferSeq = 1L
                lastAppliedOfferSeq = 1L
                lastAppliedAnswerSeq = 0L

                repository.createCall(
                    couple = couple,
                    callerName = currentMyName,
                    callType = callType,
                    offerSdp = offerSdp
                ).onSuccess { callId ->
                    activeCallId = callId
                    if (isVideo && !cameraStarted) {
                        repository.updateCallControls(
                            couple.id,
                            callId,
                            mapOf("cameraMutedUids" to FieldValue.arrayUnion(currentUserId))
                        )
                    }
                    _state.value = CallUiState(
                        activeCall = CallSession(
                            id = callId,
                            coupleId = couple.id,
                            callerUid = currentUserId,
                            callerName = currentMyName,
                            memberUids = couple.memberUids,
                            callType = callType.name,
                            status = CallStatus.RINGING.name,
                            offerSeq = 1L
                        ),
                        isOutgoing = true,
                        connectionLabel = "Ringing ${partnerDisplayName()}…",
                        isSpeakerOn = isVideo,
                        isCameraEnabled = cameraStarted
                    )
                    JustUsCallService.startCallForeground(appContext, partnerDisplayName(), cameraStarted)
                    com.example.audio.JustUsSoundManager.startOutgoingRingback()
                    startRingTimeout(couple.id, callId)
                    subscribeToCall(couple.id, callId)
                    startCallTimer()
                }.onFailure { err ->
                    webRtcManager.releasePeerResources()
                    onToast(friendlyFirestoreMessage(err))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                suppressRenegotiation = false
                webRtcManager.releasePeerResources()
                onToast(e.localizedMessage ?: "Call could not be started.")
            }
        }
    }

    fun acceptIncomingCall(call: CallSession, withVideo: Boolean) {
        val couple = currentCouple ?: return
        val offerSdp = call.offerSdp
        if (offerSdp.isNullOrBlank()) {
            onToast("Call offer expired.")
            return
        }

        scope.launch {
            try {
                resetSessionTracking()
                activeCallId = call.id
                suppressRenegotiation = true
                val initOk = webRtcManager.initializePeerConnection(
                    withCameraVideo = false,
                    audioConfig = buildAudioConfig(),
                    speakerOn = withVideo
                )
                if (!initOk) {
                    suppressRenegotiation = false
                    cleanupAfterCallEnd(endedCall = null)
                    onToast("Could not initialize call audio/video on this device.")
                    return@launch
                }
                // Unified Plan: ALWAYS setRemoteDescription(OFFER) BEFORE attaching local camera track
                // so callee reuses the offer's exact video transceiver instead of creating a second m-line.
                val remoteOk = webRtcManager.setRemoteDescription(SessionDescription.Type.OFFER, offerSdp)
                if (!remoteOk) {
                    suppressRenegotiation = false
                    cleanupAfterCallEnd(endedCall = null)
                    onToast("Could not connect call.")
                    return@launch
                }
                lastAppliedOfferSeq = call.offerSeq
                val cameraStarted = if (withVideo) {
                    val ok = webRtcManager.startCameraTrack()
                    if (!ok) {
                        onToast("Camera could not open — answered with audio only.")
                    }
                    ok
                } else {
                    false
                }
                val answerSdp = webRtcManager.createAnswerSdp()
                suppressRenegotiation = false
                if (answerSdp.isNullOrBlank()) {
                    cleanupAfterCallEnd(endedCall = null)
                    onToast("Could not prepare call answer.")
                    return@launch
                }

                _state.value = CallUiState(
                    activeCall = call.copy(status = CallStatus.ACTIVE.name),
                    isOutgoing = false,
                    connectionLabel = "Connecting…",
                    isSpeakerOn = withVideo,
                    isCameraEnabled = cameraStarted,
                    hasRemoteVideo = webRtcManager.hasRemoteVideo.value
                )

                repository.answerCall(
                    coupleId = couple.id,
                    callId = call.id,
                    answerSdp = answerSdp,
                    answerSeq = call.offerSeq
                ).onSuccess {
                    val camOp = if (cameraStarted) {
                        FieldValue.arrayRemove(currentUserId)
                    } else {
                        FieldValue.arrayUnion(currentUserId)
                    }
                    repository.updateCallControls(
                        couple.id,
                        call.id,
                        mapOf("cameraMutedUids" to camOp)
                    )
                    JustUsCallService.startCallForeground(appContext, partnerDisplayName(), cameraStarted)
                    subscribeToCall(couple.id, call.id)
                    startCallTimer()
                }.onFailure { err ->
                    cleanupAfterCallEnd(endedCall = null)
                    onToast(friendlyFirestoreMessage(err))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                suppressRenegotiation = false
                cleanupAfterCallEnd(endedCall = null)
                onToast(e.localizedMessage ?: "Could not accept call.")
            }
        }
    }

    fun declineIncomingCall(call: CallSession) {
        val couple = currentCouple ?: return
        dismissedCallIds.add(call.id)
        _state.update { it.copy(incomingCall = null) }
        scope.launch {
            repository.endCall(couple.id, call.id, CallStatus.DECLINED, 0L)
        }
    }

    fun hangUp() {
        val call = _state.value.activeCall ?: return
        val couple = currentCouple ?: return
        val elapsed = _state.value.callElapsedSeconds
        val wasConnected = _state.value.isConnected || call.parsedStatus == CallStatus.ACTIVE
        val targetStatus = when {
            wasConnected -> CallStatus.ENDED
            _state.value.isOutgoing -> CallStatus.MISSED
            else -> CallStatus.DECLINED
        }

        scope.launch {
            if (_state.value.isRecordingVoiceMoment) {
                stopAndSaveVoiceMomentInternal(showSavedToast = true)
            }
            maybeSaveCallSummaryMemory(call, elapsed, wasConnected)
            repository.endCall(couple.id, call.id, targetStatus, elapsed)
            cleanupAfterCallEnd(endedCall = null)
        }
    }

    fun toggleMicMute() {
        val callId = activeCallId ?: return
        val couple = currentCouple ?: return
        val nextMuted = !_state.value.isMicMuted
        webRtcManager.setMicrophoneMuted(nextMuted)
        _state.update { it.copy(isMicMuted = nextMuted) }
        scope.launch {
            val op = if (nextMuted) FieldValue.arrayUnion(currentUserId) else FieldValue.arrayRemove(currentUserId)
            repository.updateCallControls(couple.id, callId, mapOf("audioMutedUids" to op))
        }
    }

    fun toggleSpeakerphone() {
        val next = !_state.value.isSpeakerOn
        webRtcManager.setSpeakerphone(next)
        _state.update { it.copy(isSpeakerOn = next) }
    }

    fun toggleCamera() {
        val callId = activeCallId ?: return
        val couple = currentCouple ?: return
        val nextEnabled = !_state.value.isCameraEnabled
        if (nextEnabled && _state.value.isScreenSharing) {
            stopScreenShareInternal(restoreCamera = true)
        }
        val ok = webRtcManager.setCameraEnabled(nextEnabled)
        if (!ok && nextEnabled) {
            onToast("Camera could not start.")
            return
        }
        _state.update {
            it.copy(
                isCameraEnabled = nextEnabled,
                isSpeakerOn = if (nextEnabled) true else it.isSpeakerOn
            )
        }
        if (nextEnabled) {
            JustUsCallService.startCallForeground(appContext, partnerDisplayName(), isVideo = true)
            webRtcManager.setSpeakerphone(true)
        } else {
            JustUsCallService.startCallForeground(appContext, partnerDisplayName(), isVideo = _state.value.isScreenSharing)
        }
        scope.launch {
            val op = if (nextEnabled) FieldValue.arrayRemove(currentUserId) else FieldValue.arrayUnion(currentUserId)
            repository.updateCallControls(couple.id, callId, mapOf("cameraMutedUids" to op))
        }
    }

    fun switchCamera() {
        webRtcManager.switchCamera()
    }

    fun startScreenShare(projectionData: Intent) {
        val callId = activeCallId ?: return
        val couple = currentCouple ?: return
        scope.launch {
            wasCameraOnBeforeShare = _state.value.isCameraEnabled
            val deferred = JustUsCallService.prepareProjectionForeground(
                appContext,
                partnerDisplayName(),
                isVideo = true
            )
            val fgsOk = withTimeoutOrNull(3500L) { deferred.await() } ?: false
            if (!fgsOk) {
                onToast("Could not start screen sharing foreground service.")
                return@launch
            }
            val started = webRtcManager.startScreenShare(projectionData)
            if (!started) {
                JustUsCallService.downgradeFromProjection(appContext, partnerDisplayName(), wasCameraOnBeforeShare)
                onToast("Screen sharing failed to start.")
                return@launch
            }
            _state.update {
                it.copy(
                    isScreenSharing = true,
                    isCameraEnabled = false,
                    isSpeakerOn = true
                )
            }
            webRtcManager.setSpeakerphone(true)
            repository.updateCallControls(
                couple.id,
                callId,
                mapOf(
                    "screenSharingUid" to currentUserId,
                    "callType" to CallType.VIDEO.name
                )
            )
            onToast("Sharing your screen")
        }
    }

    fun stopScreenShare() {
        stopScreenShareInternal(restoreCamera = wasCameraOnBeforeShare)
    }

    private fun stopScreenShareInternal(restoreCamera: Boolean) {
        val callId = activeCallId ?: return
        val couple = currentCouple ?: return
        webRtcManager.stopScreenShare(restoreCamera = restoreCamera)
        JustUsCallService.downgradeFromProjection(appContext, partnerDisplayName(), restoreCamera)
        _state.update {
            it.copy(
                isScreenSharing = false,
                isCameraEnabled = restoreCamera
            )
        }
        scope.launch {
            repository.updateCallControls(
                couple.id,
                callId,
                mapOf("screenSharingUid" to FieldValue.delete())
            )
        }
    }

    fun setMinimized(minimized: Boolean) {
        _state.update { it.copy(isMinimized = minimized) }
    }

    fun captureCallPhotoMoment(manual: Boolean = true) {
        val call = _state.value.activeCall ?: return
        val couple = currentCouple ?: return
        scope.launch {
            val bitmap = webRtcManager.captureMomentSnapshot(preferRemote = true)
            if (bitmap == null) {
                if (manual) onToast("No active video or screen frame available to capture yet.")
                return@launch
            }
            val compressed = withContext(Dispatchers.IO) {
                MediaUtils.compressBitmapToBase64(bitmap)
            }
            bitmap.recycle()
            compressed.onSuccess { media ->
                val title = when {
                    _state.value.partnerScreenSharing || _state.value.isScreenSharing -> "Shared screen moment"
                    else -> "Video call moment with ${partnerDisplayName()}"
                }
                val caption = "Captured during a live call (${MediaUtils.formatDuration(_state.value.callElapsedSeconds)} in)."
                val source = if (manual) MemorySource.CALL_MANUAL else MemorySource.CALL_AUTO
                val customId = if (manual) null else "call_snap_${call.id}"
                repository.addMemory(
                    couple = couple,
                    authorName = currentMyName,
                    title = title,
                    caption = caption,
                    type = MemoryType.PHOTO,
                    dateMillis = System.currentTimeMillis(),
                    mediaBase64 = media.base64,
                    mediaMimeType = media.mimeType,
                    source = source,
                    sourceRefId = call.id,
                    customMemoryId = customId
                ).onSuccess {
                    _state.update {
                        it.copy(
                            autoSnapshotSaved = if (!manual) true else it.autoSnapshotSaved,
                            manualSnapshotsCount = if (manual) it.manualSnapshotsCount + 1 else it.manualSnapshotsCount
                        )
                    }
                    onToast(if (manual) "Call snapshot saved to Moments!" else "Auto-captured a call moment!")
                }.onFailure { err ->
                    if (manual) onToast(friendlyFirestoreMessage(err))
                }
            }.onFailure {
                if (manual) onToast("Could not compress snapshot.")
            }
        }
    }

    fun captureAiCallMoment(manual: Boolean = true) {
        val call = _state.value.activeCall ?: return
        val couple = currentCouple ?: return
        if (_state.value.aiAnalyzingMoment) return
        scope.launch {
            val rawBitmap = webRtcManager.captureMomentSnapshot(preferRemote = true)
            if (rawBitmap == null) {
                if (manual) onToast("No active video frame available yet.")
                return@launch
            }
            _state.update { it.copy(aiAnalyzingMoment = true) }
            try {
                // Downscale copy for fast multimodal AI vision check
                val aiBitmap = withContext(Dispatchers.Default) {
                    val scale = minOf(640f / rawBitmap.width.coerceAtLeast(1), 640f / rawBitmap.height.coerceAtLeast(1), 1f)
                    if (scale < 1f) {
                        Bitmap.createScaledBitmap(
                            rawBitmap,
                            (rawBitmap.width * scale).toInt().coerceAtLeast(1),
                            (rawBitmap.height * scale).toInt().coerceAtLeast(1),
                            true
                        )
                    } else rawBitmap
                }
                val analysisResult = JustUsAiService.analyzeCallMoment(
                    bitmap = aiBitmap,
                    partnerName = partnerDisplayName(),
                    forceCapture = manual
                )
                if (aiBitmap !== rawBitmap) aiBitmap.recycle()

                val analysis = analysisResult.getOrElse { err ->
                    if (manual) onToast(err.localizedMessage ?: "AI moment analysis failed.")
                    return@launch
                }

                if (!analysis.isSpecial && !manual) {
                    return@launch
                }

                val compressed = withContext(Dispatchers.IO) {
                    MediaUtils.compressBitmapToBase64(rawBitmap, maxEdgePx = 1080, maxBase64Chars = 520_000)
                }
                compressed.onSuccess { media ->
                    val prefix = if (analysis.category == "FUNNY") "😂" else "💕"
                    val fullTitle = "$prefix ${analysis.title}".take(100)
                    val categoryLabel = if (analysis.category == "FUNNY") "Funny AI moment" else "Romantic AI moment"
                    val caption = "${analysis.caption}\n($categoryLabel • ${MediaUtils.formatDuration(_state.value.callElapsedSeconds)} in)".take(1000)
                    val source = if (manual) MemorySource.CALL_MANUAL else MemorySource.CALL_AUTO
                    val countBefore = aiAutoMomentCountByCall[call.id] ?: 0
                    val customId = if (manual) null else "call_ai_${call.id}_${countBefore + 1}"
                    repository.addMemory(
                        couple = couple,
                        authorName = currentMyName,
                        title = fullTitle,
                        caption = caption,
                        type = MemoryType.PHOTO,
                        dateMillis = System.currentTimeMillis(),
                        mediaBase64 = media.base64,
                        mediaMimeType = media.mimeType,
                        source = source,
                        sourceRefId = call.id,
                        customMemoryId = customId
                    ).onSuccess {
                        if (!manual) {
                            aiAutoMomentCountByCall[call.id] = countBefore + 1
                        }
                        _state.update {
                            it.copy(
                                autoSnapshotSaved = if (!manual) true else it.autoSnapshotSaved,
                                manualSnapshotsCount = if (manual) it.manualSnapshotsCount + 1 else it.manualSnapshotsCount,
                                aiMomentsSavedCount = it.aiMomentsSavedCount + 1
                            )
                        }
                        onToast(
                            if (manual) "AI saved: $fullTitle"
                            else "✨ AI caught a ${analysis.category.lowercase()} moment!"
                        )
                    }.onFailure { err ->
                        if (manual) onToast(friendlyFirestoreMessage(err))
                    }
                }.onFailure {
                    if (manual) onToast("Could not compress snapshot.")
                }
            } finally {
                rawBitmap.recycle()
                _state.update { it.copy(aiAnalyzingMoment = false) }
            }
        }
    }

    fun toggleRecordingConsent() {
        val call = _state.value.activeCall ?: return
        val couple = currentCouple ?: return
        scope.launch {
            if (_state.value.isRecordingVoiceMoment) {
                stopAndSaveVoiceMomentInternal(showSavedToast = true)
                return@launch
            }
            val nextConsent = !_state.value.myRecordingConsent
            val updates = mutableMapOf<String, Any>(
                "recordingConsentUids" to if (nextConsent) {
                    FieldValue.arrayUnion(currentUserId)
                } else {
                    FieldValue.arrayRemove(currentUserId)
                }
            )
            val partnerAlreadyConsented = _state.value.partnerRecordingConsent
            if (nextConsent && partnerAlreadyConsented) {
                updates["recordingActive"] = true
            }
            repository.updateCallControls(couple.id, call.id, updates)
            if (nextConsent && !partnerAlreadyConsented) {
                onToast("Waiting for ${partnerDisplayName()} to allow voice moment recording.")
            }
        }
    }

    fun sendLiveReaction(emoji: String) {
        val call = _state.value.activeCall ?: return
        val couple = currentCouple ?: return
        val nextSeq = maxOf(call.liveReactionSeq, lastReactionSeq) + 1L
        lastReactionSeq = nextSeq
        _state.update {
            it.copy(floatingReaction = FloatingReactionEvent(nextSeq, emoji, fromPartner = false))
        }
        scope.launch {
            repository.updateCallControls(
                couple.id,
                call.id,
                mapOf(
                    "liveReactionEmoji" to emoji,
                    "liveReactionSenderUid" to currentUserId,
                    "liveReactionSeq" to nextSeq
                )
            )
        }
    }

    suspend fun teardownForSignOut() {
        val call = _state.value.activeCall
        val couple = currentCouple
        if (call != null && couple != null) {
            runCatching {
                repository.endCall(couple.id, call.id, CallStatus.ENDED, _state.value.callElapsedSeconds)
            }
        }
        cleanupAfterCallEnd(endedCall = null)
    }

    fun dispose() {
        JustUsCallService.onHangUpRequested = null
        activeCallJob?.cancel()
        iceCandidatesJob?.cancel()
        timerJob?.cancel()
        voiceTimerJob?.cancel()
        autoSnapshotJob?.cancel()
        audioMomentRecorder.cancel()
        webRtcManager.disposeAll()
        JustUsCallService.stopCallService(appContext)
    }

    private fun subscribeToCall(coupleId: String, callId: String) {
        activeCallJob?.cancel()
        iceCandidatesJob?.cancel()

        activeCallJob = scope.launch {
            repository.observeCall(coupleId, callId, currentUserId).collect { session ->
                if (session == null || session.isTerminal()) {
                    val lastState = _state.value
                    val wasConnected = lastState.isConnected || session?.parsedStatus == CallStatus.ENDED
                    if (lastState.isRecordingVoiceMoment) {
                        audioMomentRecorder.cancel()
                    }
                    if (session != null) {
                        maybeSaveCallSummaryMemory(session, lastState.callElapsedSeconds, wasConnected)
                    }
                    cleanupAfterCallEnd(session)
                    return@collect
                }
                handleCallSessionUpdate(coupleId, session)
            }
        }

        iceCandidatesJob = scope.launch {
            repository.observeIceCandidates(coupleId, callId, currentUserId).collect { docs ->
                for (doc in docs) {
                    if (doc.senderUid != currentUserId && processedIceIds.add(doc.id)) {
                        webRtcManager.addRemoteIceCandidate(
                            doc.sdpMid,
                            doc.sdpMLineIndex.toInt(),
                            doc.sdp
                        )
                    }
                }
            }
        }
    }

    private suspend fun handleCallSessionUpdate(coupleId: String, session: CallSession) {
        val partnerUid = currentPartner?.userId
        val partnerAudioMuted = partnerUid != null && partnerUid in session.audioMutedUids
        val partnerCameraMuted = partnerUid != null && partnerUid in session.cameraMutedUids
        val partnerScreen = session.screenSharingUid != null && session.screenSharingUid != currentUserId
        val myConsent = currentUserId in session.recordingConsentUids
        val partnerConsent = partnerUid != null && partnerUid in session.recordingConsentUids

        if (session.liveReactionSeq > lastReactionSeq && !session.liveReactionEmoji.isNullOrBlank()) {
            lastReactionSeq = session.liveReactionSeq
            val fromPartner = session.liveReactionSenderUid != currentUserId
            _state.update {
                it.copy(
                    floatingReaction = FloatingReactionEvent(
                        id = session.liveReactionSeq,
                        emoji = session.liveReactionEmoji,
                        fromPartner = fromPartner
                    )
                )
            }
        }

        // Handle answer arriving for our latest offer
        if (session.answerSeq > lastAppliedAnswerSeq &&
            session.answerSeq == sentOfferSeq &&
            !session.answerSdp.isNullOrBlank()
        ) {
            lastAppliedAnswerSeq = session.answerSeq
            suppressRenegotiation = true
            webRtcManager.setRemoteDescription(SessionDescription.Type.ANSWER, session.answerSdp)
            suppressRenegotiation = false
        }

        // Handle mid-call renegotiation offer from partner with polite/impolite glare guard
        if (session.offerSeq > lastAppliedOfferSeq &&
            session.offerSeq != sentOfferSeq &&
            !session.offerSdp.isNullOrBlank()
        ) {
            val isPolite = session.callerUid != currentUserId
            if (!isNegotiating || isPolite) {
                lastAppliedOfferSeq = session.offerSeq
                suppressRenegotiation = true
                val ok = webRtcManager.setRemoteDescription(SessionDescription.Type.OFFER, session.offerSdp)
                if (ok) {
                    val answerSdp = webRtcManager.createAnswerSdp()
                    if (!answerSdp.isNullOrBlank()) {
                        repository.sendRenegotiationAnswer(coupleId, session.id, answerSdp, session.offerSeq)
                    }
                }
                suppressRenegotiation = false
            }
        }

        if (session.parsedStatus == CallStatus.ACTIVE) {
            ringTimeoutJob?.cancel()
            com.example.audio.JustUsSoundManager.stopOutgoingRingback()
        }

        if (!partnerCameraMuted || partnerScreen) {
            webRtcManager.syncRemoteVideoTracksFromTransceivers()
        }

        // Both partners consented -> activate local audio moment recorder
        val shouldRecordNow = session.recordingActive && myConsent && partnerConsent
        if (shouldRecordNow && !wasRecordingActive) {
            wasRecordingActive = true
            startLocalVoiceMomentRecorder(coupleId, session.id)
        } else if (!shouldRecordNow && wasRecordingActive) {
            wasRecordingActive = false
            voiceTimerJob?.cancel()
            audioMomentRecorder.cancel()
            _state.update { it.copy(isRecordingVoiceMoment = false, voiceRecordingSeconds = 0L) }
            onToast("Voice moment saved to Our Moments!")
        }

        val statusLabel = when {
            _state.value.isConnected -> MediaUtils.formatDuration(_state.value.callElapsedSeconds)
            session.parsedStatus == CallStatus.ACTIVE -> "Connecting audio…"
            _state.value.isOutgoing -> "Ringing ${partnerDisplayName()}…"
            else -> "Connecting…"
        }

        _state.update {
            it.copy(
                activeCall = session,
                connectionLabel = statusLabel,
                partnerAudioMuted = partnerAudioMuted,
                partnerCameraMuted = partnerCameraMuted,
                partnerScreenSharing = partnerScreen,
                myRecordingConsent = myConsent,
                partnerRecordingConsent = partnerConsent
            )
        }
    }

    private fun startLocalVoiceMomentRecorder(coupleId: String, callId: String) {
        audioMomentRecorder.start().onSuccess {
            webRtcManager.setAudioMomentSampleListener { pcm, sr, ch ->
                audioMomentRecorder.onPcmSamples(pcm, sr, ch)
            }
            _state.update { it.copy(isRecordingVoiceMoment = true, voiceRecordingSeconds = 0L) }
            voiceTimerJob?.cancel()
            voiceTimerJob = scope.launch {
                var sec = 0L
                while (sec < 60L && _state.value.isRecordingVoiceMoment) {
                    delay(1000L)
                    sec++
                    _state.update { it.copy(voiceRecordingSeconds = sec) }
                }
                if (_state.value.isRecordingVoiceMoment && currentCouple?.id == coupleId && activeCallId == callId) {
                    stopAndSaveVoiceMomentInternal(showSavedToast = true)
                }
            }
        }.onFailure {
            onToast("Could not start voice moment recording.")
        }
    }

    private suspend fun stopAndSaveVoiceMomentInternal(showSavedToast: Boolean) {
        val call = _state.value.activeCall
        val couple = currentCouple
        wasRecordingActive = false
        voiceTimerJob?.cancel()
        webRtcManager.setAudioMomentSampleListener(null)
        _state.update { it.copy(isRecordingVoiceMoment = false, voiceRecordingSeconds = 0L) }

        val encoded = withContext(Dispatchers.IO) { audioMomentRecorder.stopAndEncode() }
        if (call != null && couple != null) {
            repository.updateCallControls(
                couple.id,
                call.id,
                mapOf(
                    "recordingActive" to false,
                    "recordingConsentUids" to emptyList<String>()
                )
            )
        }
        encoded.onSuccess { (media, duration) ->
            if (call != null && couple != null) {
                repository.addMemory(
                    couple = couple,
                    authorName = currentMyName,
                    title = "Call voice clip with ${partnerDisplayName()}",
                    caption = "Recorded together during a live call (${MediaUtils.formatDuration(duration)}).",
                    type = MemoryType.VOICE,
                    dateMillis = System.currentTimeMillis(),
                    mediaBase64 = media.base64,
                    mediaMimeType = media.mimeType,
                    durationSec = duration,
                    source = MemorySource.CALL_MANUAL,
                    sourceRefId = call.id
                ).onSuccess {
                    if (showSavedToast) onToast("Call voice clip saved to Our Moments!")
                }.onFailure { err ->
                    onToast(friendlyFirestoreMessage(err))
                }
            }
        }.onFailure { err ->
            onToast(err.localizedMessage ?: "Voice clip was too short.")
        }
    }

    private suspend fun maybeSaveCallSummaryMemory(
        call: CallSession,
        elapsedSec: Long,
        wasConnected: Boolean
    ) {
        if (!currentPrefs.autoSaveCallMoments) return
        if (!wasConnected || elapsedSec < 15L) return
        if (!summarySavedCallIds.add(call.id)) return
        val couple = currentCouple ?: return
        val typeLabel = if (call.parsedCallType == CallType.VIDEO) "Video call" else "Voice call"
        repository.addMemory(
            couple = couple,
            authorName = currentMyName,
            title = "$typeLabel with ${partnerDisplayName()}",
            caption = "Spent ${MediaUtils.formatDuration(elapsedSec)} together on JustUs.",
            type = MemoryType.MILESTONE,
            dateMillis = System.currentTimeMillis(),
            source = MemorySource.CALL_AUTO,
            sourceRefId = call.id,
            customMemoryId = "call_summary_${call.id}"
        )
    }

    private fun scheduleAutoSnapshotIfEnabled() {
        val call = _state.value.activeCall ?: return
        if (!currentPrefs.autoSaveCallMoments) return
        if (autoSnapshotJob?.isActive == true) return
        autoSnapshotJob = scope.launch {
            delay(8_000L)
            while (activeCallId == call.id && currentPrefs.autoSaveCallMoments) {
                val current = _state.value
                val savedSoFar = aiAutoMomentCountByCall[call.id] ?: 0
                if (savedSoFar >= 6) break
                if (current.activeCall?.id == call.id &&
                    current.isConnected &&
                    current.hasRemoteVideo &&
                    !current.aiAnalyzingMoment
                ) {
                    captureAiCallMoment(manual = false)
                }
                delay(28_000L)
            }
        }
    }

    private fun startCallTimer() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (activeCallId != null) {
                delay(1000L)
                if (_state.value.isConnected) {
                    _state.update {
                        val nextSec = it.callElapsedSeconds + 1L
                        it.copy(
                            callElapsedSeconds = nextSec,
                            connectionLabel = MediaUtils.formatDuration(nextSec)
                        )
                    }
                }
            }
        }
    }

    private fun startRingTimeout(coupleId: String, callId: String) {
        ringTimeoutJob?.cancel()
        ringTimeoutJob = scope.launch {
            delay(45_000L)
            val current = _state.value
            if (activeCallId == callId && current.isOutgoing && !current.isConnected && current.activeCall?.parsedStatus == CallStatus.RINGING) {
                com.example.audio.JustUsSoundManager.stopOutgoingRingback()
                repository.endCall(coupleId, callId, CallStatus.MISSED, 0L)
                onToast("No answer from ${partnerDisplayName()}.")
                cleanupAfterCallEnd(endedCall = null)
            }
        }
    }

    private fun cleanupAfterCallEnd(endedCall: CallSession?) {
        activeCallJob?.cancel()
        iceCandidatesJob?.cancel()
        timerJob?.cancel()
        voiceTimerJob?.cancel()
        autoSnapshotJob?.cancel()
        ringTimeoutJob?.cancel()
        com.example.audio.JustUsSoundManager.stopOutgoingRingback()

        webRtcManager.setAudioMomentSampleListener(null)
        audioMomentRecorder.cancel()
        webRtcManager.releasePeerResources()
        JustUsCallService.stopCallService(appContext)

        if (endedCall != null && endedCall.id == activeCallId) {
            when (endedCall.parsedStatus) {
                CallStatus.DECLINED -> onToast("${partnerDisplayName()} declined the call.")
                CallStatus.MISSED -> onToast("Call missed.")
                CallStatus.ENDED -> onToast("Call ended.")
                else -> Unit
            }
        }
        activeCallId = null
        resetSessionTracking()
        _state.value = CallUiState()
    }

    private fun resetSessionTracking() {
        lastAppliedOfferSeq = 0L
        lastAppliedAnswerSeq = 0L
        sentOfferSeq = 0L
        lastReactionSeq = 0L
        processedIceIds.clear()
        suppressRenegotiation = false
        isNegotiating = false
        wasCameraOnBeforeShare = false
        wasRecordingActive = false
    }

    private fun partnerDisplayName(): String =
        currentPrefs.partnerNickname.ifBlank {
            currentPartner?.displayName?.ifBlank { "Partner" } ?: "Partner"
        }

    private fun buildAudioConfig(): CallAudioConfig = CallAudioConfig(
        turnUrl = currentPrefs.turnServerUrl,
        turnUsername = currentPrefs.turnUsername,
        turnCredential = currentPrefs.turnCredential
    )

    private fun createWebRtcManager(): WebRtcCallManager = WebRtcCallManager(
        context = appContext,
        onLocalIceCandidate = { sdpMid, sdpMLineIndex, sdp ->
            val callId = activeCallId ?: return@WebRtcCallManager
            val couple = currentCouple ?: return@WebRtcCallManager
            scope.launch {
                repository.addIceCandidate(couple, callId, sdpMid, sdpMLineIndex, sdp)
            }
        },
        onRenegotiationNeededCallback = {
            val activeSession = _state.value.activeCall
            val canRenegotiate = activeCallId != null &&
                activeSession != null &&
                (activeSession.parsedStatus == CallStatus.ACTIVE || _state.value.isConnected)
            if (!suppressRenegotiation && !isNegotiating && canRenegotiate) {
                val call = activeSession
                val couple = currentCouple ?: return@WebRtcCallManager
                isNegotiating = true
                scope.launch {
                    try {
                        val offerSdp = webRtcManager.createOfferSdp()
                        if (!offerSdp.isNullOrBlank()) {
                            val freshSeq = _state.value.activeCall?.offerSeq ?: call.offerSeq
                            val nextSeq = maxOf(freshSeq, sentOfferSeq) + 1L
                            sentOfferSeq = nextSeq
                            lastAppliedOfferSeq = nextSeq
                            val nextType = if (_state.value.isCameraEnabled || _state.value.isScreenSharing) {
                                CallType.VIDEO
                            } else null
                            repository.sendRenegotiationOffer(couple.id, call.id, offerSdp, nextSeq, nextType)
                        }
                    } finally {
                        isNegotiating = false
                    }
                }
            }
        },
        onConnectionStateChanged = { pcState ->
            when (pcState) {
                PeerConnection.PeerConnectionState.CONNECTED -> {
                    ringTimeoutJob?.cancel()
                    com.example.audio.JustUsSoundManager.stopOutgoingRingback()
                    _state.update {
                        it.copy(
                            isConnected = true,
                            connectionLabel = MediaUtils.formatDuration(it.callElapsedSeconds)
                        )
                    }
                    scheduleAutoSnapshotIfEnabled()
                }
                PeerConnection.PeerConnectionState.FAILED,
                PeerConnection.PeerConnectionState.DISCONNECTED -> {
                    if (_state.value.isConnected) {
                        _state.update { it.copy(connectionLabel = "Reconnecting…") }
                    }
                }
                else -> Unit
            }
        },
        onRemoteVideoAvailable = { available ->
            _state.update { it.copy(hasRemoteVideo = available) }
            if (available) {
                scheduleAutoSnapshotIfEnabled()
            }
        },
        onScreenShareEndedBySystem = {
            scope.launch {
                stopScreenShareInternal(restoreCamera = wasCameraOnBeforeShare)
            }
        }
    )
}
