package org.monogram.core.ui.theme

import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.monogram.core.ui.AppearanceMode

enum class AppearanceShadowStyle {
    Material,
    Glass,
    Neumorphic,
    NeonGlow,
    CenteredDropColor,
}

val AppearanceMode.flatBackground: Boolean
    get() = when (this) {
        AppearanceMode.MaterialDesign3 -> false
        AppearanceMode.Glassmorphism -> false
        AppearanceMode.Neumorphism -> true
        AppearanceMode.CyberpunkNeon -> true
        AppearanceMode.NeoBrutalism -> true
    }

data class AppearanceTokens(
    val mode: AppearanceMode,
    val dark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val accent: Color,
    val onAccent: Color,
    val accentContainer: Color,
    val onAccentContainer: Color,
    val borderColor: Color,
    val borderWidth: Dp,
    val cornerRadius: Dp,
    val pillCornerRadius: Dp,
    val shadowStyle: AppearanceShadowStyle,
    val shadowColor: Color,
    val highlightColor: Color,
    val shadowElevation: Dp,
    val surfaceAlpha: Float,
    val flatBackground: Boolean,
    val shadowInset: Dp = 0.dp,
    val dialogAlpha: Float = 1f,
) {
    val surfaceWithAlpha: Color get() = surface.copy(alpha = surfaceAlpha)
    val surfaceContainerWithAlpha: Color get() = surfaceContainer.copy(alpha = surfaceAlpha)
    val dialogContainer: Color get() = surfaceContainerHigh.copy(alpha = dialogAlpha)
    val selectedTint: Color get() = accent.copy(alpha = 0.14f)
    val pillShape: Shape get() = RoundedCornerShape(percent = 50)
    val isMaterial: Boolean get() = mode == AppearanceMode.MaterialDesign3
    val cardCornerRadius: Dp
        get() = when (mode) {
            AppearanceMode.MaterialDesign3, AppearanceMode.Glassmorphism -> 24.dp
            AppearanceMode.Neumorphism -> 22.dp
            AppearanceMode.CyberpunkNeon -> 10.dp
            AppearanceMode.NeoBrutalism -> 8.dp
        }
    val largeCornerRadius: Dp
        get() = when (mode) {
            AppearanceMode.MaterialDesign3 -> 20.dp
            AppearanceMode.Glassmorphism -> 24.dp
            AppearanceMode.Neumorphism -> 22.dp
            AppearanceMode.CyberpunkNeon -> 10.dp
            AppearanceMode.NeoBrutalism -> 8.dp
        }
    val floatingCornerRadius: Dp
        get() = when (mode) {
            AppearanceMode.MaterialDesign3, AppearanceMode.Neumorphism -> 28.dp
            AppearanceMode.Glassmorphism -> 32.dp
            AppearanceMode.CyberpunkNeon -> 14.dp
            AppearanceMode.NeoBrutalism -> 10.dp
        }
    val menuCornerRadius: Dp
        get() = when (mode) {
            AppearanceMode.MaterialDesign3 -> 16.dp
            AppearanceMode.Glassmorphism, AppearanceMode.Neumorphism -> 18.dp
            AppearanceMode.CyberpunkNeon -> 8.dp
            AppearanceMode.NeoBrutalism -> 6.dp
        }
    val itemCornerRadius: Dp
        get() = when (mode) {
            AppearanceMode.MaterialDesign3 -> 12.dp
            AppearanceMode.Glassmorphism, AppearanceMode.Neumorphism -> 14.dp
            AppearanceMode.CyberpunkNeon -> 6.dp
            AppearanceMode.NeoBrutalism -> 4.dp
        }
    val selectedBorderWidth: Dp get() = maxOf(borderWidth, 1.dp)
    val extraSmallCornerRadius: Dp
        get() = when (mode) {
            AppearanceMode.MaterialDesign3 -> 8.dp
            AppearanceMode.Glassmorphism, AppearanceMode.Neumorphism -> 10.dp
            AppearanceMode.CyberpunkNeon -> 4.dp
            AppearanceMode.NeoBrutalism -> 2.dp
        }
    val isGlass: Boolean get() = mode == AppearanceMode.Glassmorphism
    // Window blur-behind exists only on API 31+; below that floating surfaces stay near-opaque.
    val frostedBlurSupported: Boolean
        get() = isGlass && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    fun floatingColor(base: Color): Color = when (mode) {
        AppearanceMode.MaterialDesign3 -> base
        AppearanceMode.Glassmorphism -> base.copy(
            alpha = if (frostedBlurSupported) dialogAlpha else maxOf(base.alpha, 0.97f),
        )
        else -> base.copy(alpha = 1f)
    }

    fun selectedContainer(base: Color): Color =
        lerp(base.copy(alpha = 1f), accent, 0.14f).copy(alpha = base.alpha)
}

val LocalAppearanceMode = compositionLocalOf { AppearanceMode.MaterialDesign3 }

val LocalBaseColorScheme = compositionLocalOf<ColorScheme> { lightColorScheme() }

val LocalAppearanceTokens = compositionLocalOf<AppearanceTokens> {
    appearanceTokens(AppearanceMode.MaterialDesign3, lightColorScheme(), dark = false)
}

fun appearanceShapes(mode: AppearanceMode): Shapes = when (mode) {
    AppearanceMode.MaterialDesign3 -> Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(20.dp),
        extraLarge = RoundedCornerShape(28.dp),
    )
    AppearanceMode.Glassmorphism -> Shapes(
        extraSmall = RoundedCornerShape(10.dp),
        small = RoundedCornerShape(14.dp),
        medium = RoundedCornerShape(18.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(32.dp),
    )
    AppearanceMode.Neumorphism -> Shapes(
        extraSmall = RoundedCornerShape(10.dp),
        small = RoundedCornerShape(14.dp),
        medium = RoundedCornerShape(18.dp),
        large = RoundedCornerShape(22.dp),
        extraLarge = RoundedCornerShape(28.dp),
    )
    AppearanceMode.CyberpunkNeon -> Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = RoundedCornerShape(6.dp),
        medium = RoundedCornerShape(8.dp),
        large = RoundedCornerShape(10.dp),
        extraLarge = RoundedCornerShape(14.dp),
    )
    AppearanceMode.NeoBrutalism -> Shapes(
        extraSmall = RoundedCornerShape(2.dp),
        small = RoundedCornerShape(4.dp),
        medium = RoundedCornerShape(6.dp),
        large = RoundedCornerShape(8.dp),
        extraLarge = RoundedCornerShape(10.dp),
    )
}

fun ColorScheme.withAppearanceMode(mode: AppearanceMode, dark: Boolean): ColorScheme =
    when (mode) {
        AppearanceMode.MaterialDesign3 -> this
        AppearanceMode.Glassmorphism -> {
            val frostedSurface = if (dark) lerp(surface, Color.Black, 0.20f) else surface
            copy(
                surface = frostedSurface.copy(alpha = 0.92f),
                surfaceVariant = surfaceVariant.copy(alpha = 0.90f),
                surfaceBright = surfaceBright.copy(alpha = 0.92f),
                surfaceDim = surfaceDim.copy(alpha = 0.92f),
                surfaceContainerLowest = surfaceContainerLowest.copy(alpha = 0.88f),
                surfaceContainerLow = surfaceContainerLow.copy(alpha = 0.90f),
                surfaceContainer = surfaceContainer.copy(alpha = 0.92f),
                surfaceContainerHigh = surfaceContainerHigh.copy(alpha = 0.94f),
                surfaceContainerHighest = surfaceContainerHighest.copy(alpha = 0.96f),
                inverseSurface = inverseSurface.copy(alpha = 0.94f),
                outlineVariant = if (dark) Color.White.copy(alpha = 0.22f) else outlineVariant,
            )
        }
        AppearanceMode.Neumorphism -> copy(
            background = surface,
            surfaceBright = surface,
            surfaceDim = surface,
            surfaceTint = surface,
            surfaceContainerLowest = surface,
            surfaceContainerLow = surface,
            surfaceContainer = surface,
            surfaceContainerHigh = lerp(surface, onSurface, 0.04f),
            surfaceContainerHighest = lerp(surface, onSurface, 0.07f),
            surfaceVariant = surface,
            outline = lerp(surface, onSurface, 0.10f),
            outlineVariant = lerp(surface, onSurface, 0.10f),
        )
        AppearanceMode.CyberpunkNeon -> {
            val neonPrimary = if (dark) primary else lerp(primary, Color.White, 0.50f)
            val neonSecondary = if (dark) secondary else lerp(secondary, Color.White, 0.50f)
            val neonTertiary = if (dark) tertiary else lerp(tertiary, Color.White, 0.50f)
            copy(
                primary = neonPrimary,
                onPrimary = CyberBackground,
                primaryContainer = lerp(neonPrimary, Color.Black, 0.78f),
                onPrimaryContainer = lerp(neonPrimary, Color.White, 0.70f),
                inversePrimary = neonPrimary,
                secondary = neonSecondary,
                onSecondary = CyberBackground,
                secondaryContainer = lerp(neonSecondary, Color.Black, 0.78f),
                onSecondaryContainer = lerp(neonSecondary, Color.White, 0.70f),
                tertiary = neonTertiary,
                onTertiary = CyberBackground,
                tertiaryContainer = lerp(neonTertiary, Color.Black, 0.78f),
                onTertiaryContainer = lerp(neonTertiary, Color.White, 0.70f),
                error = CyberError,
                onError = CyberOnError,
                errorContainer = CyberErrorContainer,
                onErrorContainer = CyberOnErrorContainer,
                background = CyberBackground,
                onBackground = CyberOnSurface,
                surface = CyberSurface,
                onSurface = CyberOnSurface,
                surfaceVariant = CyberSurfaceContainerHigh,
                onSurfaceVariant = CyberOnSurfaceVariant,
                surfaceTint = CyberSurface,
                surfaceBright = CyberSurfaceContainerHighest,
                surfaceDim = CyberBackground,
                surfaceContainerLowest = CyberBackground,
                surfaceContainerLow = CyberSurface,
                surfaceContainer = CyberSurfaceContainer,
                surfaceContainerHigh = CyberSurfaceContainerHigh,
                surfaceContainerHighest = CyberSurfaceContainerHighest,
                outline = neonPrimary,
                outlineVariant = neonPrimary.copy(alpha = 0.55f),
                scrim = Color.Black,
                inverseSurface = CyberOnSurface,
                inverseOnSurface = CyberBackground,
                primaryFixed = lerp(neonPrimary, Color.Black, 0.55f),
                primaryFixedDim = lerp(neonPrimary, Color.Black, 0.70f),
                onPrimaryFixed = CyberOnSurface,
                onPrimaryFixedVariant = lerp(neonPrimary, Color.White, 0.70f),
                secondaryFixed = lerp(neonSecondary, Color.Black, 0.55f),
                secondaryFixedDim = lerp(neonSecondary, Color.Black, 0.70f),
                onSecondaryFixed = CyberOnSurface,
                onSecondaryFixedVariant = lerp(neonSecondary, Color.White, 0.70f),
                tertiaryFixed = lerp(neonTertiary, Color.Black, 0.55f),
                tertiaryFixedDim = lerp(neonTertiary, Color.Black, 0.70f),
                onTertiaryFixed = CyberOnSurface,
                onTertiaryFixedVariant = lerp(neonTertiary, Color.White, 0.70f),
            )
        }
        AppearanceMode.NeoBrutalism -> {
            val neoBackground = if (dark) NeoBackgroundDark else NeoBackgroundLight
            val neoSurface = if (dark) NeoSurfaceDark else NeoSurfaceLight
            val neoContainerHigh =
                if (dark) NeoSurfaceContainerHighDark else NeoSurfaceContainerHighLight
            val neoOnSurface = if (dark) NeoOnSurfaceDark else NeoOnSurfaceLight
            copy(
                background = neoBackground,
                onBackground = neoOnSurface,
                surface = neoSurface,
                onSurface = neoOnSurface,
                surfaceVariant = neoContainerHigh,
                onSurfaceVariant = neoOnSurface,
                surfaceTint = neoSurface,
                surfaceBright = neoContainerHigh,
                surfaceDim = neoBackground,
                surfaceContainerLowest = neoSurface,
                surfaceContainerLow = neoSurface,
                surfaceContainer = neoSurface,
                surfaceContainerHigh = neoContainerHigh,
                surfaceContainerHighest = neoContainerHigh,
                outline = neoOnSurface,
                outlineVariant = neoOnSurface,
                scrim = Color.Black,
                inverseSurface = neoOnSurface,
                inverseOnSurface = neoSurface,
            )
        }
    }

fun appearanceTokens(
    mode: AppearanceMode,
    scheme: ColorScheme,
    dark: Boolean,
): AppearanceTokens {
    val effectiveDark = dark || mode == AppearanceMode.CyberpunkNeon
    return when (mode) {
        AppearanceMode.MaterialDesign3 -> AppearanceTokens(
            mode = mode,
            dark = dark,
            background = scheme.background,
            surface = scheme.surface,
            surfaceContainer = scheme.surfaceContainer,
            surfaceContainerHigh = scheme.surfaceContainerHigh,
            onSurface = scheme.onSurface,
            onSurfaceVariant = scheme.onSurfaceVariant,
            accent = scheme.primary,
            onAccent = scheme.onPrimary,
            accentContainer = scheme.primaryContainer,
            onAccentContainer = scheme.onPrimaryContainer,
            borderColor = scheme.outlineVariant,
            borderWidth = 0.dp,
            cornerRadius = 16.dp,
            pillCornerRadius = 999.dp,
            shadowStyle = AppearanceShadowStyle.Material,
            shadowColor = Color.Black,
            highlightColor = Color.Transparent,
            shadowElevation = 0.dp,
            surfaceAlpha = 1f,
            flatBackground = mode.flatBackground,
            shadowInset = 0.dp,
            dialogAlpha = 1f,
        )
        AppearanceMode.Glassmorphism -> AppearanceTokens(
            mode = mode,
            dark = dark,
            background = scheme.background,
            surface = scheme.surface,
            surfaceContainer = scheme.surfaceContainer,
            surfaceContainerHigh = scheme.surfaceContainerHigh,
            onSurface = scheme.onSurface,
            onSurfaceVariant = scheme.onSurfaceVariant,
            accent = scheme.primary,
            onAccent = scheme.onPrimary,
            accentContainer = scheme.primaryContainer,
            onAccentContainer = scheme.onPrimaryContainer,
            borderColor = if (dark) Color.White.copy(alpha = 0.22f) else scheme.outlineVariant,
            borderWidth = 1.dp,
            cornerRadius = 18.dp,
            pillCornerRadius = 999.dp,
            shadowStyle = AppearanceShadowStyle.Glass,
            shadowColor = Color.Black.copy(alpha = 0.28f),
            highlightColor = Color.White.copy(alpha = 0.20f),
            shadowElevation = 4.dp,
            surfaceAlpha = 0.90f,
            flatBackground = mode.flatBackground,
            shadowInset = 4.dp,
            dialogAlpha = 0.86f,
        )
        AppearanceMode.Neumorphism -> AppearanceTokens(
            mode = mode,
            dark = dark,
            background = scheme.surface,
            surface = scheme.surface,
            surfaceContainer = scheme.surface,
            surfaceContainerHigh = scheme.surfaceContainerHigh,
            onSurface = scheme.onSurface,
            onSurfaceVariant = scheme.onSurfaceVariant,
            accent = scheme.primary,
            onAccent = scheme.onPrimary,
            accentContainer = scheme.primaryContainer,
            onAccentContainer = scheme.onPrimaryContainer,
            borderColor = Color.Transparent,
            borderWidth = 0.dp,
            cornerRadius = 18.dp,
            pillCornerRadius = 999.dp,
            shadowStyle = AppearanceShadowStyle.Neumorphic,
            shadowColor = lerp(scheme.surface, Color.Black, if (dark) 0.60f else 0.22f),
            highlightColor = lerp(scheme.surface, Color.White, if (dark) 0.14f else 0.90f),
            shadowElevation = 6.dp,
            surfaceAlpha = 1f,
            flatBackground = mode.flatBackground,
            shadowInset = 6.dp,
            dialogAlpha = 1f,
        )
        AppearanceMode.CyberpunkNeon -> AppearanceTokens(
            mode = mode,
            dark = effectiveDark,
            background = scheme.background,
            surface = scheme.surface,
            surfaceContainer = scheme.surfaceContainer,
            surfaceContainerHigh = scheme.surfaceContainerHigh,
            onSurface = scheme.onSurface,
            onSurfaceVariant = scheme.onSurfaceVariant,
            accent = scheme.primary,
            onAccent = scheme.onPrimary,
            accentContainer = scheme.primaryContainer,
            onAccentContainer = scheme.onPrimaryContainer,
            borderColor = scheme.primary,
            borderWidth = 1.dp,
            cornerRadius = 8.dp,
            pillCornerRadius = 999.dp,
            shadowStyle = AppearanceShadowStyle.NeonGlow,
            shadowColor = scheme.primary,
            highlightColor = Color.Transparent,
            shadowElevation = 6.dp,
            surfaceAlpha = 1f,
            flatBackground = mode.flatBackground,
            shadowInset = 6.dp,
            dialogAlpha = 1f,
        )
        AppearanceMode.NeoBrutalism -> AppearanceTokens(
            mode = mode,
            dark = dark,
            background = scheme.background,
            surface = scheme.surface,
            surfaceContainer = scheme.surfaceContainer,
            surfaceContainerHigh = scheme.surfaceContainerHigh,
            onSurface = scheme.onSurface,
            onSurfaceVariant = scheme.onSurfaceVariant,
            accent = scheme.primary,
            onAccent = scheme.onPrimary,
            accentContainer = scheme.primaryContainer,
            onAccentContainer = scheme.onPrimaryContainer,
            borderColor = scheme.onSurface,
            borderWidth = 2.dp,
            cornerRadius = 6.dp,
            pillCornerRadius = 999.dp,
            shadowStyle = AppearanceShadowStyle.CenteredDropColor,
            shadowColor = scheme.primary,
            highlightColor = Color.Transparent,
            shadowElevation = 4.dp,
            surfaceAlpha = 1f,
            flatBackground = mode.flatBackground,
            shadowInset = 4.dp,
            dialogAlpha = 1f,
        )
    }
}

fun Modifier.appearanceSurface(
    tokens: AppearanceTokens,
    shape: Shape = RoundedCornerShape(tokens.cornerRadius),
    containerColor: Color = tokens.surfaceWithAlpha,
    elevated: Boolean = true,
): Modifier = drawBehind {
    val ring = if (elevated) tokens.shadowInset.toPx() else 0f
    val borderPx = tokens.borderWidth.toPx()
    clipRect(left = 0f, top = 0f, right = size.width, bottom = size.height) {
        if (ring > 0f) {
            drawShadowRing(tokens, shape, ring)
        }
        drawInsetOutline(shape, ring, containerColor)
        if (borderPx > 0f) {
            drawInsetOutline(
                shape = shape,
                inset = ring + borderPx / 2f,
                color = tokens.borderColor,
                style = Stroke(width = borderPx),
            )
        }
    }
}

fun Modifier.appearanceBorder(
    tokens: AppearanceTokens,
    shape: Shape = RoundedCornerShape(tokens.cornerRadius),
): Modifier = if (tokens.borderWidth > 0.dp) {
    border(width = tokens.borderWidth, color = tokens.borderColor, shape = shape)
} else {
    this
}

private fun DrawScope.outlineAt(shape: Shape, inset: Float): Outline {
    val outlineSize = Size(
        width = (size.width - inset * 2f).coerceAtLeast(0f),
        height = (size.height - inset * 2f).coerceAtLeast(0f),
    )
    return shape.createOutline(outlineSize, layoutDirection, this)
}

private fun DrawScope.drawInsetOutline(
    shape: Shape,
    inset: Float,
    color: Color,
    style: Stroke? = null,
) {
    translate(left = inset, top = inset) {
        if (style == null) {
            drawOutline(outlineAt(shape, inset), color)
        } else {
            drawOutline(outlineAt(shape, inset), color, style = style)
        }
    }
}

private fun DrawScope.drawShadowRing(tokens: AppearanceTokens, shape: Shape, ring: Float) {
    when (tokens.shadowStyle) {
        AppearanceShadowStyle.Material -> drawInsetOutline(shape, 0f, tokens.shadowColor)
        AppearanceShadowStyle.Glass -> {
            drawInsetOutline(shape, 0f, tokens.shadowColor)
            clipRect(left = 0f, top = 0f, right = size.width, bottom = size.height / 2f) {
                drawInsetOutline(
                    shape = shape,
                    inset = ring / 2f,
                    color = tokens.highlightColor,
                    style = Stroke(width = ring),
                )
            }
        }
        AppearanceShadowStyle.Neumorphic -> {
            val brush = Brush.linearGradient(
                colorStops = arrayOf(
                    0f to tokens.highlightColor,
                    0.5f to tokens.surface,
                    1f to tokens.shadowColor,
                ),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            )
            drawOutline(outlineAt(shape, 0f), brush)
        }
        AppearanceShadowStyle.NeonGlow -> {
            val steps = 4
            drawInsetOutline(shape, 0f, tokens.shadowColor.copy(alpha = 0.08f))
            for (step in 0 until steps) {
                val inset = ring * (step + 0.5f) / steps
                drawInsetOutline(
                    shape = shape,
                    inset = inset,
                    color = tokens.shadowColor.copy(alpha = 0.10f + 0.16f * step),
                    style = Stroke(width = ring / steps),
                )
            }
        }
        AppearanceShadowStyle.CenteredDropColor -> {
            drawInsetOutline(shape, 0f, tokens.shadowColor)
        }
    }
}

private val CyberBackground = Color(0xFF05060F)
private val CyberSurface = Color(0xFF0A0C1C)
private val CyberSurfaceContainer = Color(0xFF0E1126)
private val CyberSurfaceContainerHigh = Color(0xFF141833)
private val CyberSurfaceContainerHighest = Color(0xFF1B2042)
private val CyberOnSurface = Color(0xFFF2F4FF)
private val CyberOnSurfaceVariant = Color(0xFFB9C0E8)
private val CyberError = Color(0xFFFF6B81)
private val CyberOnError = Color(0xFF2B0008)
private val CyberErrorContainer = Color(0xFF5C1220)
private val CyberOnErrorContainer = Color(0xFFFFD9DE)
private val NeoBackgroundLight = Color(0xFFFFF4D6)
private val NeoSurfaceLight = Color(0xFFFFFFFF)
private val NeoSurfaceContainerHighLight = Color(0xFFFFE9A8)
private val NeoOnSurfaceLight = Color(0xFF111111)
private val NeoOnSurfaceDark = Color(0xFFF5F5F5)
private val NeoBackgroundDark = Color(0xFF141414)
private val NeoSurfaceDark = Color(0xFF1E1E1E)
private val NeoSurfaceContainerHighDark = Color(0xFF2C2C2C)

/**
 * Elevation ring drawn inside the element bounds. [topEdge]/[bottomEdge] drop the
 * horizontal ring at a group join or at the screen edge of a bottom sheet, so stacked
 * segments never double the ring. Callers place the border modifier outside this one
 * so the border is drawn after (above) the ring.
 */
fun Modifier.appearanceElevation(
    tokens: AppearanceTokens,
    shape: Shape = RoundedCornerShape(tokens.cornerRadius),
    topEdge: Boolean = true,
    bottomEdge: Boolean = true,
    topCornerRadius: Dp? = null,
    bottomCornerRadius: Dp? = null,
): Modifier {
    if (tokens.shadowInset <= 0.dp) return this
    return drawWithContent {
        drawContent()
        val ring = tokens.shadowInset.toPx()
        val outline = shape.createOutline(size, layoutDirection, this)
        val rounded = (outline as? Outline.Rounded)?.roundRect
        val radius = topCornerRadius?.toPx() ?: rounded?.topLeftCornerRadius?.x ?: 0f
        val bottomRadius =
            bottomCornerRadius?.toPx() ?: rounded?.bottomLeftCornerRadius?.x ?: radius
        fun ringStroke(color: Color, width: Float = ring, inset: Float = ring / 2f) {
            drawSegmentedStroke(
                color = color,
                width = width,
                inset = inset,
                topRadius = if (topEdge) radius else 0f,
                bottomRadius = if (bottomEdge) bottomRadius else 0f,
                drawTop = topEdge,
                drawBottom = bottomEdge,
            )
        }
        when (tokens.shadowStyle) {
            AppearanceShadowStyle.Material -> Unit
            AppearanceShadowStyle.Glass -> {
                ringStroke(tokens.shadowColor.copy(alpha = 0.35f))
                if (topEdge) {
                    drawLine(
                        tokens.highlightColor,
                        Offset(radius, ring / 2f),
                        Offset(size.width - radius, ring / 2f),
                        ring,
                    )
                }
            }

            AppearanceShadowStyle.Neumorphic -> {
                if (topEdge) {
                    drawLine(
                        tokens.highlightColor,
                        Offset(radius, ring / 2f),
                        Offset(size.width - radius, ring / 2f),
                        ring,
                    )
                }
                drawLine(
                    tokens.highlightColor,
                    Offset(ring / 2f, if (topEdge) radius else 0f),
                    Offset(ring / 2f, size.height - if (bottomEdge) bottomRadius else 0f),
                    ring,
                )
                if (bottomEdge) {
                    drawLine(
                        tokens.shadowColor,
                        Offset(bottomRadius, size.height - ring / 2f),
                        Offset(size.width - bottomRadius, size.height - ring / 2f),
                        ring,
                    )
                }
                drawLine(
                    tokens.shadowColor,
                    Offset(size.width - ring / 2f, if (topEdge) radius else 0f),
                    Offset(size.width - ring / 2f, size.height - if (bottomEdge) bottomRadius else 0f),
                    ring,
                )
            }

            AppearanceShadowStyle.NeonGlow -> {
                ringStroke(tokens.shadowColor.copy(alpha = 0.18f), width = ring)
                ringStroke(
                    tokens.shadowColor.copy(alpha = 0.35f),
                    width = ring / 2f,
                    inset = ring * 0.75f,
                )
            }

            AppearanceShadowStyle.CenteredDropColor -> ringStroke(tokens.shadowColor)
        }
    }
}

/** Full-perimeter stroke inside the bounds, with separate top/bottom corner radii. */
internal fun DrawScope.drawSegmentedStroke(
    color: Color,
    width: Float,
    inset: Float,
    topRadius: Float,
    bottomRadius: Float,
    drawTop: Boolean = true,
    drawBottom: Boolean = true,
) {
    val topR = topRadius.coerceAtMost(size.height / 2f)
    val bottomR = bottomRadius.coerceAtMost(size.height / 2f)
    if (drawTop) {
        drawLine(color, Offset(topR, inset), Offset(size.width - topR, inset), width)
        if (topR > width / 2f) {
            drawArc(
                color = color,
                startAngle = 180f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(topR * 2f - width, topR * 2f - width),
                style = Stroke(width),
            )
            drawArc(
                color = color,
                startAngle = 270f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(size.width - topR * 2f + inset, inset),
                size = Size(topR * 2f - width, topR * 2f - width),
                style = Stroke(width),
            )
        }
    }
    if (drawBottom) {
        drawLine(
            color,
            Offset(bottomR, size.height - inset),
            Offset(size.width - bottomR, size.height - inset),
            width,
        )
        if (bottomR > width / 2f) {
            drawArc(
                color = color,
                startAngle = 90f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(inset, size.height - bottomR * 2f + inset),
                size = Size(bottomR * 2f - width, bottomR * 2f - width),
                style = Stroke(width),
            )
            drawArc(
                color = color,
                startAngle = 0f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(
                    size.width - bottomR * 2f + inset,
                    size.height - bottomR * 2f + inset,
                ),
                size = Size(bottomR * 2f - width, bottomR * 2f - width),
                style = Stroke(width),
            )
        }
    }
    drawLine(
        color,
        Offset(inset, if (drawTop) topR else 0f),
        Offset(inset, size.height - if (drawBottom) bottomR else 0f),
        width,
    )
    drawLine(
        color,
        Offset(size.width - inset, if (drawTop) topR else 0f),
        Offset(size.width - inset, size.height - if (drawBottom) bottomR else 0f),
        width,
    )
}

fun Modifier.appearanceOutline(
    width: Dp,
    color: Color,
    cornerRadius: Dp,
    topCornerRadius: Dp = cornerRadius,
    bottomCornerRadius: Dp = cornerRadius,
): Modifier {
    if (width <= 0.dp) return this
    return drawWithContent {
        drawContent()
        val stroke = width.toPx()
        drawSegmentedStroke(
            color = color,
            width = stroke,
            inset = stroke / 2f,
            topRadius = topCornerRadius.toPx(),
            bottomRadius = bottomCornerRadius.toPx(),
        )
    }
}

fun Modifier.appearanceSelectorOutline(
    tokens: AppearanceTokens,
    selected: Boolean,
    cornerRadius: Dp = tokens.pillCornerRadius,
    outlineUnselected: Boolean = true,
    enabled: Boolean = true,
    topCornerRadius: Dp = cornerRadius,
    bottomCornerRadius: Dp = cornerRadius,
): Modifier {
    val alpha = if (enabled) 1f else 0.38f
    return when {
        selected -> appearanceOutline(
            tokens.selectedBorderWidth,
            tokens.accent.copy(alpha = alpha),
            cornerRadius,
            topCornerRadius,
            bottomCornerRadius,
        )

        outlineUnselected && tokens.borderWidth > 0.dp -> appearanceOutline(
            tokens.borderWidth,
            tokens.borderColor.copy(alpha = tokens.borderColor.alpha * alpha),
            cornerRadius,
            topCornerRadius,
            bottomCornerRadius,
        )

        else -> this
    }
}

private const val FROSTED_BLUR_RADIUS_PX = 64

/** Real backdrop blur for a dialog window on API 31+; a no-op below that. */
fun applyWindowBlurBehind(window: Window?, enabled: Boolean) {
    if (window == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    runCatching {
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            val params = window.attributes
            params.blurBehindRadius = FROSTED_BLUR_RADIUS_PX
            window.attributes = params
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            val params = window.attributes
            params.blurBehindRadius = 0
            window.attributes = params
        }
    }
}

/** Real backdrop blur for a popup window (sheet/menu) on API 31+; a no-op below that. */
fun applyPopupBlurBehind(view: View, enabled: Boolean) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    runCatching {
        val root = view.rootView
        val params = root.layoutParams as? WindowManager.LayoutParams ?: return
        val flags = if (enabled) {
            params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
        } else {
            params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
        }
        val radius = if (enabled) FROSTED_BLUR_RADIUS_PX else 0
        if (params.flags == flags && params.blurBehindRadius == radius) return
        params.flags = flags
        params.blurBehindRadius = radius
        (view.context.getSystemService(android.content.Context.WINDOW_SERVICE) as WindowManager)
            .updateViewLayout(root, params)
    }
}
