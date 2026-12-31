package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.audio.JustUsSoundManager
import com.example.data.CallType
import com.example.data.LocalPrefs
import com.example.data.NotifSoundStyle
import com.example.data.RingtoneStyle
import com.example.data.VibrationPattern
import java.util.Calendar

/**
 * Unified, sound- and vibration-aware notification engine for JustUs.
 * Features:
 *  - 10 ringtones & 9 notification chimes with versioned Android channels
 *  - Custom vibration patterns (Heartbeat, Gentle, Sparkle, Wave, Off)
 *  - Smart Quiet Hours (optionally lets urgent partner calls ring through!)
 *  - Per-category toggles (Calls, Messages, Touches, Doodles, Games)
 *  - Inline Direct Reply, one-tap "Send love back" on touches/doodles,
 *    and Missed Call alerts with instant Call Back action.
 */
object JustUsNotificationManager {

    const val EXTRA_OPEN_TAB = "extra_open_tab"
    const val EXTRA_OPEN_SCREEN = "extra_open_screen"
    const val EXTRA_CALL_ACTION = "extra_call_action"
    const val EXTRA_CALL_ID = "extra_call_id"
    const val CALL_ACTION_ACCEPT = "accept"
    const val CALL_ACTION_OPEN = "open"
    const val SCREEN_DOODLE = "doodle"
    const val SCREEN_GAMES = "games"
    const val SCREEN_WATCH_PARTY = "watch_party"

    private const val ID_INCOMING_CALL = 5101
    private const val ID_MISSED_CALL = 5102
    private const val ID_CHAT = 5201
    private const val ID_TOUCH = 5301
    private const val ID_DOODLE = 5401
    private const val ID_GAME = 5501
    private const val ID_WATCH_PARTY = 5502
    private const val ID_TEST = 5601

    private fun vibTag(prefs: LocalPrefs): String =
        if (!prefs.vibrationEnabled) "novib" else prefs.vibrationPattern.name.lowercase()

    private fun callChannelId(style: RingtoneStyle, prefs: LocalPrefs) =
        "justus_calls_${style.name.lowercase()}_${vibTag(prefs)}"

    private fun chatChannelId(style: NotifSoundStyle, prefs: LocalPrefs) =
        "justus_msg_${style.name.lowercase()}_${vibTag(prefs)}"

    private fun touchChannelId(style: NotifSoundStyle, prefs: LocalPrefs) =
        "justus_touch_${style.name.lowercase()}_${vibTag(prefs)}"

    private fun doodleChannelId(style: NotifSoundStyle, prefs: LocalPrefs) =
        "justus_doodle_${style.name.lowercase()}_${vibTag(prefs)}"

    private fun gameChannelId(style: NotifSoundStyle, prefs: LocalPrefs) =
        "justus_game_${style.name.lowercase()}_${vibTag(prefs)}"

    private fun watchPartyChannelId(style: NotifSoundStyle, prefs: LocalPrefs) =
        "justus_watch_${style.name.lowercase()}_${vibTag(prefs)}"

    fun isInQuietHours(prefs: LocalPrefs): Boolean {
        if (!prefs.quietHoursEnabled) return false
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val start = prefs.quietStartHour.coerceIn(0, 23)
        val end = prefs.quietEndHour.coerceIn(0, 23)
        if (start == end) return false
        return if (start < end) {
            hour in start until end
        } else {
            hour >= start || hour < end
        }
    }

    fun areNotificationsAllowed(context: Context): Boolean {
        val osEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (!osEnabled) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun ensureChannels(context: Context, prefs: LocalPrefs) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val ringAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val msgAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val vibrateOn = prefs.vibrationEnabled && prefs.vibrationPattern != VibrationPattern.OFF

        nm.createNotificationChannel(
            NotificationChannel(
                callChannelId(prefs.ringtoneStyle, prefs),
                "Incoming Calls (${prefs.ringtoneStyle.label})",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Heads-up alerts for incoming JustUs audio and video calls"
                setSound(JustUsSoundManager.ringtoneUri(context, prefs.ringtoneStyle), ringAttrs)
                enableVibration(vibrateOn)
                if (vibrateOn && prefs.vibrationPattern.callPattern.isNotEmpty()) {
                    vibrationPattern = prefs.vibrationPattern.callPattern
                }
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
        )

        val msgUri = JustUsSoundManager.notifSoundUri(context, prefs.notifSoundStyle)
        listOf(
            Triple(chatChannelId(prefs.notifSoundStyle, prefs), "Messages & Love Notes (${prefs.notifSoundStyle.label})", "Private partner messages and photos"),
            Triple(touchChannelId(prefs.notifSoundStyle, prefs), "Love Touches (${prefs.notifSoundStyle.label})", "Quick romantic nudges and moods"),
            Triple(doodleChannelId(prefs.notifSoundStyle, prefs), "Doodles & Widget Notes (${prefs.notifSoundStyle.label})", "Drawings and notes sent to your screen"),
            Triple(gameChannelId(prefs.notifSoundStyle, prefs), "Couple Games (${prefs.notifSoundStyle.label})", "Turn updates and match reveals"),
            Triple(watchPartyChannelId(prefs.notifSoundStyle, prefs), "Watch & Listen Party (${prefs.notifSoundStyle.label})", "Invites to watch or listen together in sync")
        ).forEach { (id, name, desc) ->
            nm.createNotificationChannel(
                NotificationChannel(id, name, NotificationManager.IMPORTANCE_HIGH).apply {
                    description = desc
                    setSound(msgUri, msgAttrs)
                    enableVibration(vibrateOn)
                    if (vibrateOn && prefs.vibrationPattern.alertPattern.isNotEmpty()) {
                        vibrationPattern = prefs.vibrationPattern.alertPattern
                    }
                }
            )
        }
    }

    fun showIncomingCallNotification(
        context: Context,
        partnerName: String,
        callType: CallType,
        prefs: LocalPrefs,
        coupleId: String? = null,
        callId: String? = null
    ) {
        if (!prefs.notificationsEnabled || !prefs.alertCallsEnabled || !areNotificationsAllowed(context)) return
        if (isInQuietHours(prefs) && !prefs.quietAllowCalls) return
        ensureChannels(context, prefs)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val openIntent = buildCallActivityPendingIntent(context, requestCode = 11, callId = callId, action = CALL_ACTION_OPEN)
        val acceptIntent = buildCallActivityPendingIntent(context, requestCode = 12, callId = callId, action = CALL_ACTION_ACCEPT)
        val declineIntent = if (!coupleId.isNullOrBlank() && !callId.isNullOrBlank()) {
            PendingIntent.getBroadcast(
                context,
                13,
                Intent(context, NotificationActionReceiver::class.java).apply {
                    action = NotificationActionReceiver.ACTION_DECLINE_CALL
                    putExtra(NotificationActionReceiver.EXTRA_COUPLE_ID, coupleId)
                    putExtra(NotificationActionReceiver.EXTRA_CALL_ID, callId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            openIntent
        }

        val callerPerson = Person.Builder()
            .setName(partnerName)
            .setImportant(true)
            .build()

        val typeText = if (callType == CallType.VIDEO) "Incoming video call" else "Incoming voice call"
        val callStyle = NotificationCompat.CallStyle.forIncomingCall(
            callerPerson,
            declineIntent,
            acceptIntent
        ).setIsVideo(callType == CallType.VIDEO)

        val notification = NotificationCompat.Builder(context, callChannelId(prefs.ringtoneStyle, prefs))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(partnerName)
            .setContentText("$typeText on JustUs ♥")
            .setStyle(callStyle)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(false)
            .setOngoing(true)
            .setTimeoutAfter(50_000L)
            .setContentIntent(openIntent)
            .setFullScreenIntent(openIntent, true)
            .setSound(JustUsSoundManager.ringtoneUri(context, prefs.ringtoneStyle))
            .build()
        runCatching { nm.notify(ID_INCOMING_CALL, notification) }
    }

    fun showMissedCallNotification(
        context: Context,
        partnerName: String,
        callType: CallType,
        prefs: LocalPrefs
    ) {
        if (!prefs.notificationsEnabled || !prefs.alertCallsEnabled || !areNotificationsAllowed(context)) return
        ensureChannels(context, prefs)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val openIntent = buildLaunchPendingIntent(context, requestCode = 19, openTab = "Chat")
        val label = if (callType == CallType.VIDEO) "video call" else "voice call"
        val notification = NotificationCompat.Builder(context, chatChannelId(prefs.notifSoundStyle, prefs))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Missed $label from $partnerName")
            .setContentText("Tap to jump back into your chat & call back ♥")
            .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_menu_call, "Call back", openIntent)
            .build()
        runCatching { nm.notify(ID_MISSED_CALL, notification) }
    }

    fun cancelIncomingCallNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(ID_INCOMING_CALL)
    }

    fun cancelChatNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(ID_CHAT)
    }

    fun cancelTouchNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(ID_TOUCH)
    }

    fun showMessageNotification(
        context: Context,
        partnerName: String,
        preview: String,
        isLoveNote: Boolean,
        prefs: LocalPrefs,
        coupleId: String? = null
    ) {
        if (!prefs.notificationsEnabled || !prefs.alertMessagesEnabled || !areNotificationsAllowed(context)) return
        if (isInQuietHours(prefs)) return
        ensureChannels(context, prefs)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val title = if (isLoveNote) "💌 Love Note from $partnerName" else partnerName
        val soundStyle = if (isLoveNote) NotifSoundStyle.SPARKLE else prefs.notifSoundStyle
        val openIntent = buildLaunchPendingIntent(context, requestCode = 21, openTab = "Chat")
        val text = preview.ifBlank { "Sent you a message" }

        val senderPerson = Person.Builder()
            .setName(partnerName)
            .build()
        val messagingStyle = NotificationCompat.MessagingStyle(Person.Builder().setName("You").build())
            .addMessage(text, System.currentTimeMillis(), senderPerson)

        val builder = NotificationCompat.Builder(context, chatChannelId(prefs.notifSoundStyle, prefs))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(messagingStyle)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .setSound(JustUsSoundManager.notifSoundUri(context, soundStyle))

        if (!coupleId.isNullOrBlank()) {
            val remoteInput = RemoteInput.Builder(NotificationActionReceiver.KEY_REPLY_TEXT)
                .setLabel("Reply to $partnerName…")
                .build()
            val replyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_REPLY_MESSAGE
                putExtra(NotificationActionReceiver.EXTRA_COUPLE_ID, coupleId)
            }
            val replyPendingIntent = PendingIntent.getBroadcast(
                context,
                22,
                replyIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            val replyAction = NotificationCompat.Action.Builder(
                android.R.drawable.ic_menu_send,
                "Reply",
                replyPendingIntent
            ).addRemoteInput(remoteInput)
                .setAllowGeneratedReplies(true)
                .build()
            builder.addAction(replyAction)
        }

        runCatching { nm.notify(ID_CHAT, builder.build()) }
        if (prefs.vibrationEnabled) JustUsSoundManager.pulseShortVibration(context, prefs.vibrationPattern)
    }

    fun showTouchNotification(
        context: Context,
        partnerName: String,
        emoji: String,
        label: String,
        prefs: LocalPrefs,
        coupleId: String? = null
    ) {
        if (!prefs.notificationsEnabled || !prefs.alertTouchesEnabled || !areNotificationsAllowed(context)) return
        if (isInQuietHours(prefs)) return
        ensureChannels(context, prefs)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val openIntent = buildLaunchPendingIntent(context, requestCode = 31, openTab = "Home")
        val builder = NotificationCompat.Builder(context, touchChannelId(prefs.notifSoundStyle, prefs))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("$emoji $partnerName")
            .setContentText(label)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent)

        val resolvedCoupleId = coupleId ?: NotificationDedupStore.activeCoupleId
        if (!resolvedCoupleId.isNullOrBlank()) {
            val heartBackIntent = PendingIntent.getBroadcast(
                context,
                32,
                Intent(context, NotificationActionReceiver::class.java).apply {
                    action = NotificationActionReceiver.ACTION_SEND_HEART_BACK
                    putExtra(NotificationActionReceiver.EXTRA_COUPLE_ID, resolvedCoupleId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(android.R.drawable.btn_star_big_on, "Send ❤️ back", heartBackIntent)
        }
        runCatching { nm.notify(ID_TOUCH, builder.build()) }
        if (prefs.vibrationEnabled) JustUsSoundManager.pulseShortVibration(context, prefs.vibrationPattern)
    }

    fun showDoodleNotification(
        context: Context,
        partnerName: String,
        noteText: String?,
        prefs: LocalPrefs,
        coupleId: String? = null
    ) {
        if (!prefs.notificationsEnabled || !prefs.alertDoodlesEnabled || !areNotificationsAllowed(context)) return
        if (isInQuietHours(prefs)) return
        ensureChannels(context, prefs)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val openIntent = buildLaunchPendingIntent(context, requestCode = 41, openScreen = SCREEN_DOODLE)
        val body = if (!noteText.isNullOrBlank()) "\"$noteText\" — Tap to see & draw back!" else "Sent a fresh drawing to your widget!"
        val builder = NotificationCompat.Builder(context, doodleChannelId(prefs.notifSoundStyle, prefs))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("🎨 $partnerName drew on your screen")
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent)

        val resolvedCoupleId = coupleId ?: NotificationDedupStore.activeCoupleId
        if (!resolvedCoupleId.isNullOrBlank()) {
            val heartBackIntent = PendingIntent.getBroadcast(
                context,
                42,
                Intent(context, NotificationActionReceiver::class.java).apply {
                    action = NotificationActionReceiver.ACTION_SEND_HEART_BACK
                    putExtra(NotificationActionReceiver.EXTRA_COUPLE_ID, resolvedCoupleId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(android.R.drawable.btn_star_big_on, "Send ❤️ back", heartBackIntent)
        }
        runCatching { nm.notify(ID_DOODLE, builder.build()) }
        if (prefs.vibrationEnabled) JustUsSoundManager.pulseShortVibration(context, prefs.vibrationPattern)
    }

    fun showGameNotification(
        context: Context,
        partnerName: String,
        message: String,
        prefs: LocalPrefs
    ) {
        if (!prefs.notificationsEnabled || !prefs.alertGamesEnabled || !areNotificationsAllowed(context)) return
        if (isInQuietHours(prefs)) return
        ensureChannels(context, prefs)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val openIntent = buildLaunchPendingIntent(context, requestCode = 51, openScreen = SCREEN_GAMES)
        val notification = NotificationCompat.Builder(context, gameChannelId(prefs.notifSoundStyle, prefs))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("🎮 $partnerName · Couple Games")
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()
        runCatching { nm.notify(ID_GAME, notification) }
        if (prefs.vibrationEnabled) JustUsSoundManager.pulseShortVibration(context, prefs.vibrationPattern)
    }

    fun showWatchPartyNotification(
        context: Context,
        partnerName: String,
        title: String,
        isMusic: Boolean,
        prefs: LocalPrefs
    ) {
        if (!prefs.notificationsEnabled || !areNotificationsAllowed(context)) return
        if (isInQuietHours(prefs)) return
        ensureChannels(context, prefs)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val openIntent = buildLaunchPendingIntent(context, requestCode = 52, openScreen = SCREEN_WATCH_PARTY)
        val icon = if (isMusic) "🎧" else "🍿"
        val verb = if (isMusic) "started a Listen Party" else "started a Watch Party"
        val notification = NotificationCompat.Builder(context, watchPartyChannelId(prefs.notifSoundStyle, prefs))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("$icon $partnerName $verb")
            .setContentText("Tap to join in sync: $title")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()
        runCatching { nm.notify(ID_WATCH_PARTY, notification) }
        if (prefs.vibrationEnabled) JustUsSoundManager.pulseShortVibration(context, prefs.vibrationPattern)
    }

    fun showTestNotification(context: Context, prefs: LocalPrefs): Boolean {
        if (!areNotificationsAllowed(context)) return false
        ensureChannels(context, prefs)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        val openIntent = buildLaunchPendingIntent(context, requestCode = 61, openTab = "Us")
        val vibLabel = if (prefs.vibrationEnabled) prefs.vibrationPattern.label else "Off"
        val notification = NotificationCompat.Builder(context, chatChannelId(prefs.notifSoundStyle, prefs))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("JustUs ♥ All alerts ready!")
            .setContentText("${prefs.notifSoundStyle.label} chime · ${prefs.ringtoneStyle.label} ring · $vibLabel buzz")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .setSound(JustUsSoundManager.notifSoundUri(context, prefs.notifSoundStyle))
            .build()
        runCatching { nm.notify(ID_TEST, notification) }
        JustUsSoundManager.previewNotificationSound(context, prefs.notifSoundStyle)
        if (prefs.vibrationEnabled) JustUsSoundManager.pulseShortVibration(context, prefs.vibrationPattern)
        return true
    }

    private fun buildCallActivityPendingIntent(
        context: Context,
        requestCode: Int,
        callId: String?,
        action: String
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_CALL_ACTION, action)
            if (!callId.isNullOrBlank()) putExtra(EXTRA_CALL_ID, callId)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildLaunchPendingIntent(
        context: Context,
        requestCode: Int,
        openTab: String? = null,
        openScreen: String? = null
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (openTab != null) putExtra(EXTRA_OPEN_TAB, openTab)
            if (openScreen != null) putExtra(EXTRA_OPEN_SCREEN, openScreen)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
