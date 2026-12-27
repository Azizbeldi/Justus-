package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class CompressedMedia(
    val base64: String,
    val mimeType: String,
    val fileName: String,
    val sizeBytes: Int
)

object MediaUtils {

    fun createCameraPhotoUri(context: Context): Pair<Uri, File> {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "justus_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return uri to file
    }

    fun compressImageToBase64(
        context: Context,
        uri: Uri,
        maxEdgePx: Int = 720,
        maxBase64Chars: Int = 220_000
    ): Result<CompressedMedia> = runCatching {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Could not read selected image.")
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val rawW = bounds.outWidth.coerceAtLeast(1)
        val rawH = bounds.outHeight.coerceAtLeast(1)
        var sampleSize = 1
        while ((rawW / sampleSize) > maxEdgePx * 2 || (rawH / sampleSize) > maxEdgePx * 2) {
            sampleSize *= 2
        }
        val decoded = BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sampleSize }
        ) ?: error("Unsupported image format.")

        val scale = minOf(
            maxEdgePx.toFloat() / decoded.width.coerceAtLeast(1),
            maxEdgePx.toFloat() / decoded.height.coerceAtLeast(1),
            1f
        )
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).toInt().coerceAtLeast(1),
                (decoded.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else decoded

        var quality = 78
        var encoded = ""
        var rawLen = 0
        while (quality >= 25) {
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            val jpeg = out.toByteArray()
            rawLen = jpeg.size
            encoded = Base64.encodeToString(jpeg, Base64.NO_WRAP)
            if (encoded.length <= maxBase64Chars) break
            quality -= 12
        }
        if (scaled !== decoded) decoded.recycle()
        if (encoded.length > maxBase64Chars) {
            error("Image is too large after compression. Please pick a smaller photo.")
        }
        val name = queryFileName(context, uri) ?: "photo_${System.currentTimeMillis()}.jpg"
        CompressedMedia(encoded, "image/jpeg", name.take(120), rawLen)
    }

    fun compressBitmapToBase64(
        bitmap: Bitmap,
        fileName: String = "call_moment_${System.currentTimeMillis()}.jpg",
        maxEdgePx: Int = 720,
        maxBase64Chars: Int = 220_000
    ): Result<CompressedMedia> = runCatching {
        val scale = minOf(
            maxEdgePx.toFloat() / bitmap.width.coerceAtLeast(1),
            maxEdgePx.toFloat() / bitmap.height.coerceAtLeast(1),
            1f
        )
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else bitmap

        var quality = 80
        var encoded = ""
        var rawLen = 0
        while (quality >= 25) {
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            val jpeg = out.toByteArray()
            rawLen = jpeg.size
            encoded = Base64.encodeToString(jpeg, Base64.NO_WRAP)
            if (encoded.length <= maxBase64Chars) break
            quality -= 12
        }
        if (scaled !== bitmap) scaled.recycle()
        if (encoded.length > maxBase64Chars) {
            error("Snapshot exceeded compression budget.")
        }
        CompressedMedia(encoded, "image/jpeg", fileName.take(120), rawLen)
    }

    fun readFileToBase64(
        context: Context,
        uri: Uri,
        maxRawBytes: Int = 420_000
    ): Result<CompressedMedia> = runCatching {
        val name = (queryFileName(context, uri) ?: "attachment").take(120)
        val mime = (context.contentResolver.getType(uri) ?: "application/octet-stream").take(80)
        val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
            val buf = ByteArrayOutputStream()
            val chunk = ByteArray(8192)
            var total = 0
            while (true) {
                val read = stream.read(chunk)
                if (read == -1) break
                total += read
                if (total > maxRawBytes) {
                    error("File is larger than 400 KB. For privacy sync without external storage, please choose a smaller file.")
                }
                buf.write(chunk, 0, read)
            }
            buf.toByteArray()
        } ?: error("Could not read selected file.")
        CompressedMedia(Base64.encodeToString(bytes, Base64.NO_WRAP), mime, name, bytes.size)
    }

    fun decodeBase64Bitmap(base64: String?): Bitmap? {
        if (base64.isNullOrBlank()) return null
        return runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }

    fun openAttachment(context: Context, fileName: String, mimeType: String, base64: String): Result<Unit> =
        runCatching {
            val dir = File(context.filesDir, "media").apply { mkdirs() }
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "attachment" }
            val file = File(dir, safeName)
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            FileOutputStream(file).use { it.write(bytes) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Open attachment"))
        }

    private fun queryFileName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }.getOrNull()

    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }

    fun formatDistance(km: Double): String = when {
        km < 1.0 -> "${(km * 1000).toInt()} m away"
        km < 10.0 -> String.format(Locale.US, "%.1f km away", km)
        else -> "${km.toInt()} km away"
    }

    fun formatTime(millis: Long): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))

    fun formatDate(millis: Long): String =
        SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(millis))

    fun formatRelativeAge(millis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val diffSec = ((nowMillis - millis) / 1000L).coerceAtLeast(0L)
        return when {
            diffSec < 60 -> "Just now"
            diffSec < 3600 -> "${diffSec / 60}m ago"
            diffSec < 86400 -> "${diffSec / 3600}h ago"
            else -> "${diffSec / 86400}d ago"
        }
    }

    fun daysUntil(targetMillis: Long, recurringYearly: Boolean): Long {
        val now = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val target = Calendar.getInstance().apply {
            timeInMillis = targetMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (recurringYearly) {
            target.set(Calendar.YEAR, now.get(Calendar.YEAR))
            if (target.before(now)) {
                target.add(Calendar.YEAR, 1)
            }
        }
        val diffMillis = target.timeInMillis - now.timeInMillis
        return diffMillis / (24L * 60L * 60L * 1000L)
    }

    fun formatDuration(seconds: Long): String {
        val s = seconds.coerceAtLeast(0L)
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60)
    }
}

class VoiceNoteRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startMillis: Long = 0L

    fun start(): Result<Unit> = runCatching {
        stopSilently()
        val dir = File(context.cacheDir, "voice").apply { mkdirs() }
        val file = File(dir, "vn_${System.currentTimeMillis()}.m4a")
        outputFile = file
        val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        rec.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(24_000)
            setAudioSamplingRate(16_000)
            setMaxDuration(60_000)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
        recorder = rec
        startMillis = System.currentTimeMillis()
    }

    fun stopAndEncode(): Result<Pair<CompressedMedia, Long>> = runCatching {
        val file = outputFile ?: error("No active recording.")
        val rec = recorder ?: error("No active recorder.")
        val durationSec = ((System.currentTimeMillis() - startMillis) / 1000L).coerceIn(1L, 60L)
        try {
            rec.stop()
        } finally {
            rec.release()
            recorder = null
        }
        val bytes = file.readBytes()
        file.delete()
        outputFile = null
        val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
        if (encoded.length > 600_000) {
            error("Voice note exceeded size limit. Please keep notes under 60 seconds.")
        }
        CompressedMedia(encoded, "audio/mp4", "voice_${durationSec}s.m4a", bytes.size) to durationSec
    }

    fun cancel() {
        stopSilently()
    }

    private fun stopSilently() {
        try {
            recorder?.stop()
        } catch (_: Exception) {
        }
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        outputFile?.delete()
        outputFile = null
    }
}

class VoiceNotePlayer(private val context: Context) {
    private var player: MediaPlayer? = null
    private var activeId: String? = null
    private var tempFile: File? = null

    fun currentPlayingId(): String? = activeId

    fun playOrStop(
        id: String,
        base64: String,
        onStateChanged: (playingId: String?) -> Unit,
        onError: (String) -> Unit
    ) {
        if (activeId == id && player?.isPlaying == true) {
            stop()
            onStateChanged(null)
            return
        }
        stop()
        runCatching {
            val dir = File(context.cacheDir, "voice").apply { mkdirs() }
            val file = File(dir, "play_${id.hashCode()}.m4a")
            FileOutputStream(file).use { it.write(Base64.decode(base64, Base64.DEFAULT)) }
            tempFile = file
            activeId = id
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stop()
                    onStateChanged(null)
                }
                setOnErrorListener { _, _, _ ->
                    stop()
                    onStateChanged(null)
                    onError("Could not play voice note.")
                    true
                }
                prepare()
                start()
            }
            player = mp
            onStateChanged(id)
        }.onFailure { err ->
            stop()
            onStateChanged(null)
            onError(err.localizedMessage ?: "Audio playback failed.")
        }
    }

    fun stop() {
        try {
            player?.stop()
        } catch (_: Exception) {
        }
        try {
            player?.release()
        } catch (_: Exception) {
        }
        player = null
        activeId = null
        tempFile?.delete()
        tempFile = null
    }
}
