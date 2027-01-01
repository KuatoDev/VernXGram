package id.vern.zetagram.network.bridge.updates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import id.vern.zetagram.network.bridge.MtprotoUpdate
import uniffi.monogram_mtproto.UpdateEventDto

class OutgoingMessageIdMappingTest {
    // The native fork still reports the confirmation through the Ignored
    // marker kind; the mapping lifts it to the typed domain update so the
    // dialog and the durable sink bind the pending row by random id.
    @Test
    fun legacyConfirmationMapsToTheTypedUpdate() {
        val expected = listOf(MtprotoUpdate.OutgoingMessageId(Long.MIN_VALUE, 44))
        assertEquals(
            expected,
            UpdateEventDto.Ignored("UpdateMessageId:${Long.MIN_VALUE}:44").toMtprotoUpdates(),
        )
    }

    @Test
    fun invalidConfirmationsDoNotBindPendingSends() {
        assertTrue(UpdateEventDto.Ignored("UpdateMessageId:0:44").toMtprotoUpdates().isEmpty())
        assertTrue(UpdateEventDto.Ignored("UpdateMessageId:99:0").toMtprotoUpdates().isEmpty())
    }
}
