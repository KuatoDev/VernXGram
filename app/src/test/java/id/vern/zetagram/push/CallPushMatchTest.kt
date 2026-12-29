package id.vern.zetagram.push

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import id.vern.zetagram.core.common.push.PushAction
import id.vern.zetagram.core.common.push.PushChannelKind
import id.vern.zetagram.core.common.push.PushPayload
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.feature.call.CallState

class CallPushMatchTest {
    private fun payload(callId: Long?, peerId: Long = 7L) = PushPayload(
        locKey = "PHONE_CALL_REQUEST",
        locArgs = emptyList(),
        title = "",
        body = "",
        chatId = peerId,
        messageId = null,
        maxId = null,
        deletedIds = emptyList(),
        mention = false,
        silent = false,
        sound = null,
        attachB64 = null,
        userId = null,
        action = PushAction.Show,
        channelKind = PushChannelKind.Calls,
        senderId = peerId,
        callId = callId,
    )

    @Test
    fun onlyMatchingIncomingCallIsProof() {
        val incoming = CallState.Incoming(9001L, PeerId(7), false, 1)
        assertTrue(callPushMatchesLive(incoming, payload(9001L)))
        assertFalse(callPushMatchesLive(incoming, payload(9002L)))
        // No callId on the push: peer match is the proof.
        assertTrue(callPushMatchesLive(incoming, payload(null)))
        assertFalse(callPushMatchesLive(incoming, payload(null, peerId = 8L)))
    }

    @Test
    fun otherLiveCallIsNotProof() {
        // Busy: an active call with someone else must not suppress the
        // new caller's plain notification.
        val active = CallState.Active(111L, PeerId(9), false, false, 0L)
        assertFalse(callPushMatchesLive(active, payload(9001L)))
        // Our own outgoing call to the same peer is not their incoming call.
        val outgoing = CallState.Outgoing(PeerId(7), false, 222L)
        assertFalse(callPushMatchesLive(outgoing, payload(null)))
        val connectingOut = CallState.Connecting(9001L, PeerId(7), false, true)
        assertFalse(callPushMatchesLive(connectingOut, payload(9001L)))
    }

    @Test
    fun endedVerdictSeparatesDeclineFromMissed() {
        assertEquals(
            true,
            callPushEndedVerdict(CallState.Ended("declined", 9001L), payload(9001L)),
        )
        assertEquals(
            false,
            callPushEndedVerdict(CallState.Ended("missed", 9001L), payload(9001L)),
        )
        assertEquals(
            false,
            callPushEndedVerdict(CallState.Failed("boom", 9001L), payload(9001L)),
        )
        assertEquals(
            null,
            callPushEndedVerdict(CallState.Ended("missed", 9002L), payload(9001L)),
        )
        assertEquals(
            null,
            callPushEndedVerdict(CallState.Ended("missed", 9001L), payload(null)),
        )
    }
}
