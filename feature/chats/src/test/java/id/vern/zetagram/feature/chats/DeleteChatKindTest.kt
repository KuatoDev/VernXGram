package id.vern.zetagram.feature.chats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.channelPeerId

class DeleteChatKindTest {
    private val self = PeerId(42)

    @Test
    fun privateChatDeletesDialogWithRevokeOffer() {
        val kind = deleteChatKind(Chat(id = PeerId(5), title = "User"), self)
        assertEquals(DeleteChatKind.User, kind)
        assertTrue(kind.revokeOffer)
        assertFalse(kind.leaveOnly)
    }

    @Test
    fun botAndBasicGroupDeleteWithoutRevokeOffer() {
        val bot = deleteChatKind(Chat(id = PeerId(5), title = "Bot", isBot = true), self)
        assertEquals(DeleteChatKind.Bot, bot)
        assertFalse(bot.revokeOffer)

        val group = deleteChatKind(Chat(id = PeerId(-5), title = "Group", isGroup = true), self)
        assertEquals(DeleteChatKind.BasicGroup, group)
        assertFalse(group.revokeOffer)
        assertFalse(group.leaveOnly)
    }

    @Test
    fun supergroupAndChannelAreLeft() {
        val supergroup =
            deleteChatKind(
                Chat(id = PeerId(channelPeerId(5)), title = "Super", isGroup = true),
                self,
            )
        assertEquals(DeleteChatKind.Supergroup, supergroup)
        assertTrue(supergroup.leaveOnly)

        val channel =
            deleteChatKind(
                Chat(id = PeerId(channelPeerId(6)), title = "Chan", isChannel = true),
                self,
            )
        assertEquals(DeleteChatKind.Channel, channel)
        assertTrue(channel.leaveOnly)
    }

    @Test
    fun savedMessagesDeletesItsHistory() {
        val kind = deleteChatKind(Chat(id = self, title = "Saved"), self)
        assertEquals(DeleteChatKind.Saved, kind)
        assertFalse(kind.revokeOffer)
        assertFalse(kind.leaveOnly)
    }
}
