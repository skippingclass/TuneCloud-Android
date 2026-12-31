package com.tunecloud.app.ui.components

import android.content.Context
import android.graphics.Matrix
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.security.MessageDigest

private const val MAX_MOTION_CACHE_BYTES = 120L * 1024L * 1024L
private const val CACHE_VERSION_PREFIX = "v2_"

/**
 * Apple Music animated motion cover artwork (backed by TuneCloud's `/api/cover/album/:id/motion.mp4`).
 * - Downloads the short MP4 once into `cacheDir/motion_covers` and remuxes the video track into a
 *   clean zero-PTS standard MP4 (`MediaExtractor` + `MediaMuxer`) so Apple Music's HLS fMP4 `tfdt`
 *   lead-in gap (~10.04s) and fragment loop stalls are completely eliminated.
 * - Renders `TextureView` at full `alpha = 1f` (`isOpaque = true`) underneath a static cover veil
 *   that crossfades out once `onRenderedFirstFrame()` fires — prevents Android HWUI from suppressing
 *   `TextureView` compositing while eliminating any black flash.
 * - Includes a lightweight stall watchdog so looping never freezes on pause/resume or track change.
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
    var firstFrameReady by remember(motionCover?.videoUrl, enabled) { mutableStateOf(false) }

    val veilAlpha by animateFloatAsState(
        targetValue = if (enabled && motionCover != null && firstFrameReady) 0f else 1f,
        animationSpec = tween(durationMillis = 280),
        label = "motionVeilAlpha",
    )

    Box(modifier = modifier.clip(shape)) {
        // Base static artwork (carries sharedElement cleanly and serves as fallback on error/disabled)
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
                onFirstFrameRendered = { firstFrameReady = true },
                onPlaybackReset = { firstFrameReady = false },
                modifier = Modifier.fillMaxSize(),
            )

            // Top veil fades away smoothly once TextureView renders frame 1; TextureView stays alpha = 1f!
            if (veilAlpha > 0.01f) {
                CoverArtwork(
                    coverArtId = coverArtId,
                    coverArtUrl = coverArtUrl,
                    contentDescription = null,
                    shape = shape,
                    sizePx = sizePx,
                    fallback = fallback,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = veilAlpha },
                )
            }
        }
    }
}

private data class PreparedMotionVideo(
    val file: File,
    val fallbackClipStartMs: Long,
)

@OptIn(UnstableApi::class)
@Composable
private fun MotionVideoOverlay(
    motionCover: MotionCoverInfo,
    paused: Boolean,
    onFirstFrameRendered: () -> Unit,
    onPlaybackReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var preparedVideo by remember(motionCover.videoUrl) { mutableStateOf<PreparedMotionVideo?>(null) }
    var failed by remember(motionCover.videoUrl) { mutableStateOf(false) }

    LaunchedEffect(motionCover.videoUrl, motionCover.authToken) {
        failed = false
        onPlaybackReset()
        val prepared = withContext(Dispatchers.IO) {
            downloadAndNormalizeMotionMp4(context, motionCover)
        }
        if (prepared != null && prepared.file.exists() && prepared.file.length() > 0L) {
            preparedVideo = prepared
        } else {
            failed = true
        }
    }

    val video = preparedVideo
    if (failed || video == null) return
    val file = video.file

    var lifecycleResumed by remember { mutableStateOf(true) }
    var videoWidth by remember(file.absolutePath) { mutableIntStateOf(0) }
    var videoHeight by remember(file.absolutePath) { mutableIntStateOf(0) }

    val exoPlayer = remember(file.absolutePath, video.fallbackClipStartMs) {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 1_200,
                /* maxBufferMs = */ 8_000,
                /* bufferForPlaybackMs = */ 150,
                /* bufferForPlaybackAfterRebufferMs = */ 150,
            )
            .build()

        val itemBuilder = MediaItem.Builder().setUri(Uri.fromFile(file))
        if (video.fallbackClipStartMs > 250L) {
            itemBuilder.setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(video.fallbackClipStartMs)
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
                // Pure video-only silent clock so AudioTrack sink can never stall video frames
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .build()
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
                onFirstFrameRendered()
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoWidth = videoSize.width
                    videoHeight = videoSize.height
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                runCatching { file.delete() }
                failed = true
                onPlaybackReset()
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.clearVideoSurface()
            exoPlayer.release()
        }
    }

    val shouldPlay = !paused && lifecycleResumed && !failed

    LaunchedEffect(exoPlayer, shouldPlay) {
        if (shouldPlay) {
            if (exoPlayer.playbackState == Player.STATE_IDLE || exoPlayer.playbackState == Player.STATE_ENDED) {
                exoPlayer.seekTo(0L)
                exoPlayer.prepare()
            }
            exoPlayer.playWhenReady = true
            exoPlayer.play()
        } else {
            exoPlayer.playWhenReady = false
            exoPlayer.pause()
        }
    }

    // Lightweight stall watchdog: recovers automatically if HW decoder stalls across loop boundary or surface rebind
    LaunchedEffect(exoPlayer, shouldPlay) {
        if (!shouldPlay) return@LaunchedEffect
        var lastPos = -1L
        var stalledTicks = 0
        while (isActive) {
            delay(1_200L)
            val state = exoPlayer.playbackState
            val pos = exoPlayer.currentPosition
            if (state == Player.STATE_ENDED || state == Player.STATE_IDLE) {
                exoPlayer.seekTo(0L)
                exoPlayer.prepare()
                exoPlayer.play()
                stalledTicks = 0
                lastPos = -1L
            } else if (pos == lastPos && exoPlayer.playWhenReady) {
                stalledTicks++
                if (stalledTicks >= 2) {
                    exoPlayer.seekTo(0L)
                    exoPlayer.prepare()
                    exoPlayer.play()
                    stalledTicks = 0
                }
            } else {
                stalledTicks = 0
            }
            lastPos = pos
        }
    }

    var lastTransformKey by remember(file.absolutePath) { mutableStateOf("") }

    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = true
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
        modifier = modifier,
    )
}

/**
 * Downloads the Apple Music motion MP4 once and remuxes its video track into a clean zero-PTS
 * standard MP4 (`v2_<sha1>.mp4`) so `tfdt` 10s lead-in offsets and fMP4 loop stalls cannot happen.
 */
private fun downloadAndNormalizeMotionMp4(
    context: Context,
    motionCover: MotionCoverInfo,
): PreparedMotionVideo? {
    val dir = File(context.cacheDir, "motion_covers").apply { mkdirs() }
    val key = sha1Hex(motionCover.videoUrl)
    val cleanTarget = File(dir, "${CACHE_VERSION_PREFIX}$key.mp4")

    if (cleanTarget.exists() && cleanTarget.length() > 1024L) {
        cleanTarget.setLastModified(System.currentTimeMillis())
        return PreparedMotionVideo(file = cleanTarget, fallbackClipStartMs = 0L)
    }

    // Remove legacy un-remuxed cache file for the same URL if present
    runCatching { File(dir, "$key.mp4").takeIf { it.exists() }?.delete() }

    val rawTemp = File(dir, "$key.raw.tmp")
    val muxTemp = File(dir, "${CACHE_VERSION_PREFIX}$key.mux.tmp")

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
                rawTemp.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            }
        } finally {
            conn.disconnect()
        }

        if (rawTemp.length() <= 1024L) {
            rawTemp.delete()
            return null
        }

        // Remux into a zero-based non-fragmented standard MP4 (takes ~15ms, fixes all 10s tfdt stalls)
        val remuxedOk = remuxToZeroBasedMp4(rawTemp, muxTemp) && muxTemp.length() > 1024L
        if (remuxedOk) {
            runCatching { rawTemp.delete() }
            if (cleanTarget.exists()) cleanTarget.delete()
            if (!muxTemp.renameTo(cleanTarget)) {
                muxTemp.copyTo(cleanTarget, overwrite = true)
                muxTemp.delete()
            }
            trimMotionCacheIfNeeded(dir)
            PreparedMotionVideo(file = cleanTarget, fallbackClipStartMs = 0L)
        } else {
            runCatching { muxTemp.delete() }
            val fallbackFile = File(dir, "${CACHE_VERSION_PREFIX}${key}_raw.mp4")
            if (fallbackFile.exists()) fallbackFile.delete()
            if (!rawTemp.renameTo(fallbackFile)) {
                rawTemp.copyTo(fallbackFile, overwrite = true)
                rawTemp.delete()
            }
            trimMotionCacheIfNeeded(dir)
            PreparedMotionVideo(
                file = fallbackFile,
                fallbackClipStartMs = detectFirstVideoSampleMs(fallbackFile),
            )
        }
    }.onFailure {
        runCatching { rawTemp.delete() }
        runCatching { muxTemp.delete() }
    }.getOrNull()
}

private fun remuxToZeroBasedMp4(sourceFile: File, outputFile: File): Boolean {
    // Pass 1: find the video track index and minimum PTS (handles B-frames cleanly in <2ms)
    var videoTrackIdx = -1
    var videoFormat: MediaFormat? = null
    var minPtsUs = Long.MAX_VALUE
    var sampleCount = 0

    val scanExtractor = MediaExtractor()
    try {
        scanExtractor.setDataSource(sourceFile.absolutePath)
        for (i in 0 until scanExtractor.trackCount) {
            val fmt = scanExtractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME)
            if (mime?.startsWith("video/") == true) {
                videoTrackIdx = i
                videoFormat = fmt
                break
            }
        }
        if (videoTrackIdx < 0 || videoFormat == null) return false

        scanExtractor.selectTrack(videoTrackIdx)
        while (true) {
            val pts = scanExtractor.sampleTime
            if (pts < 0L) break
            if (pts < minPtsUs) minPtsUs = pts
            sampleCount++
            if (!scanExtractor.advance()) break
        }
    } catch (_: Throwable) {
        return false
    } finally {
        runCatching { scanExtractor.release() }
    }

    if (sampleCount < 2 || minPtsUs == Long.MAX_VALUE) return false

    // Pass 2: copy every video sample into a standard non-fragmented MP4 with 0-based timestamps
    val readExtractor = MediaExtractor()
    var muxer: MediaMuxer? = null
    var muxerStarted = false
    return try {
        readExtractor.setDataSource(sourceFile.absolutePath)
        readExtractor.selectTrack(videoTrackIdx)
        val fmt = readExtractor.getTrackFormat(videoTrackIdx)

        if (outputFile.exists()) outputFile.delete()
        muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        if (fmt.containsKey(MediaFormat.KEY_ROTATION)) {
            runCatching { muxer.setOrientationHint(fmt.getInteger(MediaFormat.KEY_ROTATION)) }
        }
        val muxTrack = muxer.addTrack(fmt)
        muxer.start()
        muxerStarted = true

        val maxInputSize = runCatching {
            if (fmt.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                fmt.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(256 * 1024)
            } else {
                1024 * 1024
            }
        }.getOrDefault(1024 * 1024)

        val buffer = ByteBuffer.allocate(maxInputSize)
        val info = MediaCodec.BufferInfo()
        var written = 0

        while (true) {
            buffer.clear()
            val size = readExtractor.readSampleData(buffer, 0)
            if (size < 0) break
            val rawPts = readExtractor.sampleTime
            if (rawPts >= 0L) {
                info.offset = 0
                info.size = size
                info.presentationTimeUs = (rawPts - minPtsUs).coerceAtLeast(0L)
                val extractorFlags = readExtractor.sampleFlags
                info.flags = if ((extractorFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else {
                    0
                }
                muxer.writeSampleData(muxTrack, buffer, info)
                written++
            }
            if (!readExtractor.advance()) break
        }
        muxer.stop()
        muxerStarted = false
        written >= 2
    } catch (_: Throwable) {
        runCatching { if (muxerStarted) muxer?.stop() }
        runCatching { outputFile.delete() }
        false
    } finally {
        runCatching { readExtractor.release() }
        runCatching { muxer?.release() }
    }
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
