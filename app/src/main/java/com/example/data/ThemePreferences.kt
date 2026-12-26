package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.justUsDataStore: DataStore<Preferences> by preferencesDataStore(name = "justus_prefs")

data class LocalPrefs(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val autoActivityEnabled: Boolean = false,
    val shareAppName: Boolean = true,
    val excludedPackages: Set<String> = emptySet(),
    val lastCoupleId: String? = null
)

class ThemePreferences(context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTO_ACTIVITY_ENABLED = booleanPreferencesKey("auto_activity_enabled")
        val SHARE_APP_NAME = booleanPreferencesKey("share_app_name")
        val EXCLUDED_PACKAGES = stringSetPreferencesKey("excluded_packages")
        val LAST_COUPLE_ID = stringPreferencesKey("last_couple_id")
    }

    val prefsFlow: Flow<LocalPrefs> = appContext.justUsDataStore.data.map { prefs ->
        val rawTheme = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        LocalPrefs(
            themeMode = ThemeMode.entries.firstOrNull { it.name == rawTheme } ?: ThemeMode.SYSTEM,
            autoActivityEnabled = prefs[Keys.AUTO_ACTIVITY_ENABLED] ?: false,
            shareAppName = prefs[Keys.SHARE_APP_NAME] ?: true,
            excludedPackages = prefs[Keys.EXCLUDED_PACKAGES] ?: emptySet(),
            lastCoupleId = prefs[Keys.LAST_COUPLE_ID]
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        appContext.justUsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAutoActivityEnabled(enabled: Boolean) {
        appContext.justUsDataStore.edit { it[Keys.AUTO_ACTIVITY_ENABLED] = enabled }
    }

    suspend fun setShareAppName(enabled: Boolean) {
        appContext.justUsDataStore.edit { it[Keys.SHARE_APP_NAME] = enabled }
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
        }
    }
}
