package com.guildgain.app.core.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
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

/** Manrope, bundled as one variable font (licence in assets/licenses). */
@OptIn(ExperimentalTextApi::class)
val ManropeFamily = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold)
        .map { Font(R.font.manrope, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight))) },
)

/** The font for figures in the current look. */
internal val LocalNumericFamily = staticCompositionLocalOf<FontFamily> { ManropeFamily }

/** Styles for figures, with tabular numerals ("tnum"). */
object GuildGainNumericStyles {
    private val metricLarge = TextStyle(
        fontSize = 25.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.25).sp,
        fontFeatureSettings = "tnum",
    )

    private val metricMedium = TextStyle(
        fontSize = 17.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    )

    private val metricSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    )

    private val eyebrow = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.8.sp,
        fontFeatureSettings = "tnum",
    )

    val MetricLarge: TextStyle @Composable @ReadOnlyComposable get() = metricLarge.inCurrentLook()
    val MetricMedium: TextStyle @Composable @ReadOnlyComposable get() = metricMedium.inCurrentLook()
    val MetricSmall: TextStyle @Composable @ReadOnlyComposable get() = metricSmall.inCurrentLook()
    val Eyebrow: TextStyle @Composable @ReadOnlyComposable get() = eyebrow.inCurrentLook()

    @Composable
    @ReadOnlyComposable
    private fun TextStyle.inCurrentLook() = copy(fontFamily = LocalNumericFamily.current)
}

private val BaseTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = ManropeFamily,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum",
    ),
    headlineMedium = TextStyle(
        fontFamily = ManropeFamily,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = ManropeFamily,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = ManropeFamily,
        fontSize = 17.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = TextStyle(
        fontFamily = ManropeFamily,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.SemiBold,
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
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    labelMedium = TextStyle(
        fontFamily = ManropeFamily,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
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
internal fun Typography.smartWrap() = Typography(
    displaySmall = displaySmall.smartWrap(),
    headlineMedium = headlineMedium.smartWrap(),
    headlineSmall = headlineSmall.smartWrap(),
    titleLarge = titleLarge.smartWrap(),
    titleMedium = titleMedium.smartWrap(),
    titleSmall = titleSmall.smartWrap(),
    bodyLarge = bodyLarge.smartWrap(),
    bodyMedium = bodyMedium.smartWrap(),
    bodySmall = bodySmall.smartWrap(),
    labelLarge = labelLarge.smartWrap(),
    labelMedium = labelMedium.smartWrap(),
    labelSmall = labelSmall.smartWrap(),
)

val GuildGainTypography = BaseTypography.smartWrap()
