package id.vern.zetagram.feature.call

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.groupcall.GroupCallEngine
import id.vern.zetagram.core.groupcall.GroupCallParticipantSource
import id.vern.zetagram.core.groupcall.GroupCallSession
import id.vern.zetagram.core.groupcall.GroupCallSignaling
import id.vern.zetagram.core.models.GroupCallParticipant
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.SearchPeer
import id.vern.zetagram.network.bridge.MtprotoClient

data class ConferenceState(
    val active: Boolean = false,
    val connecting: Boolean = false,
    val participants: List<GroupCallParticipant> = emptyList(),
    val error: String? = null,
)

/**
 * Adding a participant to a 1:1 call migrates it to a Telegram
 * conference call: `phone.createConferenceCall` creates and joins the
 * conference, `phone.inviteConferenceCallParticipant` invites the
 * current peer and the added user, and the 1:1 call is discarded with
 * reason `migrate_conference_call`. Media runs on the group-call SFU
 * engine. Inviting more people afterwards reuses the same conference.
 */
class ConferenceController(
    context: Context,
    private val client: MtprotoClient,
    private val scope: CoroutineScope,
    private val currentPeer: () -> PeerId?,
    private val videoEnabled: () -> Boolean,
    private val muted: () -> Boolean,
    private val onMigrated: (conferenceSlug: String?) -> Unit,
) {
    val engine = GroupCallEngine(context)

    private val mutableState = MutableStateFlow(ConferenceState())
    val state: StateFlow<ConferenceState> = mutableState.asStateFlow()

    private var session: GroupCallSession? = null
    private var callId: Long = 0
    private var accessHash: Long = 0
    private var refreshJob: Job? = null
    private val editMutex = Mutex()
    private var pendingMuted: Boolean? = null
    private var pendingVideoStopped: Boolean? = null
    private var pendingMutedGeneration = 0
    private var pendingVideoGeneration = 0

    suspend fun contacts(): Outcome<List<SearchPeer>> =
        when (val result = client.getContacts()) {
            is Outcome.Ok -> Outcome.Ok(
                result.value.filter { !it.isGroup && !it.isChannel && !it.isBot },
            )
            is Outcome.Err -> result
        }

    fun addParticipant(userId: PeerId) {
        if (mutableState.value.connecting) return
        if (mutableState.value.active) {
            invite(userId)
            return
        }
        val peer = currentPeer()
        if (peer == null) {
            mutableState.update { it.copy(error = "no active call to add a participant to") }
            return
        }
        mutableState.update { it.copy(connecting = true, error = null) }
        scope.launch {
            try {
                val video = pendingVideoStopped?.let { !it } ?: videoEnabled()
                val initialMuted = pendingMuted ?: muted()
                val payload = withContext(Dispatchers.Default) {
                    engine.prepareJoin(video = video, muted = initialMuted)
                }
                // A toggle made while prepareJoin was still queued ran
                // before the tracks existed, so prepareJoin overwrote
                // the engine with the snapshot above. Re-apply the
                // latest pending state before it is sent and cleared.
                pendingMuted?.let { engine.setMuted(it) }
                pendingVideoStopped?.let { engine.setVideoEnabled(!it) }
                val sentMuted = pendingMuted ?: initialMuted
                val sentVideoStopped = pendingVideoStopped ?: !video
                val conference = when (
                    val result = client.createConferenceCall(
                        muted = sentMuted,
                        videoStopped = sentVideoStopped,
                        paramsJson = payload.paramsJson,
                    )
                ) {
                    is Outcome.Ok -> result.value
                    is Outcome.Err -> throw IllegalStateException(result.message)
                }
                callId = conference.callId
                accessHash = conference.accessHash
                if (pendingMuted == sentMuted) pendingMuted = null
                if (pendingVideoStopped == sentVideoStopped) {
                    pendingVideoStopped = null
                }
                val mediaSession = GroupCallSession(engine, signaling())
                mediaSession.markJoined(payload.audioSource)
                session = mediaSession
                withContext(Dispatchers.Default) {
                    engine.applyTransport(conference.paramsJson, emptyList())
                }
                inviteNow(peer, video)
                inviteNow(userId, video)
                // The conference is live and both peers are invited; the
                // 1:1 call now ends as a migration, not a hangup.
                onMigrated(conference.slug)
                mutableState.update { it.copy(active = true, connecting = false) }
                startRefresh()
                flushPendingEdits()
            } catch (failure: Exception) {
                mutableState.update {
                    it.copy(
                        connecting = false,
                        error = failure.message ?: "conference call failed",
                    )
                }
                session?.leave()
                session = null
                callId = 0
                accessHash = 0
                pendingMuted = null
                pendingVideoStopped = null
                engine.close()
            }
        }
    }

    /**
     * Mutes locally at once and tells the server too, so other
     * participants see the state (`phone.editGroupCallParticipant`).
     * Local media stays as toggled even if the server edit fails; the
     * failure is named in [ConferenceState.error] instead of silently
     * unmuting audio the user meant to mute.
     */
    fun setMuted(muted: Boolean) {
        engine.setMuted(muted)
        pendingMuted = muted
        pendingMutedGeneration += 1
        flushPendingEdits()
    }

    fun setVideoEnabled(enabled: Boolean) {
        engine.setVideoEnabled(enabled)
        pendingVideoStopped = !enabled
        pendingVideoGeneration += 1
        flushPendingEdits()
    }

    private fun flushPendingEdits() {
        val targetCallId = callId
        val targetAccessHash = accessHash
        if (targetCallId == 0L) return
        scope.launch {
            editMutex.withLock {
                while (callId == targetCallId &&
                    (pendingMuted != null || pendingVideoStopped != null)
                ) {
                    var self = mutableState.value.participants
                        .firstOrNull { it.isSelf }
                    if (self == null) {
                        try {
                            refreshParticipants()
                        } catch (failure: CancellationException) {
                            throw failure
                        } catch (failure: Exception) {
                            mutableState.update {
                                it.copy(
                                    error = pendingFailureLabel() + ": " +
                                        (failure.message ?: "unknown error"),
                                )
                            }
                            return@withLock
                        }
                        self = mutableState.value.participants
                            .firstOrNull { it.isSelf }
                    }
                    if (self == null) {
                        if (mutableState.value.active) {
                            mutableState.update {
                                it.copy(
                                    error = pendingFailureLabel() +
                                        ": own participant not found",
                                )
                            }
                        }
                        return@withLock
                    }
                    val participant = self
                    var failed = false
                    val mutedGeneration = pendingMutedGeneration
                    pendingMuted?.let { targetMuted ->
                        failed = !sendEdit(
                            targetCallId = targetCallId,
                            targetAccessHash = targetAccessHash,
                            peerId = participant.peerId,
                            failureLabel = "Mute state was not updated " +
                                "for other participants",
                            muted = targetMuted,
                            videoStopped = null,
                        ) || failed
                        if (callId == targetCallId &&
                            pendingMuted == targetMuted &&
                            pendingMutedGeneration == mutedGeneration
                        ) {
                            pendingMuted = null
                        }
                    }
                    if (callId != targetCallId) return@withLock
                    val videoGeneration = pendingVideoGeneration
                    pendingVideoStopped?.let { targetVideoStopped ->
                        failed = !sendEdit(
                            targetCallId = targetCallId,
                            targetAccessHash = targetAccessHash,
                            peerId = participant.peerId,
                            failureLabel = "Video state was not updated " +
                                "for other participants",
                            muted = null,
                            videoStopped = targetVideoStopped,
                        ) || failed
                        if (callId == targetCallId &&
                            pendingVideoStopped == targetVideoStopped &&
                            pendingVideoGeneration == videoGeneration
                        ) {
                            pendingVideoStopped = null
                        }
                    }
                    if (!failed && pendingMuted == null &&
                        pendingVideoStopped == null
                    ) {
                        mutableState.update { it.copy(error = null) }
                    }
                }
            }
        }
    }

    private fun pendingFailureLabel(): String =
        if (pendingMuted != null) {
            "Mute state was not updated for other participants"
        } else {
            "Video state was not updated for other participants"
        }

    private suspend fun sendEdit(
        targetCallId: Long,
        targetAccessHash: Long,
        peerId: PeerId,
        failureLabel: String,
        muted: Boolean?,
        videoStopped: Boolean?,
    ): Boolean = try {
        when (
            val result = client.editGroupCallParticipant(
                callId = targetCallId,
                callAccessHash = targetAccessHash,
                peerId = peerId,
                muted = muted,
                raiseHand = null,
                volume = null,
                videoStopped = videoStopped,
            )
        ) {
            is Outcome.Ok -> true
            is Outcome.Err -> throw IllegalStateException(result.message)
        }
    } catch (failure: CancellationException) {
        throw failure
    } catch (failure: Exception) {
        mutableState.update {
            it.copy(
                error = "$failureLabel: " +
                    (failure.message ?: "unknown error"),
            )
        }
        false
    }

    fun leave() {
        refreshJob?.cancel()
        refreshJob = null
        val active = session
        session = null
        callId = 0
        accessHash = 0
        pendingMuted = null
        pendingVideoStopped = null
        mutableState.value = ConferenceState()
        if (active != null) {
            scope.launch { active.leave() }
        } else {
            engine.close()
        }
    }

    private fun invite(userId: PeerId) {
        scope.launch {
            try {
                inviteNow(userId, videoEnabled())
                refreshParticipants()
            } catch (failure: Exception) {
                mutableState.update {
                    it.copy(error = failure.message ?: "invite failed")
                }
            }
        }
    }

    private suspend fun inviteNow(userId: PeerId, video: Boolean) {
        when (
            val result = client.inviteConferenceCallParticipant(
                callId = callId,
                callAccessHash = accessHash,
                userId = userId,
                video = video,
            )
        ) {
            is Outcome.Ok -> Unit
            is Outcome.Err -> throw IllegalStateException(result.message)
        }
    }

    private fun signaling(): GroupCallSignaling = object : GroupCallSignaling {
        override suspend fun join(
            paramsJson: String,
            muted: Boolean,
            videoStopped: Boolean,
        ): String = throw IllegalStateException(
            "conference call was already joined at creation",
        )

        override suspend fun participants(): List<GroupCallParticipantSource> =
            refreshParticipants()

        override suspend fun leave(source: Int) {
            when (
                val result = client.leaveGroupCall(callId, accessHash, source)
            ) {
                is Outcome.Ok -> Unit
                is Outcome.Err -> throw IllegalStateException(result.message)
            }
        }
    }

    private suspend fun refreshParticipants(): List<GroupCallParticipantSource> =
        when (val result = client.getGroupCall(callId, accessHash, 100)) {
            is Outcome.Ok -> {
                mutableState.update { it.copy(participants = result.value.participants) }
                if (result.value.participants.any { it.isSelf } &&
                    (pendingMuted != null || pendingVideoStopped != null)
                ) {
                    flushPendingEdits()
                }
                result.value.participants
                    .filter { !it.isSelf && !it.left }
                    .map {
                        GroupCallParticipantSource(
                            audioSource = it.source,
                            videoSources = it.videoSources,
                        )
                    }
            }
            is Outcome.Err -> throw IllegalStateException(result.message)
        }

    private fun startRefresh() {
        refreshJob?.cancel()
        refreshJob = scope.launch {
            while (true) {
                runCatching { session?.refreshParticipants() }
                delay(5_000)
            }
        }
    }
}
