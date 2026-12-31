package id.vern.zetagram.core.common.telegram

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import id.vern.zetagram.core.common.push.CHANNEL_ID_OFFSET

class TelegramLinksTest {
    @Test
    fun parsesUsernameHttpsAndAt() {
        val https = parseTelegramLink("https://t.me/durov") as TelegramLink.Username
        assertEquals("durov", https.username)
        val mention = parseTelegramLink("@durov") as TelegramLink.Username
        assertEquals("durov", mention.username)
        val telegramMe = parseTelegramLink("https://telegram.me/durov/12") as TelegramLink.Username
        assertEquals(12, telegramMe.messageId)
    }

    @Test
    fun parsesPrivateChannelAndInvite() {
        val channel = parseTelegramLink("https://t.me/c/123456/99") as TelegramLink.PrivateChannel
        assertEquals(123456L, channel.channelId)
        assertEquals(-(CHANNEL_ID_OFFSET + 123456L), channel.chatId)
        val invite = parseTelegramLink("https://t.me/+AbCdEf") as TelegramLink.Invite
        assertEquals("AbCdEf", invite.hash)
        val joinchat = parseTelegramLink("https://t.me/joinchat/AbCdEf") as TelegramLink.Invite
        assertEquals("AbCdEf", joinchat.hash)
    }

    @Test
    fun parsesSharedFolderInvite() {
        val addlist = parseTelegramLink("https://t.me/addlist/AbCdEf123") as TelegramLink.AddList
        assertEquals("AbCdEf123", addlist.slug)
        assertNull(parseTelegramLink("https://t.me/addlist"))
    }

    @Test
    fun parsesTgSchemeAndCustomMePrefix() {
        val tg = parseTelegramLink("tg://resolve?domain=durov&post=7") as TelegramLink.Username
        assertEquals("durov", tg.username)
        assertEquals(7, tg.messageId)
        val custom = parseTelegramLink("https://example.me/durov", extraPrefix = "https://example.me/")
            as TelegramLink.Username
        assertEquals("durov", custom.username)
    }

    @Test
    fun rejectsReservedAndForeignHosts() {
        assertNull(parseTelegramLink("https://t.me/addstickers/foo"))
        assertNull(parseTelegramLink("https://example.com/durov"))
        assertNull(parseTelegramLink("https://t.me/ab"))
    }

    @Test
    fun rejectsThemeLinks() {
        assertNull(parseTelegramLink("https://t.me/addtheme/MvawDdB44qKOL0s2"))
        assertNull(parseTelegramLink("tg://addtheme?slug=MvawDdB44qKOL0s2"))
    }

    @Test
    fun parsesBotAppAndStartApp() {
        val app = parseTelegramLink("https://t.me/mybot/myapp?startapp=payload")
            as TelegramLink.Username
        assertEquals("mybot", app.username)
        assertEquals("myapp", app.appShortName)
        assertEquals("payload", app.startApp)
        assertNull(app.messageId)
        val main = parseTelegramLink("https://t.me/mybot?startapp=payload")
            as TelegramLink.Username
        assertNull(main.appShortName)
        assertEquals("payload", main.startApp)
        val bareApp = parseTelegramLink("https://t.me/mybot/myapp?startapp")
            as TelegramLink.Username
        assertEquals("myapp", bareApp.appShortName)
        assertEquals("", bareApp.startApp)
        val tg = parseTelegramLink("tg://resolve?domain=mybot&appname=myapp&startapp=payload")
            as TelegramLink.Username
        assertEquals("myapp", tg.appShortName)
        assertEquals("payload", tg.startApp)
        val tgMain = parseTelegramLink("tg://resolve?domain=mybot&startapp=payload")
            as TelegramLink.Username
        assertNull(tgMain.appShortName)
        assertEquals("payload", tgMain.startApp)
        // A numeric second segment stays a message id, not an app name.
        val post = parseTelegramLink("https://t.me/mybot/12") as TelegramLink.Username
        assertEquals(12, post.messageId)
        assertNull(post.appShortName)
        assertNull(post.startApp)
    }

    @Test
    fun shareAndStartParam() {
        val share = parseTelegramLink("https://t.me/share/url?url=hello") as TelegramLink.Share
        assertEquals("hello", share.text)
        val bot = parseTelegramLink("https://t.me/mybot?start=payload") as TelegramLink.Username
        assertEquals("payload", bot.start)
    }
}
