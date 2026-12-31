package com.tunecloud.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.tunecloud.app.domain.model.AppFontStyle
import com.tunecloud.app.domain.model.AppLanguage
import com.tunecloud.app.domain.model.GridDensity
import com.tunecloud.app.domain.model.NavBarStyle
import com.tunecloud.app.domain.model.NowPlayingStyle
import com.tunecloud.app.domain.model.SeekBarStyle
import com.tunecloud.app.domain.model.ServerConfig
import com.tunecloud.app.domain.model.StreamQuality
import com.tunecloud.app.domain.model.ThemeMode
import com.tunecloud.app.domain.model.TrackRowStyle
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
        val LAST_SERVER_URL = stringPreferencesKey("last_server_url")
        val LAST_USERNAME = stringPreferencesKey("last_username")

        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_WALLPAPER_COLORS = booleanPreferencesKey("dynamic_wallpaper_colors")
        val STREAM_QUALITY = stringPreferencesKey("stream_quality")
        val AUDIO_CACHE_MAX_MB = intPreferencesKey("audio_cache_max_mb")
        val GRID_DENSITY = stringPreferencesKey("grid_density")

        // Design Lab
        val NOW_PLAYING_STYLE = stringPreferencesKey("design_now_playing_style")
        val SEEK_BAR_STYLE = stringPreferencesKey("design_seek_bar_style")
        val TRACK_ROW_STYLE = stringPreferencesKey("design_track_row_style")
        val FONT_STYLE = stringPreferencesKey("design_font_style")
        val NAV_BAR_STYLE = stringPreferencesKey("design_nav_bar_style")
        val LIQUID_AMBIENCE = booleanPreferencesKey("design_liquid_ambience")
        val LYRICS_PREVIEW_CARD = booleanPreferencesKey("design_lyrics_preview_card")
        val ANIMATED_COVERS = booleanPreferencesKey("design_animated_covers")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val SKIPPED_UPDATE_TAG = stringPreferencesKey("skipped_update_tag")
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
            themeMode = prefs.enumOrDefault(Keys.THEME_MODE, ThemeMode.MIDNIGHT),
            useDynamicWallpaperColors = prefs[Keys.DYNAMIC_WALLPAPER_COLORS] ?: false,
            streamQuality = prefs.enumOrDefault(Keys.STREAM_QUALITY, StreamQuality.ORIGINAL),
            audioCacheMaxMb = prefs[Keys.AUDIO_CACHE_MAX_MB] ?: 512,
            gridDensity = prefs.enumOrDefault(Keys.GRID_DENSITY, GridDensity.STANDARD),
            nowPlayingStyle = NowPlayingStyle.EDITORIAL,
            seekBarStyle = prefs.enumOrDefault(Keys.SEEK_BAR_STYLE, SeekBarStyle.WAVY_M3E),
            trackRowStyle = TrackRowStyle.CLEAN_SPOTIFY,
            fontStyle = prefs.enumOrDefault(Keys.FONT_STYLE, AppFontStyle.GOOGLE_SANS),
            navBarStyle = NavBarStyle.FLOATING_PILL,
            liquidAmbienceEnabled = prefs[Keys.LIQUID_AMBIENCE] ?: true,
            showLyricsPreviewCard = prefs[Keys.LYRICS_PREVIEW_CARD] ?: true,
            animatedCoversEnabled = prefs[Keys.ANIMATED_COVERS] ?: true,
            appLanguage = prefs.enumOrDefault(Keys.APP_LANGUAGE, AppLanguage.SYSTEM),
        )
    }

    suspend fun getServerConfig(): ServerConfig? = serverConfig.first()
    suspend fun getUserSettings(): UserSettings = userSettings.first()

    suspend fun saveServerConfig(config: ServerConfig) {
        val normalizedUrl = config.normalizedBaseUrl()
        val trimmedUser = config.username.trim()
        context.dataStore.edit { prefs ->
            prefs[Keys.SERVER_URL] = normalizedUrl
            prefs[Keys.USERNAME] = trimmedUser
            prefs[Keys.PASSWORD] = config.password
            prefs[Keys.LAST_SERVER_URL] = normalizedUrl
            prefs[Keys.LAST_USERNAME] = trimmedUser
        }
    }

    suspend fun getLastConnectionHint(): Pair<String, String> {
        val prefs = context.dataStore.data.first()
        val url = prefs[Keys.SERVER_URL]?.takeIf { it.isNotBlank() }
            ?: prefs[Keys.LAST_SERVER_URL].orEmpty()
        val user = prefs[Keys.USERNAME]?.takeIf { it.isNotBlank() }
            ?: prefs[Keys.LAST_USERNAME].orEmpty()
        return url to user
    }

    suspend fun clearServerConfig() {
        context.dataStore.edit { prefs ->
            prefs[Keys.SERVER_URL]?.takeIf { it.isNotBlank() }?.let { prefs[Keys.LAST_SERVER_URL] = it }
            prefs[Keys.USERNAME]?.takeIf { it.isNotBlank() }?.let { prefs[Keys.LAST_USERNAME] = it }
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

    suspend fun setNowPlayingStyle(style: NowPlayingStyle) {
        context.dataStore.edit { it[Keys.NOW_PLAYING_STYLE] = style.name }
    }

    suspend fun setSeekBarStyle(style: SeekBarStyle) {
        context.dataStore.edit { it[Keys.SEEK_BAR_STYLE] = style.name }
    }

    suspend fun setTrackRowStyle(style: TrackRowStyle) {
        context.dataStore.edit { it[Keys.TRACK_ROW_STYLE] = style.name }
    }

    suspend fun setFontStyle(style: AppFontStyle) {
        context.dataStore.edit { it[Keys.FONT_STYLE] = style.name }
    }

    suspend fun setNavBarStyle(style: NavBarStyle) {
        context.dataStore.edit { it[Keys.NAV_BAR_STYLE] = style.name }
    }

    suspend fun setLiquidAmbienceEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.LIQUID_AMBIENCE] = enabled }
    }

    suspend fun setShowLyricsPreviewCard(enabled: Boolean) {
        context.dataStore.edit { it[Keys.LYRICS_PREVIEW_CARD] = enabled }
    }

    suspend fun setAnimatedCoversEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ANIMATED_COVERS] = enabled }
    }

    suspend fun setAppLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.APP_LANGUAGE] = language.name }
    }

    suspend fun getSkippedUpdateTag(): String? =
        context.dataStore.data.first()[Keys.SKIPPED_UPDATE_TAG]

    suspend fun setSkippedUpdateTag(tag: String?) {
        context.dataStore.edit { prefs ->
            if (tag.isNullOrBlank()) prefs.remove(Keys.SKIPPED_UPDATE_TAG)
            else prefs[Keys.SKIPPED_UPDATE_TAG] = tag
        }
    }

    private inline fun <reified T : Enum<T>> Preferences.enumOrDefault(
        key: Preferences.Key<String>,
        default: T,
    ): T = this[key]?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: default
}
