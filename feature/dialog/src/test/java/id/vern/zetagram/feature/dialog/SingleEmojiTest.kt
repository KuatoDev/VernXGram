package id.vern.zetagram.feature.dialog

import id.vern.zetagram.feature.dialog.ui.isSingleEmoji
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SingleEmojiTest {
    @Test
    fun singleEmojiClusters() {
        assertTrue(isSingleEmoji("😀"))
        assertTrue(isSingleEmoji("❤️"))
        assertTrue(isSingleEmoji("👍🏽"))
        assertTrue(isSingleEmoji("🇮🇩"))
        assertTrue(isSingleEmoji("1️⃣"))
        assertTrue(isSingleEmoji(" ⭐ "))
    }

    @Test
    fun notSingleEmoji() {
        assertFalse(isSingleEmoji(""))
        assertFalse(isSingleEmoji("a"))
        assertFalse(isSingleEmoji("1"))
        assertFalse(isSingleEmoji("😀😀"))
        assertFalse(isSingleEmoji("😀 ok"))
        assertFalse(isSingleEmoji("ok 😀"))
    }
}
