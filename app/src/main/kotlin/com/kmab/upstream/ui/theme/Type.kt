package com.kmab.upstream.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.kmab.upstream.R

val SofiaSans = FontFamily(
    Font(R.font.sofia_sans_regular, FontWeight.Normal),
    Font(R.font.sofia_sans_medium, FontWeight.Medium),
    Font(R.font.sofia_sans_semibold, FontWeight.SemiBold),
    Font(R.font.sofia_sans_bold, FontWeight.Bold),
)

val SofiaSansCondensed = FontFamily(
    Font(R.font.sofia_sans_condensed_semibold, FontWeight.SemiBold),
    Font(R.font.sofia_sans_condensed_bold, FontWeight.Bold),
)

@Immutable
data class UpstreamTypography(
    val displayTime: TextStyle = TextStyle(
        fontFamily = SofiaSansCondensed,
        fontWeight = FontWeight.Bold,
        fontSize = 44.sp,
        lineHeight = 48.sp,
        letterSpacing = (-0.01).em,
        fontFeatureSettings = "tnum",
    ),
    val displayTimeCondensed: TextStyle = TextStyle(
        fontFamily = SofiaSansCondensed,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.01).em,
        fontFeatureSettings = "tnum",
    ),
    val timeRow: TextStyle = TextStyle(
        fontFamily = SofiaSansCondensed,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 24.sp,
        fontFeatureSettings = "tnum",
    ),
    val numberSmall: TextStyle = TextStyle(
        fontFamily = SofiaSansCondensed,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = "tnum",
    ),
    val m3: Typography = Typography(
        headlineMedium = TextStyle(
            fontFamily = SofiaSans,
            fontWeight = FontWeight.Bold,
            fontSize = 28.sp,
            lineHeight = 34.sp,
            letterSpacing = (-0.01).em,
        ),
        titleLarge = TextStyle(
            fontFamily = SofiaSans,
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp,
            lineHeight = 26.sp,
        ),
        titleMedium = TextStyle(
            fontFamily = SofiaSans,
            fontWeight = FontWeight.SemiBold,
            fontSize = 17.sp,
            lineHeight = 22.sp,
        ),
        bodyLarge = TextStyle(
            fontFamily = SofiaSans,
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp,
            lineHeight = 24.sp,
        ),
        bodyMedium = TextStyle(
            fontFamily = SofiaSans,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        ),
        labelLarge = TextStyle(
            fontFamily = SofiaSans,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.01.em,
        ),
        labelMedium = TextStyle(
            fontFamily = SofiaSans,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.01.em,
        ),
    ),
)

val DefaultUpstreamTypography = UpstreamTypography()
