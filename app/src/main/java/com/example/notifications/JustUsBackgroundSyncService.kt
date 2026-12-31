package com.example.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.audio.JustUsSoundManager
import com.example.data.ActivityDetectionHelper
import com.example.data.ActivityMode
import com.example.data.CallSession
import com.example.data.CallStatus
import com.example.data.ChatMessage
import com.example.data.CoupleGameSession
import com.example.data.JustUsRepository
import com.example.data.LocalPrefs
import com.example.data.LoveTouch
import com.example.data.MessageType
import com.example.data.SharedDoodle
import com.example.data.ThemePreferences
import com.example.widget.JustUsDoodleWidgetProvider
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Lightweight, always-on background sync service that keeps real-time Firestore
 * listeners alive when JustUs is minimized, swiped away, or the screen is locked.
 * Delivers instant incoming calls (with ringtone + Accept/Decline), chat messages
 * (with Direct Reply), love touches, live widget doodles, and game turn alerts.
 */
class JustUsBackgroundSyncService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val registrations = mutableListOf<ListenerRegistration>()
    private var attachedCoupleId: String? = null
    private var latestPrefs = LocalPrefs()
    private var activitySyncJob: Job? = null
    private var lastBgActivityKey: String = ""
    private var lastBgActivitySentAt: Long = 0L
    private var lastBgMusicKey: String = ""
    private var lastBgMusicSentAt: Long = 0L

    private var primedMessages = false
    private var primedTouches = false
    private var primedDoodles = false
    private var primedGames = false
    private var primedCalls = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        serviceScope.launch {
            ThemePreferences(applicationContext).prefsFlow.collect { prefs ->
                latestPrefs = prefs
                JustUsNotificationManager.ensureChannels(applicationContext, prefs)
                if (!prefs.backgroundAlertsEnabled) {
                    stopSelf()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            detachListeners()
            JustUsSoundManager.stopRingtone()
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        val uid = Firebase.auth.currentUser?.uid
        if (uid == null) {
            detachListeners()
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        val requestedCoupleId = intent?.getStringExtra(EXTRA_COUPLE_ID)
            ?.takeIf { it.isNotBlank() }
            ?: NotificationDedupStore.activeCoupleId

        startForegroundSafely()

        if (!requestedCoupleId.isNullOrBlank()) {
            attachListeners(requestedCoupleId, uid)
        } else {
            serviceScope.launch {
                val prefs = runCatching { ThemePreferences(applicationContext).prefsFlow.first() }.getOrNull()
                if (prefs != null) latestPrefs = prefs
                val storedCoupleId = prefs?.lastCoupleId?.takeIf { it.isNotBlank() }
                if (!storedCoupleId.isNullOrBlank()) {
                    attachListeners(storedCoupleId, uid)
                } else {
                    // Wait for couple ID from MainActivity/ViewModel
                    stopSelf()
                }
            }
        }

        return START_STICKY
    }

    private fun startForegroundSafely() {
        ensureSyncChannel()
        val notification = buildStatusNotification()
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIF_ID_SYNC,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIF_ID_SYNC, notification)
            }
        }.onFailure {
            stopSelf()
        }
    }

    private fun ensureSyncChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_SYNC_STATUS,
            "Background Connection",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = "Keeps JustUs connected for instant calls & messages when closed"
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = NotificationCompat.VISIBILITY_SECRET
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildStatusNotification(): Notification {
        val partnerName = NotificationDedupStore.getPartnerName(applicationContext)
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            901,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_SYNC_STATUS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Connected with $partnerName")
            .setContentText("Listening for calls, messages & notes")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun attachListeners(coupleId: String, uid: String) {
        if (attachedCoupleId == coupleId && registrations.isNotEmpty()) return
        detachListeners()
        attachedCoupleId = coupleId
        NotificationDedupStore.activeCoupleId = coupleId
        primedMessages = false
        primedTouches = false
        primedDoodles = false
        primedGames = false
        primedCalls = false

        val db = runCatching {
            FirebaseFirestore.getInstance(getString(R.string.firestore_database_id))
        }.getOrNull() ?: return

        val coupleRef = db.collection("couples").document(coupleId)

        // 1. Incoming & Active Calls (bounded query — avoids reading entire call history)
        registrations += coupleRef.collection("calls")
            .whereArrayContains("memberUids", uid)
            .whereIn("status", listOf(CallStatus.RINGING.name, CallStatus.ACTIVE.name))
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(2)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                val calls = snap.toObjects(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                val incomingRinging = calls
                    .firstOrNull { it.parsedStatus == CallStatus.RINGING && it.callerUid != uid }

                if (incomingRinging != null) {
                    val ageMs = System.currentTimeMillis() - (incomingRinging.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                    val isFresh = ageMs in -60_000L..60_000L
                    val canNotify = (!NotificationDedupStore.isAppInForeground || !NotificationDedupStore.isCallOverlayVisible) &&
                        (isFresh || !primedCalls)
                    if (canNotify && NotificationDedupStore.markCallNotified(applicationContext, incomingRinging.id)) {
                        JustUsNotificationManager.showIncomingCallNotification(
                            context = applicationContext,
                            coupleId = coupleId,
                            callId = incomingRinging.id,
                            partnerName = incomingRinging.callerName.ifBlank { NotificationDedupStore.getPartnerName(applicationContext) },
                            callType = incomingRinging.parsedCallType,
                            prefs = latestPrefs
                        )
                        if (!NotificationDedupStore.isAppInForeground &&
                            latestPrefs.notificationsEnabled &&
                            latestPrefs.alertCallsEnabled &&
                            (!JustUsNotificationManager.isInQuietHours(latestPrefs) || latestPrefs.quietAllowCalls)
                        ) {
                            JustUsSoundManager.startIncomingRingtone(
                                applicationContext,
                                latestPrefs.ringtoneStyle,
                                latestPrefs.vibrationEnabled,
                                latestPrefs.vibrationPattern
                            )
                        }
                    }
                } else {
                    JustUsNotificationManager.cancelIncomingCallNotification(applicationContext)
                    if (!NotificationDedupStore.isAppInForeground) {
                        JustUsSoundManager.stopRingtone()
                    }
                }
                primedCalls = true
            }

        // 2. Chat Messages & Love Notes (only latest 1 doc needed for background alerts)
        registrations += coupleRef.collection("messages")
            .whereArrayContains("memberUids", uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(1)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                val latest = snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .firstOrNull()
                if (latest == null) {
                    primedMessages = true
                    return@addSnapshotListener
                }
                if (!primedMessages) {
                    NotificationDedupStore.markMessageSeen(applicationContext, latest.id)
                    primedMessages = true
                    return@addSnapshotListener
                }
                if (latest.senderUid != uid && NotificationDedupStore.markMessageSeen(applicationContext, latest.id)) {
                    val suppressForActiveChat = NotificationDedupStore.isAppInForeground && NotificationDedupStore.isChatTabVisible
                    if (!suppressForActiveChat) {
                        val preview = when (latest.parsedType) {
                            MessageType.IMAGE -> "📷 Sent a photo"
                            MessageType.VOICE -> "🎤 Voice note"
                            MessageType.FILE -> "📎 ${latest.fileName ?: "Sent a file"}"
                            else -> latest.body
                        }
                        JustUsNotificationManager.showMessageNotification(
                            context = applicationContext,
                            coupleId = coupleId,
                            partnerName = latest.senderName.ifBlank { NotificationDedupStore.getPartnerName(applicationContext) },
                            preview = preview,
                            isLoveNote = latest.parsedType == MessageType.LOVE_NOTE,
                            prefs = latestPrefs
                        )
                    }
                }
            }

        // 3. Love Touches (only latest 1 doc needed)
        registrations += coupleRef.collection("touches")
            .whereArrayContains("memberUids", uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(1)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                val latest = snap.toObjects(LoveTouch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .firstOrNull()
                if (latest == null) {
                    primedTouches = true
                    return@addSnapshotListener
                }
                if (!primedTouches) {
                    NotificationDedupStore.markTouchSeen(applicationContext, latest.id)
                    primedTouches = true
                    return@addSnapshotListener
                }
                if (latest.senderUid != uid && NotificationDedupStore.markTouchSeen(applicationContext, latest.id)) {
                    if (!NotificationDedupStore.isAppInForeground) {
                        JustUsNotificationManager.showTouchNotification(
                            context = applicationContext,
                            partnerName = latest.senderName.ifBlank { NotificationDedupStore.getPartnerName(applicationContext) },
                            emoji = latest.emoji,
                            label = latest.label,
                            prefs = latestPrefs
                        )
                    }
                }
            }

        // 4. Shared Lock-Screen / Home-Screen Doodles (single-document listener)
        registrations += coupleRef.collection("doodles").document("latest")
            .addSnapshotListener { doc, err ->
                if (err != null || doc == null) return@addSnapshotListener
                val latest = if (doc.exists()) {
                    doc.toObject(SharedDoodle::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else null
                if (latest == null) {
                    primedDoodles = true
                    return@addSnapshotListener
                }
                JustUsDoodleWidgetProvider.cacheAndRefresh(applicationContext, latest)
                val ts = latest.updatedAt?.toDate()?.time ?: 0L
                if (!primedDoodles) {
                    NotificationDedupStore.markDoodleTimestampSeen(applicationContext, ts)
                    primedDoodles = true
                    return@addSnapshotListener
                }
                if (latest.authorUid != uid && NotificationDedupStore.markDoodleTimestampSeen(applicationContext, ts)) {
                    if (!NotificationDedupStore.isAppInForeground) {
                        JustUsNotificationManager.showDoodleNotification(
                            context = applicationContext,
                            partnerName = latest.authorName.ifBlank { NotificationDedupStore.getPartnerName(applicationContext) },
                            noteText = latest.noteText,
                            prefs = latestPrefs
                        )
                    }
                }
            }

        // 5. Couple Games turn updates (bounded to the 3 mini-games)
        registrations += coupleRef.collection("games")
            .whereArrayContains("memberUids", uid)
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(3)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                val latest = snap.toObjects(CoupleGameSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .firstOrNull()
                if (latest == null) {
                    primedGames = true
                    return@addSnapshotListener
                }
                val ts = latest.updatedAt?.toDate()?.time ?: 0L
                if (!primedGames) {
                    NotificationDedupStore.markGameTimestampSeen(applicationContext, ts)
                    primedGames = true
                    return@addSnapshotListener
                }
                if (latest.lastMoveByUid != null &&
                    latest.lastMoveByUid != uid &&
                    NotificationDedupStore.markGameTimestampSeen(applicationContext, ts)
                ) {
                    if (!NotificationDedupStore.isAppInForeground) {
                        val label = when (latest.gameType) {
                            "TIC_TAC_TOE" -> "Your turn in Heart Tic-Tac-Toe!"
                            "WOULD_YOU_RATHER" -> "Made a pick in Would You Rather!"
                            else -> "Answered the Couple Quiz!"
                        }
                        JustUsNotificationManager.showGameNotification(
                            context = applicationContext,
                            partnerName = NotificationDedupStore.getPartnerName(applicationContext),
                            message = label,
                            prefs = latestPrefs
                        )
                    }
                }
            }

        // 6. Background Live App & Music Auto-Detection (updates partner even when JustUs is closed!)
        startBackgroundActivitySync(coupleId, db)
    }

    private fun startBackgroundActivitySync(coupleId: String, db: FirebaseFirestore) {
        activitySyncJob?.cancel()
        val repo = JustUsRepository(db)
        activitySyncJob = serviceScope.launch {
            while (isActive) {
                val prefs = latestPrefs
                val now = System.currentTimeMillis()
                try {
                    if (prefs.shareMusicEnabled && ActivityDetectionHelper.hasMediaSessionAccess(applicationContext)) {
                        val track = ActivityDetectionHelper.getNowPlayingTrack(
                            applicationContext, prefs.excludedPackages, prefs.shareAppName
                        )
                        val title = track?.title.orEmpty()
                        val artist = track?.artist.orEmpty()
                        val appName = track?.appName.orEmpty()
                        val pkgName = track?.packageName.orEmpty()
                        val musicKey = "$title|$artist|$appName|$pkgName"
                        val shouldRefreshHeartbeat = musicKey.isNotEmpty() && title.isNotEmpty() && (now - lastBgMusicSentAt) > 10 * 60 * 1000L
                        if (musicKey != lastBgMusicKey || shouldRefreshHeartbeat) {
                            lastBgMusicKey = musicKey
                            lastBgMusicSentAt = now
                            repo.updateNowPlaying(
                                coupleId = coupleId,
                                title = title,
                                artist = artist,
                                appName = appName,
                                packageName = pkgName,
                                positionMs = track?.positionMs ?: 0L,
                                durationMs = track?.durationMs ?: 0L
                            )
                        }
                    }
                    if (prefs.autoActivityEnabled && ActivityDetectionHelper.hasUsageAccess(applicationContext)) {
                        val detected = ActivityDetectionHelper.getForegroundActivity(
                            applicationContext, prefs.excludedPackages, prefs.shareAppName
                        )
                        if (detected != null) {
                            val actKey = "${detected.label}|${detected.appName}"
                            val shouldRefreshHeartbeat = (now - lastBgActivitySentAt) > 10 * 60 * 1000L
                            if (actKey != lastBgActivityKey || shouldRefreshHeartbeat) {
                                lastBgActivityKey = actKey
                                lastBgActivitySentAt = now
                                repo.updateActivityStatus(coupleId, detected.label, detected.appName, ActivityMode.AUTO)
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Best-effort silent background sync; never crash the service.
                }
                delay(20_000L)
            }
        }
    }

    private fun detachListeners() {
        activitySyncJob?.cancel()
        activitySyncJob = null
        lastBgActivityKey = ""
        lastBgMusicKey = ""
        registrations.forEach { runCatching { it.remove() } }
        registrations.clear()
        attachedCoupleId = null
    }

    private fun stopForegroundCompat() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
    }

    override fun onDestroy() {
        detachListeners()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_SYNC_STATUS = "justus_background_sync"
        private const val NOTIF_ID_SYNC = 4999
        private const val EXTRA_COUPLE_ID = "extra_couple_id"
        private const val ACTION_STOP = "com.example.action.STOP_BACKGROUND_SYNC"

        fun start(context: Context, coupleId: String) {
            if (coupleId.isBlank()) return
            NotificationDedupStore.activeCoupleId = coupleId
            val intent = Intent(context, JustUsBackgroundSyncService::class.java).apply {
                putExtra(EXTRA_COUPLE_ID, coupleId)
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, JustUsBackgroundSyncService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
