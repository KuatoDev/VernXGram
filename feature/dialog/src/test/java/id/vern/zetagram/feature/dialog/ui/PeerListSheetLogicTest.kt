package id.vern.zetagram.feature.dialog.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import id.vern.zetagram.core.models.MessageReaction
import id.vern.zetagram.core.models.MessageViewer
import id.vern.zetagram.core.models.PEER_LIST_FILTER_ALL
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.Poll
import id.vern.zetagram.core.models.PollAnswer
import id.vern.zetagram.core.models.filterPeerList
import id.vern.zetagram.core.models.peerListFilterChips
import id.vern.zetagram.core.models.pollAnswersLabel
import id.vern.zetagram.core.models.pollOptionHex

class PeerListSheetLogicTest {
    @Test
    fun longPressingAReactionOpensThatChipAndHidesOthers() {
        val thumbs = MessageReaction(emoticon = "👍", count = 2)
        val users = listOf(
            MessageViewer(PeerId(1), 10, title = "Ada", emoticon = "👍"),
            MessageViewer(PeerId(2), 11, title = "Bob", emoticon = "😂"),
            MessageViewer(PeerId(3), 12, title = "Cid", documentId = 9L),
        )
        val initial = peerListInitialFilter("reactions", thumbs)
        val chips = peerListFilterChips(users, kind = "reactions")
        assertEquals("e:👍", initial)
        assertTrue(chips.any { it.key == initial && it.count == 1 })
        assertEquals(listOf("Ada"), filterPeerList(users, initial).map { it.title })
    }

    @Test
    fun pollSheetStartsOnAllAndFiltersByAnswer() {
        val yes = byteArrayOf(0x01)
        val no = byteArrayOf(0x02)
        val poll = Poll(
            question = "ready?",
            answers = listOf(
                PollAnswer(text = "yes", option = yes),
                PollAnswer(text = "no", option = no),
            ),
            publicVoters = true,
        )
        val users = listOf(
            MessageViewer(PeerId(1), 10, title = "Ada", pollOptionHex = listOf(pollOptionHex(yes))),
            MessageViewer(PeerId(2), 11, title = "Bob", pollOptionHex = listOf(pollOptionHex(no))),
        )
        assertEquals(PEER_LIST_FILTER_ALL, peerListInitialFilter("poll"))
        val chips = peerListFilterChips(users, kind = "poll", poll = poll)
        assertEquals(listOf("all", "p:01", "p:02"), chips.map { it.key })
        assertEquals("yes", pollAnswersLabel(users[0], poll))
        assertEquals(listOf("Bob"), filterPeerList(users, chips[2].key).map { it.title })
    }
}
