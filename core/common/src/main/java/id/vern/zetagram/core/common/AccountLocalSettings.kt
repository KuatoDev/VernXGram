package id.vern.zetagram.core.common

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.security.MessageDigest
import java.security.SecureRandom
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Local account options that have no server counterpart: the global passcode
 * lock, scheduled night mode, in-app language, the in-app browser switch and
 * the data/animation toggles. Only a salted PBKDF2 hash of the passcode is
 * stored, never the passcode itself.
 */
object AccountLocalSettings {
    data class State(
        val hasPasscode: Boolean = false,
        val unlocked: Boolean = true,
        val autoLockMinutes: Int = 0,
        val fingerprintUnlock: Boolean = true,
        val screenshotBlock: Boolean = false,
        val incognitoKeyboard: Boolean = false,
        val animations: Boolean = true,
        val largeEmoji: Boolean = true,
        val saveToGallery: Boolean = false,
        val downloadFolder: String = "",
        val keepMediaDays: Int = 0,
        val callDataUsage: String = "default",
        val streaming: Boolean = true,
        val languageTag: String = "",
        val nightSchedule: Boolean = false,
        val nightStartMinutes: Int = 22 * 60,
        val nightEndMinutes: Int = 7 * 60,
        val inAppBrowser: Boolean = true,
        /** Device-local mirror of saved themes; the server catalog carries no saved flag. */
        val savedThemeIds: Set<Long> = emptySet(),
    )

    sealed interface VerifyResult {
        data object Success : VerifyResult
        data object WrongPasscode : VerifyResult
        data class LockedOut(val remainingMs: Long) : VerifyResult
        data object NoPasscode : VerifyResult
    }

    private const val PREFS = "account_local"
    private const val ITERATIONS = 120_000
    private const val MAX_FAILED = 5
    private const val LOCKOUT_MS = 30_000L
    const val MIN_PASSCODE_LENGTH = 4

    private val mutable = MutableStateFlow(State())
    val state: StateFlow<State> = mutable.asStateFlow()

    @Volatile
    private var prefs: SharedPreferences? = null

    @Volatile
    private var backgroundedAtMs: Long = 0L

    fun install(context: Context) {
        MediaExport.install(context)
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = store
        val hasPasscode = store.getString("passcode_hash", null) != null
        mutable.value = State(
            hasPasscode = hasPasscode,
            unlocked = !hasPasscode,
            autoLockMinutes = store.getInt("auto_lock_minutes", 0),
            fingerprintUnlock = store.getBoolean("fingerprint_unlock", true),
            screenshotBlock = store.getBoolean("screenshot_block", false),
            incognitoKeyboard = store.getBoolean("incognito_keyboard", false),
            animations = store.getBoolean("animations", true),
            largeEmoji = store.getBoolean("large_emoji", true),
            saveToGallery = store.getBoolean("save_to_gallery", false),
            downloadFolder = store.getString("download_folder", "").orEmpty(),
            keepMediaDays = store.getInt("keep_media_days", 0),
            callDataUsage = store.getString("call_data_usage", "default") ?: "default",
            streaming = store.getBoolean("streaming", true),
            languageTag = store.getString("language_tag", "").orEmpty(),
            nightSchedule = store.getBoolean("night_schedule", false),
            nightStartMinutes = store.getInt("night_start", 22 * 60),
            nightEndMinutes = store.getInt("night_end", 7 * 60),
            inAppBrowser = store.getBoolean("in_app_browser", true),
            savedThemeIds = store.getStringSet("saved_theme_ids", emptySet())
                .orEmpty().mapNotNull { it.toLongOrNull() }.toSet(),
        )
    }

    private fun store(context: Context?): SharedPreferences? {
        if (prefs == null && context != null) install(context)
        return prefs
    }

    fun languageTag(context: Context): String = store(context)?.getString("language_tag", "").orEmpty()

    /** Blocking (PBKDF2): call off the main thread. */
    fun setPasscode(passcode: CharArray): Boolean {
        val store = prefs ?: return false
        if (passcode.size < MIN_PASSCODE_LENGTH) return false
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = chatLockHash(passcode, salt, ITERATIONS)
        store.edit(commit = true) {
            putString("passcode_salt", salt.toHex())
            putString("passcode_hash", hash.toHex())
            putInt("passcode_iterations", ITERATIONS)
            remove("passcode_failed")
            remove("passcode_lockout_until")
        }
        mutable.update { it.copy(hasPasscode = true, unlocked = true) }
        return true
    }

    fun clearPasscode() {
        prefs?.edit(commit = true) {
            remove("passcode_salt")
            remove("passcode_hash")
            remove("passcode_iterations")
            remove("passcode_failed")
            remove("passcode_lockout_until")
        }
        mutable.update { it.copy(hasPasscode = false, unlocked = true) }
    }

    /** Blocking (PBKDF2): call off the main thread. */
    fun verifyPasscode(passcode: CharArray): VerifyResult {
        val store = prefs ?: return VerifyResult.NoPasscode
        val expected = store.getString("passcode_hash", null)?.hexToBytes()
            ?: return VerifyResult.NoPasscode
        val salt = store.getString("passcode_salt", null)?.hexToBytes()
            ?: return VerifyResult.NoPasscode
        val now = System.currentTimeMillis()
        val lockoutUntil = store.getLong("passcode_lockout_until", 0L)
        if (now < lockoutUntil) return VerifyResult.LockedOut(lockoutUntil - now)
        val actual = chatLockHash(
            passcode,
            salt,
            store.getInt("passcode_iterations", ITERATIONS),
        )
        if (MessageDigest.isEqual(expected, actual)) {
            store.edit { remove("passcode_failed"); remove("passcode_lockout_until") }
            mutable.update { it.copy(unlocked = true) }
            return VerifyResult.Success
        }
        val failed = store.getInt("passcode_failed", 0) + 1
        if (failed >= MAX_FAILED) {
            store.edit(commit = true) {
                putInt("passcode_failed", 0)
                putLong("passcode_lockout_until", now + LOCKOUT_MS)
            }
            return VerifyResult.LockedOut(LOCKOUT_MS)
        }
        store.edit { putInt("passcode_failed", failed) }
        return VerifyResult.WrongPasscode
    }

    /** The device credential (fingerprint / PIN / pattern) was confirmed. */
    fun unlockWithDeviceCredential() {
        if (!mutable.value.hasPasscode) return
        prefs?.edit { remove("passcode_failed"); remove("passcode_lockout_until") }
        mutable.update { it.copy(unlocked = true) }
    }

    fun lockNow() {
        if (mutable.value.hasPasscode) mutable.update { it.copy(unlocked = false) }
    }

    fun onBackground() {
        backgroundedAtMs = System.currentTimeMillis()
        if (mutable.value.autoLockMinutes == 0) lockNow()
    }

    fun onForeground() {
        val minutes = mutable.value.autoLockMinutes
        if (minutes > 0 && backgroundedAtMs > 0L &&
            System.currentTimeMillis() - backgroundedAtMs >= minutes * 60_000L
        ) {
            lockNow()
        }
        backgroundedAtMs = 0L
    }

    fun setAutoLockMinutes(minutes: Int) = update("auto_lock_minutes", minutes) {
        it.copy(autoLockMinutes = minutes)
    }

    fun setFingerprintUnlock(enabled: Boolean) = update("fingerprint_unlock", enabled) {
        it.copy(fingerprintUnlock = enabled)
    }

    fun setScreenshotBlock(enabled: Boolean) = update("screenshot_block", enabled) {
        it.copy(screenshotBlock = enabled)
    }

    fun setIncognitoKeyboard(enabled: Boolean) = update("incognito_keyboard", enabled) {
        it.copy(incognitoKeyboard = enabled)
    }

    fun setAnimations(enabled: Boolean) = update("animations", enabled) {
        it.copy(animations = enabled)
    }

    fun setLargeEmoji(enabled: Boolean) = update("large_emoji", enabled) {
        it.copy(largeEmoji = enabled)
    }

    fun setSaveToGallery(enabled: Boolean) = update("save_to_gallery", enabled) {
        it.copy(saveToGallery = enabled)
    }

    fun setDownloadFolder(folder: String) = update("download_folder", folder) {
        it.copy(downloadFolder = folder)
    }

    fun setKeepMediaDays(days: Int) = update("keep_media_days", days) {
        it.copy(keepMediaDays = days)
    }

    fun setCallDataUsage(value: String) = update("call_data_usage", value) {
        it.copy(callDataUsage = value)
    }

    fun setStreaming(enabled: Boolean) = update("streaming", enabled) {
        it.copy(streaming = enabled)
    }

    fun setLanguageTag(tag: String) = update("language_tag", tag) {
        it.copy(languageTag = tag)
    }

    fun setNightSchedule(enabled: Boolean, startMinutes: Int, endMinutes: Int) {
        prefs?.edit {
            putBoolean("night_schedule", enabled)
            putInt("night_start", startMinutes)
            putInt("night_end", endMinutes)
        }
        mutable.update {
            it.copy(
                nightSchedule = enabled,
                nightStartMinutes = startMinutes,
                nightEndMinutes = endMinutes,
            )
        }
    }

    fun setInAppBrowser(enabled: Boolean) = update("in_app_browser", enabled) {
        it.copy(inAppBrowser = enabled)
    }

    /** Records a server-confirmed theme save/unsave in the device-local mirror. */
    fun setThemeSaved(themeId: Long, saved: Boolean) {
        val ids = if (saved) {
            mutable.value.savedThemeIds + themeId
        } else {
            mutable.value.savedThemeIds - themeId
        }
        prefs?.edit { putStringSet("saved_theme_ids", ids.map { it.toString() }.toSet()) }
        mutable.update { it.copy(savedThemeIds = ids) }
    }

    /** True while this window must stay FLAG_SECURE for account-local reasons. */
    fun requiresSecureWindow(): Boolean {
        val state = mutable.value
        return state.screenshotBlock || (state.hasPasscode && !state.unlocked)
    }

    /** True when [minuteOfDay] falls inside the scheduled night window. */
    fun isScheduledNight(minuteOfDay: Int): Boolean {
        val state = mutable.value
        if (!state.nightSchedule) return false
        val start = state.nightStartMinutes
        val end = state.nightEndMinutes
        return if (start <= end) {
            minuteOfDay in start until end
        } else {
            minuteOfDay >= start || minuteOfDay < end
        }
    }

    private fun update(key: String, value: Boolean, change: (State) -> State) {
        prefs?.edit { putBoolean(key, value) }
        mutable.update(change)
    }

    private fun update(key: String, value: Int, change: (State) -> State) {
        prefs?.edit { putInt(key, value) }
        mutable.update(change)
    }

    private fun update(key: String, value: String, change: (State) -> State) {
        prefs?.edit { putString(key, value) }
        mutable.update(change)
    }
}
