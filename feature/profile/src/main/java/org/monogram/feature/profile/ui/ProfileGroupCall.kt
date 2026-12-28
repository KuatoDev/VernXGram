package org.monogram.feature.profile.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.monogram.core.models.GroupCallState
import org.monogram.core.models.PeerRef
import org.monogram.core.models.RtmpStreamUrl
import org.monogram.feature.profile.R

/**
 * Video chat / live stream management: start now or scheduled, RTMP,
 * title, join-muted and messages settings, recording, invite, raise
 * hand and mute controls, join-as. Joining the media itself needs the
 * group-call SFU engine, which this client does not have yet; that is
 * reported as a named failure, never as a fake join.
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
    GmDialogShell(
        title = stringResource(
            if (context.settings.isBroadcast) R.string.gm_live_stream
            else R.string.gm_video_chat,
        ),
        busy = writer.busy,
        error = writer.error,
        onDismiss = onDismiss,
    ) {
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

            TextButton(onClick = {
                writer.error = null
                scope.launch {
                    writer.load {
                        org.monogram.core.common.Outcome.Err(
                            "joinGroupCall FAILED: group-call media (SFU) engine " +
                                "is not available in this client yet",
                        )
                    }
                }
            }) {
                Text(stringResource(R.string.gm_call_join))
            }
            Text(
                stringResource(R.string.gm_call_raise_hand_unavailable),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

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

            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.gm_call_participants),
                style = MaterialTheme.typography.titleSmall,
            )
            current.participants.forEach { participant ->
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text(
                        participant.title.ifBlank {
                            participant.peerId.value.toString()
                        } + if (participant.handRaised) {
                            " · " + stringResource(R.string.gm_call_hand_raised)
                        } else {
                            ""
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        stringResource(
                            if (participant.muted) {
                                R.string.gm_call_muted
                            } else {
                                R.string.gm_call_unmuted
                            },
                        ) + if (participant.videoJoined) {
                            " · " + stringResource(R.string.gm_call_video_on)
                        } else {
                            ""
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (context.caps.manageGroupCall && !participant.isSelf) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        TextButton(onClick = {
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
                        }) {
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

        if (current != null && context.caps.manageGroupCall &&
            context.members.isNotEmpty()
        ) {
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.gm_call_invite),
                style = MaterialTheme.typography.titleSmall,
            )
            val inCall = current.participants.map { it.peerId }.toSet()
            context.members.filter { it.id !in inCall }.take(50).forEach { member ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        member.title.ifBlank { member.id.value.toString() },
                        style = MaterialTheme.typography.bodyMedium,
                    )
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
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.gm_call_join_as),
            style = MaterialTheme.typography.titleSmall,
        )
        joinAsPeers?.forEach { peer ->
            GmSwitchRow(
                label = peer.title.ifBlank { peer.peerId.value.toString() },
                checked = peer.peerId == context.settings.groupcallJoinAsId,
            ) { checked ->
                if (checked) {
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
            }
        }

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
