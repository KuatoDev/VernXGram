package id.vern.xgram.network.bridge.message

import org.junit.Assert.assertEquals
import org.junit.Test
import id.vern.xgram.core.models.CloudDraft
import id.vern.xgram.core.models.PeerId
import id.vern.xgram.network.bridge.MtprotoUpdate
import id.vern.xgram.network.bridge.updates.toMtprotoUpdates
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
