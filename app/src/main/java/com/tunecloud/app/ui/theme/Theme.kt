package com.tunecloud.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import com.tunecloud.app.domain.model.ThemeMode

val LocalHairlineBorder = staticCompositionLocalOf { HairlineDark }

@Composable
fun TuneCloudTheme(
    themeMode: ThemeMode = ThemeMode.MIDNIGHT,
    useDynamicWallpaperColors: Boolean = false,
    ambientTint: Color? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.MIDNIGHT, ThemeMode.AMOLED -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
    }

    val baseScheme = when {
        useDynamicWallpaperColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val dynamic = if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (themeMode == ThemeMode.AMOLED) {
                dynamic.copy(
                    background = Color.Black,
                    surface = Color.Black,
                    surfaceContainerLowest = Color.Black,
                )
            } else {
                dynamic
            }
        }
        themeMode == ThemeMode.AMOLED -> AmoledDarkColorScheme
        useDark -> MidnightDarkColorScheme
        else -> TuneCloudLightColorScheme
    }

    // Subtle Namida-style tonal warmth from currently playing artwork when in dark mode
    val colorScheme = if (useDark && ambientTint != null && !useDynamicWallpaperColors) {
        val tintStrength = if (themeMode == ThemeMode.AMOLED) 0.05f else 0.08f
        baseScheme.copy(
            primary = lerp(baseScheme.primary, ambientTint, 0.70f),
            primaryContainer = lerp(baseScheme.primaryContainer, ambientTint, 0.28f),
            surfaceContainerLow = lerp(baseScheme.surfaceContainerLow, ambientTint, tintStrength * 0.6f),
            surfaceContainer = lerp(baseScheme.surfaceContainer, ambientTint, tintStrength),
            surfaceContainerHigh = lerp(baseScheme.surfaceContainerHigh, ambientTint, tintStrength * 1.25f),
            surfaceContainerHighest = lerp(baseScheme.surfaceContainerHighest, ambientTint, tintStrength * 1.4f),
            outlineVariant = lerp(baseScheme.outlineVariant, ambientTint, 0.16f),
        )
    } else {
        baseScheme
    }

    val hairline = if (useDark) {
        if (ambientTint != null) lerp(Color.White, ambientTint, 0.25f).copy(alpha = 0.09f) else HairlineDark
    } else {
        HairlineLight
    }

    CompositionLocalProvider(LocalHairlineBorder provides hairline) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.expressive(),
            typography = TuneCloudTypography,
            shapes = TuneCloudShapes,
            content = content,
        )
    }
}
