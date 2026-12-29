package id.vern.zetagram.core.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StoriesVisibilitySettingsTest {
    @Test
    fun storiesRowIsHiddenByDefaultForEveryAccount() {
        assertFalse(parseShowStories(emptyMap(), 100L))
        assertFalse(parseShowStories(mapOf("unrelated" to true), 100L))
    }

    @Test
    fun storedChoiceResolvesOnlyForItsAccount() {
        val entries = mapOf<String, Any>(
            showStoriesKey(100L) to true,
            showStoriesKey(200L) to false,
        )
        assertTrue(parseShowStories(entries, 100L))
        assertFalse(parseShowStories(entries, 200L))
        assertFalse(parseShowStories(entries, 300L))
    }
}
