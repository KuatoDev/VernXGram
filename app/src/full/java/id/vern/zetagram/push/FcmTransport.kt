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
import id.vern.zetagram.core.common.push.FcmTokenDiagnosticFailure
import id.vern.zetagram.core.common.push.FcmTokenResult
import id.vern.zetagram.core.common.push.acceptsExternalFcmToken
import id.vern.zetagram.core.common.push.fcmInstallationsDiagnosticStatus
import id.vern.zetagram.core.common.push.fcmInstallationsStatus
import id.vern.zetagram.core.common.push.fcmTokenAttemptStatus
import id.vern.zetagram.core.common.push.fcmTokenFetchBlockedForMs
import id.vern.zetagram.core.common.push.isFcmTokenCurrent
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

/** FCM access for the full flavor; the foss flavor ships a stub with the same API. */
internal object FcmTransport {
    fun playServicesAvailable(context: Context): Boolean =
        GoogleApiAvailability
            .getInstance()
            .isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS

    fun firebaseConfigured(context: Context): Boolean =
        runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

    // One Firebase installation and one FCM token serve every account, but
    // each account has its own PushCoordinator. Token fetches run one at a
    // time process-wide so coordinators cannot queue parallel Firebase
    // requests against the same installation.
    private val fetchMutex = Mutex()

    // Held only around field access, never across a suspension.
    private val stateLock = Any()

    // Kept for the token-generation API shared with the coordinators. No
    // code path resets the installation any more, so the generation stays
    // at its initial value and external tokens are judged against the
    // known current token and an in-flight fetch only.
    @Volatile
    private var resetGeneration = 0L

    @Volatile
    private var currentToken: String? = null

    @Volatile
    private var fetchInProgress = false

    /**
     * Binds a token delivered outside [fetchToken] (onNewToken / auto-init)
     * at the moment Firebase delivers it, returning its generation, or null
     * while a fetch runs: the fetch result is authoritative then, and the
     * coordinator re-runs its fetch for a refused token.
     */
    fun captureExternalToken(context: Context, token: String): Long? =
        synchronized(stateLock) {
            if (
                !acceptsExternalFcmToken(
                    token = token,
                    staleToken = null,
                    currentToken = currentToken,
                    resetGeneration = resetGeneration,
                    resetInProgress = false,
                    fetchInProgress = fetchInProgress,
                )
            ) {
                null
            } else {
                currentToken = token
                // A token Firebase just delivered proves Installations
                // answers again, so the failure pause opens here and in
                // preferences: clearing memory alone would let the
                // recorded failure revive the pause after process death.
                clearInstallationsFailure(context)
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
                resetInProgress = false,
                currentToken = currentToken,
                staleToken = null,
            )
        }

    // Tasks that outlived their attempt timeout. A GMS Task cannot be
    // cancelled, so a timed-out token task keeps running; the next fetch
    // waits for it to settle before asking again instead of stacking a
    // second request on the same installation.
    private val pendingTasks: MutableList<Task<*>> =
        Collections.synchronizedList(mutableListOf())

    /**
     * Returns the FCM registration token or throws the real failure,
     * reporting every attempt through [onStatus] as it starts and as it
     * fails.
     *
     * The fetch only ever asks Messaging for the token. It never deletes
     * the Firebase installation, never deletes the FCM token, and never
     * force-refreshes the installation auth token: the Installations SDK
     * already clears a rejected installation itself when its auth-token
     * request answers 401/404 (the FIS_AUTH_ERROR case) and registers a
     * fresh one on the next token request, and its delete() documentation
     * warns the call may stop FCM functioning properly. The earlier
     * recovery deleted and re-registered the installation on every
     * FIS_AUTH_ERROR and then force-refreshed the replacement, so one
     * manual Retry produced a burst of Installations requests and ended
     * in UNAVAILABLE without the token ever being asked for again.
     *
     * One plain retry covers the SDK clearing a rejected installation.
     * A second Installations failure records a persisted pause: later
     * fetches (startup, hourly renew, another account, manual Retry)
     * fail named without touching Firebase until the pause elapses, so
     * the installation is left alone long enough to stabilize. A token
     * delivered by auto-init during the pause still registers through
     * [captureExternalToken]. A final Installations failure carries one
     * diagnostic (the FirebaseOptions applicationId/projectId actually
     * in use and one installations.id result) in its status; the
     * diagnostic is taken once, after the last attempt, with no retry,
     * and never during the pause or after a hung token task, so it
     * cannot stack another request on the installation.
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

    private suspend fun fetchTokenLocked(
        context: Context,
        onStatus: (String) -> Unit,
    ): FcmTokenResult {
        val blockedForMs =
            fcmTokenFetchBlockedForMs(
                lastInstallationsFailureAt(context),
                System.currentTimeMillis(),
            )
        if (blockedForMs > 0L) {
            throw IOException(
                "Firebase Installations retry paused for " +
                    "${(blockedForMs + 999L) / 1_000L}s after " +
                    lastInstallationsFailure(context) +
                    "; not asking Firebase again yet",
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
                    settlePendingTasks()
                    val token =
                        withTimeout(TOKEN_ATTEMPT_TIMEOUT_MS) { awaitTask(messaging.token) }
                    if (token.isNullOrBlank()) throw IOException("FCM returned an empty token")
                    clearInstallationsFailure(context)
                    return synchronized(stateLock) {
                        currentToken = token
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
            if (attempt >= TOKEN_ATTEMPTS || !isTransientFcmTokenError(error)) {
                if (isInstallationsFailure(error)) {
                    recordInstallationsFailure(context, error)
                    val diagnostic = finalFailureDiagnostic()
                    onStatus(diagnostic)
                    throw FcmTokenDiagnosticFailure(diagnostic, error)
                }
                throw error
            }
            delay(TOKEN_RETRY_BACKOFF_MS)
        }
    }

    private fun isInstallationsFailure(error: Exception): Boolean =
        isFirebaseInstallationsAuthError(error) || fcmInstallationsStatus(error) != null

    /**
     * One-shot diagnostic for a final Installations failure: the
     * applicationId/projectId of the FirebaseOptions this APK actually
     * initialized with, plus the result of exactly one installations.id
     * request. No retry, no delete, no auth-token refresh. A diagnostic
     * request that hangs stays in [pendingTasks], so the next fetch
     * waits for it to settle instead of stacking another request.
     */
    private suspend fun finalFailureDiagnostic(): String {
        val app = runCatching { FirebaseApp.getInstance() }.getOrNull()
        val options = app?.options
        val installationIdResult =
            try {
                val installations =
                    if (app != null) {
                        FirebaseInstallations.getInstance(app)
                    } else {
                        FirebaseInstallations.getInstance()
                    }
                val id =
                    withTimeoutOrNull(TOKEN_ATTEMPT_TIMEOUT_MS) {
                        awaitTask(installations.id)
                    }
                when {
                    id == null ->
                        "failed TimeoutException: installations.id did not " +
                            "complete within ${TOKEN_ATTEMPT_TIMEOUT_MS}ms"
                    id.isBlank() -> "failed empty installations.id"
                    else -> id
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                val normalized = normalizeError(failure)
                val status = fcmInstallationsStatus(normalized)
                if (status != null) {
                    "failed FirebaseInstallationsException($status): " +
                        normalized.message.orEmpty().take(200)
                } else {
                    "failed ${normalized.javaClass.simpleName}: " +
                        normalized.message.orEmpty().take(200)
                }
            }
        return fcmInstallationsDiagnosticStatus(
            applicationId = options?.applicationId,
            projectId = options?.projectId,
            installationIdResult = installationIdResult,
        )
    }

    // Last Installations failure, mirrored in preferences so the pause
    // survives process death: a restart plus a manual Retry must not
    // restart the request burst. The in-memory copy covers a preferences
    // read/write failure within this process; a successful fetch and a
    // token delivered by auto-init both clear memory and preferences.
    @Volatile
    private var lastInstallationsFailureAtMs = 0L

    @Volatile
    private var gateClearedAtMs = 0L

    private fun lastInstallationsFailureAt(context: Context): Long {
        val stored =
            runCatching {
                context
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getLong(KEY_LAST_INSTALLATIONS_FAILURE_MS, 0L)
            }.getOrDefault(0L)
        val last = maxOf(stored, lastInstallationsFailureAtMs)
        return if (gateClearedAtMs >= last) 0L else last
    }

    private fun lastInstallationsFailure(context: Context): String =
        runCatching {
            context
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LAST_INSTALLATIONS_FAILURE, null)
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "an Installations failure"

    private fun recordInstallationsFailure(context: Context, error: Exception) {
        val now = System.currentTimeMillis()
        lastInstallationsFailureAtMs = now
        val detail =
            fcmInstallationsStatus(error)?.let { "FirebaseInstallationsException($it)" }
                ?: "FIS_AUTH_ERROR"
        runCatching {
            context
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_LAST_INSTALLATIONS_FAILURE_MS, now)
                .putString(KEY_LAST_INSTALLATIONS_FAILURE, detail)
                .apply()
        }
    }

    private fun clearInstallationsFailure(context: Context) {
        gateClearedAtMs = System.currentTimeMillis()
        lastInstallationsFailureAtMs = 0L
        runCatching {
            context
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_LAST_INSTALLATIONS_FAILURE_MS)
                .remove(KEY_LAST_INSTALLATIONS_FAILURE)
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
            throw TimeoutException(
                "previous Firebase task did not settle within " +
                    "${timeoutMs}ms; refusing to start the next " +
                    "step while it can still complete against the same installation",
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
