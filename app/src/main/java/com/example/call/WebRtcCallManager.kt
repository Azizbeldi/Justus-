package com.example.call

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.projection.MediaProjection
import android.os.Build
import android.os.PowerManager
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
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
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpSender
import org.webrtc.RtpTransceiver
import org.webrtc.ScreenCapturerAndroid
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoCapturer
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

class SnapshotProxySink : VideoSink {
    @Volatile
    private var delegate: VideoSink? = null

    @Volatile
    private var pendingCapture: CompletableDeferred<Bitmap?>? = null

    @Volatile
    var hasFrames: Boolean = false
        private set

    fun setDelegate(sink: VideoSink?) {
        delegate = sink
    }

    fun clearDelegateIfMatches(sink: VideoSink?) {
        if (delegate === sink) {
            delegate = null
        }
    }

    suspend fun captureNextFrameBitmap(timeoutMs: Long = 2000L): Bitmap? {
        val deferred = CompletableDeferred<Bitmap?>()
        pendingCapture = deferred
        return withTimeoutOrNull(timeoutMs) {
            deferred.await()
        }.also {
            if (pendingCapture === deferred) pendingCapture = null
        }
    }

    override fun onFrame(frame: VideoFrame) {
        hasFrames = true
        delegate?.onFrame(frame)
        val captureTarget = pendingCapture
        if (captureTarget != null) {
            pendingCapture = null
            val bmp = runCatching { videoFrameToBitmap(frame) }.getOrNull()
            captureTarget.complete(bmp)
        }
    }

    private fun videoFrameToBitmap(frame: VideoFrame): Bitmap? {
        val i420 = frame.buffer.toI420() ?: return null
        return try {
            val width = i420.width
            val height = i420.height
            if (width <= 0 || height <= 0) return null

            val nv21 = ByteArray(width * height * 3 / 2)
            val yBuffer = i420.dataY
            val uBuffer = i420.dataU
            val vBuffer = i420.dataV
            val yStride = i420.strideY
            val uStride = i420.strideU
            val vStride = i420.strideV

            var pos = 0
            for (row in 0 until height) {
                yBuffer.position(row * yStride)
                yBuffer.get(nv21, pos, width)
                pos += width
            }
            val chromaWidth = (width + 1) / 2
            val chromaHeight = (height + 1) / 2
            for (row in 0 until chromaHeight) {
                for (col in 0 until chromaWidth) {
                    val vByte = vBuffer.get(row * vStride + col)
                    val uByte = uBuffer.get(row * uStride + col)
                    if (pos + 1 < nv21.size) {
                        nv21[pos++] = vByte
                        nv21[pos++] = uByte
                    }
                }
            }

            val yuvImage = YuvImage(nv21, ImageFormat.NV21, width, height, null)
            val out = ByteArrayOutputStream()
            yuvImage.compressToJpeg(Rect(0, 0, width, height), 88, out)
            val bytes = out.toByteArray()
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            if (frame.rotation != 0) {
                val matrix = Matrix().apply { postRotate(frame.rotation.toFloat()) }
                val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                if (rotated !== decoded) decoded.recycle()
                rotated
            } else {
                decoded
            }
        } finally {
            i420.release()
        }
    }
}

data class CallAudioConfig(
    val turnUrl: String = "",
    val turnUsername: String = "",
    val turnCredential: String = ""
)

class WebRtcCallManager(
    context: Context,
    private val onLocalIceCandidate: (sdpMid: String, sdpMLineIndex: Int, sdp: String) -> Unit,
    private val onRenegotiationNeededCallback: () -> Unit,
    private val onConnectionStateChanged: (PeerConnection.PeerConnectionState) -> Unit,
    private val onRemoteVideoAvailable: (Boolean) -> Unit,
    private val onScreenShareEndedBySystem: () -> Unit
) {
    private val appContext = context.applicationContext

    @Volatile
    private var eglBaseInstance: EglBase? = null
    private val eglLock = Any()

    val eglContext: EglBase.Context?
        get() = getOrCreateEglBase()?.eglBaseContext

    val localVideoSink = SnapshotProxySink()
    val remoteVideoSink = SnapshotProxySink()

    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var factory: PeerConnectionFactory? = null
    private var audioDeviceModule: JavaAudioDeviceModule? = null
    private var peerConnection: PeerConnection? = null

    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null

    private var cameraCapturer: VideoCapturer? = null
    private var cameraTextureHelper: SurfaceTextureHelper? = null
    private var cameraVideoSource: VideoSource? = null
    private var cameraVideoTrack: VideoTrack? = null
    private var cameraCaptureWidth: Int = 640
    private var cameraCaptureHeight: Int = 480
    private var cameraCaptureFps: Int = 24

    private var screenCapturer: ScreenCapturerAndroid? = null
    private var screenTextureHelper: SurfaceTextureHelper? = null
    private var screenVideoSource: VideoSource? = null
    private var screenVideoTrack: VideoTrack? = null

    private var videoSender: RtpSender? = null
    private var remoteVideoTrack: VideoTrack? = null
    private val pendingRemoteIce = mutableListOf<IceCandidate>()
    private var hasRemoteDescription = false

    private val _connectionState = MutableStateFlow(PeerConnection.PeerConnectionState.NEW)
    val connectionState: StateFlow<PeerConnection.PeerConnectionState> = _connectionState.asStateFlow()

    private val _hasRemoteVideo = MutableStateFlow(false)
    val hasRemoteVideo: StateFlow<Boolean> = _hasRemoteVideo.asStateFlow()

    private val _isScreenSharing = MutableStateFlow(false)
    val isScreenSharing: StateFlow<Boolean> = _isScreenSharing.asStateFlow()

    private val _isFrontCamera = MutableStateFlow(true)
    val isFrontCamera: StateFlow<Boolean> = _isFrontCamera.asStateFlow()

    private var audioFocusRequest: AudioFocusRequest? = null
    private var proximityWakeLock: PowerManager.WakeLock? = null
    private var currentSpeakerOn = false

    @Volatile
    private var audioMomentSampleListener: ((ByteArray, Int, Int) -> Unit)? = null

    companion object {
        private const val TAG = "WebRtcCallManager"

        @Volatile
        private var factoryInitialized = false
        private val factoryLock = Any()

        private fun ensureFactoryInitialized(context: Context): Boolean = synchronized(factoryLock) {
            if (factoryInitialized) return true
            return runCatching {
                PeerConnectionFactory.initialize(
                    PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                        .setEnableInternalTracer(false)
                        .createInitializationOptions()
                )
                factoryInitialized = true
                true
            }.getOrDefault(false)
        }
    }

    private fun getOrCreateEglBase(): EglBase? = synchronized(eglLock) {
        if (eglBaseInstance == null) {
            eglBaseInstance = runCatching { EglBase.create() }.getOrNull()
        }
        eglBaseInstance
    }

    fun setAudioMomentSampleListener(listener: ((ByteArray, Int, Int) -> Unit)?) {
        audioMomentSampleListener = listener
    }

    fun initializePeerConnection(
        withCameraVideo: Boolean,
        audioConfig: CallAudioConfig,
        speakerOn: Boolean
    ): Boolean {
        releasePeerResources()
        if (!ensureFactoryInitialized(appContext)) return false

        val createdEgl = getOrCreateEglBase()

        val adm = runCatching {
            JavaAudioDeviceModule.builder(appContext)
                .setUseHardwareAcousticEchoCanceler(true)
                .setUseHardwareNoiseSuppressor(true)
                .setSamplesReadyCallback { audioSamples ->
                    runCatching {
                        audioMomentSampleListener?.invoke(
                            audioSamples.data,
                            audioSamples.sampleRate,
                            audioSamples.channelCount
                        )
                    }
                }
                .createAudioDeviceModule()
        }.getOrNull() ?: return false
        audioDeviceModule = adm

        val encoderFactory = createdEgl?.eglBaseContext?.let {
            runCatching { DefaultVideoEncoderFactory(it, true, true) }.getOrNull()
        }
        val decoderFactory = createdEgl?.eglBaseContext?.let {
            runCatching { DefaultVideoDecoderFactory(it) }.getOrNull()
        }

        val pcf = runCatching {
            PeerConnectionFactory.builder()
                .setAudioDeviceModule(adm)
                .apply {
                    if (encoderFactory != null) setVideoEncoderFactory(encoderFactory)
                    if (decoderFactory != null) setVideoDecoderFactory(decoderFactory)
                }
                .createPeerConnectionFactory()
        }.getOrNull() ?: run {
            releasePeerResources()
            return false
        }
        factory = pcf

        val iceServers = mutableListOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun3.l.google.com:19302").createIceServer()
        )
        if (audioConfig.turnUrl.isNotBlank()) {
            runCatching {
                val builder = PeerConnection.IceServer.builder(audioConfig.turnUrl.trim())
                if (audioConfig.turnUsername.isNotBlank()) builder.setUsername(audioConfig.turnUsername.trim())
                if (audioConfig.turnCredential.isNotBlank()) builder.setPassword(audioConfig.turnCredential.trim())
                iceServers.add(builder.createIceServer())
            }
        }

        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            tcpCandidatePolicy = PeerConnection.TcpCandidatePolicy.ENABLED
            enableDscp = true
        }

        val pc = pcf.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(newState: PeerConnection.SignalingState?) = Unit
            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) = Unit
            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
            override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) = Unit

            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate != null) {
                    onLocalIceCandidate(
                        candidate.sdpMid ?: "0",
                        candidate.sdpMLineIndex,
                        candidate.sdp
                    )
                }
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit

            override fun onAddStream(stream: MediaStream?) {
                val track = stream?.videoTracks?.firstOrNull()
                if (track != null) {
                    attachRemoteVideoTrack(track)
                }
            }

            override fun onRemoveStream(stream: MediaStream?) = Unit
            override fun onDataChannel(dataChannel: DataChannel?) = Unit
            override fun onRenegotiationNeeded() {
                onRenegotiationNeededCallback()
            }

            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                val track = receiver?.track()
                if (track is VideoTrack) {
                    attachRemoteVideoTrack(track)
                }
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track()
                if (track is VideoTrack) {
                    attachRemoteVideoTrack(track)
                }
            }

            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                if (newState != null) {
                    _connectionState.value = newState
                    onConnectionStateChanged(newState)
                }
            }
        })
        if (pc == null) {
            releasePeerResources()
            return false
        }
        peerConnection = pc

        configureAudioRouting(speakerOn)

        val audioOk = runCatching {
            val audioConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            }
            val aSource = pcf.createAudioSource(audioConstraints)
            audioSource = aSource
            val aTrack = pcf.createAudioTrack("JUSTUS_AUDIO_0", aSource)
            aTrack.setEnabled(true)
            localAudioTrack = aTrack
            pc.addTrack(aTrack, listOf("justus_stream"))
            true
        }.getOrDefault(false)

        if (!audioOk) {
            releasePeerResources()
            return false
        }

        if (withCameraVideo) {
            val camStarted = runCatching { startCameraTrackInternal() }.getOrDefault(false)
            if (!camStarted) {
                Log.w(TAG, "Camera failed to start during PeerConnection initialization")
            }
        }
        return true
    }

    private fun attachRemoteVideoTrack(track: VideoTrack) {
        runCatching {
            track.setEnabled(true)
            if (remoteVideoTrack !== track) {
                remoteVideoTrack?.removeSink(remoteVideoSink)
                remoteVideoTrack = track
            }
            track.removeSink(remoteVideoSink)
            track.addSink(remoteVideoSink)
        }.onFailure {
            Log.w(TAG, "Failed to attach remote video sink: ${it.localizedMessage}")
        }
        _hasRemoteVideo.value = true
        onRemoteVideoAvailable(true)
    }

    /**
     * Unified Plan safety net: inspects transceivers after setRemoteDescription
     * so remote video tracks are guaranteed enabled & attached to remoteVideoSink
     * even if onTrack fired before the sink or track state stabilized.
     */
    fun syncRemoteVideoTracksFromTransceivers() {
        val pc = peerConnection ?: return
        runCatching {
            val videoTransceiver = pc.transceivers.firstOrNull {
                it.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO
            }
            val track = videoTransceiver?.receiver?.track()
            if (track is VideoTrack && track.state() != MediaStreamTrack.State.ENDED) {
                attachRemoteVideoTrack(track)
            }
        }.onFailure {
            Log.w(TAG, "syncRemoteVideoTracksFromTransceivers failed: ${it.localizedMessage}")
        }
    }

    fun startCameraTrack(): Boolean {
        if (_isScreenSharing.value) {
            stopScreenShareInternal()
        }
        return startCameraTrackInternal()
    }

    private fun findVideoTransceiver(pc: PeerConnection): RtpTransceiver? =
        runCatching {
            pc.transceivers.firstOrNull { it.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO }
        }.getOrNull()

    private fun ensureSendRecvDirection(pc: PeerConnection) {
        val transceiver = findVideoTransceiver(pc) ?: return
        runCatching {
            if (transceiver.direction != RtpTransceiver.RtpTransceiverDirection.SEND_RECV) {
                transceiver.direction = RtpTransceiver.RtpTransceiverDirection.SEND_RECV
            }
        }.onFailure {
            Log.w(TAG, "Failed to update transceiver direction: ${it.localizedMessage}")
        }
    }

    private fun startCameraTrackInternal(): Boolean {
        val pcf = factory ?: return false
        val pc = peerConnection ?: return false
        if (cameraVideoTrack != null) {
            cameraVideoTrack?.setEnabled(true)
            cameraVideoTrack?.removeSink(localVideoSink)
            cameraVideoTrack?.addSink(localVideoSink)
            bindLocalVideoTrackToTransceiver(pc, cameraVideoTrack!!)
            runCatching { cameraCapturer?.startCapture(cameraCaptureWidth, cameraCaptureHeight, cameraCaptureFps) }
                .onFailure { Log.w(TAG, "Resume camera capture warning: ${it.localizedMessage}") }
            return true
        }
        val eglCtx = getOrCreateEglBase()?.eglBaseContext ?: return false
        val selection = runCatching { createCameraCapturerWithFormat() }.getOrNull() ?: run {
            Log.e(TAG, "No camera capturer available on device")
            return false
        }
        val capturer = selection.capturer
        cameraCaptureWidth = selection.width
        cameraCaptureHeight = selection.height
        cameraCaptureFps = selection.fps

        val texHelper = runCatching {
            SurfaceTextureHelper.create("CameraCaptureThread", eglCtx)
        }.getOrNull() ?: run {
            runCatching { capturer.dispose() }
            return false
        }
        val vSource = runCatching { pcf.createVideoSource(capturer.isScreencast) }.getOrNull() ?: run {
            runCatching { capturer.dispose() }
            runCatching { texHelper.dispose() }
            return false
        }
        val started = runCatching {
            capturer.initialize(texHelper, appContext, vSource.capturerObserver)
            capturer.startCapture(cameraCaptureWidth, cameraCaptureHeight, cameraCaptureFps)
            true
        }.getOrElse { primaryErr ->
            Log.w(TAG, "Primary camera capture (${cameraCaptureWidth}x${cameraCaptureHeight}@$cameraCaptureFps) failed: ${primaryErr.localizedMessage}, trying 640x480 fallback")
            runCatching {
                cameraCaptureWidth = 640
                cameraCaptureHeight = 480
                cameraCaptureFps = 24
                capturer.startCapture(640, 480, 24)
                true
            }.getOrElse { fallbackErr ->
                Log.e(TAG, "Fallback camera capture failed: ${fallbackErr.localizedMessage}")
                false
            }
        }
        if (!started) {
            runCatching { capturer.dispose() }
            runCatching { texHelper.dispose() }
            runCatching { vSource.dispose() }
            return false
        }

        val vTrack = pcf.createVideoTrack("JUSTUS_VIDEO_CAM", vSource)
        vTrack.setEnabled(true)
        vTrack.addSink(localVideoSink)

        cameraCapturer = capturer
        cameraTextureHelper = texHelper
        cameraVideoSource = vSource
        cameraVideoTrack = vTrack

        bindLocalVideoTrackToTransceiver(pc, vTrack)
        return true
    }

    /**
     * Reuses the existing Unified Plan video transceiver (critical when callee answers
     * an incoming video offer after setRemoteDescription) so caller & callee share
     * the exact same video m-line instead of spawning a second unmatched m-line.
     */
    private fun bindLocalVideoTrackToTransceiver(pc: PeerConnection, track: VideoTrack) {
        val existingTransceiver = findVideoTransceiver(pc)
        when {
            videoSender != null -> {
                runCatching { videoSender?.setTrack(track, false) }
                ensureSendRecvDirection(pc)
            }
            existingTransceiver != null -> {
                videoSender = existingTransceiver.sender
                runCatching { existingTransceiver.sender.setTrack(track, false) }
                ensureSendRecvDirection(pc)
            }
            else -> {
                videoSender = pc.addTrack(track, listOf("justus_stream"))
                ensureSendRecvDirection(pc)
            }
        }
    }

    fun setCameraEnabled(enabled: Boolean): Boolean {
        val pc = peerConnection
        if (enabled) {
            return if (cameraVideoTrack != null) {
                cameraVideoTrack?.setEnabled(true)
                if (!_isScreenSharing.value && pc != null) {
                    cameraVideoTrack?.removeSink(localVideoSink)
                    cameraVideoTrack?.addSink(localVideoSink)
                    bindLocalVideoTrackToTransceiver(pc, cameraVideoTrack!!)
                    runCatching { cameraCapturer?.startCapture(cameraCaptureWidth, cameraCaptureHeight, cameraCaptureFps) }
                }
                true
            } else {
                startCameraTrack()
            }
        } else {
            cameraVideoTrack?.setEnabled(false)
            runCatching { cameraCapturer?.stopCapture() }
            return true
        }
    }

    fun switchCamera() {
        (cameraCapturer as? CameraVideoCapturer)?.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFront: Boolean) {
                _isFrontCamera.value = isFront
            }
            override fun onCameraSwitchError(errorDescription: String?) {
                Log.w(TAG, "Camera switch error: $errorDescription")
            }
        })
    }

    fun setMicrophoneMuted(muted: Boolean) {
        localAudioTrack?.setEnabled(!muted)
    }

    fun setSpeakerphone(enabled: Boolean) {
        currentSpeakerOn = enabled
        configureAudioRouting(enabled)
        updateProximityWakeLock(enabled)
    }

    private fun requestCallAudioFocus() {
        runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                    .setAudioAttributes(attrs)
                    .setOnAudioFocusChangeListener { /* Keep call active */ }
                    .build()
                audioFocusRequest = req
                audioManager.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    null,
                    AudioManager.STREAM_VOICE_CALL,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                )
            }
        }
    }

    private fun abandonCallAudioFocus() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(null)
            }
        }
    }

    private fun updateProximityWakeLock(speakerOn: Boolean) {
        runCatching {
            val shouldLock = !speakerOn && !_isScreenSharing.value && cameraVideoTrack?.enabled() != true
            if (shouldLock) {
                if (proximityWakeLock == null) {
                    val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
                    if (pm?.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK) == true) {
                        proximityWakeLock = pm.newWakeLock(
                            PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK,
                            "JustUs:CallProximity"
                        )
                    }
                }
                if (proximityWakeLock?.isHeld == false) {
                    proximityWakeLock?.acquire(2 * 60 * 60 * 1000L)
                }
            } else {
                if (proximityWakeLock?.isHeld == true) {
                    proximityWakeLock?.release()
                }
            }
        }
    }

    private fun configureAudioRouting(speakerOn: Boolean) {
        currentSpeakerOn = speakerOn
        requestCallAudioFocus()
        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val devices = audioManager.availableCommunicationDevices
                // Prefer Bluetooth headset if connected and user didn't explicitly force speaker
                val bluetooth = if (!speakerOn) {
                    devices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                            it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                            it.type == AudioDeviceInfo.TYPE_USB_HEADSET
                    }
                } else null
                val targetType = if (speakerOn) {
                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                } else {
                    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                }
                val device = bluetooth ?: devices.firstOrNull { it.type == targetType }
                if (device != null) {
                    audioManager.setCommunicationDevice(device)
                } else {
                    @Suppress("DEPRECATION")
                    audioManager.isSpeakerphoneOn = speakerOn
                }
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = speakerOn
            }
        }
    }

    fun startScreenShare(mediaProjectionData: Intent): Boolean {
        val pcf = factory ?: return false
        val pc = peerConnection ?: return false
        stopScreenShareInternal()
        runCatching { cameraCapturer?.stopCapture() }

        val eglCtx = getOrCreateEglBase()?.eglBaseContext ?: return false
        val (width, height) = resolveScreenCaptureSize()
        val capturer = runCatching {
            ScreenCapturerAndroid(
                mediaProjectionData,
                object : MediaProjection.Callback() {
                    override fun onStop() {
                        if (_isScreenSharing.value) {
                            stopScreenShareInternal()
                            onScreenShareEndedBySystem()
                        }
                    }
                }
            )
        }.getOrNull() ?: return false
        val texHelper = runCatching {
            SurfaceTextureHelper.create("ScreenCaptureThread", eglCtx)
        }.getOrNull() ?: run {
            runCatching { capturer.dispose() }
            return false
        }
        val vSource = runCatching { pcf.createVideoSource(true) }.getOrNull() ?: run {
            runCatching { capturer.dispose() }
            runCatching { texHelper.dispose() }
            return false
        }
        val started = runCatching {
            capturer.initialize(texHelper, appContext, vSource.capturerObserver)
            capturer.startCapture(width, height, 15)
            true
        }.getOrDefault(false)
        if (!started) {
            runCatching { capturer.dispose() }
            runCatching { texHelper.dispose() }
            runCatching { vSource.dispose() }
            return false
        }

        val vTrack = pcf.createVideoTrack("JUSTUS_VIDEO_SCREEN", vSource)
        vTrack.setEnabled(true)
        cameraVideoTrack?.removeSink(localVideoSink)
        vTrack.addSink(localVideoSink)

        screenCapturer = capturer
        screenTextureHelper = texHelper
        screenVideoSource = vSource
        screenVideoTrack = vTrack
        _isScreenSharing.value = true

        bindLocalVideoTrackToTransceiver(pc, vTrack)
        return true
    }

    fun stopScreenShare(restoreCamera: Boolean) {
        stopScreenShareInternal()
        val pc = peerConnection
        if (restoreCamera && cameraVideoTrack != null) {
            cameraVideoTrack?.setEnabled(true)
            cameraVideoTrack?.removeSink(localVideoSink)
            cameraVideoTrack?.addSink(localVideoSink)
            if (pc != null) {
                bindLocalVideoTrackToTransceiver(pc, cameraVideoTrack!!)
            } else {
                videoSender?.setTrack(cameraVideoTrack, false)
            }
            runCatching { cameraCapturer?.startCapture(cameraCaptureWidth, cameraCaptureHeight, cameraCaptureFps) }
        } else {
            cameraVideoTrack?.setEnabled(false)
        }
    }

    private fun stopScreenShareInternal() {
        _isScreenSharing.value = false
        screenVideoTrack?.removeSink(localVideoSink)
        runCatching { screenCapturer?.stopCapture() }
        runCatching { screenCapturer?.dispose() }
        runCatching { screenTextureHelper?.dispose() }
        runCatching { screenVideoSource?.dispose() }
        runCatching { screenVideoTrack?.dispose() }
        screenCapturer = null
        screenTextureHelper = null
        screenVideoSource = null
        screenVideoTrack = null
    }

    private fun resolveScreenCaptureSize(): Pair<Int, Int> {
        val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val (rawW, rawH) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            dm.widthPixels to dm.heightPixels
        }
        val maxDim = 960f
        val scale = minOf(maxDim / rawW.coerceAtLeast(1), maxDim / rawH.coerceAtLeast(1), 1f)
        val w = ((rawW * scale).toInt() / 2) * 2
        val h = ((rawH * scale).toInt() / 2) * 2
        return w.coerceAtLeast(360) to h.coerceAtLeast(480)
    }

    suspend fun createOfferSdp(): String? {
        val pc = peerConnection ?: return null
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
        }
        val sdp = suspendCancellableCoroutine<SessionDescription?> { cont ->
            pc.createOffer(object : SdpObserverAdapter() {
                override fun onCreateSuccess(desc: SessionDescription?) {
                    if (cont.isActive) cont.resume(desc)
                }
                override fun onCreateFailure(err: String?) {
                    if (cont.isActive) cont.resume(null)
                }
            }, constraints)
        } ?: return null

        val ok = suspendCancellableCoroutine<Boolean> { cont ->
            pc.setLocalDescription(object : SdpObserverAdapter() {
                override fun onSetSuccess() {
                    if (cont.isActive) cont.resume(true)
                }
                override fun onSetFailure(err: String?) {
                    if (cont.isActive) cont.resume(false)
                }
            }, sdp)
        }
        return if (ok) sdp.description else null
    }

    suspend fun createAnswerSdp(): String? {
        val pc = peerConnection ?: return null
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
        }
        val sdp = suspendCancellableCoroutine<SessionDescription?> { cont ->
            pc.createAnswer(object : SdpObserverAdapter() {
                override fun onCreateSuccess(desc: SessionDescription?) {
                    if (cont.isActive) cont.resume(desc)
                }
                override fun onCreateFailure(err: String?) {
                    if (cont.isActive) cont.resume(null)
                }
            }, constraints)
        } ?: return null

        val ok = suspendCancellableCoroutine<Boolean> { cont ->
            pc.setLocalDescription(object : SdpObserverAdapter() {
                override fun onSetSuccess() {
                    if (cont.isActive) cont.resume(true)
                }
                override fun onSetFailure(err: String?) {
                    if (cont.isActive) cont.resume(false)
                }
            }, sdp)
        }
        return if (ok) sdp.description else null
    }

    suspend fun setRemoteDescription(type: SessionDescription.Type, sdpDescription: String): Boolean {
        val pc = peerConnection ?: return false
        val desc = SessionDescription(type, sdpDescription)
        val ok = suspendCancellableCoroutine<Boolean> { cont ->
            pc.setRemoteDescription(object : SdpObserverAdapter() {
                override fun onSetSuccess() {
                    if (cont.isActive) cont.resume(true)
                }
                override fun onSetFailure(err: String?) {
                    if (cont.isActive) cont.resume(false)
                }
            }, desc)
        }
        if (ok) {
            hasRemoteDescription = true
            val queued = synchronized(pendingRemoteIce) {
                val copy = pendingRemoteIce.toList()
                pendingRemoteIce.clear()
                copy
            }
            queued.forEach { runCatching { pc.addIceCandidate(it) } }
            syncRemoteVideoTracksFromTransceivers()
        }
        return ok
    }

    fun addRemoteIceCandidate(sdpMid: String, sdpMLineIndex: Int, sdp: String) {
        val candidate = IceCandidate(sdpMid, sdpMLineIndex, sdp)
        val pc = peerConnection
        if (pc != null && hasRemoteDescription) {
            pc.addIceCandidate(candidate)
        } else {
            synchronized(pendingRemoteIce) {
                pendingRemoteIce.add(candidate)
            }
        }
    }

    suspend fun captureMomentSnapshot(preferRemote: Boolean = true): Bitmap? {
        if (preferRemote && remoteVideoSink.hasFrames) {
            val remote = remoteVideoSink.captureNextFrameBitmap(1600L)
            if (remote != null) return remote
        }
        if (localVideoSink.hasFrames) {
            return localVideoSink.captureNextFrameBitmap(1600L)
        }
        return null
    }

    private data class CameraCapturerSelection(
        val capturer: VideoCapturer,
        val width: Int,
        val height: Int,
        val fps: Int
    )

    private fun createCameraCapturerWithFormat(): CameraCapturerSelection? {
        val enumerator = if (Camera2Enumerator.isSupported(appContext)) {
            Camera2Enumerator(appContext)
        } else {
            Camera1Enumerator(true)
        }
        val names = enumerator.deviceNames
        val front = names.firstOrNull { enumerator.isFrontFacing(it) }
        val chosen = front ?: names.firstOrNull() ?: return null

        val formats = runCatching { enumerator.getSupportedFormats(chosen) }.getOrNull().orEmpty()
        val chosenFormat = formats
            .filter { it.width in 480..1280 && it.height in 360..1280 }
            .minByOrNull { kotlin.math.abs(it.width * it.height - 1280 * 720) }
            ?: formats.firstOrNull()

        val width = chosenFormat?.width ?: 1280
        val height = chosenFormat?.height ?: 720
        val maxFps = (chosenFormat?.framerate?.max ?: 30_000) / 1000
        val fps = maxFps.coerceIn(15, 30)

        val eventsHandler = object : CameraVideoCapturer.CameraEventsHandler {
            override fun onCameraError(errorDescription: String?) {
                Log.e(TAG, "Camera error: $errorDescription")
            }
            override fun onCameraDisconnected() {
                Log.w(TAG, "Camera disconnected")
            }
            override fun onCameraFreezed(errorDescription: String?) {
                Log.w(TAG, "Camera frozen: $errorDescription")
            }
            override fun onCameraOpening(cameraName: String?) = Unit
            override fun onFirstFrameAvailable() = Unit
            override fun onCameraClosed() = Unit
        }

        val capturer = enumerator.createCapturer(chosen, eventsHandler) ?: return null
        return CameraCapturerSelection(capturer, width, height, fps)
    }

    fun releasePeerResources() {
        audioMomentSampleListener = null
        hasRemoteDescription = false
        synchronized(pendingRemoteIce) { pendingRemoteIce.clear() }
        _connectionState.value = PeerConnection.PeerConnectionState.CLOSED
        _hasRemoteVideo.value = false
        _isScreenSharing.value = false

        stopScreenShareInternal()

        cameraVideoTrack?.removeSink(localVideoSink)
        remoteVideoTrack?.removeSink(remoteVideoSink)
        remoteVideoTrack = null

        runCatching { cameraCapturer?.stopCapture() }
        runCatching { cameraCapturer?.dispose() }
        runCatching { cameraTextureHelper?.dispose() }
        runCatching { cameraVideoSource?.dispose() }
        runCatching { cameraVideoTrack?.dispose() }
        cameraCapturer = null
        cameraTextureHelper = null
        cameraVideoSource = null
        cameraVideoTrack = null
        videoSender = null

        runCatching { localAudioTrack?.dispose() }
        runCatching { audioSource?.dispose() }
        localAudioTrack = null
        audioSource = null

        runCatching { peerConnection?.close() }
        runCatching { peerConnection?.dispose() }
        peerConnection = null

        runCatching { audioDeviceModule?.release() }
        audioDeviceModule = null

        runCatching { factory?.dispose() }
        factory = null

        runCatching {
            if (proximityWakeLock?.isHeld == true) {
                proximityWakeLock?.release()
            }
        }
        proximityWakeLock = null
        abandonCallAudioFocus()

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = false
            }
            audioManager.mode = AudioManager.MODE_NORMAL
        }
        _isFrontCamera.value = true
    }

    fun disposeAll() {
        releasePeerResources()
        synchronized(eglLock) {
            runCatching { eglBaseInstance?.release() }
            eglBaseInstance = null
        }
    }

    private open class SdpObserverAdapter : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(err: String?) = Unit
        override fun onSetFailure(err: String?) = Unit
    }
}
