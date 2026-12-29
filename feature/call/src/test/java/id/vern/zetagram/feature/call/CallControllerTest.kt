package id.vern.zetagram.feature.call

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import id.vern.zetagram.core.models.PhoneCall
import id.vern.zetagram.core.models.PhoneCallState

class CallControllerTest {

    @Test
    fun `fresh requested call rings stale difference call does not`() {
        val now = 1_800_000_000L
        assertFalse(CallController.isStale(call(date = (now - 5).toInt()), now))
        assertFalse(
            CallController.isStale(
                call(date = (now - CallController.STALE_CALL_SECONDS).toInt()),
                now,
            ),
        )
        assertTrue(
            CallController.isStale(
                call(date = (now - CallController.STALE_CALL_SECONDS - 1).toInt()),
                now,
            ),
        )
        assertTrue(CallController.isStale(call(date = 0), now))
    }

    private fun call(date: Int): PhoneCall = PhoneCall(
        state = PhoneCallState.REQUESTED,
        id = 42L,
        accessHash = 7L,
        video = false,
        conferenceSupported = false,
        date = date,
        adminId = 100L,
        participantId = 200L,
        gAHash = ByteArray(32),
        gB = ByteArray(0),
        gAOrB = ByteArray(0),
        keyFingerprint = 0L,
        protocol = null,
        connections = emptyList(),
        p2pAllowed = true,
        startDate = 0,
        receiveDate = null,
        discardReason = "",
        duration = null,
        needRating = false,
        needDebug = false,
        customParametersJson = null,
    )
}
