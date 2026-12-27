package org.monogram.feature.call

import com.arkivanov.decompose.ComponentContext
import kotlinx.coroutines.flow.StateFlow
import org.monogram.core.models.PeerId

/**
 * Decompose component for the call screen. Call state itself lives in
 * [CallController] (one per account, owned by the root through
 * [CallSession]); this component only binds the screen to it and carries
 * the outgoing-call request the screen must start after permissions.
 */
class CallComponent(
    componentContext: ComponentContext,
    val session: CallSession,
    val peerId: PeerId,
    val video: Boolean,
    val outgoing: Boolean,
    private val onClose: () -> Unit,
) : ComponentContext by componentContext {
    val controller: CallController get() = session.controller
    val state: StateFlow<CallState> get() = controller.state
    val engineState: StateFlow<CallEngineState> get() = controller.engine.state
    val peerInfo: StateFlow<CallPeerInfo> get() = session.peerInfo

    private var outgoingStarted = false

    /** True once: the screen auto-starts the outgoing call a single time. */
    fun consumeOutgoingStart(): Boolean {
        if (!outgoing || outgoingStarted) return false
        outgoingStarted = true
        return true
    }

    fun startOutgoing() = controller.startOutgoing(peerId, video)
    fun accept() = controller.accept()
    fun decline() = controller.decline()
    fun end() = controller.end()
    fun setMuted(muted: Boolean) = controller.engine.setMuted(muted)
    fun setVideoEnabled(enabled: Boolean) = controller.engine.setVideoEnabled(enabled)
    fun switchCamera(): Boolean = controller.engine.switchCamera()
    fun setAudioRoute(route: AudioRoute): Boolean = controller.engine.setAudioRoute(route)
    fun close() = onClose()
}
