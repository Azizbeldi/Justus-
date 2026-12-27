package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.data.LocalPrefs
import com.example.data.SharedDoodle
import com.example.ui.components.RomanticGlowBackground
import com.example.widget.JustUsDoodleWidgetProvider
import java.io.ByteArrayOutputStream

private data class DrawStroke(
    val points: List<Offset>,
    val color: Color,
    val strokeWidth: Float
)

private val BrushColors = listOf(
    Color(0xFFFF5C8A),
    Color(0xFFFFFFFF),
    Color(0xFFFFD166),
    Color(0xFF72EFDD),
    Color(0xFFC77DFF),
    Color(0xFFFF8FAB),
    Color(0xFF06D6A0),
    Color(0xFF1F1629)
)

private val CanvasBackgrounds = listOf(
    "#231521" to "Velvet",
    "#FFF0F5" to "Blush",
    "#101828" to "Midnight",
    "#F3FAF5" to "Matcha",
    "#FFF6EC" to "Sunset",
    "#1A1423" to "Plum"
)

private val BrushSizes = listOf(
    "Fine" to 6f,
    "Medium" to 12f,
    "Bold" to 22f,
    "Marker" to 34f
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DoodleCanvasScreen(
    latestDoodle: SharedDoodle?,
    partnerDisplayName: String,
    localPrefs: LocalPrefs,
    onSendDoodle: (imageBase64: String, noteText: String, bgHex: String) -> Unit,
    onSaveDoodleToMemory: (imageBase64: String, noteText: String) -> Unit,
    onShowToast: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    val context = LocalContext.current

    val strokes = remember { mutableStateListOf<DrawStroke>() }
    var activePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var selectedColor by remember { mutableStateOf(BrushColors[0]) }
    var selectedWidth by remember { mutableFloatStateOf(BrushSizes[1].second) }
    var bgIndex by remember { mutableIntStateOf(0) }
    var noteText by remember { mutableStateOf("") }
    var canvasSize by remember { mutableStateOf(IntSize(720, 480)) }

    val (bgHex, _) = CanvasBackgrounds[bgIndex]
    val bgArgb = remember(bgHex) {
        runCatching { android.graphics.Color.parseColor(bgHex) }.getOrDefault(android.graphics.Color.parseColor("#231521"))
    }
    val bgColor = remember(bgArgb) { Color(bgArgb) }

    fun renderCanvasToBase64(): String {
        val outW = 720
        val outH = 480
        val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        canvas.drawColor(bgArgb)

        val sx = if (canvasSize.width > 0) outW.toFloat() / canvasSize.width else 1f
        val sy = if (canvasSize.height > 0) outH.toFloat() / canvasSize.height else 1f

        val allStrokes = if (activePoints.isNotEmpty()) {
            strokes + DrawStroke(activePoints, selectedColor, selectedWidth)
        } else {
            strokes.toList()
        }

        val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.STROKE
            strokeCap = AndroidPaint.Cap.ROUND
            strokeJoin = AndroidPaint.Join.ROUND
        }
        allStrokes.forEach { stroke ->
            if (stroke.points.isEmpty()) return@forEach
            paint.color = stroke.color.toArgb()
            paint.strokeWidth = stroke.strokeWidth * ((sx + sy) / 2f)
            if (stroke.points.size == 1) {
                val p = stroke.points[0]
                canvas.drawPoint(p.x * sx, p.y * sy, paint)
            } else {
                val path = AndroidPath()
                path.moveTo(stroke.points[0].x * sx, stroke.points[0].y * sy)
                for (i in 1 until stroke.points.size) {
                    val p = stroke.points[i]
                    path.lineTo(p.x * sx, p.y * sy)
                }
                canvas.drawPath(path, paint)
            }
        }

        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 90, out)
        val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        bmp.recycle()
        return encoded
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
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("doodle_back_button")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        Column {
                            Text(
                                "Live Screen Doodle",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                "Draw & write on each other's widget",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (JustUsDoodleWidgetProvider.canPinWidget(context)) {
                        OutlinedButton(
                            onClick = {
                                val ok = JustUsDoodleWidgetProvider.requestPinWidget(context)
                                onShowToast(
                                    if (ok) "Add the JustUs widget to your home or lock screen!"
                                    else "Long-press your home or lock screen to add JustUs Live Note."
                                )
                            },
                            modifier = Modifier.testTag("pin_widget_button")
                        ) {
                            Icon(Icons.Rounded.Widgets, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Widget")
                        }
                    }
                }

                // Latest received doodle preview
                if (latestDoodle != null) {
                    val decoded = remember(latestDoodle.imageBase64) {
                        val b64 = latestDoodle.imageBase64
                        if (!b64.isNullOrBlank()) {
                            runCatching {
                                val bytes = Base64.decode(b64, Base64.DEFAULT)
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                            }.getOrNull()
                        } else null
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (decoded != null) {
                                Image(
                                    bitmap = decoded,
                                    contentDescription = "Latest shared drawing",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(width = 88.dp, height = 58.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Currently on widget · ${latestDoodle.authorName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = latestDoodle.noteText?.takeIf { it.isNotBlank() } ?: "Shared drawing",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }

                // Interactive Drawing Canvas (3:2 widget ratio!)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(3f / 2f)
                        .clip(RoundedCornerShape(26.dp))
                        .background(bgColor)
                        .border(2.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(26.dp))
                        .onSizeChanged { canvasSize = it }
                        .pointerInput(selectedColor, selectedWidth) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    activePoints = listOf(offset)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    activePoints = activePoints + change.position
                                },
                                onDragEnd = {
                                    if (activePoints.isNotEmpty()) {
                                        strokes.add(DrawStroke(activePoints, selectedColor, selectedWidth))
                                        activePoints = emptyList()
                                    }
                                },
                                onDragCancel = {
                                    activePoints = emptyList()
                                }
                            )
                        }
                        .testTag("doodle_canvas")
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        fun drawOne(stroke: DrawStroke) {
                            if (stroke.points.isEmpty()) return
                            if (stroke.points.size == 1) {
                                drawCircle(
                                    color = stroke.color,
                                    radius = stroke.strokeWidth / 2f,
                                    center = stroke.points[0]
                                )
                            } else {
                                val path = Path().apply {
                                    moveTo(stroke.points[0].x, stroke.points[0].y)
                                    for (i in 1 until stroke.points.size) {
                                        lineTo(stroke.points[i].x, stroke.points[i].y)
                                    }
                                }
                                drawPath(
                                    path = path,
                                    color = stroke.color,
                                    style = Stroke(
                                        width = stroke.strokeWidth,
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }
                        }
                        strokes.forEach { drawOne(it) }
                        if (activePoints.isNotEmpty()) {
                            drawOne(DrawStroke(activePoints, selectedColor, selectedWidth))
                        }
                    }

                    if (noteText.isNotBlank()) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(12.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = Color.Black.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = noteText,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Undo / Clear Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex)
                        },
                        enabled = strokes.isNotEmpty(),
                        modifier = Modifier.weight(1f).testTag("doodle_undo_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Undo")
                    }
                    OutlinedButton(
                        onClick = { strokes.clear() },
                        enabled = strokes.isNotEmpty(),
                        modifier = Modifier.weight(1f).testTag("doodle_clear_button")
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear")
                    }
                }

                // Color Swatches
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Brush color", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        BrushColors.forEach { color ->
                            val selected = selectedColor == color
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = CircleShape
                                    )
                                    .clickable { selectedColor = color }
                            )
                        }
                    }
                }

                // Brush Size & Canvas Background
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BrushSizes.forEach { (label, widthPx) ->
                        FilterChip(
                            selected = selectedWidth == widthPx,
                            onClick = { selectedWidth = widthPx },
                            label = { Text(label) }
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    CanvasBackgrounds.forEachIndexed { idx, (_, name) ->
                        FilterChip(
                            selected = bgIndex == idx,
                            onClick = { bgIndex = idx },
                            label = { Text(name) }
                        )
                    }
                }

                // Optional Note Caption
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it.take(120) },
                    label = { Text("Add a note for $partnerDisplayName's screen") },
                    placeholder = { Text("e.g. Good luck today! Love you ♥") },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth().testTag("doodle_note_input")
                )

                // Send & Save Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (strokes.isEmpty() && noteText.isBlank()) {
                                onShowToast("Draw something or write a note first!")
                                return@OutlinedButton
                            }
                            onSaveDoodleToMemory(renderCanvasToBase64(), noteText.trim())
                        },
                        modifier = Modifier.testTag("doodle_save_memory_button")
                    ) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save")
                    }
                    Button(
                        onClick = {
                            if (strokes.isEmpty() && noteText.isBlank()) {
                                onShowToast("Draw something or write a note first!")
                                return@Button
                            }
                            val b64 = renderCanvasToBase64()
                            onSendDoodle(b64, noteText.trim(), bgHex)
                        },
                        modifier = Modifier.weight(1f).testTag("doodle_send_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Send to widget")
                    }
                }

                Text(
                    text = "Tip: Long-press your home screen (or lock screen on Android 15+ / Samsung / tablets) and add \"JustUs Live Note\" to see drawings live!",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(18.dp))
            }
        }
    }
}
