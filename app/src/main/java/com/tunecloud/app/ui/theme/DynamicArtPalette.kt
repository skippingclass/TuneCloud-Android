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
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.tunecloud.app.data.api.SubsonicUrlBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
data class DynamicPlayerColors(
    val backgroundTop: Color = Color(0xFF1A223A),
    val backgroundBottom: Color = MidnightBg,
    val surfaceContainer: Color = Color(0xFF1C2338),
    val accent: Color = MidnightPrimary,
    val onAccent: Color = MidnightOnPrimary,
    val secondaryAccent: Color = MidnightTertiary,
    val onSurface: Color = MidnightOnSurface,
    val onSurfaceVariant: Color = MidnightOnSurfaceVariant,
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
        val extracted = withContext(Dispatchers.IO) {
            runCatching {
                val cacheKey = SubsonicUrlBuilder.coverCacheKey(coverArtId, 300)
                val request = ImageRequest.Builder(context)
                    .data(coverArtUrl)
                    .memoryCacheKey(cacheKey)
                    .diskCacheKey(cacheKey)
                    .size(200)
                    .allowHardware(false)
                    .build()
                val result = SingletonImageLoader.get(context).execute(request)
                if (result is SuccessResult) {
                    val bmp = result.image.toBitmap()
                    extractExpressiveColors(bmp)
                } else {
                    null
                }
            }.getOrNull()
        }
        target = extracted ?: DynamicPlayerColors()
    }

    val spec = spring<Color>(stiffness = Spring.StiffnessLow)
    val bgTop by animateColorAsState(target.backgroundTop, spec, label = "bgTop")
    val bgBottom by animateColorAsState(target.backgroundBottom, spec, label = "bgBottom")
    val surface by animateColorAsState(target.surfaceContainer, spec, label = "surface")
    val accent by animateColorAsState(target.accent, spec, label = "accent")
    val onAccent by animateColorAsState(target.onAccent, spec, label = "onAccent")
    val secondary by animateColorAsState(target.secondaryAccent, spec, label = "secondary")

    return DynamicPlayerColors(
        backgroundTop = bgTop,
        backgroundBottom = bgBottom,
        surfaceContainer = surface,
        accent = accent,
        onAccent = onAccent,
        secondaryAccent = secondary,
        onSurface = target.onSurface,
        onSurfaceVariant = target.onSurfaceVariant,
    )
}

private fun extractExpressiveColors(bitmap: Bitmap): DynamicPlayerColors {
    val palette = Palette.from(bitmap).maximumColorCount(16).generate()
    val seedInt = palette.vibrantSwatch?.rgb
        ?: palette.lightVibrantSwatch?.rgb
        ?: palette.dominantSwatch?.rgb
        ?: palette.mutedSwatch?.rgb
        ?: return DynamicPlayerColors()

    val secondaryInt = palette.lightVibrantSwatch?.rgb
        ?: palette.mutedSwatch?.rgb
        ?: seedInt

    val seed = Color(seedInt)
    val sec = Color(secondaryInt)

    // Ensure high contrast bright accent on dark surface
    val brightAccent = if (seed.luminance() < 0.35f) {
        lerp(seed, Color.White, 0.45f)
    } else {
        seed
    }
    val onAccent = if (brightAccent.luminance() > 0.45f) Color(0xFF0A0D18) else Color.White

    // Rich deep expressive atmospheric gradient derived from cover art
    val bgTop = lerp(Color(0xFF090B12), seed, 0.42f)
    val bgBottom = lerp(Color(0xFF07080E), seed, 0.14f)
    val surfaceContainer = lerp(Color(0xFF141826), seed, 0.22f)
    val onSurfaceVariant = lerp(Color(0xFFB5BCD4), brightAccent, 0.20f)

    return DynamicPlayerColors(
        backgroundTop = bgTop,
        backgroundBottom = bgBottom,
        surfaceContainer = surfaceContainer,
        accent = brightAccent,
        onAccent = onAccent,
        secondaryAccent = lerp(sec, Color.White, 0.30f),
        onSurface = Color(0xFFF3F5FC),
        onSurfaceVariant = onSurfaceVariant,
    )
}
