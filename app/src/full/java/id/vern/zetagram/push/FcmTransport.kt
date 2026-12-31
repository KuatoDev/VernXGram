package id.vern.zetagram.push

import android.content.Context
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.installations.FirebaseInstallations
import com.google.firebase.messaging.FirebaseMessaging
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
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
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

    // One installation reset per process: deleting on every Retry tap loops
    // forever against a config Firebase keeps rejecting.
    private val installationResetDone = AtomicBoolean(false)

    /**
     * Returns the FCM registration token or throws the real failure, reporting
     * every attempt through [onStatus] as it starts and as it fails, so a
     * multi-attempt fetch never sits on a frozen "fetching" status. Only
     * transient Play services errors retry with backoff. FIS_AUTH_ERROR gets
     * one installation reset and one more attempt per process, then stops
     * with the error named.
     */
    suspend fun fetchToken(context: Context, onStatus: (String) -> Unit = {}): String {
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
                if (attempt >= TOKEN_ATTEMPTS || !installationResetDone.compareAndSet(false, true)) {
                    throw error
                }
                onStatus(fcmTokenResetStatus(attempt, TOKEN_ATTEMPTS, error))
                resetInstallation(messaging)
                continue
            }
            if (!isTransientFcmTokenError(error) || attempt >= TOKEN_ATTEMPTS) throw error
            delay(TOKEN_RETRY_BACKOFF_MS[attempt - 1])
        }
    }

    private suspend fun resetInstallation(messaging: FirebaseMessaging) {
        // Best effort: if a delete itself fails, the retry still runs and the
        // original token error stays the named failure.
        try {
            withTimeout(TOKEN_ATTEMPT_TIMEOUT_MS) { awaitTask(messaging.deleteToken()) }
        } catch (timeout: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Unit
        }
        try {
            withTimeout(TOKEN_ATTEMPT_TIMEOUT_MS) {
                awaitTask(FirebaseInstallations.getInstance().delete())
            }
        } catch (timeout: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Unit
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
