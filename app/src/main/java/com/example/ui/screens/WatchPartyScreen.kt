package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CoupleMember
import com.example.data.MediaLaunchHelper
import com.example.data.WatchPartyChatMessage
import com.example.data.WatchPartyPlaybackState
import com.example.data.WatchPartySession
import com.example.data.WatchPartySourceType
import kotlinx.coroutines.delay

private val QUICK_APP_PRESETS = listOf(
    Triple("YouTube", "com.google.android.youtube", "https://www.youtube.com/watch?v="),
    Triple("Netflix", "com.netflix.mediaclient", "https://www.netflix.com"),
    Triple("Spotify", "com.spotify.music", "https://open.spotify.com"),
    Triple("YT Music", "com.google.android.apps.youtube.music", "https://music.youtube.com"),
    Triple("Disney+", "com.disney.disneyplus", "https://www.disneyplus.com"),
    Triple("Prime", "com.amazon.avod.thirdpartyclient", "https://www.primevideo.com")
)

private val PARTY_REACTIONS = listOf("❤️", "😂", "😭", "🔥", "🍿", "🎵")

private fun copyLinkToClipboard(context: Context, url: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("JustUs Watch Party Link", url))
    Toast.makeText(context, "Link copied!", Toast.LENGTH_SHORT).show()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchPartyScreen(
    currentUserId: String,
    partner: CoupleMember?,
    partnerName: String,
    session: WatchPartySession?,
    chatMessages: List<WatchPartyChatMessage>,
    onBack: () -> Unit,
    onStartFromLink: (url: String, titleOverride: String) -> Unit,
    onStartExternalPreset: (appName: String, packageName: String?, title: String, mediaUrl: String?) -> Unit,
    onStartListenTogetherFromPartner: (CoupleMember) -> Unit,
    onSetPlaybackState: (playing: Boolean, positionMs: Long, durationMs: Long?) -> Unit,
    onTogglePlayback: (positionMs: Long, durationMs: Long?) -> Unit,
    onSeek: (positionMs: Long, durationMs: Long?) -> Unit,
    onReportDuration: (durationMs: Long, currentPosMs: Long) -> Unit,
    onTriggerCountdown: (positionMs: Long) -> Unit,
    onSendReaction: (emoji: String) -> Unit,
    onSendChat: (body: String) -> Unit,
    onInvitePartner: (WatchPartySession) -> Unit,
    onEndParty: () -> Unit,
    onStartVideoCall: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    var showPickerOverride by remember { mutableStateOf(false) }
    var linkInput by remember { mutableStateOf("") }
    var titleInput by remember { mutableStateOf("") }
    var chatDraft by remember { mutableStateOf("") }
    var liveLocalPosMs by remember(session?.title, session?.mediaId, session?.mediaUrl, session?.lastActionSeq) {
        mutableLongStateOf(session?.estimatedPositionMs() ?: 0L)
    }
    var liveLocalDurMs by remember(session?.title, session?.mediaId, session?.mediaUrl) {
        mutableLongStateOf(session?.durationMs ?: 0L)
    }
    var nowTickMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val detectedPreview = remember(linkInput, titleInput) {
        if (linkInput.isBlank()) null else MediaLaunchHelper.parseSharedMediaLink(linkInput, titleInput)
    }

    LaunchedEffect(session?.id, session?.playbackState, session?.countdownAtMs, session?.mediaUrl) {
        while (true) {
            nowTickMs = System.currentTimeMillis()
            if (session != null && session.parsedSourceType == WatchPartySourceType.EXTERNAL_APP) {
                liveLocalPosMs = session.estimatedPositionMs(nowTickMs)
            }
            delay(250L)
        }
    }

    val countdownRemainingSec = remember(session?.countdownAtMs, nowTickMs) {
        val target = session?.countdownAtMs ?: return@remember 0
        val diff = target - nowTickMs
        if (diff > 0L) ((diff + 999L) / 1000L).toInt().coerceAtMost(5) else 0
    }

    LaunchedEffect(session?.mediaUrl, session?.mediaId, session?.title) {
        if (session != null) showPickerOverride = false
    }

    val listState = rememberLazyListState()
    LaunchedEffect(chatMessages.size) {
        if (chatMessages.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(chatMessages.lastIndex) }
        }
    }

    val activeSession = if (showPickerOverride) null else session
    val effectiveIsPlaying = activeSession != null &&
        activeSession.parsedPlaybackState == WatchPartyPlaybackState.PLAYING &&
        countdownRemainingSec == 0

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (activeSession != null) "Watch & Listen" else "Start a Party",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (activeSession != null) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (activeSession.parsedPlaybackState == WatchPartyPlaybackState.PLAYING) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                }
                            ) {
                                Text(
                                    text = if (countdownRemainingSec > 0) "SYNC ${countdownRemainingSec}..."
                                    else if (activeSession.parsedPlaybackState == WatchPartyPlaybackState.PLAYING) "● SYNCED"
                                    else "PAUSED",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (activeSession.parsedPlaybackState == WatchPartyPlaybackState.PLAYING) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("watch_party_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (activeSession != null) {
                        IconButton(
                            onClick = { onInvitePartner(activeSession) },
                            modifier = Modifier.testTag("watch_party_invite_btn")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Invite partner in chat")
                        }
                        IconButton(
                            onClick = { showPickerOverride = true },
                            modifier = Modifier.testTag("watch_party_switch_btn")
                        ) {
                            Icon(Icons.Default.SwapHoriz, contentDescription = "Switch link or app")
                        }
                        IconButton(
                            onClick = onEndParty,
                            modifier = Modifier.testTag("watch_party_end_btn")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "End party")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        modifier = Modifier.imePadding()
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (activeSession == null) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (session != null && showPickerOverride) {
                        item {
                            FilledTonalButton(
                                onClick = { showPickerOverride = false },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Return to active room: ${session.title}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    if (partner != null && partner.isMusicFresh()) {
                        item {
                            PartnerListenAlongBanner(
                                partner = partner,
                                partnerName = partnerName,
                                onListenNow = {
                                    val res = MediaLaunchHelper.listenAlongToPartner(
                                        context = context,
                                        title = partner.nowPlayingTitle.orEmpty(),
                                        artist = partner.nowPlayingArtist.orEmpty(),
                                        appName = partner.nowPlayingApp.orEmpty(),
                                        packageName = partner.nowPlayingPackage
                                    )
                                    Toast.makeText(
                                        context,
                                        res.getOrElse { it.message ?: "Could not open music app" },
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onStartSyncedRoom = { onStartListenTogetherFromPartner(partner) }
                            )
                        }
                    }

                    item {
                        Card(
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.Movie, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                        }
                                    }
                                    Column {
                                        Text(
                                            "Watch & Listen Together",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            "Both of you control play, pause, seek & switching links. YouTube & direct media play in-app; Netflix & Spotify use our shared remote!",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = linkInput,
                                    onValueChange = { linkInput = it },
                                    label = { Text("Paste link (YouTube, Netflix, Spotify, YT Music, .mp3, .mp4)") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("watch_party_link_input")
                                )

                                // Live auto-detection preview badge before starting!
                                if (detectedPreview != null) {
                                    val modeText = when (detectedPreview.sourceType) {
                                        WatchPartySourceType.YOUTUBE -> "Plays & syncs directly inside JustUs"
                                        WatchPartySourceType.AUDIO_URL -> "Streams & syncs directly inside JustUs"
                                        WatchPartySourceType.VIDEO_URL -> "Streams & syncs directly inside JustUs"
                                        WatchPartySourceType.EXTERNAL_APP -> "Synced remote + Open in ${detectedPreview.appName} + 3-2-1 countdown"
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                            Column {
                                                Text(
                                                    "Detected: ${detectedPreview.appName}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                                Text(
                                                    modeText,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                                )
                                            }
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = titleInput,
                                    onValueChange = { titleInput = it },
                                    label = { Text("Optional movie or song title") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("watch_party_title_input")
                                )

                                Button(
                                    onClick = {
                                        onStartFromLink(linkInput, titleInput)
                                        linkInput = ""
                                        titleInput = ""
                                    },
                                    enabled = detectedPreview != null,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("watch_party_start_link_btn")
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Start Synced Party", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "Quick Start with an App",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            Text(
                                "Tip: Type a song or movie name above first so \"Open in App\" jumps straight to it!",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                QUICK_APP_PRESETS.forEach { (appName, pkg, defaultUrl) ->
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable {
                                                if (appName == "YouTube" && linkInput.isBlank()) {
                                                    linkInput = defaultUrl
                                                } else if (linkInput.isNotBlank() && MediaLaunchHelper.parseSharedMediaLink(linkInput, titleInput) != null) {
                                                    onStartFromLink(linkInput, titleInput)
                                                    linkInput = ""
                                                    titleInput = ""
                                                } else {
                                                    val customTitle = titleInput.trim().ifBlank { "$appName Night" }
                                                    onStartExternalPreset(appName, pkg, customTitle, defaultUrl)
                                                    titleInput = ""
                                                }
                                            }
                                            .testTag("watch_party_preset_${appName.lowercase().replace("+", "plus").replace(" ", "_")}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            val emoji = when (appName) {
                                                "Netflix" -> "🎬"
                                                "Spotify" -> "💚"
                                                "YT Music" -> "🎧"
                                                "YouTube" -> "▶️"
                                                "Disney+" -> "✨"
                                                else -> "🍿"
                                            }
                                            Text(emoji, fontSize = 15.sp)
                                            Text(
                                                appName,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "🤝 Two-way control: Either you OR $partnerName can press Play, Pause, Seek, trigger 3-2-1 Sync, or switch links at any time. For Netflix & Disney+ video watching, tap the screen-share button inside the room to start a call!",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
            } else {
                // --- ACTIVE TELEPARTY ROOM ---
                val lastActorLabel = if (activeSession.lastActionByUid == currentUserId) "You" else partnerName
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp)
                ) {
                    Spacer(Modifier.height(4.dp))

                    // Player stage — keyed by sourceType/mediaId/mediaUrl so switching links by EITHER side always reloads!
                    Box(modifier = Modifier.fillMaxWidth()) {
                        key(activeSession.sourceType, activeSession.mediaId, activeSession.mediaUrl) {
                            when (activeSession.parsedSourceType) {
                                WatchPartySourceType.YOUTUBE -> YouTubeSyncPlayer(
                                    videoId = activeSession.mediaId.orEmpty(),
                                    isPlaying = effectiveIsPlaying,
                                    targetPositionMs = activeSession.estimatedPositionMs(),
                                    lastActionSeq = activeSession.lastActionSeq,
                                    onPositionTick = { pos, dur ->
                                        liveLocalPosMs = pos
                                        if (dur > 0L) {
                                            liveLocalDurMs = dur
                                            onReportDuration(dur, pos)
                                        }
                                    },
                                    onUserStateToggle = { playing, pos ->
                                        onSetPlaybackState(playing, pos, liveLocalDurMs.takeIf { it > 0L })
                                    },
                                    onUserSeek = { pos ->
                                        liveLocalPosMs = pos
                                        onSeek(pos, liveLocalDurMs.takeIf { it > 0L })
                                    },
                                    onOpenExternally = {
                                        MediaLaunchHelper.openExternalMedia(
                                            context = context,
                                            mediaUrl = activeSession.mediaUrl,
                                            packageName = activeSession.packageName,
                                            title = activeSession.title,
                                            appName = activeSession.appName.orEmpty()
                                        )
                                    }
                                )

                                WatchPartySourceType.VIDEO_URL -> DirectVideoSyncPlayer(
                                    mediaUrl = activeSession.mediaUrl.orEmpty(),
                                    isPlaying = effectiveIsPlaying,
                                    targetPositionMs = activeSession.estimatedPositionMs(),
                                    lastActionSeq = activeSession.lastActionSeq,
                                    onPositionTick = { pos, dur ->
                                        liveLocalPosMs = pos
                                        if (dur > 0L) {
                                            liveLocalDurMs = dur
                                            onReportDuration(dur, pos)
                                        }
                                    },
                                    onUserStateToggle = { playing, pos ->
                                        onSetPlaybackState(playing, pos, liveLocalDurMs.takeIf { it > 0L })
                                    },
                                    onUserSeek = { pos ->
                                        liveLocalPosMs = pos
                                        onSeek(pos, liveLocalDurMs.takeIf { it > 0L })
                                    },
                                    onOpenExternally = {
                                        MediaLaunchHelper.openExternalMedia(
                                            context = context,
                                            mediaUrl = activeSession.mediaUrl,
                                            title = activeSession.title
                                        )
                                    }
                                )

                                WatchPartySourceType.AUDIO_URL -> AudioStreamSyncPlayer(
                                    mediaUrl = activeSession.mediaUrl.orEmpty(),
                                    title = activeSession.title,
                                    artist = activeSession.artist.orEmpty(),
                                    isPlaying = effectiveIsPlaying,
                                    targetPositionMs = activeSession.estimatedPositionMs(),
                                    durationMs = activeSession.durationMs,
                                    lastActionSeq = activeSession.lastActionSeq,
                                    onPositionTick = { pos, dur ->
                                        liveLocalPosMs = pos
                                        if (dur > 0L) {
                                            liveLocalDurMs = dur
                                            onReportDuration(dur, pos)
                                        }
                                    },
                                    onSeek = { pos ->
                                        liveLocalPosMs = pos
                                        onSeek(pos, liveLocalDurMs.takeIf { it > 0L })
                                    },
                                    onOpenExternally = {
                                        MediaLaunchHelper.openExternalMedia(
                                            context = context,
                                            mediaUrl = activeSession.mediaUrl,
                                            title = activeSession.title
                                        )
                                    }
                                )

                                WatchPartySourceType.EXTERNAL_APP -> ExternalAppSyncStage(
                                    session = activeSession,
                                    estimatedPosMs = liveLocalPosMs,
                                    onOpenApp = {
                                        val res = MediaLaunchHelper.openExternalMedia(
                                            context = context,
                                            mediaUrl = activeSession.mediaUrl,
                                            packageName = activeSession.packageName,
                                            title = activeSession.title,
                                            artist = activeSession.artist.orEmpty(),
                                            appName = activeSession.appName.orEmpty()
                                        )
                                        res.onFailure {
                                            Toast.makeText(context, it.message ?: "App not installed", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onCopyLink = {
                                        activeSession.mediaUrl?.let { copyLinkToClipboard(context, it) }
                                    },
                                    onSeek = { pos ->
                                        liveLocalPosMs = pos
                                        onSeek(pos, liveLocalDurMs.takeIf { it > 0L })
                                    },
                                    onStartVideoCall = onStartVideoCall
                                )
                            }
                        }

                        if (countdownRemainingSec > 0) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(Color(0xBB120919)),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "$countdownRemainingSec",
                                        fontSize = 64.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Pressing play together!",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        FloatingPartyReactions(
                            emoji = activeSession.reactionEmoji,
                            triggerSeq = activeSession.reactionSeq,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 12.dp)
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    // Title + two-sided status + synced transport bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeSession.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Both control · Last: $lastActorLabel · ${MediaLaunchHelper.formatTimeMs(liveLocalPosMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!activeSession.mediaUrl.isNullOrBlank() && activeSession.parsedSourceType != WatchPartySourceType.EXTERNAL_APP) {
                                IconButton(
                                    onClick = { copyLinkToClipboard(context, activeSession.mediaUrl) },
                                    modifier = Modifier.testTag("watch_party_copy_header_btn")
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy media link", modifier = Modifier.size(18.dp))
                                }
                            }
                            IconButton(
                                onClick = { onSeek((liveLocalPosMs - 10_000L).coerceAtLeast(0L), liveLocalDurMs.takeIf { it > 0L }) },
                                modifier = Modifier.testTag("watch_party_back10_btn")
                            ) {
                                Icon(Icons.Default.Replay10, contentDescription = "Back 10 seconds")
                            }
                            FilledIconButton(
                                onClick = { onTogglePlayback(liveLocalPosMs, liveLocalDurMs.takeIf { it > 0L }) },
                                modifier = Modifier.size(48.dp).testTag("watch_party_playpause_btn")
                            ) {
                                Icon(
                                    imageVector = if (activeSession.parsedPlaybackState == WatchPartyPlaybackState.PLAYING) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "Play or pause for both"
                                )
                            }
                            IconButton(
                                onClick = { onSeek(liveLocalPosMs + 10_000L, liveLocalDurMs.takeIf { it > 0L }) },
                                modifier = Modifier.testTag("watch_party_fwd10_btn")
                            ) {
                                Icon(Icons.Default.Forward10, contentDescription = "Forward 10 seconds")
                            }
                            IconButton(
                                onClick = { onTriggerCountdown(liveLocalPosMs) },
                                modifier = Modifier.testTag("watch_party_countdown_btn")
                            ) {
                                Icon(Icons.Default.Timer, contentDescription = "3-2-1 sync countdown")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        PARTY_REACTIONS.forEach { emoji ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .clickable { onSendReaction(emoji) }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(emoji, fontSize = 18.sp)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Text(
                                text = "Live Party Chat",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(horizontal = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(bottom = 8.dp)
                            ) {
                                if (chatMessages.isEmpty()) {
                                    item {
                                        Text(
                                            "Say hi or drop a reaction while you watch together! 🍿",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(8.dp)
                                        )
                                    }
                                }
                                items(chatMessages, key = { it.id }) { msg ->
                                    val isMe = msg.senderUid == currentUserId
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = if (isMe) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest
                                        ) {
                                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
                                                if (!isMe) {
                                                    Text(
                                                        msg.senderName,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                                Text(
                                                    msg.body,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = if (isMe) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = chatDraft,
                                    onValueChange = { chatDraft = it },
                                    placeholder = { Text("React while watching…") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(22.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("watch_party_chat_input")
                                )
                                FilledIconButton(
                                    onClick = {
                                        val clean = chatDraft.trim()
                                        if (clean.isNotEmpty()) {
                                            onSendChat(clean)
                                            chatDraft = ""
                                        }
                                    },
                                    enabled = chatDraft.isNotBlank(),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("watch_party_chat_send_btn")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send party message")
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun PartnerListenAlongBanner(
    partner: CoupleMember,
    partnerName: String,
    onListenNow: () -> Unit,
    onStartSyncedRoom: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF1F3A2F), Color(0xFF1E2235), Color(0xFF3E1F36))
                )
            )
            .padding(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.16f),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Headphones, contentDescription = null, tint = Color.White)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "$partnerName is listening right now",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF9BF6C8),
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        partner.nowPlayingTitle.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = listOfNotNull(
                        partner.nowPlayingArtist?.takeIf { it.isNotBlank() },
                        partner.nowPlayingApp?.takeIf { it.isNotBlank() }
                    ).joinToString(" · ")
                    if (subtitle.isNotBlank()) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onListenNow,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF191221)),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("watch_party_listen_partner_btn")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Listen now", fontWeight = FontWeight.Bold)
                }
                FilledTonalButton(
                    onClick = onStartSyncedRoom,
                    modifier = Modifier.testTag("watch_party_sync_partner_btn")
                ) {
                    Text("Sync Room")
                }
            }
        }
    }
}
