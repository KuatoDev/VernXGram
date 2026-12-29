package id.vern.zetagram.feature.profile.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.groupcall.GroupCallEngine
import id.vern.zetagram.core.groupcall.GroupCallMediaState
import id.vern.zetagram.core.groupcall.GroupCallParticipantSource
import id.vern.zetagram.core.groupcall.GroupCallSession
import id.vern.zetagram.core.groupcall.GroupCallSignaling
import id.vern.zetagram.core.groupcall.GroupCallVideoView
import id.vern.zetagram.core.models.GroupCallState
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.PeerRef
import id.vern.zetagram.core.models.RtmpStreamUrl
import id.vern.zetagram.core.ui.components.PeerPickerRow
import androidx.compose.foundation.lazy.items
import id.vern.zetagram.feature.profile.R

/**
 * Video chat / live stream management: start now or scheduled, RTMP,
 * title, join-muted and messages settings, recording, invite, raise
 * hand and mute controls, join-as. Joining runs the real group-call
 * SFU media engine (`phone.joinGroupCall`); raise hand for the local
 * participant goes through `phone.editGroupCallParticipant`.
 */
@Composable
internal fun GmVideoChatDialog(context: GmContext, onDismiss: () -> Unit) {
    val writer = remember { GmWriter(context, onDismiss) }
    val scope = rememberCoroutineScope()
    var call by remember { mutableStateOf<GroupCallState?>(null) }
    var tick by remember { mutableStateOf(0) }
    var title by remember { mutableStateOf("") }
    var scheduleDate by remember { mutableStateOf(0) }
    var rtmp by remember { mutableStateOf(context.settings.isBroadcast) }
    var joinAsPeers by remember { mutableStateOf<List<PeerRef>?>(null) }
    var rtmpUrl by remember { mutableStateOf<RtmpStreamUrl?>(null) }
    var recordVideo by remember { mutableStateOf(false) }
    val androidContext = LocalContext.current
    val engine = remember { GroupCallEngine(androidContext) }
    val engineState by engine.state.collectAsState()
    var session by remember { mutableStateOf<GroupCallSession?>(null) }
    var joining by remember { mutableStateOf(false) }
    var joinVideo by remember { mutableStateOf(false) }
    val permissionDeniedText = stringResource(R.string.gm_call_permission_denied)

    fun joinMedia(callState: GroupCallState) {
        if (joining || session != null) return
        joining = true
        writer.error = null
        scope.launch {
            val joinAs = context.settings.groupcallJoinAsId ?: PeerId(0)
            val mediaSession = GroupCallSession(
                engine,
                object : GroupCallSignaling {
                    override suspend fun join(
                        paramsJson: String,
                        muted: Boolean,
                        videoStopped: Boolean,
                    ): String = when (
                        val result = context.client.joinGroupCall(
                            callId = callState.id,
                            callAccessHash = callState.accessHash,
                            joinAsId = joinAs,
                            muted = muted,
                            videoStopped = videoStopped,
                            paramsJson = paramsJson,
                        )
                    ) {
                        is Outcome.Ok -> result.value.paramsJson
                        is Outcome.Err -> throw IllegalStateException(result.message)
                    }

                    override suspend fun participants():
                        List<GroupCallParticipantSource> =
                        when (
                            val result = context.client.getGroupCall(
                                callState.id,
                                callState.accessHash,
                                100,
                            )
                        ) {
                            is Outcome.Ok -> {
                                call = result.value
                                result.value.participants
                                    .filter { !it.isSelf && !it.left }
                                    .map {
                                        GroupCallParticipantSource(
                                            audioSource = it.source,
                                            videoSources = it.videoSources,
                                        )
                                    }
                            }
                            is Outcome.Err ->
                                throw IllegalStateException(result.message)
                        }

                    override suspend fun leave(source: Int) {
                        when (
                            val result = context.client.leaveGroupCall(
                                callState.id,
                                callState.accessHash,
                                source,
                            )
                        ) {
                            is Outcome.Ok -> Unit
                            is Outcome.Err ->
                                throw IllegalStateException(result.message)
                        }
                    }
                },
            )
            try {
                mediaSession.join(video = joinVideo, muted = callState.joinMuted)
                session = mediaSession
                tick++
            } catch (failure: Exception) {
                writer.error = failure.message ?: "joinGroupCall failed"
                mediaSession.leave()
            }
            joining = false
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val callState = call
        if (grants.values.all { it } && callState != null) {
            joinMedia(callState)
        } else if (!grants.values.all { it }) {
            writer.error = permissionDeniedText
        }
    }

    LaunchedEffect(session) {
        val active = session ?: return@LaunchedEffect
        while (true) {
            delay(5_000)
            runCatching { active.refreshParticipants() }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val active = session
            if (active != null) {
                scope.launch { active.leave() }
            }
        }
    }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(tick) {
        if (context.settings.hasGroupCall) {
            call = writer.load {
                context.client.getGroupCall(
                    context.settings.callId,
                    context.settings.callAccessHash,
                    100,
                )
            }
        }
        joinAsPeers = writer.load { context.client.getGroupCallJoinAs(context.peerId) }
    }

    val current = call
    val unknownUser = stringResource(R.string.profile_unknown_user)
    GmPeerSheet(
        title = stringResource(
            if (context.settings.isBroadcast) R.string.gm_live_stream
            else R.string.gm_video_chat,
        ),
        busy = writer.busy,
        error = writer.error,
        onDismiss = onDismiss,
        query = query,
        onQueryChange = { query = it },
    ) {
        item(key = "call-controls", contentType = "call-controls") {
            Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
        if (current == null && !context.settings.hasGroupCall) {
            if (context.caps.manageGroupCall) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.gm_call_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                GmScheduleField(
                    label = stringResource(R.string.gm_call_schedule),
                    epochSeconds = scheduleDate,
                    onChange = { scheduleDate = it },
                )
                GmSwitchRow(stringResource(R.string.gm_call_rtmp), rtmp) { rtmp = it }
                TextButton(
                    onClick = {
                        scope.launch {
                            val created = writer.load {
                                context.client.createGroupCall(
                                    context.peerId,
                                    title.takeIf { it.isNotBlank() },
                                    scheduleDate,
                                    rtmp,
                                )
                            }
                            if (created != null) {
                                call = created
                                context.reload()
                            }
                        }
                    },
                    enabled = !writer.busy,
                ) {
                    Text(
                        stringResource(
                            if (scheduleDate > 0) {
                                R.string.gm_call_schedule
                            } else {
                                R.string.gm_call_start
                            },
                        ),
                    )
                }
            } else {
                Text(stringResource(R.string.profile_panel_empty))
            }
        }

        if (current != null) {
            current.title?.let { callTitle ->
                GmInfoRow(stringResource(R.string.gm_call_title), callTitle)
            }
            GmInfoRow(
                stringResource(R.string.profile_members_label),
                current.participantsCount.toString(),
            )
            if (current.scheduled) {
                GmInfoRow(
                    stringResource(R.string.gm_call_scheduled_for),
                    gmDate(current.scheduleDate),
                )
                GmSwitchRow(
                    stringResource(R.string.gm_call_notify_start),
                    current.scheduleSubscribed,
                ) { subscribed ->
                    scope.launch {
                        val result = writer.load {
                            context.client.setGroupCallStartSubscription(
                                current.id,
                                current.accessHash,
                                subscribed,
                            )
                        }
                        if (result != null) tick++
                    }
                }
                if (context.caps.manageGroupCall) {
                    TextButton(onClick = {
                        scope.launch {
                            val result = writer.load {
                                context.client.startScheduledGroupCall(
                                    current.id,
                                    current.accessHash,
                                )
                            }
                            if (result != null) tick++
                        }
                    }) {
                        Text(stringResource(R.string.gm_call_start_now))
                    }
                }
            }
            if (current.recording) {
                GmInfoRow(
                    stringResource(R.string.gm_call_recording_since),
                    gmDate(current.recordStartDate),
                )
            }
            current.inviteLink?.let { link ->
                GmInfoRow(stringResource(R.string.gm_call_invite_link), link)
            }

            if (session == null) {
                GmSwitchRow(stringResource(R.string.gm_call_join_video), joinVideo) {
                    joinVideo = it
                }
                TextButton(
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(
                            androidContext,
                            Manifest.permission.RECORD_AUDIO,
                        ) == PackageManager.PERMISSION_GRANTED &&
                            (!joinVideo || ContextCompat.checkSelfPermission(
                                androidContext,
                                Manifest.permission.CAMERA,
                            ) == PackageManager.PERMISSION_GRANTED)
                        if (granted) {
                            joinMedia(current)
                        } else {
                            permissionLauncher.launch(
                                if (joinVideo) {
                                    arrayOf(
                                        Manifest.permission.RECORD_AUDIO,
                                        Manifest.permission.CAMERA,
                                    )
                                } else {
                                    arrayOf(Manifest.permission.RECORD_AUDIO)
                                },
                            )
                        }
                    },
                    enabled = !joining && !current.scheduled,
                ) {
                    Text(
                        stringResource(
                            if (joining) {
                                R.string.gm_call_joining
                            } else {
                                R.string.gm_call_join
                            },
                        ),
                    )
                }
            } else {
                Text(
                    stringResource(
                        when (engineState.mediaState) {
                            GroupCallMediaState.Connected -> R.string.gm_call_connected
                            GroupCallMediaState.Failed -> R.string.gm_call_media_failed
                            else -> R.string.gm_call_joining
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                engineState.failure?.let { failure ->
                    Text(
                        failure,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                ) {
                    GroupCallVideoView(
                        attach = { engine.attachRemoteRenderer(it) },
                        detach = { engine.attachRemoteRenderer(null) },
                        modifier = Modifier.fillMaxWidth().height(220.dp),
                    )
                    if (engineState.videoEnabled) {
                        GroupCallVideoView(
                            attach = { engine.attachLocalRenderer(it) },
                            detach = { engine.attachLocalRenderer(null) },
                            modifier = Modifier
                                .align(androidx.compose.ui.Alignment.BottomEnd)
                                .padding(8.dp)
                                .fillMaxWidth(0.3f)
                                .height(110.dp),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        val nextMuted = !engineState.muted
                        engine.setMuted(nextMuted)
                        // Tell the server too, so other participants see
                        // the mute state (phone.editGroupCallParticipant).
                        current.participants.firstOrNull { it.isSelf }?.let { self ->
                            scope.launch {
                                writer.load {
                                    context.client.editGroupCallParticipant(
                                        current.id,
                                        current.accessHash,
                                        self.peerId,
                                        nextMuted,
                                        null,
                                        null,
                                    )
                                }
                                tick++
                            }
                        }
                    }) {
                        Text(
                            stringResource(
                                if (engineState.muted) {
                                    R.string.gm_call_unmute
                                } else {
                                    R.string.gm_call_mute
                                },
                            ),
                        )
                    }
                    TextButton(
                        onClick = {
                            val nextVideo = !engineState.videoEnabled
                            engine.setVideoEnabled(nextVideo)
                            current.participants.firstOrNull { it.isSelf }
                                ?.let { self ->
                                    scope.launch {
                                        writer.load {
                                            context.client
                                                .editGroupCallParticipant(
                                                    current.id,
                                                    current.accessHash,
                                                    self.peerId,
                                                    null,
                                                    null,
                                                    null,
                                                    videoStopped = !nextVideo,
                                                )
                                        }
                                        tick++
                                    }
                                }
                        },
                    ) {
                        Text(
                            stringResource(
                                if (engineState.videoEnabled) {
                                    R.string.gm_call_video_off
                                } else {
                                    R.string.gm_call_video_on
                                },
                            ),
                        )
                    }
                    if (engineState.videoEnabled) {
                        TextButton(onClick = { engine.switchCamera() }) {
                            Text(stringResource(R.string.gm_call_switch_camera))
                        }
                    }
                    TextButton(onClick = {
                        val active = session
                        session = null
                        scope.launch {
                            active?.leave()
                            tick++
                        }
                    }) {
                        Text(stringResource(R.string.gm_call_leave))
                    }
                }
                current.participants.firstOrNull { it.isSelf }?.let { self ->
                    TextButton(onClick = {
                        scope.launch {
                            val result = writer.load {
                                context.client.editGroupCallParticipant(
                                    current.id,
                                    current.accessHash,
                                    self.peerId,
                                    null,
                                    !self.handRaised,
                                    null,
                                )
                            }
                            if (result != null) tick++
                        }
                    }) {
                        Text(
                            stringResource(
                                if (self.handRaised) {
                                    R.string.gm_call_lower_hand
                                } else {
                                    R.string.gm_call_raise_hand
                                },
                            ),
                        )
                    }
                }
            }

            if (context.caps.manageGroupCall) {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.gm_call_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    onClick = {
                        scope.launch {
                            val result = writer.load {
                                context.client.editGroupCallTitle(
                                    current.id,
                                    current.accessHash,
                                    title,
                                )
                            }
                            if (result != null) tick++
                        }
                    },
                    enabled = title.isNotBlank(),
                ) {
                    Text(stringResource(R.string.profile_edit_save))
                }
                if (current.canChangeJoinMuted) {
                    GmSwitchRow(
                        stringResource(R.string.gm_call_join_muted),
                        current.joinMuted,
                    ) { joinMuted ->
                        scope.launch {
                            val result = writer.load {
                                context.client.setGroupCallSettings(
                                    current.id,
                                    current.accessHash,
                                    joinMuted,
                                    null,
                                    false,
                                )
                            }
                            if (result != null) tick++
                        }
                    }
                }
                if (current.canChangeMessagesEnabled) {
                    GmSwitchRow(
                        stringResource(R.string.gm_call_messages_enabled),
                        current.messagesEnabled,
                    ) { enabled ->
                        scope.launch {
                            val result = writer.load {
                                context.client.setGroupCallSettings(
                                    current.id,
                                    current.accessHash,
                                    null,
                                    enabled,
                                    false,
                                )
                            }
                            if (result != null) tick++
                        }
                    }
                }
                TextButton(onClick = {
                    scope.launch {
                        val result = writer.load {
                            context.client.setGroupCallSettings(
                                current.id,
                                current.accessHash,
                                null,
                                null,
                                true,
                            )
                        }
                        if (result != null) tick++
                    }
                }) {
                    Text(stringResource(R.string.gm_call_reset_invite_link))
                }
                GmSwitchRow(stringResource(R.string.gm_call_record_video), recordVideo) {
                    recordVideo = it
                }
                TextButton(onClick = {
                    scope.launch {
                        val result = writer.load {
                            context.client.setGroupCallRecord(
                                current.id,
                                current.accessHash,
                                !current.recording,
                                recordVideo,
                                title.takeIf { it.isNotBlank() },
                            )
                        }
                        if (result != null) tick++
                    }
                }) {
                    Text(
                        stringResource(
                            if (current.recording) {
                                R.string.gm_call_record_stop
                            } else {
                                R.string.gm_call_record_start
                            },
                        ),
                    )
                }
                TextButton(onClick = {
                    scope.launch {
                        val result = writer.load {
                            context.client.discardGroupCall(
                                current.id,
                                current.accessHash,
                            )
                        }
                        if (result != null) {
                            call = null
                            context.reload()
                            onDismiss()
                        }
                    }
                }) {
                    Text(stringResource(R.string.gm_call_end))
                }
            }

            }
            }
        }
        if (current != null) {
            item(key = "call-participants-title", contentType = "call-title") {
                Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.gm_call_participants),
                style = MaterialTheme.typography.titleSmall,
            )
                }
            }
            items(
                current.participants.filter { participant ->
                    query.isBlank() ||
                        participant.title.contains(query, ignoreCase = true)
                },
                key = { it.peerId.value },
                contentType = { "call-participant" },
            ) { participant ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    PeerPickerRow(
                        title = participant.title.ifBlank { unknownUser },
                        subtitle = listOfNotNull(
                            stringResource(
                                if (participant.muted) {
                                    R.string.gm_call_muted
                                } else {
                                    R.string.gm_call_unmuted
                                },
                            ),
                            if (participant.handRaised) {
                                stringResource(R.string.gm_call_hand_raised)
                            } else {
                                null
                            },
                            if (participant.videoJoined) {
                                stringResource(R.string.gm_call_video_on)
                            } else {
                                null
                            },
                        ).joinToString(" · "),
                    )
                    if (context.caps.manageGroupCall && !participant.isSelf) {
                        Row(
                            modifier = Modifier.padding(start = 76.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TextButton(onClick = {
                                scope.launch {
                                    val result = writer.load {
                                        context.client.editGroupCallParticipant(
                                            current.id,
                                            current.accessHash,
                                            participant.peerId,
                                            !participant.muted,
                                            null,
                                            null,
                                        )
                                    }
                                    if (result != null) tick++
                                }
                            }) {
                                Text(
                                    stringResource(
                                        if (participant.muted) {
                                            R.string.gm_call_unmute
                                        } else {
                                            R.string.gm_call_mute
                                        },
                                    ),
                                )
                            }
                            if (participant.handRaised) {
                                TextButton(onClick = {
                                    scope.launch {
                                        val result = writer.load {
                                            context.client.editGroupCallParticipant(
                                                current.id,
                                                current.accessHash,
                                                participant.peerId,
                                                null,
                                                false,
                                                null,
                                            )
                                        }
                                        if (result != null) tick++
                                    }
                                }) {
                                    Text(stringResource(R.string.gm_call_lower_hand))
                                }
                            }
                        }
                    }
                    if (participant.isSelf) {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    val result = writer.load {
                                        context.client.editGroupCallParticipant(
                                            current.id,
                                            current.accessHash,
                                            participant.peerId,
                                            null,
                                            !participant.handRaised,
                                            null,
                                        )
                                    }
                                    if (result != null) tick++
                                }
                            },
                            modifier = Modifier.padding(start = 76.dp),
                        ) {
                            Text(
                                stringResource(
                                    if (participant.handRaised) {
                                        R.string.gm_call_lower_hand
                                    } else {
                                        R.string.gm_call_raise_hand
                                    },
                                ),
                            )
                        }
                    }
                }
            }
            item(key = "call-participants-tail", contentType = "call-controls") {
                Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
            if (current.participants.isEmpty()) {
                Text(stringResource(R.string.profile_panel_empty))
            }
            if (current.nextOffset.isNotBlank()) {
                TextButton(onClick = {
                    scope.launch {
                        val page = writer.load {
                            context.client.getGroupCallParticipants(
                                current.id,
                                current.accessHash,
                                current.nextOffset,
                                100,
                            )
                        }
                        if (page != null) {
                            call = current.copy(
                                participants = current.participants + page.participants,
                                nextOffset = page.nextOffset,
                            )
                        }
                    }
                }) {
                    Text(stringResource(R.string.profile_show_more))
                }
            }
                }
            }
        }
        if (current != null && context.caps.manageGroupCall &&
            context.members.isNotEmpty()
        ) {
            item(key = "call-invite-title", contentType = "call-title") {
                Text(
                    stringResource(R.string.gm_call_invite),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
            val inCall = current.participants.map { it.peerId }.toSet()
            items(
                context.members.filter { member ->
                    member.id !in inCall && (query.isBlank() ||
                        member.title.contains(query, ignoreCase = true) ||
                        member.username?.contains(query, ignoreCase = true) == true)
                },
                key = { it.id.value },
                contentType = { "call-invite" },
            ) { member ->
                PeerPickerRow(
                    title = member.title.ifBlank { unknownUser },
                    subtitle = member.username?.takeIf { it.isNotBlank() }?.let { "@$it" },
                    enabled = !writer.busy,
                    trailing = {
                        TextButton(onClick = {
                            scope.launch {
                                writer.load {
                                    context.client.inviteToGroupCall(
                                        current.id,
                                        current.accessHash,
                                        listOf(member.id),
                                    )
                                }
                            }
                        }) {
                            Text(stringResource(R.string.gm_call_invite))
                        }
                    },
                )
            }
        }

        item(key = "call-join-as-title", contentType = "call-title") {
            Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.gm_call_join_as),
            style = MaterialTheme.typography.titleSmall,
        )
            }
        }
        items(
            joinAsPeers.orEmpty().filter { peer ->
                query.isBlank() || peer.title.contains(query, ignoreCase = true) ||
                    peer.username?.contains(query, ignoreCase = true) == true
            },
            key = { it.peerId.value },
            contentType = { "call-join-as" },
        ) { peer ->
            PeerPickerRow(
                title = peer.title.ifBlank { unknownUser },
                subtitle = peer.username?.takeIf { it.isNotBlank() }?.let { "@$it" },
                selected = peer.peerId == context.settings.groupcallJoinAsId,
                multiSelect = false,
                enabled = !writer.busy,
                onClick = {
                    if (peer.peerId != context.settings.groupcallJoinAsId) {
                        scope.launch {
                            val result = writer.load {
                                context.client.saveGroupCallJoinAs(
                                    context.peerId,
                                    peer.peerId,
                                )
                            }
                            if (result != null) context.reload()
                        }
                    }
                },
            )
        }

        item(key = "call-rtmp", contentType = "call-controls") {
            Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
        if (context.caps.manageGroupCall) {
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.gm_call_rtmp),
                style = MaterialTheme.typography.titleSmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    scope.launch {
                        rtmpUrl = writer.load {
                            context.client.getRtmpUrl(context.peerId, false)
                        }
                    }
                }) {
                    Text(stringResource(R.string.gm_call_rtmp_url))
                }
                TextButton(onClick = {
                    scope.launch {
                        rtmpUrl = writer.load {
                            context.client.getRtmpUrl(context.peerId, true)
                        }
                    }
                }) {
                    Text(stringResource(R.string.gm_call_rtmp_revoke))
                }
            }
            rtmpUrl?.let { stream ->
                GmInfoRow(stringResource(R.string.gm_call_rtmp_url), stream.url)
                GmInfoRow(stringResource(R.string.gm_call_rtmp_key), stream.key)
            }
        }
            }
        }
    }
}
