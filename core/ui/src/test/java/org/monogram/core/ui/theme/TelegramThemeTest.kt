package org.monogram.core.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramThemeTest {
    // Decimal ARGB values in the shape Telegram Android writes to .attheme.
    private val darkFixture = """
        windowBackgroundWhite=-15195861
        windowBackgroundWhiteBlackText=-1
        windowBackgroundWhiteGrayText2=-7631989
        windowBackgroundGray=-15654349
        actionBarDefault=-13980690
        actionBarDefaultTitle=-1
        chats_unreadCounter=-13980690
        chat_inBubble=-14471620
        chat_outBubble=-13980690
        chat_messageTextIn=-1
        chat_messageTextOut=-1
        windowBackgroundWhiteRedText=-42662
        divider=-14277062
        WPS=-15195861
    """.trimIndent()

    @Test fun parsesDecimalThemeAndMapsTokens() {
        val theme = parseTelegramTheme("Midnight.attheme", darkFixture)!!
        assertEquals("Midnight", theme.name)
        assertTrue(theme.dark)
        val scheme = darkColorScheme().withTelegramTheme(theme)
        assertEquals(Color(0xFF18212B), scheme.surface)
        assertEquals(Color.White, scheme.onSurface)
        assertEquals(Color(0xFF2AABEE), scheme.primary)
        assertEquals(Color.White, scheme.onPrimary)
        assertEquals(Color(0xFF232E3C), scheme.secondaryContainer)
        assertEquals(Color(0xFF2AABEE), scheme.primaryContainer)
        assertEquals(Color(0xFFFF595A), scheme.error)
    }

    @Test fun parsesHexThemeAndDetectsLight() {
        val theme = parseTelegramTheme(
            "Day",
            """
            windowBackgroundWhite=#FFFFFF
            windowBackgroundWhiteBlackText=#FF000000
            actionBarDefault=#527DA3
            """.trimIndent(),
        )!!
        assertFalse(theme.dark)
        val scheme = lightColorScheme().withTelegramTheme(theme)
        assertEquals(Color.White, scheme.surface)
        assertEquals(Color.Black, scheme.onSurface)
        assertEquals(Color(0xFF527DA3), scheme.primary)
        assertEquals(Color.White, scheme.onPrimary)
    }

    @Test fun rejectsTextWithoutBackground() {
        assertNull(parseTelegramTheme("x", "hello world"))
        assertNull(parseTelegramTheme("x", "actionBarDefault=-1"))
        assertNull(parseTelegramTheme("x", "windowBackgroundWhite=notacolor"))
    }

    @Test fun encodeDecodeRoundTrips() {
        val theme = parseTelegramTheme("Midnight", darkFixture)!!
        assertEquals(theme, ImportedTheme.decode(theme.encode()))
        assertNull(ImportedTheme.decode(null))
        assertNull(ImportedTheme.decode("name only"))
    }
}
