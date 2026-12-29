package id.vern.zetagram.network.bridge.calls

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.CallDhSession
import id.vern.zetagram.core.models.CallDiscardReason
import id.vern.zetagram.core.models.CallHistoryPage
import id.vern.zetagram.core.models.CallKey
import id.vern.zetagram.core.models.CallProtocol
import id.vern.zetagram.core.models.DhConfig
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.PhoneCall
import id.vern.zetagram.network.bridge.session.SessionCore

internal class CallApi(
    private val core: SessionCore,
) : CallOps {
    override suspend fun getCallConfig(): Outcome<String> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("call config failed") { handle ->
            core.native.getCallConfig(handle)
        }
    }

    override suspend fun requestCall(
        userId: PeerId,
        video: Boolean,
        randomId: Int,
        gAHash: ByteArray,
        protocol: CallProtocol,
    ): Outcome<PhoneCall> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("request call failed") { handle ->
            core.native.requestCall(
                handle,
                userId.value,
                video,
                randomId,
                gAHash,
                protocol.toDto(),
            ).toModel()
        }
    }

    override suspend fun acceptCall(
        callId: Long,
        accessHash: Long,
        gB: ByteArray,
        protocol: CallProtocol,
    ): Outcome<PhoneCall> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("accept call failed") { handle ->
            core.native.acceptCall(handle, callId, accessHash, gB, protocol.toDto()).toModel()
        }
    }

    override suspend fun confirmCall(
        callId: Long,
        accessHash: Long,
        gA: ByteArray,
        keyFingerprint: Long,
        protocol: CallProtocol,
    ): Outcome<PhoneCall> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("confirm call failed") { handle ->
            core.native.confirmCall(
                handle,
                callId,
                accessHash,
                gA,
                keyFingerprint,
                protocol.toDto(),
            ).toModel()
        }
    }

    override suspend fun receivedCall(
        callId: Long,
        accessHash: Long,
    ): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("received call failed") { handle ->
            core.native.receivedCall(handle, callId, accessHash)
        }
    }

    override suspend fun discardCall(
        callId: Long,
        accessHash: Long,
        video: Boolean,
        duration: Int,
        reason: CallDiscardReason,
        connectionId: Long,
        conferenceSlug: String?,
    ): Outcome<PhoneCall?> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("discard call failed") { handle ->
            core.native.discardCall(
                handle,
                callId,
                accessHash,
                video,
                duration,
                reason.wireName,
                connectionId,
                conferenceSlug,
            )?.toModel()
        }
    }

    override suspend fun sendCallSignalingData(
        callId: Long,
        accessHash: Long,
        data: ByteArray,
    ): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("send call signaling data failed") { handle ->
            core.native.sendCallSignalingData(handle, callId, accessHash, data)
        }
    }

    override suspend fun setCallRating(
        callId: Long,
        accessHash: Long,
        userInitiative: Boolean,
        rating: Int,
        comment: String,
    ): Outcome<PhoneCall?> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("set call rating failed") { handle ->
            core.native.setCallRating(
                handle,
                callId,
                accessHash,
                userInitiative,
                rating,
                comment,
            )?.toModel()
        }
    }

    override suspend fun saveCallDebug(
        callId: Long,
        accessHash: Long,
        debugJson: String,
    ): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("save call debug failed") { handle ->
            core.native.saveCallDebug(handle, callId, accessHash, debugJson)
        }
    }

    override suspend fun getDhConfig(version: Int): Outcome<DhConfig> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("get dh config failed") { handle ->
            core.native.getDhConfig(handle, version).toModel()
        }
    }

    override suspend fun createCallDh(
        g: Int,
        p: ByteArray,
        serverRandom: ByteArray,
    ): Outcome<CallDhSession> = core.rpcResult("create call dh failed", degradeHome = false) {
        withContext(Dispatchers.Default) {
            core.native.createCallDh(g, p, serverRandom).toModel()
        }
    }

    override suspend fun deriveCallKey(
        sessionId: Long,
        peerPublic: ByteArray,
        expectedPublicHash: ByteArray?,
    ): Outcome<CallKey> = core.rpcResult("derive call key failed", degradeHome = false) {
        withContext(Dispatchers.Default) {
            core.native.deriveCallKey(sessionId, peerPublic, expectedPublicHash).toModel()
        }
    }

    override suspend fun destroyCallDh(sessionId: Long) {
        core.native.destroyCallDh(sessionId)
    }

    override suspend fun getCallHistory(
        missedOnly: Boolean,
        offsetId: Int,
        limit: Int,
    ): Outcome<CallHistoryPage> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("call history failed") { handle ->
            core.native.searchCallHistory(handle, missedOnly, offsetId, limit).toModel()
        }
    }
}
