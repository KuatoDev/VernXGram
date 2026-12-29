package id.vern.zetagram.core.common

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Per-chat lock vault: chats the user locked stay hidden from the chat list,
 * search, profiles, storage lists and notifications until the vault password
 * (or the device credential, which the UI checks through the keyguard)
 * unlocks the session.
 *
 * Only a salted PBKDF2 hash of the password is stored, never the password.
 * The unlocked session is in-memory only and ends when the app leaves the
 * foreground ([relock] from the activity) or the process dies.
 */
object ChatLock {
    /** A locked screen someone tried to open; the UI asks for auth, then opens it. */
    sealed interface Pending {
        data class Chat(val chatId: Long) : Pending

        data class Profile(val peerId: Long) : Pending
    }

    data class State(
        val lockedIds: Set<Long> = emptySet(),
        val hasPassword: Boolean = false,
        val sessionUnlocked: Boolean = false,
        val pending: Pending? = null,
        /**
         * The system credential prompt is on screen. Showing it stops the
         * activity, and that stop must not cancel the unlock it belongs to.
         */
        val credentialPromptActive: Boolean = false,
        /** A locked chat is in the navigation stack (reported by the root UI). */
        val lockedChatOnScreen: Boolean = false,
    )

    sealed interface VerifyResult {
        data object Success : VerifyResult
        data object WrongPassword : VerifyResult
        data class LockedOut(val remainingMs: Long) : VerifyResult
        data object NoPassword : VerifyResult
    }

    private const val PREFS = "chat_lock"
    private const val KEY_SALT = "password_salt"
    private const val KEY_HASH = "password_hash"
    private const val KEY_ITERATIONS = "password_iterations"
    private const val KEY_LOCKED_IDS = "locked_chat_ids"
    private const val KEY_FAILED = "failed_attempts"
    private const val KEY_LOCKOUT_UNTIL = "lockout_until"
    private const val ITERATIONS = 120_000
    private const val SALT_BYTES = 16
    private const val MAX_FAILED = 5
    private const val LOCKOUT_MS = 30_000L
    const val MIN_PASSWORD_LENGTH = 4

    private val mutable = MutableStateFlow(State())
    val state: StateFlow<State> = mutable.asStateFlow()

    @Volatile
    private var prefs: SharedPreferences? = null

    fun install(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = store
        mutable.update {
            it.copy(
                lockedIds = store.getStringSet(KEY_LOCKED_IDS, emptySet())
                    .orEmpty().mapNotNull { raw -> raw.toLongOrNull() }.toSet(),
                hasPassword = store.getString(KEY_HASH, null) != null,
            )
        }
    }

    private fun store(context: Context?): SharedPreferences? {
        if (prefs == null && context != null) install(context)
        return prefs
    }

    fun isLocked(chatId: Long): Boolean = chatId in mutable.value.lockedIds

    /** Notification paths may run before the UI installs the vault. */
    fun isLocked(context: Context, chatId: Long): Boolean {
        store(context)
        return isLocked(chatId)
    }

    /** True when opening [chatId] must wait for authentication. */
    fun blocksOpen(chatId: Long): Boolean =
        isLocked(chatId) && !mutable.value.sessionUnlocked

    /**
     * True while the open vault puts locked chats on screen, so the window
     * must stay FLAG_SECURE. Surfaces that toggle that flag for their own
     * content (the media viewer) must not clear it while this holds, even
     * if the flag was absent when they appeared.
     */
    fun requiresSecureWindow(): Boolean =
        (mutable.value.sessionUnlocked && mutable.value.lockedIds.isNotEmpty()) ||
            mutable.value.lockedChatOnScreen

    fun setLockedChatOnScreen(onScreen: Boolean) {
        if (mutable.value.lockedChatOnScreen != onScreen) {
            mutable.update { it.copy(lockedChatOnScreen = onScreen) }
        }
    }

    fun requestUnlock(chatId: Long) {
        mutable.update { it.copy(pending = Pending.Chat(chatId)) }
    }

    fun requestProfileUnlock(peerId: Long) {
        mutable.update { it.copy(pending = Pending.Profile(peerId)) }
    }

    fun clearPending() {
        mutable.update { it.copy(pending = null) }
    }

    fun beginCredentialPrompt() {
        mutable.update { it.copy(credentialPromptActive = true) }
    }

    fun endCredentialPrompt() {
        mutable.update { it.copy(credentialPromptActive = false) }
    }

    /** Sets the vault password. Refused when one already exists. Blocking: call off the main thread. */
    fun setPassword(password: CharArray): Boolean {
        val store = prefs ?: return false
        if (mutable.value.hasPassword || password.size < MIN_PASSWORD_LENGTH) return false
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val hash = chatLockHash(password, salt, ITERATIONS)
        store.edit(commit = true) {
            putString(KEY_SALT, salt.toHex())
            putString(KEY_HASH, hash.toHex())
            putInt(KEY_ITERATIONS, ITERATIONS)
            remove(KEY_FAILED)
            remove(KEY_LOCKOUT_UNTIL)
        }
        mutable.update { it.copy(hasPassword = true, sessionUnlocked = true) }
        return true
    }

    /** Blocking (PBKDF2): call off the main thread. */
    fun verify(password: CharArray): VerifyResult {
        val store = prefs ?: return VerifyResult.NoPassword
        val expected = store.getString(KEY_HASH, null)?.hexToBytes()
            ?: return VerifyResult.NoPassword
        val salt = store.getString(KEY_SALT, null)?.hexToBytes()
            ?: return VerifyResult.NoPassword
        val now = System.currentTimeMillis()
        val lockoutUntil = store.getLong(KEY_LOCKOUT_UNTIL, 0L)
        if (now < lockoutUntil) return VerifyResult.LockedOut(lockoutUntil - now)
        val iterations = store.getInt(KEY_ITERATIONS, ITERATIONS)
        val actual = chatLockHash(password, salt, iterations)
        if (MessageDigest.isEqual(expected, actual)) {
            store.edit { remove(KEY_FAILED); remove(KEY_LOCKOUT_UNTIL) }
            mutable.update { it.copy(sessionUnlocked = true) }
            return VerifyResult.Success
        }
        val failed = store.getInt(KEY_FAILED, 0) + 1
        if (failed >= MAX_FAILED) {
            store.edit(commit = true) {
                putInt(KEY_FAILED, 0)
                putLong(KEY_LOCKOUT_UNTIL, now + LOCKOUT_MS)
            }
            return VerifyResult.LockedOut(LOCKOUT_MS)
        }
        store.edit { putInt(KEY_FAILED, failed) }
        return VerifyResult.WrongPassword
    }

    /** The device credential (fingerprint / PIN / pattern) was confirmed by the keyguard. */
    fun unlockSession() {
        if (!mutable.value.hasPassword) return
        prefs?.edit { remove(KEY_FAILED); remove(KEY_LOCKOUT_UNTIL) }
        mutable.update { it.copy(sessionUnlocked = true) }
    }

    fun relock() {
        mutable.update {
            // The credential prompt stops the activity too; its pending unlock
            // survives that stop and only a real backgrounding cancels it.
            if (it.credentialPromptActive) {
                it.copy(sessionUnlocked = false)
            } else {
                it.copy(sessionUnlocked = false, pending = null)
            }
        }
    }

    fun lockChat(chatId: Long) {
        if (!mutable.value.hasPassword) return
        updateLocked(mutable.value.lockedIds + chatId)
    }

    /** Removing a lock needs an unlocked session, so a locked chat cannot be unhidden silently. */
    fun removeLock(chatId: Long): Boolean {
        if (!mutable.value.sessionUnlocked) return false
        updateLocked(mutable.value.lockedIds - chatId)
        return true
    }

    private fun updateLocked(ids: Set<Long>) {
        prefs?.edit(commit = true) {
            putStringSet(KEY_LOCKED_IDS, ids.map { it.toString() }.toSet())
        }
        mutable.update { it.copy(lockedIds = ids) }
    }
}

internal fun chatLockHash(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
    val spec = PBEKeySpec(password, salt, iterations, 256)
    return try {
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    } finally {
        spec.clearPassword()
    }
}

internal fun ByteArray.toHex(): String =
    joinToString("") { byte -> "%02x".format(byte) }

internal fun String.hexToBytes(): ByteArray? {
    if (length % 2 != 0) return null
    return try {
        ByteArray(length / 2) { index ->
            substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
    } catch (_: NumberFormatException) {
        null
    }
}

/**
 * Single predicate for FLAG_SECURE: screenshot block, passcode lock screen,
 * open chat-lock vault and a locked chat on screen. The activity that owns
 * the window applies it; other surfaces must not clear the flag while this
 * holds.
 */
fun secureWindowRequired(): Boolean =
    AccountLocalSettings.requiresSecureWindow() || ChatLock.requiresSecureWindow()
