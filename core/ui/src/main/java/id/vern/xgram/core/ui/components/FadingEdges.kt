package id.vern.xgram.core.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Fades both ends of a vertically scrolling list into whatever is behind it.
 * Apply to the list itself, or before `verticalScroll` on a scrollable
 * column so the fade stays pinned to the viewport instead of scrolling away
 * with the content.
 */
fun Modifier.verticalFadingEdges(length: Dp = 24.dp): Modifier =
    fadingEdges(length = length, vertical = true)

/**
 * Fades both ends of a horizontally scrolling list into whatever is behind
 * it. Apply to the list itself, or before `horizontalScroll` on a scrollable
 * row so the fade stays pinned to the viewport instead of scrolling away
 * with the content.
 */
fun Modifier.horizontalFadingEdges(length: Dp = 24.dp): Modifier =
    fadingEdges(length = length, vertical = false)

// An alpha mask, not a gradient painted in a container color: the surface
// behind a list may be a wallpaper, sheet, card, or dialog, and only a mask
// fades into all of them correctly. Both ends fade by the same amount, so
// RTL and reverseLayout need no special case. Drawing only: layout, padding,
// and touch handling are untouched.
private fun Modifier.fadingEdges(length: Dp, vertical: Boolean): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            val extent = if (vertical) size.height else size.width
            val fraction = if (extent > 0f) {
                (length.toPx() / extent).coerceIn(0f, 0.5f)
            } else {
                0f
            }
            val brush = when {
                fraction <= 0f -> null
                vertical -> Brush.verticalGradient(
                    0f to Color.Transparent,
                    fraction to Color.Black,
                    1f - fraction to Color.Black,
                    1f to Color.Transparent,
                )
                else -> Brush.horizontalGradient(
                    0f to Color.Transparent,
                    fraction to Color.Black,
                    1f - fraction to Color.Black,
                    1f to Color.Transparent,
                )
            }
            onDrawWithContent {
                drawContent()
                if (brush != null) {
                    drawRect(brush = brush, blendMode = BlendMode.DstIn)
                }
            }
        }
