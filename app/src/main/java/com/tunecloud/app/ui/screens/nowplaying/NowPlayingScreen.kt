package com.tunecloud.app.ui.screens.nowplaying

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tunecloud.app.domain.model.Lyrics
import com.tunecloud.app.domain.model.SeekBarStyle
import com.tunecloud.app.domain.model.Song
import com.tunecloud.app.player.PlaybackUiState
import com.tunecloud.app.player.RepeatMode
import com.tunecloud.app.ui.components.AddToPlaylistDialog
import com.tunecloud.app.ui.components.AnimatedEqBars
import com.tunecloud.app.ui.components.ArtworkFallback
import com.tunecloud.app.ui.components.AudioQualityPill
import com.tunecloud.app.ui.components.CoverArtwork
import com.tunecloud.app.ui.components.ExpressiveLoader
import com.tunecloud.app.ui.components.HeartBurstButton
import com.tunecloud.app.ui.components.LiquidAmbientBackground
import com.tunecloud.app.ui.components.MorphingPlayPauseButton
import com.tunecloud.app.ui.components.PlayerSeekBar
import com.tunecloud.app.ui.components.SlimSpotifySeekBar
import com.tunecloud.app.ui.components.expressiveClickable
import com.tunecloud.app.ui.components.formatDurationMs
import com.tunecloud.app.ui.theme.DynamicPlayerColors
import com.tunecloud.app.ui.theme.LocalDesignSettings
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.PI
import kotlin.math.absoluteValue
import kotlin.math.sin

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
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val design = LocalDesignSettings.current
    val song = playback.currentSong ?: return

    var mode by remember { mutableStateOf(NowPlayingMode.ARTWORK) }
    var activeSheet by remember { mutableStateOf(ActiveNowPlayingSheet.NONE) }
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
    var lastProgrammaticPage by remember { mutableIntStateOf(safeIndex) }

    // Keep pager smoothly in sync without fighting rapid Next/Prev spam
    LaunchedEffect(safeIndex, queue.size) {
        if (pagerState.currentPage != safeIndex && safeIndex in 0 until pagerState.pageCount) {
            lastProgrammaticPage = safeIndex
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

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settled ->
                if (settled == lastProgrammaticPage) return@collect
                if (settled != playback.currentIndex && settled in queue.indices) {
                    lastProgrammaticPage = settled
                    viewModel.playerController.skipToQueueIndex(settled)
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
            // Background: living artwork canvas in Lyrics mode, or multi-orb / calm gradient in Artwork mode
            if (mode == NowPlayingMode.LYRICS) {
                BlurredArtworkCanvas(
                    coverArtId = song.coverArtId,
                    coverArtUrl = viewModel.coverUrl(song.coverArtId, 500),
                    fallbackColor = dynamicColors.backgroundTop,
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
                        EditorialArtworkPlayer(
                            showLyricsPreviewCard = design.showLyricsPreviewCard,
                            seekBarStyle = design.seekBarStyle,
                            song = song,
                            queue = queue,
                            safeIndex = safeIndex,
                            pagerState = pagerState,
                            playback = playback,
                            progress = progress,
                            lyricsState = lyricsState,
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
                            onOpenArtist = { id ->
                                onCollapse()
                                onOpenArtist(id)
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

    if (showAddToPlaylist) {
        AddToPlaylistDialog(
            playlists = playlists,
            onDismiss = { showAddToPlaylist = false },
            onSelectPlaylist = { pl -> viewModel.addCurrentSongToPlaylist(pl.id) },
            onCreatePlaylist = { name -> viewModel.createPlaylistWithSongs(name, listOf(song)) },
        )
    }

    if (showSaveQueueDialog) {
        var playlistName by remember { mutableStateOf("Очередь TuneCloud") }
        AlertDialog(
            onDismissRequest = { showSaveQueueDialog = false },
            title = { Text("Сохранить очередь как плейлист") },
            text = {
                OutlinedTextField(
                    value = playlistName,
                    onValueChange = { playlistName = it },
                    label = { Text("Название плейлиста") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.createPlaylistWithSongs(playlistName, playback.queue)
                        showSaveQueueDialog = false
                    },
                    enabled = playlistName.isNotBlank(),
                ) { Text("Сохранить") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveQueueDialog = false }) { Text("Отмена") }
            },
        )
    }
}

@Composable
private fun EditorialArtworkPlayer(
    showLyricsPreviewCard: Boolean,
    seekBarStyle: SeekBarStyle,
    song: Song,
    queue: List<Song>,
    safeIndex: Int,
    pagerState: PagerState,
    playback: PlaybackUiState,
    progress: Float,
    lyricsState: LyricsUiState,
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
    onOpenArtist: (String) -> Unit,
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
                            contentDescription = "Свернуть",
                            tint = dynamicColors.onSurface,
                            modifier = Modifier.size(30.dp),
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp)
                            .clickable(enabled = !song.albumId.isNullOrBlank()) {
                                song.albumId?.let(onOpenAlbum)
                            },
                    ) {
                        Text(
                            text = "СЕЙЧАС ИГРАЕТ",
                            style = MaterialTheme.typography.labelSmall,
                            color = dynamicColors.onSurfaceVariant.copy(alpha = 0.78f),
                        )
                        if (song.album.isNotBlank()) {
                            Text(
                                text = song.album,
                                style = MaterialTheme.typography.labelLarge,
                                color = dynamicColors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    IconButton(onClick = onAddToPlaylist) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = "В плейлист",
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
                                    sharedContentState = rememberSharedContentState(key = "player_artwork_${pageSong.id}"),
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
                                            sharedContentState = rememberSharedContentState(key = "player_title_${song.id}"),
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
                                    modifier = Modifier.clickable(enabled = !song.artistId.isNullOrBlank()) {
                                        song.artistId?.let(onOpenArtist)
                                    },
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
                                contentDescription = "Перемешать",
                                tint = if (playback.shuffleEnabled) dynamicColors.accent else dynamicColors.onSurfaceVariant,
                            )
                        }

                        IconButton(
                            onClick = onSkipPrevious,
                            modifier = Modifier.size(50.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = "Предыдущий",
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
                                contentDescription = "Следующий",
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
                                contentDescription = "Повтор",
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
                                contentDescription = "Текст песни",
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
                                contentDescription = "Таймер сна",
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
                                    contentDescription = "Очередь",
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

            // Scrollable below the fold: Redesigned Spicy-style Live Lyrics Preview Card
            if (showLyricsPreviewCard && (lyricsState.lyrics !is Lyrics.Empty || lyricsState.isLoading)) {
                SpotifyLyricsPreviewCard(
                    song = song,
                    coverUrl = coverUrlProvider(song.coverArtId, 400),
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

/**
 * Living heavily-blurred album cover backdrop (Spicy Lyrics / Apple Music aesthetic).
 * Produces rich, organic artwork light pockets with slow breathing movement.
 */
@Composable
private fun BlurredArtworkCanvas(
    coverArtId: String?,
    coverArtUrl: String?,
    fallbackColor: Color,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val supportsBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val infinite = rememberInfiniteTransition(label = "blurredArtCanvas")
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 22_000, easing = LinearEasing),
            repeatMode = AnimRepeatMode.Restart,
        ),
        label = "artDrift",
    )
    val motionEnergy by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.25f,
        animationSpec = spring(stiffness = Spring.StiffnessVeryLow),
        label = "artMotionEnergy",
    )

    Box(
        modifier = modifier
            .background(Color(0xFF0A0A0E)),
    ) {
        if (supportsBlur && !coverArtUrl.isNullOrBlank()) {
            CoverArtwork(
                coverArtId = coverArtId,
                coverArtUrl = coverArtUrl,
                contentDescription = null,
                shape = RoundedCornerShape(0.dp),
                sizePx = 400,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val s = 1.65f + 0.12f * sin(drift) * motionEnergy
                        scaleX = s
                        scaleY = s
                        rotationZ = 6f * sin(drift * 0.6f) * motionEnergy
                        translationX = 36f * sin(drift) * motionEnergy
                        translationY = 28f * sin(drift * 0.8f + 1.2f) * motionEnergy
                    }
                    .blur(64.dp),
            )
            // Deep cinematic contrast scrim so white lyrics always pop sharply
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.42f),
                                Color.Black.copy(alpha = 0.56f),
                                Color.Black.copy(alpha = 0.72f),
                            )
                        )
                    ),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                lerp(fallbackColor, Color(0xFF1A141E), 0.35f),
                                Color(0xFF0A0A0E),
                            )
                        )
                    ),
            )
        }
    }
}

/**
 * Redesigned Live Lyrics Preview Card matching the full-screen Spicy/Apple Music lyrics aesthetic:
 * - Blurred artwork backdrop inside rounded card
 * - Smooth vertical rolling AnimatedContent as active lines advance
 */
@Composable
private fun SpotifyLyricsPreviewCard(
    song: Song,
    coverUrl: String?,
    lyricsState: LyricsUiState,
    positionMs: Long,
    isPlaying: Boolean,
    dynamicColors: DynamicPlayerColors,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .expressiveClickable(pressedScale = 0.98f, onClick = onExpand),
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF14141A),
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.14f)),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            BlurredArtworkCanvas(
                coverArtId = song.coverArtId,
                coverArtUrl = coverUrl,
                fallbackColor = dynamicColors.orbPrimary,
                isPlaying = isPlaying,
                modifier = Modifier.matchParentSize(),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Текст песни",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color.White.copy(alpha = 0.92f),
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.16f),
                        modifier = Modifier.size(30.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInFull,
                                contentDescription = "Развернуть текст",
                                tint = Color.White,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }

                when {
                    lyricsState.isLoading -> {
                        Text(
                            text = "Загружаю текст...",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White.copy(alpha = 0.7f),
                        )
                    }

                    lyricsState.lyrics is Lyrics.Synced -> {
                        val lines = lyricsState.lyrics.lines
                        val activeIdx = remember(positionMs, lines) {
                            lines.indexOfLast { it.startMs <= positionMs + 160L }.coerceAtLeast(0)
                        }
                        AnimatedContent(
                            targetState = activeIdx,
                            transitionSpec = {
                                (slideInVertically(
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioLowBouncy,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                    initialOffsetY = { it / 2 },
                                ) + fadeIn(tween(220))) togetherWith
                                    (slideOutVertically(
                                        animationSpec = tween(180),
                                        targetOffsetY = { -it / 2 },
                                    ) + fadeOut(tween(160)))
                            },
                            label = "previewLyricsRoll",
                        ) { idx ->
                            val previewLines = lines.subList(
                                idx.coerceIn(0, lines.lastIndex),
                                (idx + 3).coerceAtMost(lines.size),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                previewLines.forEachIndexed { offset, line ->
                                    val isCurrent = offset == 0
                                    Text(
                                        text = line.text.ifBlank { "• • •" },
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontSize = 20.sp,
                                            lineHeight = 26.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            shadow = if (isCurrent) {
                                                Shadow(
                                                    color = Color.White.copy(alpha = 0.35f),
                                                    offset = Offset.Zero,
                                                    blurRadius = 14f,
                                                )
                                            } else {
                                                null
                                            },
                                        ),
                                        color = if (isCurrent) Color.White else Color.White.copy(alpha = 0.48f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    lyricsState.lyrics is Lyrics.Plain -> {
                        Text(
                            text = lyricsState.lyrics.text.lines().take(4).joinToString("\n"),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White.copy(alpha = 0.88f),
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    else -> Unit
                }
            }
        }
    }
}

/**
 * Spicy Lyrics + Apple Music + TuneCloud full-screen karaoke lyrics:
 * - Constant fontSize (26sp) + left-anchored TransformOrigin(0f, 0.5f) scaling -> ZERO layout jumps or left-edge drift!
 * - Progressive word-by-word luminous karaoke sweep on the active line + subtle soft bloom glow
 * - True seamless DstIn alpha fade over the living BlurredArtworkCanvas
 * - Subtle crisp depth blur on inactive lines (0dp active, 0.7dp ±1, 1.3dp further)
 */
@Composable
private fun SpicyKaraokeLyricsScreen(
    song: Song,
    coverUrl: String?,
    lyricsState: LyricsUiState,
    playback: PlaybackUiState,
    progress: Float,
    dynamicColors: DynamicPlayerColors,
    onCloseLyrics: () -> Unit,
    onSeekToMs: (Long) -> Unit,
    onSeekFraction: (Float) -> Unit,
    onTogglePlayPause: () -> Unit,
    onOpenQueue: () -> Unit,
) {
    val supportsBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    Column(modifier = Modifier.fillMaxSize()) {
        // Single sleek Spicy-Lyrics-style header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CoverArtwork(
                coverArtId = song.coverArtId,
                coverArtUrl = coverUrl,
                contentDescription = song.title,
                shape = RoundedCornerShape(10.dp),
                sizePx = 180,
                modifier = Modifier.size(44.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = song.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.76f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                onClick = onCloseLyrics,
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.92f),
                contentColor = Color(0xFF0B0B0E),
                modifier = Modifier.size(34.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Закрыть текст",
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }

        // True DstIn alpha-faded lyrics viewport (ZERO hard color seam!)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.08f to Color.Black,
                            0.88f to Color.Black,
                            1.0f to Color.Transparent,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                },
        ) {
            when {
                lyricsState.isLoading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        ExpressiveLoader(color = Color.White)
                    }
                }

                lyricsState.lyrics is Lyrics.Synced -> {
                    val lines = lyricsState.lyrics.lines
                    val activeIndex = remember(playback.positionMs, lines) {
                        lines.indexOfLast { it.startMs <= playback.positionMs + 160L }
                    }
                    val listState = rememberLazyListState()

                    LaunchedEffect(activeIndex) {
                        if (activeIndex >= 0) {
                            listState.animateScrollToItem(
                                index = (activeIndex - 1).coerceAtLeast(0),
                                scrollOffset = -20,
                            )
                        }
                    }

                    val nextLine = lines.getOrNull(activeIndex + 1)
                    val prevLine = lines.getOrNull(activeIndex)
                    val inIntroGap = activeIndex < 0 && (lines.firstOrNull()?.startMs ?: 0L) > 3_500L
                    val inMidGap = prevLine != null && nextLine != null &&
                        prevLine.text.isBlank() &&
                        (nextLine.startMs - prevLine.startMs) > 3_500L

                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(
                            start = 24.dp,
                            end = 28.dp,
                            top = 56.dp,
                            bottom = 120.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(24.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (inIntroGap) {
                            item(key = "intro_dots") {
                                InterludeWaitingDots(color = Color.White)
                            }
                        }

                        itemsIndexed(lines, key = { idx, l -> "${l.startMs}_$idx" }) { index, line ->
                            val isActive = index == activeIndex
                            val distance = if (activeIndex >= 0) (index - activeIndex).absoluteValue else 1

                            // Subtle depth blur (keeps text readable and crisp, never smeared soup)
                            val targetBlur = when {
                                !supportsBlur || isActive -> 0.dp
                                distance == 1 -> 0.7.dp
                                else -> 1.3.dp
                            }
                            val animatedBlur by animateDpAsState(
                                targetValue = targetBlur,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "lyricBlur",
                            )
                            val scale by animateFloatAsState(
                                targetValue = if (isActive) 1.04f else 0.93f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioLowBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                                label = "kLineScale",
                            )
                            val liftY by animateDpAsState(
                                targetValue = if (isActive) (-3).dp else 0.dp,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioLowBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                                label = "kLineLift",
                            )
                            val baseAlpha by animateFloatAsState(
                                targetValue = when {
                                    isActive -> 1f
                                    index < activeIndex -> 0.32f
                                    else -> 0.46f
                                },
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "kLineAlpha",
                            )

                            if (line.text.isBlank()) {
                                if (isActive && inMidGap) {
                                    InterludeWaitingDots(color = Color.White)
                                }
                            } else {
                                // Progressive karaoke word-sweep progress inside the active line
                                val lineEndMs = lines.getOrNull(index + 1)?.startMs
                                    ?: playback.durationMs.coerceAtLeast(line.startMs + 3_500L)
                                val lineDuration = (lineEndMs - line.startMs).coerceAtLeast(600L)
                                val rawLineProgress = if (isActive) {
                                    ((playback.positionMs - line.startMs).toFloat() / lineDuration.toFloat())
                                        .coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                                val smoothLineProgress by animateFloatAsState(
                                    targetValue = rawLineProgress,
                                    animationSpec = tween(durationMillis = 240, easing = LinearEasing),
                                    label = "karaokeSweep",
                                )

                                val styledText = if (isActive) {
                                    val words = remember(line.text) { line.text.split(" ") }
                                    val litCount = ((smoothLineProgress * words.size) + 0.65f)
                                        .toInt()
                                        .coerceIn(1, words.size)
                                    buildAnnotatedString {
                                        words.forEachIndexed { wIdx, word ->
                                            val isLit = wIdx < litCount
                                            withStyle(
                                                SpanStyle(
                                                    color = if (isLit) Color.White else Color.White.copy(alpha = 0.50f),
                                                    shadow = if (isLit) {
                                                        Shadow(
                                                            color = Color.White.copy(alpha = 0.42f),
                                                            offset = Offset.Zero,
                                                            blurRadius = 16f,
                                                        )
                                                    } else {
                                                        null
                                                    },
                                                )
                                            ) {
                                                append(word)
                                            }
                                            if (wIdx < words.lastIndex) append(" ")
                                        }
                                    }
                                } else {
                                    buildAnnotatedString {
                                        withStyle(SpanStyle(color = Color.White.copy(alpha = baseAlpha))) {
                                            append(line.text)
                                        }
                                    }
                                }

                                // Constant 26.sp fontSize + left TransformOrigin = silky 120fps motion with ZERO layout jumps!
                                Text(
                                    text = styledText,
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontSize = 26.sp,
                                        lineHeight = 33.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(if (animatedBlur > 0.1.dp) Modifier.blur(animatedBlur) else Modifier)
                                        .graphicsLayer {
                                            transformOrigin = TransformOrigin(0f, 0.5f)
                                            scaleX = scale
                                            scaleY = scale
                                            translationY = liftY.toPx()
                                        }
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onSeekToMs(line.startMs) }
                                        .padding(vertical = 2.dp),
                                )
                            }
                        }
                    }
                }

                lyricsState.lyrics is Lyrics.Plain -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                    ) {
                        Text(
                            text = lyricsState.lyrics.text,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 22.sp,
                                lineHeight = 34.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = Color.White.copy(alpha = 0.90f),
                        )
                    }
                }

                else -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Текст песни не найден на сервере",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White.copy(alpha = 0.72f),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        // Sleek bottom transport bar right inside lyrics
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconButton(onClick = onOpenQueue, modifier = Modifier.size(38.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = "Очередь",
                    tint = Color.White.copy(alpha = 0.8f),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                SlimSpotifySeekBar(
                    progress = progress,
                    onSeek = onSeekFraction,
                    activeColor = Color.White,
                    trackColor = Color.White.copy(alpha = 0.22f),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = formatDurationMs(playback.positionMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.70f),
                    )
                    Text(
                        text = formatDurationMs(playback.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.70f),
                    )
                }
            }

            Surface(
                onClick = onTogglePlayPause,
                shape = CircleShape,
                color = Color.White,
                contentColor = Color(0xFF0B0B0E),
                modifier = Modifier.size(46.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playback.isPlaying) "Пауза" else "Играть",
                        modifier = Modifier.size(25.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun InterludeWaitingDots(color: Color) {
    val infinite = rememberInfiniteTransition(label = "interludeDots")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = AnimRepeatMode.Restart,
        ),
        label = "dotPhase",
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 8.dp),
    ) {
        repeat(3) { idx ->
            val pulse = ((sin(phase - idx * 0.9f) + 1f) / 2f)
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .graphicsLayer {
                        val s = 0.72f + 0.42f * pulse
                        scaleX = s
                        scaleY = s
                        alpha = 0.35f + 0.65f * pulse
                    }
                    .clip(CircleShape)
                    .background(color),
            )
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
    val rowHeightPx = with(density) { 68.dp.toPx() }
    var draggingIndex by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = dynamicColors.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(540.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "Очередь · ${queue.size}",
                        style = MaterialTheme.typography.titleLarge,
                        color = dynamicColors.onSurface,
                    )
                    Text(
                        text = "Потяни за ≡ чтобы изменить порядок",
                        style = MaterialTheme.typography.bodySmall,
                        color = dynamicColors.onSurfaceVariant,
                    )
                }
                FilledTonalButton(
                    onClick = onSaveAsPlaylist,
                    enabled = queue.isNotEmpty(),
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("В плейлист", style = MaterialTheme.typography.labelMedium)
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                itemsIndexed(queue, key = { idx, s -> "${s.id}_$idx" }) { index, song ->
                    val isDragging = draggingIndex == index
                    val isCurrent = index == currentIndex

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 10f else 0f)
                            .graphicsLayer {
                                translationY = if (isDragging) dragOffsetY else 0f
                                scaleX = if (isDragging) 1.02f else 1f
                                scaleY = if (isDragging) 1.02f else 1f
                            }
                            .padding(vertical = 2.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectIndex(index) },
                        shape = RoundedCornerShape(14.dp),
                        color = when {
                            isDragging -> dynamicColors.accent.copy(alpha = 0.24f)
                            isCurrent -> dynamicColors.accent.copy(alpha = 0.14f)
                            else -> Color.Transparent
                        },
                        shadowElevation = if (isDragging) 8.dp else 0.dp,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(60.dp)
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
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
                                    contentDescription = "Перетащить",
                                    tint = dynamicColors.onSurfaceVariant,
                                )
                            }

                            Spacer(Modifier.width(4.dp))
                            Box(contentAlignment = Alignment.Center) {
                                CoverArtwork(
                                    coverArtId = song.coverArtId,
                                    coverArtUrl = coverUrlProvider(song.coverArtId),
                                    contentDescription = song.title,
                                    shape = RoundedCornerShape(10.dp),
                                    sizePx = 180,
                                    modifier = Modifier.size(44.dp),
                                )
                                if (isCurrent) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.Black.copy(alpha = 0.55f)),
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
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isCurrent) dynamicColors.accent else dynamicColors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = song.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = dynamicColors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { onRemoveItem(index) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Убрать из очереди",
                                    tint = dynamicColors.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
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
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Таймер сна", style = MaterialTheme.typography.titleLarge)
            if (remainingMs != null) {
                Text(
                    text = "Остановится через ${formatDurationMs(remainingMs)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            val presets = listOf(10, 15, 30, 45, 60)
            presets.forEach { mins ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onSelectMinutes(mins) },
                ) {
                    Text(
                        text = "$mins минут",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            if (remainingMs != null) {
                TextButton(
                    onClick = { onSelectMinutes(null) },
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text("Отключить таймер")
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
