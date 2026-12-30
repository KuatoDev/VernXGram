package id.vern.zetagram.feature.dialog.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The history list is `reverseLayout = true`: an item offset is measured
 * from the visual bottom (the start in scroll direction) and grows as the
 * row moves up. These tests feed offsets in that coordinate system, the
 * way `LazyListLayoutInfo` reports them, not visual Y values.
 */
class DateOverlayBandTest {
    // Layout height 2000px, bottom content padding 24px: in reverse layout
    // the bottom padding is the before-content padding, so the viewport end
    // offset is 2000 - 24.
    private val viewportEndOffsetPx = 1_976
    private val rowSizePx = 300
    private val bandTopPx = 100
    private val separatorHeightPx = 48

    /** Offset the layout reports for a row whose visual top edge is [visualTopPx]. */
    private fun offsetForVisualTop(visualTopPx: Int): Int =
        viewportEndOffsetPx - rowSizePx - visualTopPx

    private fun overlaps(itemOffsetPx: Int, bandTopPx: Int = this.bandTopPx): Boolean =
        dateSeparatorOverlapsOverlayBand(
            itemOffsetPx = itemOffsetPx,
            itemSizePx = rowSizePx,
            viewportEndOffsetPx = viewportEndOffsetPx,
            bandTopPx = bandTopPx,
            separatorHeightPx = separatorHeightPx,
        )

    @Test
    fun separatorInTopBandOverlaps() {
        // Separator visual top exactly at the band top: the reported offset
        // is large, near the viewport end, not near the band top.
        assertTrue(overlaps(1_576))
        assertTrue(overlaps(offsetForVisualTop(bandTopPx + separatorHeightPx - 1)))
        assertTrue(overlaps(offsetForVisualTop(bandTopPx - separatorHeightPx + 1)))
        assertTrue(overlaps(offsetForVisualTop(bandTopPx + 20)))
    }

    @Test
    fun separatorOutsideTopBandDoesNotOverlap() {
        // Just below the band, still approaching it.
        assertFalse(overlaps(offsetForVisualTop(bandTopPx + separatorHeightPx)))
        assertFalse(overlaps(offsetForVisualTop(600)))
        // Just above the band, already past it, and off the top edge.
        assertFalse(overlaps(offsetForVisualTop(bandTopPx - separatorHeightPx)))
        assertFalse(overlaps(offsetForVisualTop(-200)))
    }

    @Test
    fun separatorNearVisualBottomDoesNotOverlap() {
        // Small offsets are rows near the visual bottom in reverse layout;
        // they must not hide the floating chip. Offset 80 puts the row top
        // at visual Y 1596, far below the band.
        assertFalse(overlaps(80))
        assertFalse(overlaps(0))
    }

    @Test
    fun pinnedBandLowerDownStillMatches() {
        val pinnedBandTopPx = 260
        assertTrue(overlaps(offsetForVisualTop(pinnedBandTopPx), pinnedBandTopPx))
        assertFalse(overlaps(offsetForVisualTop(bandTopPx), pinnedBandTopPx))
    }
}
