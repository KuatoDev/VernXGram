package id.vern.zetagram.feature.dialog.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.MessageId
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.feature.dialog.DialogStore
import id.vern.zetagram.feature.dialog.store.DialogReducer
import id.vern.zetagram.feature.dialog.store.Msg

class ClearHistoryOfferTest {
    @Test
    fun privateChatOffersDeleteForMeAndEveryone() {
        val offer = clearHistoryOffer(DialogStore.State(chatId = PeerId(5)))
        assertTrue(offer.forMe)
        assertTrue(offer.forEveryone)
    }

    @Test
    fun groupBotAndSavedMessagesClearOnlyForMe() {
        val group = clearHistoryOffer(DialogStore.State(chatId = PeerId(-5), isGroup = true))
        val bot = clearHistoryOffer(DialogStore.State(chatId = PeerId(5), isBot = true))
        val self = clearHistoryOffer(DialogStore.State(chatId = PeerId(5), isSelf = true))
        listOf(group, bot, self).forEach { offer ->
            assertTrue(offer.forMe)
            assertFalse(offer.forEveryone)
        }
    }

    @Test
    fun channelAdminCanDeleteForEveryoneSubscriberCannot() {
        val admin = clearHistoryOffer(
            DialogStore.State(chatId = PeerId(-1005), isChannel = true, canDeleteOthers = true),
        )
        val subscriber = clearHistoryOffer(
            DialogStore.State(chatId = PeerId(-1005), isChannel = true),
        )
        assertTrue(admin.forEveryone)
        assertTrue(subscriber.forMe)
        assertFalse(subscriber.forEveryone)
    }

    @Test
    fun topicThreadGetsNoClearOffer() {
        val offer = clearHistoryOffer(
            DialogStore.State(chatId = PeerId(-1005), isChannel = true, isForum = true, threadTopId = 7),
        )
        assertFalse(offer.visible)
    }

    @Test
    fun historyClearedDropsConfirmedUpToBoundaryAndKeepsPending() {
        val chatId = PeerId(5)
        fun message(id: Int) = Message(MessageId(chatId, id), null, "m$id", 1L, outgoing = true)
        val state = DialogStore.State(
            chatId = chatId,
            messages = listOf(message(30), message(20), message(-1)),
            pinnedMessages = listOf(message(20)),
            unreadCount = 3,
            hasOlder = true,
        )
        val cleared = with(DialogReducer) { state.reduce(Msg.HistoryCleared(20)) }
        assertEquals(listOf(30, -1), cleared.messages.map { it.id.id })
        assertTrue(cleared.pinnedMessages.isEmpty())
        assertEquals(0, cleared.unreadCount)
        assertFalse(cleared.hasOlder)
    }
}
