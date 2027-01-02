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

private val TRANSIENT_FCM_INSTALLATIONS_STATUSES = setOf("UNAVAILABLE", "TOO_MANY_REQUESTS")

private val TRANSIENT_FCM_TOKEN_MARKERS =
    listOf(
        "SERVICE_NOT_AVAILABLE",
        "MISSING_INSTANCEID_SERVICE",
        "TOO_MANY_REGISTRATIONS",
        "INTERNAL_SERVER_ERROR",
    )

/**
 * Every throwable reachable through causes and suppressed errors, each
 * once. Messaging can park the Installations failure in either place, and
 * the status behind FIS_AUTH_ERROR must not be lost to that choice.
 */
private fun errorChain(error: Throwable): List<Throwable> {
    val seen = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Throwable, Boolean>())
    val chain = mutableListOf<Throwable>()
    fun visit(entry: Throwable) {
        if (!seen.add(entry)) return
        chain.add(entry)
        entry.cause?.let(::visit)
        entry.suppressed.forEach(::visit)
    }
    visit(error)
    return chain
}

/** The Installations Status name behind [error], when one was normalized. */
fun fcmInstallationsStatus(error: Throwable): String? =
    errorChain(error)
        .filterIsInstance<FcmInstallationsException>()
        .firstOrNull()
        ?.status

/**
 * Whether a token failure is the kind that can clear by leaving Firebase
 * Installations alone for a while: UNAVAILABLE, TOO_MANY_REQUESTS, an
 * FIS_AUTH_ERROR marker, a named Play services failure, or a hung token
 * task. An Installations status decides exclusively when present, so
 * BAD_CONFIG wrapped in FIS_AUTH_ERROR is not transient. This only
 * classifies the failure for the escalating pause in app/full; it never
 * authorizes an immediate retry or a force-refresh. Abandoning the
 * local installation entry has its own narrower gate below. A plain
 * IOException proves nothing transient.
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
    val text = errorChain(error)
        .joinToString(" ") { "${it.javaClass.simpleName} ${it.message.orEmpty()}" }
    return TRANSIENT_FCM_TOKEN_MARKERS.any { it in text }
}

/**
 * Firebase Installations could not supply an auth token for the token
 * request. The marker alone does not prove the installation auth token
 * was rejected: Messaging surfaces it for Installations failures in
 * general, including UNAVAILABLE, where the service is refusing requests
 * rather than rejecting this installation. It therefore never triggers
 * a force-refresh, and it opens abandoning the local installation
 * entry only through the narrower gate below.
 */
fun isFirebaseInstallationsAuthError(error: Throwable): Boolean =
    errorChain(error)
        .any { "FIS_AUTH_ERROR" in it.message.orEmpty() }

/**
 * Whether the local Firebase installation entry may be abandoned once
 * after this token failure, so the SDK registers like the first time
 * on the next fetch after the pause. Deleting the installation on the
 * server is not this recovery: that delete authenticates with the
 * stored refresh token of the very entry being rejected, and it has
 * already failed repeatedly on the affected phone. The local entry is
 * the SDK's own JSON record; writing it back in the NOT_GENERATED
 * state the SDK itself writes after a delete or an auth error makes
 * the next token request generate a fresh FID and create a fresh
 * installation, a request that needs no permission from the old
 * entry. The gate opens only for FIS_AUTH_ERROR with no Installations
 * status, or with UNAVAILABLE, where the cached auth token can be the
 * rejected piece the token request keeps reusing. TOO_MANY_REQUESTS
 * is the service explicitly asking for silence and BAD_CONFIG is a
 * config rejection a fresh entry cannot fix, so neither opens it, and
 * a failure without the FIS_AUTH_ERROR marker never does. Once the
 * local entry has been abandoned in this run of failures it is never
 * abandoned again; a token arriving ends the run and clears the mark.
 */
fun shouldAbandonLocalFcmInstallationAfterFailure(
    error: Throwable,
    localEntryAlreadyAbandoned: Boolean,
): Boolean {
    if (localEntryAlreadyAbandoned) return false
    if (!isFirebaseInstallationsAuthError(error)) return false
    val status = fcmInstallationsStatus(error)
    return status == null || status == "UNAVAILABLE"
}

/**
 * The SDK's local installation entry file name for a FirebaseApp
 * persistence key, as written by the Android SDK's
 * PersistedInstallation in the no-backup files directory.
 */
fun fcmLocalInstallationEntryFileName(persistenceKey: String): String =
    "PersistedInstallation.$persistenceKey.json"

/**
 * RegistrationStatus ordinal the SDK persists for NOT_GENERATED. The
 * SDK notes the ordinals are written to local storage and must never
 * change; from this state the next request generates a fresh FID
 * instead of attempting the legacy IID migration a missing entry
 * would trigger.
 */
const val FCM_LOCAL_INSTALLATION_NOT_GENERATED_STATUS = 1

/**
 * Silence after an Installations failure before the next token request,
 * doubling per consecutive failure: 30 minutes, 1, 2, then 4 hours,
 * capped at 6 hours. UNAVAILABLE and TOO_MANY_REQUESTS mean the service
 * is refusing requests, and every extra ask (a plain retry seconds
 * later, a manual Retry inside a short pause, one fetch per account at
 * startup or on resume) is another request against the same
 * installation that can keep the refusal alive. One request per pause,
 * with the pause growing while the refusal lasts, is what lets it
 * clear. The pause binds manual Retry exactly like automatic fetches;
 * the coordinator schedules one automatic attempt when it elapses, and
 * a token auto-init delivers meanwhile still registers and clears it.
 */
const val FCM_TOKEN_FETCH_COOLDOWN_MS = 30 * 60_000L
const val FCM_TOKEN_FETCH_COOLDOWN_MAX_MS = 6 * 60 * 60_000L

/** Pause length for the [consecutiveFailures]-th failure in a row. */
fun fcmInstallationsPauseMs(consecutiveFailures: Int): Long {
    var pauseMs = FCM_TOKEN_FETCH_COOLDOWN_MS
    repeat((consecutiveFailures - 1).coerceIn(0, 10)) {
        pauseMs = (pauseMs * 2).coerceAtMost(FCM_TOKEN_FETCH_COOLDOWN_MAX_MS)
    }
    return pauseMs
}

/**
 * Milliseconds a token fetch must still wait, given the last
 * Installations failure and how many failures ran in a row. No recorded
 * failure allows the fetch; a clock that moved backwards cannot prove
 * the pause elapsed, so it also allows it instead of blocking fetches
 * until wall time catches up.
 */
fun fcmTokenFetchBlockedForMs(
    lastFailureAtMs: Long,
    nowMs: Long,
    consecutiveFailures: Int = 1,
): Long =
    if (lastFailureAtMs <= 0L || nowMs < lastFailureAtMs) {
        0L
    } else {
        (fcmInstallationsPauseMs(consecutiveFailures) - (nowMs - lastFailureAtMs))
            .coerceAtLeast(0L)
    }

/**
 * Pure error log: the throwable chain exactly as it is, every entry in
 * order, joined with " <- ". No sentence is added around it. An entry
 * with no message shows its class name alone. A normalized
 * Installations failure shows the original class name with its real
 * Status, because the normalized class is this app's own carrier.
 * A lone IOException whose message is itself a pure error log is the
 * recorded failure rethrown while the pause runs; it shows that log
 * exactly, without a second wrapper around it.
 */
private fun causeDetail(error: Throwable): String {
    val chain = errorChain(error)
    if (chain.size == 1 && error is java.io.IOException) {
        error.message?.trim()?.takeIf { isFcmErrorLog(it) }?.let { return it }
    }
    return chain.joinToString(" <- ") { entry ->
        val message = entry.message?.trim().orEmpty()
        when {
            entry is FcmInstallationsException && message.isEmpty() ->
                "FirebaseInstallationsException(${entry.status})"
            entry is FcmInstallationsException ->
                "FirebaseInstallationsException(${entry.status}): $message"
            message.isEmpty() -> entry.javaClass.simpleName
            else -> "${entry.javaClass.simpleName}: $message"
        }
    }
}

private val FCM_ERROR_LOG_REGEX =
    Regex(
        "^[A-Z][A-Za-z0-9_.]*(Exception|Error)" +
            "(\\([A-Z][A-Z0-9_]*\\))?(: .*)?$",
        RegexOption.DOT_MATCHES_ALL,
    )

/** Whether [log] is a pure FCM error log: a throwable chain, nothing else. */
fun isFcmErrorLog(log: String): Boolean = FCM_ERROR_LOG_REGEX.matches(log.trim())

// Sentences a status recorded before the pure log added around the
// throwable chain. Each one is stripped exactly as it was written, so
// the chain recorded inside survives whole and verbatim; nothing is
// synthesized in its place.
private val LEGACY_FCM_SUFFIX_REGEX =
    Regex(
        " \\((status Firebase Installations di belakangnya: " +
            "[A-Z][A-Z0-9_]*|Firebase tidak memberikan status " +
            "Installations di belakang FIS_AUTH_ERROR ini)\\)$",
    )
private val LEGACY_FCM_PAUSE_REGEX =
    Regex("Firebase Installations sedang jeda \\d+ menit lagi sesudah ")
private val LEGACY_FCM_PAUSE_ADVICE_SUFFIXES =
    listOf(
        "; Retry tidak meminta lagi selama jeda supaya penolakan " +
            "Firebase tidak makin lama, permintaan berikutnya jalan " +
            "otomatis sesudah jeda selesai",
        "; belum meminta lagi ke Firebase",
    )
private val LEGACY_FCM_ABANDON_PREFIXES =
    listOf(
        "IOException: FIS_AUTH_ERROR: catatan installation Firebase " +
            "lama di HP sudah ditinggalkan sekali; token FCM diminta " +
            "lagi sesudah jeda dan SDK mendaftar seperti pertama kali <- ",
        "IOException: FIS_AUTH_ERROR: meninggalkan catatan " +
            "installation Firebase lama di HP gagal; token FCM diminta " +
            "lagi sesudah jeda <- ",
    )
private val LEGACY_FCM_CHAIN_START_REGEX =
    Regex(
        "[A-Z][A-Za-z0-9_.]*(Exception|Error)" +
            "(\\([A-Z][A-Z0-9_]*\\))?(: | <- |$)",
    )

/**
 * The pure error log to show for [log], or null when [log] is not an
 * FCM error status. A status recorded before the pure log carries
 * added sentences around the chain; only those sentences are removed
 * and the throwable chain recorded inside it is shown whole, exactly
 * as recorded, wrapper entries included.
 */
fun fcmErrorLog(log: String): String? {
    var text = LEGACY_FCM_SUFFIX_REGEX.replace(log.trim(), "")
    // A pause status recorded the earlier failure inside its own
    // sentence; that recorded failure is the real log. Its detail
    // can carry the parenthetical before the advice, and the pause
    // status itself can carry one after it, so the suffix strip
    // runs on both sides of the pause unwrap.
    LEGACY_FCM_PAUSE_REGEX.find(text)?.let { pause ->
        text = text.substring(pause.range.last + 1)
        LEGACY_FCM_PAUSE_ADVICE_SUFFIXES.forEach { advice ->
            text = text.removeSuffix(advice)
        }
    }
    text = LEGACY_FCM_SUFFIX_REGEX.replace(text, "")
    val legacy =
        text.startsWith("Token FCM") ||
            text.startsWith("Permintaan token FCM") ||
            text.startsWith("Percobaan token FCM")
    var chain =
        if (legacy) {
            val start =
                LEGACY_FCM_CHAIN_START_REGEX.find(text) ?: return null
            text.substring(start.range.first)
        } else {
            text
        }
    LEGACY_FCM_ABANDON_PREFIXES.forEach { prefix ->
        chain = chain.removePrefix(prefix)
    }
    return chain.takeIf { isFcmErrorLog(it) }
}

/** Final status for the Notifications Retry tile: the pure error log. */
fun fcmTokenFailureStatus(error: Throwable): String = causeDetail(error)

/**
 * Attempt status written as the attempt starts or fails, never only at
 * the end. A fetch is one attempt, so a total of one carries no count.
 * A failed attempt shows the pure error log.
 */
fun fcmTokenAttemptStatus(attempt: Int, total: Int, error: Throwable? = null): String =
    when {
        error == null && total <= 1 -> "Meminta token FCM"
        error == null -> "Meminta token FCM (percobaan $attempt/$total)"
        else -> causeDetail(error)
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
 * Auto uses FCM when Play services is present. The caller tries to start
 * Firebase before asking for this plan; when that start failed it passes
 * [firebaseInitError] and the plan stays on FCM with the failure named,
 * instead of quietly diverting to UnifiedPush and hiding an FCM error
 * behind a working fallback. Without Play services Auto may still use
 * UnifiedPush. Force FCM without Play services falls back to Auto and
 * explains why. Force UnifiedPush never selects FCM. Off registers
 * nothing.
 */
fun planPushProvider(
    requested: PushProviderMode,
    playServices: Boolean,
    firebaseConfigured: Boolean,
    unifiedPushAvailable: Boolean,
    firebaseInitError: String? = null,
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
            playServices && firebaseInitError != null -> PushProviderPlan(
                mode = mode,
                register = PushTransport.Fcm,
                status = firebaseInitError,
            )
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
