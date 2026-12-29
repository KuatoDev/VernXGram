package id.vern.zetagram.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import id.vern.zetagram.core.ui.GeneratedWallpaperStyle

/**
 * Chat background generated from the active color scheme, in the official
 * Telegram style: a multi-color gradient (or soft glow / tinted pattern)
 * under the doodle pattern. The scheme is the Monet dynamic scheme when
 * dynamic color is on, otherwise the chosen accent preset, so the
 * background follows the user's colors and light/dark theme.
 */
@Composable
fun GeneratedChatWallpaper(
    style: GeneratedWallpaperStyle,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val colors = remember(scheme, style) { generatedWallpaperColors(scheme, style) }
    val ink = remember(scheme, style) { generatedWallpaperInk(scheme, style) }
    val tile = remember(ink, density.density) { wallpaperPatternTile(ink, density) }
    Canvas(modifier = modifier.fillMaxSize()) {
        when (style) {
            GeneratedWallpaperStyle.Gradient -> {
                drawRect(
                    Brush.linearGradient(
                        colors = colors,
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    ),
                )
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(colors[2].copy(alpha = 0.55f), Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.08f),
                        radius = size.maxDimension * 0.7f,
                    ),
                )
            }

            GeneratedWallpaperStyle.Glow -> {
                drawRect(scheme.surface)
                val orbs = listOf(
                    Triple(Offset(size.width * 0.12f, size.height * 0.10f), 0.75f, 0.42f),
                    Triple(Offset(size.width * 0.92f, size.height * 0.38f), 0.65f, 0.36f),
                    Triple(Offset(size.width * 0.25f, size.height * 0.92f), 0.70f, 0.38f),
                )
                orbs.forEachIndexed { index, (center, radiusFraction, alpha) ->
                    val radius = size.maxDimension * radiusFraction
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(colors[index].copy(alpha = alpha), Color.Transparent),
                            center = center,
                            radius = radius,
                        ),
                        radius = radius,
                        center = center,
                    )
                }
            }

            GeneratedWallpaperStyle.Pattern -> {
                drawRect(Brush.verticalGradient(colors = colors))
            }
        }
        drawWallpaperPattern(tile)
    }
}

/** Colors for [style] derived only from [scheme] roles, so Monet/accent changes recolor it. */
internal fun generatedWallpaperColors(
    scheme: ColorScheme,
    style: GeneratedWallpaperStyle,
): List<Color> = when (style) {
    GeneratedWallpaperStyle.Gradient -> listOf(
        lerp(scheme.primaryContainer, scheme.primary, 0.38f),
        lerp(scheme.tertiaryContainer, scheme.tertiary, 0.38f),
        lerp(scheme.secondaryContainer, scheme.secondary, 0.38f),
        lerp(scheme.primaryContainer, scheme.surface, 0.25f),
    )

    GeneratedWallpaperStyle.Glow -> listOf(
        scheme.primary,
        scheme.secondary,
        scheme.tertiary,
    )

    GeneratedWallpaperStyle.Pattern -> listOf(
        lerp(scheme.surface, scheme.primaryContainer, 0.65f),
        lerp(scheme.surface, scheme.secondaryContainer, 0.45f),
    )
}

internal fun generatedWallpaperInk(
    scheme: ColorScheme,
    style: GeneratedWallpaperStyle,
): Color = when (style) {
    GeneratedWallpaperStyle.Pattern ->
        lerp(scheme.onSurface, scheme.primary, 0.5f).copy(alpha = 0.14f)

    GeneratedWallpaperStyle.Gradient,
    GeneratedWallpaperStyle.Glow,
        -> scheme.onSurface.copy(alpha = 0.09f)
}
