package id.vern.zetagram.push

import android.content.Context
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.installations.FirebaseInstallations
import com.google.firebase.installations.FirebaseInstallationsException
import com.google.firebase.messaging.FirebaseMessaging
import id.vern.zetagram.core.common.push.FcmAuthRecovery
import id.vern.zetagram.core.common.push.FcmInstallationsException
import id.vern.zetagram.core.common.push.FcmResetStep
import id.vern.zetagram.core.common.push.FcmTokenResult
import id.vern.zetagram.core.common.push.acceptsExternalFcmToken
import id.vern.zetagram.core.common.push.isFcmTokenCurrent
import id.vern.zetagram.core.common.push.fcmAuthErrorAfterRecentReset
import id.vern.zetagram.core.common.push.fcmAuthRecovery
import id.vern.zetagram.core.common.push.fcmInstallationDeleteAllowed
import id.vern.zetagram.core.common.push.fcmInstallationResetFailureStatus
import id.vern.zetagram.core.common.push.fcmResetStepsRemaining
import id.vern.zetagram.core.common.push.fcmTokenAttemptStatus
import id.vern.zetagram.core.common.push.fcmTokenAuthRefreshStatus
import id.vern.zetagram.core.common.push.fcmTokenResetSkippedStatus
import id.vern.zetagram.core.common.push.fcmTokenResetStatus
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

private const val TOKEN_ATTEMPTS = 4
private const val TOKEN_ATTEMPT_TIMEOUT_MS = 15_000L
private const val TASK_SETTLE_TIMEOUT_MS = 15_000L
// Installations UNAVAILABLE / TOO_MANY_REQUESTS does not clear in 2s;
// retrying that fast only extends the throttling. 4/10/20s still keeps a
// manual Retry inside about half a minute of waiting.
private val TOKEN_RETRY_BACKOFF_MS = longArrayOf(4_000L, 10_000L, 20_000L)
private const val PREFS_NAME = "fcm_transport"
private const val KEY_LAST_INSTALLATION_DELETE_MS = "last_installation_delete_attempt_ms"

/** One failed step of an installation reset, carried into the final status. */
internal data class FcmResetStepFailure(val step: String, val error: Exception)

/** FCM access for the full flavor; the foss flavor ships a stub with the same API. */
internal object FcmTransport {
    fun playServicesAvailable(context: Context): Boolean =
        GoogleApiAvailability
            .getInstance()
            .isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS

    fun firebaseConfigured(context: Context): Boolean =
        runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

    // One Firebase installation and one FCM token serve every account, but
    // each account has its own PushCoordinator with its own registration
    // mutex. Without serializing here, one account's installation reset can
    // land in the middle of another account's token fetch and fail it with
    // FIS_AUTH_ERROR, and two resets can delete each other's fresh
    // installation. Token fetches therefore run one at a time process-wide.
    private val fetchMutex = Mutex()

    // One lock for every generation-state read and mutation below:
    // capture, currency checks, reset start/end, fetch start/end, and the
    // fetch-success snapshot. Without it, captureExternalToken's
    // check-then-act could interleave with a reset starting and bind a
    // pre-reset token to the new generation. The lock is only ever held
    // around field access, never across a suspension.
    private val stateLock = Any()

    // Reset generation guarding tokens delivered outside fetchToken
    // (onNewToken / auto-init). A token born before or during a reset is
    // bound to the deleted installation and must not register as current:
    // external tokens are refused while a fetch or reset runs, the token
    // known before the reset stays refused afterwards, and a generation
    // captured before a reset no longer validates after it. Refused tokens
    // make the coordinator re-run its fetch, which registers the
    // authoritative token instead.
    @Volatile
    private var resetGeneration = 0L

    @Volatile
    private var resetInProgress = false

    @Volatile
    private var fetchInProgress = false

    @Volatile
    private var currentToken: String? = null

    @Volatile
    private var staleToken: String? = null

    /**
     * Binds a token delivered outside [fetchToken] to the reset generation
     * at the moment Firebase delivers it (onNewToken entry, before any
     * blocking or coroutine processing), returning that generation, or null
     * when the token may predate the current installation and must not
     * register directly.
     */
    fun captureExternalToken(token: String): Long? =
        synchronized(stateLock) {
            if (
                !acceptsExternalFcmToken(
                    token = token,
                    staleToken = staleToken,
                    currentToken = currentToken,
                    resetGeneration = resetGeneration,
                    resetInProgress = resetInProgress,
                    fetchInProgress = fetchInProgress,
                )
            ) {
                null
            } else {
                currentToken = token
                resetGeneration
            }
        }

    /** Re-validates a generation-bound token right before and after registration. */
    fun isTokenCurrent(token: String, generation: Long): Boolean =
        synchronized(stateLock) {
            isFcmTokenCurrent(
                token = token,
                capturedGeneration = generation,
                resetGeneration = resetGeneration,
                resetInProgress = resetInProgress,
                currentToken = currentToken,
                staleToken = staleToken,
            )
        }

    // Tasks that outlived their attempt timeout. A GMS Task cannot be
    // cancelled, so a timed-out delete installation / delete token /
    // refresh keeps running and could land after the next step and delete
    // the fresh installation or token. Every task started here is tracked
    // and the next step waits for pending tasks to settle before it runs;
    // nothing here claims the old task was cancelled.
    private val pendingTasks: MutableList<Task<*>> =
        Collections.synchronizedList(mutableListOf())

    /**
     * Returns the FCM registration token or throws the real failure, reporting
     * every attempt through [onStatus] as it starts and as it fails, so a
     * multi-attempt fetch never sits on a frozen "fetching" status. Only
     * transient Play services errors and transient Installations statuses
     * (UNAVAILABLE, TOO_MANY_REQUESTS) retry with backoff; BAD_CONFIG stops
     * named. FIS_AUTH_ERROR gets one installation reset per fetch, and an
     * installation delete attempt starts a cooldown during which later
     * fetches do not delete again. A FIS_AUTH_ERROR after the reset (the
     * cooldown case included) force-refreshes the replacement
     * installation's auth token once and clears the FCM token, because
     * asking Messaging again with the same rejected auth token fails
     * identically; a further FIS_AUTH_ERROR retries the token fetch after
     * backoff inside the attempt budget instead of giving up on the first
     * post-reset attempt. A reset
     * with any failed step is incomplete: its failures are carried into
     * the attempt status, the token is not asked again until the remaining
     * steps complete (a failed delete token leaves the pre-reset token
     * cached), and only the failed steps retry inside the same attempt
     * budget, never a step that already succeeded.
     */
    suspend fun fetchToken(context: Context, onStatus: (String) -> Unit = {}): FcmTokenResult =
        fetchMutex.withLock {
            synchronized(stateLock) { fetchInProgress = true }
            try {
                fetchTokenLocked(context, onStatus)
            } finally {
                synchronized(stateLock) { fetchInProgress = false }
            }
        }

    private suspend fun fetchTokenLocked(context: Context, onStatus: (String) -> Unit): FcmTokenResult {
        ensureFirebaseInitialized(context)
        val messaging = FirebaseMessaging.getInstance()
        val installations = FirebaseInstallations.getInstance()
        // A persisted auto-init opt-out would stop token generation entirely;
        // this app has no such setting, so token fetch always re-enables it.
        if (!messaging.isAutoInitEnabled) messaging.isAutoInitEnabled = true
        var attempt = 0
        var resetStarted = false
        var installationResetDone = false
        var resetPending = false
        var installationDeleted = false
        var tokenDeleted = false
        var deleteSkippedForCooldown: Boolean? = null
        var authRefreshPending = false
        var authRefreshDone = false
        var authRefreshed = false

        // Runs the reset steps that have not succeeded yet in this fetch.
        // Order matters: delete the installation first (deleting the FCM
        // token first authenticates with the auth token that was just
        // rejected and can re-register the stale installation), then delete
        // the FCM token, clearing Messaging's cached token and any
        // in-flight token task started before the reset, so the retry
        // cannot return a token bound to the deleted installation.
        //
        // There is deliberately no getToken(true) proof step between them.
        // After a successful delete the old installation is already gone
        // and messaging.token registers a fresh one through the SDK's own
        // path; forcing an auth-token refresh first adds one more
        // Installations request, and when that request answered
        // UNAVAILABLE the old code refused to ask for the token at all and
        // re-ran the whole reset, deleting the fresh installation the
        // failed refresh may just have created. The getToken(true) in the
        // auth-refresh recovery is a different step: it runs only after a
        // completed reset still answered FIS_AUTH_ERROR, when the cached
        // auth token itself is the rejected piece. A succeeded step
        // therefore never runs again in this fetch: a failed delete token retries
        // only the delete token, a failed delete installation only the
        // delete. Every failure is reported through [onStatus] as it
        // happens and returned to the caller; before each step, tasks left
        // running by an earlier timeout must settle, so a late delete
        // cannot remove what this reset just created.
        suspend fun executeResetSteps(
            authRefresh: Boolean = false,
        ): List<FcmResetStepFailure> {
            if (!resetStarted) {
                resetStarted = true
                synchronized(stateLock) {
                    resetGeneration++
                    // Keep the older stale token when no current token is
                    // known: a reset after a failed fetch must not forget
                    // the pre-reset token it still has to refuse.
                    staleToken = currentToken ?: staleToken
                    currentToken = null
                }
            }
            synchronized(stateLock) { resetInProgress = true }
            try {
                val failures = mutableListOf<FcmResetStepFailure>()
                val steps =
                    fcmResetStepsRemaining(
                        installationDeleted = installationDeleted,
                        tokenDeleted = tokenDeleted,
                        deleteAllowed = deleteSkippedForCooldown != true,
                        authRefreshPending = authRefresh,
                        authRefreshed = authRefreshed,
                    )
                for (step in steps) {
                    val label =
                        when (step) {
                            FcmResetStep.DeleteInstallation -> "delete Firebase installation"
                            FcmResetStep.RefreshAuthToken ->
                                "refresh Firebase installation auth token"
                            FcmResetStep.DeleteToken -> "delete FCM token"
                        }
                    if (step == FcmResetStep.DeleteInstallation) {
                        // Record the attempt before it runs: even if it
                        // fails UNAVAILABLE or the process dies mid-delete,
                        // the next fetch must not delete again at once.
                        recordInstallationDeleteAttempt(context)
                    }
                    val failure =
                        try {
                            settlePendingTasks()
                            withTimeout(TOKEN_ATTEMPT_TIMEOUT_MS) {
                                when (step) {
                                    FcmResetStep.DeleteInstallation ->
                                        awaitTask(installations.delete())
                                    FcmResetStep.RefreshAuthToken ->
                                        awaitTask(installations.getToken(true))
                                    FcmResetStep.DeleteToken ->
                                        awaitTask(messaging.deleteToken())
                                }
                            }
                            null
                        } catch (timeout: TimeoutCancellationException) {
                            currentCoroutineContext().ensureActive()
                            TimeoutException(
                                "$label did not complete within ${TOKEN_ATTEMPT_TIMEOUT_MS}ms",
                            )
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            normalizeError(error)
                        }
                    if (failure == null) {
                        when (step) {
                            FcmResetStep.DeleteInstallation ->
                                installationDeleted = true
                            FcmResetStep.RefreshAuthToken -> authRefreshed = true
                            FcmResetStep.DeleteToken -> tokenDeleted = true
                        }
                    } else {
                        failures.add(FcmResetStepFailure(label, failure))
                        onStatus(fcmInstallationResetFailureStatus(label, failure))
                        if (failure.message?.contains("did not settle") == true) break
                    }
                }
                return failures
            } finally {
                synchronized(stateLock) { resetInProgress = false }
            }
        }

        // Runs one reset pass for this attempt. Returns true when the fetch
        // may continue (reset completed, or failed retryably after
        // backoff); throws the combined named failure when it may not.
        suspend fun runReset(): Boolean {
            val failures = executeResetSteps()
            if (failures.isEmpty()) {
                installationResetDone = true
                resetPending = false
                return true
            }
            val combined = combineResetFailures(failures)
            onStatus(fcmTokenAttemptStatus(attempt, TOKEN_ATTEMPTS, combined))
            if (!resetFailuresRetryable(failures) || attempt >= TOKEN_ATTEMPTS) {
                throw combined
            }
            resetPending = true
            delay(TOKEN_RETRY_BACKOFF_MS[attempt - 1])
            return true
        }

        // Runs one auth-refresh pass: force-refresh the replacement
        // installation's auth token, then clear the FCM token again so the
        // retry cannot return a token registered with the rejected auth
        // token. A refresh rejected with FIS_AUTH_ERROR itself proves the
        // installation the cooldown protected is the bad one, so that one
        // case deletes it despite the cooldown, once, in this fetch.
        // Retryable failures keep authRefreshPending for the next attempt;
        // only the failed steps run again.
        suspend fun runAuthRefresh() {
            val failures = executeResetSteps(authRefresh = true)
            if (failures.isEmpty()) {
                authRefreshDone = true
                authRefreshPending = false
                return
            }
            val combined = combineResetFailures(failures)
            onStatus(fcmTokenAttemptStatus(attempt, TOKEN_ATTEMPTS, combined))
            val refreshRejected =
                failures.any { failure ->
                    failure.step == "refresh Firebase installation auth token" &&
                        isFirebaseInstallationsAuthError(failure.error)
                }
            if (refreshRejected &&
                resetFailuresRetryable(failures) &&
                deleteSkippedForCooldown == true &&
                !installationDeleted
            ) {
                authRefreshDone = true
                authRefreshPending = false
                deleteSkippedForCooldown = false
                tokenDeleted = false
                runReset()
                return
            }
            if (!resetFailuresRetryable(failures) || attempt >= TOKEN_ATTEMPTS) {
                throw combined
            }
            delay(TOKEN_RETRY_BACKOFF_MS[attempt - 1])
        }

        while (true) {
            attempt++
            onStatus(fcmTokenAttemptStatus(attempt, TOKEN_ATTEMPTS))
            try {
                settlePendingTasks()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                // A task from an earlier timeout still running is transient:
                // wait and retry inside the budget instead of ending the
                // whole fetch on the settle timeout.
                onStatus(fcmTokenAttemptStatus(attempt, TOKEN_ATTEMPTS, failure))
                if (attempt >= TOKEN_ATTEMPTS) throw failure
                delay(TOKEN_RETRY_BACKOFF_MS[attempt - 1])
                continue
            }
            if (resetPending) {
                runReset()
                // Reset completed: fetch the token in this same attempt, so
                // a reset finishing on the last attempt does not push the
                // token fetch to attempt 5/4. A retryable reset failure
                // already backed off and keeps resetPending for the next
                // attempt.
                if (resetPending) continue
            }
            if (authRefreshPending) {
                runAuthRefresh()
                if (authRefreshPending || resetPending) continue
            }
            val error =
                try {
                    val token =
                        withTimeout(TOKEN_ATTEMPT_TIMEOUT_MS) { awaitTask(messaging.token) }
                    if (token.isNullOrBlank()) throw IOException("FCM returned an empty token")
                    // Snapshot under the state lock: stale check, current
                    // token, and the generation this result is bound to
                    // change atomically against capture and reset.
                    return synchronized(stateLock) {
                        if (installationResetDone && token == staleToken) {
                            // The cache still holds the pre-reset token
                            // although the reset completed; registering it
                            // would report success for a token bound to the
                            // deleted installation.
                            throw IOException(
                                "FCM returned the pre-reset token after installation reset",
                            )
                        }
                        currentToken = token
                        // staleToken is deliberately kept: the pre-reset
                        // token stays refused however it is delivered
                        // later, until a later reset replaces it with a
                        // newer known token.
                        FcmTokenResult(token, resetGeneration)
                    }
                } catch (timeout: TimeoutCancellationException) {
                    currentCoroutineContext().ensureActive()
                    TimeoutException(
                        "FCM token task did not complete within ${TOKEN_ATTEMPT_TIMEOUT_MS}ms",
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    normalizeError(failure)
                }
            onStatus(fcmTokenAttemptStatus(attempt, TOKEN_ATTEMPTS, error))
            if (isFirebaseInstallationsAuthError(error)) {
                when (
                    fcmAuthRecovery(
                        attempt = attempt,
                        totalAttempts = TOKEN_ATTEMPTS,
                        installationResetDone = installationResetDone,
                        authRefreshDone = authRefreshDone,
                    )
                ) {
                    FcmAuthRecovery.GiveUp ->
                        throw if (installationResetDone &&
                            deleteSkippedForCooldown == true
                        ) {
                            fcmAuthErrorAfterRecentReset(error)
                        } else {
                            error
                        }
                    FcmAuthRecovery.ResetInstallation -> {
                        if (deleteSkippedForCooldown == null) {
                            deleteSkippedForCooldown =
                                !fcmInstallationDeleteAllowed(
                                    lastInstallationDeleteAttemptAt(context),
                                    System.currentTimeMillis(),
                                )
                        }
                        onStatus(
                            if (deleteSkippedForCooldown == true) {
                                fcmTokenResetSkippedStatus(attempt, TOKEN_ATTEMPTS, error)
                            } else {
                                fcmTokenResetStatus(attempt, TOKEN_ATTEMPTS, error)
                            },
                        )
                        runReset()
                    }
                    FcmAuthRecovery.RefreshAuthToken -> {
                        onStatus(fcmTokenAuthRefreshStatus(attempt, TOKEN_ATTEMPTS, error))
                        authRefreshPending = true
                        tokenDeleted = false
                        runAuthRefresh()
                    }
                    FcmAuthRecovery.RetryAfterBackoff ->
                        delay(TOKEN_RETRY_BACKOFF_MS[attempt - 1])
                }
                continue
            }
            val staleAfterReset =
                error.message?.contains("pre-reset token") == true
            if ((!isTransientFcmTokenError(error) && !staleAfterReset) ||
                attempt >= TOKEN_ATTEMPTS
            ) {
                throw error
            }
            delay(TOKEN_RETRY_BACKOFF_MS[attempt - 1])
        }
    }

    // Last installation delete attempt, mirrored in preferences so the
    // cooldown survives process death: a restart plus a manual Retry must
    // not delete the replacement installation again. The in-memory copy
    // covers a preferences read/write failure within this process.
    @Volatile
    private var lastInstallationDeleteAttemptAtMs = 0L

    private fun lastInstallationDeleteAttemptAt(context: Context): Long {
        val stored =
            runCatching {
                context
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getLong(KEY_LAST_INSTALLATION_DELETE_MS, 0L)
            }.getOrDefault(0L)
        return maxOf(stored, lastInstallationDeleteAttemptAtMs)
    }

    private fun recordInstallationDeleteAttempt(context: Context) {
        val now = System.currentTimeMillis()
        lastInstallationDeleteAttemptAtMs = now
        runCatching {
            context
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_LAST_INSTALLATION_DELETE_MS, now)
                .apply()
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
            throw TimeoutException(
                "previous Firebase task did not settle within " +
                    "${timeoutMs}ms; refusing to start the next " +
                    "step while it can still delete the new installation or token",
            )
        }
    }

    private fun ensureFirebaseInitialized(context: Context) {
        if (FirebaseApp.getApps(context).isNotEmpty()) return
        // FirebaseInitProvider normally runs before Application.onCreate; if it
        // was disabled or removed by manifest merging, initialize explicitly
        // from the google-services resources instead of failing every fetch.
        FirebaseApp.initializeApp(context.applicationContext)
            ?: throw IllegalStateException(
                "FirebaseApp.initializeApp returned null: google-services config missing or invalid",
            )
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
                            ?: IOException("FCM token task failed without an exception"),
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
        val chain = generateSequence<Throwable>(error) { it.cause }.toList()
        val installationsError =
            chain.filterIsInstance<FirebaseInstallationsException>().firstOrNull()
                ?: return error
        val status = installationsError.status?.name ?: "UNKNOWN"
        val normalized =
            FcmInstallationsException(
                status = status,
                message = installationsError.message
                    ?: "Firebase Installations failed ($status)",
            )
        // An FIS_AUTH_ERROR marker elsewhere in the chain (for example
        // IOException("FIS_AUTH_ERROR", installationsError)) is the reset
        // trigger and must survive normalization: dropping it would turn
        // an auth rejection into a plain transient retry with no reset.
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

    /**
     * One named failure for a whole reset: the FIS_AUTH_ERROR wrapper lists
     * every failed step, the first failure is the cause, and the rest ride
     * as suppressed so the final status shows each step and status.
     */
    internal fun combineResetFailures(failures: List<FcmResetStepFailure>): Exception {
        val wrapper =
            IOException(
                "FIS_AUTH_ERROR installation reset failed: " +
                    failures.joinToString("; ") { "${it.step} failed" },
                failures.first().error,
            )
        failures.drop(1).forEach { wrapper.addSuppressed(it.error) }
        return wrapper
    }

    /**
     * A reset retries only when every failed step is transient or another
     * FIS_AUTH_ERROR; one BAD_CONFIG in the list ends the fetch named,
     * because retrying cannot fix the configuration.
     */
    internal fun resetFailuresRetryable(failures: List<FcmResetStepFailure>): Boolean =
        failures.all { failure ->
            isTransientFcmTokenError(failure.error) ||
                isFirebaseInstallationsAuthError(failure.error)
        }
}
