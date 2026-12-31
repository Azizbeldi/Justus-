package com.example.data

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.R
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.tasks.await

data class InstalledAppOption(
    val packageName: String,
    val label: String
)

data class DetectedActivityInfo(
    val packageName: String,
    val label: String,
    val appName: String
)

data class NowPlayingInfo(
    val title: String,
    val artist: String,
    val appName: String,
    val packageName: String,
    val isPlaying: Boolean,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
)

object ActivityDetectionHelper {

    private const val CHANNEL_ID = "justus_together_sharing"
    private const val NOTIFICATION_ID = 4201
    private const val LEGACY_MOVE_TO_FOREGROUND = 1

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun hasMediaSessionAccess(context: Context): Boolean = runCatching {
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    }.getOrDefault(false)

    fun openUsageAccessSettings(context: Context) {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openNotificationListenerSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun getNowPlayingTrack(
        context: Context,
        excludedPackages: Set<String> = emptySet(),
        shareAppName: Boolean = true
    ): NowPlayingInfo? {
        if (!hasMediaSessionAccess(context)) return null
        val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return null
        val component = ComponentName(context, NowPlayingListenerService::class.java)
        val controllers = runCatching { msm.getActiveSessions(component) }.getOrNull().orEmpty()
        if (controllers.isEmpty()) return null

        val candidate = controllers
            .filter { it.packageName != context.packageName && it.packageName !in excludedPackages }
            .sortedByDescending { controller ->
                when (controller.playbackState?.state) {
                    PlaybackState.STATE_PLAYING -> 3
                    PlaybackState.STATE_BUFFERING -> 2
                    PlaybackState.STATE_PAUSED -> 1
                    else -> 0
                }
            }
            .firstOrNull { ctrl ->
                val state = ctrl.playbackState?.state
                state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
            } ?: return null

        val meta = candidate.metadata ?: return null
        val title = meta.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?.trim()?.take(100).orEmpty()
        if (title.isBlank()) return null
        val artist = (meta.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM))
            ?.trim()?.take(100).orEmpty()
        val appLabel = if (shareAppName) resolveAppLabel(context, candidate.packageName) else "Music"
        val posMs = (candidate.playbackState?.position ?: 0L).coerceIn(0L, 86_400_000L)
        val durMs = meta.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceIn(0L, 86_400_000L)
        return NowPlayingInfo(
            title = title,
            artist = artist,
            appName = appLabel.take(60),
            packageName = candidate.packageName,
            isPlaying = candidate.playbackState?.state == PlaybackState.STATE_PLAYING,
            positionMs = posMs,
            durationMs = durMs
        )
    }

    fun getForegroundActivity(
        context: Context,
        excludedPackages: Set<String>,
        shareAppName: Boolean
    ): DetectedActivityInfo? {
        // Prefer live music playback if user is actively listening to a song!
        val music = getNowPlayingTrack(context, excludedPackages, shareAppName)
        if (music != null && music.isPlaying) {
            val label = if (music.artist.isNotBlank()) {
                "🎵 ${music.title} · ${music.artist}"
            } else {
                "🎵 Listening to ${music.title}"
            }
            return DetectedActivityInfo(
                packageName = music.packageName,
                label = label.take(100),
                appName = if (shareAppName) music.appName else ""
            )
        }

        if (!hasUsageAccess(context)) return null
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val now = System.currentTimeMillis()
        val events = runCatching { usm.queryEvents(now - 30 * 60 * 1000L, now) }.getOrNull()
        val event = UsageEvents.Event()
        var latestPackage: String? = null
        var latestTime = 0L

        if (events != null) {
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val isForeground = event.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                    event.eventType == LEGACY_MOVE_TO_FOREGROUND
                val pkg = event.packageName ?: continue
                if (isForeground &&
                    pkg != context.packageName &&
                    pkg !in excludedPackages &&
                    !isSystemLauncherOrSystemUi(context, pkg) &&
                    event.timeStamp >= latestTime
                ) {
                    latestTime = event.timeStamp
                    latestPackage = pkg
                }
            }
        }

        // Fallback to UsageStats summary for OEMs where UsageEvents buffer clears aggressively
        if (latestPackage == null) {
            val stats = runCatching {
                usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 60 * 60 * 1000L, now)
            }.getOrNull().orEmpty()
            latestPackage = stats
                .filter { stat ->
                    val pkg = stat.packageName
                    pkg != context.packageName &&
                        pkg !in excludedPackages &&
                        !isSystemLauncherOrSystemUi(context, pkg) &&
                        stat.lastTimeUsed > now - 30 * 60 * 1000L
                }
                .maxByOrNull { it.lastTimeUsed }
                ?.packageName
        }

        val pkg = latestPackage ?: return null
        val appLabel = resolveAppLabel(context, pkg)
        val categoryLabel = classifyActivity(pkg, appLabel, shareAppName)
        return DetectedActivityInfo(
            packageName = pkg,
            label = categoryLabel,
            appName = if (shareAppName) appLabel else ""
        )
    }

    private fun isSystemLauncherOrSystemUi(context: Context, pkg: String): Boolean {
        if (pkg == "com.android.systemui" || pkg == "android") return true
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val homePkg = runCatching {
            context.packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        }.getOrNull()
        return pkg == homePkg
    }

    fun queryLaunchableApps(context: Context): List<InstalledAppOption> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val infos = pm.queryIntentActivities(intent, 0)
        return infos.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            if (pkg == context.packageName) return@mapNotNull null
            val label = info.loadLabel(pm).toString().ifBlank { pkg }
            InstalledAppOption(pkg, label)
        }.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
    }

    private fun resolveAppLabel(context: Context, pkg: String): String = runCatching {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(pkg, 0)
        }
        pm.getApplicationLabel(info).toString()
    }.getOrDefault(pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() })

    private fun classifyActivity(pkg: String, label: String, shareAppName: Boolean): String {
        val lower = "$pkg $label".lowercase()
        val suffix = if (shareAppName) " · $label" else ""
        return when {
            listOf("spotify", "music", "soundcloud", "deezer", "tidal", "pandora", "anghami", "apple").any { it in lower && (it != "apple" || "music" in lower) } ->
                "🎵 Listening to music$suffix"
            listOf("tiktok", "reels", "shorts").any { it in lower } ->
                if (shareAppName) "📱 Scrolling $label" else "📱 Scrolling short videos"
            listOf("instagram", "snapchat", "facebook", "twitter", "x.com", "threads", "reddit", "pinterest").any { it in lower } ->
                if (shareAppName) "✨ Browsing $label" else "✨ Browsing social media"
            listOf("whatsapp", "telegram", "signal", "discord", "messenger").any { it in lower } ->
                if (shareAppName) "💬 Chatting on $label" else "💬 Chatting with friends"
            listOf("netflix", "youtube", "twitch", "disney", "hulu", "prime", "plex", "crunchyroll", "hbo").any { it in lower } ->
                "🎬 Watching something$suffix"
            listOf("game", "roblox", "minecraft", "pubg", "fortnite", "clash", "brawl", "genshin", "steam", "chess").any { it in lower } ->
                "🎮 Playing a game$suffix"
            listOf("chrome", "firefox", "brave", "opera", "edge", "browser").any { it in lower } ->
                if (shareAppName) "🌐 Browsing in $label" else "🌐 Browsing the web"
            listOf("camera", "gallery", "photos", "lightroom", "capcut").any { it in lower } ->
                if (shareAppName) "📸 Using $label" else "📸 Viewing photos"
            listOf("docs", "notion", "slack", "teams", "zoom", "gmail", "outlook", "pdf", "office").any { it in lower } ->
                "💻 Working or studying$suffix"
            listOf("maps", "waze", "uber", "lyft", "bolt").any { it in lower } ->
                "🚗 On the move$suffix"
            else -> if (shareAppName) "📱 Using $label" else "📱 Active on phone"
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(context: Context): Result<Pair<Double, Double>> = runCatching {
        val client = LocationServices.getFusedLocationProviderClient(context)
        val tokenSource = CancellationTokenSource()
        val fresh = client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, tokenSource.token).await()
        val loc = fresh ?: client.lastLocation.await()
            ?: error("Location unavailable right now. Make sure GPS is turned on.")
        loc.latitude to loc.longitude
    }

    fun showSharingNotification(context: Context, activeLocation: Boolean, activeActivity: Boolean) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_sharing),
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }
        if (!activeLocation && !activeActivity) {
            nm.cancel(NOTIFICATION_ID)
            return
        }
        val text = when {
            activeLocation && activeActivity -> "Sharing live location and activity with your partner"
            activeLocation -> "Sharing live location with your partner"
            else -> "Sharing activity status with your partner"
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("JustUs Together is active")
            .setContentText(text)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        runCatching { nm.notify(NOTIFICATION_ID, notification) }
    }

    fun cancelSharingNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(NOTIFICATION_ID)
    }
}
