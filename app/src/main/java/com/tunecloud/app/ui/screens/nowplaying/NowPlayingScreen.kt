package com.tunecloud.app.ui.screens.nowplaying

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularWavyProgressIndicator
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tunecloud.app.domain.model.Lyrics
import com.tunecloud.app.domain.model.Song
import com.tunecloud.app.player.RepeatMode
import com.tunecloud.app.ui.components.AddToPlaylistDialog
import com.tunecloud.app.ui.components.ArtworkFallback
import com.tunecloud.app.ui.components.AudioQualityPill
import com.tunecloud.app.ui.components.CoverArtwork
import com.tunecloud.app.ui.components.MorphingPlayPauseButton
import com.tunecloud.app.ui.components.WavySeekBar
import com.tunecloud.app.ui.components.formatDurationMs
import com.tunecloud.app.ui.theme.DynamicPlayerColors
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.absoluteValue

private enum class ActiveNowPlayingSheet {
    NONE,
    QUEUE,
    LYRICS,
    SLEEP_TIMER,
}

@Composable
fun NowPlayingScreen(
    dynamicColors: DynamicPlayerColors,
    onCollapse: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    viewModel: NowPlayingViewModel = hiltViewModel(),
) {
    val playback by viewModel.playerController.state.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyricsState.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val song = playback.currentSong ?: return

    var activeSheet by remember { mutableStateOf(ActiveNowPlayingSheet.NONE) }
    var showAddToPlaylist by remember { mutableStateOf(false) }
    var showSaveQueueDialog by remember { mutableStateOf(false) }
    var dismissDragY by remember { mutableFloatStateOf(0f) }

    val queue = playback.queue.ifEmpty { listOf(song) }
    val safeIndex = playback.currentIndex.coerceIn(0, queue.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeIndex, pageCount = { queue.size })

    // Sync pager when playback track changes externally
    LaunchedEffect(safeIndex, queue.size) {
        if (pagerState.currentPage != safeIndex && safeIndex in 0 until pagerState.pageCount) {
            pagerState.animateScrollToPage(safeIndex)
        }
    }

    // Sync player when user swipes cover pager
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settled ->
                if (settled != playback.currentIndex && settled in queue.indices) {
                    viewModel.playerController.skipToQueueIndex(settled)
                }
            }
    }

    val progress = if (playback.durationMs > 0L) {
        (playback.positionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        dynamicColors.backgroundTop,
                        dynamicColors.backgroundBottom,
                        Color(0xFF06070C),
                    )
                )
            )
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onVerticalDrag = { _, dragAmount ->
                        if (dragAmount > 0f) {
                            dismissDragY += dragAmount
                        }
                    },
                    onDragEnd = {
                        if (dismissDragY > 140f) onCollapse()
                        dismissDragY = 0f
                    },
                    onDragCancel = { dismissDragY = 0f },
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 8.dp),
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
                        .clickable(enabled = !song.albumId.isNullOrBlank()) {
                            song.albumId?.let {
                                onCollapse()
                                onOpenAlbum(it)
                            }
                        },
                ) {
                    Text(
                        text = "СЕЙЧАС ИГРАЕТ",
                        style = MaterialTheme.typography.labelSmall,
                        color = dynamicColors.onSurfaceVariant,
                    )
                    if (song.album.isNotBlank()) {
                        Text(
                            text = song.album,
                            style = MaterialTheme.typography.labelMedium,
                            color = dynamicColors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                IconButton(onClick = { showAddToPlaylist = true }) {
                    Icon(
                        imageVector = Icons.Rounded.PlaylistAdd,
                        contentDescription = "В плейлист",
                        tint = dynamicColors.onSurface,
                    )
                }
            }

            Spacer(Modifier.weight(0.4f))

            // Swipeable Artwork Pager with expressive scale depth
            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = 8.dp),
                pageSpacing = 18.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
            ) { page ->
                val pageSong = queue[page]
                val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
                val scale by animateFloatAsState(
                    targetValue = (1f - 0.08f * pageOffset.coerceIn(0f, 1f)),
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

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val total = scale * playingScale
                            scaleX = total
                            scaleY = total
                            alpha = 1f - 0.3f * pageOffset.coerceIn(0f, 1f)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    CoverArtwork(
                        coverArtId = pageSong.coverArtId,
                        coverArtUrl = viewModel.coverUrl(pageSong.coverArtId, 900),
                        contentDescription = pageSong.title,
                        shape = RoundedCornerShape(28.dp),
                        sizePx = 900,
                        fallback = ArtworkFallback.SONG,
                        modifier = Modifier
                            .fillMaxSize()
                            .shadow(24.dp, RoundedCornerShape(28.dp)),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Audio Quality + Sleep timer badge row
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AudioQualityPill(
                    quality = song.audioQuality,
                    streamQuality = playback.activeStreamQuality,
                    accentColor = dynamicColors.accent,
                )
                playback.sleepTimerRemainingMs?.let { rem ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = dynamicColors.accent.copy(alpha = 0.2f),
                        modifier = Modifier.clickable { activeSheet = ActiveNowPlayingSheet.SLEEP_TIMER },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Bedtime,
                                contentDescription = null,
                                tint = dynamicColors.accent,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = formatDurationMs(rem),
                                style = MaterialTheme.typography.labelSmall,
                                color = dynamicColors.accent,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.weight(0.5f))

            // Title, Artist & Favorite Heart
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = dynamicColors.onSurface,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee(),
                    )
                    Text(
                        text = song.artist,
                        style = MaterialTheme.typography.titleMedium,
                        color = dynamicColors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(enabled = !song.artistId.isNullOrBlank()) {
                            song.artistId?.let {
                                onCollapse()
                                onOpenArtist(it)
                            }
                        },
                    )
                }

                Spacer(Modifier.width(8.dp))

                val heartScale by animateFloatAsState(
                    targetValue = if (song.starred) 1.15f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                    label = "heartScale",
                )
                IconButton(
                    onClick = { viewModel.playerController.toggleCurrentSongStar() },
                    modifier = Modifier.graphicsLayer {
                        scaleX = heartScale
                        scaleY = heartScale
                    },
                ) {
                    Icon(
                        imageVector = if (song.starred) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Избранное",
                        tint = if (song.starred) dynamicColors.accent else dynamicColors.onSurfaceVariant,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Expressive Wavy SeekBar
            WavySeekBar(
                progress = progress,
                isPlaying = playback.isPlaying,
                activeColor = dynamicColors.accent,
                trackColor = Color.White.copy(alpha = 0.2f),
                onSeek = { fraction ->
                    val targetMs = (fraction * playback.durationMs).toLong()
                    viewModel.playerController.seekTo(targetMs)
                },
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

            Spacer(Modifier.height(16.dp))

            // Main Transport Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = { viewModel.playerController.toggleShuffle() }) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Перемешать",
                        tint = if (playback.shuffleEnabled) dynamicColors.accent else dynamicColors.onSurfaceVariant,
                    )
                }

                IconButton(
                    onClick = { viewModel.playerController.skipPrevious() },
                    modifier = Modifier.size(52.dp),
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
                    onClick = { viewModel.playerController.togglePlayPause() },
                    size = 76.dp,
                    containerColor = dynamicColors.accent,
                    contentColor = dynamicColors.onAccent,
                )

                IconButton(
                    onClick = { viewModel.playerController.skipNext() },
                    modifier = Modifier.size(52.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Следующий",
                        tint = dynamicColors.onSurface,
                        modifier = Modifier.size(36.dp),
                    )
                }

                IconButton(onClick = { viewModel.playerController.cycleRepeatMode() }) {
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

            Spacer(Modifier.weight(0.6f))

            // Expressive bottom pill dock for Lyrics / Queue / Sleep Timer
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.White.copy(alpha = 0.08f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    PlayerDockChip(
                        icon = Icons.Rounded.Lyrics,
                        label = "Текст",
                        active = lyricsState.lyrics !is Lyrics.Empty,
                        accent = dynamicColors.accent,
                        onClick = { activeSheet = ActiveNowPlayingSheet.LYRICS },
                    )
                    PlayerDockChip(
                        icon = Icons.Rounded.QueueMusic,
                        label = "Очередь (${queue.size})",
                        active = false,
                        accent = dynamicColors.accent,
                        onClick = { activeSheet = ActiveNowPlayingSheet.QUEUE },
                    )
                    PlayerDockChip(
                        icon = Icons.Rounded.Bedtime,
                        label = "Таймер",
                        active = playback.sleepTimerRemainingMs != null,
                        accent = dynamicColors.accent,
                        onClick = { activeSheet = ActiveNowPlayingSheet.SLEEP_TIMER },
                    )
                }
            }
        }
    }

    // --- Queue Sheet with Drag-to-Reorder ---
    if (activeSheet == ActiveNowPlayingSheet.QUEUE) {
        QueueBottomSheet(
            queue = playback.queue,
            currentIndex = playback.currentIndex,
            coverUrlProvider = { viewModel.coverUrl(it, 180) },
            dynamicColors = dynamicColors,
            onDismiss = { activeSheet = ActiveNowPlayingSheet.NONE },
            onSelectIndex = { viewModel.playerController.skipToQueueIndex(it) },
            onMoveItem = { from, to -> viewModel.playerController.moveQueueItem(from, to) },
            onRemoveItem = { viewModel.playerController.removeQueueItem(it) },
            onSaveAsPlaylist = { showSaveQueueDialog = true },
        )
    }

    // --- Synced / Plain Lyrics Sheet ---
    if (activeSheet == ActiveNowPlayingSheet.LYRICS) {
        LyricsBottomSheet(
            song = song,
            lyricsState = lyricsState,
            positionMs = playback.positionMs,
            dynamicColors = dynamicColors,
            onSeekTo = { viewModel.playerController.seekTo(it) },
            onDismiss = { activeSheet = ActiveNowPlayingSheet.NONE },
        )
    }

    // --- Sleep Timer Sheet ---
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
private fun PlayerDockChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) accent else Color.White.copy(alpha = 0.78f),
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (active) accent else Color.White.copy(alpha = 0.85f),
        )
    }
}

@Composable
private fun QueueBottomSheet(
    queue: List<Song>,
    currentIndex: Int,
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
                        text = "Очередь воспроизведения",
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
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onSelectIndex(index) },
                        shape = MaterialTheme.shapes.small,
                        color = when {
                            isDragging -> dynamicColors.accent.copy(alpha = 0.25f)
                            isCurrent -> dynamicColors.accent.copy(alpha = 0.16f)
                            else -> Color.Transparent
                        },
                        shadowElevation = if (isDragging) 8.dp else 0.dp,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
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

                            Spacer(Modifier.width(6.dp))
                            CoverArtwork(
                                coverArtId = song.coverArtId,
                                coverArtUrl = coverUrlProvider(song.coverArtId),
                                contentDescription = song.title,
                                shape = RoundedCornerShape(10.dp),
                                sizePx = 180,
                                modifier = Modifier.size(44.dp),
                            )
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
private fun LyricsBottomSheet(
    song: Song,
    lyricsState: LyricsUiState,
    positionMs: Long,
    dynamicColors: DynamicPlayerColors,
    onSeekTo: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = dynamicColors.backgroundTop,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(580.dp)
                .padding(horizontal = 24.dp),
        ) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleLarge,
                color = dynamicColors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodySmall,
                color = dynamicColors.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))

            when {
                lyricsState.isLoading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularWavyProgressIndicator(color = dynamicColors.accent)
                    }
                }

                lyricsState.lyrics is Lyrics.Synced -> {
                    val lines = lyricsState.lyrics.lines
                    val activeIndex = remember(positionMs, lines) {
                        lines.indexOfLast { it.startMs <= positionMs + 150L }
                    }
                    val listState = rememberLazyListState()

                    LaunchedEffect(activeIndex) {
                        if (activeIndex >= 0) {
                            listState.animateScrollToItem(
                                index = (activeIndex - 2).coerceAtLeast(0),
                            )
                        }
                    }

                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(vertical = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        itemsIndexed(lines) { index, line ->
                            val isActive = index == activeIndex
                            val lineColor by animateColorAsState(
                                targetValue = when {
                                    isActive -> dynamicColors.onSurface
                                    index < activeIndex -> dynamicColors.onSurface.copy(alpha = 0.42f)
                                    else -> dynamicColors.onSurface.copy(alpha = 0.56f)
                                },
                                label = "lyricColor",
                            )
                            val scale by animateFloatAsState(
                                targetValue = if (isActive) 1.04f else 0.97f,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "lyricScale",
                            )

                            Text(
                                text = line.text.ifBlank { "•••" },
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontSize = if (isActive) 24.sp else 20.sp,
                                    lineHeight = 32.sp,
                                    fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                                ),
                                color = lineColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                    }
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable { onSeekTo(line.startMs) }
                                    .padding(vertical = 4.dp),
                            )
                        }
                    }
                }

                lyricsState.lyrics is Lyrics.Plain -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 36.dp),
                    ) {
                        Text(
                            text = lyricsState.lyrics.text,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 18.sp,
                                lineHeight = 29.sp,
                            ),
                            color = dynamicColors.onSurface.copy(alpha = 0.9f),
                        )
                    }
                }

                else -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Текст песни не найден на сервере",
                            style = MaterialTheme.typography.bodyLarge,
                            color = dynamicColors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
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
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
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
