package com.tunecloud.app.data.repository

import com.tunecloud.app.data.local.AppPreferences
import com.tunecloud.app.domain.model.AppFontStyle
import com.tunecloud.app.domain.model.AppLanguage
import com.tunecloud.app.domain.model.GridDensity
import com.tunecloud.app.domain.model.NavBarStyle
import com.tunecloud.app.domain.model.NowPlayingStyle
import com.tunecloud.app.domain.model.SeekBarStyle
import com.tunecloud.app.domain.model.StreamQuality
import com.tunecloud.app.domain.model.ThemeMode
import com.tunecloud.app.domain.model.TrackRowStyle
import com.tunecloud.app.domain.model.UserSettings
import com.tunecloud.app.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val preferences: AppPreferences,
) : SettingsRepository {

    override val settings: Flow<UserSettings> = preferences.userSettings

    override suspend fun getSettings(): UserSettings = preferences.getUserSettings()

    override suspend fun setThemeMode(mode: ThemeMode) = preferences.setThemeMode(mode)

    override suspend fun setUseDynamicWallpaperColors(enabled: Boolean) =
        preferences.setUseDynamicWallpaperColors(enabled)

    override suspend fun setStreamQuality(quality: StreamQuality) =
        preferences.setStreamQuality(quality)

    override suspend fun setAudioCacheMaxMb(maxMb: Int) =
        preferences.setAudioCacheMaxMb(maxMb)

    override suspend fun setGridDensity(density: GridDensity) =
        preferences.setGridDensity(density)

    override suspend fun setNowPlayingStyle(style: NowPlayingStyle) =
        preferences.setNowPlayingStyle(style)

    override suspend fun setSeekBarStyle(style: SeekBarStyle) =
        preferences.setSeekBarStyle(style)

    override suspend fun setTrackRowStyle(style: TrackRowStyle) =
        preferences.setTrackRowStyle(style)

    override suspend fun setFontStyle(style: AppFontStyle) =
        preferences.setFontStyle(style)

    override suspend fun setNavBarStyle(style: NavBarStyle) =
        preferences.setNavBarStyle(style)

    override suspend fun setLiquidAmbienceEnabled(enabled: Boolean) =
        preferences.setLiquidAmbienceEnabled(enabled)

    override suspend fun setShowLyricsPreviewCard(enabled: Boolean) =
        preferences.setShowLyricsPreviewCard(enabled)

    override suspend fun setAnimatedCoversEnabled(enabled: Boolean) =
        preferences.setAnimatedCoversEnabled(enabled)

    override suspend fun setAppLanguage(language: AppLanguage) =
        preferences.setAppLanguage(language)
}
