package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp
import com.example.data.model.AppThemeMode

private val SpatialObsidianColorScheme = darkColorScheme(
    primary = SpatialCobalt,
    onPrimary = TextPrimaryWhite,
    primaryContainer = ObsidianSurfaceHigh,
    onPrimaryContainer = SpatialCobaltSoft,
    secondary = SpatialCobaltSoft,
    onSecondary = ObsidianBg,
    secondaryContainer = ObsidianSurface,
    onSecondaryContainer = TextPrimaryWhite,
    tertiary = SpatialCoral,
    onTertiary = TextPrimaryWhite,
    background = ObsidianBg,
    onBackground = TextPrimaryWhite,
    surface = ObsidianSurface,
    onSurface = TextPrimaryWhite,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = ZincMuted,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurfaceLow,
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutline,
)

private val MidnightAmoledColorScheme = darkColorScheme(
    primary = StarlightCyan,
    onPrimary = AmoledBlack,
    primaryContainer = AmoledCard,
    onPrimaryContainer = StarlightCyan,
    secondary = ElectricIndigo,
    onSecondary = AmoledBlack,
    secondaryContainer = AmoledSurface,
    onSecondaryContainer = TextPrimaryWhite,
    tertiary = SpatialCoral,
    onTertiary = TextPrimaryWhite,
    background = AmoledBlack,
    onBackground = TextPrimaryWhite,
    surface = AmoledSurface,
    onSurface = TextPrimaryWhite,
    surfaceVariant = AmoledCard,
    onSurfaceVariant = ZincMuted,
    surfaceContainerLowest = AmoledBlack,
    surfaceContainerLow = AmoledDeepSlate,
    surfaceContainer = AmoledSurface,
    surfaceContainerHigh = AmoledCard,
    outline = AmoledOutline,
    outlineVariant = AmoledOutline,
)

private val NoirRoseColorScheme = darkColorScheme(
    primary = SakuraRose,
    onPrimary = TextPrimaryWhite,
    primaryContainer = NoirCard,
    onPrimaryContainer = SakuraBlush,
    secondary = SakuraBlush,
    onSecondary = NoirBg,
    secondaryContainer = NoirSurface,
    onSecondaryContainer = TextPrimaryWhite,
    tertiary = SpatialCobaltSoft,
    onTertiary = NoirBg,
    background = NoirBg,
    onBackground = TextPrimaryWhite,
    surface = NoirSurface,
    onSurface = TextPrimaryWhite,
    surfaceVariant = NoirCard,
    onSurfaceVariant = ZincMuted,
    surfaceContainerLowest = NoirBg,
    surfaceContainerLow = NoirLow,
    surfaceContainer = NoirSurface,
    surfaceContainerHigh = NoirCard,
    outline = NoirOutline,
    outlineVariant = NoirOutline,
)

private val AlabasterLightColorScheme = lightColorScheme(
    primary = CrispCobalt,
    onPrimary = TextPrimaryWhite,
    primaryContainer = AlabasterLow,
    onPrimaryContainer = DeepInk,
    secondary = CrispCobalt,
    onSecondary = TextPrimaryWhite,
    secondaryContainer = AlabasterSurface,
    onSecondaryContainer = DeepInk,
    tertiary = SpatialCoral,
    onTertiary = TextPrimaryWhite,
    background = AlabasterBg,
    onBackground = DeepInk,
    surface = AlabasterSurface,
    onSurface = DeepInk,
    surfaceVariant = AlabasterCard,
    onSurfaceVariant = MutedInk,
    surfaceContainerLowest = AlabasterBg,
    surfaceContainerLow = AlabasterLow,
    surfaceContainer = AlabasterSurface,
    surfaceContainerHigh = AlabasterCard,
    outline = AlabasterOutline,
    outlineVariant = AlabasterOutline,
)

val LocalNexoIsDarkTheme = staticCompositionLocalOf { true }

val NexoShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun NexoMusicTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK_FANTASY,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        AppThemeMode.SYSTEM_AUTO -> systemDark
        AppThemeMode.LIGHT_FANTASY -> false
        AppThemeMode.DARK_FANTASY,
        AppThemeMode.MIDNIGHT_AMOLED,
        AppThemeMode.SAKURA_AURORA -> true
    }

    val scheme = when (themeMode) {
        AppThemeMode.SYSTEM_AUTO -> if (systemDark) SpatialObsidianColorScheme else AlabasterLightColorScheme
        AppThemeMode.DARK_FANTASY -> SpatialObsidianColorScheme
        AppThemeMode.MIDNIGHT_AMOLED -> MidnightAmoledColorScheme
        AppThemeMode.SAKURA_AURORA -> NoirRoseColorScheme
        AppThemeMode.LIGHT_FANTASY -> AlabasterLightColorScheme
    }

    CompositionLocalProvider(LocalNexoIsDarkTheme provides isDark) {
        MaterialTheme(
            colorScheme = scheme,
            typography = NexoTypography,
            shapes = NexoShapes,
            content = content,
        )
    }
}
