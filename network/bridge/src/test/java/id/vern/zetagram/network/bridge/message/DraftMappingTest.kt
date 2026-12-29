package id.vern.zetagram.network.bridge.message

import org.junit.Assert.assertEquals
import org.junit.Test
import id.vern.zetagram.core.models.CloudDraft
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.network.bridge.MtprotoUpdate
import id.vern.zetagram.network.bridge.updates.toMtprotoUpdates
import uniffi.monogram_mtproto.UpdateEventDto

class DraftMappingTest {
    @Test
    fun draftAndDurableEventPreserveAllFields() {
        val draft = CloudDraft(
            chatId = PeerId(-1000000000007), threadId = 99, text = "fixture",
            entitiesJson = """[{"kind":"bold","offset":0,"length":7}]""",
            replyToMessageId = 123, date = 456, noWebpage = true,
            hasUnsupportedContent = true,
        )
        val native = draft.toNative()
        assertEquals(draft, native.toModel())
        assertEquals(
            listOf(MtprotoUpdate.DraftChanged(draft)),
            UpdateEventDto.DraftChanged(native).toMtprotoUpdates()
        )
    }
}
