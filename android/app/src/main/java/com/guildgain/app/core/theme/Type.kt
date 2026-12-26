package com.guildgain.app.core.theme

import androidx.compose.material3.Typography
import android.graphics.Typeface
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.sp

/**
 * Shared typography scale paired for hardware-utility legibility:
 * - UI & headings: clean sans family (mirrors Plus Jakarta Sans on Web)
 * - Metrics, ranks, XP, countdowns: FontFamily.Monospace + tabular numerals ("tnum")
 */
/** Condensed grotesque for numbers and titles (system "sans-serif-condensed", no bundled font). */
val CondensedFamily: FontFamily = FontFamily(Typeface.create("sans-serif-condensed", Typeface.NORMAL))

object GuildGainNumericStyles {
    val HeroMetric = TextStyle(
        fontFamily = CondensedFamily,
        fontSize = 34.sp,
        lineHeight = 38.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum",
    )

    val MetricLarge = TextStyle(
        fontFamily = CondensedFamily,
        fontSize = 25.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.25).sp,
        fontFeatureSettings = "tnum",
    )

    val MetricMedium = TextStyle(
        fontFamily = CondensedFamily,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    )

    val MetricSmall = TextStyle(
        fontFamily = CondensedFamily,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    )

    val Eyebrow = TextStyle(
        fontFamily = CondensedFamily,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.8.sp,
        fontFeatureSettings = "tnum",
    )
}

private val BaseTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = CondensedFamily,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum",
    ),
    headlineMedium = TextStyle(
        fontFamily = CondensedFamily,
        fontSize = 28.sp,
        lineHeight = 33.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.3).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = CondensedFamily,
        fontSize = 23.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = CondensedFamily,
        fontSize = 21.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    ),
)

private fun TextStyle.smartWrap() = copy(
    hyphens = Hyphens.Auto,
    lineBreak = LineBreak.Paragraph,
)

/**
 * Long compound words (German "Wettbewerbseinstellungen") must hyphenate instead of overflowing or
 * leaving one-word lines. Paragraph line breaking balances ragged edges on multi-line text.
 */
val GuildGainTypography = Typography(
    displaySmall = BaseTypography.displaySmall.smartWrap(),
    headlineMedium = BaseTypography.headlineMedium.smartWrap(),
    headlineSmall = BaseTypography.headlineSmall.smartWrap(),
    titleLarge = BaseTypography.titleLarge.smartWrap(),
    titleMedium = BaseTypography.titleMedium.smartWrap(),
    titleSmall = BaseTypography.titleSmall.smartWrap(),
    bodyLarge = BaseTypography.bodyLarge.smartWrap(),
    bodyMedium = BaseTypography.bodyMedium.smartWrap(),
    bodySmall = BaseTypography.bodySmall.smartWrap(),
    labelLarge = BaseTypography.labelLarge.smartWrap(),
    labelMedium = BaseTypography.labelMedium.smartWrap(),
    labelSmall = BaseTypography.labelSmall.smartWrap(),
)
