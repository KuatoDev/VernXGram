package id.vern.zetagram.core.ui.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaTtlCountdownTest {
    @Test
    fun countdownStartsOnlyOnRevealAndNeverResets() {
        var now = 1_000_000L
        val countdown = MediaTtlCountdown { now }
        // Merely being visible does not start anything.
        assertNull(countdown.remainingSeconds("1:2"))
        assertFalse(countdown.isExpired("1:2"))

        countdown.start("1:2", 10)
        assertEquals(10, countdown.remainingSeconds("1:2"))

        now += 4_000
        // Returning to the item or revealing again keeps the deadline.
        countdown.start("1:2", 10)
        assertEquals(6, countdown.remainingSeconds("1:2"))
        assertFalse(countdown.isExpired("1:2"))

        now += 6_000
        assertEquals(0, countdown.remainingSeconds("1:2"))
        assertTrue(countdown.isExpired("1:2"))
    }

    @Test
    fun viewOnceAndMissingTtlNeverStart() {
        val countdown = MediaTtlCountdown { 0L }
        countdown.start("1:3", Int.MAX_VALUE)
        countdown.start("1:4", null)
        assertNull(countdown.remainingSeconds("1:3"))
        assertNull(countdown.remainingSeconds("1:4"))
    }
}
