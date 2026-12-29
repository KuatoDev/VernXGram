package id.vern.zetagram.core.models

import org.junit.Assert.assertEquals
import org.junit.Test

class ChatListExtrasTest {
    @Test
    fun reportReasonWireNamesMatchNativeMapping() {
        assertEquals(
            listOf(
                "spam",
                "violence",
                "pornography",
                "child_abuse",
                "copyright",
                "fake",
                "illegal_drugs",
                "personal_details",
                "geo_irrelevant",
                "other",
            ),
            ReportReasonKind.entries.map { it.wire },
        )
    }
}
