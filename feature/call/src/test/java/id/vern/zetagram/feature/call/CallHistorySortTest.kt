package id.vern.zetagram.feature.call

import org.junit.Assert.assertEquals
import org.junit.Test
import id.vern.zetagram.core.models.CallHistoryEntry
import id.vern.zetagram.core.models.PeerId

class CallHistorySortTest {
    private fun entry(
        peerId: Long,
        messageId: Int,
        date: Int,
    ) = CallHistoryEntry(
        messageId = messageId,
        peerId = PeerId(peerId),
        peerTitle = "Peer $peerId",
        date = date,
        outgoing = false,
        video = false,
        callId = messageId.toLong(),
        discardReason = "missed",
        durationSeconds = null,
    )

    @Test
    fun `newest call first regardless of server page order`() {
        // Dates mirror the reported Calls screen: an Aug 2026 call arrived
        // below Mar 2026 rows and must sort back above them.
        val jul2026 = entry(peerId = 1, messageId = 10, date = 1_785_258_000)
        val apr2026 = entry(peerId = 2, messageId = 11, date = 1_775_062_800)
        val mar2026 = entry(peerId = 1, messageId = 12, date = 1_774_544_400)
        val aug2026 = entry(peerId = 3, messageId = 13, date = 1_786_294_800)
        val aug2023 = entry(peerId = 3, messageId = 14, date = 1_691_600_400)

        val sorted = sortCallHistoryEntries(
            listOf(jul2026, apr2026, mar2026, aug2026, aug2023),
        )

        assertEquals(
            listOf(aug2026, jul2026, apr2026, mar2026, aug2023),
            sorted,
        )
    }

    @Test
    fun `same second calls order by message id then peer id`() {
        val first = entry(peerId = 1, messageId = 5, date = 100)
        val second = entry(peerId = 2, messageId = 5, date = 100)
        val third = entry(peerId = 1, messageId = 6, date = 100)

        val sorted = sortCallHistoryEntries(listOf(first, second, third))

        assertEquals(listOf(third, second, first), sorted)
    }
}
