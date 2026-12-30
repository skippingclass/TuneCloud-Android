package com.tunecloud.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tunecloud.app.R
import com.tunecloud.app.ui.theme.tr

/**
 * Material 3 Expressive + Namida morphing Play/Pause button:
 * - Soft luminous halo glow behind the button (signature Namida touch) that breathes while playing.
 * - Spring corner morphing: perfect circle when paused ↔ expressive rounded squircle when playing.
 * - Bouncy press feedback + native M3E LoadingIndicator when buffering.
 */
@Composable
fun MorphingPlayPauseButton(
    isPlaying: Boolean,
    isBuffering: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 74.dp,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    showGlowAura: Boolean = true,
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val cornerRadius by animateDpAsState(
        targetValue = if (isPlaying) size * 0.30f else size * 0.5f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "morphCorner",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.89f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "pressScale",
    )

    val infinite = rememberInfiniteTransition(label = "glowPulse")
    val pulse by infinite.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "haloPulse",
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (isPlaying && showGlowAura) 0.42f else if (showGlowAura) 0.18f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "glowAlpha",
    )

    Box(
        modifier = modifier.size(if (showGlowAura) size + 26.dp else size),
        contentAlignment = Alignment.Center,
    ) {
        if (showGlowAura && glowAlpha > 0.01f) {
            Canvas(
                modifier = Modifier
                    .size(size + 26.dp)
                    .graphicsLayer {
                        val s = if (isPlaying) pulse else 1f
                        scaleX = s
                        scaleY = s
                    },
            ) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            containerColor.copy(alpha = glowAlpha),
                            containerColor.copy(alpha = glowAlpha * 0.35f),
                            Color.Transparent,
                        ),
                    ),
                )
            }
        }

        Surface(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            },
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
            shape = RoundedCornerShape(cornerRadius),
            color = containerColor,
            contentColor = contentColor,
            shadowElevation = 8.dp,
            interactionSource = interactionSource,
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isBuffering) {
                    LoadingIndicator(
                        color = contentColor,
                        modifier = Modifier.size(size * 0.52f),
                    )
                } else {
                    AnimatedContent(
                        targetState = isPlaying,
                        transitionSpec = {
                            (scaleIn(
                                initialScale = 0.65f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                            ) + fadeIn()) togetherWith
                                (scaleOut(targetScale = 0.65f) + fadeOut())
                        },
                        label = "playPauseIcon",
                    ) { playing ->
                        Icon(
                            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = tr(if (playing) R.string.common_pause else R.string.common_play),
                            modifier = Modifier.size(size * 0.46f),
                        )
                    }
                }
            }
        }
    }
}
