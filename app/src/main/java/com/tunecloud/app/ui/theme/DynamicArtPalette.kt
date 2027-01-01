package com.tunecloud.app.ui.theme

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.tunecloud.app.data.api.SubsonicUrlBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs

@Immutable
data class DynamicPlayerColors(
    val hasArtworkTint: Boolean = false,
    val backgroundTop: Color = Color(0xFF171822),
    val backgroundBottom: Color = ObsidianBg,
    val surfaceContainer: Color = Color(0xFF181820),
    val controlCardSurface: Color = Color(0xCC16161D),
    val hairlineBorder: Color = HairlineDark,
    val accent: Color = Color(0xFFECEEF8),
    val onAccent: Color = Color(0xFF0B0B0E),
    val secondaryAccent: Color = Color(0xFFB5BACF),
    val orbPrimary: Color = Color(0xFF4F5D8C),
    val orbSecondary: Color = Color(0xFF7B4D6F),
    val orbTertiary: Color = Color(0xFF2D4B5E),
    val onSurface: Color = ObsidianOnSurface,
    val onSurfaceVariant: Color = ObsidianOnSurfaceVariant,
)

@Composable
fun rememberDynamicPlayerColors(
    coverArtId: String?,
    coverArtUrl: String?,
): DynamicPlayerColors {
    val context = LocalContext.current
    var target by remember { mutableStateOf(DynamicPlayerColors()) }

    LaunchedEffect(coverArtId, coverArtUrl) {
        if (coverArtUrl.isNullOrBlank() || coverArtId.isNullOrBlank()) {
            target = DynamicPlayerColors()
            return@LaunchedEffect
        }
        // Debounce rapid track-skipping so we never decode intermediate bitmaps
        delay(220L)
        val extracted = withContext(Dispatchers.IO) {
            runCatching {
                val cacheKey = SubsonicUrlBuilder.coverCacheKey(coverArtId, 300)
                val request = ImageRequest.Builder(context)
                    .data(coverArtUrl)
                    // Do not write 96x96 palette bitmaps into Coil's shared 300px memory cache!
                    .memoryCachePolicy(CachePolicy.DISABLED)
                    .diskCacheKey(cacheKey)
                    .size(96)
                    .allowHardware(false)
                    .build()
                val result = SingletonImageLoader.get(context).execute(request)
                if (result is SuccessResult) {
                    val bmp = result.image.toBitmap()
                    extractNamidaExpressiveColors(bmp)
                } else {
                    null
                }
            }.getOrNull()
        }
        target = extracted ?: DynamicPlayerColors()
    }

    val spec = spring<Color>(stiffness = Spring.StiffnessVeryLow)
    val bgTop by animateColorAsState(target.backgroundTop, spec, label = "bgTop")
    val bgBottom by animateColorAsState(target.backgroundBottom, spec, label = "bgBottom")
    val surface by animateColorAsState(target.surfaceContainer, spec, label = "surface")
    val cardSurface by animateColorAsState(target.controlCardSurface, spec, label = "cardSurface")
    val border by animateColorAsState(target.hairlineBorder, spec, label = "border")
    val accent by animateColorAsState(target.accent, spec, label = "accent")
    val onAccent by animateColorAsState(target.onAccent, spec, label = "onAccent")
    val secondary by animateColorAsState(target.secondaryAccent, spec, label = "secondary")
    val orb1 by animateColorAsState(target.orbPrimary, spec, label = "orb1")
    val orb2 by animateColorAsState(target.orbSecondary, spec, label = "orb2")
    val orb3 by animateColorAsState(target.orbTertiary, spec, label = "orb3")

    return DynamicPlayerColors(
        hasArtworkTint = target.hasArtworkTint,
        backgroundTop = bgTop,
        backgroundBottom = bgBottom,
        surfaceContainer = surface,
        controlCardSurface = cardSurface,
        hairlineBorder = border,
        accent = accent,
        onAccent = onAccent,
        secondaryAccent = secondary,
        orbPrimary = orb1,
        orbSecondary = orb2,
        orbTertiary = orb3,
        onSurface = target.onSurface,
        onSurfaceVariant = target.onSurfaceVariant,
    )
}

private class ColorBucket {
    var count: Int = 0
    var sumR: Long = 0L
    var sumG: Long = 0L
    var sumB: Long = 0L
}

private data class QuantizedSwatch(
    val color: Color,
    val count: Int,
    val sat: Float,
    val light: Float,
)

private fun extractNamidaExpressiveColors(bitmap: Bitmap): DynamicPlayerColors {
    val w = bitmap.width.coerceAtLeast(1)
    val h = bitmap.height.coerceAtLeast(1)
    val stepX = (w / 48).coerceAtLeast(1)
    val stepY = (h / 48).coerceAtLeast(1)
    val full = IntArray(w * h)
    bitmap.getPixels(full, 0, w, 0, 0, w, h)

    val buckets = HashMap<Int, ColorBucket>(128)
    var validCount = 0
    var y = 0
    while (y < h) {
        var x = 0
        val rowOffset = y * w
        while (x < w) {
            val argb = full[rowOffset + x]
            val alpha = (argb ushr 24) and 0xFF
            if (alpha >= 128) {
                val r = (argb ushr 16) and 0xFF
                val g = (argb ushr 8) and 0xFF
                val b = argb and 0xFF
                val key = ((r ushr 4) shl 8) or ((g ushr 4) shl 4) or (b ushr 4)
                val bucket = buckets.getOrPut(key) { ColorBucket() }
                bucket.count++
                bucket.sumR += r
                bucket.sumG += g
                bucket.sumB += b
                validCount++
            }
            x += stepX
        }
        y += stepY
    }
    if (validCount == 0 || buckets.isEmpty()) return DynamicPlayerColors()

    val swatches = buckets.values
        .sortedByDescending { it.count }
        .take(24)
        .map { b ->
            val r = (b.sumR / b.count).toInt().coerceIn(0, 255)
            val g = (b.sumG / b.count).toInt().coerceIn(0, 255)
            val bl = (b.sumB / b.count).toInt().coerceIn(0, 255)
            val rf = r / 255f
            val gf = g / 255f
            val bf = bl / 255f
            val max = maxOf(rf, gf, bf)
            val min = minOf(rf, gf, bf)
            val l = (max + min) / 2f
            val s = if (max == min) 0f else {
                val d = max - min
                if (l > 0.5f) d / (2f - max - min) else d / (max + min)
            }
            QuantizedSwatch(Color(r, g, bl), b.count, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
        }

    val maxPop = swatches.maxOf { it.count }.toFloat().coerceAtLeast(1f)

    fun score(sw: QuantizedSwatch, targetSat: Float, targetLight: Float, popWeight: Float): Float {
        if (sw.light < 0.06f || sw.light > 0.94f) return 0f
        val satScore = 1f - abs(sw.sat - targetSat)
        val lightScore = 1f - abs(sw.light - targetLight)
        val popScore = sw.count / maxPop
        return (satScore * 0.45f + lightScore * 0.35f + popScore * popWeight).coerceAtLeast(0f)
    }

    val vibrant = swatches
        .filter { it.sat >= 0.30f && it.light in 0.22f..0.78f }
        .maxByOrNull { score(it, targetSat = 0.85f, targetLight = 0.50f, popWeight = 0.22f) }
        ?.color

    val lightVibrant = swatches
        .filter { it.sat >= 0.25f && it.light in 0.52f..0.86f }
        .maxByOrNull { score(it, targetSat = 0.78f, targetLight = 0.70f, popWeight = 0.18f) }
        ?.color

    val darkVibrant = swatches
        .filter { it.sat >= 0.25f && it.light in 0.12f..0.44f }
        .maxByOrNull { score(it, targetSat = 0.80f, targetLight = 0.26f, popWeight = 0.20f) }
        ?.color

    val dominant = swatches.firstOrNull { it.light in 0.08f..0.90f }?.color ?: swatches.firstOrNull()?.color
    val muted = swatches
        .filter { it.light in 0.20f..0.72f }
        .maxByOrNull { score(it, targetSat = 0.30f, targetLight = 0.48f, popWeight = 0.35f) }
        ?.color
    val darkMuted = swatches
        .filter { it.light in 0.10f..0.42f }
        .maxByOrNull { score(it, targetSat = 0.28f, targetLight = 0.25f, popWeight = 0.35f) }
        ?.color

    val seed = vibrant ?: lightVibrant ?: dominant ?: muted ?: return DynamicPlayerColors()
    val secondaryRaw = lightVibrant ?: muted ?: dominant ?: seed
    val tertiaryRaw = darkVibrant ?: darkMuted ?: dominant ?: seed

    val accent = when {
        seed.luminance() < 0.25f -> lerp(seed, Color.White, 0.56f)
        seed.luminance() < 0.45f -> lerp(seed, Color.White, 0.36f)
        else -> lerp(seed, Color.White, 0.14f)
    }
    val onAccent = if (accent.luminance() > 0.42f) Color(0xFF0C0C10) else Color.White

    val bgTop = lerp(Color(0xFF0B0B0E), seed, 0.34f)
    val bgBottom = lerp(Color(0xFF09090C), tertiaryRaw, 0.16f)
    val surfaceContainer = lerp(Color(0xFF15151B), seed, 0.18f)
    val controlCard = lerp(Color(0xFF131319), seed, 0.14f).copy(alpha = 0.78f)
    val border = lerp(Color.White, accent, 0.35f).copy(alpha = 0.14f)
    val onSurfaceVariant = lerp(Color(0xFFA8A8B6), accent, 0.24f)

    return DynamicPlayerColors(
        hasArtworkTint = true,
        backgroundTop = bgTop,
        backgroundBottom = bgBottom,
        surfaceContainer = surfaceContainer,
        controlCardSurface = controlCard,
        hairlineBorder = border,
        accent = accent,
        onAccent = onAccent,
        secondaryAccent = lerp(secondaryRaw, Color.White, 0.32f),
        orbPrimary = lerp(seed, accent, 0.25f),
        orbSecondary = lerp(secondaryRaw, Color(0xFF281C38), 0.25f),
        orbTertiary = lerp(tertiaryRaw, Color(0xFF162436), 0.35f),
        onSurface = Color(0xFFF6F6FA),
        onSurfaceVariant = onSurfaceVariant,
    )
}
