package id.vern.zetagram.feature.dialog.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.MessageId
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.ui.media.MediaViewerItem
import id.vern.zetagram.core.ui.media.MediaViewerKind

class MessageMediaViewerMappingTest {
    @Test
    fun mapsEverySupportedKindWithoutCollapsingAudioOrVideoNotes() {
        val expected = mapOf(
            "photo" to MediaViewerKind.PHOTO,
            "video" to MediaViewerKind.VIDEO,
            "gif" to MediaViewerKind.VIDEO,
            "video_note" to MediaViewerKind.VIDEO_NOTE,
            "voice" to MediaViewerKind.VOICE,
            "audio" to MediaViewerKind.AUDIO,
            "document" to MediaViewerKind.UNKNOWN,
            null to MediaViewerKind.UNKNOWN,
        )
        expected.forEach { (kind, mapped) -> assertEquals("kind=$kind", mapped, viewerKind(kind)) }
    }

    @Test
    fun chatContextSwipesPhotosAndVideosInChronologicalOrder() {
        val opened = message(id = 30, kind = "photo", date = 300)
        val chat = listOf(
            message(id = 50, kind = "video", date = 500),
            message(id = 10, kind = "photo", date = 100),
            message(id = 20, kind = "voice", date = 200),
            message(id = 40, kind = "gif", date = 400),
            message(id = 60, kind = "video_note", date = 600),
            message(id = 70, kind = "document", date = 700),
            message(id = 80, kind = null, date = 800),
            message(id = 90, kind = "photo", date = 900, chatId = 2),
            opened,
        )
        val context = chatMediaContext(opened, emptyList(), chat)
        assertEquals(listOf(10, 30, 40, 50), context.map { it.id.id })
        assertEquals("opened media keeps its position", 1, context.indexOf(opened))
    }

    @Test
    fun chatContextAlwaysIncludesOpenedAndItsGroupedAlbum() {
        val opened = message(id = 30, kind = "photo", date = 300, groupedId = 7)
        val sibling = message(id = 31, kind = "video", date = 300, groupedId = 7)
        val chat = listOf(message(id = 10, kind = "photo", date = 100))
        val context = chatMediaContext(opened, listOf(opened, sibling), chat)
        assertEquals(listOf(10, 30, 31), context.map { it.id.id })
    }

    @Test
    fun pendingMediaSortsAfterSentMedia() {
        val opened = message(id = 10, kind = "photo", date = 100)
        val pending = message(id = -5, kind = "photo", date = 50)
        val context = chatMediaContext(opened, emptyList(), listOf(pending, opened))
        assertEquals(listOf(10, -5), context.map { it.id.id })
    }

    @Test
    fun nonSwipeableOpenKeepsOnlyItsAlbum() {
        val opened = message(id = 30, kind = "voice", date = 300, groupedId = 7)
        val sibling = message(id = 31, kind = "voice", date = 300, groupedId = 7)
        val chat = listOf(message(id = 10, kind = "photo", date = 100), opened, sibling)
        val context = chatMediaContext(opened, listOf(sibling), chat)
        assertEquals(listOf(31, 30), context.map { it.id.id })
    }

    @Test
    fun wholeAlbumMeansGroupedSiblingsOnly() {
        val media = listOf(
            message(id = 10, kind = "photo", date = 100),
            message(id = 20, kind = "photo", date = 200, groupedId = 7),
            message(id = 21, kind = "video", date = 200, groupedId = 7),
            message(id = 30, kind = "photo", date = 300),
        )
        val grouped = MediaViewerItem(id = "1:20", kind = MediaViewerKind.PHOTO, groupedId = 7)
        assertEquals(listOf(20, 21), wholeAlbumMessages(media, grouped).map { it.id.id })
        val single = MediaViewerItem(id = "1:10", kind = MediaViewerKind.PHOTO)
        assertEquals(listOf(10), wholeAlbumMessages(media, single).map { it.id.id })
        val missing = MediaViewerItem(id = "1:99", kind = MediaViewerKind.PHOTO)
        assertEquals(emptyList<Int>(), wholeAlbumMessages(media, missing).map { it.id.id })
    }

    private fun message(
        id: Int,
        kind: String?,
        date: Long,
        chatId: Long = 1,
        groupedId: Long? = null,
    ) = Message(
        id = MessageId(PeerId(chatId), id),
        senderId = null,
        text = null,
        date = date,
        outgoing = false,
        mediaKind = kind,
        groupedId = groupedId,
    )
}
