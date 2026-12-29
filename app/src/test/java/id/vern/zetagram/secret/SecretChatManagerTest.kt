package id.vern.zetagram.secret

import java.lang.reflect.Proxy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.SecretChatInfo
import id.vern.zetagram.core.models.SecretChatTransition
import id.vern.zetagram.core.models.SecretIncomingMessage
import id.vern.zetagram.core.models.SecretMedia
import id.vern.zetagram.core.models.SecretPlainMessage
import id.vern.zetagram.core.models.SecretProcessOutcome
import id.vern.zetagram.core.models.SecretSendOutcome
import id.vern.zetagram.core.models.SecretSentDate
import id.vern.zetagram.network.bridge.MtprotoClient
import id.vern.zetagram.network.bridge.MtprotoUpdate

/**
 * Persist-failure atomicity and server dating. State JSON values are
 * opaque markers; the fake storage fails saves on demand so each test
 * can prove memory rolls back to the durable blob.
 */
class SecretChatManagerTest {
    private class FakeStorage : SecretChatStorage {
        var blob: String? = null
        var failSaves = false

        override fun load(): String? = blob

        override fun save(plaintext: String): Boolean {
            if (failSaves) return false
            blob = plaintext
            return true
        }
    }

    private inner class FakeClient(private val storage: FakeStorage) {
        var prepareRequestCalls = 0
        var transmitRequestStates = mutableListOf<String>()
        var prepareAcceptCalls = 0
        var transmitAcceptStates = mutableListOf<String>()
        var flushStates = mutableListOf<String>()
        var processStates = mutableListOf<String>()
        var readStates = mutableListOf<String>()

        /** When set, the next transmit/accept/process/read save fails. */
        var failSaveOnNextAdopt = false
        var flushError = false
        var sentDate = 1_700_000_123
        var processOutcome: SecretProcessOutcome? = null

        private fun adopt() {
            if (failSaveOnNextAdopt) {
                failSaveOnNextAdopt = false
                storage.failSaves = true
            }
        }

        fun client(): MtprotoClient = Proxy.newProxyInstance(
            MtprotoClient::class.java.classLoader,
            arrayOf(MtprotoClient::class.java),
        ) { _, method, args ->
            when (method.name) {
                "prepareSecretChatRequest" -> {
                    prepareRequestCalls++
                    Outcome.Ok(transition("prepared-state", "waiting"))
                }
                "transmitSecretChatRequest" -> {
                    transmitRequestStates += args[0] as String
                    adopt()
                    Outcome.Ok(transition("waiting-state", "waiting"))
                }
                "prepareSecretChatAccept" -> {
                    prepareAcceptCalls++
                    Outcome.Ok(transition("accepting-state", "accepting"))
                }
                "transmitSecretChatAccept" -> {
                    transmitAcceptStates += args[0] as String
                    adopt()
                    Outcome.Ok(transition("active-state", "active"))
                }
                "applySecretChatUpdate" ->
                    Outcome.Ok(transition("active-state", "active"))
                "flushSecretPending" -> {
                    val state = args[0] as String
                    flushStates += state
                    if (flushError && state == "sent-reserved-state") {
                        Outcome.Err("SECRET_CHAT_FAILED:flush_failed")
                    } else if (state == "sent-reserved-state") {
                        Outcome.Ok(
                            transition(
                                "sent-transmitted-state",
                                "active",
                                sentDates = listOf(SecretSentDate(99L, sentDate)),
                            ),
                        )
                    } else {
                        Outcome.Ok(
                            transition(
                                state,
                                "active",
                                sentDates = listOf(SecretSentDate(99L, sentDate)),
                            ),
                        )
                    }
                }
                "sendSecretText" -> Outcome.Ok(
                    SecretSendOutcome("sent-reserved-state", randomId = 99L, date = 0),
                )
                "sendSecretMedia" -> Outcome.Ok(
                    SecretSendOutcome(
                        "sent-reserved-state",
                        randomId = 99L,
                        date = 0,
                        media = args[1] as SecretMedia,
                    ),
                )
                "downloadSecretMedia" -> {
                    java.io.File(args[8] as String).writeBytes(byteArrayOf(1, 2, 3))
                    Outcome.Ok(3L)
                }
                "setSecretTtl" -> Outcome.Ok(transition("ttl-state", "active"))
                "discardSecretChat" -> Outcome.Ok(transition("discarded-state", "discarded"))
                "readSecretHistory" -> {
                    readStates += args[0] as String
                    adopt()
                    Outcome.Ok(transition("read-reserved-state", "active"))
                }
                "processSecretMessage" -> {
                    processStates += args[0] as String
                    adopt()
                    Outcome.Ok(processOutcome!!)
                }
                else -> error("unexpected ${method.name}")
            }
        } as MtprotoClient
    }

    private fun chat(state: String, adminId: Long = 0L): SecretChatInfo = SecretChatInfo(
        id = 7,
        accessHash = 9L,
        state = state,
        adminId = adminId,
        participantId = 42L,
        date = 0,
        gAOrB = ByteArray(0),
        keyFingerprint = 0L,
        historyDeleted = false,
    )

    private fun transition(
        stateJson: String,
        state: String,
        sentDates: List<SecretSentDate> = emptyList(),
    ): SecretChatTransition = SecretChatTransition(
        stateJson = stateJson,
        chat = chat(state),
        fingerprintHex = "",
        sentDates = sentDates,
    )

    private fun activeManager(
        storage: FakeStorage,
        fake: FakeClient,
        mediaDir: java.io.File? = null,
    ): SecretChatManager = runBlocking {
        val manager = SecretChatManager(fake.client(), storage, mediaDir)
        assertTrue(manager.create(42L, "Peer") is Outcome.Ok)
        assertTrue(
            manager.onUpdate(MtprotoUpdate.SecretChatChanged(chat("active"))),
        )
        assertEquals("active", manager.threads.value.single().status)
        manager
    }

    @Test
    fun createPersistFailureAfterTransmitRetriesSamePreparedRequest() = runBlocking {
        val storage = FakeStorage()
        val fake = FakeClient(storage)
        val manager = SecretChatManager(fake.client(), storage)

        fake.failSaveOnNextAdopt = true
        val failed = manager.create(42L, "Peer")
        assertEquals(
            "SECRET_CHAT_FAILED:storage_commit_failed",
            (failed as Outcome.Err).message,
        )
        assertTrue(manager.threads.value.isEmpty())
        assertTrue(storage.blob!!.contains("prepared-state"))
        assertFalse(storage.blob!!.contains("waiting-state"))

        storage.failSaves = false
        assertTrue(manager.create(42L, "Peer") is Outcome.Ok)
        // The durable preparing state is retransmitted, never re-prepared.
        assertEquals(1, fake.prepareRequestCalls)
        assertEquals(
            listOf("prepared-state", "prepared-state"),
            fake.transmitRequestStates,
        )
        assertEquals("waiting", manager.threads.value.single().status)
    }

    @Test
    fun acceptPersistFailureAfterTransmitRetriesSameAccept() = runBlocking {
        val storage = FakeStorage()
        val fake = FakeClient(storage)
        val manager = SecretChatManager(fake.client(), storage)
        assertTrue(
            manager.onUpdate(
                MtprotoUpdate.SecretChatChanged(chat("requested", adminId = 42L)),
            ),
        )

        fake.failSaveOnNextAdopt = true
        val failed = manager.accept(7)
        assertEquals(
            "SECRET_CHAT_FAILED:storage_commit_failed",
            (failed as Outcome.Err).message,
        )
        assertTrue(storage.blob!!.contains("accepting-state"))
        assertFalse(storage.blob!!.contains("active-state"))

        storage.failSaves = false
        assertTrue(manager.accept(7) is Outcome.Ok)
        assertEquals(1, fake.prepareAcceptCalls)
        assertEquals(
            listOf("accepting-state", "accepting-state"),
            fake.transmitAcceptStates,
        )
        assertEquals("active", manager.threads.value.single().status)
    }

    @Test
    fun markReadPersistFailureRollsBackReservedReadPayload() = runBlocking {
        val storage = FakeStorage()
        val fake = FakeClient(storage)
        val manager = activeManager(storage, fake)
        fake.processOutcome = SecretProcessOutcome(
            stateJson = "after-message-state",
            message = SecretPlainMessage(11L, "halo", 60, 1_000, "", 0),
            error = "",
        )
        assertTrue(
            manager.onUpdate(
                MtprotoUpdate.SecretMessageReceived(
                    SecretIncomingMessage(11L, 7, 1_000, ByteArray(0), 0L),
                ),
            ),
        )

        fake.failSaveOnNextAdopt = true
        val failed = manager.markRead(7)
        assertEquals(
            "SECRET_CHAT_FAILED:storage_commit_failed",
            (failed as Outcome.Err).message,
        )
        assertFalse(storage.blob!!.contains("read-reserved-state"))
        assertFalse(fake.flushStates.contains("read-reserved-state"))

        storage.failSaves = false
        assertTrue(manager.markRead(7) is Outcome.Ok)
        // Both attempts reserved from the same durable state.
        assertEquals(
            listOf("after-message-state", "after-message-state"),
            fake.readStates,
        )
        val message = manager.threads.value.single().messages.single()
        assertTrue(message.expiresAt > 0L)
    }

    @Test
    fun onMessagePersistFailureRollsBackAndReplayDeliversOnce() = runBlocking {
        val storage = FakeStorage()
        val fake = FakeClient(storage)
        val manager = activeManager(storage, fake)
        fake.processOutcome = SecretProcessOutcome(
            stateJson = "after-message-state",
            message = SecretPlainMessage(21L, "halo", 0, 1_000, "", 0),
            error = "",
        )
        val update = MtprotoUpdate.SecretMessageReceived(
            SecretIncomingMessage(21L, 7, 1_000, ByteArray(0), 0L),
        )

        fake.failSaveOnNextAdopt = true
        assertFalse(manager.onUpdate(update))
        assertTrue(manager.threads.value.single().messages.isEmpty())
        assertFalse(storage.blob!!.contains("after-message-state"))
        assertFalse(storage.blob!!.contains("halo"))

        storage.failSaves = false
        assertTrue(manager.onUpdate(update))
        assertEquals(listOf("active-state", "active-state"), fake.processStates)
        val messages = manager.threads.value.single().messages
        assertEquals(1, messages.size)
        assertEquals("halo", messages.single().text)
    }

    @Test
    fun outgoingTextStaysPendingUntilFlushReturnsServerDate() = runBlocking {
        val storage = FakeStorage()
        val fake = FakeClient(storage)
        val manager = activeManager(storage, fake)
        assertTrue(manager.setTtl(7, 60) is Outcome.Ok)

        fake.flushError = true
        val failed = manager.sendText(7, "halo")
        assertTrue(failed is Outcome.Err)
        val pending = manager.threads.value.single().messages.single()
        assertEquals(0L, pending.date)
        assertEquals(0L, pending.expiresAt)

        fake.flushError = false
        assertTrue(manager.markRead(7) is Outcome.Ok)
        val sent = manager.threads.value.single().messages.single()
        assertEquals(1_700_000_123L, sent.date)
        assertEquals(1_700_000_123L + 60L, sent.expiresAt)

        // A replay reporting another date never shifts date or expiry.
        fake.sentDate = 1_700_000_999
        assertTrue(manager.markRead(7) is Outcome.Ok)
        val replayed = manager.threads.value.single().messages.single()
        assertEquals(1_700_000_123L, replayed.date)
        assertEquals(1_700_000_123L + 60L, replayed.expiresAt)
    }

    @Test
    fun incomingMediaDeliveredDownloadedAndSelfDestructDeletesFile() = runBlocking {
        val storage = FakeStorage()
        val fake = FakeClient(storage)
        val mediaDir = java.nio.file.Files.createTempDirectory("secret-media").toFile()
        val manager = activeManager(storage, fake, mediaDir)
        val media = SecretMedia(
            kind = "photo",
            caption = "foto rahasia",
            mimeType = "image/jpeg",
            fileName = "foto.jpg",
            size = 3L,
            key = ByteArray(32) { 7 },
            iv = ByteArray(32) { 9 },
        )
        fake.processOutcome = SecretProcessOutcome(
            stateJson = "after-media-state",
            message = SecretPlainMessage(
                randomId = 31L,
                text = "",
                ttlSeconds = 60,
                date = 1_000,
                serviceAction = "",
                serviceTtlSeconds = 0,
                media = media,
                fileId = 9001L,
                fileAccessHash = 4242L,
                fileSize = 16L,
                fileDcId = 2,
                fileKeyFingerprint = -12345,
            ),
            error = "",
        )
        assertTrue(
            manager.onUpdate(
                MtprotoUpdate.SecretMessageReceived(
                    SecretIncomingMessage(31L, 7, 1_000, ByteArray(0), 9001L, 4242L, 16L, 2, -12345),
                ),
            ),
        )
        val delivered = manager.threads.value.single().messages.single()
        assertEquals("foto rahasia", delivered.text)
        assertEquals("photo", delivered.media?.kind)
        assertEquals(9001L, delivered.fileId)
        assertTrue(storage.blob!!.contains("foto rahasia"))

        assertTrue(manager.downloadMedia(7, 31L) is Outcome.Ok)
        val downloaded = manager.threads.value.single().messages.single()
        assertTrue(downloaded.localPath.isNotEmpty())
        assertTrue(java.io.File(downloaded.localPath).exists())

        // Opening the thread starts the timer; discard removes the file.
        assertTrue(manager.markRead(7) is Outcome.Ok)
        assertTrue(manager.threads.value.single().messages.single().expiresAt > 0L)
        assertTrue(manager.discard(7) is Outcome.Ok)
        assertFalse(java.io.File(downloaded.localPath).exists())
        mediaDir.deleteRecursively()
        Unit
    }

    @Test
    fun incomingRequestIsUnreadNotifiesOnceAndMarkReadClears() = runBlocking {
        val storage = FakeStorage()
        val fake = FakeClient(storage)
        val notices = mutableListOf<Pair<Long, Boolean>>()
        val manager = SecretChatManager(
            fake.client(),
            storage,
            onIncoming = { peer, requested -> notices += peer to requested },
        )
        val request = MtprotoUpdate.SecretChatChanged(chat("requested", adminId = 42L))
        assertTrue(manager.onUpdate(request))
        // A replayed update neither re-notifies nor double-counts unread.
        assertTrue(manager.onUpdate(request))
        val thread = manager.threads.value.single()
        assertEquals("requested", thread.status)
        assertEquals(1, thread.unreadCount)
        assertTrue(thread.lastActivityDate > 0L)
        assertEquals(listOf(42L to true), notices)

        // Unread survives a reload from the durable blob.
        val reloaded = SecretChatManager(fake.client(), storage)
        assertEquals(1, reloaded.threads.value.single().unreadCount)
        assertTrue(reloaded.markRead(7) is Outcome.Ok)
        assertEquals(0, reloaded.threads.value.single().unreadCount)
    }
}
