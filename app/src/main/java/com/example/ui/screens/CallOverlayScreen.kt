package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PresentToAll
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.StopScreenShare
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.audio.JustUsSoundManager
import com.example.call.CallUiState
import com.example.call.SnapshotProxySink
import com.example.data.CallSession
import com.example.data.CallType
import com.example.data.CoupleFunData
import com.example.data.CoupleMember
import com.example.data.MediaUtils
import com.example.data.RingtoneStyle
import com.example.data.VibrationPattern
import com.example.ui.components.PartnerAvatar
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSink
import kotlin.math.roundToInt

@Composable
fun CallExperienceLayer(
    callState: CallUiState,
    partner: CoupleMember?,
    partnerDisplayName: String,
    eglContext: EglBase.Context?,
    localVideoSink: VideoSink,
    remoteVideoSink: VideoSink,
    onAcceptCall: (CallSession, Boolean) -> Unit,
    onDeclineCall: (CallSession) -> Unit,
    onHangUp: () -> Unit,
    onToggleMic: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit,
    onFlipCamera: () -> Unit,
    onRequestScreenShare: () -> Unit,
    onStopScreenShare: () -> Unit,
    onCaptureSnapshot: () -> Unit,
    onToggleRecordingConsent: () -> Unit,
    onSendReaction: (String) -> Unit,
    onSetMinimized: (Boolean) -> Unit,
    onShowToast: (String) -> Unit,
    isInPipMode: Boolean = false,
    onEnterPip: (() -> Unit)? = null,
    ringtoneStyle: RingtoneStyle = RingtoneStyle.STARLIGHT,
    vibrationEnabled: Boolean = true,
    vibrationPattern: VibrationPattern = VibrationPattern.HEARTBEAT
) {
    val incoming = callState.incomingCall
    val active = callState.activeCall

    if (active != null && isInPipMode) {
        PipCallScreen(
            callState = callState,
            partnerName = partnerDisplayName,
            partnerAvatar = partner?.avatarBase64,
            eglContext = eglContext,
            remoteVideoSink = remoteVideoSink
        )
    } else if (incoming != null && active == null) {
        IncomingCallOverlay(
            call = incoming,
            partnerName = partnerDisplayName,
            partnerAvatar = partner?.avatarBase64,
            ringtoneStyle = ringtoneStyle,
            vibrationEnabled = vibrationEnabled,
            vibrationPattern = vibrationPattern,
            onAccept = { withVideo -> onAcceptCall(incoming, withVideo) },
            onDecline = { onDeclineCall(incoming) },
            onShowToast = onShowToast
        )
    } else if (active != null && !callState.isMinimized) {
        ActiveCallFullScreen(
            callState = callState,
            partnerName = partnerDisplayName,
            partnerAvatar = partner?.avatarBase64,
            eglContext = eglContext,
            localVideoSink = localVideoSink,
            remoteVideoSink = remoteVideoSink,
            onMinimize = { onSetMinimized(true) },
            onEnterPip = onEnterPip,
            onHangUp = onHangUp,
            onToggleMic = onToggleMic,
            onToggleSpeaker = onToggleSpeaker,
            onToggleCamera = onToggleCamera,
            onFlipCamera = onFlipCamera,
            onRequestScreenShare = onRequestScreenShare,
            onStopScreenShare = onStopScreenShare,
            onCaptureSnapshot = onCaptureSnapshot,
            onToggleRecordingConsent = onToggleRecordingConsent,
            onSendReaction = onSendReaction,
            onShowToast = onShowToast
        )
    }
}

@Composable
private fun PipCallScreen(
    callState: CallUiState,
    partnerName: String,
    partnerAvatar: String?,
    eglContext: EglBase.Context?,
    remoteVideoSink: VideoSink
) {
    val showRemoteVideo = callState.hasRemoteVideo &&
        (!callState.partnerCameraMuted || callState.partnerScreenSharing) &&
        eglContext != null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF201124), Color(0xFF0E0914))
                )
            )
            .testTag("pip_call_screen"),
        contentAlignment = Alignment.Center
    ) {
        if (showRemoteVideo && eglContext != null) {
            WebRtcSurfaceView(
                eglContext = eglContext,
                sinkToBind = remoteVideoSink,
                mirror = false,
                isOverlay = false,
                scalingType = RendererCommon.ScalingType.SCALE_ASPECT_FILL,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(12.dp)
            ) {
                PartnerAvatar(
                    name = partnerName,
                    avatarBase64 = partnerAvatar,
                    size = 56.dp,
                    borderColor = Color(0xFFFFB4C8)
                )
                Text(
                    text = partnerName,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp, start = 8.dp, end = 8.dp),
            shape = RoundedCornerShape(50.dp),
            color = Color.Black.copy(alpha = 0.62f)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (callState.isConnected) Color(0xFF4CAF50) else Color(0xFFFFCA28))
                )
                Text(
                    text = callState.connectionLabel.ifBlank { "In call" },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (callState.isMicMuted) {
                    Icon(
                        imageVector = Icons.Rounded.MicOff,
                        contentDescription = "Muted",
                        tint = Color(0xFFFF8A80),
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun MinimizedCallFloatingBar(
    callState: CallUiState,
    partnerName: String,
    partnerAvatar: String?,
    onExpand: () -> Unit,
    onToggleMic: () -> Unit,
    onHangUp: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = callState.activeCall != null && callState.isMinimized,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .clickable(onClick = onExpand)
                .testTag("minimized_call_bar"),
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF1F1629),
            shadowElevation = 8.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    PartnerAvatar(name = partnerName, avatarBase64 = partnerAvatar, size = 40.dp)
                    Box(
                        modifier = Modifier
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1F1629))
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(if (callState.isConnected) Color(0xFF4CAF50) else Color(0xFFFFCA28))
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = partnerName,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(callState.connectionLabel.ifBlank { "In call" })
                            if (callState.isScreenSharing) append(" • Sharing screen")
                            else if (callState.partnerScreenSharing) append(" • Viewing screen")
                            else if (callState.isRecordingVoiceMoment) append(" • Rec ${callState.voiceRecordingSeconds}s")
                            else if (callState.isCameraEnabled || (callState.hasRemoteVideo && !callState.partnerCameraMuted)) append(" • Video")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFE7B6C8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onToggleMic,
                    modifier = Modifier.testTag("mini_call_mute")
                ) {
                    Icon(
                        imageVector = if (callState.isMicMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = if (callState.isMicMuted) "Unmute microphone" else "Mute microphone",
                        tint = if (callState.isMicMuted) Color(0xFFFF8A80) else Color.White
                    )
                }
                IconButton(
                    onClick = onExpand,
                    modifier = Modifier.testTag("mini_call_expand")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInFull,
                        contentDescription = "Expand call screen",
                        tint = Color.White
                    )
                }
                IconButton(
                    onClick = onHangUp,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = Color(0xFFE53935),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("mini_call_hangup")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CallEnd,
                        contentDescription = "End call"
                    )
                }
            }
        }
    }
}

@Composable
private fun IncomingCallOverlay(
    call: CallSession,
    partnerName: String,
    partnerAvatar: String?,
    ringtoneStyle: RingtoneStyle,
    vibrationEnabled: Boolean,
    vibrationPattern: VibrationPattern,
    onAccept: (withVideo: Boolean) -> Unit,
    onDecline: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val context = LocalContext.current
    val isVideoCall = call.parsedCallType == CallType.VIDEO
    var pendingAcceptVideo by remember { mutableStateOf<Boolean?>(null) }

    val callPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val micOk = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val camOk = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val wantVideo = pendingAcceptVideo == true
        pendingAcceptVideo = null
        if (micOk) {
            onAccept(wantVideo && camOk)
            if (wantVideo && !camOk) {
                onShowToast("Camera permission denied — answered with audio only.")
            }
        } else {
            onShowToast("Microphone permission is needed to answer calls.")
        }
    }

    fun tryAccept(withVideo: Boolean) {
        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (withVideo && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.CAMERA)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isEmpty()) {
            onAccept(withVideo)
        } else {
            pendingAcceptVideo = withVideo
            callPermLauncher.launch(needed.toTypedArray())
        }
    }

    DisposableEffect(call.id, ringtoneStyle, vibrationEnabled, vibrationPattern) {
        JustUsSoundManager.startIncomingRingtone(context, ringtoneStyle, vibrationEnabled, vibrationPattern)
        onDispose {
            JustUsSoundManager.stopPlayback(context)
        }
    }

    val pulse = rememberInfiniteTransition(label = "ring_pulse")
    val ringScale by pulse.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ring_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF1D0E1B), Color(0xFF120B18), Color(0xFF0A080F))
                )
            )
            .safeDrawingPadding()
            .padding(28.dp)
            .testTag("incoming_call_overlay")
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 44.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(50.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
            ) {
                Text(
                    text = if (isVideoCall) "INCOMING VIDEO CALL" else "INCOMING VOICE CALL",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.5.sp),
                    color = Color(0xFFFFB4C8),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
            Spacer(Modifier.height(36.dp))
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(164.dp)
                        .scale(ringScale)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                )
                Box(
                    modifier = Modifier
                        .size(134.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
                )
                PartnerAvatar(
                    name = partnerName,
                    avatarBase64 = partnerAvatar,
                    size = 112.dp,
                    borderColor = Color(0xFFFFB4C8)
                )
            }
            Spacer(Modifier.height(24.dp))
            Text(
                text = partnerName,
                style = MaterialTheme.typography.displayMedium,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Private JustUs room • Two-person only",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.72f)
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 28.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = onDecline,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = Color(0xFFE53935),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.size(64.dp).testTag("incoming_decline_button")
                ) {
                    Icon(Icons.Rounded.CallEnd, contentDescription = "Decline call", modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.height(8.dp))
                Text("Decline", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
            }

            if (isVideoCall) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = { tryAccept(withVideo = false) },
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = Color.White.copy(alpha = 0.16f),
                            contentColor = Color.White
                        ),
                        modifier = Modifier.size(58.dp).testTag("incoming_accept_audio_button")
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = "Answer with audio only", modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Audio", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = { tryAccept(withVideo = isVideoCall) },
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = Color(0xFF2E9E5B),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.size(64.dp).testTag("incoming_accept_button")
                ) {
                    Icon(
                        imageVector = if (isVideoCall) Icons.Rounded.Videocam else Icons.Rounded.Call,
                        contentDescription = if (isVideoCall) "Accept video call" else "Accept voice call",
                        modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (isVideoCall) "Video" else "Accept",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.9f)
                )
            }
        }
    }
}

@Composable
private fun ActiveCallFullScreen(
    callState: CallUiState,
    partnerName: String,
    partnerAvatar: String?,
    eglContext: EglBase.Context?,
    localVideoSink: VideoSink,
    remoteVideoSink: VideoSink,
    onMinimize: () -> Unit,
    onEnterPip: (() -> Unit)?,
    onHangUp: () -> Unit,
    onToggleMic: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit,
    onFlipCamera: () -> Unit,
    onRequestScreenShare: () -> Unit,
    onStopScreenShare: () -> Unit,
    onCaptureSnapshot: () -> Unit,
    onToggleRecordingConsent: () -> Unit,
    onSendReaction: (String) -> Unit,
    onShowToast: (String) -> Unit
) {
    val context = LocalContext.current
    BackHandler { onMinimize() }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onToggleCamera()
        else onShowToast("Camera permission is needed for video.")
    }

    // Floating reaction animation
    val reactionProgress = remember { Animatable(0f) }
    val activeReaction = callState.floatingReaction
    LaunchedEffect(activeReaction?.id) {
        if (activeReaction != null) {
            reactionProgress.snapTo(0f)
            reactionProgress.animateTo(1f, tween(1700, easing = FastOutSlowInEasing))
        }
    }

    // WhatsApp/Instagram video UX: tap anywhere to toggle controls, drag local PiP, tap PiP to swap feeds
    var controlsVisible by remember { mutableStateOf(true) }
    var swapLocalAndRemote by remember { mutableStateOf(false) }
    var pipOffsetX by remember { mutableStateOf(0f) }
    var pipOffsetY by remember { mutableStateOf(0f) }
    val hasLocalFeed = (callState.isCameraEnabled || callState.isScreenSharing) && eglContext != null
    val showRemoteVideo = callState.hasRemoteVideo &&
        (!callState.partnerCameraMuted || callState.partnerScreenSharing) &&
        eglContext != null
    val effectiveSwap = swapLocalAndRemote && showRemoteVideo && hasLocalFeed

    val ringPulse = rememberInfiniteTransition(label = "call_ring_pulse")
    val ringScale by ringPulse.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "call_ring_scale"
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF1E0F1D), Color(0xFF0E0B14), Color(0xFF06050A))
                )
            )
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) {
                if (showRemoteVideo || hasLocalFeed) {
                    controlsVisible = !controlsVisible
                }
            }
            .testTag("active_call_screen")
    ) {
        val density = LocalDensity.current
        val maxDragX = with(density) { (maxWidth - 136.dp).coerceAtLeast(0.dp).toPx() }
        val maxDragY = with(density) { (maxHeight - 280.dp).coerceAtLeast(0.dp).toPx() }

        // Full-Screen Main Video / Screen Share Surface (supports tap-to-swap!)
        if ((showRemoteVideo || effectiveSwap) && eglContext != null) {
            val mainSink = if (effectiveSwap) localVideoSink else remoteVideoSink
            val mainMirror = if (effectiveSwap) (!callState.isScreenSharing && callState.isFrontCamera) else false
            val mainFit = if (effectiveSwap) {
                if (callState.isScreenSharing) RendererCommon.ScalingType.SCALE_ASPECT_FIT else RendererCommon.ScalingType.SCALE_ASPECT_FILL
            } else {
                if (callState.partnerScreenSharing) RendererCommon.ScalingType.SCALE_ASPECT_FIT else RendererCommon.ScalingType.SCALE_ASPECT_FILL
            }
            WebRtcSurfaceView(
                eglContext = eglContext,
                sinkToBind = mainSink,
                mirror = mainMirror,
                isOverlay = false,
                scalingType = mainFit,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Audio / Outgoing / Avatar Focus View with soft pulsing rings
            Column(
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (!callState.isConnected) {
                        Box(
                            modifier = Modifier
                                .size(176.dp)
                                .scale(ringScale)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                        )
                        Box(
                            modifier = Modifier
                                .size(148.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.24f))
                        )
                    }
                    PartnerAvatar(
                        name = partnerName,
                        avatarBase64 = partnerAvatar,
                        size = 124.dp,
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
                    )
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    text = partnerName,
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = callState.connectionLabel.ifBlank { "Connecting…" },
                    style = MaterialTheme.typography.titleMedium,
                    color = Color(0xFFE7B6C8)
                )
                if (callState.partnerAudioMuted) {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = Color.White.copy(alpha = 0.14f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.MicOff, contentDescription = null, tint = Color(0xFFFF8A80), modifier = Modifier.size(16.dp))
                            Text("$partnerName muted mic", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        }
                    }
                }
            }
        }

        // Draggable Corner PiP Video Preview (tap to swap local/remote!)
        if (hasLocalFeed && eglContext != null) {
            val pipSink = if (effectiveSwap) remoteVideoSink else localVideoSink
            val pipMirror = if (effectiveSwap) false else (!callState.isScreenSharing && callState.isFrontCamera)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .safeDrawingPadding()
                    .padding(top = 74.dp, end = 16.dp)
                    .offset { IntOffset(pipOffsetX.roundToInt(), pipOffsetY.roundToInt()) }
                    .pointerInput(maxDragX, maxDragY) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            pipOffsetX = (pipOffsetX + dragAmount.x).coerceIn(-maxDragX, 0f)
                            pipOffsetY = (pipOffsetY + dragAmount.y).coerceIn(0f, maxDragY)
                        }
                    }
                    .clickable {
                        if (showRemoteVideo) {
                            swapLocalAndRemote = !swapLocalAndRemote
                        }
                    }
                    .size(width = 112.dp, height = 158.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .border(1.5.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                    .background(Color.Black)
                    .testTag("call_local_pip")
            ) {
                WebRtcSurfaceView(
                    eglContext = eglContext,
                    sinkToBind = pipSink,
                    mirror = pipMirror,
                    isOverlay = true,
                    scalingType = RendererCommon.ScalingType.SCALE_ASPECT_FILL,
                    modifier = Modifier.fillMaxSize()
                )
                val badge = when {
                    effectiveSwap -> partnerName
                    callState.isScreenSharing -> "Screen"
                    else -> null
                }
                if (badge != null) {
                    Surface(
                        modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp),
                        shape = RoundedCornerShape(50.dp),
                        color = Color.Black.copy(alpha = 0.68f)
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        // Floating live reaction burst fountain
        if (activeReaction != null && reactionProgress.value < 0.98f) {
            val p = reactionProgress.value
            val leftDrift = (-120 * p).roundToInt()
            val rightDrift = (120 * p).roundToInt()
            Text(
                text = activeReaction.emoji,
                fontSize = 30.sp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset { IntOffset(leftDrift - 48, (-270 * p).roundToInt()) }
                    .alpha((1f - p) * 0.85f)
                    .scale(0.85f + 0.35f * p)
            )
            Text(
                text = activeReaction.emoji,
                fontSize = 28.sp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset { IntOffset(rightDrift + 48, (-250 * p).roundToInt()) }
                    .alpha((1f - p) * 0.8f)
                    .scale(0.8f + 0.4f * p)
            )
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset { IntOffset(0, (-220 * p).roundToInt()) }
                    .alpha(1f - p)
                    .scale(1f + 0.42f * (1f - p)),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(activeReaction.emoji, fontSize = 58.sp)
                Surface(
                    shape = RoundedCornerShape(50.dp),
                    color = Color.Black.copy(alpha = 0.55f)
                ) {
                    Text(
                        text = if (activeReaction.fromPartner) partnerName else "You",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
        }

        // Top Bar (Minimize, Status, Auto-moment indicator, Flip Camera)
        AnimatedVisibility(
            visible = controlsVisible || (!showRemoteVideo && !hasLocalFeed),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth()
        ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .safeDrawingPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onMinimize,
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = Color.Black.copy(alpha = 0.42f),
                            contentColor = Color.White
                        ),
                        modifier = Modifier.testTag("call_minimize_button")
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Minimize call")
                    }
                    if (onEnterPip != null) {
                        IconButton(
                            onClick = onEnterPip,
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = Color.Black.copy(alpha = 0.42f),
                                contentColor = Color.White
                            ),
                            modifier = Modifier.testTag("call_pip_button")
                        ) {
                            Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = "Pop out call window")
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(50.dp),
                    color = Color.Black.copy(alpha = 0.46f),
                    modifier = Modifier.weight(1f, fill = false).padding(horizontal = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (callState.isConnected) Color(0xFF4CAF50) else Color(0xFFFFCA28))
                        )
                        Text(
                            text = "$partnerName • ${callState.connectionLabel.ifBlank { "Connecting" }}",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (callState.isCameraEnabled && !callState.isScreenSharing) {
                    IconButton(
                        onClick = onFlipCamera,
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = Color.Black.copy(alpha = 0.42f),
                            contentColor = Color.White
                        ),
                        modifier = Modifier.testTag("call_flip_camera_button")
                    ) {
                        Icon(Icons.Rounded.Cameraswitch, contentDescription = "Switch front or back camera")
                    }
                } else {
                    Spacer(Modifier.size(48.dp))
                }
            }

            // Moment & Consent Banners
            if (callState.isRecordingVoiceMoment) {
                Surface(
                    modifier = Modifier.align(Alignment.CenterHorizontally).clickable(onClick = onToggleRecordingConsent),
                    shape = RoundedCornerShape(50.dp),
                    color = Color(0xFFB71C1C).copy(alpha = 0.88f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.FiberManualRecord, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Text(
                            text = "Recording moment • ${MediaUtils.formatDuration(callState.voiceRecordingSeconds)} / 1:00 • Tap to save",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }
                }
            } else if (callState.partnerRecordingConsent && !callState.myRecordingConsent) {
                Surface(
                    modifier = Modifier.align(Alignment.CenterHorizontally).clickable(onClick = onToggleRecordingConsent),
                    shape = RoundedCornerShape(50.dp),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                        Text(
                            text = "$partnerName wants to save a voice moment • Tap to allow",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            } else if (callState.myRecordingConsent && !callState.partnerRecordingConsent) {
                Surface(
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    shape = RoundedCornerShape(50.dp),
                    color = Color.Black.copy(alpha = 0.55f)
                ) {
                    Text(
                        text = "Waiting for $partnerName's consent to record…",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFFFD5E0),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            if (callState.aiAnalyzingMoment || callState.autoSnapshotSaved || callState.manualSnapshotsCount > 0 || callState.aiMomentsSavedCount > 0) {
                Surface(
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    shape = RoundedCornerShape(50.dp),
                    color = Color.Black.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color(0xFFFFD580), modifier = Modifier.size(14.dp))
                        val total = maxOf(
                            callState.aiMomentsSavedCount,
                            (if (callState.autoSnapshotSaved) 1 else 0) + callState.manualSnapshotsCount
                        )
                        val label = when {
                            callState.aiAnalyzingMoment -> "AI checking moment…"
                            else -> "$total AI ${if (total == 1) "moment" else "moments"} saved"
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            }
        }
        }

        // Bottom Controls Dock
        AnimatedVisibility(
            visible = controlsVisible || (!showRemoteVideo && !hasLocalFeed),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
        ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Live Emoji Reaction Strip
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CoupleFunData.CallReactions.forEach { (emoji, label) ->
                    Surface(
                        modifier = Modifier
                            .clickable { onSendReaction(emoji) }
                            .testTag("call_react_${label.lowercase()}"),
                        shape = RoundedCornerShape(50.dp),
                        color = Color.White.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = emoji,
                            fontSize = 20.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            // Secondary Moment & Screen Share Row
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.Black.copy(alpha = 0.55f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallToolPill(
                        icon = if (callState.isScreenSharing) Icons.Rounded.StopScreenShare else Icons.Rounded.PresentToAll,
                        label = if (callState.isScreenSharing) "Stop share" else "Share screen",
                        highlighted = callState.isScreenSharing,
                        onClick = {
                            if (callState.isScreenSharing) onStopScreenShare()
                            else onRequestScreenShare()
                        },
                        testTag = "call_screen_share_button"
                    )
                    CallToolPill(
                        icon = Icons.Rounded.AutoAwesome,
                        label = if (callState.aiAnalyzingMoment) "Capturing…" else "AI Moment",
                        highlighted = callState.aiAnalyzingMoment,
                        enabled = !callState.aiAnalyzingMoment && (callState.hasRemoteVideo || callState.isCameraEnabled || callState.isScreenSharing),
                        onClick = onCaptureSnapshot,
                        testTag = "call_snapshot_button"
                    )
                    CallToolPill(
                        icon = if (callState.isRecordingVoiceMoment) Icons.Rounded.Stop else Icons.Rounded.GraphicEq,
                        label = when {
                            callState.isRecordingVoiceMoment -> "Save clip"
                            callState.myRecordingConsent -> "Requested"
                            else -> "Record clip"
                        },
                        highlighted = callState.isRecordingVoiceMoment || callState.myRecordingConsent,
                        onClick = onToggleRecordingConsent,
                        testTag = "call_record_clip_button"
                    )
                }
            }

            // Primary Call Controls Row
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = Color(0xFF1E1726).copy(alpha = 0.94f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallCircleControl(
                        icon = if (callState.isMicMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = if (callState.isMicMuted) "Unmute mic" else "Mute mic",
                        active = callState.isMicMuted,
                        onClick = onToggleMic,
                        testTag = "call_mic_button"
                    )
                    CallCircleControl(
                        icon = if (callState.isSpeakerOn) Icons.Rounded.VolumeUp else Icons.Rounded.Hearing,
                        contentDescription = if (callState.isSpeakerOn) "Switch to earpiece" else "Switch to speaker",
                        active = callState.isSpeakerOn,
                        onClick = onToggleSpeaker,
                        testTag = "call_speaker_button"
                    )
                    CallCircleControl(
                        icon = if (callState.isCameraEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                        contentDescription = if (callState.isCameraEnabled) "Turn off camera" else "Turn on camera",
                        active = callState.isCameraEnabled,
                        onClick = {
                            if (!callState.isCameraEnabled &&
                                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
                            ) {
                                cameraPermLauncher.launch(Manifest.permission.CAMERA)
                            } else {
                                onToggleCamera()
                            }
                        },
                        testTag = "call_camera_button"
                    )
                    Button(
                        onClick = onHangUp,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFE53935),
                            contentColor = Color.White
                        ),
                        modifier = Modifier.size(56.dp).testTag("call_end_button"),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                    ) {
                        Icon(Icons.Rounded.CallEnd, contentDescription = "End call", modifier = Modifier.size(26.dp))
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun CallToolPill(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.45f)
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        color = if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
        else Color.White.copy(alpha = 0.1f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = Color.White,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CallCircleControl(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    IconButton(
        onClick = onClick,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = if (active) Color.White else Color.White.copy(alpha = 0.14f),
            contentColor = if (active) Color(0xFF1A1220) else Color.White
        ),
        modifier = Modifier.size(54.dp).testTag(testTag)
    ) {
        Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun WebRtcSurfaceView(
    eglContext: EglBase.Context,
    sinkToBind: VideoSink,
    mirror: Boolean,
    isOverlay: Boolean,
    scalingType: RendererCommon.ScalingType,
    modifier: Modifier = Modifier
) {
    key(eglContext, sinkToBind, isOverlay) {
        val rendererHolder = remember { arrayOfNulls<SurfaceViewRenderer>(1) }
        val initState = remember { booleanArrayOf(false) }

        DisposableEffect(Unit) {
            onDispose {
                (sinkToBind as? SnapshotProxySink)?.clearDelegateIfMatches(rendererHolder[0])
                if (initState[0]) {
                    runCatching { rendererHolder[0]?.release() }
                    initState[0] = false
                }
                rendererHolder[0] = null
            }
        }

        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                SurfaceViewRenderer(ctx).apply {
                    runCatching {
                        init(eglContext, null)
                        initState[0] = true
                        setScalingType(scalingType)
                        setEnableHardwareScaler(true)
                        setMirror(mirror)
                        if (isOverlay) setZOrderMediaOverlay(true)
                        rendererHolder[0] = this
                        (sinkToBind as? SnapshotProxySink)?.setDelegate(this)
                    }
                }
            },
            update = { view ->
                if (initState[0]) {
                    runCatching {
                        view.setScalingType(scalingType)
                        view.setMirror(mirror)
                        (sinkToBind as? SnapshotProxySink)?.setDelegate(view)
                    }
                }
            }
        )
    }
}
