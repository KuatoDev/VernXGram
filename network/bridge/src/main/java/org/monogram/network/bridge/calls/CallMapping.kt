package org.monogram.network.bridge.calls

import org.monogram.core.models.CallConnection
import org.monogram.core.models.CallProtocol
import org.monogram.core.models.PhoneCall
import org.monogram.core.models.PhoneCallState
import uniffi.monogram_mtproto.CallProtocolDto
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
