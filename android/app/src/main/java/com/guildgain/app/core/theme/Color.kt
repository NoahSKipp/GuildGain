package com.guildgain.app.core.theme

import androidx.compose.ui.graphics.Color

// Shared Cross-Platform Design Tokens — 1:1 parity with web/tailwind.config.ts & theme.css

// Dark Mode (Primary) — GuildGain cool graphite athletic arena (distinct from Fitbit pine green)
val DarkCanopy = Color(0xFF242A2E)
val DarkCanvas = Color(0xFF1B2023)
val DarkSurface = Color(0xFF242A2E)
val DarkSurfaceSubtle = Color(0xFF30383D)
val DarkSurfaceHover = Color(0xFF3B444A)
val DarkHairline = Color(0x0DFFFFFF)      // rgba(255, 255, 255, 0.08)
val DarkBorderStrong = Color(0x24FFFFFF)  // rgba(255, 255, 255, 0.16)
val DarkInkPrimary = Color(0xFFEDEFEA)
val DarkInkSecondary = Color(0xFFD0D6D4)
val DarkInkMuted = Color(0xFFA9B2B4)

// Light Mode — Crisp chalk/slate athletic arena
val LightCanopy = Color(0xFFE9E8E2)
val LightCanvas = Color(0xFFF2F1EC)
val LightSurface = Color(0xFFFBFBF8)
val LightSurfaceSubtle = Color(0xFFE9E8E2)
val LightSurfaceHover = Color(0xFFDFDED7)
val LightHairline = Color(0xFFDDDCD4)
val LightBorderStrong = Color(0xFFC3C2B9)
val LightInkPrimary = Color(0xFF1B2023)
val LightInkSecondary = Color(0xFF4C575B)
val LightInkMuted = Color(0xFF5F6B6F)

// Primary: chalk on slate (dark), iron ink on paper (light). Not a hue; the only hue is EmberLive.
val AccentActive = Color(0xFFEDEFEA)
val AccentActiveAlt = Color(0xFFFF6A3D)
val AccentInkDark = Color(0xFF1B2023)
val AccentContainerDark = Color(0xFF30383D)
val AccentPrimaryLight = Color(0xFF1B2023)
val AccentContainerLight = Color(0xFFDFDED7)

// GuildGain Arena Icon Accents (used for tinted squircle badges & top accent stripes)
val CobaltActionDark = Color(0xFF0B6299)
val CobaltActionLight = Color(0xFF0B5A94)
val CobaltChartDark = Color(0xFF38BDF8)
val CobaltChartLight = Color(0xFF0284C7)

val CapsuleEmeraldDark = Color(0xFF2A3435)
val CapsuleEmeraldInkDark = Color(0xFF7FB8A4)
val CapsuleEmeraldLight = Color(0xFFE1EAE4)
val CapsuleEmeraldInkLight = Color(0xFF2F6B59)

val CapsuleVioletDark = Color(0xFF2F3239)
val CapsuleVioletInkDark = Color(0xFFB5A8D0)
val CapsuleVioletLight = Color(0xFFE8E5EC)
val CapsuleVioletInkLight = Color(0xFF655487)

val CapsuleCobaltDark = Color(0xFF2A343A)
val CapsuleCobaltInkDark = Color(0xFF86B8CC)
val CapsuleCobaltLight = Color(0xFFE0E8EB)
val CapsuleCobaltInkLight = Color(0xFF2F6577)

val CapsuleCoralDark = Color(0xFF343134)
val CapsuleCoralInkDark = Color(0xFFD99A9F)
val CapsuleCoralLight = Color(0xFFEFE4E2)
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

val EmeraldPrimary = AccentActive
val EmeraldContainer = AccentContainerDark
val LightEmeraldPrimary = AccentPrimaryLight
val LightEmeraldContainer = AccentContainerLight
val TealSecondary = AccentActiveAlt
val AmberXp = AmberGold
val AmberContainer = AmberContainerDark
val LightAmberXp = AmberGoldLight
val LightAmberContainer = AmberContainerLight
val CoralBurn = StatusErrorDark
val CoralContainer = StatusErrorContainerDark
val PurpleStrength = AccentActive

// Live-state accent (running challenge, today). Used sparingly; everything else is chalk on slate.
val EmberLive = Color(0xFFFF6A3D)
val EmberLiveLight = Color(0xFFC23F18)
val DarkWell = Color(0xFF15191C)
