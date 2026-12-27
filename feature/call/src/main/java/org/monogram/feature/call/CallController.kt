package org.monogram.feature.call

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.monogram.core.common.Outcome
import org.monogram.core.models.CallDiscardReason
import org.monogram.core.models.DhConfig
import org.monogram.core.models.PeerId
import org.monogram.core.models.PhoneCall
import org.monogram.core.models.PhoneCallState
import org.monogram.network.bridge.MtprotoUpdate
import org.monogram.network.bridge.calls.CallOps
import java.security.SecureRandom

sealed class CallState {
    data object Idle : CallState()

    data class Outgoing(
        val peerId: PeerId,
        val video: Boolean,
        val callId: Long? = null,
    ) : CallState()

    data class Incoming(
        val callId: Long,
        val peerId: PeerId,
        val video: Boolean,
        val date: Int,
    ) : CallState()

    /**
     * Media stack started but ICE is not connected yet. A call is never
     * [Active] (and its timer never runs) before ICE connects.
     */
    data class Connecting(
        val callId: Long,
        val peerId: PeerId,
        val video: Boolean,
        val outgoing: Boolean,
        /** Four-emoji key verification; empty until the key is derived. */
        val emojiFingerprint: List<String> = emptyList(),
    ) : CallState()

    data class Active(
        val callId: Long,
        val peerId: PeerId,
        val video: Boolean,
        val outgoing: Boolean,
        val startedAtMillis: Long,
        /** Four-emoji key verification; empty until the key is derived. */
        val emojiFingerprint: List<String> = emptyList(),
    ) : CallState()

    data class Ended(val reason: String) : CallState()
    data class Failed(val message: String) : CallState()
}

/**
 * Orchestrates one 1:1 voice/video call: DH exchange and
 * request/accept/confirm/discard/received through [CallOps], encrypted
 * signaling relay, and the [CallEngine] media stack.
 *
 * Feed every [MtprotoUpdate] to [onUpdate] (live updates only; part 1
 * guarantees PhoneCallChanged/PhoneCallSignalingData are never replayed
 * from difference). A requested call whose [PhoneCall.date] is stale is
 * never rung: it is discarded as missed instead.
 *
 * Every in-flight operation captures the call generation; ending or
 * declining bumps it, so a late RPC result can never resurrect a call the
 * user already ended. Updates and signaling data that arrive before the
 * matching RPC returns (ACCEPTED before requestCall, ACTIVE before
 * acceptCall, signaling before the key exists) are buffered and applied,
 * never dropped.
 *
 * Live interop with a stock Telegram client is NOT proven yet (FAILED
 * until a real call connects both ways with audio/video).
 */
class CallController(
    context: Context,
    private val callOps: CallOps,
    private val scope: CoroutineScope,
    private val nowSeconds: () -> Long = { System.currentTimeMillis() / 1000 },
) : CallEngine.Listener {
    private val appContext = context.applicationContext
    val engine = CallEngine(appContext, this)

    private val _state = MutableStateFlow<CallState>(CallState.Idle)
    val state: StateFlow<CallState> = _state.asStateFlow()

    private var generation = 0
    private var dhConfigCache: DhConfig? = null
    private var dhSessionId: Long? = null
    private var dhPublicValue: ByteArray? = null
    private var pendingCall: PhoneCall? = null
    private var peerId: PeerId? = null
    private var videoCall: Boolean = false
    private var outgoingCall: Boolean = false
    private var encryptedSignaling: EncryptedSignaling? = null
    private var resendJob: Job? = null
    private var iceDisconnectJob: Job? = null
    private var activeSinceMillis: Long = 0L
    private var mediaEmoji: List<String> = emptyList()
    private var confirmStartedFor: Long? = null
    private var completeStartedFor: Long? = null
    /** Latest phone-call update seen before its RPC result was known. */
    private var bufferedCallUpdate: PhoneCall? = null
    /** Signaling packets seen before the encrypted channel exists. */
    private val bufferedSignaling = ArrayDeque<Pair<Long, ByteArray>>()

    private fun isCurrent(gen: Int): Boolean = gen == generation

    fun startOutgoing(peerId: PeerId, video: Boolean) {
        if (_state.value !is CallState.Idle &&
            _state.value !is CallState.Ended && _state.value !is CallState.Failed
        ) {
            return
        }
        val gen = ++generation
        this.peerId = peerId
        videoCall = video
        outgoingCall = true
        pendingCall = null
        bufferedCallUpdate = null
        bufferedSignaling.clear()
        _state.value = CallState.Outgoing(peerId, video)
        scope.launch {
            val dh = createDhSession(gen) ?: return@launch
            if (!isCurrent(gen)) return@launch
            val result = callOps.requestCall(
                userId = peerId,
                video = video,
                randomId = SecureRandom().nextInt(),
                gAHash = dh.publicHash,
                protocol = SignalingTranslator.callProtocol(),
            )
            if (!isCurrent(gen)) {
                // Ended/declined while requesting: hang the server call up
                // instead of resurrecting it.
                if (result is Outcome.Ok) discardQuietly(result.value, video)
                return@launch
            }
            when (result) {
                is Outcome.Ok -> onRequestResult(gen, peerId, video, result.value)
                is Outcome.Err -> fail("requestCall failed: ${result.message}", gen)
            }
        }
    }

    private suspend fun onRequestResult(
        gen: Int,
        peerId: PeerId,
        video: Boolean,
        requested: PhoneCall,
    ) {
        // An ACCEPTED/ACTIVE/DISCARDED update may have beaten the RPC back.
        val buffered = bufferedCallUpdate?.takeIf { it.id == requested.id }
        bufferedCallUpdate = null
        val call = when {
            buffered != null && buffered.state != PhoneCallState.WAITING -> buffered
            else -> requested
        }
        pendingCall = call
        when (call.state) {
            PhoneCallState.WAITING, PhoneCallState.REQUESTED ->
                _state.value = CallState.Outgoing(peerId, video, call.id)

            PhoneCallState.ACCEPTED -> {
                _state.value = CallState.Outgoing(peerId, video, call.id)
                confirmOutgoing(gen, call)
            }

            PhoneCallState.DISCARDED ->
                teardown(CallState.Ended(call.discardReason.ifBlank { "discarded" }))

            else -> fail(
                "requestCall returned unexpected state ${call.state}; call aborted",
                gen,
            )
        }
    }

    /**
     * Registers an incoming requested call. Stale calls (old [PhoneCall.date],
     * e.g. surfaced by difference after being offline) never ring.
     */
    fun startIncoming(call: PhoneCall) {
        if (call.state != PhoneCallState.REQUESTED) return
        if (isStale(call, nowSeconds())) {
            scope.launch {
                callOps.discardCall(
                    callId = call.id,
                    accessHash = call.accessHash,
                    video = call.video,
                    duration = 0,
                    reason = CallDiscardReason.MISSED,
                    connectionId = 0,
                )
            }
            return
        }
        if (_state.value !is CallState.Idle &&
            _state.value !is CallState.Ended && _state.value !is CallState.Failed
        ) {
            scope.launch {
                callOps.discardCall(
                    callId = call.id,
                    accessHash = call.accessHash,
                    video = call.video,
                    duration = 0,
                    reason = CallDiscardReason.BUSY,
                    connectionId = 0,
                )
            }
            return
        }
        generation++
        pendingCall = call
        peerId = PeerId(call.adminId)
        videoCall = call.video
        outgoingCall = false
        bufferedCallUpdate = null
        bufferedSignaling.removeAll { it.first != call.id }
        _state.value = CallState.Incoming(
            callId = call.id,
            peerId = PeerId(call.adminId),
            video = call.video,
            date = call.date,
        )
        scope.launch {
            callOps.receivedCall(call.id, call.accessHash)
        }
    }

    fun accept() {
        val call = pendingCall ?: return
        if (_state.value !is CallState.Incoming) return
        val gen = generation
        _state.value = CallState.Connecting(
            callId = call.id,
            peerId = PeerId(call.adminId),
            video = call.video,
            outgoing = false,
        )
        scope.launch {
            val dh = createDhSession(gen) ?: return@launch
            if (!isCurrent(gen)) return@launch
            val result = callOps.acceptCall(
                callId = call.id,
                accessHash = call.accessHash,
                gB = dh.publicValue,
                protocol = SignalingTranslator.callProtocol(),
            )
            if (!isCurrent(gen)) {
                if (result is Outcome.Ok) discardQuietly(result.value, call.video)
                return@launch
            }
            when (result) {
                is Outcome.Ok -> onAcceptResult(gen, result.value)
                is Outcome.Err -> fail("acceptCall failed: ${result.message}", gen)
            }
        }
    }

    private suspend fun onAcceptResult(gen: Int, accepted: PhoneCall) {
        if (encryptedSignaling != null) {
            // ACTIVE update already completed the call while acceptCall was
            // in flight; never downgrade the active call to the accept result.
            if (accepted.state == PhoneCallState.DISCARDED) {
                teardown(CallState.Ended(accepted.discardReason.ifBlank { "discarded" }))
            }
            return
        }
        val buffered = bufferedCallUpdate?.takeIf { it.id == accepted.id }
            ?: pendingCall?.takeIf {
                it.id == accepted.id && it.state == PhoneCallState.ACTIVE
            }
        bufferedCallUpdate = null
        val call = if (buffered?.state == PhoneCallState.ACTIVE ||
            buffered?.state == PhoneCallState.DISCARDED
        ) {
            buffered
        } else {
            accepted
        }
        pendingCall = call
        when (call.state) {
            PhoneCallState.ACTIVE -> completeIncoming(gen, call)
            PhoneCallState.DISCARDED ->
                teardown(CallState.Ended(call.discardReason.ifBlank { "discarded" }))

            PhoneCallState.ACCEPTED, PhoneCallState.REQUESTED -> {
                // Wait for the ACTIVE update; it is buffered if it raced us.
            }

            else -> fail(
                "acceptCall returned unexpected state ${call.state}; call aborted",
                gen,
            )
        }
    }

    fun decline() {
        val call = pendingCall ?: return
        scope.launch {
            callOps.discardCall(
                callId = call.id,
                accessHash = call.accessHash,
                video = call.video,
                duration = 0,
                reason = CallDiscardReason.BUSY,
                connectionId = 0,
            )
        }
        teardown(CallState.Ended("declined"))
    }

    fun end() {
        val call = pendingCall
        if (call != null) {
            val durationSeconds = durationSeconds()
            scope.launch {
                callOps.discardCall(
                    callId = call.id,
                    accessHash = call.accessHash,
                    video = videoCall,
                    duration = durationSeconds,
                    reason = CallDiscardReason.HANGUP,
                    connectionId = call.connections.firstOrNull()?.id ?: 0,
                )
            }
        }
        // Even with no pendingCall yet (request in flight) teardown bumps
        // the generation, so the late result is discarded, not revived.
        teardown(CallState.Ended("hangup"))
    }

    fun onUpdate(update: MtprotoUpdate) {
        when (update) {
            is MtprotoUpdate.PhoneCallChanged -> onPhoneCallChanged(update.call)
            is MtprotoUpdate.PhoneCallSignalingData -> onSignalingData(update)
            else -> Unit
        }
    }

    override fun onLocalSignaling(message: SignalingMessage) {
        val signaling = encryptedSignaling ?: return
        val call = pendingCall ?: return
        val packet = try {
            signaling.sealMessage(SignalingCodec.encode(message))
        } catch (error: IllegalStateException) {
            fail(error.message ?: "signaling seal failed", generation)
            return
        }
        sendPacket(call, packet)
        ensureResendLoop()
    }

    override fun onEngineFailure(message: String) {
        if (_state.value.isLive()) fail(message, generation)
    }

    override fun onIceConnected() {
        iceDisconnectJob?.cancel()
        iceDisconnectJob = null
        val connecting = _state.value as? CallState.Connecting ?: return
        if (activeSinceMillis == 0L) activeSinceMillis = System.currentTimeMillis()
        _state.value = CallState.Active(
            callId = connecting.callId,
            peerId = connecting.peerId,
            video = connecting.video,
            outgoing = connecting.outgoing,
            startedAtMillis = activeSinceMillis,
            emojiFingerprint = connecting.emojiFingerprint,
        )
    }

    override fun onIceDisconnected() {
        val gen = generation
        val active = _state.value as? CallState.Active
        if (active != null) {
            _state.value = CallState.Connecting(
                callId = active.callId,
                peerId = active.peerId,
                video = active.video,
                outgoing = active.outgoing,
                emojiFingerprint = active.emojiFingerprint,
            )
        } else if (_state.value !is CallState.Connecting) {
            return
        }
        if (iceDisconnectJob?.isActive == true) return
        iceDisconnectJob = scope.launch {
            delay(ICE_DISCONNECT_TIMEOUT_MILLIS)
            if (!isCurrent(gen)) return@launch
            if (_state.value is CallState.Connecting && !engine.state.value.connected) {
                fail(
                    "ICE disconnected for ${ICE_DISCONNECT_TIMEOUT_MILLIS / 1000}s; " +
                        "call aborted",
                    gen,
                )
            }
        }
    }

    /** Keeps the furthest-advanced buffered update; never regresses. */
    private fun bufferCallUpdate(call: PhoneCall) {
        fun rank(state: PhoneCallState): Int = when (state) {
            PhoneCallState.EMPTY -> 0
            PhoneCallState.WAITING, PhoneCallState.REQUESTED -> 1
            PhoneCallState.ACCEPTED -> 2
            PhoneCallState.ACTIVE -> 3
            PhoneCallState.DISCARDED -> 4
        }
        val existing = bufferedCallUpdate
        if (existing == null || existing.id != call.id ||
            rank(call.state) >= rank(existing.state)
        ) {
            bufferedCallUpdate = call
        }
    }

    private fun onPhoneCallChanged(call: PhoneCall) {
        when (call.state) {
            PhoneCallState.REQUESTED -> {
                if (pendingCall?.id != call.id) startIncoming(call)
            }

            PhoneCallState.WAITING -> {
                if (outgoingCall && pendingCall?.id == call.id) {
                    pendingCall = call
                    peerId?.let { _state.value = CallState.Outgoing(it, videoCall, call.id) }
                } else if (outgoingCall && pendingCall == null &&
                    _state.value is CallState.Outgoing
                ) {
                    bufferCallUpdate(call)
                }
            }

            PhoneCallState.ACCEPTED -> {
                when {
                    outgoingCall && pendingCall?.id == call.id -> {
                        pendingCall = call
                        val gen = generation
                        scope.launch { confirmOutgoing(gen, call) }
                    }

                    outgoingCall && pendingCall == null &&
                        _state.value is CallState.Outgoing -> {
                        // Beat requestCall back; applied in onRequestResult.
                        bufferCallUpdate(call)
                    }
                }
            }

            PhoneCallState.ACTIVE -> {
                when {
                    pendingCall?.id == call.id && !outgoingCall -> {
                        pendingCall = call
                        if (encryptedSignaling == null) {
                            val gen = generation
                            scope.launch { completeIncoming(gen, call) }
                        }
                    }

                    pendingCall?.id == call.id -> pendingCall = call

                    pendingCall == null && _state.value.isLive() ->
                        bufferCallUpdate(call)
                }
            }

            PhoneCallState.DISCARDED -> {
                when {
                    pendingCall?.id == call.id ->
                        teardown(CallState.Ended(call.discardReason.ifBlank { "discarded" }))

                    pendingCall == null && _state.value.isLive() ->
                        bufferCallUpdate(call)
                }
            }

            PhoneCallState.EMPTY -> Unit
        }
    }

    private fun onSignalingData(update: MtprotoUpdate.PhoneCallSignalingData) {
        val signaling = encryptedSignaling
        val call = pendingCall
        if (call != null && update.phoneCallId != call.id) return
        if (signaling == null || call == null) {
            // Early signaling (key not derived yet, or call id not known
            // yet) is buffered in arrival order and replayed by startMedia.
            // Data for an unrelated call is dropped when the buffer is
            // drained or the call ends.
            if (_state.value.isLive()) {
                if (bufferedSignaling.size >= MAX_BUFFERED_SIGNALING) {
                    fail(
                        "signaling buffer limit reached " +
                            "($MAX_BUFFERED_SIGNALING packets before key derivation); " +
                            "call aborted",
                        generation,
                    )
                    return
                }
                bufferedSignaling.addLast(update.phoneCallId to update.data)
            }
            return
        }
        deliverSignaling(call, signaling, update.data)
    }

    private fun deliverSignaling(
        call: PhoneCall,
        signaling: EncryptedSignaling,
        data: ByteArray,
    ) {
        val result = signaling.openPacket(data) ?: return
        result.messages.forEach { body ->
            SignalingCodec.decode(body)?.let { engine.onRemoteSignaling(it) }
        }
        if (result.ackDue) {
            val packet = try {
                signaling.sealService()
            } catch (error: IllegalStateException) {
                fail(error.message ?: "signaling seal failed", generation)
                return
            }
            sendPacket(call, packet)
        }
    }

    private suspend fun confirmOutgoing(gen: Int, accepted: PhoneCall) {
        if (!isCurrent(gen) || encryptedSignaling != null) return
        if (confirmStartedFor == accepted.id) return
        confirmStartedFor = accepted.id
        protocolFailure(accepted)?.let { return fail(it, gen) }
        val sessionId = dhSessionId ?: return fail("DH session missing at confirm", gen)
        val publicValue = dhPublicValue
            ?: return fail("DH public value missing at confirm", gen)
        val derived = callOps.deriveCallKey(
            sessionId = sessionId,
            peerPublic = accepted.gB,
            expectedPublicHash = null,
        )
        if (dhSessionId == sessionId) dhSessionId = null
        val callKey = when (derived) {
            is Outcome.Ok -> derived.value
            is Outcome.Err -> {
                if (isCurrent(gen)) fail("deriveCallKey failed: ${derived.message}", gen)
                return
            }
        }
        if (!isCurrent(gen)) {
            callKey.key.fill(0)
            return
        }
        val confirmed = callOps.confirmCall(
            callId = accepted.id,
            accessHash = accepted.accessHash,
            gA = publicValue,
            keyFingerprint = callKey.keyFingerprint,
            protocol = SignalingTranslator.callProtocol(),
        )
        val activeCall = when (confirmed) {
            is Outcome.Ok -> confirmed.value
            is Outcome.Err -> {
                callKey.key.fill(0)
                if (isCurrent(gen)) fail("confirmCall failed: ${confirmed.message}", gen)
                return
            }
        }
        if (!isCurrent(gen)) {
            callKey.key.fill(0)
            discardQuietly(activeCall, videoCall)
            return
        }
        when (activeCall.state) {
            PhoneCallState.ACTIVE -> {
                pendingCall = activeCall
                startMedia(gen, activeCall, callKey.key)
            }

            PhoneCallState.DISCARDED -> {
                callKey.key.fill(0)
                pendingCall = activeCall
                teardown(
                    CallState.Ended(activeCall.discardReason.ifBlank { "discarded" }),
                )
            }

            else -> {
                callKey.key.fill(0)
                pendingCall = activeCall
                fail(
                    "confirmCall returned unexpected state ${activeCall.state}; " +
                        "call aborted",
                    gen,
                )
            }
        }
    }

    private suspend fun completeIncoming(gen: Int, active: PhoneCall) {
        if (!isCurrent(gen) || encryptedSignaling != null) return
        if (completeStartedFor == active.id) return
        // ACTIVE can beat acceptCall back before the DH session exists;
        // onAcceptResult re-enters with the buffered call, so do not mark
        // completion started (or fail) until a session is present.
        val sessionId = dhSessionId ?: return
        completeStartedFor = active.id
        protocolFailure(active)?.let { return fail(it, gen) }
        val derived = callOps.deriveCallKey(
            sessionId = sessionId,
            peerPublic = active.gAOrB,
            expectedPublicHash = active.gAHash.takeIf { it.isNotEmpty() },
        )
        if (dhSessionId == sessionId) dhSessionId = null
        val callKey = when (derived) {
            is Outcome.Ok -> derived.value
            is Outcome.Err -> {
                if (isCurrent(gen)) fail("deriveCallKey failed: ${derived.message}", gen)
                return
            }
        }
        if (!isCurrent(gen)) {
            callKey.key.fill(0)
            return
        }
        if (active.keyFingerprint != 0L && callKey.keyFingerprint != active.keyFingerprint) {
            callKey.key.fill(0)
            return fail("Call key fingerprint mismatch", gen)
        }
        pendingCall = active
        startMedia(gen, active, callKey.key)
    }

    /** Named failure when the negotiated protocol is not tgcalls 8.0.0. */
    private fun protocolFailure(call: PhoneCall): String? {
        val protocol = call.protocol
            ?: return "Negotiated call protocol missing: expected tgcalls " +
                "$SUPPORTED_LIBRARY_VERSION; call aborted"
        if (SUPPORTED_LIBRARY_VERSION !in protocol.libraryVersions) {
            return "Unsupported negotiated call protocol version(s) " +
                "${protocol.libraryVersions.joinToString(", ").ifBlank { "none" }}: " +
                "expected $SUPPORTED_LIBRARY_VERSION; call aborted"
        }
        return null
    }

    private fun startMedia(gen: Int, call: PhoneCall, key: ByteArray) {
        if (!isCurrent(gen)) {
            key.fill(0)
            return
        }
        protocolFailure(call)?.let {
            key.fill(0)
            return fail(it, gen)
        }
        // Emoji verification hashes the key with the caller's g_a: our own
        // DH public value when outgoing, g_a_or_b from the server when
        // incoming. Compute before the key copy is zeroed below.
        val gA = if (outgoingCall) dhPublicValue else call.gAOrB
        val emoji = gA?.let { CallEmojiFingerprint.emojis(key, it) }.orEmpty()
        mediaEmoji = emoji
        val signaling = EncryptedSignaling(key, outgoingCall = outgoingCall)
        encryptedSignaling = signaling
        key.fill(0)
        activeSinceMillis = 0L
        val peer = peerId ?: PeerId(if (outgoingCall) call.participantId else call.adminId)
        // Connecting, not Active: Active and its timer wait for ICE.
        _state.value = CallState.Connecting(
            callId = call.id,
            peerId = peer,
            video = videoCall,
            outgoing = outgoingCall,
            emojiFingerprint = emoji,
        )
        engine.start(
            call.connections,
            video = videoCall,
            outgoing = outgoingCall,
            p2pAllowed = call.p2pAllowed,
        )
        if (!isCurrent(gen) || encryptedSignaling !== signaling) return
        // Replay signaling that arrived before the key existed, in order.
        val buffered = bufferedSignaling.filter { it.first == call.id }
        bufferedSignaling.clear()
        buffered.forEach { (_, data) ->
            if (isCurrent(gen)) deliverSignaling(call, signaling, data)
        }
    }

    private class DhSession(
        val sessionId: Long,
        val publicValue: ByteArray,
        val publicHash: ByteArray,
    )

    private suspend fun createDhSession(gen: Int): DhSession? {
        val config = fetchDhConfig(gen) ?: return null
        if (!isCurrent(gen)) return null
        val created = callOps.createCallDh(config.g, config.p, config.random)
        return when (created) {
            is Outcome.Ok -> {
                if (!isCurrent(gen)) {
                    scope.launch { callOps.destroyCallDh(created.value.sessionId) }
                    null
                } else {
                    dhSessionId = created.value.sessionId
                    dhPublicValue = created.value.publicValue
                    DhSession(
                        created.value.sessionId,
                        created.value.publicValue,
                        created.value.publicHash,
                    )
                }
            }

            is Outcome.Err -> {
                if (isCurrent(gen)) fail("createCallDh failed: ${created.message}", gen)
                null
            }
        }
    }

    private suspend fun fetchDhConfig(gen: Int): DhConfig? {
        val cached = dhConfigCache
        val result = callOps.getDhConfig(cached?.version ?: 0)
        val config = when (result) {
            is Outcome.Ok -> result.value
            is Outcome.Err -> {
                if (isCurrent(gen)) fail("getDhConfig failed: ${result.message}", gen)
                return null
            }
        }
        val resolved = if (config.notModified && cached != null) {
            DhConfig(
                notModified = false,
                g = cached.g,
                p = cached.p,
                version = cached.version,
                random = config.random,
            )
        } else {
            config
        }
        dhConfigCache = resolved
        return resolved
    }

    private fun sendPacket(call: PhoneCall, packet: ByteArray) {
        val gen = generation
        scope.launch {
            val result = callOps.sendCallSignalingData(call.id, call.accessHash, packet)
            if (result is Outcome.Err && isCurrent(gen)) {
                // Signaling is reliable above this layer: unacked messages are
                // resent by the resend loop, so a single failed send is not
                // fatal. The failure stays visible through pendingCount.
                ensureResendLoop()
            }
        }
    }

    private fun ensureResendLoop() {
        if (resendJob?.isActive == true) return
        val gen = generation
        resendJob = scope.launch {
            while (isCurrent(gen)) {
                delay(RESEND_INTERVAL_MILLIS)
                if (!isCurrent(gen)) break
                val signaling = encryptedSignaling ?: break
                val call = pendingCall ?: break
                if (!signaling.hasUnacked) break
                val packet = try {
                    signaling.sealService()
                } catch (error: IllegalStateException) {
                    fail(error.message ?: "signaling seal failed", gen)
                    break
                }
                sendPacket(call, packet)
            }
        }
    }

    private fun durationSeconds(): Int =
        if (activeSinceMillis > 0) {
            ((System.currentTimeMillis() - activeSinceMillis) / 1000).toInt()
        } else {
            0
        }

    private fun discardQuietly(call: PhoneCall, video: Boolean) {
        if (call.state == PhoneCallState.DISCARDED) return
        scope.launch {
            callOps.discardCall(
                callId = call.id,
                accessHash = call.accessHash,
                video = video,
                duration = 0,
                reason = CallDiscardReason.HANGUP,
                connectionId = call.connections.firstOrNull()?.id ?: 0,
            )
        }
    }

    private fun fail(message: String, gen: Int) {
        if (!isCurrent(gen)) return
        // A failed call is hung up on the server too, never left ringing
        // or active on the peer side.
        val call = pendingCall
        if (call != null && call.state != PhoneCallState.DISCARDED) {
            val duration = durationSeconds()
            scope.launch {
                callOps.discardCall(
                    callId = call.id,
                    accessHash = call.accessHash,
                    video = videoCall,
                    duration = duration,
                    reason = CallDiscardReason.DISCONNECT,
                    connectionId = call.connections.firstOrNull()?.id ?: 0,
                )
            }
        }
        teardown(CallState.Failed(message))
    }

    private fun teardown(finalState: CallState) {
        generation++
        resendJob?.cancel()
        resendJob = null
        iceDisconnectJob?.cancel()
        iceDisconnectJob = null
        engine.end()
        encryptedSignaling?.destroy()
        encryptedSignaling = null
        dhSessionId?.let { sessionId ->
            scope.launch { callOps.destroyCallDh(sessionId) }
        }
        dhSessionId = null
        dhPublicValue = null
        pendingCall = null
        bufferedCallUpdate = null
        bufferedSignaling.clear()
        confirmStartedFor = null
        completeStartedFor = null
        mediaEmoji = emptyList()
        activeSinceMillis = 0L
        _state.update { finalState }
    }

    companion object {
        /** Requested calls older than this never ring (difference replay). */
        const val STALE_CALL_SECONDS = 60L
        const val SUPPORTED_LIBRARY_VERSION = "8.0.0"
        private const val RESEND_INTERVAL_MILLIS = 700L
        private const val ICE_DISCONNECT_TIMEOUT_MILLIS = 15_000L
        private const val MAX_BUFFERED_SIGNALING = 128

        fun isStale(call: PhoneCall, nowSeconds: Long): Boolean =
            call.date <= 0 || nowSeconds - call.date > STALE_CALL_SECONDS
    }
}
