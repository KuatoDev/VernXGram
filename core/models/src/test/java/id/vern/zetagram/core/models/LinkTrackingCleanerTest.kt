package id.vern.zetagram.core.models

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

    @Test
    fun plainDraftLiteralIsCleanedOnlyWhenEnabled() {
        // The plain-draft preview path: no formatting, no entities, and the
        // preview becomes the wire text on send.
        val literal = StyledText("read https://example.com/a?utm_source=chat&id=3 please")
        assertEquals(
            "read https://example.com/a?id=3 please",
            LinkTrackingCleaner.cleanIfEnabled(literal, enabled = true).text,
        )
        assertEquals(literal, LinkTrackingCleaner.cleanIfEnabled(literal, enabled = false))
    }

    @Test
    fun plainTextIsCleanedOnlyWhenEnabled() {
        // Share-sheet notes, captions, and notification quick replies are
        // plain strings with no entities.
        val text = "see https://example.com/a?utm_source=share&id=5"
        assertEquals(
            "see https://example.com/a?id=5",
            LinkTrackingCleaner.cleanTextIfEnabled(text, enabled = true),
        )
        assertEquals(text, LinkTrackingCleaner.cleanTextIfEnabled(text, enabled = false))
    }

    @Test
    fun checklistAndPollSpecsAreCleanedOnlyWhenEnabled() {
        val checklist = ChecklistSendSpec(
            title = "see https://e.co/?utm_source=x",
            items = listOf("see https://example.com/a?utm_source=x&id=5 end"),
        )
        assertEquals(
            ChecklistSendSpec(
                title = "see https://e.co/",
                items = listOf("see https://example.com/a?id=5 end"),
            ),
            LinkTrackingCleaner.cleanChecklistIfEnabled(checklist, enabled = true),
        )
        assertEquals(
            checklist,
            LinkTrackingCleaner.cleanChecklistIfEnabled(checklist, enabled = false),
        )
        val poll = PollSendSpec(
            question = "see https://example.com/a?utm_source=x&id=5 end",
            answers = listOf("yes https://example.com/b?utm_medium=y&id=6", "no"),
            quiz = true,
            correctAnswer = 0,
            solution = "why https://example.com/c?utm_campaign=z&id=7",
        )
        assertEquals(
            PollSendSpec(
                question = "see https://example.com/a?id=5 end",
                answers = listOf("yes https://example.com/b?id=6", "no"),
                quiz = true,
                correctAnswer = 0,
                solution = "why https://example.com/c?id=7",
            ),
            LinkTrackingCleaner.cleanPollIfEnabled(poll, enabled = true),
        )
        assertEquals(poll, LinkTrackingCleaner.cleanPollIfEnabled(poll, enabled = false))
    }

    @Test
    fun amazonRulesNeedWholeDomainLabels() {
        assertEquals(
            "https://notamazon.com/dp/B0123?tag=keep&pd_rd_w=keep",
            LinkTrackingCleaner.cleanUrl("https://notamazon.com/dp/B0123?tag=keep&pd_rd_w=keep"),
        )
        assertEquals(
            "https://amazon.evil.com/dp/B0123?tag=keep&ref_=keep",
            LinkTrackingCleaner.cleanUrl("https://amazon.evil.com/dp/B0123?tag=keep&ref_=keep"),
        )
        assertEquals(
            "https://www.amazon.co.uk/dp/B0123",
            LinkTrackingCleaner.cleanUrl("https://www.amazon.co.uk/dp/B0123?tag=affiliate-21"),
        )
        assertEquals(
            "https://music.amazon.com/albums/B0123",
            LinkTrackingCleaner.cleanUrl("https://music.amazon.com/albums/B0123?tag=affiliate-20"),
        )
    }

    @Test
    fun entityInsideLinkDoesNotWidenAndRemovedOnlyEntityIsDropped() {
        val text = "x https://example.com/a?id=1&utm_source=news end"
        val styled = StyledText(
            text,
            listOf(
                TextEntity("bold", 24, 4),
                TextEntity("italic", 29, 15),
                TextEntity("underline", 23, 21),
            ),
        )
        val cleaned = LinkTrackingCleaner.clean(styled)
        assertEquals("x https://example.com/a?id=1 end", cleaned.text)
        assertEquals(
            listOf(
                TextEntity("bold", 24, 4),
                TextEntity("underline", 23, 5),
            ),
            cleaned.entities,
        )
    }

    @Test
    fun schemelessWwwLinksAreCleaned() {
        val styled = StyledText(
            "see www.example.com/a?utm_source=x&id=1, or www.amazon.com/dp/B0123?tag=affiliate-20 done",
        )
        assertEquals(
            "see www.example.com/a?id=1, or www.amazon.com/dp/B0123 done",
            LinkTrackingCleaner.clean(styled).text,
        )
        assertEquals(
            "awww.example.com/a?utm_source=x",
            LinkTrackingCleaner.clean(StyledText("awww.example.com/a?utm_source=x")).text,
        )
    }
}
