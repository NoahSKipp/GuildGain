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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.guildgain.app.core.prefs.AppLook

private fun darkColors(n: Neutrals) = darkColorScheme(
    primary = n.ink,
    onPrimary = n.onAccent,
    primaryContainer = n.accentContainer,
    onPrimaryContainer = n.ink,
    secondary = EmberLive,
    onSecondary = n.onAccent,
    secondaryContainer = n.surfaceHover,
    onSecondaryContainer = n.ink,
    tertiary = AmberGold,
    onTertiary = Color(0xFF2B1B00),
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = AmberGold,
    error = StatusErrorDark,
    onError = Color(0xFF2D0B0E),
    errorContainer = StatusErrorContainerDark,
    onErrorContainer = StatusErrorDark,
    background = n.canvas,
    onBackground = n.ink,
    surface = n.canvas,
    onSurface = n.ink,
    surfaceVariant = n.surfaceSubtle,
    onSurfaceVariant = n.inkSecondary,
    surfaceContainerLowest = n.well,
    surfaceContainerLow = n.surface,
    surfaceContainer = n.surface,
    surfaceContainerHigh = n.surfaceSubtle,
    surfaceContainerHighest = n.surfaceHover,
    outline = n.borderStrong,
    outlineVariant = n.hairline,
)

private fun lightColors(n: Neutrals) = lightColorScheme(
    primary = n.ink,
    onPrimary = n.onAccent,
    primaryContainer = n.accentContainer,
    onPrimaryContainer = n.ink,
    secondary = EmberLiveLight,
    onSecondary = Color.White,
    secondaryContainer = n.surfaceHover,
    onSecondaryContainer = n.ink,
    tertiary = AmberGoldLight,
    onTertiary = Color.White,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = AmberGoldLight,
    error = StatusErrorLight,
    onError = Color.White,
    errorContainer = StatusErrorContainerLight,
    onErrorContainer = StatusErrorLight,
    background = n.canvas,
    onBackground = n.ink,
    surface = n.canvas,
    onSurface = n.ink,
    surfaceVariant = n.surfaceSubtle,
    onSurfaceVariant = n.inkSecondary,
    surfaceContainerLowest = n.well,
    surfaceContainerLow = n.surface,
    surfaceContainer = n.surface,
    surfaceContainerHigh = n.surfaceSubtle,
    surfaceContainerHighest = n.surfaceHover,
    outline = n.borderStrong,
    outlineVariant = n.hairline,
)

private val MonoDarkColors = darkColors(MonoDark)
private val MonoLightColors = lightColors(MonoLight)
private val SlateDarkColors = darkColors(SlateDark)
private val SlateLightColors = lightColors(SlateLight)

// Tags, then buttons/chips/pills, then cards, then dialogs and sheets.
private val MonoShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(12.dp),
)

@Composable
fun GuildGainTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    useSystemAccent: Boolean = false,
    look: AppLook = AppLook.MONO,
    content: @Composable () -> Unit,
) {
    val slate = look == AppLook.SLATE
    val base = when {
        slate -> if (darkTheme) SlateDarkColors else SlateLightColors
        else -> if (darkTheme) MonoDarkColors else MonoLightColors
    }
    val context = LocalContext.current
    // Material You: take only the primary colours from the phone's wallpaper palette (Android 12+),
    // keeping GuildGain's own surfaces and its orange (secondary).
    val colorScheme = if (useSystemAccent && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val dynamic = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        base.copy(
            primary = dynamic.primary,
            onPrimary = dynamic.onPrimary,
            primaryContainer = dynamic.primaryContainer,
            onPrimaryContainer = dynamic.onPrimaryContainer,
        )
    } else {
        base
    }
    CompositionLocalProvider(LocalNumericFamily provides if (slate) CondensedFamily else ManropeFamily) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = if (slate) SlateTypography else GuildGainTypography,
            shapes = if (slate) SlateShapes else MonoShapes,
            content = content,
        )
    }
}
