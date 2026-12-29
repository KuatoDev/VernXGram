package id.vern.zetagram.core.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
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

/**
 * Typography with expressive variable-font axes applied to the system sans-serif
 * (for example Google Sans Flex or Roboto Flex where the device ships one).
 * Axes the installed font does not support are ignored by the platform, and the
 * untouched [Typography] is returned when every axis is at its default.
 */
@OptIn(ExperimentalTextApi::class)
fun expressiveTypography(weightDelta: Int, width: Int, roundness: Int): Typography {
    if (weightDelta == 0 && width == 100 && roundness == 0) return Typography
    val family = FontFamily(
        (100..900 step 50).flatMap { weight ->
            listOf(FontStyle.Normal, FontStyle.Italic).map { style ->
                Font(
                    familyName = DeviceFontFamilyName("sans-serif"),
                    weight = FontWeight(weight),
                    style = style,
                    variationSettings = FontVariation.Settings(
                        FontWeight(weight),
                        style,
                        FontVariation.width(width.toFloat()),
                        FontVariation.Setting("ROND", roundness.toFloat()),
                    ),
                )
            }
        },
    )
    fun TextStyle.expressive(): TextStyle = copy(
        fontFamily = family,
        fontWeight = FontWeight(((fontWeight?.weight ?: 400) + weightDelta).coerceIn(100, 900)),
    )
    val base = Typography
    return base.copy(
        displayLarge = base.displayLarge.expressive(),
        displayMedium = base.displayMedium.expressive(),
        displaySmall = base.displaySmall.expressive(),
        headlineLarge = base.headlineLarge.expressive(),
        headlineMedium = base.headlineMedium.expressive(),
        headlineSmall = base.headlineSmall.expressive(),
        titleLarge = base.titleLarge.expressive(),
        titleMedium = base.titleMedium.expressive(),
        titleSmall = base.titleSmall.expressive(),
        bodyLarge = base.bodyLarge.expressive(),
        bodyMedium = base.bodyMedium.expressive(),
        bodySmall = base.bodySmall.expressive(),
        labelLarge = base.labelLarge.expressive(),
        labelMedium = base.labelMedium.expressive(),
        labelSmall = base.labelSmall.expressive(),
        displayLargeEmphasized = base.displayLargeEmphasized.expressive(),
        displayMediumEmphasized = base.displayMediumEmphasized.expressive(),
        displaySmallEmphasized = base.displaySmallEmphasized.expressive(),
        headlineLargeEmphasized = base.headlineLargeEmphasized.expressive(),
        headlineMediumEmphasized = base.headlineMediumEmphasized.expressive(),
        headlineSmallEmphasized = base.headlineSmallEmphasized.expressive(),
        titleLargeEmphasized = base.titleLargeEmphasized.expressive(),
        titleMediumEmphasized = base.titleMediumEmphasized.expressive(),
        titleSmallEmphasized = base.titleSmallEmphasized.expressive(),
        bodyLargeEmphasized = base.bodyLargeEmphasized.expressive(),
        bodyMediumEmphasized = base.bodyMediumEmphasized.expressive(),
        bodySmallEmphasized = base.bodySmallEmphasized.expressive(),
        labelLargeEmphasized = base.labelLargeEmphasized.expressive(),
        labelMediumEmphasized = base.labelMediumEmphasized.expressive(),
        labelSmallEmphasized = base.labelSmallEmphasized.expressive(),
    )
}
