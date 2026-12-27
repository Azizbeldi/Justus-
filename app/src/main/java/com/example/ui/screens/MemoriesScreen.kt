package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.example.R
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoriesScreen(
    couple: CoupleSpace?,
    localPrefs: LocalPrefs,
    memories: List<MemoryItem>,
    dates: List<SpecialDate>,
    onAddMemory: (
        title: String,
        caption: String,
        type: MemoryType,
        dateMillis: Long,
        mediaBase64: String?,
        mediaMimeType: String?,
        durationSec: Long?,
        onSaved: () -> Unit
    ) -> Unit,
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
    var showAddDateDialog by remember { mutableStateOf(false) }
    var zoomMemoryPhotoBase64 by remember { mutableStateOf<String?>(null) }
    var pendingDeleteMemory by remember { mutableStateOf<MemoryItem?>(null) }
    var pendingDeleteDate by remember { mutableStateOf<SpecialDate?>(null) }

    val voicePlayer = remember(context) { VoiceNotePlayer(context) }
    var playingMemoryId by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose { voicePlayer.stop() }
    }

    val filteredMemories = remember(memories, filterTag) {
        when (filterTag) {
            "FAVORITES" -> memories.filter { it.favorite }
            "CALLS" -> memories.filter { it.parsedSource == MemorySource.CALL_MANUAL || it.parsedSource == MemorySource.CALL_AUTO }
            "CHAT" -> memories.filter { it.parsedSource == MemorySource.CHAT_MANUAL || it.parsedSource == MemorySource.CHAT_AUTO }
            "PHOTO" -> memories.filter { it.parsedType == MemoryType.PHOTO }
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
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val filters = listOf(
                            "ALL" to "All",
                            "FAVORITES" to "Favorites",
                            "CALLS" to "Calls",
                            "CHAT" to "Chat",
                            "PHOTO" to "Photos",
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
                                    onAction = { showAddMemoryDialog = true },
                                    actionTag = "empty_add_memory_button"
                                )
                            }
                        } else {
                            items(filteredMemories, key = { it.id }) { mem ->
                                MemoryCard(
                                    memory = mem,
                                    isPlaying = playingMemoryId == mem.id,
                                    onImageClick = { mem.mediaBase64?.let { zoomMemoryPhotoBase64 = it } },
                                    onTogglePlay = {
                                        val b64 = mem.mediaBase64 ?: return@MemoryCard
                                        voicePlayer.playOrStop(
                                            id = mem.id,
                                            base64 = b64,
                                            onStateChanged = { playingMemoryId = it },
                                            onError = onShowToast
                                        )
                                    },
                                    onToggleFavorite = { onToggleFavorite(mem) },
                                    onDelete = { pendingDeleteMemory = mem }
                                )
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
                        if (sectionIndex == 0) showAddMemoryDialog = true
                        else showAddDateDialog = true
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

    if (showAddMemoryDialog) {
        AddMemoryDialog(
            onDismiss = { showAddMemoryDialog = false },
            onSave = { title, caption, type, dateMillis, b64, mime, dur ->
                onAddMemory(title, caption, type, dateMillis, b64, mime, dur) {
                    showAddMemoryDialog = false
                }
            },
            onPickError = { onShowToast(it) },
            onCompressImage = { uri ->
                withContext(Dispatchers.IO) { MediaUtils.compressImageToBase64(context, uri) }
            }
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
    onImageClick: () -> Unit,
    onTogglePlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit
) {
    val bmp = remember(memory.mediaBase64, memory.memoryType) {
        if (memory.parsedType == MemoryType.PHOTO) MediaUtils.decodeBase64Bitmap(memory.mediaBase64) else null
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column {
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = memory.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clickable(onClick = onImageClick)
                )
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
                if (memory.parsedType == MemoryType.VOICE && !memory.mediaBase64.isNullOrBlank()) {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddMemoryDialog(
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        caption: String,
        type: MemoryType,
        dateMillis: Long,
        mediaBase64: String?,
        mediaMimeType: String?,
        durationSec: Long?
    ) -> Unit,
    onPickError: (String) -> Unit,
    onCompressImage: suspend (android.net.Uri) -> Result<com.example.data.CompressedMedia>
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val voiceRecorder = remember(context) { VoiceNoteRecorder(context) }

    var title by remember { mutableStateOf("") }
    var caption by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(MemoryType.NOTE) }
    var mediaBase64 by remember { mutableStateOf<String?>(null) }
    var mediaMime by remember { mutableStateOf<String?>(null) }
    var durationSec by remember { mutableStateOf<Long?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var selectedDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { voiceRecorder.cancel() }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                onCompressImage(uri).onSuccess { media ->
                    mediaBase64 = media.base64
                    mediaMime = media.mimeType
                    selectedType = MemoryType.PHOTO
                }.onFailure { onPickError(it.localizedMessage ?: "Failed to attach photo.") }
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
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(100) },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("memory_title_input")
                )
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it.take(1000) },
                    label = { Text("Story or note") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("memory_caption_input")
                )
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Date: ${MediaUtils.formatDate(selectedDateMillis)}")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (selectedType == MemoryType.PHOTO && mediaBase64 != null) "Photo ✓" else "Photo")
                    }
                    OutlinedButton(
                        onClick = {
                            if (isRecording) {
                                isRecording = false
                                voiceRecorder.stopAndEncode().onSuccess { (media, dur) ->
                                    mediaBase64 = media.base64
                                    mediaMime = media.mimeType
                                    durationSec = dur
                                    selectedType = MemoryType.VOICE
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
                                isRecording -> "Stop"
                                selectedType == MemoryType.VOICE && mediaBase64 != null -> "Voice ✓"
                                else -> "Voice"
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = title.trim()
                    if (clean.isEmpty()) {
                        onPickError("Please give this memory a title.")
                    } else {
                        onSave(clean, caption.trim(), selectedType, selectedDateMillis, mediaBase64, mediaMime, durationSec)
                    }
                },
                modifier = Modifier.testTag("save_memory_button")
            ) { Text("Save") }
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
