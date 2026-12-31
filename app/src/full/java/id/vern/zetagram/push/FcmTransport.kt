package id.vern.zetagram.push

import android.content.Context
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.installations.FirebaseInstallations
import com.google.firebase.messaging.FirebaseMessaging
import id.vern.zetagram.core.common.push.fcmInstallationResetFailureStatus
import id.vern.zetagram.core.common.push.fcmTokenAttemptStatus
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
import java.io.IOException
import java.util.concurrent.TimeoutException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TOKEN_ATTEMPTS = 4
private const val TOKEN_ATTEMPT_TIMEOUT_MS = 15_000L
private val TOKEN_RETRY_BACKOFF_MS = longArrayOf(2_000L, 4_000L, 8_000L)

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

    /**
     * Returns the FCM registration token or throws the real failure, reporting
     * every attempt through [onStatus] as it starts and as it fails, so a
     * multi-attempt fetch never sits on a frozen "fetching" status. Only
     * transient Play services errors retry with backoff. FIS_AUTH_ERROR gets
     * one installation reset and one more attempt per fetch, then stops with
     * the error named. The reset budget is per fetch, not per process: the
     * automatic registration at startup must not consume it, or the manual
     * Retry the user taps afterwards could never reset again.
     */
    suspend fun fetchToken(context: Context, onStatus: (String) -> Unit = {}): String =
        fetchMutex.withLock { fetchTokenLocked(context, onStatus) }

    private suspend fun fetchTokenLocked(context: Context, onStatus: (String) -> Unit): String {
        ensureFirebaseInitialized(context)
        val messaging = FirebaseMessaging.getInstance()
        // A persisted auto-init opt-out would stop token generation entirely;
        // this app has no such setting, so token fetch always re-enables it.
        if (!messaging.isAutoInitEnabled) messaging.isAutoInitEnabled = true
        var attempt = 0
        var installationResetDone = false
        while (true) {
            attempt++
            onStatus(fcmTokenAttemptStatus(attempt, TOKEN_ATTEMPTS))
            val error =
                try {
                    val token = withTimeout(TOKEN_ATTEMPT_TIMEOUT_MS) { awaitTask(messaging.token) }
                    if (token.isNullOrBlank()) throw IOException("FCM returned an empty token")
                    return token
                } catch (timeout: TimeoutCancellationException) {
                    currentCoroutineContext().ensureActive()
                    TimeoutException(
                        "FCM token task did not complete within ${TOKEN_ATTEMPT_TIMEOUT_MS}ms",
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    failure
                }
            onStatus(fcmTokenAttemptStatus(attempt, TOKEN_ATTEMPTS, error))
            if (isFirebaseInstallationsAuthError(error)) {
                if (attempt >= TOKEN_ATTEMPTS || installationResetDone) {
                    throw error
                }
                installationResetDone = true
                onStatus(fcmTokenResetStatus(attempt, TOKEN_ATTEMPTS, error))
                resetInstallation(messaging, onStatus)
                continue
            }
            if (!isTransientFcmTokenError(error) || attempt >= TOKEN_ATTEMPTS) throw error
            delay(TOKEN_RETRY_BACKOFF_MS[attempt - 1])
        }
    }

    /**
     * Replaces the rejected Firebase installation and proves the fresh one
     * works before Messaging is asked again. Order matters:
     *
     * 1. Delete the installation first. Deleting the FCM token first cannot
     *    work here: it authenticates with the same installation auth token
     *    that was just rejected, and it can re-register the stale
     *    installation the reset is trying to remove.
     * 2. Force-refresh the installation auth token. After a successful
     *    delete this registers a brand-new installation; after a failed
     *    delete it re-authenticates the stored one. Either way the retry
     *    below runs against an auth token Firebase just accepted, instead
     *    of a cached token from before the reset. If this step fails, its
     *    error is the real Installations failure and is thrown named,
     *    instead of surfacing later as a generic FIS_AUTH_ERROR.
     * 3. Delete the FCM token last, clearing Messaging's cached token and
     *    any in-flight token task started before the reset, so the retry
     *    cannot join that task or return a token bound to the deleted
     *    installation.
     *
     * A failed delete is reported through [onStatus], never swallowed: a
     * failed installation delete leaves the stored installation untouched,
     * and hiding that made every later retry fail identically with no hint
     * why. The reset still continues, because step 2 can recover a stored
     * installation whose delete was refused.
     */
    private suspend fun resetInstallation(
        messaging: FirebaseMessaging,
        onStatus: (String) -> Unit,
    ) {
        val installations = FirebaseInstallations.getInstance()
        runResetStep("delete Firebase installation", onStatus) {
            awaitTask(installations.delete())
        }
        try {
            withTimeout(TOKEN_ATTEMPT_TIMEOUT_MS) { awaitTask(installations.getToken(true)) }
        } catch (timeout: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            throw TimeoutException(
                "Firebase Installations token task did not complete within " +
                    "${TOKEN_ATTEMPT_TIMEOUT_MS}ms",
            )
        }
        runResetStep("delete FCM token", onStatus) {
            awaitTask(messaging.deleteToken())
        }
    }

    private suspend fun runResetStep(
        step: String,
        onStatus: (String) -> Unit,
        block: suspend () -> Unit,
    ) {
        try {
            withTimeout(TOKEN_ATTEMPT_TIMEOUT_MS) { block() }
        } catch (timeout: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            onStatus(
                fcmInstallationResetFailureStatus(
                    step,
                    TimeoutException("did not complete within ${TOKEN_ATTEMPT_TIMEOUT_MS}ms"),
                ),
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            onStatus(fcmInstallationResetFailureStatus(step, failure))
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

    private suspend fun <T> awaitTask(task: Task<T>): T? =
        suspendCancellableCoroutine { cont ->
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
