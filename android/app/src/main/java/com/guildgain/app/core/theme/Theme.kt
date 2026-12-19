package com.guildgain.app.core.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColors = darkColorScheme(
    primary = TealActive,
    onPrimary = TealInkDark,
    primaryContainer = TealContainerDark,
    onPrimaryContainer = TealActive,
    secondary = TealActiveAlt,
    onSecondary = TealInkDark,
    tertiary = AmberGold,
    onTertiary = Color(0xFF2B1B00),
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = AmberGold,
    error = StatusErrorDark,
    onError = Color(0xFF2D0B0E),
    errorContainer = StatusErrorContainerDark,
    onErrorContainer = StatusErrorDark,
    background = DarkCanvas,
    onBackground = DarkInkPrimary,
    surface = DarkCanvas,
    onSurface = DarkInkPrimary,
    surfaceVariant = DarkSurfaceSubtle,
    onSurfaceVariant = DarkInkSecondary,
    surfaceContainerLowest = DarkCanvas,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceSubtle,
    surfaceContainerHighest = DarkSurfaceHover,
    outline = DarkBorderStrong,
    outlineVariant = DarkHairline,
)

private val LightColors = lightColorScheme(
    primary = TealPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = TealContainerLight,
    onPrimaryContainer = TealPrimaryLight,
    secondary = TealActiveAlt,
    onSecondary = Color.White,
    tertiary = AmberGoldLight,
    onTertiary = Color.White,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = AmberGoldLight,
    error = StatusErrorLight,
    onError = Color.White,
    errorContainer = StatusErrorContainerLight,
    onErrorContainer = StatusErrorLight,
    background = LightCanvas,
    onBackground = LightInkPrimary,
    surface = LightCanvas,
    onSurface = LightInkPrimary,
    surfaceVariant = LightSurfaceSubtle,
    onSurfaceVariant = LightInkSecondary,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurfaceSubtle,
    surfaceContainerHighest = LightSurfaceHover,
    outline = LightBorderStrong,
    outlineVariant = LightHairline,
)

val GuildGainShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun GuildGainTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = GuildGainTypography,
        shapes = GuildGainShapes,
        content = content,
    )
}
