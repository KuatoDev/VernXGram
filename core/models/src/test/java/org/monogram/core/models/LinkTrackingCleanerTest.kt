package org.monogram.core.models

import org.junit.Assert.assertEquals
import org.junit.Test

class LinkTrackingCleanerTest {
    @Test
    fun removesUtmAndClickIdsKeepsFunctionalParams() {
        assertEquals(
            "https://example.com/article?id=42&page=2",
            LinkTrackingCleaner.cleanUrl(
                "https://example.com/article?utm_source=news&id=42&fbclid=abc&page=2&gclid=xyz&utm_medium=email",
            ),
        )
    }

    @Test
    fun dropsQuestionMarkWhenOnlyTrackingParams() {
        assertEquals(
            "https://example.com/article",
            LinkTrackingCleaner.cleanUrl("https://example.com/article?utm_campaign=launch&msclkid=1"),
        )
    }

    @Test
    fun keepsFragmentAndFunctionalParamsUntouched() {
        val url = "https://www.youtube.com/watch?v=abc123&t=42s&list=PL1#chapter-2"
        assertEquals(url, LinkTrackingCleaner.cleanUrl(url))
        assertEquals(
            "https://www.youtube.com/watch?v=abc123&t=42s#chapter-2",
            LinkTrackingCleaner.cleanUrl(
                "https://www.youtube.com/watch?v=abc123&si=share1&t=42s&utm_source=share#chapter-2",
            ),
        )
    }

    @Test
    fun ambiguousNamesOnlyRemovedOnTheirOwnHost() {
        assertEquals(
            "https://example.com/post?s=20&t=abc&tag=kotlin",
            LinkTrackingCleaner.cleanUrl("https://example.com/post?s=20&t=abc&tag=kotlin"),
        )
        assertEquals(
            "https://x.com/user/status/123",
            LinkTrackingCleaner.cleanUrl("https://x.com/user/status/123?s=20&t=abc"),
        )
        assertEquals(
            "https://www.amazon.com/dp/B0123",
            LinkTrackingCleaner.cleanUrl(
                "https://www.amazon.com/dp/B0123?tag=affiliate-20&pd_rd_w=xyz&ref_=nav",
            ),
        )
    }

    @Test
    fun urlWithoutTrackingIsByteIdentical() {
        val url = "https://example.com/search?q=a%20b&lang=en&filter=tag%3Akotlin"
        assertEquals(url, LinkTrackingCleaner.cleanUrl(url))
        assertEquals(
            "https://example.com/path",
            LinkTrackingCleaner.cleanUrl("https://example.com/path"),
        )
    }

    @Test
    fun cleansLinksInsideTextAndKeepsTrailingPunctuation() {
        val styled = StyledText(
            "Look: https://example.com/a?utm_source=x&id=1, and (https://example.com/b?fbclid=y) done.",
        )
        assertEquals(
            "Look: https://example.com/a?id=1, and (https://example.com/b) done.",
            LinkTrackingCleaner.clean(styled).text,
        )
    }

    @Test
    fun entitiesShiftAndShrinkWithCleanedLink() {
        val text = "bold https://example.com/a?utm_source=x end"
        val styled = StyledText(
            text,
            listOf(
                TextEntity("bold", 5, 34),
                TextEntity("italic", 40, 3),
            ),
        )
        val cleaned = LinkTrackingCleaner.clean(styled)
        assertEquals("bold https://example.com/a end", cleaned.text)
        assertEquals(
            listOf(TextEntity("bold", 5, 21), TextEntity("italic", 27, 3)),
            cleaned.entities,
        )
    }

    @Test
    fun textUrlHrefIsCleanedWithoutTouchingLabel() {
        val styled = StyledText(
            "read this",
            listOf(TextEntity("text_url", 0, 9, "https://example.com/a?utm_medium=email&id=7")),
        )
        val cleaned = LinkTrackingCleaner.clean(styled)
        assertEquals("read this", cleaned.text)
        assertEquals("https://example.com/a?id=7", cleaned.entities.single().url)
    }

    @Test
    fun codeSpansAreNotRewritten() {
        val text = "run https://example.com/a?utm_source=x now"
        val styled = StyledText(text, listOf(TextEntity("code", 4, 34)))
        assertEquals(styled, LinkTrackingCleaner.clean(styled))
    }
}
