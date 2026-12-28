package org.monogram.secret

import java.lang.reflect.Proxy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.monogram.core.common.Outcome
import org.monogram.core.models.SecretChatInfo
import org.monogram.core.models.SecretChatTransition
import org.monogram.core.models.SecretIncomingMessage
import org.monogram.core.models.SecretPlainMessage
import org.monogram.core.models.SecretProcessOutcome
import org.monogram.core.models.SecretSendOutcome
import org.monogram.core.models.SecretSentDate
import org.monogram.network.bridge.MtprotoClient
import org.monogram.network.bridge.MtprotoUpdate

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
                "setSecretTtl" -> Outcome.Ok(transition("ttl-state", "active"))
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
    ): SecretChatManager = runBlocking {
        val manager = SecretChatManager(fake.client(), storage)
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
}
