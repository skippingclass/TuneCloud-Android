package com.tunecloud.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Authentic TuneCloud Obsidian + Namida tonal dark surfaces
val ObsidianBg = Color(0xFF0B0B0E)
val ObsidianSurfaceLowest = Color(0xFF08080A)
val ObsidianSurfaceLow = Color(0xFF111115)
val ObsidianSurface = Color(0xFF16161C)
val ObsidianSurfaceHigh = Color(0xFF1E1E26)
val ObsidianSurfaceHighest = Color(0xFF282833)

val ObsidianPrimary = Color(0xFFECEEF6)
val ObsidianOnPrimary = Color(0xFF0D0E12)
val ObsidianPrimaryContainer = Color(0xFF292B38)
val ObsidianOnPrimaryContainer = Color(0xFFF2F3FA)

val ObsidianSecondary = Color(0xFFC8C5D8)
val ObsidianOnSecondary = Color(0xFF1F1E2A)
val ObsidianSecondaryContainer = Color(0xFF23222E)
val ObsidianOnSecondaryContainer = Color(0xFFE7E5F4)

val ObsidianTertiary = Color(0xFFE8B4CB)
val ObsidianOnTertiary = Color(0xFF3E182B)
val ObsidianTertiaryContainer = Color(0xFF472536)
val ObsidianOnTertiaryContainer = Color(0xFFFFD8E8)

val ObsidianOnSurface = Color(0xFFF4F4F7)
val ObsidianOnSurfaceVariant = Color(0xFF9898A6)
val ObsidianOutline = Color(0xFF383846)
val ObsidianOutlineVariant = Color(0xFF23232D)

val HairlineDark = Color(0x14FFFFFF) // ~8% crisp white hairline border like TuneCloud/Namida
val HairlineLight = Color(0x14000000)

val MidnightDarkColorScheme = darkColorScheme(
    primary = ObsidianPrimary,
    onPrimary = ObsidianOnPrimary,
    primaryContainer = ObsidianPrimaryContainer,
    onPrimaryContainer = ObsidianOnPrimaryContainer,
    secondary = ObsidianSecondary,
    onSecondary = ObsidianOnSecondary,
    secondaryContainer = ObsidianSecondaryContainer,
    onSecondaryContainer = ObsidianOnSecondaryContainer,
    tertiary = ObsidianTertiary,
    onTertiary = ObsidianOnTertiary,
    tertiaryContainer = ObsidianTertiaryContainer,
    onTertiaryContainer = ObsidianOnTertiaryContainer,
    background = ObsidianBg,
    onBackground = ObsidianOnSurface,
    surface = ObsidianBg,
    onSurface = ObsidianOnSurface,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = ObsidianOnSurfaceVariant,
    surfaceContainerLowest = ObsidianSurfaceLowest,
    surfaceContainerLow = ObsidianSurfaceLow,
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    error = Color(0xFFFF8989),
    onError = Color(0xFF4E0A0A),
    errorContainer = Color(0xFF691A1A),
    onErrorContainer = Color(0xFFFFDAD6),
)

val AmoledDarkColorScheme = MidnightDarkColorScheme.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0A0C),
    surfaceContainer = Color(0xFF111115),
    surfaceContainerHigh = Color(0xFF18181E),
    surfaceContainerHighest = Color(0xFF21212A),
)

val TuneCloudLightColorScheme = lightColorScheme(
    primary = Color(0xFF1A1B24),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4E6F0),
    onPrimaryContainer = Color(0xFF14151E),
    secondary = Color(0xFF545668),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFECEEF6),
    onSecondaryContainer = Color(0xFF1C1E2B),
    tertiary = Color(0xFF8C4566),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFD8E8),
    onTertiaryContainer = Color(0xFF3A0A24),
    background = Color(0xFFF6F6F9),
    onBackground = Color(0xFF121217),
    surface = Color(0xFFF6F6F9),
    onSurface = Color(0xFF121217),
    surfaceVariant = Color(0xFFE7E7EE),
    onSurfaceVariant = Color(0xFF5C5C6C),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF0F0F5),
    surfaceContainer = Color(0xFFEAEAF0),
    surfaceContainerHigh = Color(0xFFE2E2EA),
    surfaceContainerHighest = Color(0xFFDADAE4),
    outline = Color(0xFF7B7B8C),
    outlineVariant = Color(0xFFD2D2DC),
)
