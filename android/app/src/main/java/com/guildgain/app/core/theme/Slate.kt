package com.guildgain.app.core.theme

import android.graphics.Typeface
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The "Slate" look: the app's design up to v0.4, iron slate and chalk with condensed titles.
// Tones not listed here (gold, errors, orange, categories) are the same in both looks.

internal val SlateDark = Neutrals(
    canvas = Color(0xFF1B2023),
    well = Color(0xFF15191C),
    surface = Color(0xFF242A2E),
    surfaceSubtle = Color(0xFF30383D),
    surfaceHover = Color(0xFF3B444A),
    hairline = Color(0xFF363B3F),
    borderStrong = Color(0xFF4B5459),
    ink = Color(0xFFEDEFEA),
    inkSecondary = Color(0xFFD0D6D4),
    accentContainer = Color(0xFF30383D),
    onAccent = Color(0xFF1B2023),
)

internal val SlateLight = Neutrals(
    canvas = Color(0xFFF2F1EC),
    well = Color(0xFFFBFBF8),
    surface = Color(0xFFFBFBF8),
    surfaceSubtle = Color(0xFFE9E8E2),
    surfaceHover = Color(0xFFDFDED7),
    hairline = Color(0xFFDDDCD4),
    borderStrong = Color(0xFFC3C2B9),
    ink = Color(0xFF1B2023),
    inkSecondary = Color(0xFF4C575B),
    accentContainer = Color(0xFFDFDED7),
    onAccent = Color(0xFFF2F1EC),
)

internal val SlateShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(16.dp),
)

/** Condensed grotesque for numbers and titles: the phone's own "sans-serif-condensed". */
internal val CondensedFamily: FontFamily by lazy {
    FontFamily(Typeface.create("sans-serif-condensed", Typeface.NORMAL))
}

internal val SlateTypography: Typography by lazy { slateBase().smartWrap() }

private fun slateBase() = Typography(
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
