package com.tunecloud.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tunecloud.app.R
import com.tunecloud.app.domain.model.AppFontStyle

@OptIn(ExperimentalTextApi::class)
private fun buildVariableFamily(
    resId: Int,
    hasOpticalSize: Boolean,
): FontFamily = FontFamily(
    Font(
        resId = resId,
        weight = FontWeight.Normal,
        variationSettings = if (hasOpticalSize) {
            FontVariation.Settings(FontVariation.weight(400), FontVariation.opticalSizing(16.sp))
        } else {
            FontVariation.Settings(FontVariation.weight(400))
        },
    ),
    Font(
        resId = resId,
        weight = FontWeight.Medium,
        variationSettings = if (hasOpticalSize) {
            FontVariation.Settings(FontVariation.weight(500), FontVariation.opticalSizing(16.sp))
        } else {
            FontVariation.Settings(FontVariation.weight(500))
        },
    ),
    Font(
        resId = resId,
        weight = FontWeight.SemiBold,
        variationSettings = if (hasOpticalSize) {
            FontVariation.Settings(FontVariation.weight(600), FontVariation.opticalSizing(20.sp))
        } else {
            FontVariation.Settings(FontVariation.weight(600))
        },
    ),
    Font(
        resId = resId,
        weight = FontWeight.Bold,
        variationSettings = if (hasOpticalSize) {
            FontVariation.Settings(FontVariation.weight(700), FontVariation.opticalSizing(26.sp))
        } else {
            FontVariation.Settings(FontVariation.weight(700))
        },
    ),
    Font(
        resId = resId,
        weight = FontWeight.ExtraBold,
        variationSettings = if (hasOpticalSize) {
            FontVariation.Settings(FontVariation.weight(750), FontVariation.opticalSizing(34.sp))
        } else {
            FontVariation.Settings(FontVariation.weight(800))
        },
    ),
)

val GoogleSansFamily: FontFamily = buildVariableFamily(R.font.google_sans, hasOpticalSize = true)
val OnestFamily: FontFamily = buildVariableFamily(R.font.onest, hasOpticalSize = false)
val InterFamily: FontFamily = buildVariableFamily(R.font.inter, hasOpticalSize = true)

fun typographyFor(style: AppFontStyle): Typography {
    val family = when (style) {
        AppFontStyle.GOOGLE_SANS -> GoogleSansFamily
        AppFontStyle.ONEST -> OnestFamily
        AppFontStyle.INTER -> InterFamily
    }
    return Typography(
        displayLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 44.sp,
            lineHeight = 50.sp,
            letterSpacing = (-1.0).sp,
        ),
        displayMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 36.sp,
            lineHeight = 42.sp,
            letterSpacing = (-0.8).sp,
        ),
        displaySmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp,
            lineHeight = 36.sp,
            letterSpacing = (-0.6).sp,
        ),
        headlineLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 27.sp,
            lineHeight = 33.sp,
            letterSpacing = (-0.5).sp,
        ),
        headlineMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 22.5.sp,
            lineHeight = 28.sp,
            letterSpacing = (-0.35).sp,
        ),
        headlineSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 19.sp,
            lineHeight = 25.sp,
            letterSpacing = (-0.2).sp,
        ),
        titleLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 19.sp,
            lineHeight = 25.sp,
            letterSpacing = (-0.15).sp,
        ),
        titleMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.5.sp,
            lineHeight = 21.sp,
            letterSpacing = (-0.05).sp,
        ),
        titleSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 19.sp,
        ),
        bodyLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            lineHeight = 21.sp,
        ),
        bodyMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 13.5.sp,
            lineHeight = 19.sp,
        ),
        bodySmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp,
        ),
        labelLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.5.sp,
            lineHeight = 18.sp,
        ),
        labelMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFeatureSettings = "tnum",
        ),
        labelSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = 0.15.sp,
            fontFeatureSettings = "tnum",
        ),
    )
}

val TuneCloudShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(34.dp),
)
