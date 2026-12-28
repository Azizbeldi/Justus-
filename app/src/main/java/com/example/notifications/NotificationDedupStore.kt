package com.example.notifications

import android.content.Context
import android.content.SharedPreferences

/**
 * Shared deduplication and foreground-visibility state so JustUsViewModel
 * and JustUsBackgroundSyncService never send duplicate notifications.
 */
object NotificationDedupStore {

    private const val PREFS_NAME = "justus_notif_dedup"
    private const val KEY_LAST_MSG_ID = "last_msg_id"
    private const val KEY_LAST_TOUCH_ID = "last_touch_id"
    private const val KEY_LAST_DOODLE_TS = "last_doodle_ts"
    private const val KEY_LAST_GAME_TS = "last_game_ts"
    private const val KEY_LAST_CALL_ID = "last_call_id"
    private const val KEY_CALL_DISMISSED_ID = "call_dismissed_id"
    private const val KEY_PARTNER_NAME = "partner_name"

    @Volatile var isAppInForeground: Boolean = false
    @Volatile var isChatTabVisible: Boolean = false
    @Volatile var isCallOverlayVisible: Boolean = false
    @Volatile var activeCoupleId: String? = null

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun savePartnerName(context: Context, name: String) {
        if (name.isBlank()) return
        prefs(context).edit().putString(KEY_PARTNER_NAME, name.take(60)).apply()
    }

    fun getPartnerName(context: Context): String =
        prefs(context).getString(KEY_PARTNER_NAME, null)?.takeIf { it.isNotBlank() } ?: "My Love"

    fun markMessageSeen(context: Context, id: String): Boolean {
        if (id.isBlank()) return false
        val p = prefs(context)
        if (p.getString(KEY_LAST_MSG_ID, null) == id) return false
        p.edit().putString(KEY_LAST_MSG_ID, id).apply()
        return true
    }

    fun markTouchSeen(context: Context, id: String): Boolean {
        if (id.isBlank()) return false
        val p = prefs(context)
        if (p.getString(KEY_LAST_TOUCH_ID, null) == id) return false
        p.edit().putString(KEY_LAST_TOUCH_ID, id).apply()
        return true
    }

    fun markDoodleTimestampSeen(context: Context, ts: Long): Boolean {
        if (ts <= 0L) return false
        val p = prefs(context)
        if (ts <= p.getLong(KEY_LAST_DOODLE_TS, 0L)) return false
        p.edit().putLong(KEY_LAST_DOODLE_TS, ts).apply()
        return true
    }

    fun markGameTimestampSeen(context: Context, ts: Long): Boolean {
        if (ts <= 0L) return false
        val p = prefs(context)
        if (ts <= p.getLong(KEY_LAST_GAME_TS, 0L)) return false
        p.edit().putLong(KEY_LAST_GAME_TS, ts).apply()
        return true
    }

    fun markCallNotified(context: Context, callId: String): Boolean {
        if (callId.isBlank()) return false
        val p = prefs(context)
        if (p.getString(KEY_CALL_DISMISSED_ID, null) == callId) return false
        if (p.getString(KEY_LAST_CALL_ID, null) == callId) return false
        p.edit().putString(KEY_LAST_CALL_ID, callId).apply()
        return true
    }

    fun markCallDismissed(context: Context, callId: String) {
        if (callId.isBlank()) return
        prefs(context).edit().putString(KEY_CALL_DISMISSED_ID, callId).apply()
    }

    fun clearOnSignOut(context: Context) {
        activeCoupleId = null
        prefs(context).edit().clear().apply()
    }
}
