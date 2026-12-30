package id.vern.zetagram.push

import android.content.Context
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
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

    /**
     * Returns the FCM registration token or throws the real failure. Transient
     * Play services / Firebase Installations errors (the usual first-install
     * SERVICE_NOT_AVAILABLE / FIS_AUTH_ERROR) are retried with backoff; a hung
     * token task times out per attempt instead of suspending registration
     * forever. Nothing is swallowed: the caller names the error in the status.
     */
    suspend fun fetchToken(context: Context): String {
        ensureFirebaseInitialized(context)
        val messaging = FirebaseMessaging.getInstance()
        // A persisted auto-init opt-out would stop token generation entirely;
        // this app has no such setting, so token fetch always re-enables it.
        if (!messaging.isAutoInitEnabled) messaging.isAutoInitEnabled = true
        var lastError: Exception? = null
        for (attempt in 0 until TOKEN_ATTEMPTS) {
            try {
                val token = withTimeout(TOKEN_ATTEMPT_TIMEOUT_MS) { awaitToken(messaging) }
                if (token.isBlank()) throw IOException("FCM returned an empty token")
                return token
            } catch (timeout: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                lastError = TimeoutException(
                    "FCM token task did not complete within ${TOKEN_ATTEMPT_TIMEOUT_MS}ms",
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                lastError = error
                if (!isTransientFcmTokenError(error)) throw error
            }
            if (attempt < TOKEN_ATTEMPTS - 1) delay(TOKEN_RETRY_BACKOFF_MS[attempt])
        }
        throw lastError ?: IOException("FCM token fetch failed without an error")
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

    private suspend fun awaitToken(messaging: FirebaseMessaging): String =
        suspendCancellableCoroutine { cont ->
            messaging.token.addOnCompleteListener { task ->
                if (!cont.isActive) return@addOnCompleteListener
                if (task.isSuccessful) {
                    cont.resume(task.result.orEmpty())
                } else {
                    cont.resumeWithException(
                        task.exception ?: IOException("FCM token task failed without an exception"),
                    )
                }
            }
        }
}
