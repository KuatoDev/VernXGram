package id.vern.zetagram.push

import android.content.Context
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.installations.FirebaseInstallations
import com.google.firebase.installations.FirebaseInstallationsException
import com.google.firebase.messaging.FirebaseMessaging
import id.vern.zetagram.core.common.push.FcmInstallationsException
import id.vern.zetagram.core.common.push.fcmErrorDetail
import id.vern.zetagram.core.common.push.fcmInstallationsStatus
import id.vern.zetagram.core.common.push.fcmTokenAttemptStatus
import id.vern.zetagram.core.common.push.fcmTokenFailureStatus
import id.vern.zetagram.core.common.push.fcmTokenFetchBlockedForMs
import id.vern.zetagram.core.common.push.isFirebaseInstallationsAuthError
import id.vern.zetagram.core.common.push.isTransientFcmTokenError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.Collections
import java.util.concurrent.TimeoutException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TOKEN_ATTEMPTS = 2
private const val TOKEN_ATTEMPT_TIMEOUT_MS = 15_000L
private const val TASK_SETTLE_TIMEOUT_MS = 15_000L
private const val TOKEN_RETRY_BACKOFF_MS = 4_000L
private const val PREFS_NAME = "fcm_transport"
private const val KEY_LAST_INSTALLATIONS_FAILURE_MS = "last_installations_failure_ms"
private const val KEY_LAST_INSTALLATIONS_FAILURE = "last_installations_failure"
private const val KEY_LAST_INSTALLATIONS_DELETE_MS = "last_installations_delete_ms"

/** FCM access for the full flavor; the foss flavor ships a stub with the same API. */
internal object FcmTransport {
    fun playServicesAvailable(context: Context): Boolean =
        GoogleApiAvailability
            .getInstance()
            .isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS

    fun firebaseConfigured(context: Context): Boolean =
        runCatching { hasDefaultFirebaseApp(context) }.getOrDefault(false)

    // FirebaseMessaging and FirebaseInstallations use the default app, so
    // a differently named FirebaseApp alone never counts as started.
    private fun hasDefaultFirebaseApp(context: Context): Boolean =
        FirebaseApp.getApps(context).any { it.name == FirebaseApp.DEFAULT_APP_NAME }

    /**
     * Tries to start Firebase now, instead of only checking whether some
     * provider already started it. Returns null when Firebase is running,
     * or a plain-language sentence naming why the start failed. The
     * Automatic plan is decided from this result, so a Firebase that was
     * merely not started yet no longer diverts the plan to UnifiedPush.
     */
    fun tryInitializeFirebase(context: Context): String? =
        try {
            ensureFirebaseInitialized(context)
            null
        } catch (failure: Exception) {
            val reason = failure.message?.takeIf { it.isNotBlank() }
                ?: failure.javaClass.simpleName
            "Firebase gagal dimulai: $reason"
        }

    // One Firebase installation and one FCM token serve every account, but
    // each account has its own PushCoordinator. Token fetches run one at a
    // time process-wide so coordinators cannot queue parallel Firebase
    // requests against the same installation.
    private val fetchMutex = Mutex()

    // Held only around field access, never across a suspension.
    private val stateLock = Any()

    @Volatile
    private var currentToken: String? = null

    @Volatile
    private var fetchInProgress = false

    // A token Firebase delivered while a fetch runs is newer than the
    // fetch result, so the fetch returns it instead of overwriting it.
    @Volatile
    private var externalTokenDuringFetch = false

    /**
     * Stores a token delivered outside [fetchToken] (onNewToken /
     * auto-init) the moment Firebase delivers it, including while a
     * fetch runs, so the coordinator registers it instead of dropping
     * it. Returns false only for a blank token.
     */
    fun captureExternalToken(context: Context, token: String): Boolean {
        if (token.isBlank()) return false
        synchronized(stateLock) {
            currentToken = token
            if (fetchInProgress) externalTokenDuringFetch = true
        }
        // A token Firebase just delivered proves Installations answers
        // again, so the failure pause opens here and in preferences:
        // clearing memory alone would let the recorded failure revive
        // the pause after process death.
        clearInstallationsFailure(context)
        return true
    }

    /** Whether [token] is still the newest token Firebase delivered. */
    fun isTokenCurrent(token: String): Boolean =
        token.isNotBlank() && token == currentToken

    /**
     * Milliseconds an automatic fetch must still wait out the pause. The
     * pause runs from the later of the last recorded Installations
     * failure and the last recorded installation delete, so an automatic
     * fetch after a delete waits even when the process died or the run
     * was cancelled before a final failure could be recorded.
     */
    fun installationsCooldownRemainingMs(context: Context): Long =
        fcmTokenFetchBlockedForMs(
            lastInstallationsPauseAt(context),
            System.currentTimeMillis(),
        )

    // Tasks that outlived their attempt timeout. A GMS Task cannot be
    // cancelled, so a timed-out token task keeps running; the next fetch
    // waits for it to settle before asking again instead of stacking a
    // second request on the same installation.
    private val pendingTasks: MutableList<Task<*>> =
        Collections.synchronizedList(mutableListOf())

    /**
     * Returns the FCM registration token or throws the real failure,
     * reporting every attempt and every recovery step through [onStatus]
     * as it starts and as it fails, in plain words.
     *
     * Automatic fetches only ever ask Messaging for the token, with one
     * plain retry. They never force-refresh the Installations auth token
     * and never delete the installation.
     *
     * One manual Retry ([manualRetry]) whose last plain retry still ends
     * in FIS_AUTH_ERROR may run one bounded recovery, each step once and
     * named in the status: force-refresh the Installations auth token,
     * ask Messaging for the token once, and only if that still answers
     * FIS_AUTH_ERROR delete the installation once, wait for the old
     * Firebase tasks to settle, then ask Messaging for the token one
     * last time. There is no loop. The delete moment and the refusal
     * detail behind it are recorded in preferences before the delete
     * runs, and [installationsCooldownRemainingMs] reads that record:
     * automatic fetches after a delete still never delete, and they wait
     * out the pause from the delete moment before asking Firebase
     * anything again, even if this run is cancelled or the process dies
     * before a final failure is recorded.
     *
     * A final Installations failure records a persisted pause: later
     * automatic fetches (startup, hourly renew, another account) fail
     * named without touching Firebase until the pause elapses, so the
     * installation is left alone long enough to stabilize, and the
     * coordinator asks again once it elapses. A manual Retry may ask
     * once inside the pause. A token delivered by auto-init during the
     * pause or during the fetch still registers through
     * [captureExternalToken].
     */
    suspend fun fetchToken(
        context: Context,
        manualRetry: Boolean = false,
        onStatus: (String) -> Unit = {},
    ): String =
        fetchMutex.withLock {
            synchronized(stateLock) {
                fetchInProgress = true
                externalTokenDuringFetch = false
            }
            try {
                fetchTokenLocked(context, manualRetry, onStatus)
            } finally {
                synchronized(stateLock) { fetchInProgress = false }
            }
        }

    private suspend fun fetchTokenLocked(
        context: Context,
        manualRetry: Boolean,
        onStatus: (String) -> Unit,
    ): String {
        val blockedForMs = installationsCooldownRemainingMs(context)
        if (blockedForMs > 0L && !manualRetry) {
            throw IOException(
                "Firebase Installations sedang jeda " +
                    "${(blockedForMs + 999L) / 1_000L} detik sesudah " +
                    lastInstallationsFailure(context) +
                    "; belum meminta lagi ke Firebase",
            )
        }
        ensureFirebaseInitialized(context)
        val messaging = FirebaseMessaging.getInstance()
        // A persisted auto-init opt-out would stop token generation entirely;
        // this app has no such setting, so token fetch always re-enables it.
        if (!messaging.isAutoInitEnabled) messaging.isAutoInitEnabled = true
        var attempt = 0
        while (true) {
            attempt++
            onStatus(fcmTokenAttemptStatus(attempt, TOKEN_ATTEMPTS))
            val error =
                try {
                    return acceptToken(context, requestTokenOnce(messaging))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    failure
                }
            onStatus(fcmTokenAttemptStatus(attempt, TOKEN_ATTEMPTS, error))
            externalToken()?.let { return it }
            val plainRetryExhausted = attempt >= TOKEN_ATTEMPTS
            if (plainRetryExhausted && manualRetry &&
                isFirebaseInstallationsAuthError(error)
            ) {
                return try {
                    recoverInstallationsOnce(context, messaging, error, onStatus)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (recoveryFailure: Exception) {
                    externalToken()?.let { return it }
                    if (isInstallationsFailure(recoveryFailure)) {
                        recordInstallationsFailure(context, recoveryFailure)
                    }
                    throw recoveryFailure
                }
            }
            if (plainRetryExhausted || !isTransientFcmTokenError(error)) {
                if (isInstallationsFailure(error)) {
                    recordInstallationsFailure(context, error)
                }
                throw error
            }
            delay(TOKEN_RETRY_BACKOFF_MS)
        }
    }

    /**
     * The one bounded recovery a manual Retry may run after its last
     * plain retry still ended in FIS_AUTH_ERROR. Every step runs at most
     * once and is named in the status before it runs and when it fails.
     * The Installations status seen along the way is attached to the
     * final failure, so the last status never stops at a bare
     * FIS_AUTH_ERROR when Firebase did give a reason behind it.
     */
    private suspend fun recoverInstallationsOnce(
        context: Context,
        messaging: FirebaseMessaging,
        plainError: Exception,
        onStatus: (String) -> Unit,
    ): String {
        val installations = FirebaseInstallations.getInstance()
        var installationsDetail: Exception? =
            plainError.takeIf { fcmInstallationsStatus(it) != null }

        onStatus(
            "Pemulihan FCM: token masih ditolak (FIS_AUTH_ERROR), " +
                "memperbarui izin Firebase Installations sekali",
        )
        try {
            awaitStep("memperbarui izin Firebase Installations") { installations.getToken(true) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            onStatus(
                "Pemulihan FCM: memperbarui izin Firebase Installations gagal: " +
                    fcmErrorDetail(failure),
            )
            externalToken()?.let { return it }
            if (!isFirebaseInstallationsAuthError(failure)) {
                // The refresh itself was refused for a named reason that
                // deleting would only add requests against. Stop named.
                throw withInstallationsDetail(failure, installationsDetail)
            }
            if (fcmInstallationsStatus(failure) != null) installationsDetail = failure
        }

        onStatus(
            "Pemulihan FCM: meminta token FCM sekali sesudah izin diperbarui",
        )
        val tokenError =
            try {
                return acceptToken(context, requestTokenOnce(messaging))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                failure
            }
        onStatus(
            "Pemulihan FCM: meminta token FCM sesudah izin diperbarui gagal: " +
                fcmErrorDetail(tokenError),
        )
        externalToken()?.let { return it }
        if (!isFirebaseInstallationsAuthError(tokenError)) {
            throw withInstallationsDetail(tokenError, installationsDetail)
        }
        if (fcmInstallationsStatus(tokenError) != null) installationsDetail = tokenError

        onStatus(
            "Pemulihan FCM: token masih ditolak (FIS_AUTH_ERROR), " +
                "menghapus installation Firebase sekali",
        )
        recordInstallationsDelete(context, withInstallationsDetail(tokenError, installationsDetail))
        try {
            awaitStep("menghapus installation Firebase") { installations.delete() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            onStatus(
                "Pemulihan FCM: menghapus installation Firebase gagal: " +
                    fcmErrorDetail(failure),
            )
            externalToken()?.let { return it }
            if (fcmInstallationsStatus(failure) != null) installationsDetail = failure
        }

        onStatus(
            "Pemulihan FCM: menunggu tugas Firebase lama selesai, " +
                "lalu meminta token FCM satu kali terakhir",
        )
        return try {
            acceptToken(context, requestTokenOnce(messaging))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            val finalFailure = withInstallationsDetail(failure, installationsDetail)
            onStatus(
                "Pemulihan FCM: meminta token FCM terakhir gagal: " +
                    fcmErrorDetail(finalFailure),
            )
            throw finalFailure
        }
    }

    /** One plain token request: settle old tasks, ask once, never blank. */
    private suspend fun requestTokenOnce(messaging: FirebaseMessaging): String {
        settlePendingTasks()
        val token = awaitStep("meminta token FCM") { messaging.token }
        if (token.isNullOrBlank()) throw IOException("FCM mengembalikan token kosong")
        return token
    }

    /**
     * Stores [token] as current and clears the failure pause, unless a
     * newer token arrived from Firebase while the fetch ran.
     */
    private fun acceptToken(context: Context, token: String): String {
        clearInstallationsFailure(context)
        return synchronized(stateLock) {
            val external = currentToken
            if (externalTokenDuringFetch && !external.isNullOrBlank()) {
                external
            } else {
                currentToken = token
                token
            }
        }
    }

    /** A token Firebase delivered while this fetch ran, if there is one. */
    private fun externalToken(): String? =
        synchronized(stateLock) {
            val external = currentToken
            if (externalTokenDuringFetch && !external.isNullOrBlank()) external else null
        }

    /**
     * Awaits one Firebase task with a bound, normalizing its failure.
     * A timed-out task keeps running and stays tracked, so the next
     * step settles it before asking Firebase anything else.
     */
    private suspend fun <T> awaitStep(stepName: String, start: () -> Task<T>): T? =
        try {
            withTimeout(TOKEN_ATTEMPT_TIMEOUT_MS) { awaitTask(start()) }
        } catch (timeout: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            throw TimeoutException(
                "langkah $stepName tidak selesai dalam " +
                    "${TOKEN_ATTEMPT_TIMEOUT_MS / 1_000L} detik",
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            throw normalizeError(failure)
        }

    /**
     * Attaches the Installations status seen earlier in the recovery to
     * a final failure that does not carry one, so the last status names
     * the reason behind FIS_AUTH_ERROR instead of stopping at the marker.
     */
    private fun withInstallationsDetail(
        error: Exception,
        detail: Exception?,
    ): Exception {
        if (detail == null || fcmInstallationsStatus(error) != null) return error
        val status = fcmInstallationsStatus(detail) ?: return error
        val detailMessage = generateSequence<Throwable>(detail) { it.cause }
            .filterIsInstance<FcmInstallationsException>()
            .firstOrNull()
            ?.message
            ?: detail.message
            ?: "Firebase Installations gagal ($status)"
        error.addSuppressed(FcmInstallationsException(status, detailMessage))
        return error
    }

    /**
     * Records the delete moment and the refusal detail behind it before
     * the delete runs, committed to preferences so both survive process
     * death mid-delete. [lastInstallationsPauseAt] reads the moment, so
     * the automatic-fetch pause runs from the delete even when no final
     * failure is ever recorded, and the pause status can name the same
     * detail the final status would have shown.
     */
    private fun recordInstallationsDelete(context: Context, error: Exception) {
        val now = System.currentTimeMillis()
        lastInstallationsDeleteAtMs = now
        lastInstallationsFailureDetail = installationsFailureDetail(error)
        runCatching {
            context
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_LAST_INSTALLATIONS_DELETE_MS, now)
                .putString(KEY_LAST_INSTALLATIONS_FAILURE, lastInstallationsFailureDetail)
                .commit()
        }
    }

    /**
     * The detail behind an Installations failure exactly as the final
     * status shows it, minus that status's own opening words: the
     * FIS_AUTH_ERROR marker, the Installations status behind it, and
     * Firebase's original message, or the plain statement that Firebase
     * gave no status. The pause status reuses this, so waiting out the
     * pause never hides the reason.
     */
    private fun installationsFailureDetail(error: Exception): String =
        fcmTokenFailureStatus(error).removePrefix("Token FCM belum bisa didapat: ")

    private fun isInstallationsFailure(error: Exception): Boolean =
        isFirebaseInstallationsAuthError(error) || fcmInstallationsStatus(error) != null

    // Last Installations failure and last installation delete, mirrored
    // in preferences so the pause survives process death: a restart must
    // not restart the request burst for automatic fetches, and a delete
    // whose run was cancelled or whose process died still pauses them.
    // The in-memory copies cover a preferences read/write failure within
    // this process; a successful fetch and a token delivered by auto-init
    // both clear memory and preferences, delete record included, so a
    // proven token never leaves a stale pause behind after a restart.
    @Volatile
    private var lastInstallationsFailureAtMs = 0L

    @Volatile
    private var lastInstallationsDeleteAtMs = 0L

    @Volatile
    private var lastInstallationsFailureDetail: String? = null

    @Volatile
    private var gateClearedAtMs = 0L

    /** Later of the recorded failure and delete moments; 0 when cleared. */
    private fun lastInstallationsPauseAt(context: Context): Long {
        val stored =
            runCatching {
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                maxOf(
                    prefs.getLong(KEY_LAST_INSTALLATIONS_FAILURE_MS, 0L),
                    prefs.getLong(KEY_LAST_INSTALLATIONS_DELETE_MS, 0L),
                )
            }.getOrDefault(0L)
        val last = maxOf(stored, lastInstallationsFailureAtMs, lastInstallationsDeleteAtMs)
        return if (gateClearedAtMs >= last) 0L else last
    }

    private fun lastInstallationsFailure(context: Context): String =
        runCatching {
            context
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LAST_INSTALLATIONS_FAILURE, null)
        }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: lastInstallationsFailureDetail?.takeIf { it.isNotBlank() }
            ?: "kegagalan Firebase Installations"

    private fun recordInstallationsFailure(context: Context, error: Exception) {
        val now = System.currentTimeMillis()
        lastInstallationsFailureAtMs = now
        val detail = installationsFailureDetail(error)
        lastInstallationsFailureDetail = detail
        runCatching {
            context
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_LAST_INSTALLATIONS_FAILURE_MS, now)
                .putString(KEY_LAST_INSTALLATIONS_FAILURE, detail)
                // commit, not apply: the pause and its reason must both
                // survive the process dying right after this failure.
                .commit()
        }
    }

    private fun clearInstallationsFailure(context: Context) {
        gateClearedAtMs = System.currentTimeMillis()
        lastInstallationsFailureAtMs = 0L
        lastInstallationsDeleteAtMs = 0L
        lastInstallationsFailureDetail = null
        runCatching {
            context
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_LAST_INSTALLATIONS_FAILURE_MS)
                .remove(KEY_LAST_INSTALLATIONS_FAILURE)
                .remove(KEY_LAST_INSTALLATIONS_DELETE_MS)
                // commit, not apply: the pause must stay open even if
                // the process dies right after the token arrives.
                .commit()
        }
    }

    /**
     * Waits for tasks that outlived their timeout to finish, bounded by
     * [TASK_SETTLE_TIMEOUT_MS]. The wait can time out; the GMS task itself
     * is never cancelled and stays tracked for the next caller.
     */
    private suspend fun settlePendingTasks() {
        while (true) {
            val pending =
                synchronized(pendingTasks) {
                    pendingTasks.removeAll { it.isComplete }
                    pendingTasks.toList()
                }
            if (pending.isEmpty()) return
            settleTasks(pending, TASK_SETTLE_TIMEOUT_MS)
        }
    }

    /** Bounded wait for [tasks] to complete; the tasks themselves are never cancelled. */
    internal suspend fun settleTasks(tasks: List<Task<*>>, timeoutMs: Long) {
        val settled =
            withTimeoutOrNull(timeoutMs) {
                tasks.forEach { task ->
                    if (!task.isComplete) {
                        suspendCancellableCoroutine<Unit> { cont ->
                            task.addOnCompleteListener {
                                if (cont.isActive) cont.resume(Unit)
                            }
                        }
                    }
                }
                true
            }
        if (settled == null) {
            val waited = if (timeoutMs >= 1_000L) {
                "${timeoutMs / 1_000L} detik"
            } else {
                "$timeoutMs milidetik"
            }
            throw TimeoutException(
                "tugas Firebase lama belum selesai dalam " +
                    "$waited; langkah berikutnya tidak " +
                    "dimulai selagi tugas itu masih bisa selesai di " +
                    "installation yang sama",
            )
        }
    }

    private fun ensureFirebaseInitialized(context: Context) {
        if (hasDefaultFirebaseApp(context)) return
        // FirebaseInitProvider normally runs before Application.onCreate; if it
        // was disabled or removed by manifest merging, initialize explicitly
        // from the google-services resources instead of failing every fetch.
        // A differently named app does not satisfy this: Messaging and
        // Installations read the default app, so only its presence counts
        // as started, before and after the attempt.
        FirebaseApp.initializeApp(context.applicationContext)
        if (!hasDefaultFirebaseApp(context)) {
            throw IllegalStateException(
                "konfigurasi google-services tidak ada atau tidak valid",
            )
        }
    }

    private suspend fun <T> awaitTask(task: Task<T>): T? {
        pendingTasks.add(task)
        return suspendCancellableCoroutine { cont ->
            task.addOnCompleteListener { completed ->
                if (!cont.isActive) return@addOnCompleteListener
                if (completed.isSuccessful) {
                    cont.resume(completed.result)
                } else {
                    cont.resumeWithException(
                        completed.exception
                            ?: IOException("tugas Firebase gagal tanpa keterangan"),
                    )
                }
            }
        }
    }

    /**
     * Normalizes a FirebaseInstallationsException anywhere in the chain to
     * [FcmInstallationsException] carrying its Status enum name, so
     * classification uses the status and no status text ever shows the
     * obfuscated release class name.
     */
    internal fun normalizeError(error: Exception): Exception {
        val chain = mutableListOf<Throwable>()
        val seen = java.util.Collections.newSetFromMap(
            java.util.IdentityHashMap<Throwable, Boolean>(),
        )
        fun visit(entry: Throwable) {
            if (!seen.add(entry)) return
            chain.add(entry)
            entry.cause?.let(::visit)
            entry.suppressed.forEach(::visit)
        }
        visit(error)
        val installationsError =
            chain.filterIsInstance<FirebaseInstallationsException>().firstOrNull()
                ?: return error
        val status = installationsError.status?.name ?: "UNKNOWN"
        val normalized =
            FcmInstallationsException(
                status = status,
                message = installationsError.message
                    ?: "Firebase Installations gagal ($status)",
            )
        // An FIS_AUTH_ERROR marker elsewhere in the chain (for example
        // IOException("FIS_AUTH_ERROR", installationsError)) must survive
        // normalization so the failure is recorded as an Installations
        // failure and the pause applies to it.
        val markerOutsideInstallations =
            chain.any { entry ->
                entry !== installationsError &&
                    "FIS_AUTH_ERROR" in entry.message.orEmpty()
            }
        return if (markerOutsideInstallations) {
            IOException("FIS_AUTH_ERROR", normalized)
        } else {
            normalized
        }
    }
}
