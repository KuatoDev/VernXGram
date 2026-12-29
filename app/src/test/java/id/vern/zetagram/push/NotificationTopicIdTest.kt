package id.vern.zetagram.push

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.PeerId

class NotificationTopicIdTest {
    @Test
    fun emptyTopicOnKnownForumOpensGeneral() {
        assertEquals(1, NotificationPresenter.notificationTopicId(null, isForum = true))
        assertEquals(1, NotificationPresenter.notificationTopicId(0, isForum = true))
    }

    @Test
    fun emptyTopicOutsideForumStaysThreadless() {
        assertEquals(0, NotificationPresenter.notificationTopicId(null, isForum = false))
        assertEquals(0, NotificationPresenter.notificationTopicId(0, isForum = false))
    }

    @Test
    fun coldCacheForumIsRememberedSoGeneralTopicResolves() {
        // Cold FCM process: knownChats is empty, only the offline cache
        // knows this chat is a forum. Present and quiet enrichment read
        // knownChat(chatId)?.isForum, so the cache hit must be remembered.
        val cachedForum = Chat(PeerId(-100L), "Forum", isGroup = true, isForum = true)
        var remembered: Chat? = null

        val chat =
            resolveNotificationChat(
                knownChat = null,
                cachedChat = { cachedForum },
                remember = { remembered = it },
            )

        assertSame(cachedForum, chat)
        assertSame(cachedForum, remembered)
        assertEquals(
            1,
            NotificationPresenter.notificationTopicId(null, remembered?.isForum == true),
        )
    }

    @Test
    fun coldCacheNonForumStaysThreadless() {
        val cachedChat = Chat(PeerId(-100L), "Group", isGroup = true)
        var remembered: Chat? = null

        resolveNotificationChat(
            knownChat = null,
            cachedChat = { cachedChat },
            remember = { remembered = it },
        )

        assertSame(cachedChat, remembered)
        assertEquals(
            0,
            NotificationPresenter.notificationTopicId(null, remembered?.isForum == true),
        )
    }

    @Test
    fun knownChatSkipsCacheAndRemember() {
        val known = Chat(PeerId(-100L), "Forum", isGroup = true, isForum = true)
        var remembered: Chat? = null

        val chat =
            resolveNotificationChat(
                knownChat = known,
                cachedChat = { error("cache must not be read") },
                remember = { remembered = it },
            )

        assertSame(known, chat)
        assertNull(remembered)
    }

    @Test
    fun coldCacheMissRemembersNothing() {
        var remembered: Chat? = null

        val chat =
            resolveNotificationChat(
                knownChat = null,
                cachedChat = { null },
                remember = { remembered = it },
            )

        assertNull(chat)
        assertNull(remembered)
    }

    @Test
    fun explicitTopicIsPreserved() {
        assertEquals(42, NotificationPresenter.notificationTopicId(42, isForum = true))
        assertEquals(42, NotificationPresenter.notificationTopicId(42, isForum = false))
    }
}
