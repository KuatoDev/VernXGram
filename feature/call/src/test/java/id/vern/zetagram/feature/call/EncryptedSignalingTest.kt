package id.vern.zetagram.feature.call

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EncryptedSignalingTest {
    private val key = ByteArray(256) { it.toByte() }
    private val body = """{"@type":"MediaState","muted":false}""".toByteArray()

    @Test
    fun `outgoing seal matches independent vector at offset 128`() {
        // Vector computed independently (Python hashlib + OpenSSL AES-256-CTR)
        // from the official MTProto call-encryption KDF, frame
        // seq=1 || ack=0 || len=36 || body, key = 0x00..0xff.
        val packet = EncryptedSignaling(key, outgoingCall = true).sealMessage(body)
        assertEquals(
            "2105b84c02f82fbb4d4fae423491491e" +
                "1ee376b00d944c741740cc516d2d6fba" +
                "fa6c2605ee047184011e48192bbb2a72" +
                "70f6c013b02aeb0c32f8562bdc50bb97",
            packet.toHex(),
        )
    }

    @Test
    fun `incoming seal matches independent vector at offset 136`() {
        val packet = EncryptedSignaling(key, outgoingCall = false).sealMessage(body)
        assertEquals(
            "838b994b305c3a6a58cb3ae4a574fe7f" +
                "01faaf8bce09c1bbc3ec33530195cccd" +
                "516a1f00e4a45d31dcf6fbe0eb9819d7" +
                "7087f8a4a76dea4d532c126eb3f71e6a",
            packet.toHex(),
        )
    }

    @Test
    fun `caller and callee open each other and ack clears pending`() {
        val caller = EncryptedSignaling(key, outgoingCall = true)
        val callee = EncryptedSignaling(key, outgoingCall = false)

        val first = caller.sealMessage(body)
        assertTrue(caller.hasUnacked)
        val opened = callee.openPacket(first)
        assertNotNull(opened)
        assertEquals(1, opened!!.messages.size)
        assertArrayEquals(body, opened.messages[0])
        assertTrue(opened.ackDue)

        // Callee acks with a service packet; caller pending must clear.
        val ack = callee.sealService()
        val ackOpened = caller.openPacket(ack)
        assertNotNull(ackOpened)
        assertFalse(caller.hasUnacked)
    }

    @Test
    fun `replayed packet is dropped and unacked messages are resent`() {
        val caller = EncryptedSignaling(key, outgoingCall = true)
        val callee = EncryptedSignaling(key, outgoingCall = false)

        val first = caller.sealMessage("one".toByteArray())
        val second = caller.sealMessage("two".toByteArray())

        // Second packet re-carries the unacked first message, oldest
        // first, before the new message.
        val opened = callee.openPacket(second)
        assertNotNull(opened)
        assertEquals(listOf("one", "two"), opened!!.messages.map { it.decodeToString() })

        // Replay of the first packet delivers nothing new.
        val replay = callee.openPacket(first)
        assertNotNull(replay)
        assertTrue(replay!!.messages.isEmpty())
    }

    @Test
    fun `tampered packet fails msg key check`() {
        val caller = EncryptedSignaling(key, outgoingCall = true)
        val callee = EncryptedSignaling(key, outgoingCall = false)
        val packet = caller.sealMessage(body)
        packet[packet.lastIndex] = (packet[packet.lastIndex].toInt() xor 1).toByte()
        assertNull(callee.openPacket(packet))
    }

    @Test
    fun `seq increases monotonically across messages and service packets`() {
        val caller = EncryptedSignaling(key, outgoingCall = true)
        val callee = EncryptedSignaling(key, outgoingCall = false)
        val packets = listOf(
            caller.sealMessage("a".toByteArray()),
            caller.sealService(),
            caller.sealMessage("b".toByteArray()),
        )
        val delivered = packets.flatMap { packet ->
            callee.openPacket(packet)?.messages.orEmpty().map { it.decodeToString() }
        }
        // Resends of unacked "a" are deduplicated by seq.
        assertEquals(listOf("a", "b"), delivered)
    }

    @Test
    fun `pending bound fails cleanly without consuming seq`() {
        val caller = EncryptedSignaling(key, outgoingCall = true)
        repeat(EncryptedSignaling.MAX_PENDING_MESSAGES) {
            caller.sealMessage("m$it".toByteArray())
        }
        val error = runCatching { caller.sealMessage("overflow".toByteArray()) }
            .exceptionOrNull()
        assertTrue(error is IllegalStateException)
        assertTrue(error!!.message!!.contains("pending limit"))
        assertEquals(EncryptedSignaling.MAX_PENDING_MESSAGES, caller.pendingCount)
    }

    @Test
    fun `seq exhaustion aborts cleanly without mutating pending`() {
        val caller = EncryptedSignaling(
            key,
            outgoingCall = true,
            initialSeq = EncryptedSignaling.MAX_SEQ - 1,
        )
        caller.sealMessage("last".toByteArray())
        val error = runCatching { caller.sealService() }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
        assertTrue(error!!.message!!.contains("seq exhausted"))
        assertEquals(1, caller.pendingCount)
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
