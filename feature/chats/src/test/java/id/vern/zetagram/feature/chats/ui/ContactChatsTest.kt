package id.vern.zetagram.feature.chats.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.SearchPeer

class ContactChatsTest {
    private fun chat(
        id: Long,
        title: String,
        isContact: Boolean = true,
        isGroup: Boolean = false,
        isChannel: Boolean = false,
        isBot: Boolean = false,
    ) = Chat(
        id = PeerId(id),
        title = title,
        isContact = isContact,
        isGroup = isGroup,
        isChannel = isChannel,
        isBot = isBot,
    )

    private fun contact(
        id: Long,
        title: String,
        username: String? = null,
        isBot: Boolean = false,
        isGroup: Boolean = false,
        isChannel: Boolean = false,
    ) = SearchPeer(
        id = PeerId(id),
        title = title,
        username = username,
        kind = "user",
        isBot = isBot,
        isGroup = isGroup,
        isChannel = isChannel,
    )

    @Test
    fun `only private contacts are listed, sorted by title`() {
        val chats = listOf(
            chat(1, "Zeta"),
            chat(2, "alpha"),
            chat(3, "Group", isGroup = true),
            chat(4, "Channel", isChannel = true),
            chat(5, "Bot", isBot = true),
            chat(6, "Stranger", isContact = false),
            chat(7, "Me"),
        )

        val result = contactChats(chats, contacts = emptyList(), selfPeerId = PeerId(7), query = "")

        assertEquals(listOf(2L, 1L), result.map { it.id.value })
    }

    @Test
    fun `contacts without a dialog appear, bots groups channels and self do not`() {
        val contacts = listOf(
            contact(10, "Zeta"),
            contact(11, "alpha"),
            contact(12, "Bot", isBot = true),
            contact(13, "Group", isGroup = true),
            contact(14, "Channel", isChannel = true),
            contact(15, "Me"),
        )

        val result = contactChats(
            chats = emptyList(),
            contacts = contacts,
            selfPeerId = PeerId(15),
            query = "",
        )

        assertEquals(listOf(11L, 10L), result.map { it.id.value })
        assertEquals(listOf("alpha", "Zeta"), result.map { it.title })
    }

    @Test
    fun `known dialog row wins for a contact and known-only contacts stay`() {
        val known = chat(1, "Budi").copy(photoCacheKey = "avatar-key")
        val result = contactChats(
            chats = listOf(known, chat(2, "Sari")),
            contacts = listOf(contact(1, "Budi"), contact(3, "Andi")),
            selfPeerId = null,
            query = "",
        )

        assertEquals(listOf(3L, 1L, 2L), result.map { it.id.value })
        assertSame(known, result.first { it.id == PeerId(1) })
    }

    @Test
    fun `query filters contacts by title or username ignoring case`() {
        val contacts = listOf(
            contact(1, "Budi", username = "budi_dev"),
            contact(2, "Sari", username = "sari99"),
        )

        val byTitle = contactChats(emptyList(), contacts, selfPeerId = null, query = " bud ")
        val byUsername = contactChats(emptyList(), contacts, selfPeerId = null, query = "SARI99")

        assertEquals(listOf(1L), byTitle.map { it.id.value })
        assertEquals(listOf(2L), byUsername.map { it.id.value })
    }
}
