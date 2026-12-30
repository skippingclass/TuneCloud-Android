package com.tunecloud.app.player

import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import com.tunecloud.app.R
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.tunecloud.app.domain.model.Song
import com.tunecloud.app.domain.model.StreamQuality
import com.tunecloud.app.domain.repository.AuthRepository
import com.tunecloud.app.domain.repository.LibraryRepository
import com.tunecloud.app.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

enum class RepeatMode {
    OFF,
    ALL,
    ONE,
}

enum class PlaybackSourceType(val headerLabel: String) {
    ALBUM("Из альбома"),
    ARTIST("Из артиста"),
    PLAYLIST("Из плейлиста"),
    FAVORITES("Из избранного"),
    LIBRARY("Из библиотеки"),
    SEARCH("Из поиска"),
    MIX("Из микса"),
}

data class PlaybackSource(
    val type: PlaybackSourceType,
    val title: String,
    val targetId: String? = null,
)

data class PlaybackUiState(
    val currentSong: Song? = null,
    val queue: List<Song> = emptyList(),
    val currentIndex: Int = -1,
    val playbackSource: PlaybackSource? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val shuffleEnabled: Boolean = false,
    val sleepTimerRemainingMs: Long? = null,
    val activeStreamQuality: StreamQuality = StreamQuality.ORIGINAL,
    val errorMessage: String? = null,
)

@Singleton
class PlayerController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val authRepository: AuthRepository,
    private val libraryRepository: LibraryRepository,
    private val settingsRepository: SettingsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val scrobbleTracker = ScrobbleTracker()
    private var controller: MediaController? = null
    private var positionTickerJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var queueSyncJob: Job? = null
    private var nowPlayingScrobbleJob: Job? = null
    private var isConnecting = false
    // Guards optimistic rapid Next/Prev/Pager skips from being flashed back by stale MediaController IPC events
    private var pendingTargetIndex: Int? = null
    private var pendingTargetExpiresAtMs: Long = 0L

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            val timelineChanged = events.contains(Player.EVENT_TIMELINE_CHANGED) ||
                _state.value.queue.size != player.mediaItemCount
            syncFromPlayer(player, rebuildQueue = timelineChanged)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val songId = mediaItem?.mediaId ?: return
            // Debounce "now playing" scrobble by 1.5s so rapid Next-spamming never hammers the server
            nowPlayingScrobbleJob?.cancel()
            nowPlayingScrobbleJob = scope.launch(Dispatchers.IO) {
                delay(1_500L)
                if (scrobbleTracker.onTrackStarted(songId)) {
                    libraryRepository.scrobble(songId, submission = false)
                }
            }
            scheduleQueueSync()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                startPositionTicker()
            } else {
                stopPositionTicker()
                scheduleQueueSync()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update {
                it.copy(
                    errorMessage = context.getString(
                        R.string.error_playback,
                        error.localizedMessage ?: error.errorCodeName,
                    )
                )
            }
        }
    }

    init {
        scope.launch {
            settingsRepository.settings.collect { settings ->
                _state.update { it.copy(activeStreamQuality = settings.streamQuality) }
            }
        }
        ensureConnected()
    }

    fun ensureConnected() {
        if (controller != null || isConnecting) return
        isConnecting = true
        scope.launch {
            try {
                val token = SessionToken(context, ComponentName(context, TuneCloudPlaybackService::class.java))
                val mediaController = MediaController.Builder(context, token).buildAsync().await()
                controller = mediaController
                mediaController.addListener(playerListener)
                syncFromPlayer(mediaController, rebuildQueue = true)
                if (mediaController.isPlaying) {
                    startPositionTicker()
                }
            } catch (_: Exception) {
                // Retry on next playback action
            } finally {
                isConnecting = false
            }
        }
    }

    private suspend fun requireController(): MediaController? {
        controller?.let { return it }
        return try {
            val token = SessionToken(context, ComponentName(context, TuneCloudPlaybackService::class.java))
            MediaController.Builder(context, token).buildAsync().await().also { mc ->
                controller = mc
                mc.addListener(playerListener)
                syncFromPlayer(mc, rebuildQueue = true)
            }
        } catch (_: Exception) {
            _state.update { it.copy(errorMessage = context.getString(R.string.error_audio_service)) }
            null
        }
    }

    fun playSongs(
        songs: List<Song>,
        startIndex: Int = 0,
        shuffle: Boolean = false,
        source: PlaybackSource? = null,
    ) {
        if (songs.isEmpty()) return
        scope.launch {
            val mc = requireController() ?: return@launch
            val quality = settingsRepository.getSettings().streamQuality
            val items = songs.mapNotNull { buildMediaItem(it, quality) }
            if (items.isEmpty()) return@launch

            val safeIndex = startIndex.coerceIn(0, items.lastIndex)
            pendingTargetIndex = safeIndex
            pendingTargetExpiresAtMs = SystemClock.elapsedRealtime() + 850L
            // Optimistic UI update for instant 0ms responsiveness
            _state.update {
                it.copy(
                    queue = songs,
                    currentIndex = safeIndex,
                    currentSong = songs.getOrNull(safeIndex),
                    playbackSource = source,
                    positionMs = 0L,
                    durationMs = songs.getOrNull(safeIndex)?.durationMs ?: 0L,
                    shuffleEnabled = shuffle,
                )
            }
            mc.shuffleModeEnabled = shuffle
            mc.setMediaItems(items, safeIndex, 0L)
            mc.prepare()
            mc.play()
            scheduleQueueSync()
        }
    }

    fun playNext(song: Song) {
        scope.launch {
            val mc = requireController() ?: return@launch
            val quality = settingsRepository.getSettings().streamQuality
            val item = buildMediaItem(song, quality) ?: return@launch
            if (mc.mediaItemCount == 0) {
                mc.setMediaItem(item)
                mc.prepare()
                mc.play()
            } else {
                val insertIndex = (mc.currentMediaItemIndex + 1).coerceAtMost(mc.mediaItemCount)
                mc.addMediaItem(insertIndex, item)
            }
            syncFromPlayer(mc, rebuildQueue = true)
            scheduleQueueSync()
        }
    }

    fun addToQueue(song: Song) {
        scope.launch {
            val mc = requireController() ?: return@launch
            val quality = settingsRepository.getSettings().streamQuality
            val item = buildMediaItem(song, quality) ?: return@launch
            if (mc.mediaItemCount == 0) {
                mc.setMediaItem(item)
                mc.prepare()
                mc.play()
            } else {
                mc.addMediaItem(item)
            }
            syncFromPlayer(mc, rebuildQueue = true)
            scheduleQueueSync()
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val mc = controller ?: return
        if (fromIndex == toIndex) return
        if (fromIndex !in 0 until mc.mediaItemCount || toIndex !in 0 until mc.mediaItemCount) return
        mc.moveMediaItem(fromIndex, toIndex)
        syncFromPlayer(mc, rebuildQueue = true)
        scheduleQueueSync()
    }

    fun removeQueueItem(index: Int) {
        val mc = controller ?: return
        if (index !in 0 until mc.mediaItemCount) return
        mc.removeMediaItem(index)
        syncFromPlayer(mc, rebuildQueue = true)
        scheduleQueueSync()
    }

    fun skipToQueueIndex(index: Int) {
        val mc = controller ?: return
        val currentQueue = _state.value.queue
        if (index !in 0 until mc.mediaItemCount) return
        pendingTargetIndex = index
        pendingTargetExpiresAtMs = SystemClock.elapsedRealtime() + 850L
        // Optimistic UI update so skipping feels instantaneous at 120fps with zero title blink
        currentQueue.getOrNull(index)?.let { targetSong ->
            _state.update {
                it.copy(
                    currentIndex = index,
                    currentSong = targetSong,
                    positionMs = 0L,
                    durationMs = targetSong.durationMs,
                )
            }
        }
        mc.seekTo(index, 0L)
        if (!mc.isPlaying) mc.play()
    }

    fun togglePlayPause() {
        val mc = controller ?: return
        if (mc.isPlaying) {
            mc.pause()
        } else {
            if (mc.playbackState == Player.STATE_ENDED && mc.mediaItemCount > 0) {
                mc.seekTo(0, 0L)
            }
            mc.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val mc = controller ?: return
        val clamped = positionMs.coerceAtLeast(0L)
        mc.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
    }

    fun skipNext() {
        val mc = controller ?: return
        val currentQueue = _state.value.queue
        if (currentQueue.isEmpty()) return

        if (!mc.shuffleModeEnabled) {
            val baseIdx = (pendingTargetIndex ?: _state.value.currentIndex).coerceIn(0, currentQueue.lastIndex)
            val nextIdx = when {
                baseIdx + 1 <= currentQueue.lastIndex -> baseIdx + 1
                mc.repeatMode == Player.REPEAT_MODE_ALL -> 0
                else -> return
            }
            pendingTargetIndex = nextIdx
            pendingTargetExpiresAtMs = SystemClock.elapsedRealtime() + 850L
            val nextSong = currentQueue[nextIdx]
            _state.update {
                it.copy(
                    currentIndex = nextIdx,
                    currentSong = nextSong,
                    positionMs = 0L,
                    durationMs = nextSong.durationMs,
                )
            }
            mc.seekTo(nextIdx, 0L)
            return
        }

        if (!mc.hasNextMediaItem()) return
        val nextIdx = mc.nextMediaItemIndex
        if (nextIdx in currentQueue.indices) {
            pendingTargetIndex = nextIdx
            pendingTargetExpiresAtMs = SystemClock.elapsedRealtime() + 850L
            val nextSong = currentQueue[nextIdx]
            _state.update {
                it.copy(
                    currentIndex = nextIdx,
                    currentSong = nextSong,
                    positionMs = 0L,
                    durationMs = nextSong.durationMs,
                )
            }
        }
        mc.seekToNextMediaItem()
    }

    fun skipPrevious() {
        val mc = controller ?: return
        val currentQueue = _state.value.queue
        if (currentQueue.isEmpty()) return

        val inRapidSkip = pendingTargetIndex != null && SystemClock.elapsedRealtime() < pendingTargetExpiresAtMs
        if (!inRapidSkip && (mc.currentPosition > 3_000L || !mc.hasPreviousMediaItem())) {
            mc.seekTo(0L)
            _state.update { it.copy(positionMs = 0L) }
            return
        }

        if (!mc.shuffleModeEnabled) {
            val baseIdx = (pendingTargetIndex ?: _state.value.currentIndex).coerceIn(0, currentQueue.lastIndex)
            val prevIdx = when {
                baseIdx - 1 >= 0 -> baseIdx - 1
                mc.repeatMode == Player.REPEAT_MODE_ALL -> currentQueue.lastIndex
                else -> {
                    mc.seekTo(0L)
                    _state.update { it.copy(positionMs = 0L) }
                    return
                }
            }
            pendingTargetIndex = prevIdx
            pendingTargetExpiresAtMs = SystemClock.elapsedRealtime() + 850L
            val prevSong = currentQueue[prevIdx]
            _state.update {
                it.copy(
                    currentIndex = prevIdx,
                    currentSong = prevSong,
                    positionMs = 0L,
                    durationMs = prevSong.durationMs,
                )
            }
            mc.seekTo(prevIdx, 0L)
            return
        }

        val prevIdx = mc.previousMediaItemIndex
        if (prevIdx in currentQueue.indices) {
            pendingTargetIndex = prevIdx
            pendingTargetExpiresAtMs = SystemClock.elapsedRealtime() + 850L
            val prevSong = currentQueue[prevIdx]
            _state.update {
                it.copy(
                    currentIndex = prevIdx,
                    currentSong = prevSong,
                    positionMs = 0L,
                    durationMs = prevSong.durationMs,
                )
            }
        }
        mc.seekToPreviousMediaItem()
    }

    fun toggleShuffle() {
        val mc = controller ?: return
        mc.shuffleModeEnabled = !mc.shuffleModeEnabled
        syncFromPlayer(mc, rebuildQueue = false)
    }

    fun cycleRepeatMode() {
        val mc = controller ?: return
        mc.repeatMode = when (mc.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        syncFromPlayer(mc, rebuildQueue = false)
    }

    fun setSleepTimer(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _state.update { it.copy(sleepTimerRemainingMs = null) }
            return
        }
        val endTimeMs = System.currentTimeMillis() + minutes * 60_000L
        sleepTimerJob = scope.launch {
            while (isActive) {
                val remaining = endTimeMs - System.currentTimeMillis()
                if (remaining <= 0L) {
                    controller?.pause()
                    _state.update { it.copy(sleepTimerRemainingMs = null) }
                    break
                }
                _state.update { it.copy(sleepTimerRemainingMs = remaining) }
                delay(1_000L)
            }
        }
    }

    fun toggleCurrentSongStar() {
        val current = _state.value.currentSong ?: return
        val newStarred = !current.starred
        updateSongStarState(current.id, newStarred)
        scope.launch(Dispatchers.IO) {
            val result = libraryRepository.toggleStar(
                songId = current.id,
                currentlyStarred = current.starred,
            )
            if (result.isFailure) {
                updateSongStarState(current.id, current.starred)
            }
        }
    }

    fun updateSongStarState(songId: String, starred: Boolean) {
        _state.update { st ->
            st.copy(
                currentSong = st.currentSong?.let { if (it.id == songId) it.copy(starred = starred) else it },
                queue = st.queue.map { if (it.id == songId) it.copy(starred = starred) else it },
            )
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun stopAndClear() {
        sleepTimerJob?.cancel()
        nowPlayingScrobbleJob?.cancel()
        stopPositionTicker()
        pendingTargetIndex = null
        scrobbleTracker.reset()
        controller?.stop()
        controller?.clearMediaItems()
        _state.value = PlaybackUiState(activeStreamQuality = _state.value.activeStreamQuality)
    }

    fun restoreRemoteQueueIfEmpty() {
        scope.launch {
            val mc = requireController() ?: return@launch
            if (mc.mediaItemCount > 0) return@launch
            val remote = libraryRepository.getPlayQueue().getOrNull() ?: return@launch
            if (remote.songs.isEmpty()) return@launch
            val quality = settingsRepository.getSettings().streamQuality
            val items = remote.songs.mapNotNull { buildMediaItem(it, quality) }
            if (items.isEmpty()) return@launch
            val startIdx = remote.songs.indexOfFirst { it.id == remote.currentSongId }
                .takeIf { it >= 0 } ?: 0
            mc.setMediaItems(items, startIdx, remote.positionMs.coerceAtLeast(0L))
            mc.prepare()
            syncFromPlayer(mc, rebuildQueue = true)
        }
    }

    private fun buildMediaItem(song: Song, quality: StreamQuality): MediaItem? {
        val streamUrl = authRepository.buildStreamUrl(song.id, quality) ?: return null
        val coverUrl = authRepository.buildCoverArtUrl(song.coverArtId, size = 800)
        return SongMediaMapper.toMediaItem(
            song = song,
            streamUrl = streamUrl,
            coverArtUrl = coverUrl,
            quality = quality,
        )
    }

    private fun syncFromPlayer(player: Player, rebuildQueue: Boolean) {
        val count = player.mediaItemCount
        val queue = if (rebuildQueue) {
            val existingStarred = _state.value.queue.associate { it.id to it.starred }
            buildList(count) {
                for (i in 0 until count) {
                    val mapped = SongMediaMapper.fromMediaItem(player.getMediaItemAt(i))
                    val overriddenStar = existingStarred[mapped.id]
                    add(if (overriddenStar != null) mapped.copy(starred = overriddenStar) else mapped)
                }
            }
        } else {
            _state.value.queue
        }

        val playerIdx = player.currentMediaItemIndex.takeIf { it in queue.indices } ?: -1
        val now = SystemClock.elapsedRealtime()
        val pending = pendingTargetIndex
        val keepOptimistic = pending != null &&
            pending in queue.indices &&
            playerIdx != pending &&
            now < pendingTargetExpiresAtMs

        if (pending != null && (playerIdx == pending || now >= pendingTargetExpiresAtMs)) {
            pendingTargetIndex = null
        }

        val effectiveIdx = if (keepOptimistic) pending else playerIdx
        val currentSong = queue.getOrNull(effectiveIdx)
        val rawDuration = if (keepOptimistic) {
            currentSong?.durationMs ?: 0L
        } else {
            player.duration.takeIf { it > 0L } ?: currentSong?.durationMs ?: 0L
        }
        val effectivePositionMs = if (keepOptimistic) 0L else player.currentPosition.coerceAtLeast(0L)

        _state.update { st ->
            st.copy(
                currentSong = currentSong,
                queue = queue,
                currentIndex = effectiveIdx,
                isPlaying = player.isPlaying,
                isBuffering = player.playbackState == Player.STATE_BUFFERING,
                positionMs = effectivePositionMs,
                durationMs = rawDuration,
                repeatMode = when (player.repeatMode) {
                    Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                    Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                    else -> RepeatMode.OFF
                },
                shuffleEnabled = player.shuffleModeEnabled,
            )
        }
    }

    private fun startPositionTicker() {
        if (positionTickerJob?.isActive == true) return
        positionTickerJob = scope.launch {
            while (isActive) {
                val mc = controller ?: break
                val pos = mc.currentPosition.coerceAtLeast(0L)
                val dur = mc.duration.takeIf { it > 0L }
                    ?: _state.value.currentSong?.durationMs
                    ?: 0L
                _state.update { it.copy(positionMs = pos, durationMs = dur) }

                val currentSong = _state.value.currentSong
                if (currentSong != null && scrobbleTracker.shouldSubmitScrobble(currentSong.id, pos, dur)) {
                    launch(Dispatchers.IO) {
                        libraryRepository.scrobble(currentSong.id, submission = true)
                    }
                }
                delay(250L)
            }
        }
    }

    private fun stopPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = null
    }

    private fun scheduleQueueSync() {
        queueSyncJob?.cancel()
        queueSyncJob = scope.launch(Dispatchers.IO) {
            delay(3_000L)
            val snap = _state.value
            if (snap.queue.isNotEmpty()) {
                libraryRepository.savePlayQueue(
                    songIds = snap.queue.map { it.id },
                    currentId = snap.currentSong?.id,
                    positionMs = snap.positionMs,
                )
            }
        }
    }
}
