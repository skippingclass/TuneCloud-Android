package com.tunecloud.app.ui.screens.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.ViewModule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tunecloud.app.domain.model.Album
import com.tunecloud.app.domain.model.AlbumListType
import com.tunecloud.app.domain.model.Artist
import com.tunecloud.app.domain.model.GridDensity
import com.tunecloud.app.domain.model.Playlist
import com.tunecloud.app.domain.model.Song
import com.tunecloud.app.domain.repository.AuthRepository
import com.tunecloud.app.domain.repository.LibraryRepository
import com.tunecloud.app.domain.repository.SettingsRepository
import com.tunecloud.app.player.PlayerController
import com.tunecloud.app.ui.components.AddToPlaylistDialog
import com.tunecloud.app.ui.components.AlbumCard
import com.tunecloud.app.ui.components.ArtistRow
import com.tunecloud.app.ui.components.CoverArtwork
import com.tunecloud.app.ui.components.ExpressiveLoader
import com.tunecloud.app.ui.components.SongActionsBottomSheet
import com.tunecloud.app.ui.components.SongListRow
import com.tunecloud.app.ui.components.expressiveClickable
import com.tunecloud.app.ui.components.formatDurationSec
import com.tunecloud.app.ui.theme.LocalHairlineBorder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class LibraryTab(val label: String) {
    ALBUMS("Альбомы"),
    ARTISTS("Артисты"),
    SONGS("Треки"),
    PLAYLISTS("Плейлисты"),
}

data class LibraryUiState(
    val selectedTab: LibraryTab = LibraryTab.ALBUMS,
    val albumSort: AlbumListType = AlbumListType.ALPHABETICAL_BY_NAME,
    val gridDensity: GridDensity = GridDensity.STANDARD,
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val songs: List<Song> = emptyList(),
    val showStarredSongsOnly: Boolean = false,
    val playlists: List<Playlist> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val authRepository: AuthRepository,
    private val settingsRepository: SettingsRepository,
    val playerController: PlayerController,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                _uiState.update { it.copy(gridDensity = settings.gridDensity) }
            }
        }
        loadAlbums()
        loadPlaylists()
    }

    fun coverUrl(id: String?, size: Int = 480): String? = authRepository.buildCoverArtUrl(id, size)

    fun selectTab(tab: LibraryTab) {
        _uiState.update { it.copy(selectedTab = tab) }
        when (tab) {
            LibraryTab.ALBUMS -> if (_uiState.value.albums.isEmpty()) loadAlbums()
            LibraryTab.ARTISTS -> if (_uiState.value.artists.isEmpty()) loadArtists()
            LibraryTab.SONGS -> if (_uiState.value.songs.isEmpty()) loadSongs()
            LibraryTab.PLAYLISTS -> loadPlaylists()
        }
    }

    fun selectAlbumSort(sort: AlbumListType) {
        _uiState.update { it.copy(albumSort = sort) }
        loadAlbums(sort)
    }

    fun toggleGridDensity() {
        val next = if (_uiState.value.gridDensity == GridDensity.STANDARD) {
            GridDensity.COMPACT
        } else {
            GridDensity.STANDARD
        }
        viewModelScope.launch { settingsRepository.setGridDensity(next) }
    }

    fun toggleStarredSongsFilter(starredOnly: Boolean) {
        _uiState.update { it.copy(showStarredSongsOnly = starredOnly) }
        loadSongs(starredOnly)
    }

    fun loadAlbums(sort: AlbumListType = _uiState.value.albumSort) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            libraryRepository.getAlbumList(sort, size = 120).fold(
                onSuccess = { list -> _uiState.update { it.copy(albums = list, isLoading = false) } },
                onFailure = { e -> _uiState.update { it.copy(isLoading = false, error = e.message) } },
            )
        }
    }

    fun loadArtists() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            libraryRepository.getArtists().fold(
                onSuccess = { list -> _uiState.update { it.copy(artists = list, isLoading = false) } },
                onFailure = { e -> _uiState.update { it.copy(isLoading = false, error = e.message) } },
            )
        }
    }

    fun loadSongs(starredOnly: Boolean = _uiState.value.showStarredSongsOnly) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val result = if (starredOnly) {
                libraryRepository.getStarred().map { it.songs }
            } else {
                libraryRepository.getRandomSongs(size = 80)
            }
            result.fold(
                onSuccess = { list -> _uiState.update { it.copy(songs = list, isLoading = false) } },
                onFailure = { e -> _uiState.update { it.copy(isLoading = false, error = e.message) } },
            )
        }
    }

    fun loadPlaylists() {
        viewModelScope.launch {
            libraryRepository.getPlaylists().onSuccess { list ->
                _uiState.update { it.copy(playlists = list) }
            }
        }
    }

    fun createPlaylist(name: String, songIds: List<String> = emptyList()) {
        if (name.isBlank()) return
        viewModelScope.launch {
            libraryRepository.createPlaylist(name, songIds).onSuccess {
                loadPlaylists()
            }
        }
    }

    fun addSongToPlaylist(playlistId: String, songId: String) {
        viewModelScope.launch {
            libraryRepository.addSongsToPlaylist(playlistId, listOf(songId)).onSuccess {
                loadPlaylists()
            }
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            libraryRepository.deletePlaylist(playlistId).onSuccess {
                loadPlaylists()
            }
        }
    }

    fun toggleSongStar(song: Song) {
        val next = !song.starred
        _uiState.update { st ->
            st.copy(songs = st.songs.map { if (it.id == song.id) it.copy(starred = next) else it })
        }
        playerController.updateSongStarState(song.id, next)
        viewModelScope.launch {
            libraryRepository.toggleStar(songId = song.id, currentlyStarred = song.starred)
        }
    }
}

@Composable
fun LibraryScreen(
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    bottomContentPadding: PaddingValues,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playerController.state.collectAsStateWithLifecycle()
    val hairline = LocalHairlineBorder.current
    var activeSongMenu by remember { mutableStateOf<Song?>(null) }
    var songForPlaylistDialog by remember { mutableStateOf<Song?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Библиотека",
                    style = MaterialTheme.typography.headlineLarge,
                )
                if (state.selectedTab == LibraryTab.ALBUMS) {
                    Surface(
                        onClick = viewModel::toggleGridDensity,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(0.8.dp, hairline),
                        modifier = Modifier.size(38.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (state.gridDensity == GridDensity.STANDARD) {
                                    Icons.Rounded.ViewModule
                                } else {
                                    Icons.Rounded.GridView
                                },
                                contentDescription = "Плотность сетки",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                LibraryTab.entries.forEachIndexed { index, tab ->
                    SegmentedButton(
                        selected = state.selectedTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = LibraryTab.entries.size,
                        ),
                        label = {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            if (state.isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ExpressiveLoader()
                }
            } else {
                AnimatedContent(
                    targetState = state.selectedTab,
                    transitionSpec = {
                        val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                        (slideInHorizontally(
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            initialOffsetX = { dir * (it / 6) },
                        ) + fadeIn()) togetherWith
                            (slideOutHorizontally(
                                animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                targetOffsetX = { -dir * (it / 6) },
                            ) + fadeOut())
                    },
                    label = "libraryTabContent",
                    modifier = Modifier.fillMaxSize(),
                ) { activeTab ->
                    when (activeTab) {
                        LibraryTab.ALBUMS -> {
                            Column(Modifier.fillMaxSize()) {
                                val sortOptions = listOf(
                                    AlbumListType.ALPHABETICAL_BY_NAME,
                                    AlbumListType.ALPHABETICAL_BY_ARTIST,
                                    AlbumListType.NEWEST,
                                    AlbumListType.RECENT,
                                    AlbumListType.RANDOM,
                                    AlbumListType.STARRED,
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(sortOptions) { sort ->
                                        FilterChip(
                                            selected = state.albumSort == sort,
                                            onClick = { viewModel.selectAlbumSort(sort) },
                                            label = { Text(sort.label) },
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(state.gridDensity.columns),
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
                                    items(state.albums, key = { it.id }) { album ->
                                        AlbumCard(
                                            album = album,
                                            coverUrl = viewModel.coverUrl(album.coverArtId),
                                            onClick = { onOpenAlbum(album.id) },
                                            compact = state.gridDensity == GridDensity.COMPACT,
                                            modifier = Modifier.animateItem(),
                                        )
                                    }
                                }
                            }
                        }

                        LibraryTab.ARTISTS -> {
                            LazyColumn(
                                contentPadding = PaddingValues(
                                    top = 4.dp,
                                    bottom = bottomContentPadding.calculateBottomPadding() + 24.dp,
                                ),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(state.artists, key = { it.id }) { artist ->
                                    ArtistRow(
                                        artist = artist,
                                        coverUrl = viewModel.coverUrl(artist.coverArtId, 240),
                                        onClick = { onOpenArtist(artist.id) },
                                        modifier = Modifier.animateItem(),
                                    )
                                }
                            }
                        }

                        LibraryTab.SONGS -> {
                            Column(Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    FilterChip(
                                        selected = !state.showStarredSongsOnly,
                                        onClick = { viewModel.toggleStarredSongsFilter(false) },
                                        label = { Text("Случайные") },
                                    )
                                    FilterChip(
                                        selected = state.showStarredSongsOnly,
                                        onClick = { viewModel.toggleStarredSongsFilter(true) },
                                        label = { Text("Избранные") },
                                    )
                                    Spacer(Modifier.weight(1f))
                                    if (state.songs.isNotEmpty()) {
                                        Surface(
                                            onClick = {
                                                viewModel.playerController.playSongs(
                                                    state.songs,
                                                    startIndex = 0,
                                                    shuffle = true,
                                                )
                                            },
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surfaceContainer,
                                            border = BorderStroke(0.8.dp, hairline),
                                            modifier = Modifier.size(36.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    Icons.Rounded.Shuffle,
                                                    contentDescription = "Перемешать",
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                                LazyColumn(
                                    contentPadding = PaddingValues(
                                        start = 14.dp,
                                        end = 14.dp,
                                        top = 6.dp,
                                        bottom = bottomContentPadding.calculateBottomPadding() + 24.dp,
                                    ),
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    itemsIndexed(state.songs, key = { idx, s -> "${s.id}_$idx" }) { index, song ->
                                        SongListRow(
                                            song = song,
                                            coverUrl = viewModel.coverUrl(song.coverArtId, 200),
                                            isCurrent = playbackState.currentSong?.id == song.id,
                                            isPlaying = playbackState.isPlaying,
                                            onClick = { viewModel.playerController.playSongs(state.songs, index) },
                                            onMoreClick = { activeSongMenu = song },
                                            onToggleStar = { viewModel.toggleSongStar(song) },
                                            modifier = Modifier.animateItem(),
                                        )
                                    }
                                }
                            }
                        }

                        LibraryTab.PLAYLISTS -> {
                            LazyColumn(
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 8.dp,
                                    bottom = bottomContentPadding.calculateBottomPadding() + 88.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(state.playlists, key = { it.id }) { playlist ->
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .animateItem()
                                            .expressiveClickable(pressedScale = 0.98f) {
                                                onOpenPlaylist(playlist.id)
                                            },
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        border = BorderStroke(0.8.dp, hairline),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            CoverArtwork(
                                                coverArtId = playlist.coverArtId,
                                                coverArtUrl = viewModel.coverUrl(playlist.coverArtId, 300),
                                                contentDescription = playlist.name,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.size(54.dp),
                                            )
                                            Spacer(Modifier.width(14.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    text = playlist.name,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = "${playlist.songCount} треков · ${formatDurationSec(playlist.durationSec)}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            IconButton(onClick = { viewModel.deletePlaylist(playlist.id) }) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Delete,
                                                    contentDescription = "Удалить плейлист",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                                if (state.playlists.isEmpty()) {
                                    item {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(40.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Rounded.QueueMusic,
                                                contentDescription = null,
                                                modifier = Modifier.size(44.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Text(
                                                "Плейлистов пока нет",
                                                style = MaterialTheme.typography.titleMedium,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (state.selectedTab == LibraryTab.PLAYLISTS) {
            FloatingActionButton(
                onClick = { showCreatePlaylistDialog = true },
                shape = RoundedCornerShape(20.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = 20.dp,
                        bottom = bottomContentPadding.calculateBottomPadding() + 18.dp,
                    ),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Создать плейлист")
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
            onAddToPlaylist = { songForPlaylistDialog = song },
            onOpenAlbum = song.albumId?.let { id -> { onOpenAlbum(id) } },
            onOpenArtist = song.artistId?.let { id -> { onOpenArtist(id) } },
        )
    }

    songForPlaylistDialog?.let { song ->
        AddToPlaylistDialog(
            playlists = state.playlists,
            onDismiss = { songForPlaylistDialog = null },
            onSelectPlaylist = { pl -> viewModel.addSongToPlaylist(pl.id, song.id) },
            onCreatePlaylist = { name -> viewModel.createPlaylist(name, listOf(song.id)) },
        )
    }

    if (showCreatePlaylistDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            title = { Text("Новый плейлист") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.createPlaylist(name)
                        showCreatePlaylistDialog = false
                    },
                    enabled = name.isNotBlank(),
                ) {
                    Text("Создать")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) {
                    Text("Отмена")
                }
            },
        )
    }
}
