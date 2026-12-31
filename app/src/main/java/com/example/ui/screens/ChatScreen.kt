package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.CallType
import com.example.data.ChatMessage
import com.example.data.CoupleFunData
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private sealed interface ChatListEntry {
    val stableKey: String

    data class DayHeader(val label: String, override val stableKey: String) : ChatListEntry
    data class MessageRow(
        val message: ChatMessage,
        val isFirstInGroup: Boolean,
        val isLastInGroup: Boolean,
        override val stableKey: String = message.id
    ) : ChatListEntry
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(
    currentUserId: String,
    couple: CoupleSpace?,
    partner: CoupleMember?,
    partnerDisplayName: String,
    localPrefs: LocalPrefs,
    messages: List<ChatMessage>,
    hasMoreMessages: Boolean = false,
    isLoadingOlderMessages: Boolean = false,
    onLoadOlderMessages: () -> Unit = {},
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
    onListenToPartner: () -> Unit = {},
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

    val chatEntries = remember(messages) { buildGroupedChatEntries(messages) }

    val showScrollToBottom by remember {
        derivedStateOf {
            val total = chatEntries.size
            if (total == 0) false
            else {
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                lastVisible < total - 2
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            voiceRecorder.cancel()
            voicePlayer.stop()
            onSetTyping(false)
        }
    }

    val newestMessageId = messages.lastOrNull()?.id
    LaunchedEffect(newestMessageId) {
        if (chatEntries.isNotEmpty() && newestMessageId != null) {
            listState.animateScrollToItem(chatEntries.lastIndex)
        }
    }

    val unseenPartnerCount = remember(messages, currentUserId) {
        messages.count { it.senderUid != currentUserId && currentUserId !in it.seenByUids }
    }
    LaunchedEffect(unseenPartnerCount, newestMessageId) {
        if (unseenPartnerCount > 0) {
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
                    onSendMessage(
                        MessageType.VOICE,
                        "Voice message",
                        media.base64,
                        media.mimeType,
                        media.fileName,
                        duration,
                        replyTarget
                    ) { replyTarget = null }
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
                    onSendMessage(
                        MessageType.IMAGE,
                        draft.trim(),
                        media.base64,
                        media.mimeType,
                        media.fileName,
                        null,
                        replyTarget
                    ) {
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
                    onSendMessage(
                        MessageType.FILE,
                        media.fileName,
                        media.base64,
                        media.mimeType,
                        media.fileName,
                        null,
                        replyTarget
                    ) { replyTarget = null }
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
                    onSendMessage(
                        MessageType.IMAGE,
                        draft.trim(),
                        media.base64,
                        media.mimeType,
                        media.fileName,
                        null,
                        replyTarget
                    ) {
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

    val partnerActive = partner != null && (
        partner.typing ||
            partner.isActivityFresh() ||
            partner.isMusicFresh() ||
            partner.isLocationFresh()
        )

    val subtitleText = when {
        couple == null -> "Create your space to start chatting"
        partner?.typing == true -> "typing…"
        partner?.isMusicFresh() == true -> buildString {
            append("🎵 ")
            append(partner.nowPlayingTitle.orEmpty())
            if (!partner.nowPlayingArtist.isNullOrBlank()) {
                append(" · ")
                append(partner.nowPlayingArtist)
            }
        }
        !partner?.moodLabel.isNullOrBlank() -> "${partner?.moodEmoji ?: "♥"} ${partner?.moodLabel}"
        partner?.isActivityFresh() == true -> partner.activityLabel ?: "Private room"
        partner != null -> "Private 2-person chat"
        else -> "Waiting for your partner to join"
    }

    RomanticGlowBackground(
        pattern = localPrefs.chatBackgroundPattern,
        modifier = modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 900.dp)
                    .imePadding()
            ) {
                // Romantic WhatsApp-style sticky top bar
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.96f),
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                            PartnerAvatar(
                                name = if (partner != null) partnerDisplayName else "JustUs",
                                avatarBase64 = partner?.avatarBase64,
                                size = 44.dp
                            )
                            if (partnerActive) {
                                Box(
                                    modifier = Modifier
                                        .size(13.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                        .padding(2.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF4CAF50))
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = if (partner != null) partnerDisplayName else "Our Conversation",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (partner != null) {
                                    Icon(
                                        imageVector = Icons.Rounded.Favorite,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontStyle = if (partner?.typing == true) FontStyle.Italic else FontStyle.Normal
                                ),
                                color = if (partner?.typing == true || partner?.isMusicFresh() == true) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (couple != null && couple.memberUids.size == 2) {
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                IconButton(
                                    onClick = { onStartCall(CallType.VIDEO) },
                                    colors = IconButtonDefaults.iconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                        contentColor = MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier.testTag("chat_video_call_button")
                                ) {
                                    Icon(
                                        Icons.Rounded.Videocam,
                                        contentDescription = "Start video call",
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onStartCall(CallType.AUDIO) },
                                    colors = IconButtonDefaults.iconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                        contentColor = MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier.testTag("chat_audio_call_button")
                                ) {
                                    Icon(
                                        Icons.Rounded.Call,
                                        contentDescription = "Start audio call",
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Live Partner App / Now Playing strip inside Chat
                val partnerLiveBanner = when {
                    partner?.isMusicFresh() == true -> "🎵 Listening: ${partner.nowPlayingTitle}" +
                        (partner.nowPlayingArtist?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "")
                    partner?.isActivityFresh() == true -> partner.activityLabel.orEmpty()
                    else -> ""
                }
                val isPartnerMusicLive = partner?.isMusicFresh() == true
                AnimatedVisibility(visible = couple != null && partnerLiveBanner.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (isPartnerMusicLive) {
                                    Modifier
                                        .clickable { onListenToPartner() }
                                        .testTag("chat_listen_along_banner")
                                } else Modifier
                            )
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (isPartnerMusicLive) Icons.Rounded.MusicNote else Icons.Rounded.Favorite,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "$partnerDisplayName: $partnerLiveBanner",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (isPartnerMusicLive) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primary
                                ) {
                                    Text(
                                        text = "▶ Listen",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (couple == null) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        PairingRequiredCard(onOpenUsTab = onOpenUsTab)
                    }
                } else {
                    // Wide message canvas
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (messages.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize().padding(20.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                EmptyStateCard(
                                    icon = Icons.Rounded.ChatBubbleOutline,
                                    title = stringResource(R.string.empty_chat_title),
                                    subtitle = stringResource(R.string.empty_chat_subtitle)
                                )
                            }
                        } else {
                            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                val bubbleMaxWidth: Dp = (maxWidth * 0.85f).coerceAtMost(460.dp)

                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(
                                        start = 8.dp,
                                        end = 8.dp,
                                        top = 10.dp,
                                        bottom = 12.dp
                                    )
                                ) {
                                    if (hasMoreMessages) {
                                        item(key = "load_older_messages_header") {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 6.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                TextButton(
                                                    onClick = onLoadOlderMessages,
                                                    enabled = !isLoadingOlderMessages,
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("load_older_messages_button")
                                                ) {
                                                    if (isLoadingOlderMessages) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier.size(18.dp),
                                                            strokeWidth = 2.dp
                                                        )
                                                        Spacer(Modifier.width(8.dp))
                                                    }
                                                    Text(
                                                        if (isLoadingOlderMessages) "Loading older messages…"
                                                        else "Load older messages"
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    itemsIndexed(
                                        items = chatEntries,
                                        key = { _, entry -> entry.stableKey }
                                    ) { index, entry ->
                                        when (entry) {
                                            is ChatListEntry.DayHeader -> {
                                                DateDividerPill(
                                                    label = entry.label,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(
                                                            top = if (index == 0) 2.dp else 14.dp,
                                                            bottom = 8.dp
                                                        )
                                                )
                                            }

                                            is ChatListEntry.MessageRow -> {
                                                val msg = entry.message
                                                val isMine = msg.senderUid == currentUserId
                                                val isSeen = isMine && partner != null && partner.userId in msg.seenByUids
                                                ChatBubble(
                                                    message = msg,
                                                    isMine = isMine,
                                                    isSeen = isSeen,
                                                    isFirstInGroup = entry.isFirstInGroup,
                                                    isLastInGroup = entry.isLastInGroup,
                                                    maxBubbleWidth = bubbleMaxWidth,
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
                                                    onLongPress = { selectedMessageForActions = msg },
                                                    modifier = Modifier.padding(
                                                        top = if (entry.isFirstInGroup) 8.dp else 3.dp
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Scroll-to-latest floating pill
                        androidx.compose.animation.AnimatedVisibility(
                            visible = showScrollToBottom,
                            enter = fadeIn() + scaleIn(initialScale = 0.8f),
                            exit = fadeOut() + scaleOut(targetScale = 0.8f),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 12.dp, bottom = 10.dp)
                        ) {
                            SmallFloatingActionButton(
                                onClick = {
                                    scope.launch {
                                        if (chatEntries.isNotEmpty()) {
                                            listState.animateScrollToItem(chatEntries.lastIndex)
                                        }
                                    }
                                },
                                shape = CircleShape,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.primary
                            ) {
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Scroll to latest message"
                                )
                            }
                        }
                    }

                    // Bottom WhatsApp-style floating composer area
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Reply Preview Banner (sleek rounded bar above input pill)
                        AnimatedVisibility(visible = replyTarget != null) {
                            replyTarget?.let { target ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    tonalElevation = 2.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(4.dp)
                                                .height(34.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(MaterialTheme.colorScheme.primary)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = target.senderName,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = target.body.ifBlank { target.fileName ?: target.parsedType.name },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(onClick = { replyTarget = null }) {
                                            Icon(
                                                Icons.Rounded.Close,
                                                contentDescription = "Cancel reply",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Quick romantic icebreaker / reaction chips when composer is empty
                        AnimatedVisibility(visible = draft.isEmpty() && !isRecording && replyTarget == null) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                contentPadding = PaddingValues(horizontal = 2.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(CoupleFunData.ChatQuickStarters) { (chipLabel, fullText) ->
                                    Surface(
                                        shape = RoundedCornerShape(50.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
                                        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50.dp))
                                            .clickable {
                                                onSendMessage(
                                                    MessageType.TEXT,
                                                    fullText,
                                                    null,
                                                    null,
                                                    null,
                                                    null,
                                                    null
                                                ) {}
                                            }
                                            .testTag("chat_quick_chip_${chipLabel.lowercase().replace(Regex("[^a-z0-9]"), "_")}")
                                    ) {
                                        Text(
                                            text = chipLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (isLoveNoteMode) {
                            Surface(
                                shape = RoundedCornerShape(50.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.9f),
                                modifier = Modifier.align(Alignment.Start).padding(start = 6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Favorite,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "Love Note mode — styled as a keepsake card",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                        }

                        if (isRecording) {
                            Surface(
                                shape = RoundedCornerShape(28.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shadowElevation = 3.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(11.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.error)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = "Recording… ${MediaUtils.formatDuration(recordingSec)} / 1:00",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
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
                                            colors = IconButtonDefaults.iconButtonColors(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary
                                            ),
                                            modifier = Modifier.testTag("stop_voice_button")
                                        ) {
                                            Icon(
                                                Icons.Rounded.Stop,
                                                contentDescription = "Stop and send voice note"
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            // Single-row WhatsApp-style pill + morphing Mic/Send button
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(28.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = if (isLoveNoteMode) {
                                        BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
                                    } else {
                                        BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                    },
                                    shadowElevation = 2.dp,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.Bottom
                                    ) {
                                        IconButton(
                                            onClick = { isLoveNoteMode = !isLoveNoteMode },
                                            modifier = Modifier.testTag("chat_love_note_chip")
                                        ) {
                                            Icon(
                                                imageVector = if (isLoveNoteMode) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                                contentDescription = "Toggle Love Note mode",
                                                tint = if (isLoveNoteMode) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(vertical = 14.dp),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            if (draft.isEmpty()) {
                                                Text(
                                                    text = if (isLoveNoteMode) "Write a love note…" else stringResource(R.string.message_placeholder),
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            BasicTextField(
                                                value = draft,
                                                onValueChange = {
                                                    draft = it.take(2000)
                                                    onSetTyping(it.isNotBlank())
                                                },
                                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    fontStyle = if (isLoveNoteMode) FontStyle.Italic else FontStyle.Normal
                                                ),
                                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                                maxLines = 5,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("chat_message_input")
                                            )
                                        }

                                        if (draft.isBlank()) {
                                            IconButton(
                                                onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                                                modifier = Modifier.testTag("chat_file_button")
                                            ) {
                                                Icon(
                                                    Icons.Rounded.AttachFile,
                                                    contentDescription = "Attach file (up to 400 KB)",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(21.dp)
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
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(21.dp)
                                                )
                                            }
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
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(21.dp)
                                                )
                                            }
                                        } else {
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
                                                    contentDescription = "Attach photo with caption",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(21.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Morphing Mic / Send Circle Action Button
                                if (draft.isBlank()) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                        shadowElevation = 3.dp,
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                val granted = ContextCompat.checkSelfPermission(
                                                    context, Manifest.permission.RECORD_AUDIO
                                                ) == PackageManager.PERMISSION_GRANTED
                                                if (granted) {
                                                    voiceRecorder.start().onSuccess { isRecording = true }
                                                        .onFailure { onShowToast(it.localizedMessage ?: "Mic error.") }
                                                } else {
                                                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                }
                                            }
                                            .testTag("chat_voice_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Rounded.Mic,
                                                contentDescription = "Record voice note",
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                } else {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                        shadowElevation = 3.dp,
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                val text = draft.trim()
                                                if (text.isNotEmpty()) {
                                                    val msgType = if (isLoveNoteMode) MessageType.LOVE_NOTE else MessageType.TEXT
                                                    onSendMessage(msgType, text, null, null, null, null, replyTarget) {
                                                        draft = ""
                                                        replyTarget = null
                                                        isLoveNoteMode = false
                                                        onSetTyping(false)
                                                    }
                                                }
                                            }
                                            .testTag("chat_send_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.AutoMirrored.Rounded.Send,
                                                contentDescription = "Send message",
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(21.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Message action dialog (Reply / Save to Moments / Delete)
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
                    if (msg.body.isNotBlank()) {
                        TextButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("JustUs message", msg.body))
                                onShowToast("Copied message text")
                                selectedMessageForActions = null
                            },
                            modifier = Modifier.testTag("copy_message_action")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy text")
                        }
                    }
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

@Composable
private fun DateDividerPill(
    label: String,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Surface(
            shape = RoundedCornerShape(50.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
            shadowElevation = 0.5.dp
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatBubble(
    message: ChatMessage,
    isMine: Boolean,
    isSeen: Boolean,
    isFirstInGroup: Boolean,
    isLastInGroup: Boolean,
    maxBubbleWidth: Dp,
    bubbleStyle: ChatBubbleStyle,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onImageClick: () -> Unit,
    onFileClick: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isLoveNote = message.parsedType == MessageType.LOVE_NOTE
    val bubbleColor = when {
        isLoveNote -> MaterialTheme.colorScheme.tertiaryContainer
        isMine -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentColor = when {
        isLoveNote -> MaterialTheme.colorScheme.onTertiaryContainer
        isMine -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val shape = when {
        isLoveNote || bubbleStyle == ChatBubbleStyle.LOVE_LETTER -> RoundedCornerShape(16.dp)
        bubbleStyle == ChatBubbleStyle.PILL -> RoundedCornerShape(
            topStart = 24.dp,
            topEnd = 24.dp,
            bottomStart = if (!isMine && isLastInGroup) 8.dp else 24.dp,
            bottomEnd = if (isMine && isLastInGroup) 8.dp else 24.dp
        )
        else -> RoundedCornerShape(
            topStart = if (!isMine && !isFirstInGroup) 6.dp else 18.dp,
            topEnd = if (isMine && !isFirstInGroup) 6.dp else 18.dp,
            bottomStart = if (!isMine && isLastInGroup) 4.dp else 18.dp,
            bottomEnd = if (isMine && isLastInGroup) 4.dp else 18.dp
        )
    }
    val borderStroke = when {
        isLoveNote -> BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
        bubbleStyle == ChatBubbleStyle.LOVE_LETTER -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        !isMine -> BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        else -> null
    }
    val bitmap = remember(message.mediaBase64, message.messageType) {
        if (message.parsedType == MessageType.IMAGE) MediaUtils.decodeBase64Bitmap(message.mediaBase64) else null
    }
    val timeLabel = message.createdAt?.toDate()?.time?.let { MediaUtils.formatTime(it) }.orEmpty()

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            modifier = Modifier
                .widthIn(min = 76.dp, max = maxBubbleWidth)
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
            shadowElevation = if (isLoveNote) 2.dp else 1.dp,
            border = borderStroke
        ) {
            Column(
                modifier = Modifier.padding(
                    start = if (message.parsedType == MessageType.IMAGE) 5.dp else 12.dp,
                    end = if (message.parsedType == MessageType.IMAGE) 5.dp else 10.dp,
                    top = if (message.parsedType == MessageType.IMAGE) 5.dp else 8.dp,
                    bottom = if (message.parsedType == MessageType.IMAGE && message.body.isBlank()) 5.dp else 6.dp
                )
            ) {
                if (isLoveNote) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                        Color.Transparent
                                    )
                                ),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "LOVE NOTE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.9.sp
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }

                if (!message.replyToPreview.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .padding(bottom = 6.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(contentColor.copy(alpha = 0.11f))
                            .padding(end = 10.dp, top = 5.dp, bottom = 5.dp, start = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(22.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (isMine) contentColor.copy(alpha = 0.85f) else MaterialTheme.colorScheme.primary)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = message.replyToPreview,
                            style = MaterialTheme.typography.bodySmall,
                            color = contentColor.copy(alpha = 0.92f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                when (message.parsedType) {
                    MessageType.IMAGE -> {
                        Box {
                            if (bitmap != null) {
                                Image(
                                    bitmap = bitmap.asImageBitmap(),
                                    contentDescription = message.body.ifBlank { "Shared photo" },
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(230.dp)
                                        .clip(RoundedCornerShape(13.dp))
                                )
                            }
                            if (message.body.isBlank() && timeLabel.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(50.dp),
                                    color = Color.Black.copy(alpha = 0.48f),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(6.dp)
                                ) {
                                    TimestampTicksRow(
                                        timeLabel = timeLabel,
                                        isMine = isMine,
                                        isSeen = isSeen,
                                        tint = Color.White,
                                        seenTint = Color(0xFF90CAF9),
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        if (message.body.isNotBlank()) {
                            Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
                                Text(
                                    text = message.body,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = contentColor
                                )
                                TimestampTicksRow(
                                    timeLabel = timeLabel,
                                    isMine = isMine,
                                    isSeen = isSeen,
                                    tint = contentColor.copy(alpha = 0.72f),
                                    seenTint = if (isMine) Color(0xFFFFE57F) else Color(0xFF42A5F5),
                                    modifier = Modifier.align(Alignment.End).padding(top = 2.dp)
                                )
                            }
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
                        TimestampTicksRow(
                            timeLabel = timeLabel,
                            isMine = isMine,
                            isSeen = isSeen,
                            tint = contentColor.copy(alpha = 0.72f),
                            seenTint = if (isMine) Color(0xFFFFE57F) else Color(0xFF42A5F5),
                            modifier = Modifier.align(Alignment.End)
                        )
                    }

                    MessageType.FILE -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(contentColor.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.InsertDriveFile,
                                    contentDescription = null,
                                    tint = contentColor,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f, fill = false)) {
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
                                    color = contentColor.copy(alpha = 0.75f)
                                )
                            }
                        }
                        TimestampTicksRow(
                            timeLabel = timeLabel,
                            isMine = isMine,
                            isSeen = isSeen,
                            tint = contentColor.copy(alpha = 0.72f),
                            seenTint = if (isMine) Color(0xFFFFE57F) else Color(0xFF42A5F5),
                            modifier = Modifier.align(Alignment.End).padding(top = 2.dp)
                        )
                    }

                    MessageType.LOVE_NOTE -> {
                        Text(
                            text = message.body,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontStyle = FontStyle.Italic,
                                lineHeight = 23.sp
                            ),
                            color = contentColor
                        )
                        TimestampTicksRow(
                            timeLabel = timeLabel,
                            isMine = isMine,
                            isSeen = isSeen,
                            tint = contentColor.copy(alpha = 0.72f),
                            seenTint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.align(Alignment.End).padding(top = 4.dp)
                        )
                    }

                    else -> {
                        Column(modifier = Modifier.widthIn(max = maxBubbleWidth)) {
                            Text(
                                text = message.body,
                                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 22.sp),
                                color = contentColor
                            )
                            TimestampTicksRow(
                                timeLabel = timeLabel,
                                isMine = isMine,
                                isSeen = isSeen,
                                tint = contentColor.copy(alpha = 0.72f),
                                seenTint = if (isMine) Color(0xFFB3E5FC) else Color(0xFF42A5F5),
                                modifier = Modifier.align(Alignment.End).padding(top = 1.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimestampTicksRow(
    timeLabel: String,
    isMine: Boolean,
    isSeen: Boolean,
    tint: Color,
    seenTint: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (timeLabel.isNotEmpty()) {
            Text(
                text = timeLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = tint
            )
        }
        if (isMine) {
            Icon(
                imageVector = if (isSeen) Icons.Rounded.DoneAll else Icons.Rounded.Done,
                contentDescription = if (isSeen) "Seen" else "Sent",
                tint = if (isSeen) seenTint else tint,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

private fun buildGroupedChatEntries(messages: List<ChatMessage>): List<ChatListEntry> {
    if (messages.isEmpty()) return emptyList()
    val result = mutableListOf<ChatListEntry>()
    val todayCal = Calendar.getInstance()
    val yesterdayCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val dayKeyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val labelFmt = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())

    var lastDayKey: String? = null
    for (i in messages.indices) {
        val msg = messages[i]
        val msgMs = msg.createdAt?.toDate()?.time
        val dayKey = msgMs?.let { dayKeyFmt.format(Date(it)) } ?: lastDayKey ?: "today"
        if (dayKey != lastDayKey) {
            lastDayKey = dayKey
            val label = when {
                msgMs == null -> "Today"
                dayKey == dayKeyFmt.format(todayCal.time) -> "Today"
                dayKey == dayKeyFmt.format(yesterdayCal.time) -> "Yesterday"
                else -> labelFmt.format(Date(msgMs))
            }
            result.add(ChatListEntry.DayHeader(label, stableKey = "day_${dayKey}_$i"))
        }

        val prev = messages.getOrNull(i - 1)
        val next = messages.getOrNull(i + 1)
        val prevDay = prev?.createdAt?.toDate()?.time?.let { dayKeyFmt.format(Date(it)) }
        val nextDay = next?.createdAt?.toDate()?.time?.let { dayKeyFmt.format(Date(it)) }

        val isFirstInGroup = prev == null || prev.senderUid != msg.senderUid || prevDay != dayKey
        val isLastInGroup = next == null || next.senderUid != msg.senderUid || nextDay != dayKey

        result.add(
            ChatListEntry.MessageRow(
                message = msg,
                isFirstInGroup = isFirstInGroup,
                isLastInGroup = isLastInGroup
            )
        )
    }
    return result
}
