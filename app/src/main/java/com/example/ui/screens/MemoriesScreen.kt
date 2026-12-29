package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.example.R
import com.example.ai.AiMemoryCaption
import com.example.data.CompressedMedia
import com.example.data.CoupleSpace
import com.example.data.DateType
import com.example.data.LocalPrefs
import com.example.data.MediaUtils
import com.example.data.MemoryItem
import com.example.data.MemorySource
import com.example.data.MemoryType
import com.example.data.SpecialDate
import com.example.data.VoiceNotePlayer
import com.example.data.VoiceNoteRecorder
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PairingRequiredCard
import com.example.ui.components.RomanticGlowBackground
import com.example.ui.components.VoiceNoteRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoriesScreen(
    couple: CoupleSpace?,
    localPrefs: LocalPrefs,
    memories: List<MemoryItem>,
    dates: List<SpecialDate>,
    hasMoreMemories: Boolean = false,
    isLoadingOlderMemories: Boolean = false,
    onLoadOlderMemories: () -> Unit = {},
    onAddMemory: (
        title: String,
        caption: String,
        type: MemoryType,
        dateMillis: Long,
        mediaBase64: String?,
        thumbnailBase64: String?,
        mediaMimeType: String?,
        durationSec: Long?,
        onSaved: () -> Unit
    ) -> Unit,
    onLoadMemoryMedia: suspend (MemoryItem) -> Result<String> = { mem ->
        val b64 = mem.mediaBase64
        if (!b64.isNullOrBlank()) Result.success(b64)
        else Result.failure(IllegalStateException("Media unavailable."))
    },
    onWriteCaptionWithAi: (
        titleHint: String,
        vibe: String,
        mediaTypeLabel: String,
        photoBitmap: Bitmap?,
        onResult: (Result<AiMemoryCaption>) -> Unit
    ) -> Unit = { _, _, _, _, cb -> cb(Result.failure(IllegalStateException("AI not configured."))) },
    onToggleFavorite: (MemoryItem) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onAddSpecialDate: (
        title: String,
        note: String,
        type: DateType,
        targetDateMillis: Long,
        recurringYearly: Boolean,
        onSaved: () -> Unit
    ) -> Unit,
    onDeleteSpecialDate: (String) -> Unit,
    onShowToast: (String) -> Unit,
    onOpenUsTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sectionIndex by remember { mutableIntStateOf(0) } // 0 = Moments, 1 = Countdowns
    var filterTag by remember { mutableStateOf("ALL") }
    var showAddMemoryDialog by remember { mutableStateOf(false) }
    var preloadedSnapMedia by remember { mutableStateOf<Pair<MemoryType, CompressedMedia>?>(null) }
    var showAddDateDialog by remember { mutableStateOf(false) }
    var zoomMemoryPhotoBase64 by remember { mutableStateOf<String?>(null) }
    var playingVideoFile by remember { mutableStateOf<File?>(null) }
    var loadingMediaId by remember { mutableStateOf<String?>(null) }
    var pendingDeleteMemory by remember { mutableStateOf<MemoryItem?>(null) }
    var pendingDeleteDate by remember { mutableStateOf<SpecialDate?>(null) }

    val voicePlayer = remember(context) { VoiceNotePlayer(context) }
    var playingMemoryId by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose { voicePlayer.stop() }
    }

    // Quick Snapchat-style Photo/Video capture launchers right from the Moments screen
    var pendingQuickPhotoUri by remember { mutableStateOf<Uri?>(null) }
    val quickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { ok ->
        val uri = pendingQuickPhotoUri
        pendingQuickPhotoUri = null
        if (ok && uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) { MediaUtils.compressHdPhotoForMemory(context, uri) }
                res.onSuccess { media ->
                    preloadedSnapMedia = MemoryType.PHOTO to media
                    showAddMemoryDialog = true
                }.onFailure { onShowToast(it.localizedMessage ?: "Failed to save snap photo.") }
            }
        }
    }

    var pendingQuickVideoUri by remember { mutableStateOf<Uri?>(null) }
    val quickVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo()
    ) { ok ->
        val uri = pendingQuickVideoUri
        pendingQuickVideoUri = null
        if (ok && uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) { MediaUtils.readVideoWithThumbnail(context, uri) }
                res.onSuccess { media ->
                    preloadedSnapMedia = MemoryType.VIDEO to media
                    showAddMemoryDialog = true
                }.onFailure { onShowToast(it.localizedMessage ?: "Failed to load recorded video.") }
            }
        }
    }

    var pendingCameraAction by remember { mutableStateOf<String?>(null) }
    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingCameraAction
        pendingCameraAction = null
        if (!granted) {
            onShowToast("Camera permission is needed to snap moments.")
            return@rememberLauncherForActivityResult
        }
        when (action) {
            "PHOTO" -> {
                val (uri, _) = MediaUtils.createCameraPhotoUri(context)
                pendingQuickPhotoUri = uri
                quickPhotoLauncher.launch(uri)
            }
            "VIDEO" -> {
                val (uri, _) = MediaUtils.createCameraVideoUri(context)
                pendingQuickVideoUri = uri
                quickVideoLauncher.launch(uri)
            }
        }
    }

    fun launchQuickSnap(kind: String) {
        val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (hasCam) {
            if (kind == "PHOTO") {
                val (uri, _) = MediaUtils.createCameraPhotoUri(context)
                pendingQuickPhotoUri = uri
                quickPhotoLauncher.launch(uri)
            } else {
                val (uri, _) = MediaUtils.createCameraVideoUri(context)
                pendingQuickVideoUri = uri
                quickVideoLauncher.launch(uri)
            }
        } else {
            pendingCameraAction = kind
            cameraPermLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val filteredMemories = remember(memories, filterTag) {
        when (filterTag) {
            "FAVORITES" -> memories.filter { it.favorite }
            "CALLS" -> memories.filter { it.parsedSource == MemorySource.CALL_MANUAL || it.parsedSource == MemorySource.CALL_AUTO }
            "CHAT" -> memories.filter { it.parsedSource == MemorySource.CHAT_MANUAL || it.parsedSource == MemorySource.CHAT_AUTO }
            "PHOTO" -> memories.filter { it.parsedType == MemoryType.PHOTO }
            "VIDEO" -> memories.filter { it.parsedType == MemoryType.VIDEO }
            "VOICE" -> memories.filter { it.parsedType == MemoryType.VOICE }
            "NOTE" -> memories.filter { it.parsedType == MemoryType.NOTE || it.parsedType == MemoryType.MILESTONE }
            else -> memories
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
                    .widthIn(max = 640.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (sectionIndex == 0) "Our Moments" else "Our Little World",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = sectionIndex == 0,
                            onClick = { sectionIndex = 0 },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                            modifier = Modifier.testTag("tab_moments")
                        ) {
                            Text("Scrapbook")
                        }
                        SegmentedButton(
                            selected = sectionIndex == 1,
                            onClick = { sectionIndex = 1 },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                            modifier = Modifier.testTag("tab_countdowns")
                        ) {
                            Text("Countdowns")
                        }
                    }
                }

                if (couple == null) {
                    Box(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                        PairingRequiredCard(onOpenUsTab = onOpenUsTab)
                    }
                } else if (sectionIndex == 0) {
                    // Quick Snapchat-style Capture Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { launchQuickSnap("PHOTO") },
                            modifier = Modifier.weight(1f).testTag("snap_photo_button")
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Snap Photo")
                        }
                        FilledTonalButton(
                            onClick = { launchQuickSnap("VIDEO") },
                            modifier = Modifier.weight(1f).testTag("snap_video_button")
                        ) {
                            Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Snap Video")
                        }
                    }
                    Spacer(Modifier.height(10.dp))

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val filters = listOf(
                            "ALL" to "All",
                            "FAVORITES" to "Favorites",
                            "PHOTO" to "Photos",
                            "VIDEO" to "Videos",
                            "CALLS" to "Calls",
                            "CHAT" to "Chat",
                            "VOICE" to "Voice",
                            "NOTE" to "Notes"
                        )
                        items(filters) { (key, label) ->
                            FilterChip(
                                selected = filterTag == key,
                                onClick = { filterTag = key },
                                label = { Text(label) }
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (filteredMemories.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.AutoAwesome,
                                    title = stringResource(R.string.empty_memories_title),
                                    subtitle = stringResource(R.string.empty_memories_subtitle),
                                    actionLabel = "Add a memory",
                                    onAction = {
                                        preloadedSnapMedia = null
                                        showAddMemoryDialog = true
                                    },
                                    actionTag = "empty_add_memory_button"
                                )
                            }
                        } else {
                            items(filteredMemories, key = { it.id }) { mem ->
                                MemoryCard(
                                    memory = mem,
                                    isPlaying = playingMemoryId == mem.id,
                                    isLoadingMedia = loadingMediaId == mem.id,
                                    onImageClick = {
                                        val inline = mem.mediaBase64
                                        if (!inline.isNullOrBlank()) {
                                            zoomMemoryPhotoBase64 = inline
                                        } else if (mem.isChunkedMedia) {
                                            scope.launch {
                                                loadingMediaId = mem.id
                                                onLoadMemoryMedia(mem)
                                                    .onSuccess { zoomMemoryPhotoBase64 = it }
                                                    .onFailure { onShowToast(it.localizedMessage ?: "Could not load HD photo.") }
                                                loadingMediaId = null
                                            }
                                        } else if (!mem.thumbnailBase64.isNullOrBlank()) {
                                            zoomMemoryPhotoBase64 = mem.thumbnailBase64
                                        }
                                    },
                                    onPlayVideo = {
                                        scope.launch {
                                            loadingMediaId = mem.id
                                            onLoadMemoryMedia(mem)
                                                .onSuccess { b64 ->
                                                    val ext = if (mem.mediaMimeType?.contains("webm") == true) "webm" else "mp4"
                                                    val fileRes = withContext(Dispatchers.IO) {
                                                        MediaUtils.saveBase64ToCacheFile(context, mem.id, ext, b64)
                                                    }
                                                    fileRes.onSuccess { playingVideoFile = it }
                                                        .onFailure { onShowToast("Could not prepare video for playback.") }
                                                }
                                                .onFailure { onShowToast(it.localizedMessage ?: "Could not load video.") }
                                            loadingMediaId = null
                                        }
                                    },
                                    onTogglePlay = {
                                        scope.launch {
                                            val b64 = if (!mem.mediaBase64.isNullOrBlank()) {
                                                mem.mediaBase64
                                            } else if (mem.isChunkedMedia) {
                                                loadingMediaId = mem.id
                                                val res = onLoadMemoryMedia(mem)
                                                loadingMediaId = null
                                                res.getOrElse {
                                                    onShowToast(it.localizedMessage ?: "Could not load voice note.")
                                                    return@launch
                                                }
                                            } else {
                                                return@launch
                                            }
                                            voicePlayer.playOrStop(
                                                id = mem.id,
                                                base64 = b64,
                                                onStateChanged = { playingMemoryId = it },
                                                onError = onShowToast
                                            )
                                        }
                                    },
                                    onToggleFavorite = { onToggleFavorite(mem) },
                                    onDelete = { pendingDeleteMemory = mem }
                                )
                            }
                        }
                        if (hasMoreMemories) {
                            item(key = "load_more_memories_footer") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    OutlinedButton(
                                        onClick = onLoadOlderMemories,
                                        enabled = !isLoadingOlderMemories,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("load_more_memories_button")
                                    ) {
                                        if (isLoadingOlderMemories) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp
                                            )
                                            Spacer(Modifier.width(8.dp))
                                        }
                                        Text(
                                            if (isLoadingOlderMemories) "Loading more memories…"
                                            else "Load more memories"
                                        )
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(80.dp)) }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (dates.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.CalendarMonth,
                                    title = stringResource(R.string.empty_dates_title),
                                    subtitle = stringResource(R.string.empty_dates_subtitle),
                                    actionLabel = "Add a special date",
                                    onAction = { showAddDateDialog = true },
                                    actionTag = "empty_add_date_button"
                                )
                            }
                        } else {
                            items(dates, key = { it.id }) { dateItem ->
                                CountdownCard(
                                    dateItem = dateItem,
                                    onDelete = { pendingDeleteDate = dateItem }
                                )
                            }
                        }
                        item { Spacer(Modifier.height(80.dp)) }
                    }
                }
            }

            if (couple != null) {
                FloatingActionButton(
                    onClick = {
                        if (sectionIndex == 0) {
                            preloadedSnapMedia = null
                            showAddMemoryDialog = true
                        } else {
                            showAddDateDialog = true
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(20.dp)
                        .testTag("memories_fab")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = if (sectionIndex == 0) "Add memory" else "Add countdown date"
                    )
                }
            }
        }
    }

    zoomMemoryPhotoBase64?.let { b64 ->
        val bmp = remember(b64) { MediaUtils.decodeBase64Bitmap(b64) }
        Dialog(onDismissRequest = { zoomMemoryPhotoBase64 = null }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    IconButton(onClick = { zoomMemoryPhotoBase64 = null }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close photo preview")
                    }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Memory photo preview",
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

    playingVideoFile?.let { file ->
        Dialog(onDismissRequest = { playingVideoFile = null }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.Black
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        IconButton(onClick = { playingVideoFile = null }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Close video player",
                                tint = Color.White
                            )
                        }
                    }
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                val controller = MediaController(ctx)
                                controller.setAnchorView(this)
                                setMediaController(controller)
                                setVideoURI(Uri.fromFile(file))
                                setOnPreparedListener { mp ->
                                    mp.isLooping = true
                                    start()
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(420.dp)
                            .clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
                    )
                }
            }
        }
    }

    if (showAddMemoryDialog) {
        AddMemoryDialog(
            initialMedia = preloadedSnapMedia,
            onDismiss = {
                showAddMemoryDialog = false
                preloadedSnapMedia = null
            },
            onSave = { title, caption, type, dateMillis, b64, thumbB64, mime, dur ->
                onAddMemory(title, caption, type, dateMillis, b64, thumbB64, mime, dur) {
                    showAddMemoryDialog = false
                    preloadedSnapMedia = null
                }
            },
            onPickError = { onShowToast(it) },
            onCompressImage = { uri ->
                withContext(Dispatchers.IO) { MediaUtils.compressHdPhotoForMemory(context, uri) }
            },
            onReadVideo = { uri ->
                withContext(Dispatchers.IO) { MediaUtils.readVideoWithThumbnail(context, uri) }
            },
            onWriteCaptionWithAi = onWriteCaptionWithAi,
            autoAiCaptionMemories = localPrefs.autoAiCaptionMemories
        )
    }

    if (showAddDateDialog) {
        AddSpecialDateDialog(
            onDismiss = { showAddDateDialog = false },
            onSave = { title, note, type, targetMillis, recurring ->
                onAddSpecialDate(title, note, type, targetMillis, recurring) {
                    showAddDateDialog = false
                }
            }
        )
    }

    pendingDeleteMemory?.let { mem ->
        AlertDialog(
            onDismissRequest = { pendingDeleteMemory = null },
            title = { Text("Delete memory?") },
            text = { Text("Remove \"${mem.title}\" from Our Moments? This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteMemory(mem.id)
                    pendingDeleteMemory = null
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteMemory = null }) { Text("Cancel") }
            }
        )
    }

    pendingDeleteDate?.let { dateItem ->
        AlertDialog(
            onDismissRequest = { pendingDeleteDate = null },
            title = { Text("Delete countdown?") },
            text = { Text("Remove \"${dateItem.title}\" from your special dates?") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteSpecialDate(dateItem.id)
                    pendingDeleteDate = null
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteDate = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun MemoryCard(
    memory: MemoryItem,
    isPlaying: Boolean,
    isLoadingMedia: Boolean,
    onImageClick: () -> Unit,
    onPlayVideo: () -> Unit,
    onTogglePlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit
) {
    val previewB64 = memory.thumbnailBase64 ?: memory.mediaBase64
    val bmp = remember(previewB64, memory.memoryType) {
        if (memory.parsedType == MemoryType.PHOTO || memory.parsedType == MemoryType.VIDEO) {
            MediaUtils.decodeBase64Bitmap(previewB64)
        } else null
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column {
            if (memory.parsedType == MemoryType.VIDEO) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .clickable(enabled = !isLoadingMedia, onClick = onPlayVideo),
                    contentAlignment = Alignment.Center
                ) {
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = memory.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.58f),
                        modifier = Modifier.size(62.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isLoadingMedia) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(26.dp)
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.PlayArrow,
                                    contentDescription = "Play video memory",
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = "VIDEO • ${MediaUtils.formatDuration(memory.durationSec ?: 0L)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            } else if (bmp != null) {
                Box(modifier = Modifier.fillMaxWidth().height(210.dp)) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = memory.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(enabled = !isLoadingMedia, onClick = onImageClick)
                    )
                    if (isLoadingMedia) {
                        Box(
                            modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = Color.White)
                        }
                    } else if (memory.isChunkedMedia) {
                        Surface(
                            shape = RoundedCornerShape(50.dp),
                            color = Color.Black.copy(alpha = 0.55f),
                            modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
                        ) {
                            Text(
                                text = "HD",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (memory.parsedSource != MemorySource.MANUAL) {
                            Surface(
                                shape = RoundedCornerShape(50.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                            ) {
                                Text(
                                    text = memory.parsedSource.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = memory.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${MediaUtils.formatDate(memory.dateMillis)} • by ${memory.authorName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row {
                        IconButton(
                            onClick = onToggleFavorite,
                            modifier = Modifier.testTag("favorite_memory_button")
                        ) {
                            Icon(
                                imageVector = if (memory.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = if (memory.favorite) "Remove favorite" else "Mark favorite",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("delete_memory_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Delete memory",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (memory.parsedType == MemoryType.VOICE && (!memory.mediaBase64.isNullOrBlank() || memory.isChunkedMedia)) {
                    VoiceNoteRow(
                        isPlaying = isPlaying,
                        durationSec = memory.durationSec ?: 0L,
                        tintColor = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        onTogglePlay = onTogglePlay
                    )
                }
                if (memory.caption.isNotBlank()) {
                    Text(
                        text = memory.caption,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun CountdownCard(
    dateItem: SpecialDate,
    onDelete: () -> Unit
) {
    val days = MediaUtils.daysUntil(dateItem.targetDateMillis, dateItem.recurringYearly)
    val (badgeNumber, badgeUnit) = when {
        days == 0L -> "Today" to "!"
        days > 0L -> "$days" to if (days == 1L) "day left" else "days left"
        else -> "${-days}" to "days ago"
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.secondary
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = badgeNumber,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1
                    )
                    if (days != 0L) {
                        Text(
                            text = badgeUnit,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f),
                            maxLines = 1
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = dateItem.parsedType.label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = dateItem.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = MediaUtils.formatDate(dateItem.targetDateMillis) +
                        if (dateItem.recurringYearly) " • Yearly" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (dateItem.note.isNotBlank()) {
                    Text(
                        text = dateItem.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = "Delete special date",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AddMemoryDialog(
    initialMedia: Pair<MemoryType, CompressedMedia>?,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        caption: String,
        type: MemoryType,
        dateMillis: Long,
        mediaBase64: String?,
        thumbnailBase64: String?,
        mediaMimeType: String?,
        durationSec: Long?
    ) -> Unit,
    onPickError: (String) -> Unit,
    onCompressImage: suspend (Uri) -> Result<CompressedMedia>,
    onReadVideo: suspend (Uri) -> Result<CompressedMedia>,
    onWriteCaptionWithAi: (
        titleHint: String,
        vibe: String,
        mediaTypeLabel: String,
        photoBitmap: Bitmap?,
        onResult: (Result<AiMemoryCaption>) -> Unit
    ) -> Unit,
    autoAiCaptionMemories: Boolean = true
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val voiceRecorder = remember(context) { VoiceNoteRecorder(context) }

    var title by remember { mutableStateOf("") }
    var caption by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(initialMedia?.first ?: MemoryType.NOTE) }
    var mediaBase64 by remember { mutableStateOf(initialMedia?.second?.base64) }
    var thumbBase64 by remember { mutableStateOf(initialMedia?.second?.thumbnailBase64) }
    var mediaMime by remember { mutableStateOf(initialMedia?.second?.mimeType) }
    var mediaSizeBytes by remember { mutableStateOf(initialMedia?.second?.sizeBytes ?: 0) }
    var durationSec by remember { mutableStateOf(initialMedia?.second?.durationSec) }
    var isRecording by remember { mutableStateOf(false) }
    var recordingElapsed by remember { mutableLongStateOf(0L) }
    var selectedDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var isWritingAi by remember { mutableStateOf(false) }
    var selectedAiVibe by remember { mutableStateOf("Romantic") }

    fun triggerAutoAi(type: MemoryType, b64: String?, thumb: String?) {
        if (!autoAiCaptionMemories || isWritingAi || title.isNotBlank() || caption.isNotBlank()) return
        isWritingAi = true
        val bitmapForAi = if (type == MemoryType.PHOTO || type == MemoryType.VIDEO) {
            MediaUtils.decodeBase64Bitmap(thumb ?: b64)
        } else null
        onWriteCaptionWithAi(
            "",
            selectedAiVibe,
            type.name.lowercase(),
            bitmapForAi
        ) { result ->
            isWritingAi = false
            result.onSuccess { generated ->
                if (title.isBlank() && generated.title.isNotBlank()) title = generated.title
                if (caption.isBlank() && generated.caption.isNotBlank()) caption = generated.caption
            }
        }
    }

    LaunchedEffect(Unit) {
        if (initialMedia != null) {
            triggerAutoAi(initialMedia.first, initialMedia.second.base64, initialMedia.second.thumbnailBase64)
        }
    }

    DisposableEffect(Unit) {
        onDispose { voiceRecorder.cancel() }
    }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            recordingElapsed = 0L
            while (isActive && recordingElapsed < 180L) {
                delay(1000L)
                recordingElapsed++
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                onCompressImage(uri).onSuccess { media ->
                    mediaBase64 = media.base64
                    thumbBase64 = media.thumbnailBase64
                    mediaMime = media.mimeType
                    mediaSizeBytes = media.sizeBytes
                    durationSec = null
                    selectedType = MemoryType.PHOTO
                    triggerAutoAi(MemoryType.PHOTO, media.base64, media.thumbnailBase64)
                }.onFailure { onPickError(it.localizedMessage ?: "Failed to attach photo.") }
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                onReadVideo(uri).onSuccess { media ->
                    mediaBase64 = media.base64
                    thumbBase64 = media.thumbnailBase64
                    mediaMime = media.mimeType
                    mediaSizeBytes = media.sizeBytes
                    durationSec = media.durationSec
                    selectedType = MemoryType.VIDEO
                    triggerAutoAi(MemoryType.VIDEO, media.base64, media.thumbnailBase64)
                }.onFailure { onPickError(it.localizedMessage ?: "Failed to attach video.") }
            }
        }
    }

    val audioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceRecorder.start().onSuccess { isRecording = true }
                .onFailure { onPickError(it.localizedMessage ?: "Mic error.") }
        } else {
            onPickError("Microphone permission is needed for voice memories.")
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a memory") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Attached media preview summary badge
                if (mediaBase64 != null) {
                    val previewBmp = remember(thumbBase64, mediaBase64, selectedType) {
                        if (selectedType == MemoryType.PHOTO || selectedType == MemoryType.VIDEO) {
                            MediaUtils.decodeBase64Bitmap(thumbBase64 ?: mediaBase64)
                        } else null
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (previewBmp != null) {
                                Image(
                                    bitmap = previewBmp.asImageBitmap(),
                                    contentDescription = "Selected media preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp))
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                val kindLabel = when (selectedType) {
                                    MemoryType.PHOTO -> "HD Photo"
                                    MemoryType.VIDEO -> "Video • ${MediaUtils.formatDuration(durationSec ?: 0L)}"
                                    MemoryType.VOICE -> "Voice • ${MediaUtils.formatDuration(durationSec ?: 0L)}"
                                    else -> "Note"
                                }
                                Text(
                                    text = kindLabel,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = MediaUtils.formatSize(mediaSizeBytes) +
                                        if ((mediaBase64?.length ?: 0) > 520_000) " • Cloud chunked" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = {
                                mediaBase64 = null
                                thumbBase64 = null
                                mediaMime = null
                                mediaSizeBytes = 0
                                durationSec = null
                                selectedType = MemoryType.NOTE
                            }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove attachment")
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(100) },
                    label = { Text("Title (auto-filled if blank)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("memory_title_input")
                )
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it.take(1000) },
                    label = { Text("Story or note (optional)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("memory_caption_input")
                )

                // AI Memory Caption Writer
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("Romantic", "Funny", "Sweet", "Short").forEach { vibe ->
                                FilterChip(
                                    selected = selectedAiVibe == vibe,
                                    onClick = { selectedAiVibe = vibe },
                                    label = { Text(vibe) }
                                )
                            }
                        }
                        FilledTonalButton(
                            onClick = {
                                isWritingAi = true
                                val bitmapForAi = if (selectedType == MemoryType.PHOTO || selectedType == MemoryType.VIDEO) {
                                    MediaUtils.decodeBase64Bitmap(thumbBase64 ?: mediaBase64)
                                } else null
                                onWriteCaptionWithAi(
                                    title.ifBlank { caption.take(80) },
                                    selectedAiVibe,
                                    selectedType.name.lowercase(),
                                    bitmapForAi
                                ) { result ->
                                    isWritingAi = false
                                    result.onSuccess { generated ->
                                        if (generated.title.isNotBlank()) title = generated.title
                                        if (generated.caption.isNotBlank()) caption = generated.caption
                                    }.onFailure { err ->
                                        onPickError(err.localizedMessage ?: "AI caption failed.")
                                    }
                                }
                            },
                            enabled = !isWritingAi,
                            modifier = Modifier.fillMaxWidth().testTag("ai_write_caption_button")
                        ) {
                            if (isWritingAi) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Writing with AI…")
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Write title & caption with AI")
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Date: ${MediaUtils.formatDate(selectedDateMillis)}")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (selectedType == MemoryType.PHOTO && mediaBase64 != null) "Photo ✓" else "Photo", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            videoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f).testTag("pick_video_memory_button")
                    ) {
                        Icon(Icons.Rounded.VideoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (selectedType == MemoryType.VIDEO && mediaBase64 != null) "Video ✓" else "Video", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            if (isRecording) {
                                isRecording = false
                                voiceRecorder.stopAndEncode().onSuccess { (media, dur) ->
                                    mediaBase64 = media.base64
                                    thumbBase64 = null
                                    mediaMime = media.mimeType
                                    mediaSizeBytes = media.sizeBytes
                                    durationSec = dur
                                    selectedType = MemoryType.VOICE
                                    triggerAutoAi(MemoryType.VOICE, media.base64, null)
                                }.onFailure { onPickError(it.localizedMessage ?: "Recording failed.") }
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    voiceRecorder.start().onSuccess { isRecording = true }
                                } else {
                                    audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            when {
                                isRecording -> MediaUtils.formatDuration(recordingElapsed)
                                selectedType == MemoryType.VOICE && mediaBase64 != null -> "Voice ✓"
                                else -> "Voice"
                            },
                            maxLines = 1
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val autoTitle = when (selectedType) {
                        MemoryType.PHOTO -> "Captured photo"
                        MemoryType.VIDEO -> "Video moment"
                        MemoryType.VOICE -> "Voice memory"
                        else -> "Sweet moment"
                    }
                    val finalTitle = title.trim().ifBlank {
                        "$autoTitle • ${MediaUtils.formatDate(selectedDateMillis)}"
                    }
                    onSave(
                        finalTitle,
                        caption.trim(),
                        selectedType,
                        selectedDateMillis,
                        mediaBase64,
                        thumbBase64,
                        mediaMime,
                        durationSec
                    )
                },
                modifier = Modifier.testTag("save_memory_button")
            ) { Text("Save memory") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = selectedDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { selectedDateMillis = it }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = state)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddSpecialDateDialog(
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        note: String,
        type: DateType,
        targetDateMillis: Long,
        recurringYearly: Boolean
    ) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(DateType.NEXT_MEETING) }
    var recurring by remember { mutableStateOf(false) }
    var targetMillis by remember { mutableLongStateOf(System.currentTimeMillis() + 7L * 24L * 60L * 60L * 1000L) }
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add countdown") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(80) },
                    label = { Text("Title (e.g. Our Anniversary)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("date_title_input")
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(300) },
                    label = { Text("Note (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(DateType.entries) { dt ->
                        FilterChip(
                            selected = selectedType == dt,
                            onClick = {
                                selectedType = dt
                                if (dt == DateType.ANNIVERSARY) recurring = true
                            },
                            label = { Text(dt.label) }
                        )
                    }
                }
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Target date: ${MediaUtils.formatDate(targetMillis)}")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = recurring, onCheckedChange = { recurring = it })
                    Text("Repeats every year", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        onSave(title.trim(), note.trim(), selectedType, targetMillis, recurring)
                    }
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("save_date_button")
            ) { Text("Add") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = targetMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { targetMillis = it }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = state)
        }
    }
}
