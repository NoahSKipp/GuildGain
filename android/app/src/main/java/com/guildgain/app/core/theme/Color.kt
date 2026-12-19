package com.guildgain.app.core.theme

import androidx.compose.ui.graphics.Color

// Shared Cross-Platform Design Tokens — 1:1 parity with web/tailwind.config.ts & theme.css

// Dark Mode (Primary) — Warm charcoal/slate canvas (never pure #000000)
val DarkCanvas = Color(0xFF111315)
val DarkSurface = Color(0xFF1A1D20)
val DarkSurfaceSubtle = Color(0xFF22262A)
val DarkSurfaceHover = Color(0xFF292E33)
val DarkHairline = Color(0x14FFFFFF)      // rgba(255, 255, 255, 0.08)
val DarkBorderStrong = Color(0x29FFFFFF)  // rgba(255, 255, 255, 0.16)
val DarkInkPrimary = Color(0xFFF1F5F3)
val DarkInkSecondary = Color(0xFF9BA4AC)
val DarkInkMuted = Color(0xFF859099)

// Light Mode — Soft mineral off-white & crisp white surfaces
val LightCanvas = Color(0xFFF6F8F7)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceSubtle = Color(0xFFEDF2EF)
val LightSurfaceHover = Color(0xFFE4EBE7)
val LightHairline = Color(0xFFE2E8E5)
val LightBorderStrong = Color(0xFFC8D3CE)
val LightInkPrimary = Color(0xFF111716)
val LightInkSecondary = Color(0xFF52605C)
val LightInkMuted = Color(0xFF61706B)

// Primary Athletic Accent — Teal / Emerald (active progress & primary actions)
val TealActive = Color(0xFF00BFA5)
val TealActiveAlt = Color(0xFF14B8A6)
val TealInkDark = Color(0xFF04201C)
val TealContainerDark = Color(0xFF0D2824)
val TealPrimaryLight = Color(0xFF0F766E)
val TealContainerLight = Color(0xFFDDF4F0)

// Reserved STRICTLY for 1st-place rank and XP awards
val AmberGold = Color(0xFFF59E0B)
val AmberGoldLight = Color(0xFFB45309)
val AmberContainerDark = Color(0xFF2E2209)
val AmberContainerLight = Color(0xFFFEF3C7)

// Opponent & restrained matchup breakdown tokens (1:1 parity with theme.css)
val OpponentSlateDark = Color(0xFF7C93C3)
val OpponentSlateLight = Color(0xFF4F6696)
val CategoryTodayDark = Color(0xFFE8985E)
val CategoryTodayLight = Color(0xFFC26D2E)
val CategoryConsistencyDark = Color(0xFF60A5FA)
val CategoryConsistencyLight = Color(0xFF2563EB)
val CategoryPeakDark = Color(0xFF4ADE80)
val CategoryPeakLight = Color(0xFF15803D)

// Status Error
val StatusErrorDark = Color(0xFFF87171)
val StatusErrorContainerDark = Color(0xFF2D1618)
val StatusErrorLight = Color(0xFFB91C1C)
val StatusErrorContainerLight = Color(0xFFFEF2F2)

// Compatibility aliases mapped strictly to the disciplined palette
val DarkBackground = DarkCanvas
val DarkSurfaceContainer = DarkSurface
val DarkSurfaceElevated = DarkSurfaceSubtle
val DarkOutline = DarkBorderStrong
val DarkTextPrimary = DarkInkPrimary
val DarkTextSecondary = DarkInkSecondary

val LightBackground = LightCanvas
val LightSurfaceContainer = LightSurface
val LightSurfaceElevated = LightSurfaceSubtle
val LightOutline = LightBorderStrong
val LightTextPrimary = LightInkPrimary
val LightTextSecondary = LightInkSecondary

val EmeraldPrimary = TealActive
val EmeraldContainer = TealContainerDark
val LightEmeraldPrimary = TealPrimaryLight
val LightEmeraldContainer = TealContainerLight
val TealSecondary = TealActiveAlt
val AmberXp = AmberGold
val AmberContainer = AmberContainerDark
val LightAmberXp = AmberGoldLight
val LightAmberContainer = AmberContainerLight
val CoralBurn = StatusErrorDark
val CoralContainer = StatusErrorContainerDark
val PurpleStrength = TealActive
