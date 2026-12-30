package com.tunecloud.app.ui.screens.nowplaying

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.tunecloud.app.player.PlaybackUiState
import com.tunecloud.app.ui.components.ArtworkFallback
import com.tunecloud.app.ui.components.CoverArtwork
import com.tunecloud.app.ui.theme.DynamicPlayerColors
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun FloatingMiniPlayer(
    playbackState: PlaybackUiState,
    coverUrl: String?,
    dynamicColors: DynamicPlayerColors,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleStar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val song = playbackState.currentSong ?: return
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }

    val animX by animateFloatAsState(
        targetValue = dragX,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "miniDragX",
    )
    val animY by animateFloatAsState(
        targetValue = dragY,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "miniDragY",
    )

    val playCorner by animateDpAsState(
        targetValue = if (playbackState.isPlaying) 12.dp else 20.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "miniPlayCorner",
    )
    val heartScale by animateFloatAsState(
        targetValue = if (song.starred) 1.12f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "miniHeartScale",
    )
    val waveAmp by animateFloatAsState(
        targetValue = if (playbackState.isPlaying) 0.7f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "miniWaveAmp",
    )

    val progress = if (playbackState.durationMs > 0L) {
        (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val strokePx = with(density) { 2.5.dp.toPx() }

    with(sharedTransitionScope) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .offset { IntOffset(animX.roundToInt(), animY.roundToInt()) }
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
                .clip(RoundedCornerShape(22.dp))
                .clickable(onClick = onExpand)
                .pointerInput(song.id) {
                    detectDragGestures(
                        onDrag = { change, dragAmount ->
                            change.consume()
                            if (abs(dragAmount.y) > abs(dragAmount.x) && dragAmount.y < 0f) {
                                dragY = (dragY + dragAmount.y).coerceIn(-120f, 0f)
                            } else if (abs(dragY) < 16f) {
                                dragX = (dragX + dragAmount.x).coerceIn(-130f, 130f)
                            }
                        },
                        onDragEnd = {
                            when {
                                dragY < -48f -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onExpand()
                                }
                                dragX < -65f -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onSkipNext()
                                }
                                dragX > 65f -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onSkipPrevious()
                                }
                            }
                            dragX = 0f
                            dragY = 0f
                        },
                        onDragCancel = {
                            dragX = 0f
                            dragY = 0f
                        },
                    )
                },
            shape = RoundedCornerShape(22.dp),
            color = dynamicColors.surfaceContainer,
            border = BorderStroke(0.8.dp, dynamicColors.hairlineBorder),
            tonalElevation = 8.dp,
            shadowElevation = 12.dp,
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoverArtwork(
                        coverArtId = song.coverArtId,
                        coverArtUrl = coverUrl,
                        contentDescription = song.title,
                        shape = RoundedCornerShape(12.dp),
                        sizePx = 220,
                        fallback = ArtworkFallback.SONG,
                        modifier = Modifier
                            .size(44.dp)
                            .sharedElement(
                                sharedContentState = rememberSharedContentState(key = "player_artwork_${song.id}"),
                                animatedVisibilityScope = animatedVisibilityScope,
                                boundsTransform = { _, _ ->
                                    spring(
                                        dampingRatio = Spring.DampingRatioLowBouncy,
                                        stiffness = Spring.StiffnessMediumLow,
                                    )
                                },
                            ),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = dynamicColors.onSurface,
                            maxLines = 1,
                            modifier = Modifier
                                .sharedBounds(
                                    sharedContentState = rememberSharedContentState(key = "player_title_${song.id}"),
                                    animatedVisibilityScope = animatedVisibilityScope,
                                )
                                .basicMarquee(),
                        )
                        Text(
                            text = song.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = dynamicColors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    // Favorite (Like) quick button
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleStar()
                        },
                        modifier = Modifier
                            .size(34.dp)
                            .graphicsLayer {
                                scaleX = heartScale
                                scaleY = heartScale
                            },
                    ) {
                        Icon(
                            imageVector = if (song.starred) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Избранное",
                            tint = if (song.starred) dynamicColors.accent else dynamicColors.onSurfaceVariant,
                            modifier = Modifier.size(19.dp),
                        )
                    }

                    IconButton(
                        onClick = onSkipPrevious,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Предыдущий трек",
                            tint = dynamicColors.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    Surface(
                        onClick = onTogglePlayPause,
                        shape = RoundedCornerShape(playCorner),
                        color = dynamicColors.accent,
                        contentColor = dynamicColors.onAccent,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playbackState.isPlaying) "Пауза" else "Играть",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    IconButton(
                        onClick = onSkipNext,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Следующий трек",
                            tint = dynamicColors.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                LinearWavyProgressIndicator(
                    progress = { progress },
                    color = dynamicColors.accent,
                    trackColor = Color.White.copy(alpha = 0.10f),
                    stroke = Stroke(width = strokePx, cap = StrokeCap.Round),
                    trackStroke = Stroke(width = strokePx, cap = StrokeCap.Round),
                    amplitude = { waveAmp },
                    wavelength = 18.dp,
                    waveSpeed = if (playbackState.isPlaying) 14.dp else 0.dp,
                    stopSize = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .height(5.dp),
                )
                Spacer(Modifier.height(3.dp))
            }
        }
    }
}
