package com.tunecloud.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.tunecloud.app.domain.model.GridDensity
import com.tunecloud.app.domain.model.ServerConfig
import com.tunecloud.app.domain.model.StreamQuality
import com.tunecloud.app.domain.model.ThemeMode
import com.tunecloud.app.domain.model.UserSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "tunecloud_prefs")

@Singleton
class AppPreferences @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val SERVER_URL = stringPreferencesKey("server_url")
        val USERNAME = stringPreferencesKey("username")
        val PASSWORD = stringPreferencesKey("password")

        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_WALLPAPER_COLORS = booleanPreferencesKey("dynamic_wallpaper_colors")
        val STREAM_QUALITY = stringPreferencesKey("stream_quality")
        val AUDIO_CACHE_MAX_MB = intPreferencesKey("audio_cache_max_mb")
        val GRID_DENSITY = stringPreferencesKey("grid_density")
    }

    val serverConfig: Flow<ServerConfig?> = context.dataStore.data.map { prefs ->
        val url = prefs[Keys.SERVER_URL].orEmpty()
        val user = prefs[Keys.USERNAME].orEmpty()
        val pass = prefs[Keys.PASSWORD].orEmpty()
        if (url.isNotBlank() && user.isNotBlank() && pass.isNotBlank()) {
            ServerConfig(url, user, pass)
        } else {
            null
        }
    }

    val userSettings: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            themeMode = prefs[Keys.THEME_MODE]
                ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.MIDNIGHT,
            useDynamicWallpaperColors = prefs[Keys.DYNAMIC_WALLPAPER_COLORS] ?: false,
            streamQuality = prefs[Keys.STREAM_QUALITY]
                ?.let { runCatching { StreamQuality.valueOf(it) }.getOrNull() }
                ?: StreamQuality.ORIGINAL,
            audioCacheMaxMb = prefs[Keys.AUDIO_CACHE_MAX_MB] ?: 512,
            gridDensity = prefs[Keys.GRID_DENSITY]
                ?.let { runCatching { GridDensity.valueOf(it) }.getOrNull() }
                ?: GridDensity.STANDARD,
        )
    }

    suspend fun getServerConfig(): ServerConfig? = serverConfig.first()
    suspend fun getUserSettings(): UserSettings = userSettings.first()

    suspend fun saveServerConfig(config: ServerConfig) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SERVER_URL] = config.normalizedBaseUrl()
            prefs[Keys.USERNAME] = config.username.trim()
            prefs[Keys.PASSWORD] = config.password
        }
    }

    suspend fun clearServerConfig() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.SERVER_URL)
            prefs.remove(Keys.USERNAME)
            prefs.remove(Keys.PASSWORD)
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setUseDynamicWallpaperColors(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_WALLPAPER_COLORS] = enabled }
    }

    suspend fun setStreamQuality(quality: StreamQuality) {
        context.dataStore.edit { it[Keys.STREAM_QUALITY] = quality.name }
    }

    suspend fun setAudioCacheMaxMb(maxMb: Int) {
        context.dataStore.edit { it[Keys.AUDIO_CACHE_MAX_MB] = maxMb.coerceIn(64, 4096) }
    }

    suspend fun setGridDensity(density: GridDensity) {
        context.dataStore.edit { it[Keys.GRID_DENSITY] = density.name }
    }
}
