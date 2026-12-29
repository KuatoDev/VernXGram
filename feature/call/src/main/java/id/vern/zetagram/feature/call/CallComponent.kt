package id.vern.zetagram.feature.call

import com.arkivanov.decompose.ComponentContext
import kotlinx.coroutines.flow.StateFlow
import id.vern.zetagram.core.models.PeerId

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
    val ratingState: StateFlow<CallRatingState> get() = controller.rating
    val discardInFlight: StateFlow<Int> get() = controller.discardInFlight
    val discardError: StateFlow<String?> get() = controller.discardError
    val remoteScreencastTrack: StateFlow<org.webrtc.VideoTrack?>
        get() = controller.engine.remoteScreencastTrack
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
    fun startScreenShare(projectionData: android.content.Intent): Boolean =
        controller.engine.startScreenShare(projectionData)

    fun stopScreenShare() = controller.engine.stopScreenShare()
    fun submitRating(stars: Int, comment: String) = controller.submitRating(stars, comment)
    fun dismissRating() = controller.dismissRating()
    fun close() = onClose()
}
