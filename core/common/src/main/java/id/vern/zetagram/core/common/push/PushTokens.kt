package id.vern.zetagram.core.common.push

import id.vern.zetagram.core.models.PushTokenType

enum class PushProviderMode {
    Auto,
    ForceFcm,
    ForceUnifiedPush,
    Off,
    ;

    companion object {
        fun fromStored(value: String?): PushProviderMode =
            entries.firstOrNull { it.name == value } ?: Auto
    }
}

enum class PushTransport { Fcm, UnifiedPush }

data class PushProviderPlan(
    val mode: PushProviderMode,
    val register: PushTransport? = null,
    val status: String? = null,
)

const val NO_PUSH_STATUS = "notifications will only arrive while Zetagram is connected"
const val PLAY_SERVICES_UNAVAILABLE = "Play services unavailable"
const val SIMPLE_PUSH_PUT_WARNING = "simple push depends on the distributor accepting PUT"
const val PUSH_STATUS_UP_FAILED = "unifiedpush failed"
const val PUSH_STATUS_NO_DISTRIBUTOR = "no UnifiedPush distributor"
const val PUSH_STATUS_CHOOSE_DISTRIBUTOR = "choose a distributor"
const val PUSH_STATUS_DISTRIBUTOR_GONE = "distributor unavailable"

data class SimplePushRegistration(
    val token: String,
    val warning: String? = null,
)

/** Blank gateway keeps the distributor endpoint. A base URL is the token Telegram PUTs; it must forward to `endpoint`. */
fun simplePushEndpoint(distributorEndpoint: String, gatewayBase: String): SimplePushRegistration {
    val gateway = gatewayBase.trim()
    if (gateway.isEmpty()) return SimplePushRegistration(distributorEndpoint, SIMPLE_PUSH_PUT_WARNING)
    val encoded = java.net.URLEncoder.encode(distributorEndpoint, Charsets.UTF_8.name())
    return SimplePushRegistration("${gateway.trimEnd('/')}/?endpoint=$encoded")
}

fun endpointHost(token: String, type: PushTokenType?): String {
    val url = when (type) {
        PushTokenType.WebPush -> jsonStringField(token, "endpoint")
        PushTokenType.Simple -> token
        else -> return ""
    }
    return runCatching { java.net.URI(url).host }.getOrNull().orEmpty()
}

fun acceptsFcmToken(register: PushTransport?): Boolean = register == PushTransport.Fcm

/**
 * A FirebaseInstallationsException normalized at the Firebase boundary in
 * app/full, carrying the exception's Status enum name. core/common has no
 * Firebase dependency, and the real class name is obfuscated in release
 * builds (it surfaced as "bq4"), so classification and status text use this
 * type and its [status] instead of message text or class names. The
 * original exception is deliberately not chained as cause: its obfuscated
 * class name must never reach a status.
 */
class FcmInstallationsException(
    val status: String,
    message: String,
) : Exception(message)

/** A fetched FCM token bound to the installation-reset generation it was fetched in. */
data class FcmTokenResult(val token: String, val resetGeneration: Long)

/**
 * Whether a token delivered outside a fetch (onNewToken/auto-init) may
 * register directly, decided at the moment Firebase delivers it. Refused
 * while a fetch or reset runs, when it is the known pre-reset token, and
 * after a reset until a fetch has confirmed the current token
 * ([currentToken] null with [resetGeneration] > 0): an unknown token then
 * cannot be told apart from a pre-reset one, so the fetch decides.
 */
fun acceptsExternalFcmToken(
    token: String,
    staleToken: String?,
    currentToken: String?,
    resetGeneration: Long,
    resetInProgress: Boolean,
    fetchInProgress: Boolean,
): Boolean =
    token.isNotBlank() &&
        !resetInProgress &&
        !fetchInProgress &&
        token != staleToken &&
        !(resetGeneration > 0 && currentToken == null)

/**
 * Whether a token bound to [capturedGeneration] is still the current token:
 * no reset since capture, none running, and still the known current token.
 * Checked again after registerDevice, before any fcm ok status is written.
 */
fun isFcmTokenCurrent(
    token: String,
    capturedGeneration: Long,
    resetGeneration: Long,
    resetInProgress: Boolean,
    currentToken: String?,
    staleToken: String?,
): Boolean =
    capturedGeneration == resetGeneration &&
        !resetInProgress &&
        token == currentToken &&
        token != staleToken

private val TRANSIENT_FCM_INSTALLATIONS_STATUSES = setOf("UNAVAILABLE", "TOO_MANY_REQUESTS")

private val TRANSIENT_FCM_TOKEN_MARKERS =
    listOf(
        "SERVICE_NOT_AVAILABLE",
        "MISSING_INSTANCEID_SERVICE",
        "TOO_MANY_REGISTRATIONS",
        "INTERNAL_SERVER_ERROR",
    )

/** The Installations Status name in the cause chain, when one was normalized. */
fun fcmInstallationsStatus(error: Throwable): String? =
    generateSequence(error) { it.cause }
        .filterIsInstance<FcmInstallationsException>()
        .firstOrNull()
        ?.status

/**
 * Only named Play services failures, transient Installations statuses, and
 * a hung token task are worth retrying. An Installations status decides
 * exclusively when present: UNAVAILABLE and TOO_MANY_REQUESTS retry,
 * BAD_CONFIG stops named. FIS_AUTH_ERROR is handled separately with an
 * installation reset, and a plain IOException proves nothing transient, so
 * both stop and surface.
 */
fun isTransientFcmTokenError(error: Throwable): Boolean {
    if (error is java.util.concurrent.TimeoutException) return true
    fcmInstallationsStatus(error)?.let { status ->
        return status in TRANSIENT_FCM_INSTALLATIONS_STATUSES
    }
    val text = generateSequence(error) { it.cause }
        .joinToString(" ") { "${it.javaClass.simpleName} ${it.message.orEmpty()}" }
    return TRANSIENT_FCM_TOKEN_MARKERS.any { it in text }
}

/**
 * Firebase Installations rejected the installation auth token. Recovery
 * inside one fetch is bounded by [fcmAuthRecovery]: one installation
 * reset, then one forced auth-token refresh, then token retries with
 * backoff inside the attempt budget. A later fetch may delete again only
 * after [FCM_INSTALLATION_DELETE_COOLDOWN_MS] since the last delete
 * attempt, so startup fetches and manual Retry taps cannot churn the
 * installation while Installations answers UNAVAILABLE; inside that
 * cooldown the forced refresh is the recovery, because clearing only the
 * FCM token and asking again reuses the same rejected auth token and
 * fails identically.
 */
fun isFirebaseInstallationsAuthError(error: Throwable): Boolean =
    generateSequence(error) { it.cause }
        .any { "FIS_AUTH_ERROR" in it.message.orEmpty() }

/**
 * Minimum gap between two Firebase installation delete attempts.
 * Deleting and re-registering an installation is the heaviest
 * Installations operation; repeating it on every fetch (startup, manual
 * Retry, one coordinator per account) while the service answers
 * UNAVAILABLE keeps the installation from ever stabilizing and plausibly
 * extends the throttling. Inside the gap a FIS_AUTH_ERROR retry does not
 * delete again; it force-refreshes the auth token of the installation
 * the recent delete already replaced and clears the FCM token, because
 * asking Messaging again with the same rejected auth token can only fail
 * the same way.
 */
const val FCM_INSTALLATION_DELETE_COOLDOWN_MS = 10 * 60_000L

/**
 * Whether an installation delete may run now, given the last attempt.
 * Attempts count, not only successes: a delete that keeps failing
 * UNAVAILABLE across fetches is the same churn, and spacing it out is
 * what lets the throttling clear. No recorded attempt allows it; a clock
 * that moved backwards cannot prove the gap elapsed, so it also allows
 * it instead of blocking resets until wall time catches up.
 */
fun fcmInstallationDeleteAllowed(lastDeleteAttemptAtMs: Long, nowMs: Long): Boolean =
    lastDeleteAttemptAtMs <= 0L ||
        nowMs < lastDeleteAttemptAtMs ||
        nowMs - lastDeleteAttemptAtMs >= FCM_INSTALLATION_DELETE_COOLDOWN_MS

/** One step of the FIS_AUTH_ERROR recovery, in execution order. */
enum class FcmResetStep { DeleteInstallation, RefreshAuthToken, DeleteToken }

/**
 * What one FIS_AUTH_ERROR inside a token fetch does next. The reset runs
 * first; a FIS_AUTH_ERROR after it means the replacement installation's
 * cached auth token is the rejected piece, so the auth token is
 * force-refreshed once instead of deleting again or giving up. A further
 * FIS_AUTH_ERROR retries the token fetch after backoff, giving the fresh
 * installation time to settle, until the attempt budget is spent.
 */
enum class FcmAuthRecovery {
    ResetInstallation,
    RefreshAuthToken,
    RetryAfterBackoff,
    GiveUp,
}

fun fcmAuthRecovery(
    attempt: Int,
    totalAttempts: Int,
    installationResetDone: Boolean,
    authRefreshDone: Boolean,
): FcmAuthRecovery =
    when {
        attempt >= totalAttempts -> FcmAuthRecovery.GiveUp
        !installationResetDone -> FcmAuthRecovery.ResetInstallation
        !authRefreshDone -> FcmAuthRecovery.RefreshAuthToken
        else -> FcmAuthRecovery.RetryAfterBackoff
    }

/**
 * Recovery steps still to run. A step that already succeeded in this
 * fetch never runs again: re-deleting after a later step failed
 * UNAVAILABLE destroys the fresh installation the failed step may just
 * have created server-side, and the next force-refresh then fails the
 * same way. A delete blocked by the cooldown is likewise left out. The
 * auth-refresh recovery never deletes the installation; it mints a fresh
 * auth token for the installation that already replaced the deleted
 * one, then clears the FCM token so the retry registers against it.
 */
fun fcmResetStepsRemaining(
    installationDeleted: Boolean,
    tokenDeleted: Boolean,
    deleteAllowed: Boolean,
    authRefreshPending: Boolean = false,
    authRefreshed: Boolean = false,
): List<FcmResetStep> =
    buildList {
        if (authRefreshPending) {
            if (!authRefreshed) add(FcmResetStep.RefreshAuthToken)
        } else if (deleteAllowed && !installationDeleted) {
            add(FcmResetStep.DeleteInstallation)
        }
        if (!tokenDeleted) add(FcmResetStep.DeleteToken)
    }

/**
 * One-line error detail naming the deepest cause plus every segment that
 * carries the diagnosis: an FIS_AUTH_ERROR wrapper, each normalized
 * Installations failure with its Status, and every suppressed reset-step
 * failure, Installations or not. Installations segments come right after
 * the wrapper and the cap leaves room for all three reset steps, so no
 * step or status is truncated out of the final status.
 */
private fun causeDetail(error: Throwable): String {
    val chain = generateSequence(error) { it.cause }.toList()
    val deepest = chain.lastOrNull { !it.message.isNullOrBlank() } ?: error
    val segments = LinkedHashSet<Throwable>()
    chain.forEach { entry ->
        if (
            entry === deepest ||
            entry is FcmInstallationsException ||
            "FIS_AUTH_ERROR" in entry.message.orEmpty()
        ) {
            segments.add(entry)
        }
    }
    val suppressed = chain.flatMap { it.suppressed.toList() }
    suppressed.filterIsInstance<FcmInstallationsException>().forEach { segments.add(it) }
    suppressed.forEach { entry ->
        if (!entry.message.isNullOrBlank()) segments.add(entry)
    }
    return segments
        .joinToString(" <- ") { entry ->
            if (entry is FcmInstallationsException) {
                "FirebaseInstallationsException(${entry.status}): ${entry.message.orEmpty()}"
            } else {
                "${entry.javaClass.simpleName}: ${entry.message.orEmpty()}"
            }
        }
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(640)
}

/** Honest one-line status for the Notifications Retry tile: cause chain, named. */
fun fcmTokenFailureStatus(error: Throwable): String =
    "fcm token unavailable: ${causeDetail(error)}"

/** Per-attempt status written as each attempt starts or fails, never only at the end. */
fun fcmTokenAttemptStatus(attempt: Int, total: Int, error: Throwable? = null): String =
    if (error == null) {
        "fcm token fetching (attempt $attempt/$total)"
    } else {
        "fcm token attempt $attempt/$total failed: ${causeDetail(error)}"
    }

/** Named status while the one allowed Firebase installation reset runs. */
fun fcmTokenResetStatus(attempt: Int, total: Int, error: Throwable): String =
    "fcm token attempt $attempt/$total failed: ${causeDetail(error)}; " +
        "resetting Firebase installation once"

/**
 * Named status when FIS_AUTH_ERROR recurs inside the delete cooldown: a
 * delete was already attempted recently, so this fetch clears only the
 * FCM token and asks Messaging again instead of deleting again.
 */
fun fcmTokenResetSkippedStatus(attempt: Int, total: Int, error: Throwable): String =
    "fcm token attempt $attempt/$total failed: ${causeDetail(error)}; " +
        "Firebase installation reset was already attempted recently, " +
        "not deleting it again"

/** Named status while the forced installation auth-token refresh runs. */
fun fcmTokenAuthRefreshStatus(attempt: Int, total: Int, error: Throwable): String =
    "fcm token attempt $attempt/$total failed: ${causeDetail(error)}; " +
        "refreshing Firebase installation auth token once"

/**
 * Final FIS_AUTH_ERROR after a cooldown-skipped delete, naming why no
 * second delete ran so the failure does not read as an unattempted reset.
 */
fun fcmAuthErrorAfterRecentReset(error: Throwable): java.io.IOException =
    java.io.IOException(
        "FIS_AUTH_ERROR (Firebase installation reset already attempted " +
            "recently; not deleting it again)",
        error,
    )

/**
 * Named status for a failed step inside the installation reset. A failed
 * delete leaves the stored installation untouched, so it must surface
 * instead of letting every retry fail identically in silence.
 */
fun fcmInstallationResetFailureStatus(step: String, error: Throwable): String =
    "fcm installation reset: $step failed: ${causeDetail(error)}"

/** Named status for a registration failure outside token fetch; never silent. */
fun pushRegistrationFailureStatus(error: Throwable): String =
    "push registration failed: ${causeDetail(error)}"

/** Force FCM and Off ignore distributor endpoints. Auto accepts one only when the plan selected UnifiedPush. */
fun acceptsUnifiedPushEndpoint(mode: PushProviderMode, register: PushTransport?): Boolean = when (mode) {
    PushProviderMode.Off, PushProviderMode.ForceFcm -> false
    PushProviderMode.ForceUnifiedPush -> true
    PushProviderMode.Auto -> register == PushTransport.UnifiedPush
}

fun showsUnifiedPushSettings(mode: PushProviderMode, playServices: Boolean, transport: String): Boolean =
    when (mode) {
        PushProviderMode.ForceUnifiedPush -> true
        PushProviderMode.Auto -> !playServices || transport == "simple" || transport == "webpush"
        else -> false
    }

private fun jsonStringField(json: String, name: String): String {
    val key = "\"$name\":\""
    val start = json.indexOf(key)
    if (start < 0) return ""
    val from = start + key.length
    val end = json.indexOf('"', from)
    if (end < 0) return ""
    return json.substring(from, end)
}

/**
 * Auto uses FCM only when Play services and Firebase are both configured.
 * Force FCM without Play services falls back to Auto and explains why.
 * Force UnifiedPush never selects FCM. Off registers nothing.
 */
fun planPushProvider(
    requested: PushProviderMode,
    playServices: Boolean,
    firebaseConfigured: Boolean,
    unifiedPushAvailable: Boolean,
): PushProviderPlan {
    if (requested == PushProviderMode.Off) {
        return PushProviderPlan(mode = PushProviderMode.Off, status = "push off")
    }
    val coerced = requested == PushProviderMode.ForceFcm && !playServices
    val mode = if (coerced) PushProviderMode.Auto else requested
    return when (mode) {
        PushProviderMode.Off -> PushProviderPlan(mode = mode, status = "push off")
        PushProviderMode.ForceFcm -> PushProviderPlan(mode = mode, register = PushTransport.Fcm)
        PushProviderMode.ForceUnifiedPush -> PushProviderPlan(
            mode = mode,
            register = PushTransport.UnifiedPush,
        )
        PushProviderMode.Auto -> when {
            playServices && firebaseConfigured -> PushProviderPlan(mode = mode, register = PushTransport.Fcm)
            unifiedPushAvailable -> PushProviderPlan(
                mode = mode,
                register = PushTransport.UnifiedPush,
                status = if (coerced) PLAY_SERVICES_UNAVAILABLE else null,
            )
            else -> PushProviderPlan(
                mode = mode,
                status = if (coerced) "$PLAY_SERVICES_UNAVAILABLE. $NO_PUSH_STATUS" else NO_PUSH_STATUS,
            )
        }
    }
}

/** UnifiedPush Web Push JSON (token_type=10), else simple-push endpoint (token_type=4). */
fun webPushRegistration(endpoint: String, p256dh: String?, auth: String?): Pair<PushTokenType, String> {
    if (p256dh.isNullOrBlank() || auth.isNullOrBlank()) {
        return PushTokenType.Simple to endpoint
    }
    val json = buildString {
        append("{\"endpoint\":")
        append(jsonStringLiteral(endpoint))
        append(",\"keys\":{\"p256dh\":")
        append(jsonStringLiteral(p256dh))
        append(",\"auth\":")
        append(jsonStringLiteral(auth))
        append("}}")
    }
    return PushTokenType.WebPush to json
}

/**
 * Previous device registration to drop before registering [nextType].
 * Same type and token is a refresh and must not unregister.
 * Leaving UnifiedPush for FCM also drops the distributor registration.
 */
data class PushRegistrationChange(
    val previous: Pair<PushTokenType, String>? = null,
    val unregisterUnifiedPush: Boolean = false,
)

fun pushRegistrationChange(
    previousType: PushTokenType?,
    previousToken: String,
    nextType: PushTokenType,
    nextToken: String,
): PushRegistrationChange {
    if (previousType == null || previousToken.isBlank()) return PushRegistrationChange()
    if (previousType == nextType && previousToken == nextToken) return PushRegistrationChange()
    return PushRegistrationChange(
        previous = previousType to previousToken,
        unregisterUnifiedPush = previousType != PushTokenType.Fcm && nextType == PushTokenType.Fcm,
    )
}

private fun jsonStringLiteral(value: String): String =
    buildString(value.length + 2) {
        append('"')
        value.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                else -> append(ch)
            }
        }
        append('"')
    }
