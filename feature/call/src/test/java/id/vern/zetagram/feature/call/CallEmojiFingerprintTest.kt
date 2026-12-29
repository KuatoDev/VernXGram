package id.vern.zetagram.feature.call

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CallEmojiFingerprintTest {
    @Test
    fun tableHas333Entries() {
        assertEquals(333, CallEmojiFingerprint.EMOJIS.size)
    }

    @Test
    fun zeroHashSelectsFirstEmojiFourTimes() {
        val result = CallEmojiFingerprint.emojifyForCall(ByteArray(32))
        assertEquals(List(4) { CallEmojiFingerprint.EMOJIS[0] }, result)
    }

    @Test
    fun topBitOfEachChunkIsCleared() {
        val hash = ByteArray(32) { index -> if (index % 8 == 0) 0x80.toByte() else 0 }
        val result = CallEmojiFingerprint.emojifyForCall(hash)
        assertEquals(List(4) { CallEmojiFingerprint.EMOJIS[0] }, result)
    }

    @Test
    fun emojisAreDeterministicAndKeyDependent() {
        val key = ByteArray(256) { it.toByte() }
        val gA = ByteArray(256) { (255 - it).toByte() }
        val first = CallEmojiFingerprint.emojis(key, gA)
        assertEquals(first, CallEmojiFingerprint.emojis(key, gA))
        assertEquals(4, first.size)
        assertTrue(first.all { it in CallEmojiFingerprint.EMOJIS })
        val otherKey = key.copyOf().also { it[0] = 42 }
        assertTrue(first != CallEmojiFingerprint.emojis(otherKey, gA))
    }

    @Test
    fun emptyKeyOrGaYieldsNoEmoji() {
        assertTrue(CallEmojiFingerprint.emojis(ByteArray(0), ByteArray(256)).isEmpty())
        assertTrue(CallEmojiFingerprint.emojis(ByteArray(256), ByteArray(0)).isEmpty())
    }
}
