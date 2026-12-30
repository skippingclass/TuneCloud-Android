package com.tunecloud.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tunecloud.app.R
import com.tunecloud.app.ui.theme.DynamicPlayerColors
import com.tunecloud.app.ui.theme.tr
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Tactile Material 3 Expressive spring press feedback modifier.
 */
fun Modifier.expressiveClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.96f,
    hapticEnabled: Boolean = false,
    onClick: () -> Unit,
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "expressivePressScale",
    )

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = null,
            onClick = {
                if (hapticEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onClick()
            },
        )
}

/**
 * Authentic TuneCloud 3-bar emblem (matches skippingclass/TuneCloud favicon.svg)
 * with optional smooth harmonic breathing animation.
 */
@Composable
fun TuneCloudLogoMark(
    modifier: Modifier = Modifier,
    barColor: Color = Color.White,
    animated: Boolean = false,
) {
    val infinite = rememberInfiniteTransition(label = "tcLogo")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "logoPhase",
    )

    Canvas(modifier = modifier) {
        val unit = size.minDimension / 64f
        val barWidth = 6.5f * unit
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)

        val bars = listOf(
            Triple(16f, 25f, 20f),
            Triple(29f, 14f, 36f),
            Triple(42f, 21f, 23f),
        )

        bars.forEachIndexed { idx, (x, baseY, baseH) ->
            val wave = if (animated) sin(phase + idx * 1.15f) * 3.8f else 0f
            val h = (baseH + wave).coerceIn(12f, 44f)
            val y = baseY - (h - baseH) / 2f
            drawRoundRect(
                color = barColor,
                topLeft = Offset(x * unit, y * unit),
                size = Size(barWidth, h * unit),
                cornerRadius = radius,
            )
        }
    }
}

/**
 * Live 3-bar equalizer indicator for the currently playing track row.
 */
@Composable
fun AnimatedEqBars(
    isPlaying: Boolean,
    color: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier.size(18.dp),
) {
    val infinite = rememberInfiniteTransition(label = "eqBars")
    val b1 by infinite.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "eq1",
    )
    val b2 by infinite.animateFloat(
        initialValue = 0.88f,
        targetValue = 0.22f,
        animationSpec = infiniteRepeatable(
            animation = tween(560, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "eq2",
    )
    val b3 by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.82f,
        animationSpec = infiniteRepeatable(
            animation = tween(480, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "eq3",
    )

    val amp by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "eqAmp",
    )

    Canvas(modifier = modifier) {
        val barW = size.width * 0.22f
        val gap = (size.width - barW * 3f) / 2f
        val heights = listOf(
            0.35f + (b1 - 0.35f) * amp,
            0.60f + (b2 - 0.60f) * amp,
            0.42f + (b3 - 0.42f) * amp,
        )
        heights.forEachIndexed { idx, frac ->
            val h = size.height * frac.coerceIn(0.18f, 1f)
            val x = idx * (barW + gap)
            drawRoundRect(
                color = color,
                topLeft = Offset(x, size.height - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
            )
        }
    }
}

/**
 * Living Kawarp / Namida inspired liquid artwork ambience.
 * Three large luminous radial orbs derived from the track's cover art drift slowly while playing.
 */
@Composable
fun LiquidAmbientBackground(
    colors: DynamicPlayerColors,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "liquidBg")
    val t by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orbPhase",
    )
    val energy by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.35f,
        animationSpec = spring(stiffness = Spring.StiffnessVeryLow),
        label = "orbEnergy",
    )

    Canvas(modifier = modifier) {
        // Base deep vertical atmospheric gradient
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    colors.backgroundTop,
                    colors.backgroundBottom,
                    Color(0xFF07070A),
                ),
            ),
        )

        val w = size.width
        val h = size.height

        // Orb 1: top-left / top-center vibrant bloom
        val c1 = Offset(
            x = w * (0.28f + 0.22f * cos(t) * energy),
            y = h * (0.18f + 0.10f * sin(t * 1.2f) * energy),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    colors.orbPrimary.copy(alpha = 0.42f * (0.65f + 0.35f * energy)),
                    colors.orbPrimary.copy(alpha = 0.12f),
                    Color.Transparent,
                ),
                center = c1,
                radius = w * 0.85f,
            ),
            radius = w * 0.85f,
            center = c1,
        )

        // Orb 2: mid-right secondary glow
        val c2 = Offset(
            x = w * (0.80f - 0.20f * sin(t * 0.9f) * energy),
            y = h * (0.44f + 0.12f * cos(t * 0.8f) * energy),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    colors.orbSecondary.copy(alpha = 0.34f * (0.65f + 0.35f * energy)),
                    colors.orbSecondary.copy(alpha = 0.08f),
                    Color.Transparent,
                ),
                center = c2,
                radius = w * 0.78f,
            ),
            radius = w * 0.78f,
            center = c2,
        )

        // Orb 3: subtle bottom warmth behind controls
        val c3 = Offset(
            x = w * (0.46f + 0.16f * sin(t * 0.7f + 1.4f) * energy),
            y = h * (0.82f - 0.07f * cos(t * 1.1f) * energy),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    colors.orbTertiary.copy(alpha = 0.28f),
                    Color.Transparent,
                ),
                center = c3,
                radius = w * 0.75f,
            ),
            radius = w * 0.75f,
            center = c3,
        )
    }
}

/**
 * Spring-animated favorite heart with subtle burst ring on like.
 */
@Composable
fun HeartBurstButton(
    starred: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    iconSize: Dp = 24.dp,
) {
    val haptic = LocalHapticFeedback.current
    val burst = remember { Animatable(0f) }
    var previousStarred by remember { mutableStateOf(starred) }

    LaunchedEffect(starred) {
        if (starred && !previousStarred) {
            burst.snapTo(0f)
            burst.animateTo(1f, animationSpec = tween(420, easing = FastOutSlowInEasing))
        }
        previousStarred = starred
    }

    val scale by animateFloatAsState(
        targetValue = if (starred) 1.12f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "heartScale",
    )

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        if (burst.value in 0.01f..0.99f) {
            Canvas(modifier = Modifier.size(iconSize * 1.9f)) {
                val progress = burst.value
                val alpha = (1f - progress).coerceIn(0f, 1f)
                drawCircle(
                    color = activeColor.copy(alpha = alpha * 0.55f),
                    radius = (size.minDimension / 2f) * (0.4f + 0.6f * progress),
                    style = Stroke(width = 2.5.dp.toPx() * (1f - progress * 0.7f)),
                )
            }
        }
        IconButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onToggle()
            },
            modifier = Modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        ) {
            Icon(
                imageVector = if (starred) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = tr(R.string.common_favorite),
                tint = if (starred) activeColor else inactiveColor,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/**
 * Material 3 Expressive morphing polygon loading indicator.
 */
@Composable
fun ExpressiveLoader(
    modifier: Modifier = Modifier,
    contained: Boolean = true,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    if (contained) {
        ContainedLoadingIndicator(
            modifier = modifier,
            indicatorColor = color,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    } else {
        LoadingIndicator(
            modifier = modifier,
            color = color,
        )
    }
}
