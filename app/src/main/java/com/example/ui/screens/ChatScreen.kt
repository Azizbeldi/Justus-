package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.CallType
import com.example.data.ChatMessage
import com.example.data.CoupleMember
import com.example.data.CoupleSpace
import com.example.data.LocalPrefs
import com.example.data.MediaUtils
import com.example.data.MessageType
import com.example.data.VoiceNotePlayer
import com.example.data.VoiceNoteRecorder
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PairingRequiredCard
import com.example.ui.components.PartnerAvatar
import com.example.ui.components.RomanticGlowBackground
import com.example.ui.components.VoiceNoteRow
import com.example.ui.theme.ChatBubbleStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(
    currentUserId: String,
    couple: CoupleSpace?,
    partner: CoupleMember?,
    partnerDisplayName: String,
    localPrefs: LocalPrefs,
    messages: List<ChatMessage>,
    onSendMessage: (
        type: MessageType,
        body: String,
        mediaBase64: String?,
        mediaMimeType: String?,
        fileName: String?,
        durationSec: Long?,
        replyTo: ChatMessage?,
        onSent: () -> Unit
    ) -> Unit,
    onMarkSeen: (List<ChatMessage>) -> Unit,
    onDeleteMessage: (String) -> Unit,
    onSaveMessageToMemory: (ChatMessage) -> Unit,
    onStartCall: (CallType) -> Unit,
    onSetTyping: (Boolean) -> Unit,
    onShowToast: (String) -> Unit,
    onOpenUsTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var draft by remember { mutableStateOf("") }
    var isLoveNoteMode by remember { mutableStateOf(false) }
    var replyTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var selectedMessageForActions by remember { mutableStateOf<ChatMessage?>(null) }
    var zoomImageBase64 by remember { mutableStateOf<String?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val voiceRecorder = remember(context) { VoiceNoteRecorder(context) }
    val voicePlayer = remember(context) { VoiceNotePlayer(context) }
    var isRecording by remember { mutableStateOf(false) }
    var recordingSec by remember { mutableLongStateOf(0L) }
    var playingMessageId by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            voiceRecorder.cancel()
            voicePlayer.stop()
            onSetTyping(false)
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
            onMarkSeen(messages)
        }
    }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            recordingSec = 0L
            while (isRecording && recordingSec < 60L) {
                delay(1000L)
                recordingSec++
            }
            if (isRecording && recordingSec >= 60L) {
                isRecording = false
                voiceRecorder.stopAndEncode().onSuccess { (media, duration) ->
                    onSendMessage(MessageType.VOICE, "Voice message", media.base64, media.mimeType, media.fileName, duration, replyTarget) {
                        replyTarget = null
                    }
                }.onFailure { onShowToast(it.localizedMessage ?: "Recording failed") }
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) { MediaUtils.compressImageToBase64(context, uri) }
                res.onSuccess { media ->
                    onSendMessage(MessageType.IMAGE, draft.trim(), media.base64, media.mimeType, media.fileName, null, replyTarget) {
                        draft = ""
                        replyTarget = null
                    }
                }.onFailure { onShowToast(it.localizedMessage ?: "Failed to attach photo") }
            }
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) { MediaUtils.readFileToBase64(context, uri) }
                res.onSuccess { media ->
                    onSendMessage(MessageType.FILE, media.fileName, media.base64, media.mimeType, media.fileName, null, replyTarget) {
                        replyTarget = null
                    }
                }.onFailure { onShowToast(it.localizedMessage ?: "File attachment failed") }
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { ok ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (ok && uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) { MediaUtils.compressImageToBase64(context, uri) }
                res.onSuccess { media ->
                    onSendMessage(MessageType.IMAGE, draft.trim(), media.base64, media.mimeType, media.fileName, null, replyTarget) {
                        draft = ""
                        replyTarget = null
                    }
                }.onFailure { onShowToast(it.localizedMessage ?: "Failed to process photo") }
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val (uri, _) = MediaUtils.createCameraPhotoUri(context)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } else {
            onShowToast("Camera permission is needed to take a photo.")
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceRecorder.start().onSuccess { isRecording = true }
                .onFailure { onShowToast(it.localizedMessage ?: "Could not start recording.") }
        } else {
            onShowToast("Microphone permission is needed to record voice notes.")
        }
    }

    RomanticGlowBackground(
        pattern = localPrefs.chatBackgroundPattern,
        modifier = modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .imePadding()
            ) {
                // Header with Audio & Video call controls
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f),
                    tonalElevation = 1.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PartnerAvatar(
                            name = if (partner != null) partnerDisplayName else "JustUs",
                            avatarBase64 = partner?.avatarBase64,
                            size = 44.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (partner != null) partnerDisplayName else "Our Conversation",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    couple == null -> "Create your space to start chatting"
                                    partner?.typing == true -> "typing…"
                                    !partner?.moodLabel.isNullOrBlank() -> "${partner?.moodEmoji ?: "♥"} ${partner?.moodLabel}"
                                    partner?.isActivityFresh() == true -> partner.activityLabel ?: "Private room"
                                    partner != null -> "Private 2-person chat"
                                    else -> "Waiting for your partner to join"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (partner?.typing == true) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (couple != null && couple.memberUids.size == 2) {
                            IconButton(
                                onClick = { onStartCall(CallType.AUDIO) },
                                modifier = Modifier.testTag("chat_audio_call_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Call,
                                    contentDescription = "Start audio call",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = { onStartCall(CallType.VIDEO) },
                                modifier = Modifier.testTag("chat_video_call_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Videocam,
                                    contentDescription = "Start video call",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                if (couple == null) {
                    Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                        PairingRequiredCard(onOpenUsTab = onOpenUsTab)
                    }
                } else {
                    if (messages.isEmpty()) {
                        Box(
                            modifier = Modifier.weight(1f).fillMaxWidth().padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            EmptyStateCard(
                                icon = Icons.Rounded.ChatBubbleOutline,
                                title = stringResource(R.string.empty_chat_title),
                                subtitle = stringResource(R.string.empty_chat_subtitle)
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(messages, key = { it.id }) { msg ->
                                val isMine = msg.senderUid == currentUserId
                                val isSeen = isMine && partner != null && partner.userId in msg.seenByUids
                                ChatBubble(
                                    message = msg,
                                    isMine = isMine,
                                    isSeen = isSeen,
                                    bubbleStyle = localPrefs.chatBubbleStyle,
                                    isPlaying = playingMessageId == msg.id,
                                    onTogglePlay = {
                                        val b64 = msg.mediaBase64 ?: return@ChatBubble
                                        voicePlayer.playOrStop(
                                            id = msg.id,
                                            base64 = b64,
                                            onStateChanged = { playingMessageId = it },
                                            onError = onShowToast
                                        )
                                    },
                                    onImageClick = { msg.mediaBase64?.let { zoomImageBase64 = it } },
                                    onFileClick = {
                                        val b64 = msg.mediaBase64 ?: return@ChatBubble
                                        MediaUtils.openAttachment(
                                            context,
                                            msg.fileName ?: "attachment",
                                            msg.mediaMimeType ?: "*/*",
                                            b64
                                        ).onFailure { onShowToast("Could not open attachment.") }
                                    },
                                    onSaveToMemory = { onSaveMessageToMemory(msg) },
                                    onLongPress = { selectedMessageForActions = msg }
                                )
                            }
                        }
                    }

                    // Reply Preview Banner
                    AnimatedVisibility(visible = replyTarget != null) {
                        replyTarget?.let { target ->
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.Reply,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Replying to ${target.senderName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Text(
                                            text = target.body.ifBlank { target.fileName ?: target.parsedType.name },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(onClick = { replyTarget = null }) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Cancel reply",
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Input & rich media toolbar
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 2.dp
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
                            if (isRecording) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.error)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = "Recording voice note… ${MediaUtils.formatDuration(recordingSec)} / 1:00",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Row {
                                        TextButton(onClick = {
                                            isRecording = false
                                            voiceRecorder.cancel()
                                        }) { Text("Cancel") }
                                        IconButton(
                                            onClick = {
                                                isRecording = false
                                                voiceRecorder.stopAndEncode().onSuccess { (media, duration) ->
                                                    onSendMessage(
                                                        MessageType.VOICE,
                                                        "Voice message",
                                                        media.base64,
                                                        media.mimeType,
                                                        media.fileName,
                                                        duration,
                                                        replyTarget
                                                    ) { replyTarget = null }
                                                }.onFailure { onShowToast(it.localizedMessage ?: "Recording failed.") }
                                            },
                                            modifier = Modifier.testTag("stop_voice_button")
                                        ) {
                                            Icon(
                                                Icons.Rounded.Stop,
                                                contentDescription = "Stop and send voice note",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = draft,
                                        onValueChange = {
                                            draft = it.take(2000)
                                            onSetTyping(it.isNotBlank())
                                        },
                                        placeholder = {
                                            Text(
                                                if (isLoveNoteMode) "Write a keepsake Love Note…"
                                                else stringResource(R.string.message_placeholder)
                                            )
                                        },
                                        shape = RoundedCornerShape(24.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surface
                                        ),
                                        maxLines = 4,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("chat_message_input")
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    if (draft.isBlank()) {
                                        IconButton(
                                            onClick = {
                                                val granted = ContextCompat.checkSelfPermission(
                                                    context, Manifest.permission.RECORD_AUDIO
                                                ) == PackageManager.PERMISSION_GRANTED
                                                if (granted) {
                                                    voiceRecorder.start().onSuccess { isRecording = true }
                                                        .onFailure { onShowToast(it.localizedMessage ?: "Mic error.") }
                                                } else {
                                                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                }
                                            },
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary)
                                                .testTag("chat_voice_button")
                                        ) {
                                            Icon(
                                                Icons.Rounded.Mic,
                                                contentDescription = "Record voice note",
                                                tint = MaterialTheme.colorScheme.onPrimary
                                            )
                                        }
                                    } else {
                                        IconButton(
                                            onClick = {
                                                val text = draft.trim()
                                                if (text.isNotEmpty()) {
                                                    val msgType = if (isLoveNoteMode) MessageType.LOVE_NOTE else MessageType.TEXT
                                                    onSendMessage(msgType, text, null, null, null, null, replyTarget) {
                                                        draft = ""
                                                        replyTarget = null
                                                        isLoveNoteMode = false
                                                    }
                                                }
                                            },
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary)
                                                .testTag("chat_send_button")
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Rounded.Send,
                                                contentDescription = "Send message",
                                                tint = MaterialTheme.colorScheme.onPrimary
                                            )
                                        }
                                    }
                                }

                                // Media & Love Note action bar
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                val granted = ContextCompat.checkSelfPermission(
                                                    context, Manifest.permission.CAMERA
                                                ) == PackageManager.PERMISSION_GRANTED
                                                if (granted) {
                                                    val (uri, _) = MediaUtils.createCameraPhotoUri(context)
                                                    pendingCameraUri = uri
                                                    cameraLauncher.launch(uri)
                                                } else {
                                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                                }
                                            },
                                            modifier = Modifier.testTag("chat_camera_button")
                                        ) {
                                            Icon(
                                                Icons.Rounded.CameraAlt,
                                                contentDescription = "Take photo",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                photoPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            modifier = Modifier.testTag("chat_gallery_button")
                                        ) {
                                            Icon(
                                                Icons.Rounded.PhotoLibrary,
                                                contentDescription = "Choose photo from gallery",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        IconButton(
                                            onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                                            modifier = Modifier.testTag("chat_file_button")
                                        ) {
                                            Icon(
                                                Icons.Rounded.AttachFile,
                                                contentDescription = "Attach file (up to 400 KB)",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }

                                    FilterChip(
                                        selected = isLoveNoteMode,
                                        onClick = { isLoveNoteMode = !isLoveNoteMode },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.Favorite,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = { Text("Love Note") },
                                        modifier = Modifier.testTag("chat_love_note_chip")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Message action dialog (Save to Memories / Reply / Delete)
    selectedMessageForActions?.let { msg ->
        AlertDialog(
            onDismissRequest = { selectedMessageForActions = null },
            title = { Text(msg.senderName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        msg.body.ifBlank { msg.fileName ?: msg.parsedType.name },
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                    TextButton(
                        onClick = {
                            onSaveMessageToMemory(msg)
                            selectedMessageForActions = null
                        },
                        modifier = Modifier.testTag("save_message_memory_action")
                    ) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save to Our Moments")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    replyTarget = msg
                    selectedMessageForActions = null
                }) {
                    Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reply")
                }
            },
            dismissButton = {
                if (msg.senderUid == currentUserId) {
                    TextButton(onClick = {
                        onDeleteMessage(msg.id)
                        selectedMessageForActions = null
                    }) {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    TextButton(onClick = { selectedMessageForActions = null }) { Text("Close") }
                }
            }
        )
    }

    // Full-screen photo preview dialog
    zoomImageBase64?.let { b64 ->
        val bmp = remember(b64) { MediaUtils.decodeBase64Bitmap(b64) }
        Dialog(onDismissRequest = { zoomImageBase64 = null }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    IconButton(onClick = { zoomImageBase64 = null }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close preview")
                    }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Shared photo preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, bottom = 16.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatBubble(
    message: ChatMessage,
    isMine: Boolean,
    isSeen: Boolean,
    bubbleStyle: ChatBubbleStyle,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onImageClick: () -> Unit,
    onFileClick: () -> Unit,
    onSaveToMemory: () -> Unit,
    onLongPress: () -> Unit
) {
    val isLoveNote = message.parsedType == MessageType.LOVE_NOTE
    val bubbleColor = when {
        isLoveNote -> MaterialTheme.colorScheme.tertiaryContainer
        isMine -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = when {
        isLoveNote -> MaterialTheme.colorScheme.onTertiaryContainer
        isMine -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val shape = when {
        isLoveNote || bubbleStyle == ChatBubbleStyle.LOVE_LETTER -> RoundedCornerShape(16.dp)
        bubbleStyle == ChatBubbleStyle.PILL -> RoundedCornerShape(26.dp)
        else -> RoundedCornerShape(
            topStart = 20.dp,
            topEnd = 20.dp,
            bottomStart = if (isMine) 20.dp else 4.dp,
            bottomEnd = if (isMine) 4.dp else 20.dp
        )
    }
    val borderStroke = when {
        isLoveNote -> BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
        bubbleStyle == ChatBubbleStyle.LOVE_LETTER -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        else -> null
    }
    val bitmap = remember(message.mediaBase64, message.messageType) {
        if (message.parsedType == MessageType.IMAGE) MediaUtils.decodeBase64Bitmap(message.mediaBase64) else null
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .combinedClickable(
                    onClick = {
                        when (message.parsedType) {
                            MessageType.IMAGE -> onImageClick()
                            MessageType.FILE -> onFileClick()
                            MessageType.VOICE -> onTogglePlay()
                            else -> Unit
                        }
                    },
                    onLongClick = onLongPress
                ),
            shape = shape,
            color = bubbleColor,
            border = borderStroke
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                if (isLoveNote) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(bottom = 4.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "LOVE NOTE",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (!message.replyToPreview.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = contentColor.copy(alpha = 0.14f),
                        modifier = Modifier.padding(bottom = 6.dp)
                    ) {
                        Text(
                            text = "↪ ${message.replyToPreview}",
                            style = MaterialTheme.typography.bodySmall,
                            color = contentColor.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                when (message.parsedType) {
                    MessageType.IMAGE -> {
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = message.body.ifBlank { "Shared photo" },
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(190.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                        }
                        if (message.body.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(message.body, style = MaterialTheme.typography.bodyMedium, color = contentColor)
                        }
                    }

                    MessageType.VOICE -> {
                        VoiceNoteRow(
                            isPlaying = isPlaying,
                            durationSec = message.durationSec ?: 0L,
                            tintColor = contentColor,
                            containerColor = Color.Transparent,
                            onTogglePlay = onTogglePlay
                        )
                    }

                    MessageType.FILE -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.InsertDriveFile,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(
                                    text = message.fileName ?: message.body,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = contentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Tap to open",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = contentColor.copy(alpha = 0.78f)
                                )
                            }
                        }
                    }

                    MessageType.LOVE_NOTE -> {
                        Text(
                            text = message.body,
                            style = MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic),
                            color = contentColor
                        )
                    }

                    else -> {
                        Text(
                            text = message.body,
                            style = MaterialTheme.typography.bodyLarge,
                            color = contentColor
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (message.parsedType == MessageType.IMAGE ||
                        message.parsedType == MessageType.VOICE ||
                        message.parsedType == MessageType.LOVE_NOTE
                    ) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable(onClick = onSaveToMemory),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdd,
                                contentDescription = "Save to Moments",
                                tint = contentColor.copy(alpha = 0.8f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    message.createdAt?.toDate()?.time?.let { ms ->
                        Text(
                            text = MediaUtils.formatTime(ms),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
                            color = contentColor.copy(alpha = 0.75f)
                        )
                    }
                    if (isMine && isSeen) {
                        Icon(
                            Icons.Rounded.DoneAll,
                            contentDescription = "Seen",
                            tint = contentColor.copy(alpha = 0.9f),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Seen",
                            style = MaterialTheme.typography.labelSmall,
                            color = contentColor.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }
    }
}
