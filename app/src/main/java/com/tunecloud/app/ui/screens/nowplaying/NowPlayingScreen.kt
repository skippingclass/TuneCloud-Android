package com.tunecloud.app.ui.screens.nowplaying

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
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tunecloud.app.domain.model.Lyrics
import com.tunecloud.app.domain.model.NowPlayingStyle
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

    // Keep pager smoothly in sync without fighting rapid Next/Prev spam!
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
            // Background: living multi-orb ambient OR sleek static gradient
            if (design.liquidAmbienceEnabled) {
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

            // Full-bleed background artwork layer when FULL_BLEED style + ARTWORK mode
            if (mode == NowPlayingMode.ARTWORK && design.nowPlayingStyle == NowPlayingStyle.FULL_BLEED) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.92f),
                ) {
                    CoverArtwork(
                        coverArtId = song.coverArtId,
                        coverArtUrl = viewModel.coverUrl(song.coverArtId, 1000),
                        contentDescription = song.title,
                        shape = RoundedCornerShape(0.dp),
                        sizePx = 1000,
                        fallback = ArtworkFallback.SONG,
                        modifier = Modifier
                            .fillMaxSize()
                            .sharedElement(
                                sharedContentState = rememberSharedContentState(key = "player_artwork_${song.id}"),
                                animatedVisibilityScope = animatedVisibilityScope,
                            ),
                    )
                    // Silky top vignette for status bar readability
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)
                                )
                            ),
                    )
                    // Silky bottom blend into ambient canvas
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Transparent,
                                        dynamicColors.backgroundBottom.copy(alpha = 0.86f),
                                        dynamicColors.backgroundBottom,
                                    )
                                )
                            ),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                // Clean Top Bar (Spotify / TuneCloud Mobile style — no cluttered top pill)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = {
                            if (mode == NowPlayingMode.LYRICS) {
                                mode = NowPlayingMode.ARTWORK
                            } else {
                                onCollapse()
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = if (mode == NowPlayingMode.LYRICS) "К обложке" else "Свернуть",
                            tint = dynamicColors.onSurface,
                            modifier = Modifier.size(30.dp),
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp)
                            .clickable(enabled = mode == NowPlayingMode.ARTWORK && !song.albumId.isNullOrBlank()) {
                                song.albumId?.let {
                                    onCollapse()
                                    onOpenAlbum(it)
                                }
                            },
                    ) {
                        Text(
                            text = if (mode == NowPlayingMode.LYRICS) "ТЕКСТ ПЕСНИ" else "СЕЙЧАС ИГРАЕТ",
                            style = MaterialTheme.typography.labelSmall,
                            color = dynamicColors.onSurfaceVariant.copy(alpha = 0.8f),
                        )
                        if (mode == NowPlayingMode.ARTWORK && song.album.isNotBlank()) {
                            Text(
                                text = song.album,
                                style = MaterialTheme.typography.labelLarge,
                                color = dynamicColors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    IconButton(onClick = { showAddToPlaylist = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = "В плейлист",
                            tint = dynamicColors.onSurface,
                        )
                    }
                }

                // Smooth morph between Artwork Player and Full-Screen TuneCloud+Spotify Karaoke Lyrics!
                AnimatedContent(
                    targetState = mode,
                    transitionSpec = {
                        (fadeIn(tween(260)) + scaleIn(initialScale = 0.96f)) togetherWith
                            (fadeOut(tween(180)) + scaleOut(targetScale = 0.97f))
                    },
                    label = "nowPlayingModeSwitch",
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) { currentMode ->
                    when (currentMode) {
                        NowPlayingMode.ARTWORK -> {
                            ArtworkPlayerBody(
                                style = design.nowPlayingStyle,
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
                            FullScreenKaraokeLyricsBody(
                                song = song,
                                coverUrl = viewModel.coverUrl(song.coverArtId, 200),
                                lyricsState = lyricsState,
                                playback = playback,
                                progress = progress,
                                dynamicColors = dynamicColors,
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
private fun ArtworkPlayerBody(
    style: NowPlayingStyle,
    showLyricsPreviewCard: Boolean,
    seekBarStyle: com.tunecloud.app.domain.model.SeekBarStyle,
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Oversized Artwork Hero (for EDITORIAL & NAMIDA_DECK; FULL_BLEED uses top space over background art)
        if (style == NowPlayingStyle.FULL_BLEED) {
            Spacer(Modifier.height(270.dp))
        } else {
            Spacer(Modifier.height(6.dp))
            val horizontalPad = if (style == NowPlayingStyle.EDITORIAL) 14.dp else 22.dp
            val artCorner = if (style == NowPlayingStyle.EDITORIAL) 22.dp else 24.dp

            with(sharedTransitionScope) {
                HorizontalPager(
                    state = pagerState,
                    contentPadding = PaddingValues(horizontal = horizontalPad),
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

                    // Strict 1:1 square artwork inside page (never stretched by contentPadding!)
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
                            shape = RoundedCornerShape(artCorner),
                            sizePx = 1000,
                            fallback = ArtworkFallback.SONG,
                            modifier = artModifier.shadow(28.dp, RoundedCornerShape(artCorner)),
                        )
                    }
                }
            }
            Spacer(Modifier.height(if (style == NowPlayingStyle.EDITORIAL) 22.dp else 18.dp))
        }

        // Controls block: Open editorial layout vs Namida elevated control card
        val controlsContent: @Composable () -> Unit = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Title, Artist, Album & Heart Burst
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
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = if (style == NowPlayingStyle.EDITORIAL) 25.sp else 23.sp,
                                ),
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

                // Design Lab switchable SeekBar (Wavy M3E / Waveform Namida / Slim Spotify)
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

                // Transport Controls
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
                        size = 70.dp,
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
        }

        if (style == NowPlayingStyle.NAMIDA_DECK) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = dynamicColors.controlCardSurface,
                border = BorderStroke(0.8.dp, dynamicColors.hairlineBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
            ) {
                Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
                    controlsContent()
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp),
            ) {
                controlsContent()
            }
        }

        Spacer(Modifier.height(14.dp))

        // Clean bottom metadata & utilities row (Audio Quality + Sleep Timer + Queue)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            AudioQualityPill(
                quality = song.audioQuality,
                streamQuality = playback.activeStreamQuality,
                accentColor = dynamicColors.accent,
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onOpenLyrics) {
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
                IconButton(onClick = onOpenSleepTimer) {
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
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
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
                        )
                    }
                }
            }
        }

        // Spotify-inspired Live Lyrics Preview Card right below the player!
        if (showLyricsPreviewCard && (lyricsState.lyrics !is Lyrics.Empty || lyricsState.isLoading)) {
            Spacer(Modifier.height(18.dp))
            SpotifyLyricsPreviewCard(
                lyricsState = lyricsState,
                positionMs = playback.positionMs,
                dynamicColors = dynamicColors,
                onExpand = onOpenLyrics,
                modifier = Modifier.padding(horizontal = 18.dp),
            )
        }
    }
}

/**
 * Spotify-inspired colorful live lyrics preview card right under Now Playing.
 * Shows live active + upcoming lines and opens full-screen TuneCloud karaoke mode on tap.
 */
@Composable
private fun SpotifyLyricsPreviewCard(
    lyricsState: LyricsUiState,
    positionMs: Long,
    dynamicColors: DynamicPlayerColors,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardBg = lerp(dynamicColors.orbPrimary, Color(0xFF14141A), 0.45f)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .expressiveClickable(pressedScale = 0.98f, onClick = onExpand),
        shape = RoundedCornerShape(24.dp),
        color = cardBg,
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.14f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Текст песни",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.92f),
                )
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.28f),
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
                        lines.indexOfLast { it.startMs <= positionMs + 150L }.coerceAtLeast(0)
                    }
                    val previewLines = lines.subList(
                        activeIdx.coerceAtLeast(0),
                        (activeIdx + 3).coerceAtMost(lines.size),
                    )
                    previewLines.forEachIndexed { offset, line ->
                        val isCurrent = offset == 0
                        Text(
                            text = line.text.ifBlank { "• • •" },
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.SemiBold,
                            ),
                            color = if (isCurrent) Color.White else Color.White.copy(alpha = 0.56f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                lyricsState.lyrics is Lyrics.Plain -> {
                    Text(
                        text = lyricsState.lyrics.text.lines().take(4).joinToString("\n"),
                        style = MaterialTheme.typography.titleMedium,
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

/**
 * Full-screen TuneCloud + Spotify karaoke lyrics experience:
 * - Compact sticky header with cover + title + artist
 * - Huge Google Sans left-aligned lines with active bloom & spring scale
 * - TuneCloud animated 3-dot instrumental interlude waiting indicator
 * - Top/bottom smooth fade masks + inline bottom transport bar
 */
@Composable
private fun FullScreenKaraokeLyricsBody(
    song: Song,
    coverUrl: String?,
    lyricsState: LyricsUiState,
    playback: PlaybackUiState,
    progress: Float,
    dynamicColors: DynamicPlayerColors,
    onSeekToMs: (Long) -> Unit,
    onSeekFraction: (Float) -> Unit,
    onTogglePlayPause: () -> Unit,
    onOpenQueue: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Compact track context row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CoverArtwork(
                coverArtId = song.coverArtId,
                coverArtUrl = coverUrl,
                contentDescription = song.title,
                shape = RoundedCornerShape(10.dp),
                sizePx = 160,
                modifier = Modifier.size(42.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = dynamicColors.onSurface,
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
            IconButton(onClick = onOpenQueue) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = "Очередь",
                    tint = dynamicColors.onSurfaceVariant,
                )
            }
        }

        // Main lyrics viewport with soft edge fades
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            when {
                lyricsState.isLoading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        ExpressiveLoader(color = dynamicColors.accent)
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
                                index = (activeIndex - 2).coerceAtLeast(0),
                            )
                        }
                    }

                    // Show TuneCloud interlude waiting dots if before first line or gap > 4s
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
                            end = 24.dp,
                            top = 56.dp,
                            bottom = 96.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(22.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (inIntroGap) {
                            item(key = "intro_dots") {
                                InterludeWaitingDots(color = dynamicColors.accent)
                            }
                        }

                        itemsIndexed(lines, key = { idx, l -> "${l.startMs}_$idx" }) { index, line ->
                            val isActive = index == activeIndex
                            val lineColor by animateColorAsState(
                                targetValue = when {
                                    isActive -> Color.White
                                    index < activeIndex -> Color.White.copy(alpha = 0.28f)
                                    else -> Color.White.copy(alpha = 0.44f)
                                },
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "kLineColor",
                            )
                            val scale by animateFloatAsState(
                                targetValue = if (isActive) 1.04f else 0.96f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioLowBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                                label = "kLineScale",
                            )

                            if (line.text.isBlank()) {
                                if (isActive && inMidGap) {
                                    InterludeWaitingDots(color = dynamicColors.accent)
                                }
                            } else {
                                Text(
                                    text = line.text,
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontSize = if (isActive) 28.sp else 23.sp,
                                        lineHeight = if (isActive) 36.sp else 31.sp,
                                        fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Bold,
                                    ),
                                    color = lineColor,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            scaleX = scale
                                            scaleY = scale
                                        }
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onSeekToMs(line.startMs) }
                                        .padding(vertical = 3.dp),
                                )
                            }
                        }
                    }

                    // Top & bottom atmospheric edge fades
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(dynamicColors.backgroundTop.copy(alpha = 0.9f), Color.Transparent)
                                )
                            ),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(74.dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, dynamicColors.backgroundBottom.copy(alpha = 0.95f))
                                )
                            ),
                    )
                }

                lyricsState.lyrics is Lyrics.Plain -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = 20.dp),
                    ) {
                        Text(
                            text = lyricsState.lyrics.text,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 21.sp,
                                lineHeight = 33.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = Color.White.copy(alpha = 0.88f),
                        )
                    }
                }

                else -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Текст песни не найден на сервере",
                            style = MaterialTheme.typography.titleMedium,
                            color = dynamicColors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        // Inline mini playback strip at the bottom of lyrics (never leave lyrics to scrub/pause!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                SlimSpotifySeekBar(
                    progress = progress,
                    onSeek = onSeekFraction,
                    activeColor = dynamicColors.accent,
                    trackColor = Color.White.copy(alpha = 0.22f),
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
            }

            Surface(
                onClick = onTogglePlayPause,
                shape = CircleShape,
                color = dynamicColors.accent,
                contentColor = dynamicColors.onAccent,
                modifier = Modifier.size(48.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playback.isPlaying) "Пауза" else "Играть",
                        modifier = Modifier.size(26.dp),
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
