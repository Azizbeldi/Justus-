package com.example.audio

import android.content.ContentResolver
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.data.NotifSoundStyle
import com.example.data.RingtoneStyle
import com.example.data.VibrationPattern

/**
 * Manages JustUs custom synthesized ringtones and notification chimes,
 * including live preview playback, looping incoming-call playback, and URI
 * resolution for Android notification channels.
 */
object JustUsSoundManager {

    private var activePlayer: MediaPlayer? = null
    private var activeRingtone: Ringtone? = null
    private var ringbackJob: android.media.ToneGenerator? = null
    private var ringbackLoopRunning = false
    private var ringbackThread: Thread? = null

    fun ringtoneRawResId(context: Context, style: RingtoneStyle): Int? {
        val raw = style.rawName ?: return null
        val id = context.resources.getIdentifier(raw, "raw", context.packageName)
        return id.takeIf { it != 0 }
    }

    fun notifRawResId(context: Context, style: NotifSoundStyle): Int? {
        val raw = style.rawName ?: return null
        val id = context.resources.getIdentifier(raw, "raw", context.packageName)
        return id.takeIf { it != 0 }
    }

    fun ringtoneUri(context: Context, style: RingtoneStyle): Uri {
        val resId = ringtoneRawResId(context, style)
        return if (resId != null) {
            Uri.parse("${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/$resId")
        } else {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        }
    }

    fun notifSoundUri(context: Context, style: NotifSoundStyle): Uri {
        val resId = notifRawResId(context, style)
        return if (resId != null) {
            Uri.parse("${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/$resId")
        } else {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        }
    }

    fun startIncomingRingtone(context: Context, style: RingtoneStyle, vibrate: Boolean) {
        stopPlayback()
        val appCtx = context.applicationContext
        val resId = ringtoneRawResId(appCtx, style)
        if (resId != null) {
            runCatching {
                val uri = Uri.parse("${ContentResolver.SCHEME_ANDROID_RESOURCE}://${appCtx.packageName}/$resId")
                MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    setDataSource(appCtx, uri)
                    isLooping = true
                    prepare()
                    start()
                    activePlayer = this
                }
            }.onFailure {
                fallbackSystemRingtone(appCtx)
            }
        } else {
            fallbackSystemRingtone(appCtx)
        }
        if (vibrate) {
            startRingVibration(appCtx, VibrationPattern.HEARTBEAT)
        }
    }

    fun startIncomingRingtone(
        context: Context,
        style: RingtoneStyle,
        vibrate: Boolean,
        vibrationPattern: VibrationPattern
    ) {
        stopPlayback()
        val appCtx = context.applicationContext
        val resId = ringtoneRawResId(appCtx, style)
        if (resId != null) {
            runCatching {
                val uri = Uri.parse("${ContentResolver.SCHEME_ANDROID_RESOURCE}://${appCtx.packageName}/$resId")
                MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    setDataSource(appCtx, uri)
                    isLooping = true
                    prepare()
                    start()
                    activePlayer = this
                }
            }.onFailure {
                fallbackSystemRingtone(appCtx)
            }
        } else {
            fallbackSystemRingtone(appCtx)
        }
        if (vibrate && vibrationPattern != VibrationPattern.OFF) {
            startRingVibration(appCtx, vibrationPattern)
        }
    }

    fun previewRingtone(context: Context, style: RingtoneStyle) {
        stopPlayback()
        val appCtx = context.applicationContext
        val resId = ringtoneRawResId(appCtx, style)
        if (resId != null) {
            runCatching {
                val uri = Uri.parse("${ContentResolver.SCHEME_ANDROID_RESOURCE}://${appCtx.packageName}/$resId")
                MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    setDataSource(appCtx, uri)
                    isLooping = false
                    setOnCompletionListener { mp ->
                        runCatching { mp.release() }
                        if (activePlayer === mp) activePlayer = null
                    }
                    prepare()
                    start()
                    activePlayer = this
                }
            }
        } else {
            fallbackSystemRingtone(appCtx)
        }
    }

    fun previewNotificationSound(context: Context, style: NotifSoundStyle) {
        stopPlayback()
        val appCtx = context.applicationContext
        val resId = notifRawResId(appCtx, style)
        if (resId != null) {
            runCatching {
                val uri = Uri.parse("${ContentResolver.SCHEME_ANDROID_RESOURCE}://${appCtx.packageName}/$resId")
                MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(appCtx, uri)
                    isLooping = false
                    setOnCompletionListener { mp ->
                        runCatching { mp.release() }
                        if (activePlayer === mp) activePlayer = null
                    }
                    prepare()
                    start()
                    activePlayer = this
                }
            }
        } else {
            runCatching {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                RingtoneManager.getRingtone(appCtx, uri)?.also {
                    activeRingtone = it
                    it.play()
                }
            }
        }
    }

    fun startRingtone(context: Context, style: RingtoneStyle, vibrate: Boolean) {
        startIncomingRingtone(context, style, vibrate)
    }

    fun stopRingtone(context: Context? = null) {
        stopPlayback(context)
    }

    /** Soft outgoing dial ringback tone (like WhatsApp/FaceTime) while waiting for partner to answer. */
    fun startOutgoingRingback() {
        stopOutgoingRingback()
        ringbackLoopRunning = true
        ringbackThread = Thread {
            runCatching {
                val tone = android.media.ToneGenerator(android.media.AudioManager.STREAM_VOICE_CALL, 38)
                ringbackJob = tone
                while (ringbackLoopRunning) {
                    tone.startTone(android.media.ToneGenerator.TONE_SUP_RINGTONE, 1400)
                    Thread.sleep(3600)
                }
                tone.stopTone()
                tone.release()
            }
            ringbackJob = null
        }.apply {
            isDaemon = true
            start()
        }
    }

    fun stopOutgoingRingback() {
        ringbackLoopRunning = false
        runCatching { ringbackThread?.interrupt() }
        ringbackThread = null
        runCatching {
            ringbackJob?.stopTone()
            ringbackJob?.release()
        }
        ringbackJob = null
    }

    fun stopPlayback(context: Context? = null) {
        stopOutgoingRingback()
        runCatching {
            activePlayer?.stop()
            activePlayer?.release()
        }
        activePlayer = null
        runCatching { activeRingtone?.stop() }
        activeRingtone = null
        if (context != null) {
            stopVibration(context)
        }
    }

    private fun fallbackSystemRingtone(context: Context) {
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            RingtoneManager.getRingtone(context, uri)?.also {
                activeRingtone = it
                it.play()
            }
        }
    }

    fun startRingVibration(context: Context, patternStyle: VibrationPattern = VibrationPattern.HEARTBEAT) {
        if (patternStyle == VibrationPattern.OFF || patternStyle.callPattern.isEmpty()) return
        runCatching {
            val vibrator = getVibrator(context) ?: return
            val pattern = patternStyle.callPattern
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, 0)
            }
        }
    }

    fun stopVibration(context: Context) {
        runCatching { getVibrator(context)?.cancel() }
    }

    fun pulseShortVibration(context: Context, patternStyle: VibrationPattern = VibrationPattern.HEARTBEAT) {
        if (patternStyle == VibrationPattern.OFF || patternStyle.alertPattern.isEmpty()) return
        runCatching {
            val vibrator = getVibrator(context) ?: return
            val pattern = patternStyle.alertPattern
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, -1)
            }
        }
    }

    fun previewVibrationPattern(context: Context, patternStyle: VibrationPattern) {
        stopVibration(context)
        pulseShortVibration(context, patternStyle)
    }

    private fun getVibrator(context: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
}
