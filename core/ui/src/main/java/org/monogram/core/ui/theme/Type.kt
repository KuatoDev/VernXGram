package org.monogram.core.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

// Paragraph direction follows the text itself (Arabic/Persian text reads
// right-to-left even in an LTR UI); text without a strong directional
// character falls back to the layout direction instead of forcing LTR,
// so neutral text aligns to the start edge in RTL locales.
private fun TextStyle.contentDirection(): TextStyle = copy(textDirection = TextDirection.Content)

private val BaseTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        letterSpacing = 0.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.15.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.15.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.25.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
)

val Typography = Typography(
    displayLarge = BaseTypography.displayLarge.contentDirection(),
    displayMedium = BaseTypography.displayMedium.contentDirection(),
    displaySmall = BaseTypography.displaySmall.contentDirection(),
    headlineLarge = BaseTypography.headlineLarge.contentDirection(),
    headlineMedium = BaseTypography.headlineMedium.contentDirection(),
    headlineSmall = BaseTypography.headlineSmall.contentDirection(),
    titleLarge = BaseTypography.titleLarge.contentDirection(),
    titleMedium = BaseTypography.titleMedium.contentDirection(),
    titleSmall = BaseTypography.titleSmall.contentDirection(),
    bodyLarge = BaseTypography.bodyLarge.contentDirection(),
    bodyMedium = BaseTypography.bodyMedium.contentDirection(),
    bodySmall = BaseTypography.bodySmall.contentDirection(),
    labelLarge = BaseTypography.labelLarge.contentDirection(),
    labelMedium = BaseTypography.labelMedium.contentDirection(),
    labelSmall = BaseTypography.labelSmall.contentDirection(),
)

fun TextStyle.scaledToMessageSize(
    sizeSp: Int,
    lineSpacing: Float = 1f,
    letterSpacingEm: Float = 0f,
    defaultSp: Int = 16,
): TextStyle {
    val scale = sizeSp / defaultSp.toFloat()
    val spacing = lineSpacing.coerceIn(0.9f, 1.6f)
    val tracking = letterSpacingEm.coerceIn(0f, 0.12f)
    if (scale == 1f && spacing == 1f && tracking == 0f) return this
    return copy(
        fontSize = fontSize * scale,
        lineHeight = lineHeight * scale * spacing,
        letterSpacing = if (tracking == 0f) letterSpacing else tracking.em,
    )
}
