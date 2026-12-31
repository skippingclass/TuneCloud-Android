package com.tunecloud.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowInsetsControllerCompat
import com.tunecloud.app.domain.model.AppFontStyle
import com.tunecloud.app.domain.model.ThemeMode
import com.tunecloud.app.domain.model.UserSettings

val LocalHairlineBorder = staticCompositionLocalOf { HairlineDark }
val LocalDesignSettings = staticCompositionLocalOf { UserSettings() }
val LocalNowPlayingExpanded = compositionLocalOf { false }

@Composable
fun TuneCloudTheme(
    settings: UserSettings = UserSettings(),
    ambientTint: Color? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val useDark = when (settings.themeMode) {
        ThemeMode.MIDNIGHT, ThemeMode.AMOLED -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
    }

    val baseScheme = when {
        settings.useDynamicWallpaperColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val dynamic = if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (settings.themeMode == ThemeMode.AMOLED) {
                dynamic.copy(
                    background = Color.Black,
                    surface = Color.Black,
                    surfaceContainerLowest = Color.Black,
                )
            } else {
                dynamic
            }
        }
        settings.themeMode == ThemeMode.AMOLED -> AmoledDarkColorScheme
        useDark -> MidnightDarkColorScheme
        else -> TuneCloudLightColorScheme
    }

    // Subtle tonal warmth from active track artwork
    val colorScheme = if (useDark && ambientTint != null && !settings.useDynamicWallpaperColors) {
        val tintStrength = if (settings.themeMode == ThemeMode.AMOLED) 0.05f else 0.08f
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

    val typography = remember(settings.fontStyle) { typographyFor(settings.fontStyle) }
    val localizedResources = remember(context, settings.appLanguage) {
        localizedResourcesFor(context, settings.appLanguage)
    }

    // Keep system status bar & nav bar icon polarity in sync with TuneCloud's in-app theme!
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowInsetsControllerCompat(window, view).apply {
                isAppearanceLightStatusBars = !useDark
                isAppearanceLightNavigationBars = !useDark
            }
        }
    }

    CompositionLocalProvider(
        LocalHairlineBorder provides hairline,
        LocalDesignSettings provides settings,
        LocalAppResources provides localizedResources,
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.expressive(),
            typography = typography,
            shapes = TuneCloudShapes,
            content = content,
        )
    }
}
