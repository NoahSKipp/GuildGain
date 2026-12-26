package com.guildgain.app.core.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColors = darkColorScheme(
    primary = AccentActive,
    onPrimary = AccentInkDark,
    primaryContainer = AccentContainerDark,
    onPrimaryContainer = AccentActive,
    secondary = AccentActiveAlt,
    onSecondary = AccentInkDark,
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
    primary = AccentPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = AccentContainerLight,
    onPrimaryContainer = AccentPrimaryLight,
    secondary = AccentActiveAlt,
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

// Tight corners on data and cards, softer only on sheets and things you press.
val GuildGainShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(14.dp),
)

@Composable
fun GuildGainTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    useSystemAccent: Boolean = false,
    content: @Composable () -> Unit,
) {
    val base = if (darkTheme) DarkColors else LightColors
    val context = LocalContext.current
    // Material You: take only the accent colours from the phone's wallpaper palette (Android 12+),
    // keeping GuildGain's own surfaces so the layout stays consistent.
    val colorScheme = if (useSystemAccent && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val dynamic = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        base.copy(
            primary = dynamic.primary,
            onPrimary = dynamic.onPrimary,
            primaryContainer = dynamic.primaryContainer,
            onPrimaryContainer = dynamic.onPrimaryContainer,
            secondary = dynamic.secondary,
            onSecondary = dynamic.onSecondary,
        )
    } else {
        base
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = GuildGainTypography,
        shapes = GuildGainShapes,
        content = content,
    )
}
