package id.vern.zetagram.core.common.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatHomeShortcutTest {
    @Test
    fun shortcutIdIsStablePerAccountAndChat() {
        assertEquals("home-chat:7:-100123", ChatHomeShortcut.shortcutId(7L, -100123L))
        assertEquals(
            ChatHomeShortcut.shortcutId(7L, 42L),
            ChatHomeShortcut.shortcutId(7L, 42L),
        )
        assertNotEquals(
            ChatHomeShortcut.shortcutId(7L, 42L),
            ChatHomeShortcut.shortcutId(8L, 42L),
        )
    }

    @Test
    fun shortcutIdDoesNotCollideWithNotificationConversationShortcuts() {
        // NotificationPresenter uses "account:<id>:chat:<chat>" and removes those
        // long-lived shortcuts when notifications clear; a pinned home shortcut
        // must survive that, so its id has to stay in its own namespace.
        assertNotEquals("account:7:chat:42", ChatHomeShortcut.shortcutId(7L, 42L))
        assertNotEquals("chat:42", ChatHomeShortcut.shortcutId(7L, 42L))
    }

    @Test
    fun accountCleanupMatchesOnlyThatAccountsShortcuts() {
        assertTrue(ChatHomeShortcut.belongsToAccount("home-chat:7:42", 7L))
        assertTrue(ChatHomeShortcut.belongsToAccount("home-chat:7:-100123", 7L))
        assertFalse(ChatHomeShortcut.belongsToAccount("home-chat:70:42", 7L))
        assertFalse(ChatHomeShortcut.belongsToAccount("home-chat:8:42", 7L))
        assertFalse(ChatHomeShortcut.belongsToAccount("account:7:chat:42", 7L))
        assertTrue(ChatHomeShortcut.belongsToAccount("home-chat:8:42", null))
        assertFalse(ChatHomeShortcut.belongsToAccount("chat:42", null))
    }

    @Test
    fun openChatActionMatchesTheNotificationDeepLink() {
        // MainActivity routes this action through the account switch and the
        // signed-out guard; home-screen entries must not bypass either.
        assertEquals("id.vern.zetagram.push.OPEN_CHAT", ChatHomeShortcut.ACTION_OPEN_CHAT)
        assertEquals("chat_id", ChatHomeShortcut.EXTRA_CHAT_ID)
        assertEquals("account_user_id", ChatHomeShortcut.EXTRA_ACCOUNT_USER_ID)
    }
}
