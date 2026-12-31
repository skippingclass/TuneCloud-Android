package com.tunecloud.app.ui.screens.settings

import android.content.Context
import android.os.Build
import com.tunecloud.app.R
import com.tunecloud.app.domain.model.AppLanguage
import com.tunecloud.app.ui.theme.localizedLabel
import com.tunecloud.app.ui.theme.localizedResourcesFor
import com.tunecloud.app.ui.theme.tr
import dagger.hilt.android.qualifiers.ApplicationContext
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.ImageLoader
import com.tunecloud.app.data.update.AppUpdateManager
import com.tunecloud.app.data.update.AppUpdateState
import com.tunecloud.app.domain.model.AppFontStyle
import com.tunecloud.app.domain.model.NavBarStyle
import com.tunecloud.app.domain.model.NowPlayingStyle
import com.tunecloud.app.domain.model.ScanStatus
import com.tunecloud.app.domain.model.SeekBarStyle
import com.tunecloud.app.domain.model.ServerConfig
import com.tunecloud.app.domain.model.StreamQuality
import com.tunecloud.app.domain.model.ThemeMode
import com.tunecloud.app.domain.model.TrackRowStyle
import com.tunecloud.app.domain.model.UserSettings
import com.tunecloud.app.domain.repository.AuthRepository
import com.tunecloud.app.domain.repository.LibraryRepository
import com.tunecloud.app.domain.repository.SettingsRepository
import com.tunecloud.app.player.AudioCacheManager
import com.tunecloud.app.player.PlayerController
import com.tunecloud.app.ui.components.EditConnectionBottomSheet
import com.tunecloud.app.ui.components.clearMotionCoverCache
import com.tunecloud.app.ui.components.formatBytes
import com.tunecloud.app.ui.components.getMotionCoverCacheSizeBytes
import com.tunecloud.app.ui.theme.LocalHairlineBorder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

data class SettingsUiState(
    val settings: UserSettings = UserSettings(),
    val serverConfig: ServerConfig? = null,
    val audioCacheBytes: Long = 0L,
    val imageCacheBytes: Long = 0L,
    val scanStatus: ScanStatus = ScanStatus(scanning = false, count = 0),
    val statusMessage: String? = null,
    val isUpdatingConnection: Boolean = false,
    val connectionError: String? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val settingsRepository: SettingsRepository,
    private val authRepository: AuthRepository,
    private val libraryRepository: LibraryRepository,
    private val audioCacheManager: AudioCacheManager,
    private val imageLoader: ImageLoader,
    private val playerController: PlayerController,
    val updateManager: AppUpdateManager,
) : ViewModel() {

    private fun res() = localizedResourcesFor(appContext, _uiState.value.settings.appLanguage)

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect { s ->
                _uiState.update { it.copy(settings = s) }
            }
        }
        viewModelScope.launch {
            authRepository.serverConfig.collect { cfg ->
                _uiState.update { it.copy(serverConfig = cfg) }
            }
        }
        refreshCacheSizes()
        refreshScanStatus()
    }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    fun setUseDynamicWallpaperColors(enabled: Boolean) = viewModelScope.launch { settingsRepository.setUseDynamicWallpaperColors(enabled) }
    fun setStreamQuality(quality: StreamQuality) = viewModelScope.launch { settingsRepository.setStreamQuality(quality) }
    fun setAudioCacheMaxMb(mb: Int) = viewModelScope.launch { settingsRepository.setAudioCacheMaxMb(mb) }

    // Design Lab actions
    fun setNowPlayingStyle(style: NowPlayingStyle) = viewModelScope.launch { settingsRepository.setNowPlayingStyle(style) }
    fun setSeekBarStyle(style: SeekBarStyle) = viewModelScope.launch { settingsRepository.setSeekBarStyle(style) }
    fun setTrackRowStyle(style: TrackRowStyle) = viewModelScope.launch { settingsRepository.setTrackRowStyle(style) }
    fun setFontStyle(style: AppFontStyle) = viewModelScope.launch { settingsRepository.setFontStyle(style) }
    fun setNavBarStyle(style: NavBarStyle) = viewModelScope.launch { settingsRepository.setNavBarStyle(style) }
    fun setLiquidAmbienceEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepository.setLiquidAmbienceEnabled(enabled) }
    fun setShowLyricsPreviewCard(enabled: Boolean) = viewModelScope.launch { settingsRepository.setShowLyricsPreviewCard(enabled) }
    fun setAnimatedCoversEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepository.setAnimatedCoversEnabled(enabled) }
    fun setAppLanguage(language: AppLanguage) = viewModelScope.launch { settingsRepository.setAppLanguage(language) }

    fun clearAudioCache() {
        viewModelScope.launch {
            audioCacheManager.clearCache()
            refreshCacheSizes()
            _uiState.update { it.copy(statusMessage = res().getString(R.string.settings_status_audio_cleared)) }
        }
    }

    fun clearImageCache() {
        viewModelScope.launch(Dispatchers.IO) {
            imageLoader.memoryCache?.clear()
            imageLoader.diskCache?.clear()
            clearMotionCoverCache(appContext)
            refreshCacheSizes()
            _uiState.update { it.copy(statusMessage = res().getString(R.string.settings_status_images_cleared)) }
        }
    }

    fun startLibraryScan() {
        viewModelScope.launch {
            libraryRepository.startScan().fold(
                onSuccess = { status ->
                    _uiState.update {
                        it.copy(
                            scanStatus = status,
                            statusMessage = res().getString(R.string.settings_status_scan_started),
                        )
                    }
                    pollScanUntilDone()
                },
                onFailure = { e ->
                    _uiState.update {
                        it.copy(statusMessage = res().getString(R.string.settings_status_scan_error, e.message.orEmpty()))
                    }
                },
            )
        }
    }

    fun logout(onLoggedOut: () -> Unit) {
        viewModelScope.launch {
            playerController.stopAndClear()
            authRepository.logout()
            onLoggedOut()
        }
    }

    fun clearConnectionError() {
        _uiState.update { it.copy(connectionError = null) }
    }

    fun updateConnection(config: ServerConfig, verify: Boolean, onUpdated: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingConnection = true, connectionError = null) }
            if (verify) {
                authRepository.login(config).fold(
                    onSuccess = {
                        _uiState.update {
                            it.copy(
                                isUpdatingConnection = false,
                                statusMessage = res().getString(R.string.settings_status_connection_updated),
                            )
                        }
                        onUpdated()
                        refreshScanStatus()
                    },
                    onFailure = { e ->
                        _uiState.update {
                            it.copy(
                                isUpdatingConnection = false,
                                connectionError = e.message ?: res().getString(R.string.login_connect_failed),
                            )
                        }
                    },
                )
            } else {
                authRepository.saveServerConfigDirect(config)
                _uiState.update {
                    it.copy(
                        isUpdatingConnection = false,
                        statusMessage = res().getString(R.string.settings_status_connection_updated),
                    )
                }
                onUpdated()
            }
        }
    }

    private fun refreshCacheSizes() {
        viewModelScope.launch(Dispatchers.IO) {
            val audioBytes = audioCacheManager.getCacheSizeBytes()
            val imageBytes = (imageLoader.diskCache?.size ?: 0L) + getMotionCoverCacheSizeBytes(appContext)
            _uiState.update { it.copy(audioCacheBytes = audioBytes, imageCacheBytes = imageBytes) }
        }
    }

    private fun refreshScanStatus() {
        viewModelScope.launch {
            libraryRepository.getScanStatus().onSuccess { st ->
                _uiState.update { it.copy(scanStatus = st) }
                if (st.scanning) pollScanUntilDone()
            }
        }
    }

    private fun pollScanUntilDone() {
        viewModelScope.launch {
            repeat(60) {
                delay(2_000L)
                val status = libraryRepository.getScanStatus().getOrNull() ?: return@launch
                _uiState.update { it.copy(scanStatus = status) }
                if (!status.scanning) {
                    _uiState.update {
                        it.copy(statusMessage = res().getString(R.string.settings_status_scan_done, status.count))
                    }
                    return@launch
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Suppress("DEPRECATION")
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onLoggedOut: () -> Unit,
    bottomContentPadding: PaddingValues,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val updateState by viewModel.updateManager.state.collectAsStateWithLifecycle()
    val s = state.settings
    var showEditConnectionSheet by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr(R.string.common_back))
                }
                Spacer(Modifier.width(4.dp))
                Text(tr(R.string.settings_title), style = MaterialTheme.typography.headlineMedium)
            }
        }

        state.statusMessage?.let { msg ->
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(0.8.dp, LocalHairlineBorder.current),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        }

        // --- Player & Interface Customization ---
        item {
            SettingsCard(
                title = tr(R.string.settings_section_player),
                icon = Icons.Rounded.AutoAwesome,
            ) {
                DesignSectionLabel(tr(R.string.settings_language))
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppLanguage.entries.forEach { lang ->
                        DesignChoicePill(
                            label = lang.localizedLabel(),
                            selected = s.appLanguage == lang,
                            onClick = { viewModel.setAppLanguage(lang) },
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                DesignSectionLabel(tr(R.string.settings_seekbar_style))
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SeekBarStyle.entries.forEach { style ->
                        DesignChoicePill(
                            label = style.localizedLabel(),
                            selected = s.seekBarStyle == style,
                            onClick = { viewModel.setSeekBarStyle(style) },
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                DesignSectionLabel(tr(R.string.settings_font))
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppFontStyle.entries.forEach { font ->
                        DesignChoicePill(
                            label = font.localizedLabel(),
                            selected = s.fontStyle == font,
                            onClick = { viewModel.setFontStyle(font) },
                        )
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                DesignSwitchRow(
                    title = tr(R.string.settings_ambient_title),
                    subtitle = tr(R.string.settings_ambient_subtitle),
                    checked = s.liquidAmbienceEnabled,
                    onCheckedChange = viewModel::setLiquidAmbienceEnabled,
                )
                Spacer(Modifier.height(8.dp))
                DesignSwitchRow(
                    title = tr(R.string.settings_lyrics_card_title),
                    subtitle = tr(R.string.settings_lyrics_card_subtitle),
                    checked = s.showLyricsPreviewCard,
                    onCheckedChange = viewModel::setShowLyricsPreviewCard,
                )
                Spacer(Modifier.height(8.dp))
                DesignSwitchRow(
                    title = tr(R.string.settings_animated_covers_title),
                    subtitle = tr(R.string.settings_animated_covers_subtitle),
                    checked = s.animatedCoversEnabled,
                    onCheckedChange = viewModel::setAnimatedCoversEnabled,
                )
            }
        }

        // Theme & Material You
        item {
            SettingsCard(
                title = tr(R.string.settings_section_theme),
                icon = Icons.Rounded.Palette,
            ) {
                ThemeMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.setThemeMode(mode) }
                            .padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = s.themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(mode.localizedLabel(), style = MaterialTheme.typography.bodyLarge)
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    DesignSwitchRow(
                        title = tr(R.string.settings_dynamic_colors_title),
                        subtitle = tr(R.string.settings_dynamic_colors_subtitle),
                        checked = s.useDynamicWallpaperColors,
                        onCheckedChange = viewModel::setUseDynamicWallpaperColors,
                    )
                }
            }
        }

        // Stream quality — Material 3 Expressive stepped bitrate slider
        item {
            val haptic = LocalHapticFeedback.current
            val orderedQualities = remember {
                listOf(
                    StreamQuality.OPUS_128,
                    StreamQuality.MP3_192,
                    StreamQuality.OPUS_192,
                    StreamQuality.AAC_256,
                    StreamQuality.MP3_320,
                    StreamQuality.ORIGINAL,
                )
            }
            val currentIdx = orderedQualities.indexOf(s.streamQuality).coerceAtLeast(0)
            val isLossless = s.streamQuality == StreamQuality.ORIGINAL

            SettingsCard(
                title = tr(R.string.settings_section_quality),
                icon = Icons.Rounded.HighQuality,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = s.streamQuality.localizedLabel(),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (isLossless) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp),
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isLossless) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = BorderStroke(
                            0.7.dp,
                            if (isLossless) MaterialTheme.colorScheme.primary.copy(alpha = 0.36f) else LocalHairlineBorder.current,
                        ),
                    ) {
                        Text(
                            text = if (isLossless) "FLAC" else s.streamQuality.shortLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (isLossless) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Slider(
                    value = currentIdx.toFloat(),
                    onValueChange = { raw ->
                        val nextIdx = raw.roundToInt().coerceIn(0, orderedQualities.lastIndex)
                        if (nextIdx != currentIdx) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.setStreamQuality(orderedQualities[nextIdx])
                        }
                    },
                    valueRange = 0f..orderedQualities.lastIndex.toFloat(),
                    steps = orderedQualities.size - 2,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val stopLabels = listOf("128k", "192k", "Opus", "256k", "320k", "Orig")
                    orderedQualities.forEachIndexed { idx, quality ->
                        val active = idx == currentIdx
                        Text(
                            text = stopLabels[idx],
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (active) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                            },
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.setStreamQuality(quality)
                                }
                                .padding(horizontal = 2.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }

        // Cache management
        item {
            var sliderMb by remember(s.audioCacheMaxMb) { mutableFloatStateOf(s.audioCacheMaxMb.toFloat()) }
            val snappedMb = ((sliderMb / 64f).roundToInt() * 64).coerceIn(128, 2048)

            SettingsCard(
                title = tr(R.string.settings_section_cache),
                icon = Icons.Rounded.CleaningServices,
            ) {
                Text(
                    text = tr(R.string.settings_audio_cache_limit, snappedMb),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = sliderMb,
                    onValueChange = { sliderMb = it },
                    onValueChangeFinished = {
                        viewModel.setAudioCacheMaxMb(snappedMb)
                    },
                    valueRange = 128f..2048f,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        onClick = viewModel::clearAudioCache,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(tr(R.string.settings_clear_audio, formatBytes(state.audioCacheBytes)))
                    }
                    FilledTonalButton(
                        onClick = viewModel::clearImageCache,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(tr(R.string.settings_clear_images, formatBytes(state.imageCacheBytes)))
                    }
                }
            }
        }

        // Server & Rescan
        item {
            SettingsCard(
                title = tr(R.string.settings_section_server),
                icon = Icons.Rounded.Dns,
            ) {
                state.serverConfig?.let { cfg ->
                    Text(cfg.baseUrl, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = tr(R.string.settings_server_user, cfg.username),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(12.dp))
                FilledTonalButton(
                    onClick = {
                        viewModel.clearConnectionError()
                        showEditConnectionSheet = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr(R.string.settings_edit_connection))
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = viewModel::startLibraryScan,
                    enabled = !state.scanStatus.scanning,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (state.scanStatus.scanning) {
                        LoadingIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(tr(R.string.settings_scanning, state.scanStatus.count))
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(tr(R.string.settings_rescan))
                    }
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.logout(onLoggedOut) },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(tr(R.string.settings_logout))
                }
            }
        }

        // App Updates (GitHub Releases OTA)
        item {
            SettingsCard(
                title = tr(R.string.update_section_title),
                icon = Icons.Rounded.SystemUpdate,
            ) {
                Text(
                    text = tr(R.string.update_current_version, viewModel.updateManager.currentVersionDisplay),
                    style = MaterialTheme.typography.titleSmall,
                )
                val statusHint = when (val st = updateState) {
                    is AppUpdateState.Checking -> tr(R.string.update_checking)
                    is AppUpdateState.UpToDate -> tr(R.string.update_up_to_date)
                    is AppUpdateState.Available -> "${tr(R.string.update_available_title)} · ${st.release.tagName}"
                    is AppUpdateState.ReadyToInstall -> "${tr(R.string.update_install_now)} · ${st.release.tagName}"
                    is AppUpdateState.Downloading -> "${(st.progress * 100).toInt()}%"
                    is AppUpdateState.Error -> st.message
                    AppUpdateState.Idle -> null
                }
                if (statusHint != null) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = statusHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (updateState is AppUpdateState.Error) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    )
                }
                Spacer(Modifier.height(12.dp))
                FilledTonalButton(
                    onClick = {
                        when (updateState) {
                            is AppUpdateState.Available,
                            is AppUpdateState.Downloading,
                            is AppUpdateState.ReadyToInstall -> viewModel.updateManager.openUpdateSheet()
                            else -> viewModel.updateManager.checkForUpdates(manual = true)
                        }
                    },
                    enabled = updateState !is AppUpdateState.Checking,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (updateState is AppUpdateState.Checking) {
                        LoadingIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(tr(R.string.update_checking))
                    } else {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when (updateState) {
                                is AppUpdateState.Available,
                                is AppUpdateState.Downloading,
                                is AppUpdateState.ReadyToInstall -> tr(R.string.update_available_title)
                                else -> tr(R.string.update_check_now)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showEditConnectionSheet) {
        EditConnectionBottomSheet(
            initialConfig = state.serverConfig,
            isSaving = state.isUpdatingConnection,
            error = state.connectionError,
            onVerifyAndSave = { cfg ->
                viewModel.updateConnection(cfg, verify = true) {
                    showEditConnectionSheet = false
                }
            },
            onSaveWithoutCheck = { cfg ->
                viewModel.updateConnection(cfg, verify = false) {
                    showEditConnectionSheet = false
                }
            },
            onDismiss = { showEditConnectionSheet = false },
        )
    }
}

@Composable
private fun DesignSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun DesignChoicePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (selected) null else BorderStroke(0.8.dp, LocalHairlineBorder.current),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun DesignSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    subtitle: String? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.8.dp, LocalHairlineBorder.current),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            content()
        }
    }
}
