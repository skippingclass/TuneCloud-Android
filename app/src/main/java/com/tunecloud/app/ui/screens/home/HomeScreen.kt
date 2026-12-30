package com.tunecloud.app.ui.screens.home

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tunecloud.app.domain.model.Album
import com.tunecloud.app.domain.model.AlbumListType
import com.tunecloud.app.domain.repository.AuthRepository
import com.tunecloud.app.domain.repository.LibraryRepository
import com.tunecloud.app.player.PlayerController
import com.tunecloud.app.ui.components.AlbumCard
import com.tunecloud.app.ui.components.CoverArtwork
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val spotlightAlbum: Album? = null,
    val recentAlbums: List<Album> = emptyList(),
    val newestAlbums: List<Album> = emptyList(),
    val frequentAlbums: List<Album> = emptyList(),
    val randomAlbums: List<Album> = emptyList(),
    val starredAlbums: List<Album> = emptyList(),
    val error: String? = null,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val authRepository: AuthRepository,
    private val playerController: PlayerController,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        loadHome(isRefresh = false)
        playerController.restoreRemoteQueueIfEmpty()
    }

    fun coverUrl(coverArtId: String?, size: Int = 500): String? =
        authRepository.buildCoverArtUrl(coverArtId, size)

    fun loadHome(isRefresh: Boolean = true) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !isRefresh && it.newestAlbums.isEmpty(),
                    isRefreshing = isRefresh,
                    error = null,
                )
            }
            try {
                coroutineScope {
                    val recentDeferred = async { libraryRepository.getAlbumList(AlbumListType.RECENT, 16) }
                    val newestDeferred = async { libraryRepository.getAlbumList(AlbumListType.NEWEST, 16) }
                    val frequentDeferred = async { libraryRepository.getAlbumList(AlbumListType.FREQUENT, 16) }
                    val randomDeferred = async { libraryRepository.getAlbumList(AlbumListType.RANDOM, 16) }
                    val starredDeferred = async { libraryRepository.getAlbumList(AlbumListType.STARRED, 16) }

                    val recent = recentDeferred.await().getOrDefault(emptyList())
                    val newest = newestDeferred.await().getOrDefault(emptyList())
                    val frequent = frequentDeferred.await().getOrDefault(emptyList())
                    val random = randomDeferred.await().getOrDefault(emptyList())
                    val starred = starredDeferred.await().getOrDefault(emptyList())

                    val spotlight = newest.firstOrNull()
                        ?: recent.firstOrNull()
                        ?: random.firstOrNull()

                    val allEmpty = recent.isEmpty() && newest.isEmpty() && random.isEmpty()
                    val firstError = if (allEmpty) newestDeferred.await().exceptionOrNull()?.message else null

                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            spotlightAlbum = spotlight,
                            recentAlbums = recent,
                            newestAlbums = newest,
                            frequentAlbums = frequent,
                            randomAlbums = random,
                            starredAlbums = starred,
                            error = firstError,
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, isRefreshing = false, error = e.message)
                }
            }
        }
    }

    fun playAlbum(albumId: String) {
        viewModelScope.launch {
            libraryRepository.getAlbum(albumId).onSuccess { album ->
                if (album.songs.isNotEmpty()) {
                    playerController.playSongs(album.songs, startIndex = 0)
                }
            }
        }
    }

    fun playRandomMix() {
        viewModelScope.launch {
            libraryRepository.getRandomSongs(50).onSuccess { songs ->
                if (songs.isNotEmpty()) {
                    playerController.playSongs(songs, startIndex = 0)
                }
            }
        }
    }
}

@Composable
fun HomeScreen(
    onOpenAlbum: (String) -> Unit,
    onOpenSettings: () -> Unit,
    bottomContentPadding: PaddingValues,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.loadHome(isRefresh = true) },
        modifier = Modifier.fillMaxSize(),
    ) {
        if (state.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularWavyProgressIndicator()
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = 12.dp,
                    bottom = bottomContentPadding.calculateBottomPadding() + 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                item(key = "header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(
                                text = "TuneCloud",
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = "Твоя музыкальная коллекция",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = viewModel::playRandomMix,
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shuffle,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Микс", style = MaterialTheme.typography.labelLarge)
                            }
                            IconButton(onClick = onOpenSettings) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = "Настройки",
                                )
                            }
                        }
                    }
                }

                state.error?.let { err ->
                    item(key = "error") {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                        ) {
                            Text(
                                text = err,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }

                state.spotlightAlbum?.let { spotlight ->
                    item(key = "spotlight") {
                        AlbumSpotlightCard(
                            album = spotlight,
                            coverUrl = viewModel.coverUrl(spotlight.coverArtId, 800),
                            onPlay = { viewModel.playAlbum(spotlight.id) },
                            onOpen = { onOpenAlbum(spotlight.id) },
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                }

                if (state.recentAlbums.isNotEmpty()) {
                    item(key = "recent") {
                        AlbumCarouselSection(
                            title = "Недавно прослушанные",
                            albums = state.recentAlbums,
                            coverUrlProvider = { viewModel.coverUrl(it, 480) },
                            onAlbumClick = onOpenAlbum,
                        )
                    }
                }

                if (state.newestAlbums.isNotEmpty()) {
                    item(key = "newest") {
                        AlbumCarouselSection(
                            title = "Недавно добавленные",
                            albums = state.newestAlbums,
                            coverUrlProvider = { viewModel.coverUrl(it, 480) },
                            onAlbumClick = onOpenAlbum,
                        )
                    }
                }

                if (state.randomAlbums.isNotEmpty()) {
                    item(key = "random") {
                        AlbumCarouselSection(
                            title = "Случайные альбомы",
                            albums = state.randomAlbums,
                            coverUrlProvider = { viewModel.coverUrl(it, 480) },
                            onAlbumClick = onOpenAlbum,
                        )
                    }
                }

                if (state.frequentAlbums.isNotEmpty()) {
                    item(key = "frequent") {
                        AlbumCarouselSection(
                            title = "Часто слушаемые",
                            albums = state.frequentAlbums,
                            coverUrlProvider = { viewModel.coverUrl(it, 480) },
                            onAlbumClick = onOpenAlbum,
                        )
                    }
                }

                if (state.starredAlbums.isNotEmpty()) {
                    item(key = "starred") {
                        AlbumCarouselSection(
                            title = "Избранные альбомы",
                            albums = state.starredAlbums,
                            coverUrlProvider = { viewModel.coverUrl(it, 480) },
                            onAlbumClick = onOpenAlbum,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumSpotlightCard(
    album: Album,
    coverUrl: String?,
    onPlay: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onOpen),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 4.dp,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                    )
                )
                .padding(18.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CoverArtwork(
                    coverArtId = album.coverArtId,
                    coverArtUrl = coverUrl,
                    contentDescription = album.title,
                    shape = MaterialTheme.shapes.medium,
                    sizePx = 600,
                    modifier = Modifier.size(116.dp),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "В ФОКУСЕ",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = album.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            append(album.artist)
                            album.year?.let { append(" · $it") }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Button(
                        onClick = onPlay,
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier.height(38.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Слушать", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumCarouselSection(
    title: String,
    albums: List<Album>,
    coverUrlProvider: (String?) -> String?,
    onAlbumClick: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(albums, key = { it.id }) { album ->
                AlbumCard(
                    album = album,
                    coverUrl = coverUrlProvider(album.coverArtId),
                    onClick = { onAlbumClick(album.id) },
                    modifier = Modifier.width(152.dp),
                )
            }
        }
    }
}
