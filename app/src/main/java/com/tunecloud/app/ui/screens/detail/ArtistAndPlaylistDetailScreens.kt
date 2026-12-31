package com.tunecloud.app.ui.screens.detail

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tunecloud.app.R
import com.tunecloud.app.domain.model.Artist
import com.tunecloud.app.domain.model.ArtistInfo
import com.tunecloud.app.ui.theme.tr
import com.tunecloud.app.domain.model.Playlist
import com.tunecloud.app.domain.model.Song
import com.tunecloud.app.domain.repository.AuthRepository
import com.tunecloud.app.domain.repository.LibraryRepository
import com.tunecloud.app.player.PlaybackSource
import com.tunecloud.app.player.PlaybackSourceType
import com.tunecloud.app.player.PlayerController
import com.tunecloud.app.ui.components.AddToPlaylistDialog
import com.tunecloud.app.ui.components.AlbumCard
import com.tunecloud.app.ui.components.ArtworkFallback
import com.tunecloud.app.ui.components.ConnectionErrorState
import com.tunecloud.app.ui.components.CoverArtwork
import com.tunecloud.app.ui.components.ExpressiveLoader
import com.tunecloud.app.ui.components.HeartBurstButton
import com.tunecloud.app.ui.components.PlaylistActionsBottomSheet
import com.tunecloud.app.ui.components.SectionHeaderRow
import com.tunecloud.app.ui.components.SongActionsBottomSheet
import com.tunecloud.app.ui.components.SongListRow
import com.tunecloud.app.ui.components.TuneCloudConfirmSheet
import com.tunecloud.app.ui.components.TuneCloudTextInputSheet
import com.tunecloud.app.ui.components.expressiveClickable
import com.tunecloud.app.ui.components.formatDurationSec
import com.tunecloud.app.ui.theme.LocalHairlineBorder
import com.tunecloud.app.ui.theme.rememberDynamicPlayerColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

// --- Artist Detail (Spotify + TuneCloud Cinematic Artist Hub) ---

enum class DiscographyFilter(val label: String) {
    ALL("Все"),
    ALBUMS("Альбомы"),
    SINGLES("Синглы и EP"),
}

data class ArtistDetailUiState(
    val isLoading: Boolean = true,
    val artist: Artist? = null,
    val artistInfo: ArtistInfo = ArtistInfo(),
    val topSongs: List<Song> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val discographyFilter: DiscographyFilter = DiscographyFilter.ALL,
    val showAllTopSongs: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class ArtistDetailViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val authRepository: AuthRepository,
    val playerController: PlayerController,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ArtistDetailUiState())
    val uiState: StateFlow<ArtistDetailUiState> = _uiState.asStateFlow()

    fun coverUrl(id: String?, size: Int = 800): String? = authRepository.buildCoverArtUrl(id, size)

    fun load(artistId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, showAllTopSongs = false) }
            val artistResult = libraryRepository.getArtist(artistId)
            val artist = artistResult.getOrNull()
            if (artist == null) {
                _uiState.update {
                    it.copy(isLoading = false, error = artistResult.exceptionOrNull()?.message)
                }
                return@launch
            }

            // Show artist immediately, then load topSongs + similar artists + playlists in parallel
            val sortedAlbums = artist.albums.sortedByDescending { it.year ?: 0 }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    artist = artist.copy(albums = sortedAlbums),
                )
            }

            coroutineScope {
                val topDeferred = async { libraryRepository.getTopSongs(artist.name, artist.id, count = 20) }
                val infoDeferred = async { libraryRepository.getArtistInfo(artist.id) }
                val playlistsDeferred = async { libraryRepository.getPlaylists() }

                var topSongs = topDeferred.await().getOrDefault(emptyList())
                // Fallback: if getTopSongs returned empty, pull songs from top 2 albums
                if (topSongs.isEmpty() && sortedAlbums.isNotEmpty()) {
                    topSongs = sortedAlbums.take(2).flatMap { al ->
                        libraryRepository.getAlbum(al.id).getOrNull()?.songs.orEmpty()
                    }.take(15)
                }

                val info = infoDeferred.await().getOrDefault(ArtistInfo())
                val pls = playlistsDeferred.await().getOrDefault(emptyList())

                _uiState.update {
                    it.copy(
                        topSongs = topSongs,
                        artistInfo = info,
                        playlists = pls,
                    )
                }
            }
        }
    }

    fun selectDiscographyFilter(filter: DiscographyFilter) {
        _uiState.update { it.copy(discographyFilter = filter) }
    }

    fun toggleShowAllTopSongs() {
        _uiState.update { it.copy(showAllTopSongs = !it.showAllTopSongs) }
    }

    fun toggleArtistStar() {
        val artist = _uiState.value.artist ?: return
        val next = !artist.starred
        _uiState.update { it.copy(artist = artist.copy(starred = next)) }
        viewModelScope.launch {
            val res = libraryRepository.toggleStar(artistId = artist.id, currentlyStarred = artist.starred)
            if (res.isFailure) {
                _uiState.update { st -> st.copy(artist = st.artist?.copy(starred = artist.starred)) }
            }
        }
    }

    fun toggleSongStar(song: Song) {
        val next = !song.starred
        _uiState.update { st ->
            st.copy(topSongs = st.topSongs.map { if (it.id == song.id) it.copy(starred = next) else it })
        }
        playerController.updateSongStarState(song.id, next)
        viewModelScope.launch {
            val res = libraryRepository.toggleStar(songId = song.id, currentlyStarred = song.starred)
            if (res.isFailure) {
                _uiState.update { st ->
                    st.copy(topSongs = st.topSongs.map { if (it.id == song.id) it.copy(starred = song.starred) else it })
                }
                playerController.updateSongStarState(song.id, song.starred)
            }
        }
    }

    fun playArtist(shuffle: Boolean) {
        val artist = _uiState.value.artist
        val source = artist?.let { PlaybackSource(PlaybackSourceType.ARTIST, it.name, it.id) }
        val songs = _uiState.value.topSongs
        if (songs.isNotEmpty()) {
            playerController.playSongs(songs, startIndex = 0, shuffle = shuffle, source = source)
            return
        }
        val firstAlbum = artist?.albums?.firstOrNull() ?: return
        viewModelScope.launch {
            libraryRepository.getAlbum(firstAlbum.id).onSuccess { al ->
                if (al.songs.isNotEmpty()) {
                    playerController.playSongs(al.songs, startIndex = 0, shuffle = shuffle, source = source)
                }
            }
        }
    }

    fun addSongToPlaylist(playlistId: String, songId: String) {
        viewModelScope.launch { libraryRepository.addSongsToPlaylist(playlistId, listOf(songId)) }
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
}

@Composable
fun ArtistDetailScreen(
    artistId: String,
    onBack: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onEditConnection: (() -> Unit)? = null,
    bottomContentPadding: PaddingValues,
    viewModel: ArtistDetailViewModel = hiltViewModel(),
) {
    LaunchedEffect(artistId) { viewModel.load(artistId) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val playback by viewModel.playerController.state.collectAsStateWithLifecycle()
    var activeSongMenuId by remember { mutableStateOf<String?>(null) }
    var songForPlaylist by remember { mutableStateOf<Song?>(null) }

    if (state.isLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            ExpressiveLoader()
        }
        return
    }

    val artist = state.artist
    if (artist == null) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                Surface(
                    onClick = onBack,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr(R.string.common_back))
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = bottomContentPadding.calculateBottomPadding()),
                contentAlignment = Alignment.Center,
            ) {
                ConnectionErrorState(
                    errorDetail = state.error ?: tr(R.string.artist_not_found),
                    onRetry = { viewModel.load(artistId) },
                    onEditConnection = onEditConnection,
                )
            }
        }
        return
    }

    val heroCoverId = artist.coverArtId ?: artist.albums.firstOrNull()?.coverArtId
    val artColors = rememberDynamicPlayerColors(
        coverArtId = heroCoverId,
        coverArtUrl = viewModel.coverUrl(heroCoverId, 300),
    )

    val filteredAlbums = remember(artist.albums, state.discographyFilter) {
        when (state.discographyFilter) {
            DiscographyFilter.ALL -> artist.albums
            DiscographyFilter.ALBUMS -> artist.albums.filter { it.songCount >= 6 }
            DiscographyFilter.SINGLES -> artist.albums.filter { it.songCount in 1..5 }
        }
    }
    val visibleTopSongs = remember(state.topSongs, state.showAllTopSongs) {
        if (state.showAllTopSongs) state.topSongs else state.topSongs.take(5)
    }
    val totalTracks = remember(artist.albums) { artist.albums.sumOf { it.songCount } }
    val hairline = LocalHairlineBorder.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            bottom = bottomContentPadding.calculateBottomPadding() + 28.dp,
        ),
    ) {
        // 1. Cinematic full-width Artist Hero Banner
        item(key = "artist_hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(296.dp),
            ) {
                CoverArtwork(
                    coverArtId = heroCoverId,
                    coverArtUrl = viewModel.coverUrl(heroCoverId, 1000),
                    contentDescription = artist.name,
                    shape = RoundedCornerShape(0.dp),
                    sizePx = 1000,
                    fallback = ArtworkFallback.ARTIST,
                    modifier = Modifier.fillMaxSize(),
                )
                // Top scrim for controls
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)
                            )
                        ),
                )
                // Bottom scrim into Obsidian background
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.78f),
                                    MaterialTheme.colorScheme.background,
                                )
                            )
                        ),
                )

                // Top floating Back + Favorite buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        onClick = onBack,
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.42f),
                        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.16f)),
                        modifier = Modifier.size(40.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = tr(R.string.common_back),
                                tint = Color.White,
                            )
                        }
                    }

                    HeartBurstButton(
                        starred = artist.starred,
                        onToggle = viewModel::toggleArtistStar,
                        activeColor = artColors.accent,
                        inactiveColor = Color.White,
                    )
                }

                // Bottom-left Editorial Artist Name + Stats
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = artist.name,
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 34.sp,
                            lineHeight = 38.sp,
                            fontWeight = FontWeight.ExtraBold,
                        ),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val releasesText = tr(R.string.common_releases_count, artist.albums.size)
                    val tracksText = if (totalTracks > 0) " · ${tr(R.string.common_tracks_count, totalTracks)}" else ""
                    Text(
                        text = "$releasesText$tracksText",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.72f),
                    )
                }
            }
        }

        // 2. Primary Play & Shuffle Action Row
        item(key = "artist_actions") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = { viewModel.playArtist(shuffle = false) },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = artColors.accent,
                        contentColor = artColors.onAccent,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(tr(R.string.common_listen), style = MaterialTheme.typography.labelLarge)
                }

                Surface(
                    onClick = { viewModel.playArtist(shuffle = true) },
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(0.8.dp, hairline),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Shuffle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(tr(R.string.common_shuffle), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // 3. Popular / Top Tracks Section (Spotify style)
        if (visibleTopSongs.isNotEmpty()) {
            item(key = "top_songs_header") {
                Spacer(Modifier.height(10.dp))
                SectionHeaderRow(
                    title = tr(R.string.artist_top_songs),
                    icon = Icons.Rounded.Whatshot,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                )
            }

            itemsIndexed(visibleTopSongs, key = { idx, s -> "top_${s.id}_$idx" }) { index, song ->
                SongListRow(
                    song = song,
                    coverUrl = viewModel.coverUrl(song.coverArtId, 200),
                    isCurrent = playback.currentSong?.id == song.id,
                    isPlaying = playback.isPlaying,
                    showCover = true,
                    showDivider = index < visibleTopSongs.lastIndex,
                    onClick = {
                        viewModel.playerController.playSongs(
                            state.topSongs,
                            index,
                            source = PlaybackSource(PlaybackSourceType.ARTIST, artist.name, artist.id),
                        )
                    },
                    onMoreClick = { activeSongMenuId = song.id },
                    onToggleStar = { viewModel.toggleSongStar(song) },
                    onSwipeToQueue = { viewModel.playerController.enqueueNext(song) },
                    modifier = Modifier.padding(horizontal = 10.dp),
                )
            }

            if (state.topSongs.size > 5) {
                item(key = "top_songs_toggle") {
                    TextButton(
                        onClick = viewModel::toggleShowAllTopSongs,
                        modifier = Modifier.padding(horizontal = 14.dp),
                    ) {
                        Text(
                            text = if (state.showAllTopSongs) {
                                tr(R.string.artist_show_less)
                            } else {
                                tr(R.string.artist_show_more, state.topSongs.size - 5)
                            },
                            color = artColors.accent,
                        )
                    }
                }
            }
        }

        // 4. Discography Section with Albums / Singles Filter Pills
        if (artist.albums.isNotEmpty()) {
            item(key = "disco_header") {
                Spacer(Modifier.height(14.dp))
                SectionHeaderRow(
                    title = tr(R.string.artist_discography),
                    icon = Icons.Rounded.Album,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
                Spacer(Modifier.height(10.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(DiscographyFilter.entries) { filter ->
                        val selected = state.discographyFilter == filter
                        val bg by animateColorAsState(
                            targetValue = if (selected) artColors.accent else MaterialTheme.colorScheme.surfaceContainer,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "discoBg",
                        )
                        val fg by animateColorAsState(
                            targetValue = if (selected) artColors.onAccent else MaterialTheme.colorScheme.onSurface,
                            label = "discoFg",
                        )
                        Surface(
                            onClick = { viewModel.selectDiscographyFilter(filter) },
                            shape = RoundedCornerShape(50),
                            color = bg,
                            border = if (selected) null else BorderStroke(0.8.dp, hairline),
                        ) {
                            val filterText = when (filter) {
                                DiscographyFilter.ALL -> tr(R.string.artist_filter_all)
                                DiscographyFilter.ALBUMS -> tr(R.string.artist_filter_albums)
                                DiscographyFilter.SINGLES -> tr(R.string.artist_filter_singles)
                            }
                            Text(
                                text = filterText,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = fg,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            // 2-column discography rows inside LazyColumn
            val albumPairs = filteredAlbums.chunked(2)
            items(albumPairs, key = { pair -> pair.joinToString("_") { it.id } }) { pair ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEach { album ->
                        AlbumCard(
                            album = album,
                            coverUrl = viewModel.coverUrl(album.coverArtId, 500),
                            onClick = { onOpenAlbum(album.id) },
                            showMetaFooter = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        // 5. Similar Artists Carousel (from getArtistInfo2)
        if (state.artistInfo.similarArtists.isNotEmpty()) {
            item(key = "similar_artists") {
                Spacer(Modifier.height(18.dp))
                SectionHeaderRow(
                    title = tr(R.string.artist_similar),
                    icon = Icons.Rounded.Groups,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
                Spacer(Modifier.height(12.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(state.artistInfo.similarArtists, key = { it.id }) { similar ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(104.dp)
                                .expressiveClickable(pressedScale = 0.95f) {
                                    onOpenArtist(similar.id)
                                },
                        ) {
                            Surface(
                                shape = CircleShape,
                                border = BorderStroke(0.8.dp, hairline),
                            ) {
                                CoverArtwork(
                                    coverArtId = similar.coverArtId,
                                    coverArtUrl = viewModel.coverUrl(similar.coverArtId, 300),
                                    contentDescription = similar.name,
                                    shape = CircleShape,
                                    sizePx = 300,
                                    fallback = ArtworkFallback.ARTIST,
                                    modifier = Modifier.size(92.dp),
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = similar.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }

        // 6. Artist Biography Card (if available)
        state.artistInfo.biography?.let { bio ->
            item(key = "artist_bio") {
                Spacer(Modifier.height(20.dp))
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(0.8.dp, hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = tr(R.string.artist_about),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = bio,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    activeSongMenuId?.let { id -> state.topSongs.firstOrNull { it.id == id } }?.let { song ->
        SongActionsBottomSheet(
            song = song,
            coverUrl = viewModel.coverUrl(song.coverArtId, 240),
            onDismiss = { activeSongMenuId = null },
            onPlayNext = { viewModel.playerController.playNext(song) },
            onAddToQueue = { viewModel.playerController.addToQueue(song) },
            onToggleStar = { viewModel.toggleSongStar(song) },
            onAddToPlaylist = { songForPlaylist = song },
            onOpenAlbum = song.albumId?.let { id -> { onOpenAlbum(id) } },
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

// --- Playlist Detail ---

data class PlaylistDetailUiState(
    val isLoading: Boolean = true,
    val playlist: Playlist? = null,
    val allPlaylists: List<Playlist> = emptyList(),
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
            libraryRepository.getPlaylists().onSuccess { pls ->
                _uiState.update { it.copy(allPlaylists = pls) }
            }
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

    fun deletePlaylist(onDeleted: () -> Unit) {
        val pl = _uiState.value.playlist ?: return
        viewModelScope.launch {
            libraryRepository.deletePlaylist(pl.id).onSuccess {
                onDeleted()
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

    fun addSongToPlaylist(playlistId: String, songId: String) {
        viewModelScope.launch {
            libraryRepository.addSongsToPlaylist(playlistId, listOf(songId))
        }
    }

    fun createPlaylistWithSong(name: String, songId: String) {
        viewModelScope.launch {
            libraryRepository.createPlaylist(name, listOf(songId)).onSuccess {
                libraryRepository.getPlaylists().onSuccess { pls ->
                    _uiState.update { it.copy(allPlaylists = pls) }
                }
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
            val res = libraryRepository.toggleStar(songId = song.id, currentlyStarred = song.starred)
            if (res.isFailure) {
                _uiState.update { st ->
                    st.copy(
                        playlist = st.playlist?.copy(
                            songs = st.playlist.songs.map { if (it.id == song.id) it.copy(starred = song.starred) else it }
                        )
                    )
                }
                playerController.updateSongStarState(song.id, song.starred)
            }
        }
    }
}

@Composable
fun PlaylistDetailScreen(
    playlistId: String,
    onBack: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onEditConnection: (() -> Unit)? = null,
    bottomContentPadding: PaddingValues,
    viewModel: PlaylistDetailViewModel = hiltViewModel(),
) {
    LaunchedEffect(playlistId) { viewModel.load(playlistId) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val playback by viewModel.playerController.state.collectAsStateWithLifecycle()
    var activeSongMenuIndex by remember { mutableStateOf<Int?>(null) }
    var songForPlaylist by remember { mutableStateOf<Song?>(null) }
    var showPlaylistMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (state.isLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            ExpressiveLoader()
        }
        return
    }

    val playlist = state.playlist
    if (playlist == null) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                Surface(
                    onClick = onBack,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr(R.string.common_back))
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = bottomContentPadding.calculateBottomPadding()),
                contentAlignment = Alignment.Center,
            ) {
                ConnectionErrorState(
                    errorDetail = state.error ?: tr(R.string.playlist_not_found),
                    onRetry = { viewModel.load(playlistId) },
                    onEditConnection = onEditConnection,
                )
            }
        }
        return
    }

    val heroCoverId = playlist.coverArtId ?: playlist.songs.firstOrNull()?.coverArtId
    val artColors = rememberDynamicPlayerColors(
        coverArtId = heroCoverId,
        coverArtUrl = viewModel.coverUrl(heroCoverId, 300),
    )
    val playlistSource = PlaybackSource(PlaybackSourceType.PLAYLIST, playlist.name, playlist.id)

    LazyColumn(
        contentPadding = PaddingValues(
            bottom = bottomContentPadding.calculateBottomPadding() + 28.dp,
        ),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "pl_header") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                artColors.orbPrimary.copy(alpha = 0.30f),
                                artColors.backgroundTop.copy(alpha = 0.50f),
                                MaterialTheme.colorScheme.background,
                            )
                        )
                    )
                    .padding(bottom = 18.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            onClick = onBack,
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.28f),
                            border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.12f)),
                            modifier = Modifier.size(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr(R.string.common_back))
                            }
                        }
                        Surface(
                            onClick = { showPlaylistMenu = true },
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.28f),
                            border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.12f)),
                            modifier = Modifier.size(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = tr(R.string.playlist_menu_title))
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.14f)),
                    ) {
                        CoverArtwork(
                            coverArtId = heroCoverId,
                            coverArtUrl = viewModel.coverUrl(heroCoverId, 600),
                            contentDescription = playlist.name,
                            shape = RoundedCornerShape(24.dp),
                            sizePx = 600,
                            modifier = Modifier.size(204.dp),
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = playlist.name,
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${tr(R.string.common_tracks_count, playlist.songs.size)} · ${formatDurationSec(playlist.durationSec)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = { viewModel.playerController.playSongs(playlist.songs, 0, source = playlistSource) },
                            enabled = playlist.songs.isNotEmpty(),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = artColors.accent,
                                contentColor = artColors.onAccent,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(tr(R.string.common_play), style = MaterialTheme.typography.labelLarge)
                        }
                        Surface(
                            onClick = { viewModel.playerController.playSongs(playlist.songs, 0, shuffle = true, source = playlistSource) },
                            enabled = playlist.songs.isNotEmpty(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(0.8.dp, artColors.hairlineBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(tr(R.string.common_shuffle), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }

        itemsIndexed(playlist.songs, key = { idx, s -> "${s.id}_$idx" }) { index, song ->
            SongListRow(
                song = song,
                coverUrl = viewModel.coverUrl(song.coverArtId, 200),
                isCurrent = playback.currentSong?.id == song.id,
                isPlaying = playback.isPlaying,
                showDivider = index < playlist.songs.lastIndex,
                onClick = {
                    viewModel.playerController.playSongs(
                        playlist.songs,
                        index,
                        source = playlistSource,
                    )
                },
                onMoreClick = { activeSongMenuIndex = index },
                onToggleStar = { viewModel.toggleSongStar(song) },
                onSwipeToQueue = { viewModel.playerController.enqueueNext(song) },
                modifier = Modifier.padding(horizontal = 14.dp),
            )
        }
    }

    if (showPlaylistMenu) {
        PlaylistActionsBottomSheet(
            playlist = playlist,
            coverUrl = viewModel.coverUrl(heroCoverId, 300),
            onDismiss = { showPlaylistMenu = false },
            onPlay = { viewModel.playerController.playSongs(playlist.songs, 0, source = playlistSource) },
            onShuffle = { viewModel.playerController.playSongs(playlist.songs, 0, shuffle = true, source = playlistSource) },
            onAddAllToQueue = if (playlist.songs.isNotEmpty()) {
                { viewModel.playerController.addSongsToQueue(playlist.songs) }
            } else null,
            onRename = { showRenameDialog = true },
            onDelete = { showDeleteConfirm = true },
        )
    }

    activeSongMenuIndex?.let { idx -> playlist.songs.getOrNull(idx)?.let { idx to it } }?.let { (index, song) ->
        SongActionsBottomSheet(
            song = song,
            coverUrl = viewModel.coverUrl(song.coverArtId, 240),
            onDismiss = { activeSongMenuIndex = null },
            onPlayNext = { viewModel.playerController.playNext(song) },
            onAddToQueue = { viewModel.playerController.addToQueue(song) },
            onToggleStar = { viewModel.toggleSongStar(song) },
            onAddToPlaylist = { songForPlaylist = song },
            onOpenAlbum = song.albumId?.let { id -> { onOpenAlbum(id) } },
            onOpenArtist = song.artistId?.let { id -> { onOpenArtist(id) } },
            onRemoveFromPlaylist = { viewModel.removeTrackAt(index) },
        )
    }

    songForPlaylist?.let { song ->
        AddToPlaylistDialog(
            playlists = state.allPlaylists,
            onDismiss = { songForPlaylist = null },
            onSelectPlaylist = { pl -> viewModel.addSongToPlaylist(pl.id, song.id) },
            onCreatePlaylist = { name -> viewModel.createPlaylistWithSong(name, song.id) },
            coverUrlProvider = { viewModel.coverUrl(it, 200) },
        )
    }

    if (showRenameDialog) {
        TuneCloudTextInputSheet(
            title = tr(R.string.playlist_rename_title),
            label = tr(R.string.library_playlist_name),
            initialValue = playlist.name,
            confirmLabel = tr(R.string.common_save),
            icon = Icons.Rounded.Edit,
            onConfirm = { viewModel.rename(it) },
            onDismiss = { showRenameDialog = false },
        )
    }

    if (showDeleteConfirm) {
        TuneCloudConfirmSheet(
            title = tr(R.string.playlist_delete_confirm_title),
            body = tr(R.string.playlist_delete_confirm_body, playlist.name),
            confirmLabel = tr(R.string.common_delete),
            onConfirm = { viewModel.deletePlaylist(onBack) },
            onDismiss = { showDeleteConfirm = false },
        )
    }
}
