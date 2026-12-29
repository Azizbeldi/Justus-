package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AppThemePalette
import com.example.ui.theme.ChatBackgroundPattern
import com.example.ui.theme.ChatBubbleStyle
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.justUsDataStore: DataStore<Preferences> by preferencesDataStore(name = "justus_prefs")

data class LocalPrefs(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val themePalette: AppThemePalette = AppThemePalette.ROSE_QUARTZ,
    val chatBubbleStyle: ChatBubbleStyle = ChatBubbleStyle.CLASSIC,
    val chatBackgroundPattern: ChatBackgroundPattern = ChatBackgroundPattern.GLOW,
    val partnerNickname: String = "",
    val autoSaveCallMoments: Boolean = true,
    val autoSaveChatMoments: Boolean = true,
    val turnServerUrl: String = "",
    val turnUsername: String = "",
    val turnCredential: String = "",
    val autoActivityEnabled: Boolean = false,
    val shareAppName: Boolean = true,
    val shareMusicEnabled: Boolean = false,
    val ringtoneStyle: RingtoneStyle = RingtoneStyle.STARLIGHT,
    val notifSoundStyle: NotifSoundStyle = NotifSoundStyle.BLOOM,
    val vibrationPattern: VibrationPattern = VibrationPattern.HEARTBEAT,
    val notificationsEnabled: Boolean = true,
    val backgroundAlertsEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val quietHoursEnabled: Boolean = false,
    val quietStartHour: Int = 23,
    val quietEndHour: Int = 8,
    val quietAllowCalls: Boolean = true,
    val alertCallsEnabled: Boolean = true,
    val alertMessagesEnabled: Boolean = true,
    val alertTouchesEnabled: Boolean = true,
    val alertDoodlesEnabled: Boolean = true,
    val alertGamesEnabled: Boolean = true,
    val autoAiCaptionMemories: Boolean = true,
    val excludedPackages: Set<String> = emptySet(),
    val lastCoupleId: String? = null
)

class ThemePreferences(context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val THEME_PALETTE = stringPreferencesKey("theme_palette")
        val CHAT_BUBBLE_STYLE = stringPreferencesKey("chat_bubble_style")
        val CHAT_BG_PATTERN = stringPreferencesKey("chat_bg_pattern")
        val PARTNER_NICKNAME = stringPreferencesKey("partner_nickname")
        val AUTO_SAVE_CALL_MOMENTS = booleanPreferencesKey("auto_save_call_moments")
        val AUTO_SAVE_CHAT_MOMENTS = booleanPreferencesKey("auto_save_chat_moments")
        val TURN_SERVER_URL = stringPreferencesKey("turn_server_url")
        val TURN_USERNAME = stringPreferencesKey("turn_username")
        val TURN_CREDENTIAL = stringPreferencesKey("turn_credential")
        val AUTO_ACTIVITY_ENABLED = booleanPreferencesKey("auto_activity_enabled")
        val SHARE_APP_NAME = booleanPreferencesKey("share_app_name")
        val SHARE_MUSIC_ENABLED = booleanPreferencesKey("share_music_enabled")
        val RINGTONE_STYLE = stringPreferencesKey("ringtone_style")
        val NOTIF_SOUND_STYLE = stringPreferencesKey("notif_sound_style")
        val VIBRATION_PATTERN = stringPreferencesKey("vibration_pattern")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val BACKGROUND_ALERTS_ENABLED = booleanPreferencesKey("background_alerts_enabled")
        val VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        val QUIET_HOURS_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        val QUIET_START_HOUR = intPreferencesKey("quiet_start_hour")
        val QUIET_END_HOUR = intPreferencesKey("quiet_end_hour")
        val QUIET_ALLOW_CALLS = booleanPreferencesKey("quiet_allow_calls")
        val ALERT_CALLS_ENABLED = booleanPreferencesKey("alert_calls_enabled")
        val ALERT_MESSAGES_ENABLED = booleanPreferencesKey("alert_messages_enabled")
        val ALERT_TOUCHES_ENABLED = booleanPreferencesKey("alert_touches_enabled")
        val ALERT_DOODLES_ENABLED = booleanPreferencesKey("alert_doodles_enabled")
        val ALERT_GAMES_ENABLED = booleanPreferencesKey("alert_games_enabled")
        val AUTO_AI_CAPTION_MEMORIES = booleanPreferencesKey("auto_ai_caption_memories")
        val EXCLUDED_PACKAGES = stringSetPreferencesKey("excluded_packages")
        val LAST_COUPLE_ID = stringPreferencesKey("last_couple_id")
    }

    val prefsFlow: Flow<LocalPrefs> = appContext.justUsDataStore.data.map { prefs ->
        val rawTheme = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        LocalPrefs(
            themeMode = ThemeMode.entries.firstOrNull { it.name == rawTheme } ?: ThemeMode.SYSTEM,
            themePalette = AppThemePalette.fromRaw(prefs[Keys.THEME_PALETTE]),
            chatBubbleStyle = ChatBubbleStyle.fromRaw(prefs[Keys.CHAT_BUBBLE_STYLE]),
            chatBackgroundPattern = ChatBackgroundPattern.fromRaw(prefs[Keys.CHAT_BG_PATTERN]),
            partnerNickname = prefs[Keys.PARTNER_NICKNAME] ?: "",
            autoSaveCallMoments = prefs[Keys.AUTO_SAVE_CALL_MOMENTS] ?: true,
            autoSaveChatMoments = prefs[Keys.AUTO_SAVE_CHAT_MOMENTS] ?: true,
            turnServerUrl = prefs[Keys.TURN_SERVER_URL] ?: "",
            turnUsername = prefs[Keys.TURN_USERNAME] ?: "",
            turnCredential = prefs[Keys.TURN_CREDENTIAL] ?: "",
            autoActivityEnabled = prefs[Keys.AUTO_ACTIVITY_ENABLED] ?: false,
            shareAppName = prefs[Keys.SHARE_APP_NAME] ?: true,
            shareMusicEnabled = prefs[Keys.SHARE_MUSIC_ENABLED] ?: false,
            ringtoneStyle = RingtoneStyle.fromRaw(prefs[Keys.RINGTONE_STYLE]),
            notifSoundStyle = NotifSoundStyle.fromRaw(prefs[Keys.NOTIF_SOUND_STYLE]),
            vibrationPattern = VibrationPattern.fromRaw(prefs[Keys.VIBRATION_PATTERN]),
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            backgroundAlertsEnabled = prefs[Keys.BACKGROUND_ALERTS_ENABLED] ?: true,
            vibrationEnabled = prefs[Keys.VIBRATION_ENABLED] ?: true,
            quietHoursEnabled = prefs[Keys.QUIET_HOURS_ENABLED] ?: false,
            quietStartHour = prefs[Keys.QUIET_START_HOUR] ?: 23,
            quietEndHour = prefs[Keys.QUIET_END_HOUR] ?: 8,
            quietAllowCalls = prefs[Keys.QUIET_ALLOW_CALLS] ?: true,
            alertCallsEnabled = prefs[Keys.ALERT_CALLS_ENABLED] ?: true,
            alertMessagesEnabled = prefs[Keys.ALERT_MESSAGES_ENABLED] ?: true,
            alertTouchesEnabled = prefs[Keys.ALERT_TOUCHES_ENABLED] ?: true,
            alertDoodlesEnabled = prefs[Keys.ALERT_DOODLES_ENABLED] ?: true,
            alertGamesEnabled = prefs[Keys.ALERT_GAMES_ENABLED] ?: true,
            autoAiCaptionMemories = prefs[Keys.AUTO_AI_CAPTION_MEMORIES] ?: true,
            excludedPackages = prefs[Keys.EXCLUDED_PACKAGES] ?: emptySet(),
            lastCoupleId = prefs[Keys.LAST_COUPLE_ID]
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        appContext.justUsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setThemePalette(palette: AppThemePalette) {
        appContext.justUsDataStore.edit { it[Keys.THEME_PALETTE] = palette.name }
    }

    suspend fun setChatBubbleStyle(style: ChatBubbleStyle) {
        appContext.justUsDataStore.edit { it[Keys.CHAT_BUBBLE_STYLE] = style.name }
    }

    suspend fun setChatBackgroundPattern(pattern: ChatBackgroundPattern) {
        appContext.justUsDataStore.edit { it[Keys.CHAT_BG_PATTERN] = pattern.name }
    }

    suspend fun setPartnerNickname(nickname: String) {
        appContext.justUsDataStore.edit { it[Keys.PARTNER_NICKNAME] = nickname.trim().take(40) }
    }

    suspend fun setAutoSaveCallMoments(enabled: Boolean) {
        appContext.justUsDataStore.edit { it[Keys.AUTO_SAVE_CALL_MOMENTS] = enabled }
    }

    suspend fun setAutoSaveChatMoments(enabled: Boolean) {
        appContext.justUsDataStore.edit { it[Keys.AUTO_SAVE_CHAT_MOMENTS] = enabled }
    }

    suspend fun setTurnConfig(url: String, username: String, credential: String) {
        appContext.justUsDataStore.edit {
            it[Keys.TURN_SERVER_URL] = url.trim().take(200)
            it[Keys.TURN_USERNAME] = username.trim().take(120)
            it[Keys.TURN_CREDENTIAL] = credential.trim().take(120)
        }
    }

    suspend fun setAutoActivityEnabled(enabled: Boolean) {
        appContext.justUsDataStore.edit { it[Keys.AUTO_ACTIVITY_ENABLED] = enabled }
    }

    suspend fun setShareAppName(enabled: Boolean) {
        appContext.justUsDataStore.edit { it[Keys.SHARE_APP_NAME] = enabled }
    }

    suspend fun setShareMusicEnabled(enabled: Boolean) {
        appContext.justUsDataStore.edit { it[Keys.SHARE_MUSIC_ENABLED] = enabled }
    }

    suspend fun setRingtoneStyle(style: RingtoneStyle) {
        appContext.justUsDataStore.edit { it[Keys.RINGTONE_STYLE] = style.name }
    }

    suspend fun setNotifSoundStyle(style: NotifSoundStyle) {
        appContext.justUsDataStore.edit { it[Keys.NOTIF_SOUND_STYLE] = style.name }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        appContext.justUsDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setBackgroundAlertsEnabled(enabled: Boolean) {
        appContext.justUsDataStore.edit { it[Keys.BACKGROUND_ALERTS_ENABLED] = enabled }
    }

    suspend fun setLastCoupleId(coupleId: String?) {
        appContext.justUsDataStore.edit { prefs ->
            if (coupleId.isNullOrBlank()) prefs.remove(Keys.LAST_COUPLE_ID)
            else prefs[Keys.LAST_COUPLE_ID] = coupleId
        }
    }

    suspend fun setVibrationEnabled(enabled: Boolean) {
        appContext.justUsDataStore.edit { it[Keys.VIBRATION_ENABLED] = enabled }
    }

    suspend fun setVibrationPattern(pattern: VibrationPattern) {
        appContext.justUsDataStore.edit { it[Keys.VIBRATION_PATTERN] = pattern.name }
    }

    suspend fun setQuietHoursEnabled(enabled: Boolean) {
        appContext.justUsDataStore.edit { it[Keys.QUIET_HOURS_ENABLED] = enabled }
    }

    suspend fun setQuietHours(startHour: Int, endHour: Int) {
        appContext.justUsDataStore.edit {
            it[Keys.QUIET_START_HOUR] = startHour.coerceIn(0, 23)
            it[Keys.QUIET_END_HOUR] = endHour.coerceIn(0, 23)
        }
    }

    suspend fun setQuietAllowCalls(allow: Boolean) {
        appContext.justUsDataStore.edit { it[Keys.QUIET_ALLOW_CALLS] = allow }
    }

    suspend fun setAlertCategory(category: String, enabled: Boolean) {
        appContext.justUsDataStore.edit { prefs ->
            when (category) {
                "calls" -> prefs[Keys.ALERT_CALLS_ENABLED] = enabled
                "messages" -> prefs[Keys.ALERT_MESSAGES_ENABLED] = enabled
                "touches" -> prefs[Keys.ALERT_TOUCHES_ENABLED] = enabled
                "doodles" -> prefs[Keys.ALERT_DOODLES_ENABLED] = enabled
                "games" -> prefs[Keys.ALERT_GAMES_ENABLED] = enabled
            }
        }
    }

    suspend fun setAutoAiCaptionMemories(enabled: Boolean) {
        appContext.justUsDataStore.edit { it[Keys.AUTO_AI_CAPTION_MEMORIES] = enabled }
    }

    suspend fun toggleExcludedPackage(packageName: String) {
        appContext.justUsDataStore.edit { prefs ->
            val current = prefs[Keys.EXCLUDED_PACKAGES] ?: emptySet()
            prefs[Keys.EXCLUDED_PACKAGES] = if (packageName in current) {
                current - packageName
            } else {
                current + packageName
            }
        }
    }

    suspend fun clearSharingPreferencesOnSignOut() {
        appContext.justUsDataStore.edit { prefs ->
            prefs[Keys.AUTO_ACTIVITY_ENABLED] = false
            prefs[Keys.SHARE_MUSIC_ENABLED] = false
        }
    }
}
