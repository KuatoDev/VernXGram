package id.vern.zetagram.feature.dialog.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.MessageId
import id.vern.zetagram.core.models.PeerId

class MessageForwardSelectionTest {
    @Test
    fun albumToggleSelectsEveryEligibleMemberInMessageOrder() {
        val album = listOf(message(31, groupedId = 8), message(29, groupedId = 8))

        assertEquals(listOf(29, 31), toggleForwardSelection(emptyList(), album))
        assertEquals(emptyList<Int>(), toggleForwardSelection(listOf(29, 31), album))
    }

    @Test
    fun pendingAndServiceRowsCannotEnterSelection() {
        assertEquals(
            emptyList<Int>(),
            toggleForwardSelection(
                emptyList(),
                listOf(message(7, pending = true), message(8, mediaKind = "service")),
            ),
        )
    }

    @Test
    fun albumDoesNotPartiallySelectPastLimit() {
        val selected = (1..99).toList()

        assertEquals(
            selected,
            toggleForwardSelection(selected, listOf(message(100, groupedId = 9), message(101, groupedId = 9))),
        )
    }

    @Test
    fun forwardingExcludesRestrictedOrIncompleteAlbumsAndSortsIds() {
        val messages = listOf(
            message(12),
            message(10, groupedId = 4),
            message(9, groupedId = 4, noforwards = true),
            message(7),
        )

        assertEquals(
            listOf(7, 12),
            selectedForwardableMessages(messages, listOf(7, 9, 10, 12)) { !it.noforwards }
                .map { it.id.id },
        )
    }

    @Test
    fun protectedChatAndNoforwardsRowsCanEnterSelection() {
        assertEquals(
            listOf(7),
            toggleForwardSelection(emptyList(), listOf(message(7, noforwards = true)))
        )
    }

    @Test
    fun pruningRemovesDeletedSelectionIds() {
        assertEquals(
            listOf(4),
            pruneForwardSelection(listOf(4, 8), listOf(message(4))),
        )
    }

    @Test
    fun rowTapOutsideSelectionNeverOpensMessageMenu() {
        val effect = historyMessageGesture(
            selectedIds = emptyList(),
            textSelectionId = null,
            row = listOf(message(7)),
            gesture = HistoryMessageGesture.Tap,
        )

        assertFalse(effect.showMenu)
        assertEquals(emptyList<Int>(), effect.selectedIds)
    }

    @Test
    fun rowTapInSelectionTogglesWithoutOpeningMessageMenu() {
        val effect = historyMessageGesture(
            selectedIds = listOf(9),
            textSelectionId = null,
            row = listOf(message(7)),
            gesture = HistoryMessageGesture.Tap,
        )

        assertFalse(effect.showMenu)
        assertEquals(listOf(7, 9), effect.selectedIds)
    }

    private fun message(
        id: Int,
        groupedId: Long? = null,
        pending: Boolean = false,
        mediaKind: String? = null,
        noforwards: Boolean = false,
    ) = Message(
        id = MessageId(PeerId(1), id),
        senderId = PeerId(1),
        text = null,
        date = 0,
        outgoing = false,
        groupedId = groupedId,
        pending = pending,
        mediaKind = mediaKind,
        noforwards = noforwards,
    )
}
