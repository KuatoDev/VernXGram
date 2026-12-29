package id.vern.zetagram.feature.dialog.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class WallpaperDisplayNameTest {
    @Test
    fun slugBecomesHumanWords() {
        assertEquals("Night Sky", wallpaperDisplayName("night-sky", "Chat wallpaper"))
        assertEquals("Animals", wallpaperDisplayName("animals2", "Chat wallpaper"))
    }

    @Test
    fun blankOrNumericSlugUsesFallback() {
        assertEquals("Chat wallpaper", wallpaperDisplayName("", "Chat wallpaper"))
        assertEquals("Chat wallpaper", wallpaperDisplayName("12345", "Chat wallpaper"))
    }
}
