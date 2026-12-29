package id.vern.zetagram.core.models

data class CallProtocol(
    val udpP2p: Boolean,
    val udpReflector: Boolean,
    val minLayer: Int,
    val maxLayer: Int,
    val libraryVersions: List<String>,
)

class CallConnection(
    val id: Long,
    val ip: String,
    val ipv6: String,
    val port: Int,
    val tcp: Boolean,
    val turn: Boolean,
    val stun: Boolean,
    val peerTag: ByteArray,
    val username: String,
    val password: String,
)

enum class PhoneCallState {
    EMPTY,
    WAITING,
    REQUESTED,
    ACCEPTED,
    ACTIVE,
    DISCARDED,
}

enum class CallDiscardReason(val wireName: String) {
    MISSED("missed"),
    DISCONNECT("disconnect"),
    HANGUP("hangup"),
    BUSY("busy"),
    MIGRATE_CONFERENCE_CALL("migrate_conference_call"),
}

class PhoneCall(
    val state: PhoneCallState,
    val id: Long,
    val accessHash: Long,
    val video: Boolean,
    val conferenceSupported: Boolean,
    val date: Int,
    val adminId: Long,
    val participantId: Long,
    val gAHash: ByteArray,
    val gB: ByteArray,
    val gAOrB: ByteArray,
    val keyFingerprint: Long,
    val protocol: CallProtocol?,
    val connections: List<CallConnection>,
    val p2pAllowed: Boolean,
    val startDate: Int,
    val receiveDate: Int?,
    val discardReason: String,
    val duration: Int?,
    val needRating: Boolean,
    val needDebug: Boolean,
    val customParametersJson: String?,
)

/** `messages.getDhConfig` result; [notModified] means reuse cached [g]/[p]. */
class DhConfig(
    val notModified: Boolean,
    val g: Int,
    val p: ByteArray,
    val version: Int,
    val random: ByteArray,
)

/** DH exponent held natively; [publicHash] is SHA-256 of [publicValue]. */
class CallDhSession(
    val sessionId: Long,
    val publicValue: ByteArray,
    val publicHash: ByteArray,
)

/** Derived 256-byte call key. Zero [key] after handing it to the media stack. */
class CallKey(
    val key: ByteArray,
    val keyFingerprint: Long,
)
