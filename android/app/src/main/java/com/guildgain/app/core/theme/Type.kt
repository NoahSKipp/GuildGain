package com.guildgain.app.core.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.sp
import com.guildgain.app.R

/** Shared type scale: Manrope throughout, tabular numerals ("tnum") for figures. */
/** Manrope, bundled as one variable font (licence in assets/licenses). */
@OptIn(ExperimentalTextApi::class)
val ManropeFamily = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold)
        .map { Font(R.font.manrope, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight))) },
)

object GuildGainNumericStyles {
    val HeroMetric = TextStyle(
        fontFamily = ManropeFamily,
        fontSize = 34.sp,
        lineHeight = 38.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum",
    )

    val MetricLarge = TextStyle(
        fontFamily = ManropeFamily,
        fontSize = 25.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.25).sp,
        fontFeatureSettings = "tnum",
    )

    val MetricMedium = TextStyle(
        fontFamily = ManropeFamily,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    )

    val MetricSmall = TextStyle(
        fontFamily = ManropeFamily,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    )

    val Eyebrow = TextStyle(
        fontFamily = ManropeFamily,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.8.sp,
        fontFeatureSettings = "tnum",
    )
}

private val BaseTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = ManropeFamily,
        fontSize = 30.sp,
        lineHeight = 38.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum",
    ),
    headlineMedium = TextStyle(
        fontFamily = ManropeFamily,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.5).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = ManropeFamily,
        fontSize = 22.sp,
        lineHeight = 29.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = ManropeFamily,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.ExtraBold,
    ),
    titleMedium = TextStyle(
        fontFamily = ManropeFamily,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Bold,
    ),
    titleSmall = TextStyle(
        fontFamily = ManropeFamily,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontFamily = ManropeFamily,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Medium,
    ),
    bodyMedium = TextStyle(
        fontFamily = ManropeFamily,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
    ),
    bodySmall = TextStyle(
        fontFamily = ManropeFamily,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelLarge = TextStyle(
        fontFamily = ManropeFamily,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Bold,
    ),
    labelMedium = TextStyle(
        fontFamily = ManropeFamily,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
    ),
    labelSmall = TextStyle(
        fontFamily = ManropeFamily,
        fontSize = 12.sp,
        lineHeight = 16.sp,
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
