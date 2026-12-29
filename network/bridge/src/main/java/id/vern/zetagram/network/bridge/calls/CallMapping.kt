package id.vern.zetagram.network.bridge.calls

import id.vern.zetagram.core.models.CallConnection
import id.vern.zetagram.core.models.CallDhSession
import id.vern.zetagram.core.models.CallHistoryEntry
import id.vern.zetagram.core.models.CallHistoryPage
import id.vern.zetagram.core.models.CallKey
import id.vern.zetagram.core.models.CallProtocol
import id.vern.zetagram.core.models.DhConfig
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.PhoneCall
import id.vern.zetagram.core.models.PhoneCallState
import uniffi.monogram_mtproto.CallDhSessionDto
import uniffi.monogram_mtproto.CallHistoryPageDto
import uniffi.monogram_mtproto.CallKeyDto
import uniffi.monogram_mtproto.CallProtocolDto
import uniffi.monogram_mtproto.DhConfigDto
import uniffi.monogram_mtproto.PhoneCallDto

internal fun CallProtocol.toDto() = CallProtocolDto(
    udpP2p = udpP2p,
    udpReflector = udpReflector,
    minLayer = minLayer,
    maxLayer = maxLayer,
    libraryVersions = libraryVersions,
)

internal fun PhoneCallDto.toModel() = PhoneCall(
    state = when (state) {
        "empty" -> PhoneCallState.EMPTY
        "waiting" -> PhoneCallState.WAITING
        "requested" -> PhoneCallState.REQUESTED
        "accepted" -> PhoneCallState.ACCEPTED
        "active" -> PhoneCallState.ACTIVE
        "discarded" -> PhoneCallState.DISCARDED
        else -> error("Unknown phone call state $state")
    },
    id = id,
    accessHash = accessHash,
    video = video,
    conferenceSupported = conferenceSupported,
    date = date,
    adminId = adminId,
    participantId = participantId,
    gAHash = gAHash,
    gB = gB,
    gAOrB = gAOrB,
    keyFingerprint = keyFingerprint,
    protocol = protocol?.let {
        CallProtocol(
            udpP2p = it.udpP2p,
            udpReflector = it.udpReflector,
            minLayer = it.minLayer,
            maxLayer = it.maxLayer,
            libraryVersions = it.libraryVersions,
        )
    },
    connections = connections.map {
        CallConnection(
            id = it.id,
            ip = it.ip,
            ipv6 = it.ipv6,
            port = it.port,
            tcp = it.tcp,
            turn = it.turn,
            stun = it.stun,
            peerTag = it.peerTag,
            username = it.username,
            password = it.password,
        )
    },
    p2pAllowed = p2pAllowed,
    startDate = startDate,
    receiveDate = receiveDate,
    discardReason = discardReason,
    duration = duration,
    needRating = needRating,
    needDebug = needDebug,
    customParametersJson = customParametersJson,
)

internal fun DhConfigDto.toModel() = DhConfig(
    notModified = notModified,
    g = g,
    p = p,
    version = version,
    random = random,
)

internal fun CallDhSessionDto.toModel() = CallDhSession(
    sessionId = sessionId.toLong(),
    publicValue = publicValue,
    publicHash = publicHash,
)

internal fun CallKeyDto.toModel() = CallKey(
    key = key,
    keyFingerprint = keyFingerprint,
)

internal fun CallHistoryPageDto.toModel() = CallHistoryPage(
    entries = entries.map { entry ->
        CallHistoryEntry(
            messageId = entry.messageId,
            peerId = PeerId(entry.peerId),
            peerTitle = entry.peerTitle,
            date = entry.date,
            outgoing = entry.outgoing,
            video = entry.video,
            callId = entry.callId,
            discardReason = entry.discardReason,
            durationSeconds = entry.duration,
        )
    },
    totalCount = totalCount,
)
