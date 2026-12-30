package com.tunecloud.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// TuneCloud Midnight palette — deep atmospheric slate-indigo with expressive accents
val MidnightBg = Color(0xFF0B0D14)
val MidnightSurfaceLow = Color(0xFF10131E)
val MidnightSurface = Color(0xFF141826)
val MidnightSurfaceHigh = Color(0xFF1C2235)
val MidnightSurfaceHighest = Color(0xFF252D45)

val MidnightPrimary = Color(0xFF9BB4FF)
val MidnightOnPrimary = Color(0xFF0A1D4D)
val MidnightPrimaryContainer = Color(0xFF223873)
val MidnightOnPrimaryContainer = Color(0xFFDCE5FF)

val MidnightSecondary = Color(0xFFBFC6E0)
val MidnightOnSecondary = Color(0xFF282F44)
val MidnightSecondaryContainer = Color(0xFF262D42)
val MidnightOnSecondaryContainer = Color(0xFFDFE4F8)

val MidnightTertiary = Color(0xFFF3B4D1)
val MidnightOnTertiary = Color(0xFF4B1F36)
val MidnightTertiaryContainer = Color(0xFF632F4A)
val MidnightOnTertiaryContainer = Color(0xFFFFD8E8)

val MidnightOnSurface = Color(0xFFEDF0FA)
val MidnightOnSurfaceVariant = Color(0xFF9BA3BE)
val MidnightOutline = Color(0xFF3E4660)
val MidnightOutlineVariant = Color(0xFF242A3E)

val MidnightDarkColorScheme = darkColorScheme(
    primary = MidnightPrimary,
    onPrimary = MidnightOnPrimary,
    primaryContainer = MidnightPrimaryContainer,
    onPrimaryContainer = MidnightOnPrimaryContainer,
    secondary = MidnightSecondary,
    onSecondary = MidnightOnSecondary,
    secondaryContainer = MidnightSecondaryContainer,
    onSecondaryContainer = MidnightOnSecondaryContainer,
    tertiary = MidnightTertiary,
    onTertiary = MidnightOnTertiary,
    tertiaryContainer = MidnightTertiaryContainer,
    onTertiaryContainer = MidnightOnTertiaryContainer,
    background = MidnightBg,
    onBackground = MidnightOnSurface,
    surface = MidnightBg,
    onSurface = MidnightOnSurface,
    surfaceVariant = MidnightSurfaceHigh,
    onSurfaceVariant = MidnightOnSurfaceVariant,
    surfaceContainerLowest = Color(0xFF07090F),
    surfaceContainerLow = MidnightSurfaceLow,
    surfaceContainer = MidnightSurface,
    surfaceContainerHigh = MidnightSurfaceHigh,
    surfaceContainerHighest = MidnightSurfaceHighest,
    outline = MidnightOutline,
    outlineVariant = MidnightOutlineVariant,
    error = Color(0xFFFF8A8A),
    onError = Color(0xFF540A0A),
    errorContainer = Color(0xFF7A1C1C),
    onErrorContainer = Color(0xFFFFDAD6),
)

val AmoledDarkColorScheme = MidnightDarkColorScheme.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF090A0F),
    surfaceContainer = Color(0xFF10121A),
    surfaceContainerHigh = Color(0xFF171A24),
    surfaceContainerHighest = Color(0xFF202432),
)

val TuneCloudLightColorScheme = lightColorScheme(
    primary = Color(0xFF3655B3),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE4FF),
    onPrimaryContainer = Color(0xFF0A1D54),
    secondary = Color(0xFF535D7E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE2E7F8),
    onSecondaryContainer = Color(0xFF171E35),
    tertiary = Color(0xFF8B4366),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFD8E8),
    onTertiaryContainer = Color(0xFF3A0A24),
    background = Color(0xFFF6F7FC),
    onBackground = Color(0xFF141724),
    surface = Color(0xFFF6F7FC),
    onSurface = Color(0xFF141724),
    surfaceVariant = Color(0xFFE5E8F4),
    onSurfaceVariant = Color(0xFF4C536B),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF0F2FA),
    surfaceContainer = Color(0xFFE9ECF6),
    surfaceContainerHigh = Color(0xFFE1E5F2),
    surfaceContainerHighest = Color(0xFFD9DEEE),
    outline = Color(0xFF777E96),
    outlineVariant = Color(0xFFC8CEDF),
)
