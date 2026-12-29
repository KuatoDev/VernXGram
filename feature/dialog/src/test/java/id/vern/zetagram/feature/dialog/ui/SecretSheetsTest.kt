package id.vern.zetagram.feature.dialog.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import id.vern.zetagram.core.database.RetainedMediaSource
import id.vern.zetagram.core.database.entity.OutgoingMediaBatchEntity
import id.vern.zetagram.core.database.entity.OutgoingMediaItemEntity
import id.vern.zetagram.core.database.entity.OutgoingMediaSend
import id.vern.zetagram.core.database.toEntity
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.MessageId
import id.vern.zetagram.core.models.MessageSendOptions
import id.vern.zetagram.core.models.PeerId

class SecretSheetsTest {
    @Test
    fun autoDeletePeriodsAreOfficialChoices() {
        assertEquals(listOf(0, 86_400, 604_800, 2_592_000), AUTO_DELETE_PERIODS)
    }

    @Test
    fun customAutoDeletePeriodBuildsFromAmountAndUnit() {
        assertEquals(3 * 3_600, customAutoDeletePeriod("3", 3_600))
        assertEquals(2 * 86_400, customAutoDeletePeriod("2", 86_400))
        assertNull(customAutoDeletePeriod("0", 86_400))
        assertNull(customAutoDeletePeriod("", 86_400))
        assertNull(customAutoDeletePeriod("999999", 604_800))
        assertTrue(customAutoDeleteOverflows("999999", 604_800))
        assertFalse(customAutoDeleteOverflows("3", 3_600))
        assertFalse(customAutoDeleteOverflows("0", 604_800))
        assertEquals(Int.MAX_VALUE / 604_800, customAutoDeleteMaxAmount(604_800))
    }

    @Test
    fun autoDeletePeriodLabelUsesLargestExactUnit() {
        assertEquals(
            id.vern.zetagram.feature.dialog.R.string.dialog_auto_delete_custom_hours to 5,
            autoDeletePeriodLabel(5 * 3_600),
        )
        assertEquals(
            id.vern.zetagram.feature.dialog.R.string.dialog_auto_delete_custom_minutes to 90,
            autoDeletePeriodLabel(5_400),
        )
        assertEquals(
            id.vern.zetagram.feature.dialog.R.string.dialog_auto_delete_custom_seconds to 45,
            autoDeletePeriodLabel(45),
        )
        assertEquals(
            id.vern.zetagram.feature.dialog.R.string.dialog_auto_delete_custom_days to 3,
            autoDeletePeriodLabel(3 * 86_400),
        )
    }

    @Test
    fun mediaTtlOptionsStartWithViewOnce() {
        assertEquals(Int.MAX_VALUE, MEDIA_TTL_OPTIONS.first())
        assertTrue(MEDIA_TTL_OPTIONS.drop(1).all { it in 1..60 })
    }

    @Test
    fun secretMediaFlagFollowsSpoilerOrTtl() {
        assertFalse(MessageSendOptions().hasSecretMedia)
        assertFalse(MessageSendOptions(silent = true).hasSecretMedia)
        assertTrue(MessageSendOptions(mediaSpoiler = true).hasSecretMedia)
        assertTrue(MessageSendOptions(mediaTtlSeconds = Int.MAX_VALUE).hasSecretMedia)
    }

    private fun send(
        kind: String,
        album: Boolean = false,
        spoiler: Boolean = false,
        ttl: Int? = null,
    ): OutgoingMediaSend {
        val message = Message(
            id = MessageId(PeerId(5), -1),
            senderId = null,
            text = null,
            date = 10,
            outgoing = true,
            mediaKind = kind,
            pending = true,
            randomId = 42,
        )
        val batch = OutgoingMediaBatchEntity(
            batchId = 42,
            chatId = 5,
            createdAt = 10,
            silent = false,
            scheduleDate = null,
            album = album,
            mediaSpoiler = spoiler,
            mediaTtlSeconds = ttl,
        )
        val item = OutgoingMediaItemEntity(
            randomId = 42,
            batchId = 42,
            position = 0,
            mimeType = "image/jpeg",
            source = RetainedMediaSource(
                "123e4567-e89b-12d3-a456-426614174000.bin",
                1,
                "a".repeat(64),
            ),
            message = message.toEntity(),
        )
        return OutgoingMediaSend(batch, listOf(item))
    }

    @Test
    fun viewOnceSinglePhotoBatchIsValid() {
        send("photo", ttl = Int.MAX_VALUE).requireValid()
        send("video", spoiler = true).requireValid()
    }

    @Test
    fun secretBatchRejectsDocumentAndAlbumTimer() {
        assertInvalid { send("document", spoiler = true).requireValid() }
        assertInvalid { send("photo", album = true, ttl = 10).requireValid() }
        assertInvalid { send("photo", ttl = 0).requireValid() }
    }

    private fun assertInvalid(block: () -> Unit) {
        try {
            block()
            fail("expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
            // expected
        }
    }
}
