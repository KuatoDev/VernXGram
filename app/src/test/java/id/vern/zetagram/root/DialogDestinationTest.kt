package id.vern.zetagram.root

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class DialogDestinationTest {
    @Test
    fun forumTopicOpensItsThreadNotTheTopicList() {
        val destination = dialogDestination(
            peerId = -100123L,
            jumpToMessageId = 0,
            threadTopMsgId = 42,
            isForum = true,
        )
        assertEquals(42, destination.threadTopMsgId)
        assertEquals(0, destination.replyToMessageId)
        assertEquals(0, destination.jumpToMessageId)
        assertEquals(true, destination.isForum)
        // Distinct from the topic-list configuration, so the stack pushes it
        // and Back returns to the list instead of reopening it.
        assertNotEquals(
            RootComponent.Config.Dialog(-100123L, isForum = true),
            destination,
        )
    }

    @Test
    fun generalTopicAndTopicListStayDistinct() {
        val general = dialogDestination(-100123L, jumpToMessageId = 0, threadTopMsgId = 1, isForum = true)
        val list = dialogDestination(-100123L, jumpToMessageId = 0, threadTopMsgId = 0, isForum = true)
        assertEquals(1, general.threadTopMsgId)
        assertEquals(0, list.threadTopMsgId)
        assertNotEquals(list, general)
    }
}
