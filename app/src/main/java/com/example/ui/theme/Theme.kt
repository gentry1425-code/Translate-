package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = SapphirePrimary,
    onPrimary = Color.White,
    primaryContainer = SapphireContainer,
    onPrimaryContainer = OnSapphireContainer,
    secondary = LiveEmerald,
    onSecondary = Color.White,
    secondaryContainer = LiveEmeraldContainer,
    onSecondaryContainer = OnLiveEmeraldContainer,
    tertiary = SolarAmber,
    onTertiary = Color.White,
    tertiaryContainer = SolarAmberContainer,
    onTertiaryContainer = OnSolarAmberContainer,
    error = SignalRed,
    onError = Color.White,
    errorContainer = SignalRedContainer,
    onErrorContainer = OnSignalRedContainer,
    background = OpticalAlabaster,
    onBackground = CarbonInk,
    surface = OpticalPureWhite,
    onSurface = CarbonInk,
    surfaceVariant = OpticalStone,
    onSurfaceVariant = SlateInk,
    surfaceContainerLowest = OpticalPureWhite,
    surfaceContainerLow = OpticalStoneLow,
    surfaceContainer = OpticalStone,
    surfaceContainerHigh = OpticalStoneHigh,
    surfaceContainerHighest = MistOutline,
    outline = MistOutline,
    outlineVariant = MistOutlineVariant,
)

private val DarkColorScheme = darkColorScheme(
    primary = LuminousCobalt,
    onPrimary = OnLuminousCobalt,
    primaryContainer = DarkCobaltContainer,
    onPrimaryContainer = OnDarkCobaltContainer,
    secondary = LuminousEmerald,
    onSecondary = Color(0xFF002116),
    secondaryContainer = DarkEmeraldContainer,
    onSecondaryContainer = OnDarkEmeraldContainer,
    tertiary = LuminousAmber,
    onTertiary = Color(0xFF281900),
    tertiaryContainer = DarkAmberContainer,
    onTertiaryContainer = OnDarkAmberContainer,
    error = DarkRed,
    onError = Color(0xFF2C0606),
    errorContainer = DarkRedContainer,
    onErrorContainer = OnDarkRedContainer,
    background = ObsidianBg,
    onBackground = CrispWhiteInk,
    surface = CharcoalSurface,
    onSurface = CrispWhiteInk,
    surfaceVariant = CharcoalSurfaceHigh,
    onSurfaceVariant = CoolGrayInk,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = CharcoalSurface,
    surfaceContainer = CharcoalSurfaceHigh,
    surfaceContainerHigh = CharcoalSurfaceHighest,
    surfaceContainerHighest = DarkOutline,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun LensLingoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
