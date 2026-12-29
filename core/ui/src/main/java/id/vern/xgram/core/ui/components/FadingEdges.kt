package id.vern.xgram.core.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * Fades the top and bottom ends of a vertically scrolling list into
 * whatever is behind it, but only at an end that still hides content:
 * an end the list has already reached, and a list whose content fits
 * without scrolling, render fully opaque. [state] must be the state of
 * the list itself. Apply to the list, or before `verticalScroll` on a
 * scrollable column so the fade stays pinned to the viewport instead of
 * scrolling away with the content. Pass [reverseLayout] when the list
 * lays out in reverse, so the fade follows the visual ends.
 */
fun Modifier.verticalFadingEdges(
    state: ScrollableState,
    reverseLayout: Boolean = false,
    length: Dp = 24.dp,
): Modifier = fadingEdges(state = state, vertical = true, reverseLayout = reverseLayout, length = length)

/**
 * Fades the start and end of a horizontally scrolling list into whatever
 * is behind it, but only at an end that still hides content: an end the
 * list has already reached, and a list whose content fits without
 * scrolling, render fully opaque. [state] must be the state of the list
 * itself. Apply to the list, or before `horizontalScroll` on a
 * scrollable row so the fade stays pinned to the viewport instead of
 * scrolling away with the content. Pass [reverseLayout] when the list
 * lays out in reverse, so the fade follows the visual ends.
 */
fun Modifier.horizontalFadingEdges(
    state: ScrollableState,
    reverseLayout: Boolean = false,
    length: Dp = 24.dp,
): Modifier = fadingEdges(state = state, vertical = false, reverseLayout = reverseLayout, length = length)

/**
 * `verticalScroll` with [verticalFadingEdges] sharing one remembered
 * [ScrollState], for scrollable content whose state nothing else reads.
 */
@Composable
fun Modifier.verticalScrollWithFadingEdges(): Modifier {
    val state = rememberScrollState()
    return verticalFadingEdges(state).verticalScroll(state)
}

/**
 * `horizontalScroll` with [horizontalFadingEdges] sharing one remembered
 * [ScrollState], for scrollable content whose state nothing else reads.
 */
@Composable
fun Modifier.horizontalScrollWithFadingEdges(): Modifier {
    val state = rememberScrollState()
    return horizontalFadingEdges(state).horizontalScroll(state)
}

// An alpha mask, not a gradient painted in a container color: the surface
// behind a list may be a wallpaper, sheet, card, or dialog, and only a mask
// fades into all of them correctly. The scroll state is read only in the
// layer and draw phases, never in composition, so scrolling invalidates
// drawing alone and does not recompose the list. Drawing only: layout,
// padding, and touch handling are untouched.
private fun Modifier.fadingEdges(
    state: ScrollableState,
    vertical: Boolean,
    reverseLayout: Boolean,
    length: Dp,
): Modifier =
    graphicsLayer {
        // The offscreen layer the mask needs is paid only while an end
        // actually fades; a list at rest at both ends composites normally.
        compositingStrategy = if (state.canScrollBackward || state.canScrollForward) {
            CompositingStrategy.Offscreen
        } else {
            CompositingStrategy.Auto
        }
    }.drawWithCache {
        val extent = if (vertical) size.height else size.width
        val fraction = if (extent > 0f) {
            (length.toPx() / extent).coerceIn(0f, 0.5f)
        } else {
            0f
        }
        // One brush per combination of faded visual ends, built once per
        // size; the draw phase picks between them as the ends are reached.
        val brushes = if (fraction <= 0f) {
            null
        } else {
            Array(4) { combination ->
                val fadeFirst = combination and 1 != 0
                val fadeSecond = combination and 2 != 0
                val stops = arrayOf(
                    0f to if (fadeFirst) Color.Transparent else Color.Black,
                    fraction to Color.Black,
                    1f - fraction to Color.Black,
                    1f to if (fadeSecond) Color.Transparent else Color.Black,
                )
                if (vertical) {
                    Brush.verticalGradient(*stops)
                } else {
                    Brush.horizontalGradient(*stops)
                }
            }
        }
        onDrawWithContent {
            drawContent()
            if (brushes != null) {
                // Backward is toward the start of the content, forward
                // toward its end; reverse layout and RTL move which
                // visual edge each of those is.
                val startIsFirstVisualEdge = if (vertical) {
                    !reverseLayout
                } else {
                    (layoutDirection == LayoutDirection.Ltr) != reverseLayout
                }
                val fadeFirst = if (startIsFirstVisualEdge) {
                    state.canScrollBackward
                } else {
                    state.canScrollForward
                }
                val fadeSecond = if (startIsFirstVisualEdge) {
                    state.canScrollForward
                } else {
                    state.canScrollBackward
                }
                if (fadeFirst || fadeSecond) {
                    val combination = (if (fadeFirst) 1 else 0) or (if (fadeSecond) 2 else 0)
                    drawRect(brush = brushes[combination], blendMode = BlendMode.DstIn)
                }
            }
        }
    }
