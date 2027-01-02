package com.guildgain.app.core.theme

import androidx.compose.ui.graphics.Color

// Android design tokens. The "Mono" look: flat black (or off-white) pages with outlined cards.
// The other look is in Slate.kt; the web client has its own.

/** The greys a look is made of. Primary is the text colour, not a hue; the only hue is EmberLive. */
internal data class Neutrals(
    val canvas: Color,
    val well: Color,
    val surface: Color,
    val surfaceSubtle: Color,
    val surfaceHover: Color,
    val hairline: Color,
    val borderStrong: Color,
    val ink: Color,
    val inkSecondary: Color,
    val accentContainer: Color,
    val onAccent: Color,
)

internal val MonoDark = Neutrals(
    canvas = Color(0xFF000000),
    well = Color(0xFF000000),
    surface = Color(0xFF111111),
    surfaceSubtle = Color(0xFF1A1A1A),
    surfaceHover = Color(0xFF262626),
    hairline = Color(0xFF2A2A2A),
    borderStrong = Color(0xFF3D3D3D),
    ink = Color(0xFFF5F5F5),
    inkSecondary = Color(0xFF9A9A9A),
    accentContainer = Color(0xFF262626),
    onAccent = Color(0xFF000000),
)

internal val MonoLight = Neutrals(
    canvas = Color(0xFFF4F4F4),
    well = Color(0xFFFFFFFF),
    surface = Color(0xFFFFFFFF),
    surfaceSubtle = Color(0xFFEFEFEF),
    surfaceHover = Color(0xFFE6E6E6),
    hairline = Color(0xFFDCDCDC),
    borderStrong = Color(0xFFB8B8B8),
    ink = Color(0xFF141414),
    inkSecondary = Color(0xFF666666),
    accentContainer = Color(0xFFE6E6E6),
    onAccent = Color(0xFFF4F4F4),
)

val CapsuleEmeraldInkDark = Color(0xFF7FB8A4)
val CapsuleEmeraldInkLight = Color(0xFF2F6B59)

val CapsuleVioletInkDark = Color(0xFFB5A8D0)
val CapsuleVioletInkLight = Color(0xFF655487)

val CapsuleCobaltInkDark = Color(0xFF86B8CC)
val CapsuleCobaltInkLight = Color(0xFF2F6577)

val CapsuleCoralInkDark = Color(0xFFD99A9F)
val CapsuleCoralInkLight = Color(0xFF8F4A50)

// Reserved STRICTLY for 1st-place rank and XP awards
val AmberGold = Color(0xFFF59E0B)
val AmberGoldLight = Color(0xFFB45309)
val AmberContainerDark = Color(0xFF2E2209)
val AmberContainerLight = Color(0xFFFEF3C7)

// Opponent & restrained matchup breakdown tokens (1:1 parity with theme.css)
val OpponentSlateDark = Color(0xFF7C93C3)
val OpponentSlateLight = Color(0xFF4F6696)
val CategoryTodayDark = Color(0xFFFF6A3D)
val CategoryTodayLight = Color(0xFFC23F18)
val CategoryConsistencyDark = Color(0xFF86B8CC)
val CategoryConsistencyLight = Color(0xFF2F6577)
val CategoryPeakDark = Color(0xFF7FB8A4)
val CategoryPeakLight = Color(0xFF2F6B59)

// Status Error
val StatusErrorDark = Color(0xFFF87171)
val StatusErrorContainerDark = Color(0xFF2D1618)
val StatusErrorLight = Color(0xFFB91C1C)
val StatusErrorContainerLight = Color(0xFFFEF2F2)

// Live-state accent (running challenge, today). Used sparingly; everything else is neutral.
val EmberLive = Color(0xFFFF6A3D)
val EmberLiveLight = Color(0xFFC23F18)
