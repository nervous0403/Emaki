package com.emaki.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Folio type scale. Titles use system Serif, UI copy Sans, kickers/numbers Mono. */
object FolioTypography {
    val Display = TextStyle(
        fontFamily = FontFamily.Serif,
        fontSize = 34.sp,
        lineHeight = 42.sp,
        fontWeight = FontWeight.W700,
        letterSpacing = (-0.2).sp,
    )
    val DisplayTablet = TextStyle(
        fontFamily = FontFamily.Serif,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.W700,
        letterSpacing = (-0.2).sp,
    )
    val Title = TextStyle(
        fontFamily = FontFamily.Serif,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.W700,
    )
    val TitlePhone = TextStyle(
        fontFamily = FontFamily.Serif,
        fontSize = 21.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.W700,
    )
    val Section = TextStyle(
        fontFamily = FontFamily.Serif,
        fontSize = 18.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.W700,
    )
    val CardTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.W600,
    )
    val Body = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.W400,
    )
    val Label = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.W600,
    )
    val Meta = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.W400,
    )
    val Kicker = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.W600,
        letterSpacing = 1.5.sp,
    )
    val Mono = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.W500,
        fontFeatureSettings = "tnum",
    )
    val Tag = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.W600,
    )
    val Micro = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 8.5.sp,
        lineHeight = 11.sp,
        fontWeight = FontWeight.W700,
        letterSpacing = 0.5.sp,
    )

    internal fun toMaterialTypography(): Typography = Typography(
        displayLarge = Display,
        displayMedium = DisplayTablet,
        headlineLarge = Title,
        headlineMedium = Section,
        titleLarge = TitlePhone,
        titleMedium = CardTitle,
        bodyLarge = Body,
        bodyMedium = Body,
        bodySmall = Meta,
        labelLarge = Label,
        labelMedium = Tag,
        labelSmall = Kicker,
    )
}
