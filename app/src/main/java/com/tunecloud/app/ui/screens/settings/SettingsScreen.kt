package com.tunecloud.app.ui.screens.settings

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.ImageLoader
import com.tunecloud.app.domain.model.ScanStatus
import com.tunecloud.app.domain.model.ServerConfig
import com.tunecloud.app.domain.model.StreamQuality
import com.tunecloud.app.domain.model.ThemeMode
import com.tunecloud.app.domain.model.UserSettings
import com.tunecloud.app.domain.repository.AuthRepository
import com.tunecloud.app.domain.repository.LibraryRepository
import com.tunecloud.app.domain.repository.SettingsRepository
import com.tunecloud.app.player.AudioCacheManager
import com.tunecloud.app.player.PlayerController
import com.tunecloud.app.ui.components.formatBytes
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
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val authRepository: AuthRepository,
    private val libraryRepository: LibraryRepository,
    private val audioCacheManager: AudioCacheManager,
    private val imageLoader: ImageLoader,
    private val playerController: PlayerController,
) : ViewModel() {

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

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch {
        settingsRepository.setThemeMode(mode)
    }

    fun setUseDynamicWallpaperColors(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setUseDynamicWallpaperColors(enabled)
    }

    fun setStreamQuality(quality: StreamQuality) = viewModelScope.launch {
        settingsRepository.setStreamQuality(quality)
    }

    fun setAudioCacheMaxMb(mb: Int) = viewModelScope.launch {
        settingsRepository.setAudioCacheMaxMb(mb)
    }

    fun clearAudioCache() {
        viewModelScope.launch {
            audioCacheManager.clearCache()
            refreshCacheSizes()
            _uiState.update { it.copy(statusMessage = "Аудио-кэш очищен") }
        }
    }

    fun clearImageCache() {
        viewModelScope.launch(Dispatchers.IO) {
            imageLoader.memoryCache?.clear()
            imageLoader.diskCache?.clear()
            refreshCacheSizes()
            _uiState.update { it.copy(statusMessage = "Кэш обложек очищен") }
        }
    }

    fun startLibraryScan() {
        viewModelScope.launch {
            libraryRepository.startScan().fold(
                onSuccess = { status ->
                    _uiState.update {
                        it.copy(
                            scanStatus = status,
                            statusMessage = "Рескан библиотеки запущен",
                        )
                    }
                    pollScanUntilDone()
                },
                onFailure = { e ->
                    _uiState.update { it.copy(statusMessage = "Ошибка рескана: ${e.message}") }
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

    private fun refreshCacheSizes() {
        viewModelScope.launch(Dispatchers.IO) {
            val audioBytes = audioCacheManager.getCacheSizeBytes()
            val imageBytes = imageLoader.diskCache?.size ?: 0L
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
                        it.copy(statusMessage = "Рескан завершён · проиндексировано треков: ${status.count}")
                    }
                    return@launch
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onLoggedOut: () -> Unit,
    bottomContentPadding: PaddingValues,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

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
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                }
                Spacer(Modifier.width(4.dp))
                Text("Настройки", style = MaterialTheme.typography.headlineMedium)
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

        item {
            SettingsCard(
                title = "Качество стрима и транскодинг",
                icon = Icons.Rounded.HighQuality,
            ) {
                StreamQuality.entries.forEach { quality ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.setStreamQuality(quality) }
                            .padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = state.settings.streamQuality == quality,
                            onClick = { viewModel.setStreamQuality(quality) },
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(quality.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }

        item {
            SettingsCard(
                title = "Оформление",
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
                            selected = state.settings.themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(mode.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Цвета Material You от обоев", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Без этой опции интерфейс мягко окрашивается в тон обложки",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = state.settings.useDynamicWallpaperColors,
                            onCheckedChange = viewModel::setUseDynamicWallpaperColors,
                        )
                    }
                }
            }
        }

        item {
            SettingsCard(
                title = "Кэш и хранилище",
                icon = Icons.Rounded.CleaningServices,
            ) {
                Text(
                    text = "Лимит аудио-кэша (LRU): ${state.settings.audioCacheMaxMb} MB",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = state.settings.audioCacheMaxMb.toFloat(),
                    onValueChange = { viewModel.setAudioCacheMaxMb((it / 64f).roundToInt() * 64) },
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
                        Text("Аудио (${formatBytes(state.audioCacheBytes)})")
                    }
                    FilledTonalButton(
                        onClick = viewModel::clearImageCache,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Обложки (${formatBytes(state.imageCacheBytes)})")
                    }
                }
            }
        }

        item {
            SettingsCard(
                title = "Сервер TuneCloud",
                icon = Icons.Rounded.Dns,
            ) {
                state.serverConfig?.let { cfg ->
                    Text(cfg.baseUrl, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Пользователь: ${cfg.username}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(12.dp))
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
                        Text("Сканирование (${state.scanStatus.count})...")
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Рескан библиотеки (startScan)")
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
                    Text("Выйти с сервера")
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}
