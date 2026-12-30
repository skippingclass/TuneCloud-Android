package com.tunecloud.app.ui.components

import android.content.Context
import android.graphics.Matrix
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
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
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import com.tunecloud.app.domain.model.MotionCoverInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

private const val MAX_MOTION_CACHE_BYTES = 120L * 1024L * 1024L

/**
 * Apple Music animated motion cover artwork (backed by TuneCloud's `/api/cover/album/:id/motion.mp4`).
 * - Immediately displays crisp static [CoverArtwork] underneath (zero black flash).
 * - Downloads the short MP4 once into `cacheDir/motion_covers` and loops it straight from local
 *   disk so looping is 100% seamless with zero HTTP re-buffering stalls or FLAC bandwidth contention.
 * - Binds `TextureView` strictly once per player instance (never re-binding on 250ms recompositions).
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
    staticCoverModifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    sizePx: Int = 1000,
    fallback: ArtworkFallback = ArtworkFallback.SONG,
) {
    Box(modifier = modifier.clip(shape)) {
        CoverArtwork(
            coverArtId = coverArtId,
            coverArtUrl = coverArtUrl,
            contentDescription = contentDescription,
            shape = shape,
            sizePx = sizePx,
            fallback = fallback,
            modifier = staticCoverModifier.fillMaxSize(),
        )

        if (enabled && motionCover != null) {
            MotionVideoOverlay(
                motionCover = motionCover,
                paused = paused,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private data class PreparedMotionVideo(
    val file: File,
    val startOffsetMs: Long,
)

@OptIn(UnstableApi::class)
@Composable
private fun MotionVideoOverlay(
    motionCover: MotionCoverInfo,
    paused: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var preparedVideo by remember(motionCover.videoUrl) { mutableStateOf<PreparedMotionVideo?>(null) }
    var failed by remember(motionCover.videoUrl) { mutableStateOf(false) }

    // Download once to local disk cache and detect Apple Music fMP4 leading tfdt gap (often ~10.04s)
    LaunchedEffect(motionCover.videoUrl, motionCover.authToken) {
        failed = false
        val prepared = withContext(Dispatchers.IO) {
            val cached = downloadOrGetCachedMotionMp4(context, motionCover)
            if (cached != null && cached.exists() && cached.length() > 0L) {
                PreparedMotionVideo(
                    file = cached,
                    startOffsetMs = detectFirstVideoSampleMs(cached),
                )
            } else {
                null
            }
        }
        if (prepared != null) {
            preparedVideo = prepared
        } else {
            failed = true
        }
    }

    val video = preparedVideo
    if (failed || video == null) return
    val file = video.file

    var firstFrameRendered by remember(file.absolutePath) { mutableStateOf(false) }
    var lifecycleResumed by remember { mutableStateOf(true) }
    var videoWidth by remember(file.absolutePath) { mutableIntStateOf(0) }
    var videoHeight by remember(file.absolutePath) { mutableIntStateOf(0) }

    val exoPlayer = remember(file.absolutePath, video.startOffsetMs) {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 1_500,
                /* maxBufferMs = */ 10_000,
                /* bufferForPlaybackMs = */ 200,
                /* bufferForPlaybackAfterRebufferMs = */ 200,
            )
            .build()

        val itemBuilder = MediaItem.Builder().setUri(Uri.fromFile(file))
        if (video.startOffsetMs > 250L) {
            // Clip Apple Music HLS-fMP4 dead leading tfdt offset (typically ~10.04s) so start & loop never freeze
            itemBuilder.setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(video.startOffsetMs)
                    .build()
            )
        }

        ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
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
                setMediaItem(itemBuilder.build())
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

            override fun onPlayerError(error: PlaybackException) {
                // Corrupt partial file? Delete so next attempt fetches cleanly
                runCatching { file.delete() }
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

    var lastTransformKey by remember(file.absolutePath) { mutableStateOf("") }

    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = false
                tag = exoPlayer
                exoPlayer.setVideoTextureView(this)
                addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                    val tv = v as TextureView
                    val key = "${tv.width}x${tv.height}_${videoWidth}x${videoHeight}"
                    if (key != lastTransformKey && tv.width > 0 && tv.height > 0 && videoWidth > 0 && videoHeight > 0) {
                        lastTransformKey = key
                        applyCenterCropTransform(tv, videoWidth, videoHeight)
                    }
                }
            }
        },
        update = { textureView ->
            // ONLY re-attach TextureView if the ExoPlayer instance actually changed!
            if (textureView.tag !== exoPlayer) {
                textureView.tag = exoPlayer
                exoPlayer.setVideoTextureView(textureView)
            }
            val key = "${textureView.width}x${textureView.height}_${videoWidth}x${videoHeight}"
            if (key != lastTransformKey && textureView.width > 0 && textureView.height > 0 && videoWidth > 0 && videoHeight > 0) {
                lastTransformKey = key
                applyCenterCropTransform(textureView, videoWidth, videoHeight)
            }
        },
        modifier = modifier.graphicsLayer { alpha = videoAlpha },
    )
}

private fun detectFirstVideoSampleMs(file: File): Long {
    val extractor = MediaExtractor()
    return try {
        extractor.setDataSource(file.absolutePath)
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)
            if (mime?.startsWith("video/") == true) {
                extractor.selectTrack(i)
                val firstUs = extractor.sampleTime
                if (firstUs > 0L) {
                    return firstUs / 1_000L
                }
                break
            }
        }
        0L
    } catch (_: Throwable) {
        0L
    } finally {
        runCatching { extractor.release() }
    }
}

private fun downloadOrGetCachedMotionMp4(
    context: Context,
    motionCover: MotionCoverInfo,
): File? {
    val dir = File(context.cacheDir, "motion_covers").apply { mkdirs() }
    val key = sha1Hex(motionCover.videoUrl)
    val target = File(dir, "$key.mp4")

    if (target.exists() && target.length() > 1024L) {
        target.setLastModified(System.currentTimeMillis())
        return target
    }

    val temp = File(dir, "$key.tmp")
    return runCatching {
        val conn = (URL(motionCover.videoUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            if (!motionCover.authToken.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer ${motionCover.authToken}")
            }
        }
        try {
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.use { input ->
                temp.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            }
        } finally {
            conn.disconnect()
        }

        if (temp.length() <= 1024L) {
            temp.delete()
            return null
        }
        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        trimMotionCacheIfNeeded(dir)
        target
    }.onFailure {
        runCatching { temp.delete() }
    }.getOrNull()
}

private fun trimMotionCacheIfNeeded(dir: File) {
    val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".mp4") } ?: return
    var total = files.sumOf { it.length() }
    if (total <= MAX_MOTION_CACHE_BYTES) return
    files.sortBy { it.lastModified() }
    for (file in files) {
        if (total <= (MAX_MOTION_CACHE_BYTES * 0.75).toLong()) break
        val len = file.length()
        if (file.delete()) total -= len
    }
}

private fun sha1Hex(input: String): String {
    val bytes = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }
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
