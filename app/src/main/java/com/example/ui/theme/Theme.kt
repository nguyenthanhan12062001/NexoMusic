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

private val DarkFantasyColorScheme = darkColorScheme(
    primary = NeonPurple,
    onPrimary = TextPrimaryWhite,
    primaryContainer = SoftIndigo,
    onPrimaryContainer = Lavender,
    secondary = Lavender,
    onSecondary = MidnightNavy,
    secondaryContainer = PurpleNavy,
    onSecondaryContainer = TextPrimaryWhite,
    tertiary = PinkViolet,
    onTertiary = MidnightNavy,
    background = MidnightNavy,
    onBackground = TextPrimaryWhite,
    surface = PurpleNavy,
    onSurface = TextPrimaryWhite,
    surfaceVariant = SoftIndigo,
    onSurfaceVariant = LavenderGray,
    surfaceContainerLowest = MidnightNavy,
    surfaceContainerLow = DeepIndigo,
    surfaceContainer = PurpleNavy,
    surfaceContainerHigh = SoftIndigo,
    outline = MutedPurple,
    outlineVariant = MutedPurple,
)

private val MidnightAmoledColorScheme = darkColorScheme(
    primary = ElectricViolet,
    onPrimary = TextPrimaryWhite,
    primaryContainer = AmoledCard,
    onPrimaryContainer = StarlightCyan,
    secondary = StarlightCyan,
    onSecondary = AmoledBlack,
    secondaryContainer = AmoledSurface,
    onSecondaryContainer = TextPrimaryWhite,
    tertiary = PinkViolet,
    onTertiary = AmoledBlack,
    background = AmoledBlack,
    onBackground = TextPrimaryWhite,
    surface = AmoledSurface,
    onSurface = TextPrimaryWhite,
    surfaceVariant = AmoledCard,
    onSurfaceVariant = LavenderGray,
    surfaceContainerLowest = AmoledBlack,
    surfaceContainerLow = AmoledDeepSlate,
    surfaceContainer = AmoledSurface,
    surfaceContainerHigh = AmoledCard,
    outline = MutedPurple,
    outlineVariant = MutedPurple,
)

private val SakuraAuroraColorScheme = darkColorScheme(
    primary = SakuraRose,
    onPrimary = TextPrimaryWhite,
    primaryContainer = PlumCard,
    onPrimaryContainer = SakuraBlush,
    secondary = OrchidGlow,
    onSecondary = BerryNight,
    secondaryContainer = PlumSurface,
    onSecondaryContainer = TextPrimaryWhite,
    tertiary = SakuraBlush,
    onTertiary = BerryNight,
    background = BerryNight,
    onBackground = TextPrimaryWhite,
    surface = PlumSurface,
    onSurface = TextPrimaryWhite,
    surfaceVariant = PlumCard,
    onSurfaceVariant = SakuraBlush.copy(alpha = 0.85f),
    surfaceContainerLowest = BerryNight,
    surfaceContainerLow = TwilightPlum,
    surfaceContainer = PlumSurface,
    surfaceContainerHigh = PlumCard,
    outline = PlumCard,
    outlineVariant = PlumCard,
)

private val LightFantasyColorScheme = lightColorScheme(
    primary = RoyalViolet,
    onPrimary = TextPrimaryWhite,
    primaryContainer = PastelIndigoMist,
    onPrimaryContainer = DeepInk,
    secondary = RoyalViolet,
    onSecondary = TextPrimaryWhite,
    secondaryContainer = PastelSurface,
    onSecondaryContainer = DeepInk,
    tertiary = BerryPink,
    onTertiary = TextPrimaryWhite,
    background = PastelLavenderBg,
    onBackground = DeepInk,
    surface = PastelSurface,
    onSurface = DeepInk,
    surfaceVariant = PastelCard,
    onSurfaceVariant = MutedInk,
    surfaceContainerLowest = PastelLavenderBg,
    surfaceContainerLow = PastelIndigoMist,
    surfaceContainer = PastelSurface,
    surfaceContainerHigh = PastelCard,
    outline = LightBorder,
    outlineVariant = LightBorder,
)

val LocalNexoIsDarkTheme = staticCompositionLocalOf { true }

val NexoShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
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
        AppThemeMode.SYSTEM_AUTO -> if (systemDark) DarkFantasyColorScheme else LightFantasyColorScheme
        AppThemeMode.DARK_FANTASY -> DarkFantasyColorScheme
        AppThemeMode.MIDNIGHT_AMOLED -> MidnightAmoledColorScheme
        AppThemeMode.SAKURA_AURORA -> SakuraAuroraColorScheme
        AppThemeMode.LIGHT_FANTASY -> LightFantasyColorScheme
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
