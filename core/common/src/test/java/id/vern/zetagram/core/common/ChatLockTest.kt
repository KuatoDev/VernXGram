package id.vern.zetagram.core.common

import java.security.MessageDigest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatLockTest {
    @After
    fun resetVaultState() {
        ChatLock.endCredentialPrompt()
        ChatLock.relock()
        ChatLock.clearPending()
    }

    @Test
    fun pendingUnlockSurvivesTheCredentialPromptStopOnly() {
        ChatLock.requestUnlock(42L)
        ChatLock.beginCredentialPrompt()
        // Showing the system prompt stops the activity and relocks the vault.
        ChatLock.relock()
        assertEquals(ChatLock.Pending.Chat(42L), ChatLock.state.value.pending)
        assertFalse(ChatLock.state.value.sessionUnlocked)
        ChatLock.endCredentialPrompt()
        // A real backgrounding after the prompt cancels the pending unlock.
        ChatLock.relock()
        assertNull(ChatLock.state.value.pending)
    }

    @Test
    fun profileUnlockIsPendingAsAProfile() {
        ChatLock.requestProfileUnlock(43L)
        assertEquals(ChatLock.Pending.Profile(43L), ChatLock.state.value.pending)
    }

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
