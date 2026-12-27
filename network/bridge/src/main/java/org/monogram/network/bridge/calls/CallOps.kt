package org.monogram.network.bridge.calls

import org.monogram.core.common.Outcome
import org.monogram.core.models.CallDiscardReason
import org.monogram.core.models.CallProtocol
import org.monogram.core.models.PeerId
import org.monogram.core.models.PhoneCall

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
}
