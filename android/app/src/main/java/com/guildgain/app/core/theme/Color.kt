package com.guildgain.app.core.theme

import androidx.compose.ui.graphics.Color

// Shared Cross-Platform Design Tokens — 1:1 parity with web/tailwind.config.ts & theme.css

// Dark Mode (Primary) — GuildGain cool graphite athletic arena (distinct from Fitbit pine green)
val DarkCanopy = Color(0xFF151B23)
val DarkCanvas = Color(0xFF0C0F13)
val DarkSurface = Color(0xFF141920)
val DarkSurfaceSubtle = Color(0xFF1D232C)
val DarkSurfaceHover = Color(0xFF252C36)
val DarkHairline = Color(0x14FFFFFF)      // rgba(255, 255, 255, 0.08)
val DarkBorderStrong = Color(0x29FFFFFF)  // rgba(255, 255, 255, 0.16)
val DarkInkPrimary = Color(0xFFF3F6F8)
val DarkInkSecondary = Color(0xFF9BA7B4)
val DarkInkMuted = Color(0xFF7E8B98)

// Light Mode — Crisp chalk/slate athletic arena
val LightCanopy = Color(0xFFECF1F4)
val LightCanvas = Color(0xFFF6F8FA)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceSubtle = Color(0xFFEDF1F5)
val LightSurfaceHover = Color(0xFFE2E8EE)
val LightHairline = Color(0xFFE1E6EC)
val LightBorderStrong = Color(0xFFC5CED8)
val LightInkPrimary = Color(0xFF0F1720)
val LightInkSecondary = Color(0xFF4E5B68)
val LightInkMuted = Color(0xFF637180)

// Primary Athletic Accent — Electric Teal (active progress & GuildGain nav pill)
val TealActive = Color(0xFF00D1B2)
val TealActiveAlt = Color(0xFF14B8A6)
val TealInkDark = Color(0xFF031F1B)
val TealContainerDark = Color(0xFF0E2B2A)
val TealPrimaryLight = Color(0xFF0F766E)
val TealContainerLight = Color(0xFFDDF5F0)

// GuildGain Arena Icon Accents (used for tinted squircle badges & top accent stripes)
val CobaltActionDark = Color(0xFF0B6299)
val CobaltActionLight = Color(0xFF0B5A94)
val CobaltChartDark = Color(0xFF38BDF8)
val CobaltChartLight = Color(0xFF0284C7)

val CapsuleEmeraldDark = Color(0xFF112926)
val CapsuleEmeraldInkDark = Color(0xFF2DD4BF)
val CapsuleEmeraldLight = Color(0xFFDDF5F0)
val CapsuleEmeraldInkLight = Color(0xFF0F766E)

val CapsuleVioletDark = Color(0xFF231936)
val CapsuleVioletInkDark = Color(0xFFC084FC)
val CapsuleVioletLight = Color(0xFFF0E8FC)
val CapsuleVioletInkLight = Color(0xFF7C3AED)

val CapsuleCobaltDark = Color(0xFF122338)
val CapsuleCobaltInkDark = Color(0xFF38BDF8)
val CapsuleCobaltLight = Color(0xFFE0F2FE)
val CapsuleCobaltInkLight = Color(0xFF0284C7)

val CapsuleCoralDark = Color(0xFF2E1B16)
val CapsuleCoralInkDark = Color(0xFFFF7A59)
val CapsuleCoralLight = Color(0xFFFEEAE4)
val CapsuleCoralInkLight = Color(0xFFD94826)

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
