package id.vern.zetagram.feature.chats

import org.junit.Assert.assertEquals
import org.junit.Test
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.MessageId
import id.vern.zetagram.core.models.PeerId

class ChatPreviewTest {
    private fun message(
        id: Int,
        date: Long,
        text: String? = null,
        mediaKind: String? = null,
        fileName: String? = null,
    ) = Message(
        id = MessageId(PeerId(1), id),
        senderId = PeerId(2),
        text = text,
        date = date,
        outgoing = false,
        mediaKind = mediaKind,
        fileName = fileName,
    )

    @Test
    fun previewReadsOldestToNewestWithoutDuplicates() {
        val newest = message(id = 3, date = 30, text = "c")
        val ordered = previewMessages(
            listOf(
                newest,
                message(id = 1, date = 10, text = "a"),
                newest,
                message(id = 2, date = 20, text = "b"),
            ),
        )
        assertEquals(listOf(1, 2, 3), ordered.map { it.id.id })
    }

    @Test
    fun bodyPrefersTextThenMediaLabelThenFallback() {
        val label = { kind: String -> if (kind == "photo") "Photo" else null }
        assertEquals(
            "hello",
            chatPreviewBody(message(1, 1, text = "hello"), label, "Message"),
        )
        assertEquals(
            "Photo, caption",
            chatPreviewBody(message(2, 2, text = "caption", mediaKind = "photo"), label, "Message"),
        )
        assertEquals(
            "Photo",
            chatPreviewBody(message(3, 3, mediaKind = "photo"), label, "Message"),
        )
        assertEquals(
            "report.pdf",
            chatPreviewBody(message(4, 4, fileName = "report.pdf"), label, "Message"),
        )
        assertEquals(
            "Message",
            chatPreviewBody(message(5, 5), label, "Message"),
        )
    }
}
