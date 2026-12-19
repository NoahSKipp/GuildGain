package com.guildgain.app.core.theme

import androidx.compose.ui.graphics.Color

// Shared Cross-Platform Design Tokens — 1:1 parity with web/tailwind.config.ts & theme.css

// Dark Mode (Primary) — Deep obsidian/charcoal canvas (never pure #000000)
val DarkCanopy = Color(0xFF10211E)
val DarkCanvas = Color(0xFF0D1012)
val DarkSurface = Color(0xFF171B1F)
val DarkSurfaceSubtle = Color(0xFF20252B)
val DarkSurfaceHover = Color(0xFF292E33)
val DarkHairline = Color(0x14FFFFFF)      // rgba(255, 255, 255, 0.08)
val DarkBorderStrong = Color(0x29FFFFFF)  // rgba(255, 255, 255, 0.16)
val DarkInkPrimary = Color(0xFFF1F5F3)
val DarkInkSecondary = Color(0xFF9BA4AC)
val DarkInkMuted = Color(0xFF859099)

// Light Mode — Soft mineral off-white & crisp white surfaces
val LightCanopy = Color(0xFFE5F2EE)
val LightCanvas = Color(0xFFF5F7F6)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceSubtle = Color(0xFFEAF0ED)
val LightSurfaceHover = Color(0xFFE1E8E4)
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

// Expressive Cockpit Accents — Cobalt action/chart & color-drenched capsules
val CobaltActionDark = Color(0xFF0D5487)
val CobaltActionLight = Color(0xFF0B5A94)
val CobaltChartDark = Color(0xFF2E9AFF)
val CobaltChartLight = Color(0xFF0284C7)

val CapsuleEmeraldDark = Color(0xFF0F4439)
val CapsuleEmeraldInkDark = Color(0xFF5EEAD4)
val CapsuleEmeraldLight = Color(0xFFD6F2EA)
val CapsuleEmeraldInkLight = Color(0xFF0F6B5C)

val CapsuleVioletDark = Color(0xFF35205C)
val CapsuleVioletInkDark = Color(0xFFD8B4FE)
val CapsuleVioletLight = Color(0xFFECE3FB)
val CapsuleVioletInkLight = Color(0xFF6D28D9)

val CapsuleCobaltDark = Color(0xFF133156)
val CapsuleCobaltInkDark = Color(0xFF7DD3FC)
val CapsuleCobaltLight = Color(0xFFDDEEFF)
val CapsuleCobaltInkLight = Color(0xFF075985)

val CapsuleCoralDark = Color(0xFF4A231B)
val CapsuleCoralInkDark = Color(0xFFFDBA74)
val CapsuleCoralLight = Color(0xFFFDE8DC)
val CapsuleCoralInkLight = Color(0xFFB45309)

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
