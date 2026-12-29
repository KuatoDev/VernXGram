package id.vern.zetagram.feature.chats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import id.vern.zetagram.core.common.telegram.TelegramError
import id.vern.zetagram.core.models.ARCHIVE_FOLDER_ID
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.MessageId
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.SearchPeer

class ChatsGlobalSearchMappingTest {
    @Test
    fun archiveUsesWireFolderOne() {
        assertEquals(MAIN_FOLDER_WIRE_ID, searchFolderId(null))
        assertEquals(ARCHIVE_FOLDER_WIRE_ID, searchFolderId(ARCHIVE_FOLDER_ID))
        assertEquals(MAIN_FOLDER_WIRE_ID, searchFolderId(7))
    }

    @Test
    fun emptySearchQueryIsRecognized() {
        assertTrue(isEmptySearchQuery(TelegramError.parse("SEARCH_QUERY_EMPTY")))
        assertFalse(isEmptySearchQuery(TelegramError.parse("offline")))
    }

    @Test
    fun hasMoreRequiresFullPageAndOffsets() {
        assertTrue(globalSearchHasMore(GLOBAL_SEARCH_LIMIT, 1, -1, 9))
        assertFalse(globalSearchHasMore(3, 1, -1, 9))
        assertFalse(globalSearchHasMore(GLOBAL_SEARCH_LIMIT, 0, 0, 0))
    }

    @Test
    fun loadedChatNotMatchingTitleStaysInPeople() {
        val loaded = Chat(PeerId(2), "Ada Lovelace")
        val ids = localSearchMatchIds(listOf(loaded), "bob")
        val people = excludeKnownPeers(
            listOf(SearchPeer(PeerId(2), "Bob", username = "bob", kind = "user")),
            ids,
        )
        assertTrue(ids.isEmpty())
        assertEquals("Bob", people.single().title)
    }

    @Test
    fun peerMapsUsernameIntoPreview() {
        val chat = SearchPeer(PeerId(2), "Bob", username = "bob", kind = "user").toChat()
        assertEquals("@bob", chat.lastMessagePreview)
        assertEquals("Bob", chat.title)
    }

    @Test
    fun messageTitlePrefersListedChat() {
        val message = Message(
            id = MessageId(PeerId(-9), 4),
            senderId = null,
            text = "hi",
            date = 1,
            outgoing = false,
            senderName = "Sender",
        )
        assertEquals(
            "News",
            titleForSearchMessage(
                message,
                chats = listOf(Chat(PeerId(-9), "News")),
                people = emptyList(),
                foundChats = emptyList(),
                untitledLabel = "Chat",
            ),
        )
        assertEquals(
            "Chat",
            titleForSearchMessage(
                message.copy(senderName = " "),
                chats = emptyList(),
                people = emptyList(),
                foundChats = emptyList(),
                untitledLabel = "Chat",
            ),
        )
    }

    @Test
    fun searchMessageJumpUsesNotificationPath() {
        val message = Message(
            id = MessageId(PeerId(-42), 88),
            senderId = null,
            text = "hit",
            date = 1,
            outgoing = false,
        )
        assertEquals(Triple(PeerId(-42), 88, 0), searchMessageJump(message, isForum = false))
    }

    @Test
    fun searchMessageJumpCarriesForumTopic() {
        val topicMessage = Message(
            id = MessageId(PeerId(-42), 88),
            senderId = null,
            text = "hit",
            date = 1,
            outgoing = false,
            replyToMsgId = 42,
            replyToTopId = 42,
            forumTopic = true,
        )
        // The topic flag alone proves the forum, listed or not.
        assertEquals(Triple(PeerId(-42), 88, 42), searchMessageJump(topicMessage, isForum = false))
        assertEquals(Triple(PeerId(-42), 88, 42), searchMessageJump(topicMessage, isForum = true))

        val generalMessage = topicMessage.copy(replyToMsgId = null, replyToTopId = null, forumTopic = false)
        assertEquals(Triple(PeerId(-42), 88, 1), searchMessageJump(generalMessage, isForum = true))
        // A discussion-thread top id outside a forum is not a topic.
        val discussionMessage = topicMessage.copy(forumTopic = false)
        assertEquals(Triple(PeerId(-42), 88, 0), searchMessageJump(discussionMessage, isForum = false))
    }
}
