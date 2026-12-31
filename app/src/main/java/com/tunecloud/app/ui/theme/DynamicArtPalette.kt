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
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.tunecloud.app.data.api.SubsonicUrlBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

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

private fun extractNamidaExpressiveColors(bitmap: Bitmap): DynamicPlayerColors {
    val palette = Palette.from(bitmap).maximumColorCount(12).generate()

    val vibrant = palette.vibrantSwatch?.rgb?.let(::Color)
    val lightVibrant = palette.lightVibrantSwatch?.rgb?.let(::Color)
    val darkVibrant = palette.darkVibrantSwatch?.rgb?.let(::Color)
    val dominant = palette.dominantSwatch?.rgb?.let(::Color)
    val muted = palette.mutedSwatch?.rgb?.let(::Color)
    val darkMuted = palette.darkMutedSwatch?.rgb?.let(::Color)

    val seed = vibrant ?: lightVibrant ?: dominant ?: muted ?: return DynamicPlayerColors()
    val secondaryRaw = lightVibrant ?: muted ?: dominant ?: seed
    val tertiaryRaw = darkVibrant ?: darkMuted ?: dominant ?: seed

    // Soft luminous pastel-warm accent like Namida's dark theme
    val accent = when {
        seed.luminance() < 0.25f -> lerp(seed, Color.White, 0.56f)
        seed.luminance() < 0.45f -> lerp(seed, Color.White, 0.36f)
        else -> lerp(seed, Color.White, 0.14f)
    }
    val onAccent = if (accent.luminance() > 0.42f) Color(0xFF0C0C10) else Color.White

    // Warm deep obsidian-tinted surfaces inspired by Namida + TuneCloud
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
