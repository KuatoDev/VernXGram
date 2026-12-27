package org.monogram.core.common

import java.security.MessageDigest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatLockTest {
    @Test
    fun hashVerifiesOnlyTheSamePasswordAndSalt() {
        val salt = ByteArray(16) { it.toByte() }
        val hash = chatLockHash("correct horse".toCharArray(), salt, 1_000)
        assertTrue(
            MessageDigest.isEqual(
                hash,
                chatLockHash("correct horse".toCharArray(), salt, 1_000),
            ),
        )
        assertFalse(
            MessageDigest.isEqual(
                hash,
                chatLockHash("wrong horse".toCharArray(), salt, 1_000),
            ),
        )
        assertFalse(
            MessageDigest.isEqual(
                hash,
                chatLockHash("correct horse".toCharArray(), ByteArray(16) { 9 }, 1_000),
            ),
        )
    }

    @Test
    fun hexRoundTripsAndRejectsGarbage() {
        val bytes = byteArrayOf(0, 1, 15, 16, -1, -128)
        assertArrayEquals(bytes, bytes.toHex().hexToBytes()!!)
        assertNull("abc".hexToBytes())
        assertNull("zz".hexToBytes())
    }
}
