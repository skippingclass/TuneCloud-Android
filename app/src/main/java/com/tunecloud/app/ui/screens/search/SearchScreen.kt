package com.tunecloud.app.ui.screens.search

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tunecloud.app.R
import com.tunecloud.app.domain.model.Playlist
import com.tunecloud.app.ui.theme.tr
import com.tunecloud.app.domain.model.SearchResults
import com.tunecloud.app.domain.model.Song
import com.tunecloud.app.domain.repository.AuthRepository
import com.tunecloud.app.domain.repository.LibraryRepository
import com.tunecloud.app.player.PlaybackSource
import com.tunecloud.app.player.PlaybackSourceType
import com.tunecloud.app.player.PlayerController
import com.tunecloud.app.ui.components.AddToPlaylistDialog
import com.tunecloud.app.ui.components.AlbumCard
import com.tunecloud.app.ui.components.ArtistRow
import com.tunecloud.app.ui.components.ConnectionErrorState
import com.tunecloud.app.ui.components.ExpressiveLoader
import com.tunecloud.app.ui.components.SectionHeaderRow
import com.tunecloud.app.ui.components.SongActionsBottomSheet
import com.tunecloud.app.ui.components.SongListRow
import com.tunecloud.app.ui.theme.LocalHairlineBorder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SearchFilter(val label: String) {
    ALL("Все"),
    SONGS("Треки"),
    ALBUMS("Альбомы"),
    ARTISTS("Артисты"),
}

data class SearchUiState(
    val query: String = "",
    val filter: SearchFilter = SearchFilter.ALL,
    val isSearching: Boolean = false,
    val results: SearchResults = SearchResults(),
    val history: List<String> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val error: String? = null,
)

@OptIn(FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val authRepository: AuthRepository,
    val playerController: PlayerController,
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")
    private val retryTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            libraryRepository.observeSearchHistory().collect { history ->
                _uiState.update { it.copy(history = history) }
            }
        }
        refreshPlaylists()
        viewModelScope.launch {
            authRepository.serverConfig
                .filterNotNull()
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    refreshPlaylists()
                    if (_uiState.value.query.isNotBlank()) retrySearch()
                }
        }
        viewModelScope.launch {
            combine(
                queryFlow.debounce(280L).distinctUntilChanged(),
                retryTrigger.onStart { emit(Unit) },
            ) { q, _ -> q }
                .collectLatest { q ->
                    if (q.isBlank()) {
                        _uiState.update { it.copy(results = SearchResults(), isSearching = false, error = null) }
                    } else {
                        performSearch(q)
                    }
                }
        }
    }

    fun refreshPlaylists() {
        viewModelScope.launch {
            libraryRepository.getPlaylists().onSuccess { pls ->
                _uiState.update { it.copy(playlists = pls) }
            }
        }
    }

    fun coverUrl(id: String?, size: Int = 400): String? = authRepository.buildCoverArtUrl(id, size)

    fun onQueryChange(newQuery: String) {
        _uiState.update { it.copy(query = newQuery) }
        queryFlow.value = newQuery
    }

    fun onSelectFilter(filter: SearchFilter) {
        _uiState.update { it.copy(filter = filter) }
    }

    fun selectHistoryQuery(q: String) = onQueryChange(q)

    fun retrySearch() {
        if (_uiState.value.query.isNotBlank()) {
            retryTrigger.tryEmit(Unit)
        }
    }

    fun clearHistory() {
        viewModelScope.launch { libraryRepository.clearSearchHistory() }
    }

    fun toggleSongStar(song: Song) {
        val next = !song.starred
        _uiState.update { st ->
            st.copy(
                results = st.results.copy(
                    songs = st.results.songs.map { if (it.id == song.id) it.copy(starred = next) else it }
                )
            )
        }
        playerController.updateSongStarState(song.id, next)
        viewModelScope.launch {
            val res = libraryRepository.toggleStar(songId = song.id, currentlyStarred = song.starred)
            if (res.isFailure) {
                _uiState.update { st ->
                    st.copy(
                        results = st.results.copy(
                            songs = st.results.songs.map { if (it.id == song.id) it.copy(starred = song.starred) else it }
                        )
                    )
                }
                playerController.updateSongStarState(song.id, song.starred)
            }
        }
    }

    fun addSongToPlaylist(playlistId: String, songId: String) {
        viewModelScope.launch {
            libraryRepository.addSongsToPlaylist(playlistId, listOf(songId)).onSuccess {
                refreshPlaylists()
            }
        }
    }

    fun createPlaylistWithSong(name: String, songId: String) {
        viewModelScope.launch {
            libraryRepository.createPlaylist(name, listOf(songId)).onSuccess {
                libraryRepository.getPlaylists().onSuccess { pls ->
                    _uiState.update { it.copy(playlists = pls) }
                }
            }
        }
    }

    private suspend fun performSearch(query: String) {
        _uiState.update { it.copy(isSearching = true, error = null) }
        libraryRepository.search(query).fold(
            onSuccess = { res ->
                if (!res.isEmpty) {
                    libraryRepository.recordSearchQuery(query)
                }
                _uiState.update { it.copy(results = res, isSearching = false) }
            },
            onFailure = { e ->
                _uiState.update { it.copy(isSearching = false, error = e.message) }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onEditConnection: (() -> Unit)? = null,
    bottomContentPadding: PaddingValues,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playerController.state.collectAsStateWithLifecycle()
    val hairline = LocalHairlineBorder.current
    var activeSongMenuId by remember { mutableStateOf<String?>(null) }
    var songForPlaylist by remember { mutableStateOf<Song?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = tr(R.string.search_title),
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 8.dp),
        )

        OutlinedTextField(
            value = state.query,
            onValueChange = viewModel::onQueryChange,
            placeholder = { Text(tr(R.string.search_placeholder)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(onClick = { viewModel.onQueryChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = tr(R.string.common_clear))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(50),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        )

        // Namida-style connected count filter chips when results exist
        if (state.query.isNotBlank() && !state.results.isEmpty) {
            Spacer(Modifier.height(10.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(SearchFilter.entries) { filter ->
                    val countSuffix = when (filter) {
                        SearchFilter.ALL -> ""
                        SearchFilter.SONGS -> " · ${state.results.songs.size}"
                        SearchFilter.ALBUMS -> " · ${state.results.albums.size}"
                        SearchFilter.ARTISTS -> " · ${state.results.artists.size}"
                    }
                    val filterLabel = when (filter) {
                        SearchFilter.ALL -> tr(R.string.search_filter_all)
                        SearchFilter.SONGS -> tr(R.string.library_tab_songs)
                        SearchFilter.ALBUMS -> tr(R.string.library_tab_albums)
                        SearchFilter.ARTISTS -> tr(R.string.library_tab_artists)
                    }
                    val selected = state.filter == filter
                    val pillBg by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "searchChipBg",
                    )
                    val pillFg by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        label = "searchChipFg",
                    )
                    Surface(
                        onClick = { viewModel.onSelectFilter(filter) },
                        shape = RoundedCornerShape(50),
                        color = pillBg,
                        border = if (selected) null else BorderStroke(0.8.dp, hairline),
                    ) {
                        Text(
                            text = "$filterLabel$countSuffix",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = pillFg,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        when {
            state.isSearching -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ExpressiveLoader()
                }
            }

            state.query.isBlank() -> {
                if (state.history.isNotEmpty()) {
                    Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(tr(R.string.search_recent), style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = viewModel::clearHistory) {
                                Text(tr(R.string.common_clear))
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            state.history.forEach { term ->
                                Surface(
                                    onClick = { viewModel.selectHistoryQuery(term) },
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(0.8.dp, hairline),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.History,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = term,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = tr(R.string.search_prompt),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            state.error != null && state.results.isEmpty -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = bottomContentPadding.calculateBottomPadding()),
                    contentAlignment = Alignment.Center,
                ) {
                    ConnectionErrorState(
                        errorDetail = state.error,
                        onRetry = viewModel::retrySearch,
                        onEditConnection = onEditConnection,
                    )
                }
            }

            state.results.isEmpty -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = state.error ?: tr(R.string.search_empty, state.query),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            else -> {
                val showAlbums = state.filter in setOf(SearchFilter.ALL, SearchFilter.ALBUMS) &&
                    state.results.albums.isNotEmpty()
                val showArtists = state.filter in setOf(SearchFilter.ALL, SearchFilter.ARTISTS) &&
                    state.results.artists.isNotEmpty()
                val showSongs = state.filter in setOf(SearchFilter.ALL, SearchFilter.SONGS) &&
                    state.results.songs.isNotEmpty()

                LazyColumn(
                    contentPadding = PaddingValues(
                        bottom = bottomContentPadding.calculateBottomPadding() + 24.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (showAlbums) {
                        if (state.filter == SearchFilter.ALBUMS) {
                            item(key = "sec_albums_header") {
                                SectionHeaderRow(
                                    title = tr(R.string.search_section_albums, state.results.albums.size),
                                    icon = Icons.Rounded.Album,
                                    modifier = Modifier.padding(horizontal = 18.dp),
                                )
                            }
                            val albumRows = state.results.albums.chunked(2)
                            itemsIndexed(albumRows, key = { idx, row -> "al_row_${idx}_${row.first().id}" }) { _, rowAlbums ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    rowAlbums.forEach { album ->
                                        AlbumCard(
                                            album = album,
                                            coverUrl = viewModel.coverUrl(album.coverArtId, 440),
                                            onClick = { onOpenAlbum(album.id) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (rowAlbums.size == 1) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        } else {
                            item(key = "sec_albums") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    SectionHeaderRow(
                                        title = tr(R.string.search_section_albums, state.results.albums.size),
                                        icon = Icons.Rounded.Album,
                                        modifier = Modifier.padding(horizontal = 18.dp),
                                    )
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        items(state.results.albums, key = { "al_${it.id}" }) { album ->
                                            AlbumCard(
                                                album = album,
                                                coverUrl = viewModel.coverUrl(album.coverArtId, 440),
                                                onClick = { onOpenAlbum(album.id) },
                                                modifier = Modifier.width(146.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (showArtists) {
                        item(key = "sec_artists") {
                            SectionHeaderRow(
                                title = tr(R.string.search_section_artists, state.results.artists.size),
                                icon = Icons.Rounded.Person,
                                modifier = Modifier.padding(horizontal = 18.dp),
                            )
                        }
                        items(state.results.artists, key = { "ar_${it.id}" }) { artist ->
                            ArtistRow(
                                artist = artist,
                                coverUrl = viewModel.coverUrl(artist.coverArtId, 240),
                                onClick = { onOpenArtist(artist.id) },
                            )
                        }
                    }

                    if (showSongs) {
                        item(key = "sec_songs") {
                            SectionHeaderRow(
                                title = tr(R.string.search_section_songs, state.results.songs.size),
                                icon = Icons.Rounded.MusicNote,
                                modifier = Modifier.padding(horizontal = 18.dp),
                            )
                        }
                        itemsIndexed(state.results.songs, key = { idx, s -> "so_${s.id}_$idx" }) { index, song ->
                            SongListRow(
                                song = song,
                                coverUrl = viewModel.coverUrl(song.coverArtId, 200),
                                isCurrent = playbackState.currentSong?.id == song.id,
                                isPlaying = playbackState.isPlaying,
                                onClick = {
                                    viewModel.playerController.playSongs(
                                        state.results.songs,
                                        index,
                                        source = PlaybackSource(
                                            PlaybackSourceType.SEARCH,
                                            state.query.trim(),
                                        ),
                                    )
                                },
                                onMoreClick = { activeSongMenuId = song.id },
                                onToggleStar = { viewModel.toggleSongStar(song) },
                                onSwipeToQueue = { viewModel.playerController.enqueueNext(song) },
                                modifier = Modifier.padding(horizontal = 14.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    activeSongMenuId?.let { id -> state.results.songs.firstOrNull { it.id == id } }?.let { song ->
        SongActionsBottomSheet(
            song = song,
            coverUrl = viewModel.coverUrl(song.coverArtId, 240),
            onDismiss = { activeSongMenuId = null },
            onPlayNext = { viewModel.playerController.playNext(song) },
            onAddToQueue = { viewModel.playerController.addToQueue(song) },
            onToggleStar = { viewModel.toggleSongStar(song) },
            onAddToPlaylist = {
                viewModel.refreshPlaylists()
                songForPlaylist = song
            },
            onOpenAlbum = song.albumId?.let { id -> { onOpenAlbum(id) } },
            onOpenArtist = song.artistId?.let { id -> { onOpenArtist(id) } },
        )
    }

    songForPlaylist?.let { song ->
        AddToPlaylistDialog(
            playlists = state.playlists,
            onDismiss = { songForPlaylist = null },
            onSelectPlaylist = { pl -> viewModel.addSongToPlaylist(pl.id, song.id) },
            onCreatePlaylist = { name -> viewModel.createPlaylistWithSong(name, song.id) },
            coverUrlProvider = { viewModel.coverUrl(it, 200) },
        )
    }
}
