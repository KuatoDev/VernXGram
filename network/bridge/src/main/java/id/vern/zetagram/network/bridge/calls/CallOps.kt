package id.vern.zetagram.network.bridge.calls

import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.CallDhSession
import id.vern.zetagram.core.models.CallDiscardReason
import id.vern.zetagram.core.models.CallHistoryPage
import id.vern.zetagram.core.models.CallKey
import id.vern.zetagram.core.models.CallProtocol
import id.vern.zetagram.core.models.DhConfig
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.PhoneCall

interface CallOps {
    suspend fun getCallConfig(): Outcome<String> =
        Outcome.Err("Call signaling unavailable")

    suspend fun requestCall(
        userId: PeerId,
        video: Boolean,
        randomId: Int,
        gAHash: ByteArray,
        protocol: CallProtocol,
    ): Outcome<PhoneCall> = Outcome.Err("Call signaling unavailable")

    suspend fun acceptCall(
        callId: Long,
        accessHash: Long,
        gB: ByteArray,
        protocol: CallProtocol,
    ): Outcome<PhoneCall> = Outcome.Err("Call signaling unavailable")

    suspend fun confirmCall(
        callId: Long,
        accessHash: Long,
        gA: ByteArray,
        keyFingerprint: Long,
        protocol: CallProtocol,
    ): Outcome<PhoneCall> = Outcome.Err("Call signaling unavailable")

    suspend fun receivedCall(
        callId: Long,
        accessHash: Long,
    ): Outcome<Boolean> = Outcome.Err("Call signaling unavailable")

    suspend fun discardCall(
        callId: Long,
        accessHash: Long,
        video: Boolean,
        duration: Int,
        reason: CallDiscardReason,
        connectionId: Long,
        conferenceSlug: String? = null,
    ): Outcome<PhoneCall?> = Outcome.Err("Call signaling unavailable")

    suspend fun sendCallSignalingData(
        callId: Long,
        accessHash: Long,
        data: ByteArray,
    ): Outcome<Boolean> = Outcome.Err("Call signaling unavailable")

    suspend fun setCallRating(
        callId: Long,
        accessHash: Long,
        userInitiative: Boolean,
        rating: Int,
        comment: String,
    ): Outcome<PhoneCall?> = Outcome.Err("Call signaling unavailable")

    suspend fun saveCallDebug(
        callId: Long,
        accessHash: Long,
        debugJson: String,
    ): Outcome<Boolean> = Outcome.Err("Call signaling unavailable")

    /** Pass the cached config version, or 0 when nothing is cached. */
    suspend fun getDhConfig(version: Int): Outcome<DhConfig> =
        Outcome.Err("Call DH unavailable")

    /** Exponent stays native; send [CallDhSession.publicHash] as `g_a_hash` or the public value as `g_b`. */
    suspend fun createCallDh(
        g: Int,
        p: ByteArray,
        serverRandom: ByteArray,
    ): Outcome<CallDhSession> = Outcome.Err("Call DH unavailable")

    /**
     * Consumes the session even on failure. The acceptor passes the received
     * `g_a_hash` as [expectedPublicHash]; the initiator passes null for `g_b`.
     */
    suspend fun deriveCallKey(
        sessionId: Long,
        peerPublic: ByteArray,
        expectedPublicHash: ByteArray?,
    ): Outcome<CallKey> = Outcome.Err("Call DH unavailable")

    suspend fun destroyCallDh(sessionId: Long) = Unit

    /**
     * Server call log, newest first. [offsetId] pages backwards from that
     * message id (0 for the first page); [missedOnly] uses the filter's
     * missed flag instead of filtering locally.
     */
    suspend fun getCallHistory(
        missedOnly: Boolean,
        offsetId: Int = 0,
        limit: Int = 50,
    ): Outcome<CallHistoryPage> = Outcome.Err("Call history unavailable")
}
