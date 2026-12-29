package id.vern.zetagram.feature.call

import java.nio.ByteBuffer
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encrypted, reliable signaling channel for 1:1 calls (tgcalls 8.0.0 V2
 * EncryptedConnection semantics).
 *
 * Packet crypto follows the official MTProto end-to-end voice/video call
 * document (core.telegram.org/api/end-to-end/video-calls):
 * `packet = msg_key(16) || AES-256-CTR(plaintext)`, with
 * `msg_key = SHA256(key[88+x..+32] + plaintext)[8..24]`,
 * `sha256_a = SHA256(msg_key + key[x..+36])`,
 * `sha256_b = SHA256(key[40+x..+36] + msg_key)`,
 * `aes_key = a[0..8] + b[8..24] + a[24..32]`,
 * `aes_iv = b[0..4] + a[8..16] + b[24..28]`, where the caller seals with
 * `x = 128` (outgoing) and the callee seals with `x = 136` (incoming);
 * opening a peer packet uses the peer's offset.
 *
 * Plaintext is a concatenation of frames
 * `seq(i32 BE) || ack(i32 BE) || length(i32 BE) || body`. `seq` is a
 * monotonically increasing counter starting at 1. Still-unacknowledged
 * messages are re-carried first, oldest first, before the packet's new
 * message (or empty service frame), so delivery order never inverts.
 * `ack` is the highest contiguous `seq` received from the peer.
 * Received `seq` values are deduplicated with the documented replay window
 * (values `<= maxReceivedSeq - 64` or already seen are dropped), and the
 * call must be aborted before `seq` reaches 2^30.
 *
 * Interop status: the crypto above is the documented scheme. The exact
 * frame layout inside the plaintext is NOT proven against a stock tgcalls
 * peer yet (FAILED until a live call connects); do not claim otherwise.
 */
class EncryptedSignaling(
    key: ByteArray,
    private val outgoingCall: Boolean,
    initialSeq: Int = 1,
) {
    private val key: ByteArray = key.copyOf()

    private var nextSeq: Int = initialSeq
    private val pending = LinkedHashMap<Int, ByteArray>()

    private var maxReceivedSeq: Int = 0
    private val receivedSeqs = HashSet<Int>()
    private var contiguousReceivedSeq: Int = 0

    val hasUnacked: Boolean
        get() = pending.isNotEmpty()

    val pendingCount: Int
        get() = pending.size

    init {
        require(key.size == KEY_SIZE) { "call key must be $KEY_SIZE bytes" }
        require(initialSeq in 1 until MAX_SEQ) { "initial signaling seq out of range" }
    }

    /**
     * Seals one reliable [body]. The packet re-carries every older message
     * the peer has not acked yet first, oldest first, then the new message,
     * so the peer never applies a new message before an older resent one.
     * Throws [IllegalStateException] without mutating any state when the
     * pending bound or the seq limit is reached; the caller must abort the
     * call with that named failure instead of dropping signaling silently.
     */
    @Synchronized
    fun sealMessage(body: ByteArray): ByteArray {
        check(pending.size < MAX_PENDING_MESSAGES) {
            "signaling pending limit reached ($MAX_PENDING_MESSAGES unacked messages); " +
                "call must be aborted"
        }
        val seq = peekSeq()
        val packet = sealPacket(mainSeq = seq, mainBody = body)
        nextSeq = seq + 1
        pending[seq] = body.copyOf()
        return packet
    }

    /**
     * Seals an empty service packet: current `ack`, resends of unacked
     * messages oldest first, then a fresh empty service frame. Send after
     * receiving data (to ack it) and on a timer while [hasUnacked].
     * Throws [IllegalStateException] without mutating state at the seq
     * limit; the caller must abort the call with that named failure.
     */
    @Synchronized
    fun sealService(): ByteArray {
        val seq = peekSeq()
        val packet = sealPacket(mainSeq = seq, mainBody = EMPTY)
        nextSeq = seq + 1
        return packet
    }

    class OpenResult(
        /** New message bodies, in packet order, duplicates removed. */
        val messages: List<ByteArray>,
        /** True when the peer should be sent an ack (service packet). */
        val ackDue: Boolean,
    )

    /**
     * Opens one packet from the peer. Returns null when the packet is too
     * short, fails the `msg_key` check, or is malformed; such packets must
     * be discarded, never partially processed.
     */
    @Synchronized
    fun openPacket(packet: ByteArray): OpenResult? {
        val plain = decrypt(packet) ?: return null
        val frames = parseFrames(plain) ?: return null
        if (frames.isEmpty()) return null

        // Replay protection is per frame (seen seq or outside the window
        // below): resent older messages legitimately lead a packet, so a
        // seen first frame must not discard the new messages behind it.
        val messages = mutableListOf<ByteArray>()
        var ackDue = false
        for (frame in frames) {
            if (frame.ack > 0) {
                pending.keys.removeAll { it <= frame.ack }
            }
            if (frame.seq <= 0) continue
            if (frame.seq in receivedSeqs) continue
            if (frame.seq <= maxReceivedSeq - REPLAY_WINDOW) continue
            receivedSeqs += frame.seq
            if (frame.seq > maxReceivedSeq) {
                maxReceivedSeq = frame.seq
                receivedSeqs.removeAll { it <= maxReceivedSeq - REPLAY_WINDOW }
            }
            while (contiguousReceivedSeq + 1 in receivedSeqs) {
                contiguousReceivedSeq++
            }
            ackDue = true
            if (frame.body.isNotEmpty()) {
                messages += frame.body
            }
        }
        return OpenResult(messages, ackDue)
    }

    /** Zeroes the key copy. The channel must not be used afterwards. */
    @Synchronized
    fun destroy() {
        key.fill(0)
        pending.clear()
    }

    /** Next seq without consuming it; commit only after sealing succeeds. */
    private fun peekSeq(): Int {
        check(nextSeq < MAX_SEQ) {
            "signaling seq exhausted (limit $MAX_SEQ); call must be aborted"
        }
        return nextSeq
    }

    private fun sealPacket(mainSeq: Int, mainBody: ByteArray): ByteArray {
        val ack = contiguousReceivedSeq
        val resends = pending.entries.filter { it.key != mainSeq }.sortedBy { it.key }
        var size = FRAME_HEADER_SIZE + mainBody.size
        resends.forEach { size += FRAME_HEADER_SIZE + it.value.size }
        val buffer = ByteBuffer.allocate(size)
        resends.forEach { (seq, body) ->
            buffer.putInt(seq)
            buffer.putInt(ack)
            buffer.putInt(body.size)
            buffer.put(body)
        }
        buffer.putInt(mainSeq)
        buffer.putInt(ack)
        buffer.putInt(mainBody.size)
        buffer.put(mainBody)
        return encrypt(buffer.array())
    }

    private class Frame(val seq: Int, val ack: Int, val body: ByteArray)

    private fun parseFrames(plain: ByteArray): List<Frame>? {
        val frames = mutableListOf<Frame>()
        var offset = 0
        while (offset < plain.size) {
            if (plain.size - offset < FRAME_HEADER_SIZE) return null
            val buffer = ByteBuffer.wrap(plain, offset, FRAME_HEADER_SIZE)
            val seq = buffer.int
            val ack = buffer.int
            val length = buffer.int
            offset += FRAME_HEADER_SIZE
            if (length < 0 || length > plain.size - offset) return null
            frames += Frame(seq, ack, plain.copyOfRange(offset, offset + length))
            offset += length
        }
        return frames
    }

    private fun sealOffset(): Int = if (outgoingCall) OUTGOING_OFFSET else INCOMING_OFFSET

    private fun openOffset(): Int = if (outgoingCall) INCOMING_OFFSET else OUTGOING_OFFSET

    private fun encrypt(plain: ByteArray): ByteArray {
        val x = sealOffset()
        val msgKey = sha256(key.copyOfRange(88 + x, 88 + x + 32), plain).copyOfRange(8, 24)
        val (aesKey, aesIv) = deriveAes(msgKey, x)
        val cipher = Cipher.getInstance("AES/CTR/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(aesKey, "AES"), IvParameterSpec(aesIv))
        return msgKey + cipher.doFinal(plain)
    }

    private fun decrypt(packet: ByteArray): ByteArray? {
        if (packet.size < MSG_KEY_SIZE + FRAME_HEADER_SIZE) return null
        val x = openOffset()
        val msgKey = packet.copyOfRange(0, MSG_KEY_SIZE)
        val (aesKey, aesIv) = deriveAes(msgKey, x)
        val cipher = Cipher.getInstance("AES/CTR/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(aesKey, "AES"), IvParameterSpec(aesIv))
        val plain = cipher.doFinal(packet, MSG_KEY_SIZE, packet.size - MSG_KEY_SIZE)
        val expected = sha256(key.copyOfRange(88 + x, 88 + x + 32), plain).copyOfRange(8, 24)
        if (!MessageDigest.isEqual(msgKey, expected)) return null
        return plain
    }

    private fun deriveAes(msgKey: ByteArray, x: Int): Pair<ByteArray, ByteArray> {
        val shaA = sha256(msgKey, key.copyOfRange(x, x + 36))
        val shaB = sha256(key.copyOfRange(40 + x, 40 + x + 36), msgKey)
        val aesKey = shaA.copyOfRange(0, 8) + shaB.copyOfRange(8, 24) + shaA.copyOfRange(24, 32)
        val aesIv = shaB.copyOfRange(0, 4) + shaA.copyOfRange(8, 16) + shaB.copyOfRange(24, 28)
        return aesKey to aesIv
    }

    private fun sha256(vararg parts: ByteArray): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        parts.forEach { digest.update(it) }
        return digest.digest()
    }

    companion object {
        const val KEY_SIZE = 256
        const val MSG_KEY_SIZE = 16
        const val OUTGOING_OFFSET = 128
        const val INCOMING_OFFSET = 136
        const val REPLAY_WINDOW = 64
        const val MAX_SEQ = 1 shl 30
        const val MAX_PENDING_MESSAGES = 256
        private const val FRAME_HEADER_SIZE = 12
        private val EMPTY = ByteArray(0)
    }
}
