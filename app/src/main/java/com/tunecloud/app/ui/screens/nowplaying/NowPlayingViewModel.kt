package com.tunecloud.app.ui.screens.nowplaying

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tunecloud.app.R
import com.tunecloud.app.domain.model.ArtistRef
import com.tunecloud.app.domain.model.Lyrics
import com.tunecloud.app.domain.model.MotionCoverInfo
import com.tunecloud.app.domain.model.Playlist
import com.tunecloud.app.domain.model.Song
import com.tunecloud.app.domain.repository.AuthRepository
import com.tunecloud.app.domain.repository.LibraryRepository
import com.tunecloud.app.player.PlayerController
import com.tunecloud.app.player.PlayerNotice
import com.tunecloud.app.ui.components.prefetchMotionCoverMp4
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LyricsUiState(
    val songId: String? = null,
    val isLoading: Boolean = false,
    val lyrics: Lyrics = Lyrics.Empty,
)

data class MotionCoverUiState(
    val albumId: String? = null,
    val info: MotionCoverInfo? = null,
)

@OptIn(FlowPreview::class)
@HiltViewModel
class NowPlayingViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    val playerController: PlayerController,
    private val authRepository: AuthRepository,
    private val libraryRepository: LibraryRepository,
) : ViewModel() {

    private val _lyricsState = MutableStateFlow(LyricsUiState())
    val lyricsState: StateFlow<LyricsUiState> = _lyricsState.asStateFlow()

    private val _motionCoverState = MutableStateFlow(MotionCoverUiState())
    val motionCoverState: StateFlow<MotionCoverUiState> = _motionCoverState.asStateFlow()

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val lyricsMemoryCache = LinkedHashMap<String, Lyrics>(32, 0.75f, true)

    init {
        viewModelScope.launch {
            playerController.state
                .map { it.currentSong }
                .distinctUntilChangedBy { it?.id }
                .debounce(320L)
                .collectLatest { song ->
                    if (song == null) {
                        _lyricsState.value = LyricsUiState()
                    } else {
                        loadLyricsFor(song)
                    }
                }
        }
        viewModelScope.launch {
            playerController.state
                .map { it.currentSong?.albumId }
                .distinctUntilChanged()
                .debounce(260L)
                .collectLatest { albumId ->
                    if (albumId.isNullOrBlank()) {
                        _motionCoverState.value = MotionCoverUiState()
                    } else {
                        val info = libraryRepository.getAlbumMotionCover(albumId)
                        if (info != null) {
                            launch { prefetchMotionCoverMp4(appContext, info) }
                        }
                        if (playerController.state.value.currentSong?.albumId == albumId) {
                            _motionCoverState.value = MotionCoverUiState(albumId = albumId, info = info)
                        }
                    }
                }
        }
        viewModelScope.launch {
            authRepository.serverConfig
                .distinctUntilChanged()
                .drop(1)
                .collect { cfg ->
                    // Clear activity-scoped caches when logging out or switching server/account
                    lyricsMemoryCache.clear()
                    _lyricsState.value = LyricsUiState()
                    _motionCoverState.value = MotionCoverUiState()
                    _playlists.value = emptyList()
                    if (cfg != null) {
                        refreshPlaylists()
                    }
                }
        }
        refreshPlaylists()
    }

    fun coverUrl(coverArtId: String?, size: Int = 900): String? =
        authRepository.buildCoverArtUrl(coverArtId, size)

    fun resolveArtistAndOpen(ref: ArtistRef, onOpenArtist: (String) -> Unit) {
        if (!ref.id.isNullOrBlank()) {
            onOpenArtist(ref.id)
            return
        }
        viewModelScope.launch {
            val resolved = libraryRepository.resolveArtistIdByName(ref.name)
            if (!resolved.isNullOrBlank()) {
                onOpenArtist(resolved)
            }
        }
    }

    fun refreshPlaylists() {
        viewModelScope.launch {
            libraryRepository.getPlaylists().onSuccess { _playlists.value = it }
        }
    }

    fun addCurrentSongToPlaylist(playlistId: String) {
        val song = playerController.state.value.currentSong ?: return
        viewModelScope.launch {
            libraryRepository.addSongsToPlaylist(playlistId, listOf(song.id)).onSuccess {
                playerController.emitNotice(PlayerNotice(R.string.feedback_added_to_playlist))
                refreshPlaylists()
            }
        }
    }

    fun createPlaylistWithSongs(name: String, songs: List<Song>) {
        if (name.isBlank() || songs.isEmpty()) return
        viewModelScope.launch {
            libraryRepository.createPlaylist(name, songs.map { it.id }).onSuccess {
                playerController.emitNotice(PlayerNotice(R.string.feedback_playlist_created, name.trim()))
                refreshPlaylists()
            }
        }
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    private suspend fun loadLyricsFor(song: Song) {
        lyricsMemoryCache[song.id]?.let { cached ->
            _lyricsState.value = LyricsUiState(songId = song.id, isLoading = false, lyrics = cached)
            return
        }
        _lyricsState.value = LyricsUiState(songId = song.id, isLoading = true)
        val fetchResult = libraryRepository.getLyrics(song)
        val result = fetchResult.getOrDefault(Lyrics.Empty)
        // Only cache definitive successful lyrics (never permanently cache transient offline failures!)
        if (fetchResult.isSuccess && result !is Lyrics.Empty) {
            if (lyricsMemoryCache.size > 40) {
                lyricsMemoryCache.entries.firstOrNull()?.let { lyricsMemoryCache.remove(it.key) }
            }
            lyricsMemoryCache[song.id] = result
        }
        if (playerController.state.value.currentSong?.id == song.id) {
            _lyricsState.update {
                it.copy(isLoading = false, lyrics = result)
            }
        }
    }
}
