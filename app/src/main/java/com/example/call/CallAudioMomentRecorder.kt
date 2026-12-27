package com.example.call

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Base64
import com.example.data.CompressedMedia
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Encodes live WebRTC PCM audio callback frames directly into an AAC .m4a file
 * so we never fight WebRTC for hardware Microphone access during a call.
 */
class CallAudioMomentRecorder(private val context: Context) {

    private val isActive = AtomicBoolean(false)
    private var executor = Executors.newSingleThreadExecutor()

    private var codec: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private var trackIndex: Int = -1
    private var muxerStarted = false
    private var outputFile: File? = null

    private var configuredSampleRate = 0
    private var configuredChannels = 0
    private var presentationTimeUs = 0L
    private var startMillis = 0L

    fun start(): Result<Unit> = runCatching {
        cancel()
        if (executor.isShutdown) {
            executor = Executors.newSingleThreadExecutor()
        }
        val dir = File(context.cacheDir, "call_voice").apply { mkdirs() }
        val file = File(dir, "call_moment_${System.currentTimeMillis()}.m4a")
        outputFile = file
        presentationTimeUs = 0L
        configuredSampleRate = 0
        configuredChannels = 0
        trackIndex = -1
        muxerStarted = false
        startMillis = System.currentTimeMillis()
        isActive.set(true)
    }

    fun onPcmSamples(pcm16Le: ByteArray, sampleRate: Int, channelCount: Int) {
        if (!isActive.get() || pcm16Le.isEmpty()) return
        val copy = pcm16Le.copyOf()
        runCatching {
            executor.execute {
                if (!isActive.get()) return@execute
                encodeChunkOnWorker(copy, sampleRate, channelCount)
            }
        }
    }

    fun stopAndEncode(): Result<Pair<CompressedMedia, Long>> = runCatching {
        isActive.set(false)
        val future = executor.submit<Pair<CompressedMedia, Long>> {
            finalizeOnWorker()
        }
        future.get(4, TimeUnit.SECONDS)
    }.also {
        if (it.isFailure) cleanupResources()
    }

    fun cancel() {
        isActive.set(false)
        runCatching {
            if (!executor.isShutdown) {
                executor.submit { cleanupResources() }.get(1, TimeUnit.SECONDS)
            } else {
                cleanupResources()
            }
        }
    }

    private fun encodeChunkOnWorker(pcm16Le: ByteArray, sampleRate: Int, channelCount: Int) {
        if (presentationTimeUs >= 60_000_000L) return

        if (codec == null) {
            initEncoder(sampleRate.coerceAtLeast(8000), channelCount.coerceIn(1, 2))
        }
        val activeCodec = codec ?: return
        val bytesPerFrame = 2 * configuredChannels.coerceAtLeast(1)

        var offset = 0
        while (offset < pcm16Le.size) {
            val inputIdx = activeCodec.dequeueInputBuffer(5_000L)
            if (inputIdx < 0) {
                drainEncoder(endOfStream = false)
                break
            }
            val inputBuf = activeCodec.getInputBuffer(inputIdx) ?: break
            inputBuf.clear()
            val toWrite = minOf(inputBuf.remaining(), pcm16Le.size - offset)
            inputBuf.put(pcm16Le, offset, toWrite)

            val frameCount = (toWrite / bytesPerFrame).coerceAtLeast(1)
            activeCodec.queueInputBuffer(inputIdx, 0, toWrite, presentationTimeUs, 0)
            presentationTimeUs += (frameCount * 1_000_000L) / configuredSampleRate.coerceAtLeast(8000)
            offset += toWrite
            drainEncoder(endOfStream = false)
        }
    }

    private fun initEncoder(sampleRate: Int, channels: Int) {
        val file = outputFile ?: return
        configuredSampleRate = sampleRate
        configuredChannels = channels

        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 28_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
        }
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        encoder.start()
        codec = encoder
        muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    }

    private fun drainEncoder(endOfStream: Boolean) {
        val activeCodec = codec ?: return
        val activeMuxer = muxer ?: return
        val info = MediaCodec.BufferInfo()

        while (true) {
            val outIdx = activeCodec.dequeueOutputBuffer(info, if (endOfStream) 10_000L else 0L)
            when {
                outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                }
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!muxerStarted) {
                        trackIndex = activeMuxer.addTrack(activeCodec.outputFormat)
                        activeMuxer.start()
                        muxerStarted = true
                    }
                }
                outIdx >= 0 -> {
                    val encodedData: ByteBuffer? = activeCodec.getOutputBuffer(outIdx)
                    if (encodedData != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && muxerStarted) {
                        encodedData.position(info.offset)
                        encodedData.limit(info.offset + info.size)
                        activeMuxer.writeSampleData(trackIndex, encodedData, info)
                    }
                    activeCodec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
                }
            }
        }
    }

    private fun finalizeOnWorker(): Pair<CompressedMedia, Long> {
        val file = outputFile ?: error("No active recording.")
        val activeCodec = codec
        if (activeCodec == null || !muxerStarted) {
            cleanupResources()
            error("No call audio captured yet — make sure mic is unmuted.")
        }

        val inputIdx = activeCodec.dequeueInputBuffer(10_000L)
        if (inputIdx >= 0) {
            activeCodec.queueInputBuffer(inputIdx, 0, 0, presentationTimeUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        }
        drainEncoder(endOfStream = true)

        val durationSec = ((System.currentTimeMillis() - startMillis) / 1000L).coerceIn(1L, 60L)
        cleanupResourcesKeepFile(false)

        val bytes = file.readBytes()
        file.delete()
        outputFile = null
        if (bytes.isEmpty()) error("Recorded call clip was empty.")

        val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
        if (encoded.length > 600_000) {
            error("Voice clip exceeded size limit.")
        }
        return CompressedMedia(
            base64 = encoded,
            mimeType = "audio/mp4",
            fileName = "call_voice_${durationSec}s.m4a",
            sizeBytes = bytes.size
        ) to durationSec
    }

    private fun cleanupResources() {
        cleanupResourcesKeepFile(deleteFile = true)
    }

    private fun cleanupResourcesKeepFile(deleteFile: Boolean) {
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        codec = null
        if (muxerStarted) {
            runCatching { muxer?.stop() }
        }
        runCatching { muxer?.release() }
        muxer = null
        muxerStarted = false
        trackIndex = -1
        if (deleteFile) {
            outputFile?.delete()
            outputFile = null
        }
    }
}
