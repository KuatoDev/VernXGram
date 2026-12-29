package id.vern.zetagram.root

import org.junit.Assert.assertEquals
import org.junit.Test

class RecipientSendStepsTest {
    private val tracked = "look https://example.com/a?utm_source=share&id=5"
    private val cleaned = "look https://example.com/a?id=5"

    @Test
    fun shareTextIsCleanedOnlyWhenEnabled() {
        val request = RecipientRequest(share = IncomingShare(text = tracked))
        assertEquals(
            listOf(RecipientSendStep.Text(cleaned)),
            recipientSendSteps(request, tracked, dropAuthor = false, removeLinkTracking = true),
        )
        assertEquals(
            listOf(RecipientSendStep.Text(tracked)),
            recipientSendSteps(request, tracked, dropAuthor = false, removeLinkTracking = false),
        )
    }

    @Test
    fun uploadCaptionIsCleanedOnlyWhenEnabled() {
        val request = RecipientRequest(
            share = IncomingShare(
                text = tracked,
                attachments = listOf(
                    IncomingShareAttachment("/tmp/a.jpg", "photo", "image/jpeg", "a.jpg"),
                ),
            ),
        )
        val enabled = recipientSendSteps(
            request, tracked, dropAuthor = false, removeLinkTracking = true,
        ).single() as RecipientSendStep.Upload
        assertEquals(cleaned, enabled.item.caption)
        val disabled = recipientSendSteps(
            request, tracked, dropAuthor = false, removeLinkTracking = false,
        ).single() as RecipientSendStep.Upload
        assertEquals(tracked, disabled.item.caption)
    }

    @Test
    fun forwardStaysUntouchedAndOnlyTheNoteIsCleaned() {
        val request = RecipientRequest(fromChatId = 42L, messageIds = listOf(7, 9))
        assertEquals(
            listOf(
                RecipientSendStep.Forward(
                    fromChatId = 42L, messageIds = listOf(7, 9), dropAuthor = true,
                ),
                RecipientSendStep.Text(cleaned),
            ),
            recipientSendSteps(request, tracked, dropAuthor = true, removeLinkTracking = true),
        )
        assertEquals(
            listOf(
                RecipientSendStep.Forward(
                    fromChatId = 42L, messageIds = listOf(7, 9), dropAuthor = true,
                ),
            ),
            recipientSendSteps(request, "", dropAuthor = true, removeLinkTracking = true),
        )
    }
}
