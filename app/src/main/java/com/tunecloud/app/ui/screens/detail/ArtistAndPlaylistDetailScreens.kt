package com.tunecloud.app.ui.screens.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tunecloud.app.domain.model.Artist
import com.tunecloud.app.domain.model.Playlist
import com.tunecloud.app.domain.model.Song
import com.tunecloud.app.domain.repository.AuthRepository
import com.tunecloud.app.domain.repository.LibraryRepository
import com.tunecloud.app.player.PlayerController
import com.tunecloud.app.ui.components.AlbumCard
import com.tunecloud.app.ui.components.ArtworkFallback
import com.tunecloud.app.ui.components.CoverArtwork
import com.tunecloud.app.ui.components.ExpressiveLoader
import com.tunecloud.app.ui.components.HeartBurstButton
import com.tunecloud.app.ui.components.SongActionsBottomSheet
import com.tunecloud.app.ui.components.SongListRow
import com.tunecloud.app.ui.components.formatDurationSec
import com.tunecloud.app.ui.theme.LocalHairlineBorder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

// --- Artist Detail ---

data class ArtistDetailUiState(
    val isLoading: Boolean = true,
    val artist: Artist? = null,
    val error: String? = null,
)

@HiltViewModel
class ArtistDetailViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ArtistDetailUiState())
    val uiState: StateFlow<ArtistDetailUiState> = _uiState.asStateFlow()

    fun coverUrl(id: String?, size: Int = 500): String? = authRepository.buildCoverArtUrl(id, size)

    fun load(artistId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            libraryRepository.getArtist(artistId).fold(
                onSuccess = { artist -> _uiState.update { it.copy(artist = artist, isLoading = false) } },
                onFailure = { e -> _uiState.update { it.copy(isLoading = false, error = e.message) } },
            )
        }
    }

    fun toggleStar() {
        val artist = _uiState.value.artist ?: return
        val next = !artist.starred
        _uiState.update { it.copy(artist = artist.copy(starred = next)) }
        viewModelScope.launch {
            libraryRepository.toggleStar(artistId = artist.id, currentlyStarred = artist.starred)
        }
    }
}

@Composable
fun ArtistDetailScreen(
    artistId: String,
    onBack: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    bottomContentPadding: PaddingValues,
    viewModel: ArtistDetailViewModel = hiltViewModel(),
) {
    LaunchedEffect(artistId) { viewModel.load(artistId) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    if (state.isLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            ExpressiveLoader()
        }
        return
    }

    val artist = state.artist
    if (artist == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(state.error ?: "Артист не найден")
        }
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(
            start = 14.dp,
            end = 14.dp,
            top = 4.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 24.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(2) }) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                    HeartBurstButton(
                        starred = artist.starred,
                        onToggle = viewModel::toggleStar,
                    )
                }
                Surface(
                    shape = CircleShape,
                    border = BorderStroke(1.dp, LocalHairlineBorder.current),
                ) {
                    CoverArtwork(
                        coverArtId = artist.coverArtId,
                        coverArtUrl = viewModel.coverUrl(artist.coverArtId, 500),
                        contentDescription = artist.name,
                        shape = CircleShape,
                        fallback = ArtworkFallback.ARTIST,
                        modifier = Modifier.size(132.dp),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = artist.name,
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "${artist.albums.size} альбомов",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
            }
        }

        items(artist.albums, key = { it.id }) { album ->
            AlbumCard(
                album = album,
                coverUrl = viewModel.coverUrl(album.coverArtId, 500),
                onClick = { onOpenAlbum(album.id) },
            )
        }
    }
}

// --- Playlist Detail ---

data class PlaylistDetailUiState(
    val isLoading: Boolean = true,
    val playlist: Playlist? = null,
    val error: String? = null,
)

@HiltViewModel
class PlaylistDetailViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val authRepository: AuthRepository,
    val playerController: PlayerController,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlaylistDetailUiState())
    val uiState: StateFlow<PlaylistDetailUiState> = _uiState.asStateFlow()

    fun coverUrl(id: String?, size: Int = 500): String? = authRepository.buildCoverArtUrl(id, size)

    fun load(playlistId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            libraryRepository.getPlaylist(playlistId).fold(
                onSuccess = { pl -> _uiState.update { it.copy(playlist = pl, isLoading = false) } },
                onFailure = { e -> _uiState.update { it.copy(isLoading = false, error = e.message) } },
            )
        }
    }

    fun rename(newName: String) {
        val pl = _uiState.value.playlist ?: return
        if (newName.isBlank()) return
        viewModelScope.launch {
            libraryRepository.renamePlaylist(pl.id, newName).onSuccess {
                _uiState.update { it.copy(playlist = pl.copy(name = newName.trim())) }
            }
        }
    }

    fun removeTrackAt(index: Int) {
        val pl = _uiState.value.playlist ?: return
        viewModelScope.launch {
            libraryRepository.removeSongFromPlaylist(pl.id, index).onSuccess {
                load(pl.id)
            }
        }
    }

    fun toggleSongStar(song: Song) {
        val next = !song.starred
        _uiState.update { st ->
            st.copy(
                playlist = st.playlist?.copy(
                    songs = st.playlist.songs.map { if (it.id == song.id) it.copy(starred = next) else it }
                )
            )
        }
        playerController.updateSongStarState(song.id, next)
        viewModelScope.launch {
            libraryRepository.toggleStar(songId = song.id, currentlyStarred = song.starred)
        }
    }
}

@Composable
fun PlaylistDetailScreen(
    playlistId: String,
    onBack: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    bottomContentPadding: PaddingValues,
    viewModel: PlaylistDetailViewModel = hiltViewModel(),
) {
    LaunchedEffect(playlistId) { viewModel.load(playlistId) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val playback by viewModel.playerController.state.collectAsStateWithLifecycle()
    var activeSongMenu by remember { mutableStateOf<Song?>(null) }
    var showRenameDialog by remember { mutableStateOf(false) }

    if (state.isLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            ExpressiveLoader()
        }
        return
    }

    val playlist = state.playlist
    if (playlist == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(state.error ?: "Плейлист не найден")
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(
            bottom = bottomContentPadding.calculateBottomPadding() + 24.dp,
        ),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "pl_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                    IconButton(onClick = { showRenameDialog = true }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Переименовать")
                    }
                }
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(0.8.dp, LocalHairlineBorder.current),
                ) {
                    CoverArtwork(
                        coverArtId = playlist.coverArtId ?: playlist.songs.firstOrNull()?.coverArtId,
                        coverArtUrl = viewModel.coverUrl(
                            playlist.coverArtId ?: playlist.songs.firstOrNull()?.coverArtId,
                            600,
                        ),
                        contentDescription = playlist.name,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.size(180.dp),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(playlist.name, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                Text(
                    text = "${playlist.songs.size} треков · ${formatDurationSec(playlist.durationSec)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { viewModel.playerController.playSongs(playlist.songs, 0) },
                        enabled = playlist.songs.isNotEmpty(),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Играть")
                    }
                    Surface(
                        onClick = { viewModel.playerController.playSongs(playlist.songs, 0, shuffle = true) },
                        enabled = playlist.songs.isNotEmpty(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(0.8.dp, LocalHairlineBorder.current),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Перемешать", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }

        itemsIndexed(playlist.songs, key = { idx, s -> "${s.id}_$idx" }) { index, song ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 14.dp),
            ) {
                SongListRow(
                    song = song,
                    coverUrl = viewModel.coverUrl(song.coverArtId, 200),
                    isCurrent = playback.currentSong?.id == song.id,
                    isPlaying = playback.isPlaying,
                    onClick = { viewModel.playerController.playSongs(playlist.songs, index) },
                    onMoreClick = { activeSongMenu = song },
                    onToggleStar = { viewModel.toggleSongStar(song) },
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { viewModel.removeTrackAt(index) }) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = "Убрать из плейлиста",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    activeSongMenu?.let { song ->
        SongActionsBottomSheet(
            song = song,
            coverUrl = viewModel.coverUrl(song.coverArtId, 240),
            onDismiss = { activeSongMenu = null },
            onPlayNext = { viewModel.playerController.playNext(song) },
            onAddToQueue = { viewModel.playerController.addToQueue(song) },
            onToggleStar = { viewModel.toggleSongStar(song) },
            onAddToPlaylist = {},
            onOpenAlbum = song.albumId?.let { id -> { onOpenAlbum(id) } },
            onOpenArtist = song.artistId?.let { id -> { onOpenArtist(id) } },
        )
    }

    if (showRenameDialog) {
        var name by remember(playlist.name) { mutableStateOf(playlist.name) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Переименовать плейлист") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.rename(name)
                        showRenameDialog = false
                    },
                    enabled = name.isNotBlank(),
                ) { Text("Сохранить") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Отмена") }
            },
        )
    }
}
