package id.vern.zetagram.root

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.database.OfflineWarmup
import id.vern.zetagram.core.database.OutgoingMediaFiles
import id.vern.zetagram.core.database.encodePollSend
import id.vern.zetagram.core.database.entity.MessageEntity
import id.vern.zetagram.core.database.entity.OutgoingMediaBatchEntity
import id.vern.zetagram.core.database.entity.OutgoingMediaItemEntity
import id.vern.zetagram.core.database.entity.OutgoingMediaSend
import id.vern.zetagram.core.database.entity.OutgoingTextSendEntity
import id.vern.zetagram.core.models.ChecklistSendSpec
import id.vern.zetagram.core.models.Checklists
import id.vern.zetagram.core.models.PollSendSpec
import id.vern.zetagram.core.models.TextEntities
import id.vern.zetagram.core.models.TextEntity
import id.vern.zetagram.core.models.UploadItem
import id.vern.zetagram.network.bridge.message.MessageOps
import java.io.File
import java.lang.reflect.Proxy

class OutgoingDispatchCleaningTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val tracked = "see https://example.com/a?utm_source=x&id=5 end"
    private val cleaned = "see https://example.com/a?id=5 end"

    private class Captured {
        var method: String? = null
        var args: List<Any?> = emptyList()
        val client: MessageOps = Proxy.newProxyInstance(
            MessageOps::class.java.classLoader,
            arrayOf(MessageOps::class.java)
        ) { _, invoked, args ->
            method = invoked.name
            this.args = args?.toList().orEmpty()
            Outcome.Err("captured")
        } as MessageOps
    }

    private fun message(
        text: String?,
        mediaKind: String? = null,
        fileName: String? = null,
        entitiesJson: String? = null,
        checklistJson: String? = null,
        randomId: Long = 123,
        id: Int = -37,
    ) = MessageEntity(
        chatId = 7,
        id = id,
        senderId = 7,
        text = text,
        date = 100,
        outgoing = true,
        mediaCacheKey = if (mediaKind == null) null else "local:retained",
        mediaKind = mediaKind,
        fileName = fileName,
        pending = true,
        randomId = randomId,
        entitiesJson = entitiesJson,
        checklistJson = checklistJson,
    )

    private fun row(
        message: MessageEntity, webpageUrl: String? = null,
    ) = OutgoingTextSendEntity(
        randomId = message.randomId!!,
        message = message,
        silent = false,
        noWebpage = false,
        scheduleDate = null,
        webpageUrl = webpageUrl,
    )

    @Test
    fun textDispatchCleansTextEntitiesAndWebpageUrlOnlyWhenEnabled() = runBlocking {
        val entitiesJson = TextEntities.serialize(
            listOf(TextEntity("bold", tracked.indexOf("end"), 3))
        )
        for (enabled in listOf(true, false)) {
            val captured = Captured()
            sendRetainedMessage(
                captured.client,
                row(
                    message(tracked, entitiesJson = entitiesJson),
                    webpageUrl = "https://example.com/a?utm_source=x&id=5",
                ),
                removeLinkTracking = enabled,
            )
            assertEquals("sendTextWithOptions", captured.method)
            assertEquals(if (enabled) cleaned else tracked, captured.args[1])
            val sentEntities = TextEntities.parse(captured.args[5] as String?)
            assertEquals(1, sentEntities.size)
            assertEquals(
                if (enabled) cleaned.indexOf("end") else tracked.indexOf("end"),
                sentEntities.single().offset,
            )
            if (enabled) {
                // The cleaned page is the only link left, so no forced preview.
                assertNull(captured.args[7])
            } else {
                assertEquals("https://example.com/a?utm_source=x&id=5", captured.args[7])
            }
        }
    }

    @Test
    fun textDispatchKeepsCleanedPreviewChoiceAmongSeveralLinks() = runBlocking {
        val text = "https://example.com/a?utm_source=x&id=5 " +
            "https://example.com/b?utm_medium=y&id=6"
        val captured = Captured()
        sendRetainedMessage(
            captured.client,
            row(
                message(text),
                webpageUrl = "https://example.com/b?utm_medium=y&id=6",
            ),
            removeLinkTracking = true,
        )
        assertEquals(
            "https://example.com/a?id=5 https://example.com/b?id=6",
            captured.args[1],
        )
        assertEquals("https://example.com/b?id=6", captured.args[7])
    }

    @Test
    fun checklistDispatchCleansStoredSpecOnlyWhenEnabled() = runBlocking {
        val title = "see https://e.co/?utm_source=x"
        val spec = ChecklistSendSpec(title = title, items = listOf(tracked))
        for (enabled in listOf(true, false)) {
            val captured = Captured()
            sendRetainedMessage(
                captured.client,
                row(
                    message(
                        title,
                        mediaKind = "todo",
                        checklistJson = Checklists.serialize(spec.pendingChecklist()),
                    )
                ),
                removeLinkTracking = enabled,
            )
            assertEquals("sendChecklistWithOptions", captured.method)
            assertEquals(
                if (enabled) {
                    ChecklistSendSpec(title = "see https://e.co/", items = listOf(cleaned))
                } else {
                    spec
                },
                captured.args[1],
            )
        }
    }

    @Test
    fun pollDispatchCleansStoredSpecOnlyWhenEnabled() = runBlocking {
        val spec = PollSendSpec(
            question = tracked,
            answers = listOf("yes https://example.com/b?utm_medium=y&id=6", "no"),
            quiz = true,
            correctAnswer = 0,
            solution = "why https://example.com/c?utm_campaign=z&id=7",
        )
        for (enabled in listOf(true, false)) {
            val captured = Captured()
            sendRetainedMessage(
                captured.client,
                row(
                    message(
                        tracked,
                        mediaKind = "poll",
                        fileName = encodePollSend(spec),
                    )
                ),
                removeLinkTracking = enabled,
            )
            assertEquals("sendPollWithOptions", captured.method)
            assertEquals(
                if (enabled) {
                    PollSendSpec(
                        question = cleaned,
                        answers = listOf("yes https://example.com/b?id=6", "no"),
                        quiz = true,
                        correctAnswer = 0,
                        solution = "why https://example.com/c?id=7",
                    )
                } else {
                    spec
                },
                captured.args[1],
            )
        }
    }

    private suspend fun mediaRow(
        files: OutgoingMediaFiles, captions: List<String>,
    ): OutgoingMediaSend {
        val originals = captions.indices.map { index ->
            File(temporary.root, "source$index.bin").apply { writeText("abc$index") }
        }
        val sources = files.retain(originals, 16)
        val entitiesJson = TextEntities.serialize(
            listOf(TextEntity("bold", tracked.indexOf("end"), 3))
        )
        return OutgoingMediaSend(
            OutgoingMediaBatchEntity(
                batchId = 123,
                chatId = 7,
                createdAt = 100,
                silent = false,
                scheduleDate = null,
                album = captions.size > 1,
            ),
            captions.mapIndexed { index, caption ->
                OutgoingMediaItemEntity(
                    randomId = 123L + index,
                    batchId = 123,
                    position = index,
                    mimeType = "image/png",
                    source = sources[index],
                    message = message(
                        caption,
                        mediaKind = "photo",
                        fileName = "fixture$index.png",
                        entitiesJson = entitiesJson,
                        randomId = 123L + index,
                        id = -37 - index,
                    ),
                )
            },
        )
    }

    @Test
    fun mediaDispatchCleansCaptionAndEntitiesOnlyWhenEnabled() = runBlocking {
        for (enabled in listOf(true, false)) {
            val files = OutgoingMediaFiles(File(temporary.root, "owned-$enabled"))
            val cache = OfflineWarmup(outgoingMediaFiles = files)
            val captured = Captured()
            sendRetainedMedia(
                cache, captured.client, mediaRow(files, listOf(tracked)),
                removeLinkTracking = enabled,
            )
            assertEquals("sendUploadedMediaWithOptions", captured.method)
            val item = captured.args[1] as UploadItem
            assertEquals(if (enabled) cleaned else tracked, item.caption)
            assertEquals(
                if (enabled) cleaned.indexOf("end") else tracked.indexOf("end"),
                item.captionEntities.single().offset,
            )
            val sentEntities = TextEntities.parse(captured.args[5] as String?)
            assertEquals(item.captionEntities, sentEntities)
        }
    }

    @Test
    fun albumDispatchCleansEveryCaption() = runBlocking {
        val files = OutgoingMediaFiles(File(temporary.root, "owned-album"))
        val cache = OfflineWarmup(outgoingMediaFiles = files)
        val captured = Captured()
        sendRetainedMedia(
            cache, captured.client, mediaRow(files, listOf(tracked, tracked)),
            removeLinkTracking = true,
        )
        assertEquals("sendUploadedAlbumWithOptions", captured.method)
        @Suppress("UNCHECKED_CAST")
        val items = captured.args[1] as List<UploadItem>
        assertEquals(listOf(cleaned, cleaned), items.map { it.caption })
        assertEquals(
            listOf(cleaned.indexOf("end"), cleaned.indexOf("end")),
            items.map { it.captionEntities.single().offset },
        )
    }
}
