package id.vern.zetagram.core.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Fades the top and bottom ends of a vertically scrolling list into
 * whatever is behind it, but only at an end that still hides content:
 * an end the list has already reached, and a list whose content fits
 * without scrolling, render fully opaque. [state] must be the state of
 * the list itself. Apply to the list, or before `verticalScroll` on a
 * scrollable column so the fade stays pinned to the viewport instead of
 * scrolling away with the content. Pass [reverseLayout] when the list
 * lays out in reverse, so the fade follows the visual ends. Pass
 * [topInset] when the list runs under a header (its top content padding
 * is the header height): the top fade then sits at the header's bottom
 * edge instead of at the covered top of the list, where it never shows.
 */
fun Modifier.verticalFadingEdges(
    state: ScrollableState,
    reverseLayout: Boolean = false,
    length: Dp = 24.dp,
    topInset: Dp = 0.dp,
): Modifier = fadingEdges(
    state = state,
    vertical = true,
    reverseLayout = reverseLayout,
    length = length,
    firstEdgeInset = topInset,
)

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
): Modifier = fadingEdges(
    state = state,
    vertical = false,
    reverseLayout = reverseLayout,
    length = length,
    firstEdgeInset = 0.dp,
)

/**
 * `verticalScroll` with [verticalFadingEdges] sharing one remembered
 * [ScrollState], for scrollable content whose state nothing else reads.
 * [topInset] is as in [verticalFadingEdges].
 */
@Composable
fun Modifier.verticalScrollWithFadingEdges(topInset: Dp = 0.dp): Modifier {
    val state = rememberScrollState()
    return verticalFadingEdges(state, topInset = topInset).verticalScroll(state)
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
    firstEdgeInset: Dp,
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
        // The first visual edge can sit below the list's own top when a
        // header covers it; the fade straddles that edge, transparent a
        // fade length above it and opaque a fade length below it, so it
        // is visible under the header instead of hidden behind it. With
        // no inset this is the plain edge fade.
        val insetFraction = if (extent > 0f) {
            (firstEdgeInset.toPx() / extent).coerceIn(0f, 0.5f)
        } else {
            0f
        }
        val firstFadeStart = (insetFraction - fraction).coerceAtLeast(0f)
        val firstFadeEnd = (insetFraction + fraction).coerceAtMost(1f - fraction)
            .coerceAtLeast(firstFadeStart)
        // One brush per visual end, built once per size. The mask is
        // opaque everywhere except inside the two fade strips, so the
        // DstIn blend only ever runs over those strips: blending a
        // full-screen gradient rect made every scroll frame pay a
        // full-screen fragment pass for a 24.dp edge effect. The alpha
        // profile inside each strip is the old full-rect gradient's,
        // unchanged.
        val firstBrush = if (fraction <= 0f) {
            null
        } else if (vertical) {
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0f to Color.Transparent,
                    (firstFadeStart / firstFadeEnd).coerceIn(0f, 1f) to Color.Transparent,
                    1f to Color.Black,
                ),
                startY = 0f,
                endY = firstFadeEnd * extent,
            )
        } else {
            Brush.horizontalGradient(
                colorStops = arrayOf(
                    0f to Color.Transparent,
                    (firstFadeStart / firstFadeEnd).coerceIn(0f, 1f) to Color.Transparent,
                    1f to Color.Black,
                ),
                startX = 0f,
                endX = firstFadeEnd * extent,
            )
        }
        val secondBrush = if (fraction <= 0f) {
            null
        } else if (vertical) {
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0f to Color.Black,
                    1f to Color.Transparent,
                ),
                startY = (1f - fraction) * extent,
                endY = extent,
            )
        } else {
            Brush.horizontalGradient(
                colorStops = arrayOf(
                    0f to Color.Black,
                    1f to Color.Transparent,
                ),
                startX = (1f - fraction) * extent,
                endX = extent,
            )
        }
        onDrawWithContent {
            drawContent()
            if (firstBrush != null && secondBrush != null) {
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
                // Snap each strip's inner edge to a whole pixel. A
                // fractional edge antialiases the rect, partially
                // masking the pixel row where the gradient is already
                // opaque and leaving a 1px seam. Snapping extends the
                // strip by under a pixel into the brush's clamped
                // opaque region, so the fade profile is unchanged.
                if (fadeFirst) {
                    val strip = ceil(firstFadeEnd * extent)
                    drawRect(
                        brush = firstBrush,
                        topLeft = Offset.Zero,
                        size = if (vertical) {
                            Size(size.width, strip)
                        } else {
                            Size(strip, size.height)
                        },
                        blendMode = BlendMode.DstIn,
                    )
                }
                if (fadeSecond) {
                    val start = floor(extent - fraction * extent)
                    val strip = extent - start
                    drawRect(
                        brush = secondBrush,
                        topLeft = if (vertical) {
                            Offset(0f, start)
                        } else {
                            Offset(start, 0f)
                        },
                        size = if (vertical) {
                            Size(size.width, strip)
                        } else {
                            Size(strip, size.height)
                        },
                        blendMode = BlendMode.DstIn,
                    )
                }
            }
        }
    }
