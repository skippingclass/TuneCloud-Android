package com.tunecloud.app.ui.components

import android.graphics.Matrix
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.tunecloud.app.domain.model.MotionCoverInfo

/**
 * Apple Music animated motion cover artwork (backed by TuneCloud's `/api/cover/album/:id/motion.mp4`).
 * - Immediately displays crisp static [CoverArtwork] underneath (zero black flash).
 * - When [motionCover] is available and [enabled] is true, streams a muted looping hardware-decoded
 *   MP4 on a [TextureView] (cleanly clipped to [shape] and transformed smoothly with Compose layers)
 *   and crossfades it in once the first video frame renders.
 */
@OptIn(UnstableApi::class)
@Composable
fun AnimatedCoverArtwork(
    coverArtId: String?,
    coverArtUrl: String?,
    contentDescription: String?,
    motionCover: MotionCoverInfo?,
    enabled: Boolean,
    paused: Boolean,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    sizePx: Int = 1000,
    fallback: ArtworkFallback = ArtworkFallback.SONG,
) {
    val showVideo = enabled && motionCover != null

    Box(modifier = modifier.clip(shape)) {
        CoverArtwork(
            coverArtId = coverArtId,
            coverArtUrl = coverArtUrl,
            contentDescription = contentDescription,
            shape = shape,
            sizePx = sizePx,
            fallback = fallback,
            modifier = Modifier.fillMaxSize(),
        )

        if (showVideo && motionCover != null) {
            MotionVideoOverlay(
                motionCover = motionCover,
                paused = paused,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun MotionVideoOverlay(
    motionCover: MotionCoverInfo,
    paused: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var firstFrameRendered by remember(motionCover.videoUrl) { mutableStateOf(false) }
    var failed by remember(motionCover.videoUrl) { mutableStateOf(false) }
    var lifecycleResumed by remember { mutableStateOf(true) }
    var videoWidth by remember(motionCover.videoUrl) { mutableIntStateOf(0) }
    var videoHeight by remember(motionCover.videoUrl) { mutableIntStateOf(0) }

    val exoPlayer = remember(motionCover.videoUrl, motionCover.authToken) {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .apply {
                if (!motionCover.authToken.isNullOrBlank()) {
                    setDefaultRequestProperties(
                        mapOf("Authorization" to "Bearer ${motionCover.authToken}")
                    )
                }
            }
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                /* handleAudioFocus = */ false,
            )
            .build()
            .apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ONE
                setMediaItem(MediaItem.fromUri(motionCover.videoUrl))
                prepare()
            }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> lifecycleResumed = true
                Lifecycle.Event.ON_PAUSE -> lifecycleResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                firstFrameRendered = true
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoWidth = videoSize.width
                    videoHeight = videoSize.height
                }
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                failed = true
                firstFrameRendered = false
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.clearVideoSurface()
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer, paused, lifecycleResumed, failed) {
        exoPlayer.playWhenReady = !paused && lifecycleResumed && !failed
    }

    val videoAlpha by animateFloatAsState(
        targetValue = if (firstFrameRendered && !failed) 1f else 0f,
        animationSpec = tween(durationMillis = 360),
        label = "motionCoverAlpha",
    )

    if (!failed) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = false
                    exoPlayer.setVideoTextureView(this)
                }
            },
            update = { textureView ->
                exoPlayer.setVideoTextureView(textureView)
                applyCenterCropTransform(textureView, videoWidth, videoHeight)
            },
            modifier = modifier.graphicsLayer { alpha = videoAlpha },
        )
    }
}

private fun applyCenterCropTransform(
    textureView: TextureView,
    videoWidth: Int,
    videoHeight: Int,
) {
    val viewW = textureView.width.toFloat()
    val viewH = textureView.height.toFloat()
    if (viewW <= 0f || viewH <= 0f || videoWidth <= 0 || videoHeight <= 0) return

    val videoRatio = videoWidth.toFloat() / videoHeight.toFloat()
    val viewRatio = viewW / viewH
    val scaleX: Float
    val scaleY: Float
    if (videoRatio > viewRatio) {
        scaleX = videoRatio / viewRatio
        scaleY = 1f
    } else {
        scaleX = 1f
        scaleY = viewRatio / videoRatio
    }

    val matrix = Matrix()
    matrix.setScale(scaleX, scaleY, viewW / 2f, viewH / 2f)
    textureView.setTransform(matrix)
}
