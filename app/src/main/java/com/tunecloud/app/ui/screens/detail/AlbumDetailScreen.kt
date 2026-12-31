package com.tunecloud.app.ui.screens.detail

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
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tunecloud.app.R
import com.tunecloud.app.domain.model.Album
import com.tunecloud.app.ui.theme.tr
import com.tunecloud.app.domain.model.ArtistRef
import com.tunecloud.app.domain.model.MotionCoverInfo
import com.tunecloud.app.domain.model.Playlist
import com.tunecloud.app.domain.model.Song
import com.tunecloud.app.domain.repository.AuthRepository
import com.tunecloud.app.domain.repository.LibraryRepository
import com.tunecloud.app.player.PlaybackSource
import com.tunecloud.app.player.PlaybackSourceType
import com.tunecloud.app.player.PlayerController
import com.tunecloud.app.ui.components.AddToPlaylistDialog
import com.tunecloud.app.ui.components.AlbumCard
import com.tunecloud.app.ui.components.AnimatedCoverArtwork
import com.tunecloud.app.ui.components.ArtistPickerBottomSheet
import com.tunecloud.app.ui.components.AudioQualityPill
import com.tunecloud.app.ui.components.ConnectionErrorState
import com.tunecloud.app.ui.components.ExpressiveLoader
import com.tunecloud.app.ui.components.HeartBurstButton
import com.tunecloud.app.ui.components.SectionHeaderRow
import com.tunecloud.app.ui.components.SongActionsBottomSheet
import com.tunecloud.app.ui.components.SongListRow
import com.tunecloud.app.ui.components.formatDurationSec
import com.tunecloud.app.ui.components.resolveArtistChoices
import com.tunecloud.app.ui.theme.LocalDesignSettings
import com.tunecloud.app.ui.theme.LocalNowPlayingExpanded
import com.tunecloud.app.ui.theme.rememberDynamicPlayerColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AlbumDetailUiState(
    val isLoading: Boolean = true,
    val album: Album? = null,
    val moreByArtist: List<Album> = emptyList(),
    val motionCover: MotionCoverInfo? = null,
    val playlists: List<Playlist> = emptyList(),
    val error: String? = null,
)

@HiltViewModel
class AlbumDetailViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val authRepository: AuthRepository,
    val playerController: PlayerController,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AlbumDetailUiState())
    val uiState: StateFlow<AlbumDetailUiState> = _uiState.asStateFlow()

    fun coverUrl(id: String?, size: Int = 800): String? = authRepository.buildCoverArtUrl(id, size)

    fun load(albumId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, moreByArtist = emptyList(), motionCover = null, error = null) }
            val loadedAlbum = libraryRepository.getAlbum(albumId).fold(
                onSuccess = { album ->
                    _uiState.update { it.copy(album = album, isLoading = false) }
                    album
                },
                onFailure = { e ->
                    _uiState.update { it.copy(isLoading = false, error = e.message) }
                    null
                },
            )
            launch {
                val motion = libraryRepository.getAlbumMotionCover(albumId)
                _uiState.update { it.copy(motionCover = motion) }
            }
            if (loadedAlbum != null) {
                launch {
                    val primaryArtistId = loadedAlbum.artistId?.takeIf { it.isNotBlank() }
                        ?: loadedAlbum.artists.firstOrNull()?.id?.takeIf { it.isNotBlank() }
                        ?: loadedAlbum.artist.takeIf { it.isNotBlank() }?.let {
                            libraryRepository.resolveArtistIdByName(it)
                        }
                    if (!primaryArtistId.isNullOrBlank()) {
                        libraryRepository.getArtist(primaryArtistId).onSuccess { artistDetail ->
                            val others = artistDetail.albums
                                .asSequence()
                                .filter { it.id != loadedAlbum.id }
                                .distinctBy { it.id }
                                .sortedWith(compareByDescending<Album> { it.year ?: 0 }.thenBy { it.title })
                                .take(10)
                                .toList()
                            _uiState.update { it.copy(moreByArtist = others) }
                        }
                    }
                }
            }
            libraryRepository.getPlaylists().onSuccess { pls ->
                _uiState.update { it.copy(playlists = pls) }
            }
        }
    }

    fun resolveArtistAndOpen(ref: ArtistRef, onOpenArtist: (String) -> Unit) {
        if (!ref.id.isNullOrBlank()) {
            onOpenArtist(ref.id)
            return
        }
        viewModelScope.launch {
            libraryRepository.resolveArtistIdByName(ref.name)?.let(onOpenArtist)
        }
    }

    fun toggleAlbumStar() {
        val album = _uiState.value.album ?: return
        val next = !album.starred
        _uiState.update { it.copy(album = album.copy(starred = next)) }
        viewModelScope.launch {
            val res = libraryRepository.toggleStar(albumId = album.id, currentlyStarred = album.starred)
            if (res.isFailure) {
                _uiState.update { st -> st.copy(album = st.album?.copy(starred = album.starred)) }
            }
        }
    }

    fun toggleSongStar(song: Song) {
        val next = !song.starred
        _uiState.update { st ->
            st.copy(
                album = st.album?.copy(
                    songs = st.album.songs.map { if (it.id == song.id) it.copy(starred = next) else it }
                )
            )
        }
        playerController.updateSongStarState(song.id, next)
        viewModelScope.launch {
            val res = libraryRepository.toggleStar(songId = song.id, currentlyStarred = song.starred)
            if (res.isFailure) {
                _uiState.update { st ->
                    st.copy(
                        album = st.album?.copy(
                            songs = st.album.songs.map { if (it.id == song.id) it.copy(starred = song.starred) else it }
                        )
                    )
                }
                playerController.updateSongStarState(song.id, song.starred)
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
fun AlbumDetailScreen(
    albumId: String,
    onBack: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onEditConnection: (() -> Unit)? = null,
    bottomContentPadding: PaddingValues,
    viewModel: AlbumDetailViewModel = hiltViewModel(),
) {
    LaunchedEffect(albumId) { viewModel.load(albumId) }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val playback by viewModel.playerController.state.collectAsStateWithLifecycle()
    val design = LocalDesignSettings.current
    var activeSongMenuId by remember { mutableStateOf<String?>(null) }
    var songForPlaylist by remember { mutableStateOf<Song?>(null) }
    var artistPickerChoices by remember { mutableStateOf<List<ArtistRef>?>(null) }

    val album = state.album
    val artColors = rememberDynamicPlayerColors(
        coverArtId = album?.coverArtId,
        coverArtUrl = viewModel.coverUrl(album?.coverArtId, 300),
    )

    if (state.isLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            ExpressiveLoader()
        }
        return
    }

    if (album == null) {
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
                    errorDetail = state.error ?: tr(R.string.album_load_error),
                    onRetry = { viewModel.load(albumId) },
                    onEditConnection = onEditConnection,
                )
            }
        }
        return
    }

    val groupedByDisc = remember(album.songs) { album.songs.groupBy { it.discNumber }.toSortedMap() }
    val showDiscHeaders = groupedByDisc.size > 1

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            bottom = bottomContentPadding.calculateBottomPadding() + 28.dp,
        ),
    ) {
        item(key = "hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                artColors.orbPrimary.copy(alpha = 0.34f),
                                artColors.backgroundTop.copy(alpha = 0.55f),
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
                        HeartBurstButton(
                            starred = album.starred,
                            onToggle = viewModel::toggleAlbumStar,
                            activeColor = artColors.accent,
                            inactiveColor = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier.shadow(22.dp, RoundedCornerShape(24.dp)),
                    ) {
                        AnimatedCoverArtwork(
                            coverArtId = album.coverArtId,
                            coverArtUrl = viewModel.coverUrl(album.coverArtId, 900),
                            contentDescription = album.title,
                            motionCover = state.motionCover,
                            enabled = design.animatedCoversEnabled,
                            paused = LocalNowPlayingExpanded.current,
                            shape = RoundedCornerShape(24.dp),
                            sizePx = 900,
                            modifier = Modifier.size(228.dp),
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    Text(
                        text = album.title,
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = album.artist,
                        style = MaterialTheme.typography.titleMedium,
                        color = artColors.accent,
                        modifier = Modifier
                            .clickable(enabled = album.artist.isNotBlank() || !album.artistId.isNullOrBlank()) {
                                val choices = resolveArtistChoices(
                                    artistText = album.artist,
                                    primaryArtistId = album.artistId,
                                    knownRefs = album.artists,
                                )
                                when {
                                    choices.size > 1 -> artistPickerChoices = choices
                                    choices.size == 1 -> viewModel.resolveArtistAndOpen(choices.first(), onOpenArtist)
                                    !album.artistId.isNullOrBlank() -> onOpenArtist(album.artistId)
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                    )

                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = listOfNotNull(
                            album.year?.toString(),
                            album.genre?.takeIf { it.isNotBlank() },
                            tr(R.string.common_tracks_count, album.songs.size),
                            formatDurationSec(album.durationSec),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    album.songs.firstOrNull()?.audioQuality?.let { q ->
                        Spacer(Modifier.height(10.dp))
                        AudioQualityPill(quality = q, accentColor = artColors.accent)
                    }

                    Spacer(Modifier.height(18.dp))

                    val albumSource = PlaybackSource(PlaybackSourceType.ALBUM, album.title, album.id)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = { viewModel.playerController.playSongs(album.songs, 0, shuffle = false, source = albumSource) },
                            enabled = album.songs.isNotEmpty(),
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
                            onClick = { viewModel.playerController.playSongs(album.songs, 0, shuffle = true, source = albumSource) },
                            enabled = album.songs.isNotEmpty(),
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

        groupedByDisc.forEach { (discNum, discSongs) ->
            if (showDiscHeaders) {
                item(key = "disc_$discNum") {
                    Text(
                        text = tr(R.string.album_disc, discNum),
                        style = MaterialTheme.typography.labelLarge,
                        color = artColors.accent,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 6.dp),
                    )
                }
            }
            itemsIndexed(discSongs, key = { idx, s -> "${discNum}_${s.id}_$idx" }) { _, song ->
                val globalIndex = album.songs.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
                SongListRow(
                    song = song,
                    coverUrl = viewModel.coverUrl(song.coverArtId, 200),
                    isCurrent = playback.currentSong?.id == song.id,
                    isPlaying = playback.isPlaying,
                    showCover = false,
                    onClick = {
                        viewModel.playerController.playSongs(
                            album.songs,
                            globalIndex,
                            source = PlaybackSource(PlaybackSourceType.ALBUM, album.title, album.id),
                        )
                    },
                    onMoreClick = { activeSongMenuId = song.id },
                    onToggleStar = { viewModel.toggleSongStar(song) },
                    onSwipeToQueue = { viewModel.playerController.enqueueNext(song) },
                    modifier = Modifier.padding(horizontal = 14.dp),
                )
            }
        }

        if (state.moreByArtist.isNotEmpty()) {
            item(key = "more_by_artist") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 26.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val primaryArtistName = album.artists.firstOrNull()?.name?.takeIf { it.isNotBlank() }
                        ?: album.artist
                    val canOpenArtist = !album.artistId.isNullOrBlank() || primaryArtistName.isNotBlank()
                    SectionHeaderRow(
                        title = tr(R.string.album_more_by_artist, primaryArtistName),
                        actionLabel = if (canOpenArtist) tr(R.string.album_see_discography) else null,
                        onActionClick = if (canOpenArtist) {
                            {
                                val primaryId = album.artistId?.takeIf { it.isNotBlank() }
                                    ?: album.artists.firstOrNull()?.id?.takeIf { it.isNotBlank() }
                                if (primaryId != null) {
                                    onOpenArtist(primaryId)
                                } else {
                                    viewModel.resolveArtistAndOpen(
                                        ArtistRef(id = null, name = primaryArtistName),
                                        onOpenArtist,
                                    )
                                }
                            }
                        } else {
                            null
                        },
                        modifier = Modifier.padding(horizontal = 18.dp),
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(state.moreByArtist, key = { "more_${it.id}" }) { release ->
                            AlbumCard(
                                album = release,
                                coverUrl = viewModel.coverUrl(release.coverArtId, 440),
                                onClick = { onOpenAlbum(release.id) },
                                modifier = Modifier.width(148.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    artistPickerChoices?.let { choices ->
        ArtistPickerBottomSheet(
            artists = choices,
            coverUrlProvider = { viewModel.coverUrl(it, 240) },
            onSelect = { ref -> viewModel.resolveArtistAndOpen(ref, onOpenArtist) },
            onDismiss = { artistPickerChoices = null },
        )
    }

    activeSongMenuId?.let { id -> album.songs.firstOrNull { it.id == id } }?.let { song ->
        SongActionsBottomSheet(
            song = song,
            coverUrl = viewModel.coverUrl(song.coverArtId, 240),
            onDismiss = { activeSongMenuId = null },
            onPlayNext = { viewModel.playerController.playNext(song) },
            onAddToQueue = { viewModel.playerController.addToQueue(song) },
            onToggleStar = { viewModel.toggleSongStar(song) },
            onAddToPlaylist = { songForPlaylist = song },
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
