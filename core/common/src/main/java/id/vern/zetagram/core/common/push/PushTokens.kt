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
 * Only named Play services failures, transient Installations statuses,
 * FIS_AUTH_ERROR, and a hung token task are worth one plain retry. An
 * Installations status decides exclusively when present: UNAVAILABLE and
 * TOO_MANY_REQUESTS retry, BAD_CONFIG stops named. FIS_AUTH_ERROR retries
 * the token request itself and nothing else: the Installations SDK clears
 * a rejected installation on its own and registers a fresh one on the
 * next request, so deleting the installation or force-refreshing its
 * auth token only adds Installations requests. A plain IOException
 * proves nothing transient and stops named.
 */
fun isTransientFcmTokenError(error: Throwable): Boolean {
    // The Installations status decides first and exclusively: a
    // BAD_CONFIG wrapped in an FIS_AUTH_ERROR marker stops named instead
    // of retrying on the marker, exactly as the contract above states.
    fcmInstallationsStatus(error)?.let { status ->
        return status in TRANSIENT_FCM_INSTALLATIONS_STATUSES
    }
    if (error is java.util.concurrent.TimeoutException) return true
    if (isFirebaseInstallationsAuthError(error)) return true
    val text = generateSequence(error) { it.cause }
        .joinToString(" ") { "${it.javaClass.simpleName} ${it.message.orEmpty()}" }
    return TRANSIENT_FCM_TOKEN_MARKERS.any { it in text }
}

/**
 * Firebase Installations could not supply an auth token for the token
 * request. The marker alone does not prove the installation auth token
 * was rejected: Messaging surfaces it for Installations failures in
 * general, including UNAVAILABLE. It must never trigger deleting the
 * installation or force-refreshing its auth token; both turn one failed
 * token request into a burst of Installations requests.
 */
fun isFirebaseInstallationsAuthError(error: Throwable): Boolean =
    generateSequence(error) { it.cause }
        .any { "FIS_AUTH_ERROR" in it.message.orEmpty() }

/**
 * Minimum silence between two token fetches after an Installations
 * failure. Startup, the hourly renew, one coordinator per account, and
 * manual Retry taps otherwise each re-ask Firebase within seconds, and
 * every ask is another Installations request against an installation
 * that just answered UNAVAILABLE. Inside the pause a fetch fails named
 * without touching Firebase; a token auto-init delivers meanwhile still
 * registers.
 */
const val FCM_TOKEN_FETCH_COOLDOWN_MS = 10 * 60_000L

/**
 * Milliseconds a token fetch must still wait, given the last
 * Installations failure. No recorded failure allows the fetch; a clock
 * that moved backwards cannot prove the pause elapsed, so it also
 * allows it instead of blocking fetches until wall time catches up.
 */
fun fcmTokenFetchBlockedForMs(lastFailureAtMs: Long, nowMs: Long): Long =
    if (lastFailureAtMs <= 0L || nowMs < lastFailureAtMs) {
        0L
    } else {
        (FCM_TOKEN_FETCH_COOLDOWN_MS - (nowMs - lastFailureAtMs)).coerceAtLeast(0L)
    }

/**
 * One-line error detail naming the deepest cause plus every segment that
 * carries the diagnosis: an FIS_AUTH_ERROR wrapper and each normalized
 * Installations failure with its Status.
 */
private fun causeDetail(error: Throwable): String {
    val chain = generateSequence(error) { it.cause }.toList()
    val deepest = chain.lastOrNull { !it.message.isNullOrBlank() } ?: error
    val segments = LinkedHashSet<Throwable>()
    chain.forEach { entry ->
        if (
            entry === deepest ||
            entry is FcmInstallationsException ||
            entry is FcmTokenDiagnosticFailure ||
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
            } else if (entry is FcmTokenDiagnosticFailure) {
                entry.diagnostic
            } else {
                "${entry.javaClass.simpleName}: ${entry.message.orEmpty()}"
            }
        }
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(640)
}

/**
 * A final token failure carrying the one-shot diagnostic taken when the
 * fetch gave up: the applicationId/projectId of the FirebaseOptions the
 * APK actually used and the result of one installations.id request. The
 * diagnostic rides the thrown failure so the final status and log keep
 * it; it is never a retry and never replaces the real cause.
 */
class FcmTokenDiagnosticFailure(
    val diagnostic: String,
    cause: Throwable,
) : Exception(diagnostic, cause)

/**
 * One-line final-failure diagnostic. Values come from the live
 * FirebaseOptions and the installations.id result; a value Firebase did
 * not supply is named missing, never invented or left blank.
 */
fun fcmInstallationsDiagnosticStatus(
    applicationId: String?,
    projectId: String?,
    installationIdResult: String?,
): String {
    fun value(raw: String?): String =
        raw?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotEmpty() } ?: "missing"
    return "fcm diagnostic applicationId=${value(applicationId)} " +
        "projectId=${value(projectId)} installations.id=${value(installationIdResult)}"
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
