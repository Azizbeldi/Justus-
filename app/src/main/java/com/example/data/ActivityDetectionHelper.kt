package com.example.data

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationCompat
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

object ActivityDetectionHelper {

    private const val CHANNEL_ID = "justus_together_sharing"
    private const val NOTIFICATION_ID = 4201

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

    fun openUsageAccessSettings(context: Context) {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun getForegroundActivity(
        context: Context,
        excludedPackages: Set<String>,
        shareAppName: Boolean
    ): DetectedActivityInfo? {
        if (!hasUsageAccess(context)) return null
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(now - 5 * 60 * 1000L, now)
        val event = UsageEvents.Event()
        var latestPackage: String? = null
        var latestTime = 0L
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val isForeground = event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
            if (isForeground && event.timeStamp >= latestTime) {
                latestTime = event.timeStamp
                latestPackage = event.packageName
            }
        }
        val pkg = latestPackage ?: return null
        if (pkg == context.packageName || pkg in excludedPackages) return null

        val appLabel = resolveAppLabel(context, pkg)
        val categoryLabel = classifyActivity(pkg, appLabel, shareAppName)
        return DetectedActivityInfo(
            packageName = pkg,
            label = categoryLabel,
            appName = if (shareAppName) appLabel else ""
        )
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
        val info = pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0L))
        pm.getApplicationLabel(info).toString()
    }.getOrElse {
        runCatching {
            val pm = context.packageManager
            @Suppress("DEPRECATION")
            val info = pm.getApplicationInfo(pkg, 0)
            pm.getApplicationLabel(info).toString()
        }.getOrDefault(pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() })
    }

    private fun classifyActivity(pkg: String, label: String, shareAppName: Boolean): String {
        val lower = "$pkg $label".lowercase()
        val suffix = if (shareAppName) " · $label" else ""
        return when {
            listOf("spotify", "music", "soundcloud", "deezer", "tidal", "pandora", "anghami").any { it in lower } ->
                "Listening to music$suffix"
            listOf("netflix", "youtube", "twitch", "disney", "hulu", "prime", "plex", "crunchyroll").any { it in lower } ->
                "Watching something$suffix"
            listOf("game", "roblox", "minecraft", "pubg", "fortnite", "clash", "brawl", "genshin", "steam").any { it in lower } ->
                "Playing a game$suffix"
            listOf("whatsapp", "telegram", "signal", "discord", "instagram", "snapchat", "tiktok").any { it in lower } ->
                if (shareAppName) "Using $label" else "Chatting or scrolling"
            listOf("docs", "notion", "slack", "teams", "zoom", "gmail", "outlook", "pdf", "office").any { it in lower } ->
                "Working or studying$suffix"
            else -> if (shareAppName) "Using $label" else "Active on phone"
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
