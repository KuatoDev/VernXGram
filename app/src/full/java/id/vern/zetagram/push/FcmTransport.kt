package id.vern.zetagram.push

import android.content.Context
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.installations.FirebaseInstallationsException
import com.google.firebase.messaging.FirebaseMessaging
import id.vern.zetagram.core.common.push.FcmInstallationsException
import id.vern.zetagram.core.common.push.FCM_LOCAL_INSTALLATION_NOT_GENERATED_STATUS
import id.vern.zetagram.core.common.push.fcmInstallationsStatus
import id.vern.zetagram.core.common.push.fcmLocalInstallationEntryFileName
import id.vern.zetagram.core.common.push.fcmTokenAttemptStatus
import id.vern.zetagram.core.common.push.fcmTokenFailureStatus
import id.vern.zetagram.core.common.push.fcmTokenFetchBlockedForMs
import id.vern.zetagram.core.common.push.isFirebaseInstallationsAuthError
import id.vern.zetagram.core.common.push.isTransientFcmTokenError
import id.vern.zetagram.core.common.push.shouldAbandonLocalFcmInstallationAfterFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.Collections
import java.util.concurrent.TimeoutException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TOKEN_ATTEMPT_TIMEOUT_MS = 15_000L
private const val TASK_SETTLE_TIMEOUT_MS = 15_000L

// A token fetched or delivered this recently is returned as-is instead of
// asking Firebase again. Startup, every resume, the hourly renew, and one
// coordinator per account otherwise each fire a token request; while
// Installations answers UNAVAILABLE every one of those requests counts
// against the same installation. Rotation still arrives through
// onNewToken, which replaces the cached token the moment it lands.
private const val TOKEN_CACHE_MS = 60 * 60_000L
private const val PREFS_NAME = "fcm_transport"
private const val KEY_LAST_INSTALLATIONS_FAILURE_MS = "last_installations_failure_ms"
private const val KEY_LAST_INSTALLATIONS_FAILURE = "last_installations_failure"
private const val KEY_INSTALLATIONS_FAILURE_COUNT = "installations_failure_count"

// Written by the removed bounded recovery before it deleted the
// installation on the server. Nothing deletes on the server anymore,
// but an upgraded install can still carry the record, and its pause
// must still be honored.
private const val KEY_LAST_INSTALLATIONS_DELETE_MS = "last_installations_delete_ms"

// Written before the local installation entry is abandoned once, so
// the pause runs from that moment even if the process dies during it,
// and set once the entry has been abandoned in this run of failures
// so it is never abandoned a second time. Both clear with the failure
// pause when a token arrives.
private const val KEY_LAST_LOCAL_INSTALLATION_RESET_MS =
    "last_local_installation_reset_ms"
private const val KEY_LOCAL_INSTALLATION_RESET_DONE =
    "local_installation_reset_done"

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
    private var currentTokenAtMs = 0L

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
            currentTokenAtMs = System.currentTimeMillis()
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
     * Milliseconds a fetch must still wait out the pause. The pause runs
     * from the later of the last recorded Installations failure, the
     * local entry abandonment, and any delete the removed recovery
     * recorded before an upgrade, and grows
     * with the recorded run of consecutive failures. It binds manual
     * Retry exactly like automatic fetches: asking inside the pause is
     * one more request against an installation the service is already
     * refusing.
     */
    fun installationsCooldownRemainingMs(context: Context): Long =
        fcmTokenFetchBlockedForMs(
            lastInstallationsPauseAt(context),
            System.currentTimeMillis(),
            installationsFailureCount(context),
        )

    // Tasks that outlived their attempt timeout. A GMS Task cannot be
    // cancelled, so a timed-out token task keeps running; the next fetch
    // waits for it to settle before asking again instead of stacking a
    // second request on the same installation.
    private val pendingTasks: MutableList<Task<*>> =
        Collections.synchronizedList(mutableListOf())

    /**
     * Returns the FCM registration token or throws the real failure,
     * reporting the attempt through [onStatus] as it starts and as it
     * fails, in plain words.
     *
     * One fetch is at most one token request, plus at most one local
     * abandonment of the SDK's installation entry when that request
     * fails with FIS_AUTH_ERROR (see
     * [shouldAbandonLocalFcmInstallationAfterFailure]). The server
     * installation is never deleted here: that delete authenticates
     * with the stored refresh token of the very entry being rejected
     * and has already failed repeatedly. Abandoning the local entry
     * needs no permission from it; the fetch then stops either way,
     * and the token is asked once more only on the next fetch after
     * the pause, when the SDK generates a fresh FID and registers
     * like the first time, never immediately behind the abandonment.
     * There is no plain retry and no Installations force-refresh, for
     * automatic fetches or manual Retry alike: the old flow answered
     * one manual Retry with up to six Firebase tasks (token, token,
     * force-refresh, token, delete, token) because the FIS_AUTH_ERROR
     * marker that also wraps UNAVAILABLE opened the recovery. Here
     * the local entry is abandoned at most once per run of failures,
     * so no Retry becomes a chain of requests.
     *
     * An Installations failure records a persisted pause that
     * doubles per consecutive failure (30 minutes up to 6 hours, see
     * [fcmTokenFetchBlockedForMs]). Inside the pause every fetch, manual
     * Retry included, fails named without touching Firebase, and the
     * coordinator asks once when the pause elapses. A token fetched or
     * delivered within [TOKEN_CACHE_MS] is returned without a request,
     * so startup, resume, the hourly renew, and other accounts do not
     * stack requests either. A token auto-init delivers during the
     * pause or during the fetch still registers through
     * [captureExternalToken] and clears the pause.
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
        cachedToken()?.let { return it }
        val blockedForMs = installationsCooldownRemainingMs(context)
        if (blockedForMs > 0L) {
            val waitMinutes = (blockedForMs + 59_999L) / 60_000L
            val advice =
                if (manualRetry) {
                    "Retry tidak meminta lagi selama jeda supaya " +
                        "penolakan Firebase tidak makin lama, " +
                        "permintaan berikutnya jalan otomatis " +
                        "sesudah jeda selesai"
                } else {
                    "belum meminta lagi ke Firebase"
                }
            throw IOException(
                "Firebase Installations sedang jeda $waitMinutes menit lagi " +
                    "sesudah " + lastInstallationsFailure(context) +
                    "; " + advice,
            )
        }
        ensureFirebaseInitialized(context)
        val messaging = FirebaseMessaging.getInstance()
        // A persisted auto-init opt-out would stop token generation entirely;
        // this app has no such setting, so token fetch always re-enables it.
        if (!messaging.isAutoInitEnabled) messaging.isAutoInitEnabled = true
        onStatus(fcmTokenAttemptStatus(1, 1))
        return try {
            acceptToken(context, requestTokenOnce(messaging))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            onStatus(fcmTokenAttemptStatus(1, 1, failure))
            externalToken()?.let { return it }
            val failureToThrow =
                abandonLocalInstallationOnce(context, failure, onStatus)
            if (isInstallationsFailure(failureToThrow)) {
                recordInstallationsFailure(context, failureToThrow)
            }
            throw failureToThrow
        }
    }

    /** The token Firebase last gave us, while it is still fresh enough. */
    private fun cachedToken(): String? =
        synchronized(stateLock) {
            val token = currentToken
            val ageMs = System.currentTimeMillis() - currentTokenAtMs
            if (!token.isNullOrBlank() && ageMs in 0 until TOKEN_CACHE_MS) {
                token
            } else {
                null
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
     * The one controlled recovery for a rejected old installation:
     * abandon its local entry, never delete it on the server. When
     * [failure] opens the gate in
     * [shouldAbandonLocalFcmInstallationAfterFailure], the SDK's local
     * entry is written back in the NOT_GENERATED state and the
     * returned failure names the outcome; the caller then records the
     * pause and stops, so the token is asked again only on the next
     * fetch after the pause and the SDK registers like the first time
     * then. Only the Firebase installation entry file is touched,
     * never the login or app data, and its old contents are
     * overwritten without being read. When the gate stays shut,
     * [failure] returns unchanged and nothing is touched.
     */
    private fun abandonLocalInstallationOnce(
        context: Context,
        failure: Exception,
        onStatus: (String) -> Unit,
    ): Exception {
        if (
            !shouldAbandonLocalFcmInstallationAfterFailure(
                failure,
                localInstallationResetDone(context),
            )
        ) {
            return failure
        }
        recordLocalInstallationResetAttempt(context)
        onStatus(
            "Catatan installation Firebase lama di HP ditinggalkan " +
                "sekali; berhenti sampai jeda selesai, lalu daftar " +
                "seperti pertama kali",
        )
        return try {
            writeLocalInstallationEntryNotGenerated(context)
            recordLocalInstallationResetDone(context)
            IOException(
                "FIS_AUTH_ERROR: catatan installation Firebase lama " +
                    "di HP sudah ditinggalkan sekali; token FCM " +
                    "diminta lagi sesudah jeda dan SDK mendaftar " +
                    "seperti pertama kali",
                failure,
            )
        } catch (resetFailure: Exception) {
            IOException(
                "FIS_AUTH_ERROR: meninggalkan catatan installation " +
                    "Firebase lama di HP gagal; token FCM diminta " +
                    "lagi sesudah jeda",
                failure,
            ).apply { addSuppressed(resetFailure) }
        }
    }

    /**
     * Writes the SDK's local installation entry back as NOT_GENERATED,
     * the state the SDK itself persists after a server delete or an
     * auth error, so the next token request generates a fresh FID and
     * creates a fresh installation instead of reusing the rejected
     * entry or attempting the legacy IID migration a missing entry
     * would trigger. The entry lives in the no-backup files directory
     * under [fcmLocalInstallationEntryFileName]; a legacy copy in the
     * files directory is removed so it can never be moved back over
     * this state. The write is verified by reading the status back.
     */
    private fun writeLocalInstallationEntryNotGenerated(context: Context) {
        val noBackupDir = context.noBackupFilesDir
            ?: throw IOException("folder no-backup aplikasi tidak tersedia")
        val fileName =
            fcmLocalInstallationEntryFileName(FirebaseApp.getInstance().persistenceKey)
        val target = File(noBackupDir, fileName)
        val entry = JSONObject()
            .put("Status", FCM_LOCAL_INSTALLATION_NOT_GENERATED_STATUS)
            .toString()
        val tmp = File.createTempFile("PersistedInstallation", "tmp", noBackupDir)
        try {
            tmp.writeText(entry)
            if (!tmp.renameTo(target)) {
                throw IOException(
                    "catatan installation Firebase lokal tidak bisa diganti",
                )
            }
        } finally {
            if (tmp.exists()) tmp.delete()
        }
        // The SDK reads the no-backup entry first, so a legacy copy
        // left behind cannot override this state; remove it anyway so
        // it can never be moved back if the entry is later cleared.
        File(context.filesDir, fileName).delete()
        val writtenStatus = runCatching {
            JSONObject(target.readText()).optInt("Status", -1)
        }.getOrDefault(-1)
        if (writtenStatus != FCM_LOCAL_INSTALLATION_NOT_GENERATED_STATUS) {
            throw IOException(
                "catatan installation Firebase lokal tidak terbukti " +
                    "berstatus NOT_GENERATED sesudah ditulis",
            )
        }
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
                currentTokenAtMs = System.currentTimeMillis()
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

    // Last Installations failure and the run of consecutive failures,
    // mirrored in preferences so the pause and its length survive
    // process death: a restart must not restart the requests, and a
    // delete the removed recovery recorded before an upgrade still
    // pauses fetches. The in-memory copies cover a preferences
    // read/write failure within this process; a successful fetch and a
    // token delivered by auto-init both clear memory and preferences,
    // delete and local-reset records included, so a proven token
    // never leaves a stale pause behind after a restart.
    @Volatile
    private var lastInstallationsFailureAtMs = 0L

    @Volatile
    private var installationsFailureRun = 0

    @Volatile
    private var lastInstallationsFailureDetail: String? = null

    @Volatile
    private var gateClearedAtMs = 0L

    // In-memory mirror of the persisted local-reset record, for a
    // preferences read/write failure within this process.
    @Volatile
    private var localInstallationResetDoneRun = false

    /**
     * Later of the recorded failure, local-reset, and delete moments;
     * 0 when cleared.
     */
    private fun lastInstallationsPauseAt(context: Context): Long {
        val stored =
            runCatching {
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                maxOf(
                    prefs.getLong(KEY_LAST_INSTALLATIONS_FAILURE_MS, 0L),
                    prefs.getLong(KEY_LAST_INSTALLATIONS_DELETE_MS, 0L),
                    prefs.getLong(KEY_LAST_LOCAL_INSTALLATION_RESET_MS, 0L),
                )
            }.getOrDefault(0L)
        val last = maxOf(stored, lastInstallationsFailureAtMs)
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

    /** Consecutive Installations failures recorded so far; 0 when clear. */
    private fun installationsFailureCount(context: Context): Int {
        if (lastInstallationsPauseAt(context) <= 0L) return 0
        val stored =
            runCatching {
                context
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getInt(KEY_INSTALLATIONS_FAILURE_COUNT, 0)
            }.getOrDefault(0)
        return maxOf(stored, installationsFailureRun)
    }

    private fun recordInstallationsFailure(context: Context, error: Exception) {
        val now = System.currentTimeMillis()
        // Only a refusal that silence can clear grows the pause. A named
        // non-transient status restarts the run at the shortest pause
        // instead of escalating toward six hours on a different cause.
        val count =
            if (isTransientFcmTokenError(error)) {
                installationsFailureCount(context) + 1
            } else {
                1
            }
        lastInstallationsFailureAtMs = now
        installationsFailureRun = count
        val detail = installationsFailureDetail(error)
        lastInstallationsFailureDetail = detail
        runCatching {
            context
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_LAST_INSTALLATIONS_FAILURE_MS, now)
                .putString(KEY_LAST_INSTALLATIONS_FAILURE, detail)
                .putInt(KEY_INSTALLATIONS_FAILURE_COUNT, count)
                // commit, not apply: the pause and its reason must both
                // survive the process dying right after this failure.
                .commit()
        }
    }

    /** Whether the local entry was already abandoned in this failure run. */
    private fun localInstallationResetDone(context: Context): Boolean {
        if (localInstallationResetDoneRun) return true
        // A reset recorded before the last clear belongs to a run a
        // token already ended, even if its record survived in prefs.
        if (lastInstallationsPauseAt(context) <= 0L) return false
        return runCatching {
            context
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_LOCAL_INSTALLATION_RESET_DONE, false)
        }.getOrDefault(false)
    }

    private fun recordLocalInstallationResetAttempt(context: Context) {
        runCatching {
            context
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(
                    KEY_LAST_LOCAL_INSTALLATION_RESET_MS,
                    System.currentTimeMillis(),
                )
                // commit, not apply: the pause must run from the
                // abandonment even if the process dies during it.
                .commit()
        }
    }

    private fun recordLocalInstallationResetDone(context: Context) {
        localInstallationResetDoneRun = true
        runCatching {
            context
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_LOCAL_INSTALLATION_RESET_DONE, true)
                // commit, not apply: a restart must not abandon the
                // fresh local entry a second time in this run.
                .commit()
        }
    }

    private fun clearInstallationsFailure(context: Context) {
        gateClearedAtMs = System.currentTimeMillis()
        lastInstallationsFailureAtMs = 0L
        installationsFailureRun = 0
        lastInstallationsFailureDetail = null
        localInstallationResetDoneRun = false
        runCatching {
            context
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_LAST_INSTALLATIONS_FAILURE_MS)
                .remove(KEY_LAST_INSTALLATIONS_FAILURE)
                .remove(KEY_LAST_INSTALLATIONS_DELETE_MS)
                .remove(KEY_INSTALLATIONS_FAILURE_COUNT)
                .remove(KEY_LAST_LOCAL_INSTALLATION_RESET_MS)
                .remove(KEY_LOCAL_INSTALLATION_RESET_DONE)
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
