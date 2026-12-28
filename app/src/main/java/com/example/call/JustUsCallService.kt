package com.example.call

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CompletableDeferred

class JustUsCallService : Service() {

    companion object {
        private const val CHANNEL_ID = "justus_calls"
        private const val NOTIFICATION_ID = 4301

        const val ACTION_START_CALL = "com.example.call.ACTION_START_CALL"
        const val ACTION_START_PROJECTION = "com.example.call.ACTION_START_PROJECTION"
        const val ACTION_STOP_PROJECTION = "com.example.call.ACTION_STOP_PROJECTION"
        const val ACTION_HANG_UP = "com.example.call.ACTION_HANG_UP"
        const val ACTION_STOP_SERVICE = "com.example.call.ACTION_STOP_SERVICE"

        const val EXTRA_PARTNER_NAME = "extra_partner_name"
        const val EXTRA_IS_VIDEO = "extra_is_video"

        @Volatile
        var projectionReadyDeferred: CompletableDeferred<Boolean>? = null

        @Volatile
        var onHangUpRequested: (() -> Unit)? = null

        fun startCallForeground(context: Context, partnerName: String, isVideo: Boolean) {
            val intent = Intent(context, JustUsCallService::class.java).apply {
                action = ACTION_START_CALL
                putExtra(EXTRA_PARTNER_NAME, partnerName)
                putExtra(EXTRA_IS_VIDEO, isVideo)
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun prepareProjectionForeground(context: Context, partnerName: String, isVideo: Boolean): CompletableDeferred<Boolean> {
            val deferred = CompletableDeferred<Boolean>()
            projectionReadyDeferred = deferred
            val intent = Intent(context, JustUsCallService::class.java).apply {
                action = ACTION_START_PROJECTION
                putExtra(EXTRA_PARTNER_NAME, partnerName)
                putExtra(EXTRA_IS_VIDEO, isVideo)
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
                .onFailure { deferred.complete(false) }
            return deferred
        }

        fun downgradeFromProjection(context: Context, partnerName: String, isVideo: Boolean) {
            val intent = Intent(context, JustUsCallService::class.java).apply {
                action = ACTION_STOP_PROJECTION
                putExtra(EXTRA_PARTNER_NAME, partnerName)
                putExtra(EXTRA_IS_VIDEO, isVideo)
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stopCallService(context: Context) {
            runCatching { context.stopService(Intent(context, JustUsCallService::class.java)) }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_HANG_UP -> {
                onHangUpRequested?.invoke()
                stopForegroundAndSelf()
            }
            ACTION_STOP_SERVICE -> {
                stopForegroundAndSelf()
            }
            ACTION_START_PROJECTION -> {
                val name = intent.getStringExtra(EXTRA_PARTNER_NAME) ?: "Partner"
                val isVideo = intent.getBooleanExtra(EXTRA_IS_VIDEO, false)
                promoteForeground(name, isVideo = isVideo, includeProjection = true)
                projectionReadyDeferred?.complete(true)
            }
            ACTION_STOP_PROJECTION -> {
                val name = intent.getStringExtra(EXTRA_PARTNER_NAME) ?: "Partner"
                val isVideo = intent.getBooleanExtra(EXTRA_IS_VIDEO, false)
                promoteForeground(name, isVideo = isVideo, includeProjection = false)
            }
            else -> {
                val name = intent?.getStringExtra(EXTRA_PARTNER_NAME) ?: "Partner"
                val isVideo = intent?.getBooleanExtra(EXTRA_IS_VIDEO, false) ?: false
                promoteForeground(name, isVideo = isVideo, includeProjection = false)
            }
        }
        return START_NOT_STICKY
    }

    private fun promoteForeground(partnerName: String, isVideo: Boolean, includeProjection: Boolean) {
        ensureNotificationChannel()
        val notification = buildNotification(partnerName, isVideo, includeProjection)
        val typeMask = computeForegroundServiceType(isVideo, includeProjection)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && typeMask == 0) {
            projectionReadyDeferred?.complete(false)
            stopSelf()
            return
        }
        runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, typeMask)
        }.onFailure {
            projectionReadyDeferred?.complete(false)
            stopSelf()
        }
    }

    private fun computeForegroundServiceType(isVideo: Boolean, includeProjection: Boolean): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return 0
        var mask = 0
        val hasMic = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val hasCam = ContextCompat.checkSelfPermission(
            this, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (hasMic) mask = mask or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            if (isVideo && hasCam) mask = mask or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
        }
        if (includeProjection) {
            mask = mask or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        }
        return mask
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_calls),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Ongoing private audio, video, and screen sharing calls"
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(partnerName: String, isVideo: Boolean, includeProjection: Boolean): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val hangUpIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, JustUsCallService::class.java).apply { action = ACTION_HANG_UP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val subtitle = when {
            includeProjection -> "Sharing screen with $partnerName"
            isVideo -> "Video call • $partnerName"
            else -> "Voice call • $partnerName"
        }

        val callerPerson = androidx.core.app.Person.Builder()
            .setName(partnerName)
            .setImportant(true)
            .build()

        val callStyle = NotificationCompat.CallStyle.forOngoingCall(
            callerPerson,
            hangUpIntent
        ).setIsVideo(isVideo || includeProjection)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(partnerName)
            .setContentText(subtitle)
            .setStyle(callStyle)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setOngoing(true)
            .setUsesChronometer(true)
            .setWhen(System.currentTimeMillis())
            .setContentIntent(openAppIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
    }

    private fun stopForegroundAndSelf() {
        projectionReadyDeferred?.complete(false)
        projectionReadyDeferred = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        projectionReadyDeferred?.complete(false)
        projectionReadyDeferred = null
        super.onDestroy()
    }
}
