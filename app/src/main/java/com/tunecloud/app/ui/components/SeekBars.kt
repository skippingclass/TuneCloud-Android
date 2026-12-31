package com.tunecloud.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.tunecloud.app.domain.model.SeekBarStyle
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * Multi-style seekbar switcher driven by Design Lab settings.
 */
@Composable
fun PlayerSeekBar(
    style: SeekBarStyle,
    songSeed: String,
    progress: Float,
    isPlaying: Boolean,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = Color.White.copy(alpha = 0.20f),
) {
    AnimatedContent(
        targetState = style,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "seekBarStyleSwitch",
        modifier = modifier,
    ) { activeStyle ->
        when (activeStyle) {
            SeekBarStyle.WAVY_M3E -> WavySeekBar(
                progress = progress,
                isPlaying = isPlaying,
                onSeek = onSeek,
                activeColor = activeColor,
                trackColor = trackColor,
            )

            SeekBarStyle.WAVEFORM_NAMIDA -> WaveformSeekBar(
                songSeed = songSeed,
                progress = progress,
                isPlaying = isPlaying,
                onSeek = onSeek,
                activeColor = activeColor,
                trackColor = trackColor,
            )

            SeekBarStyle.SLIM_SPOTIFY -> SlimSpotifySeekBar(
                progress = progress,
                onSeek = onSeek,
                activeColor = activeColor,
                trackColor = trackColor,
            )
        }
    }
}

/**
 * Namida-inspired symmetric vertical waveform bars with interactive tap & drag scrubbing.
 */
@Composable
fun WaveformSeekBar(
    songSeed: String,
    progress: Float,
    isPlaying: Boolean,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = Color.White.copy(alpha = 0.22f),
) {
    val haptic = LocalHapticFeedback.current
    val latestOnSeek by rememberUpdatedState(onSeek)
    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }
    val displayed = if (isDragging) dragProgress else progress.coerceIn(0f, 1f)

    // Deterministic musical envelope waveform per track
    val bars = remember(songSeed) {
        val rng = Random(songSeed.hashCode())
        val count = 58
        FloatArray(count) { i ->
            val t = i.toFloat() / (count - 1)
            val edgeEnvelope = sin(t * Math.PI).toFloat().coerceIn(0.18f, 1f)
            val phrase = 0.55f + 0.45f * abs(sin(t * 11.5f + rng.nextFloat() * 0.4f)).toFloat()
            val detail = 0.42f + rng.nextFloat() * 0.58f
            (edgeEnvelope * phrase * detail).coerceIn(0.14f, 1f)
        }
    }

    val activeScale by animateFloatAsState(
        targetValue = if (isPlaying || isDragging) 1f else 0.72f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "waveformScale",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    latestOnSeek(frac)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragProgress = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragProgress = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        isDragging = false
                        latestOnSeek(dragProgress)
                    },
                    onDragCancel = { isDragging = false },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
        ) {
            val count = bars.size
            val slotW = size.width / count
            val barW = (slotW * 0.52f).coerceAtLeast(2.dp.toPx())
            val midY = size.height / 2f
            val corner = CornerRadius(barW / 2f, barW / 2f)
            val playheadIdx = (displayed * count).toInt().coerceIn(0, count - 1)

            for (i in 0 until count) {
                val frac = i.toFloat() / count.toFloat()
                val isPlayed = frac <= displayed
                val distFromPlayhead = abs(i - playheadIdx)
                val highlightBoost = if (distFromPlayhead == 0 && isDragging) 1.22f else 1f
                val barH = (size.height * bars[i] * activeScale * highlightBoost)
                    .coerceIn(4.dp.toPx(), size.height)
                val x = i * slotW + (slotW - barW) / 2f
                val y = midY - barH / 2f
                val barColor = when {
                    distFromPlayhead == 0 -> activeColor
                    isPlayed -> activeColor.copy(alpha = 0.88f)
                    else -> trackColor
                }
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, y),
                    size = Size(barW, barH),
                    cornerRadius = corner,
                )
            }
        }
    }
}

/**
 * Clean Spotify / TuneCloud minimalist seekbar: thin track that smoothly thickens
 * and reveals a spring-scaled thumb when touched or scrubbed.
 */
@Composable
fun SlimSpotifySeekBar(
    progress: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = Color.White,
    trackColor: Color = Color.White.copy(alpha = 0.22f),
) {
    val haptic = LocalHapticFeedback.current
    val latestOnSeek by rememberUpdatedState(onSeek)
    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }
    val displayed = if (isDragging) dragProgress else progress.coerceIn(0f, 1f)

    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 6.5.dp else 3.5.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "slimTrackH",
    )
    val thumbRadius by animateDpAsState(
        targetValue = if (isDragging) 8.dp else 5.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "slimThumbR",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    latestOnSeek(frac)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragProgress = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragProgress = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        isDragging = false
                        latestOnSeek(dragProgress)
                    },
                    onDragCancel = { isDragging = false },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp),
        ) {
            val h = trackHeight.toPx()
            val y = (size.height - h) / 2f
            val r = CornerRadius(h / 2f, h / 2f)
            val fillW = size.width * displayed

            drawRoundRect(
                color = trackColor,
                topLeft = Offset(0f, y),
                size = Size(size.width, h),
                cornerRadius = r,
            )
            if (fillW > 0f) {
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(0f, y),
                    size = Size(fillW, h),
                    cornerRadius = r,
                )
            }
            val thumbR = thumbRadius.toPx()
            val maxThumbX = (size.width - thumbR).coerceAtLeast(thumbR)
            drawCircle(
                color = activeColor,
                radius = thumbR,
                center = Offset(fillW.coerceIn(thumbR, maxThumbX), size.height / 2f),
            )
        }
    }
}
