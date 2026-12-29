package id.vern.zetagram.core.groupcall

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Signaling side of one group call, implemented by the feature over the
 * MTProto bridge (`phone.joinGroupCall`, `phone.getGroupCall`,
 * `phone.leaveGroupCall`). Failures throw with the server message.
 */
interface GroupCallSignaling {
    /** Sends the join payload, returns the SFU transport JSON. */
    suspend fun join(paramsJson: String, muted: Boolean, videoStopped: Boolean): String

    /** Current remote participants' SSRCs, local participant excluded. */
    suspend fun participants(): List<GroupCallParticipantSource>

    /** Leaves with the SSRC this client joined with. */
    suspend fun leave(source: Int)
}

/**
 * One joined group call: owns the media engine and runs the
 * prepare → join → apply-transport sequence in the only order the SFU
 * accepts. [join] throws with the failing step named.
 */
class GroupCallSession(
    val engine: GroupCallEngine,
    private val signaling: GroupCallSignaling,
) {
    private var audioSource: Int = 0
    private var joined = false

    suspend fun join(video: Boolean, muted: Boolean) {
        check(!joined) { "group call already joined" }
        // prepareJoin/applyTransport wait on WebRTC callbacks; never
        // block the UI thread with them.
        val payload = withContext(Dispatchers.Default) {
            engine.prepareJoin(video = video, muted = muted)
        }
        audioSource = payload.audioSource
        val transport = signaling.join(
            paramsJson = payload.paramsJson,
            muted = muted,
            videoStopped = !video,
        )
        joined = true
        val participants = runCatching { signaling.participants() }
            .getOrDefault(emptyList())
        withContext(Dispatchers.Default) {
            engine.applyTransport(transport, participants)
        }
    }

    /**
     * Marks the session joined without a separate join RPC, for
     * `phone.createConferenceCall` where creation already joined with
     * the payload built by [GroupCallEngine.prepareJoin].
     */
    fun markJoined(audioSource: Int) {
        this.audioSource = audioSource
        joined = true
    }

    /** Refreshes remote SSRCs after participants join or leave. */
    suspend fun refreshParticipants() {
        if (!joined) return
        val participants = signaling.participants()
        withContext(Dispatchers.Default) {
            engine.updateParticipants(participants)
        }
    }

    suspend fun leave() {
        if (joined) {
            joined = false
            runCatching { signaling.leave(audioSource) }
        }
        engine.close()
    }
}
