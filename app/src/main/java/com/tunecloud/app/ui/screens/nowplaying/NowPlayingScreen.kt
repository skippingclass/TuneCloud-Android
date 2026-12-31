package com.tunecloud.app.ui.screens.nowplaying

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tunecloud.app.R
import com.tunecloud.app.domain.model.ArtistRef
import com.tunecloud.app.ui.theme.localizedHeaderLabel
import com.tunecloud.app.ui.theme.tr
import com.tunecloud.app.domain.model.Lyrics
import com.tunecloud.app.domain.model.MotionCoverInfo
import com.tunecloud.app.domain.model.SeekBarStyle
import com.tunecloud.app.domain.model.Song
import com.tunecloud.app.player.PlaybackSourceType
import com.tunecloud.app.player.PlaybackUiState
import com.tunecloud.app.player.RepeatMode
import com.tunecloud.app.ui.components.AddToPlaylistDialog
import com.tunecloud.app.ui.components.AnimatedCoverArtwork
import com.tunecloud.app.ui.components.AnimatedEqBars
import com.tunecloud.app.ui.components.ArtistPickerBottomSheet
import com.tunecloud.app.ui.components.ArtworkFallback
import com.tunecloud.app.ui.components.AudioQualityPill
import com.tunecloud.app.ui.components.CoverArtwork
import com.tunecloud.app.ui.components.HeartBurstButton
import com.tunecloud.app.ui.components.LiquidAmbientBackground
import com.tunecloud.app.ui.components.MorphingPlayPauseButton
import com.tunecloud.app.ui.components.PlayerSeekBar
import com.tunecloud.app.ui.components.TuneCloudSheetDragHandle
import com.tunecloud.app.ui.components.TuneCloudSheetShape
import com.tunecloud.app.ui.components.TuneCloudTextInputSheet
import com.tunecloud.app.ui.components.formatDurationMs
import com.tunecloud.app.ui.components.formatDurationSec
import com.tunecloud.app.ui.components.resolveArtistChoices
import com.tunecloud.app.ui.theme.DynamicPlayerColors
import com.tunecloud.app.ui.theme.LocalDesignSettings
import com.tunecloud.app.ui.theme.LocalHairlineBorder
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

private enum class NowPlayingMode {
    ARTWORK,
    LYRICS,
}

private enum class ActiveNowPlayingSheet {
    NONE,
    QUEUE,
    SLEEP_TIMER,
}

@Composable
fun NowPlayingScreen(
    dynamicColors: DynamicPlayerColors,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onCollapse: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    viewModel: NowPlayingViewModel = hiltViewModel(),
) {
    val playback by viewModel.playerController.state.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyricsState.collectAsStateWithLifecycle()
    val motionCoverState by viewModel.motionCoverState.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val design = LocalDesignSettings.current
    val song = playback.currentSong ?: return

    var mode by remember { mutableStateOf(NowPlayingMode.ARTWORK) }
    var activeSheet by remember { mutableStateOf(ActiveNowPlayingSheet.NONE) }
    var artistPickerChoices by remember { mutableStateOf<List<ArtistRef>?>(null) }
    var showAddToPlaylist by remember { mutableStateOf(false) }
    var showSaveQueueDialog by remember { mutableStateOf(false) }
    var dismissDragY by remember { mutableFloatStateOf(0f) }

    val smoothDragY by animateFloatAsState(
        targetValue = dismissDragY,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "npDragY",
    )
    val dragProgress = (smoothDragY / 420f).coerceIn(0f, 1f)
    val containerCorner by animateDpAsState(
        targetValue = (dragProgress * 34f).dp,
        label = "npCorner",
    )

    val queue = playback.queue.ifEmpty { listOf(song) }
    val safeIndex = playback.currentIndex.coerceIn(0, queue.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeIndex, pageCount = { queue.size })
    val latestSafeIndex by rememberUpdatedState(safeIndex)
    val latestQueueSize by rememberUpdatedState(queue.size)
    var userInitiatedDrag by remember { mutableStateOf(false) }

    // Track genuine user finger drags on the cover pager so programmatic scrolls NEVER echo back or rewind
    LaunchedEffect(pagerState) {
        pagerState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) {
                userInitiatedDrag = true
            }
        }
    }

    // Commit user swipes the instant a page crosses 50% (feels instant on rapid swipes, coalesced by PlayerController)
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { page ->
                if (!userInitiatedDrag) return@collect
                if (page != latestSafeIndex && page in 0 until latestQueueSize) {
                    viewModel.playerController.skipToQueueIndex(page)
                }
            }
    }

    // Clear user-drag flag once scroll fully settles
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (!scrolling) {
                    userInitiatedDrag = false
                }
            }
    }

    // Keep pager smoothly in sync with Next/Prev button presses without fighting active user drags
    LaunchedEffect(safeIndex, queue.size) {
        if (userInitiatedDrag && pagerState.isScrollInProgress) return@LaunchedEffect
        if (pagerState.currentPage != safeIndex && safeIndex in 0 until pagerState.pageCount) {
            userInitiatedDrag = false
            val distance = (pagerState.currentPage - safeIndex).absoluteValue
            if (distance > 1 || pagerState.isScrollInProgress) {
                pagerState.scrollToPage(safeIndex)
            } else {
                pagerState.animateScrollToPage(
                    page = safeIndex,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                )
            }
        }
    }

    val progress = if (playback.durationMs > 0L) {
        (playback.positionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    with(sharedTransitionScope) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = smoothDragY
                    val s = 1f - 0.06f * dragProgress
                    scaleX = s
                    scaleY = s
                }
                .clip(RoundedCornerShape(containerCorner))
                .sharedBounds(
                    sharedContentState = rememberSharedContentState(key = "player_container"),
                    animatedVisibilityScope = animatedVisibilityScope,
                    boundsTransform = { _, _ ->
                        spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        )
                    },
                    resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
                )
                .pointerInput(mode) {
                    if (mode == NowPlayingMode.ARTWORK) {
                        detectVerticalDragGestures(
                            onVerticalDrag = { _, dragAmount ->
                                dismissDragY = (dismissDragY + dragAmount).coerceIn(0f, 520f)
                            },
                            onDragEnd = {
                                if (dismissDragY > 150f) onCollapse()
                                dismissDragY = 0f
                            },
                            onDragCancel = { dismissDragY = 0f },
                        )
                    }
                },
        ) {
            // Background: rich luminous lyrics canvas in Lyrics mode, or multi-orb / calm gradient in Artwork mode
            if (mode == NowPlayingMode.LYRICS) {
                RichLyricsBackdrop(
                    coverArtId = song.coverArtId,
                    coverArtUrl = viewModel.coverUrl(song.coverArtId, 500),
                    dynamicColors = dynamicColors,
                    isPlaying = playback.isPlaying,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (design.liquidAmbienceEnabled) {
                LiquidAmbientBackground(
                    colors = dynamicColors,
                    isPlaying = playback.isPlaying,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    dynamicColors.backgroundTop,
                                    dynamicColors.backgroundBottom,
                                    Color(0xFF07070A),
                                )
                            )
                        ),
                )
            }

            // Full-screen smooth morph between Editorial Artwork Player and Spicy/TuneCloud Karaoke Lyrics
            AnimatedContent(
                targetState = mode,
                transitionSpec = {
                    (fadeIn(tween(260)) + scaleIn(initialScale = 0.97f)) togetherWith
                        (fadeOut(tween(180)) + scaleOut(targetScale = 0.97f))
                },
                label = "nowPlayingModeSwitch",
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) { currentMode ->
                when (currentMode) {
                    NowPlayingMode.ARTWORK -> {
                        val activeMotion = motionCoverState.info?.takeIf {
                            motionCoverState.albumId == song.albumId
                        }
                        EditorialArtworkPlayer(
                            showLyricsPreviewCard = design.showLyricsPreviewCard,
                            animatedCoversEnabled = design.animatedCoversEnabled,
                            seekBarStyle = design.seekBarStyle,
                            song = song,
                            queue = queue,
                            safeIndex = safeIndex,
                            pagerState = pagerState,
                            playback = playback,
                            progress = progress,
                            lyricsState = lyricsState,
                            motionCover = activeMotion,
                            dynamicColors = dynamicColors,
                            coverUrlProvider = { id, sz -> viewModel.coverUrl(id, sz) },
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope,
                            onCollapse = onCollapse,
                            onAddToPlaylist = { showAddToPlaylist = true },
                            onSeekFraction = { frac ->
                                viewModel.playerController.seekTo((frac * playback.durationMs).toLong())
                            },
                            onToggleStar = { viewModel.playerController.toggleCurrentSongStar() },
                            onTogglePlayPause = { viewModel.playerController.togglePlayPause() },
                            onSkipPrevious = { viewModel.playerController.skipPrevious() },
                            onSkipNext = { viewModel.playerController.skipNext() },
                            onToggleShuffle = { viewModel.playerController.toggleShuffle() },
                            onCycleRepeat = { viewModel.playerController.cycleRepeatMode() },
                            onOpenLyrics = { mode = NowPlayingMode.LYRICS },
                            onOpenQueue = { activeSheet = ActiveNowPlayingSheet.QUEUE },
                            onOpenSleepTimer = { activeSheet = ActiveNowPlayingSheet.SLEEP_TIMER },
                            onOpenAlbum = { id ->
                                onCollapse()
                                onOpenAlbum(id)
                            },
                            onOpenArtistById = { id ->
                                onCollapse()
                                onOpenArtist(id)
                            },
                            onTapArtists = {
                                val choices = resolveArtistChoices(
                                    artistText = song.artist,
                                    primaryArtistId = song.artistId,
                                    knownRefs = song.artists,
                                )
                                when {
                                    choices.size > 1 -> artistPickerChoices = choices
                                    choices.size == 1 -> {
                                        viewModel.resolveArtistAndOpen(choices.first()) { artistId ->
                                            onCollapse()
                                            onOpenArtist(artistId)
                                        }
                                    }
                                    !song.artistId.isNullOrBlank() -> {
                                        onCollapse()
                                        onOpenArtist(song.artistId)
                                    }
                                }
                            },
                        )
                    }

                    NowPlayingMode.LYRICS -> {
                        SpicyKaraokeLyricsScreen(
                            song = song,
                            coverUrl = viewModel.coverUrl(song.coverArtId, 200),
                            lyricsState = lyricsState,
                            playback = playback,
                            progress = progress,
                            dynamicColors = dynamicColors,
                            onCloseLyrics = { mode = NowPlayingMode.ARTWORK },
                            onSeekToMs = { viewModel.playerController.seekTo(it) },
                            onSeekFraction = { frac ->
                                viewModel.playerController.seekTo((frac * playback.durationMs).toLong())
                            },
                            onTogglePlayPause = { viewModel.playerController.togglePlayPause() },
                            onOpenQueue = { activeSheet = ActiveNowPlayingSheet.QUEUE },
                        )
                    }
                }
            }
        }
    }

    if (activeSheet == ActiveNowPlayingSheet.QUEUE) {
        QueueBottomSheet(
            queue = playback.queue,
            currentIndex = playback.currentIndex,
            isPlaying = playback.isPlaying,
            coverUrlProvider = { viewModel.coverUrl(it, 180) },
            dynamicColors = dynamicColors,
            onDismiss = { activeSheet = ActiveNowPlayingSheet.NONE },
            onSelectIndex = { viewModel.playerController.skipToQueueIndex(it) },
            onMoveItem = { from, to -> viewModel.playerController.moveQueueItem(from, to) },
            onRemoveItem = { viewModel.playerController.removeQueueItem(it) },
            onSaveAsPlaylist = { showSaveQueueDialog = true },
        )
    }

    if (activeSheet == ActiveNowPlayingSheet.SLEEP_TIMER) {
        SleepTimerSheet(
            remainingMs = playback.sleepTimerRemainingMs,
            onSelectMinutes = { mins ->
                viewModel.playerController.setSleepTimer(mins)
                activeSheet = ActiveNowPlayingSheet.NONE
            },
            onDismiss = { activeSheet = ActiveNowPlayingSheet.NONE },
        )
    }

    artistPickerChoices?.let { choices ->
        ArtistPickerBottomSheet(
            artists = choices,
            coverUrlProvider = { viewModel.coverUrl(it, 240) },
            onSelect = { ref ->
                viewModel.resolveArtistAndOpen(ref) { artistId ->
                    onCollapse()
                    onOpenArtist(artistId)
                }
            },
            onDismiss = { artistPickerChoices = null },
        )
    }

    if (showAddToPlaylist) {
        AddToPlaylistDialog(
            playlists = playlists,
            onDismiss = { showAddToPlaylist = false },
            onSelectPlaylist = { pl -> viewModel.addCurrentSongToPlaylist(pl.id) },
            onCreatePlaylist = { name -> viewModel.createPlaylistWithSongs(name, listOf(song)) },
            coverUrlProvider = { viewModel.coverUrl(it, 200) },
        )
    }

    if (showSaveQueueDialog) {
        TuneCloudTextInputSheet(
            title = tr(R.string.queue_save_dialog_title),
            label = tr(R.string.queue_save_dialog_label),
            initialValue = tr(R.string.queue_default_name),
            confirmLabel = tr(R.string.common_save),
            icon = Icons.Rounded.Save,
            onConfirm = { name -> viewModel.createPlaylistWithSongs(name, playback.queue) },
            onDismiss = { showSaveQueueDialog = false },
        )
    }
}

@Composable
private fun EditorialArtworkPlayer(
    showLyricsPreviewCard: Boolean,
    animatedCoversEnabled: Boolean,
    seekBarStyle: SeekBarStyle,
    song: Song,
    queue: List<Song>,
    safeIndex: Int,
    pagerState: PagerState,
    playback: PlaybackUiState,
    progress: Float,
    lyricsState: LyricsUiState,
    motionCover: MotionCoverInfo?,
    dynamicColors: DynamicPlayerColors,
    coverUrlProvider: (String?, Int) -> String?,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onCollapse: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onToggleStar: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtistById: (String) -> Unit,
    onTapArtists: () -> Unit,
) {
    val scrollState = rememberScrollState()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val viewportHeight = maxHeight

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState),
        ) {
            // Full-viewport primary player block — balanced vertical distribution, ZERO dead void at bottom!
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = viewportHeight)
                    .padding(bottom = 14.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // 1. Clean Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = onCollapse) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = tr(R.string.common_collapse),
                            tint = dynamicColors.onSurface,
                            modifier = Modifier.size(30.dp),
                        )
                    }

                    // Spotify-style playback context header
                    val source = playback.playbackSource
                    val headerSubtitle = source?.type?.localizedHeaderLabel()
                        ?: if (song.album.isNotBlank()) PlaybackSourceType.ALBUM.localizedHeaderLabel() else ""
                    val headerTitle = source?.title?.takeIf { it.isNotBlank() } ?: when (source?.type) {
                        PlaybackSourceType.FAVORITES -> tr(R.string.home_liked_tracks)
                        PlaybackSourceType.MIX -> tr(R.string.home_random_mix)
                        PlaybackSourceType.LIBRARY -> tr(R.string.library_tab_songs)
                        PlaybackSourceType.SEARCH -> tr(R.string.search_title)
                        else -> song.album
                    }
                    val canOpenHeader = when (source?.type) {
                        PlaybackSourceType.ALBUM -> !source.targetId.isNullOrBlank() || !song.albumId.isNullOrBlank()
                        PlaybackSourceType.ARTIST -> !source.targetId.isNullOrBlank()
                        null -> !song.albumId.isNullOrBlank()
                        else -> !song.albumId.isNullOrBlank()
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = canOpenHeader) {
                                when (source?.type) {
                                    PlaybackSourceType.ARTIST -> {
                                        source.targetId?.let(onOpenArtistById)
                                    }
                                    PlaybackSourceType.ALBUM -> {
                                        (source.targetId ?: song.albumId)?.let(onOpenAlbum)
                                    }
                                    else -> {
                                        song.albumId?.let(onOpenAlbum)
                                    }
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        if (headerSubtitle.isNotBlank()) {
                            Text(
                                text = headerSubtitle,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    letterSpacing = 0.2.sp,
                                ),
                                color = dynamicColors.onSurfaceVariant.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (headerTitle.isNotBlank()) {
                            Text(
                                text = headerTitle,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = dynamicColors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    IconButton(onClick = onAddToPlaylist) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = tr(R.string.now_playing_add_to_playlist),
                            tint = dynamicColors.onSurface,
                        )
                    }
                }

                // 2. Oversized 1:1 Square Swipeable Artwork
                with(sharedTransitionScope) {
                    HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        pageSpacing = 14.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) { page ->
                        val pageSong = queue[page]
                        val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
                        val pagerScale by animateFloatAsState(
                            targetValue = 1f - 0.07f * pageOffset.coerceIn(0f, 1f),
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "pagerScale",
                        )
                        val playingScale by animateFloatAsState(
                            targetValue = if (playback.isPlaying) 1f else 0.94f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessLow,
                            ),
                            label = "playingArtScale",
                        )

                        val artModifier = if (page == safeIndex) {
                            Modifier
                                .fillMaxSize()
                                .sharedElement(
                                    sharedContentState = rememberSharedContentState(key = "player_artwork"),
                                    animatedVisibilityScope = animatedVisibilityScope,
                                    boundsTransform = { _, _ ->
                                        spring(
                                            dampingRatio = Spring.DampingRatioLowBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                        )
                                    },
                                )
                        } else {
                            Modifier.fillMaxSize()
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .graphicsLayer {
                                    val total = pagerScale * playingScale
                                    scaleX = total
                                    scaleY = total
                                    alpha = 1f - 0.30f * pageOffset.coerceIn(0f, 1f)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (page == safeIndex) {
                                // Keep sharedElement strictly on static CoverArtwork and mount TextureView ONLY
                                // after SharedTransitionLayout settles so its SurfaceTexture is never abandoned!
                                AnimatedCoverArtwork(
                                    coverArtId = pageSong.coverArtId,
                                    coverArtUrl = coverUrlProvider(pageSong.coverArtId, 1000),
                                    contentDescription = pageSong.title,
                                    motionCover = motionCover,
                                    enabled = animatedCoversEnabled && !sharedTransitionScope.isTransitionActive,
                                    paused = !playback.isPlaying || pagerState.isScrollInProgress,
                                    keepPlayerWarm = true,
                                    shape = RoundedCornerShape(22.dp),
                                    sizePx = 1000,
                                    fallback = ArtworkFallback.SONG,
                                    staticCoverModifier = artModifier,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .shadow(28.dp, RoundedCornerShape(22.dp)),
                                )
                            } else {
                                CoverArtwork(
                                    coverArtId = pageSong.coverArtId,
                                    coverArtUrl = coverUrlProvider(pageSong.coverArtId, 1000),
                                    contentDescription = pageSong.title,
                                    shape = RoundedCornerShape(22.dp),
                                    sizePx = 1000,
                                    fallback = ArtworkFallback.SONG,
                                    modifier = artModifier.shadow(28.dp, RoundedCornerShape(22.dp)),
                                )
                            }
                        }
                    }
                }

                // 3. Editorial Title, Seekbar & Transport Controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            with(sharedTransitionScope) {
                                Text(
                                    text = song.title,
                                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 25.sp),
                                    color = dynamicColors.onSurface,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .sharedBounds(
                                            sharedContentState = rememberSharedContentState(key = "player_title"),
                                            animatedVisibilityScope = animatedVisibilityScope,
                                        )
                                        .basicMarquee(),
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = song.artist,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = dynamicColors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable(
                                        enabled = song.artist.isNotBlank() || !song.artistId.isNullOrBlank(),
                                        onClick = onTapArtists,
                                    ),
                                )
                                if (song.album.isNotBlank()) {
                                    Text(
                                        text = "· ${song.album}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = dynamicColors.onSurfaceVariant.copy(alpha = 0.72f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.clickable(enabled = !song.albumId.isNullOrBlank()) {
                                            song.albumId?.let(onOpenAlbum)
                                        },
                                    )
                                }
                            }
                        }

                        HeartBurstButton(
                            starred = song.starred,
                            onToggle = onToggleStar,
                            activeColor = dynamicColors.accent,
                            inactiveColor = dynamicColors.onSurfaceVariant,
                            iconSize = 27.dp,
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    PlayerSeekBar(
                        style = seekBarStyle,
                        songSeed = song.id,
                        progress = progress,
                        isPlaying = playback.isPlaying,
                        activeColor = dynamicColors.accent,
                        trackColor = Color.White.copy(alpha = 0.18f),
                        onSeek = onSeekFraction,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = formatDurationMs(playback.positionMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = dynamicColors.onSurfaceVariant,
                        )
                        Text(
                            text = formatDurationMs(playback.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = dynamicColors.onSurfaceVariant,
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        IconButton(onClick = onToggleShuffle) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = tr(R.string.common_shuffle),
                                tint = if (playback.shuffleEnabled) dynamicColors.accent else dynamicColors.onSurfaceVariant,
                            )
                        }

                        IconButton(
                            onClick = onSkipPrevious,
                            modifier = Modifier.size(50.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = tr(R.string.common_previous),
                                tint = dynamicColors.onSurface,
                                modifier = Modifier.size(36.dp),
                            )
                        }

                        MorphingPlayPauseButton(
                            isPlaying = playback.isPlaying,
                            isBuffering = playback.isBuffering,
                            onClick = onTogglePlayPause,
                            size = 72.dp,
                            containerColor = dynamicColors.accent,
                            contentColor = dynamicColors.onAccent,
                            showGlowAura = true,
                        )

                        IconButton(
                            onClick = onSkipNext,
                            modifier = Modifier.size(50.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = tr(R.string.common_next),
                                tint = dynamicColors.onSurface,
                                modifier = Modifier.size(36.dp),
                            )
                        }

                        IconButton(onClick = onCycleRepeat) {
                            val icon = if (playback.repeatMode == RepeatMode.ONE) {
                                Icons.Rounded.RepeatOne
                            } else {
                                Icons.Rounded.Repeat
                            }
                            Icon(
                                imageVector = icon,
                                contentDescription = tr(R.string.common_repeat),
                                tint = if (playback.repeatMode != RepeatMode.OFF) {
                                    dynamicColors.accent
                                } else {
                                    dynamicColors.onSurfaceVariant
                                },
                            )
                        }
                    }
                }

                // 4. Bottom Utility Row anchored cleanly near bottom edge
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        AudioQualityPill(
                            quality = song.audioQuality,
                            streamQuality = playback.activeStreamQuality,
                            accentColor = dynamicColors.accent,
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onOpenLyrics,
                            modifier = Modifier.size(38.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lyrics,
                                contentDescription = tr(R.string.now_playing_lyrics),
                                tint = if (lyricsState.lyrics !is Lyrics.Empty) {
                                    dynamicColors.accent
                                } else {
                                    dynamicColors.onSurfaceVariant
                                },
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        IconButton(
                            onClick = onOpenSleepTimer,
                            modifier = Modifier.size(38.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bedtime,
                                contentDescription = tr(R.string.now_playing_sleep_timer),
                                tint = if (playback.sleepTimerRemainingMs != null) {
                                    dynamicColors.accent
                                } else {
                                    dynamicColors.onSurfaceVariant
                                },
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        Surface(
                            onClick = onOpenQueue,
                            shape = RoundedCornerShape(50),
                            color = Color.White.copy(alpha = 0.08f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                    contentDescription = tr(R.string.now_playing_queue),
                                    tint = dynamicColors.onSurface,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "${safeIndex + 1}/${queue.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = dynamicColors.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }

            // Scrollable below the fold: Vibrant Spotify / TuneCloud Live Lyrics Preview Card
            if (showLyricsPreviewCard && (lyricsState.lyrics !is Lyrics.Empty || lyricsState.isLoading)) {
                SpotifyLyricsPreviewCard(
                    song = song,
                    lyricsState = lyricsState,
                    positionMs = playback.positionMs,
                    isPlaying = playback.isPlaying,
                    dynamicColors = dynamicColors,
                    onExpand = onOpenLyrics,
                    modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 22.dp),
                )
            }
        }
    }
}

@Composable
private fun QueueBottomSheet(
    queue: List<Song>,
    currentIndex: Int,
    isPlaying: Boolean,
    coverUrlProvider: (String?) -> String?,
    dynamicColors: DynamicPlayerColors,
    onDismiss: () -> Unit,
    onSelectIndex: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
    onSaveAsPlaylist: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val hairline = LocalHairlineBorder.current
    val rowHeightPx = with(density) { 68.dp.toPx() }
    var draggingIndex by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    val totalDurationSec = remember(queue) { queue.sumOf { it.durationSec } }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = currentIndex.coerceAtLeast(0),
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = TuneCloudSheetShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { TuneCloudSheetDragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(580.dp)
                .navigationBarsPadding(),
        ) {
            // Expressive TuneCloud Obsidian Queue Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(dynamicColors.accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = null,
                            tint = dynamicColors.accent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column {
                        Text(
                            text = tr(R.string.now_playing_queue),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${tr(R.string.common_tracks_count, queue.size)} · ${formatDurationSec(totalDurationSec)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Surface(
                    onClick = onSaveAsPlaylist,
                    enabled = queue.isNotEmpty(),
                    shape = RoundedCornerShape(50),
                    color = dynamicColors.accent.copy(alpha = 0.14f),
                    border = BorderStroke(0.8.dp, dynamicColors.accent.copy(alpha = 0.34f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Save,
                            contentDescription = null,
                            tint = dynamicColors.accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = tr(R.string.queue_save_as_playlist),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = dynamicColors.accent,
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(queue, key = { idx, s -> "${s.id}_$idx" }) { index, song ->
                    val isDragging = draggingIndex == index
                    val isCurrent = index == currentIndex
                    val showNowPlayingLabel = isCurrent
                    val showUpNextLabel = index == currentIndex + 1

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (showNowPlayingLabel) {
                            Text(
                                text = tr(R.string.queue_now_playing_label),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = dynamicColors.accent,
                                modifier = Modifier.padding(start = 4.dp, top = 2.dp),
                            )
                        } else if (showUpNextLabel) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 4.dp, end = 4.dp, top = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = tr(R.string.queue_up_next_label),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = tr(R.string.queue_drag_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .zIndex(if (isDragging) 10f else 0f)
                                .graphicsLayer {
                                    translationY = if (isDragging) dragOffsetY else 0f
                                    scaleX = if (isDragging) 1.02f else 1f
                                    scaleY = if (isDragging) 1.02f else 1f
                                }
                                .clip(RoundedCornerShape(if (isCurrent) 20.dp else 16.dp))
                                .clickable { onSelectIndex(index) },
                            shape = RoundedCornerShape(if (isCurrent) 20.dp else 16.dp),
                            color = when {
                                isDragging -> dynamicColors.accent.copy(alpha = 0.24f)
                                isCurrent -> dynamicColors.accent.copy(alpha = 0.14f)
                                else -> MaterialTheme.colorScheme.surfaceContainer
                            },
                            border = BorderStroke(
                                width = if (isCurrent || isDragging) 1.dp else 0.7.dp,
                                color = when {
                                    isDragging -> dynamicColors.accent.copy(alpha = 0.65f)
                                    isCurrent -> dynamicColors.accent.copy(alpha = 0.36f)
                                    else -> hairline
                                },
                            ),
                            shadowElevation = if (isDragging) 10.dp else 0.dp,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (isCurrent) 68.dp else 62.dp)
                                    .padding(start = 6.dp, end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .pointerInput(index, queue.size) {
                                            detectDragGestures(
                                                onDragStart = {
                                                    draggingIndex = index
                                                    dragOffsetY = 0f
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragOffsetY += dragAmount.y
                                                    val steps = (dragOffsetY / rowHeightPx).toInt()
                                                    if (steps != 0) {
                                                        val target = (draggingIndex + steps).coerceIn(0, queue.lastIndex)
                                                        if (target != draggingIndex) {
                                                            onMoveItem(draggingIndex, target)
                                                            draggingIndex = target
                                                            dragOffsetY -= steps * rowHeightPx
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                    }
                                                },
                                                onDragEnd = {
                                                    draggingIndex = -1
                                                    dragOffsetY = 0f
                                                },
                                                onDragCancel = {
                                                    draggingIndex = -1
                                                    dragOffsetY = 0f
                                                },
                                            )
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DragHandle,
                                        contentDescription = tr(R.string.queue_drag),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                        modifier = Modifier.size(19.dp),
                                    )
                                }

                                Spacer(Modifier.width(2.dp))
                                Box(contentAlignment = Alignment.Center) {
                                    CoverArtwork(
                                        coverArtId = song.coverArtId,
                                        coverArtUrl = coverUrlProvider(song.coverArtId),
                                        contentDescription = song.title,
                                        shape = RoundedCornerShape(12.dp),
                                        sizePx = 180,
                                        modifier = Modifier.size(if (isCurrent) 48.dp else 44.dp),
                                    )
                                    if (isCurrent) {
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Color.Black.copy(alpha = 0.52f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            AnimatedEqBars(
                                                isPlaying = isPlaying,
                                                color = dynamicColors.accent,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = song.title,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                                        ),
                                        color = if (isCurrent) dynamicColors.accent else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = song.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = formatDurationSec(song.durationSec),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                )
                                IconButton(
                                    onClick = { onRemoveItem(index) },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = tr(R.string.queue_remove),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                        modifier = Modifier.size(17.dp),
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

@Composable
private fun SleepTimerSheet(
    remainingMs: Long?,
    onSelectMinutes: (Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    val hairline = LocalHairlineBorder.current
    val haptic = LocalHapticFeedback.current
    val presets = listOf(15, 30, 45, 60)
    var selectedMinutes by remember {
        mutableIntStateOf(
            remainingMs?.let { ((it / 60_000L).toInt().coerceIn(5, 120) / 5) * 5 }?.coerceAtLeast(5) ?: 30
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = TuneCloudSheetShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { TuneCloudSheetDragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bedtime,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = tr(R.string.sleep_timer_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = if (remainingMs != null) {
                            tr(R.string.sleep_timer_remaining, formatDurationMs(remainingMs))
                        } else {
                            tr(R.string.sleep_timer_subtitle)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (remainingMs != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }

            // Expressive Slider Card with Live Tabular Time Readout
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(0.8.dp, hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = tr(R.string.sleep_timer_minutes, selectedMinutes),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 30.sp,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Slider(
                        value = selectedMinutes.toFloat(),
                        onValueChange = { raw ->
                            val snapped = ((raw / 5f).roundToInt() * 5).coerceIn(5, 120)
                            if (snapped != selectedMinutes) {
                                selectedMinutes = snapped
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        valueRange = 5f..120f,
                        steps = 22,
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
                        Text(
                            text = "5m",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        )
                        Text(
                            text = "60m",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        )
                        Text(
                            text = "120m",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    // Quick-snap presets
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        presets.forEach { mins ->
                            val active = selectedMinutes == mins
                            val bg by animateColorAsState(
                                targetValue = if (active) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                label = "sleepPresetBg",
                            )
                            Surface(
                                onClick = {
                                    selectedMinutes = mins
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = bg,
                                border = BorderStroke(
                                    0.8.dp,
                                    if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else hairline,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${mins}m",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (remainingMs != null) {
                    Button(
                        onClick = { onSelectMinutes(null) },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                    ) {
                        Text(tr(R.string.sleep_timer_disable), style = MaterialTheme.typography.labelLarge)
                    }
                }
                Button(
                    onClick = { onSelectMinutes(selectedMinutes) },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                ) {
                    Text(
                        text = tr(R.string.sleep_timer_start, selectedMinutes),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}
