package org.monogram.feature.profile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.monogram.core.models.AdminLogPage
import org.monogram.core.models.BoostList
import org.monogram.core.models.BoostStatus
import org.monogram.core.models.ChatStatistics
import org.monogram.core.models.GiveawayOption
import org.monogram.core.models.MyBoost
import org.monogram.core.models.PeerRef
import org.monogram.core.models.StarRefBot
import org.monogram.core.models.StarsRevenue
import org.monogram.core.models.GroupStarsStatus
import org.monogram.core.models.SuggestedStarRefBot
import org.monogram.feature.profile.ProfileStore
import org.monogram.feature.profile.R

// ---------------------------------------------------------------- A20 statistics

@Composable
internal fun GmStatisticsDialog(context: GmContext, onDismiss: () -> Unit) {
    val writer = remember { GmWriter(context, onDismiss) }
    var stats by remember { mutableStateOf<ChatStatistics?>(null) }
    LaunchedEffect(Unit) {
        stats = writer.load {
            context.client.getChatStats(context.peerId, context.settings.isBroadcast)
        }
    }
    GmDialogShell(
        title = stringResource(R.string.gm_statistics),
        busy = writer.busy,
        error = writer.error,
        onDismiss = onDismiss,
    ) {
        stats?.let { value ->
            GmInfoRow(
                stringResource(R.string.gm_stats_period),
                gmDate(value.periodMin) + " - " + gmDate(value.periodMax),
            )
            value.metrics.forEach { metric ->
                GmInfoRow(
                    stringResource(gmMetricLabel(metric.key)),
                    gmMetricValue(metric.current) +
                        if (metric.previous != 0.0) {
                            " (" + stringResource(
                                R.string.gm_stats_previous,
                                gmMetricValue(metric.previous),
                            ) + ")"
                        } else {
                            ""
                        },
                )
            }
            value.graphs.forEach { graph ->
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(gmGraphLabel(graph.key)),
                    style = MaterialTheme.typography.titleSmall,
                )
                val graphError = graph.error
                if (graphError != null) {
                    Text(
                        stringResource(R.string.gm_stats_graph_failed, graphError),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else {
                    GmStatChart(graph.series)
                }
            }
            value.tops.forEach { top ->
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text(
                        stringResource(gmTopLabel(top.key)) + ": " +
                            top.title.ifBlank { top.peerId.value.toString() },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        top.value.toString() +
                            if (top.detail.isNotBlank()) {
                                " · " + gmLocalizedDetail(top.detail)
                            } else {
                                ""
                            },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun gmMetricLabel(key: String): Int = when (key) {
    "followers" -> R.string.gm_stats_followers
    "views_per_post" -> R.string.gm_stats_views_per_post
    "shares_per_post" -> R.string.gm_stats_shares_per_post
    "reactions_per_post" -> R.string.gm_stats_reactions_per_post
    "views_per_story" -> R.string.gm_stats_views_per_story
    "shares_per_story" -> R.string.gm_stats_shares_per_story
    "reactions_per_story" -> R.string.gm_stats_reactions_per_story
    "enabled_notifications_percent" -> R.string.gm_stats_notifications
    "members" -> R.string.gm_stats_members
    "messages" -> R.string.gm_stats_messages
    "viewers" -> R.string.gm_stats_viewers
    "posters" -> R.string.gm_stats_posters
    else -> R.string.gm_statistics
}

private fun gmTopLabel(key: String): Int = when (key) {
    "top_poster" -> R.string.gm_stats_top_poster
    "top_admin" -> R.string.gm_stats_top_admin
    "top_inviter" -> R.string.gm_stats_top_inviter
    "recent_post" -> R.string.gm_stats_recent_post
    "recent_story" -> R.string.gm_stats_recent_story
    else -> R.string.gm_statistics
}

private fun gmMetricValue(value: Double): String =
    if (value == value.toLong().toDouble()) {
        value.toLong().toString()
    } else {
        String.format("%.1f", value)
    }

private fun gmGraphLabel(key: String): Int = when (key) {
    "growth" -> R.string.gm_graph_growth
    "followers" -> R.string.gm_graph_followers
    "members" -> R.string.gm_graph_members
    "mute" -> R.string.gm_graph_mute
    "top_hours" -> R.string.gm_graph_top_hours
    "interactions" -> R.string.gm_graph_interactions
    "views_by_source" -> R.string.gm_graph_views_by_source
    "new_followers_by_source" -> R.string.gm_graph_new_followers_by_source
    "new_members_by_source" -> R.string.gm_graph_new_members_by_source
    "languages" -> R.string.gm_graph_languages
    "reactions_by_emotion" -> R.string.gm_graph_reactions_by_emotion
    "messages" -> R.string.gm_graph_messages
    "actions" -> R.string.gm_graph_actions
    "weekdays" -> R.string.gm_graph_weekdays
    else -> R.string.gm_statistics
}

/** Grouped bar chart of every statistics series, scaled to the maximum. */
@Composable
private fun GmStatChart(series: List<List<Double>>) {
    val colors = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.error,
    )
    val max = series.flatten().maxOrNull()?.takeIf { it > 0 } ?: 1.0
    val groups = series.maxOfOrNull { it.size } ?: 0
    androidx.compose.foundation.Canvas(
        modifier = Modifier.fillMaxWidth().height(96.dp).padding(vertical = 4.dp),
    ) {
        if (groups == 0 || series.isEmpty()) return@Canvas
        val groupWidth = size.width / groups
        val barWidth = groupWidth / series.size
        series.forEachIndexed { seriesIndex, points ->
            points.forEachIndexed { index, point ->
                val barHeight = (point / max).toFloat() * size.height
                drawRect(
                    color = colors[seriesIndex % colors.size],
                    topLeft = androidx.compose.ui.geometry.Offset(
                        index * groupWidth + seriesIndex * barWidth,
                        size.height - barHeight,
                    ),
                    size = androidx.compose.ui.geometry.Size(
                        (barWidth * 0.8f).coerceAtLeast(1f),
                        barHeight.coerceAtLeast(1f),
                    ),
                )
            }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            gmMetricValue(series.firstOrNull()?.firstOrNull() ?: 0.0),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            gmMetricValue(series.firstOrNull()?.lastOrNull() ?: 0.0),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Localizes `key:value` detail tokens coming from the native layer. */
@Composable
internal fun gmLocalizedDetail(detail: String): String {
    val parts = mutableListOf<String>()
    for (token in detail.split(" ")) {
        val key = token.substringBefore(":", "")
        val value = token.substringAfter(":", token)
        parts += when (key) {
            "user" -> stringResource(R.string.gm_detail_user, value)
            "message" -> stringResource(R.string.gm_detail_message, value)
            "topic" -> stringResource(R.string.gm_detail_topic, value)
            "call" -> stringResource(R.string.gm_detail_call, value)
            "rank" -> stringResource(R.string.gm_detail_rank, value)
            "join_muted" -> stringResource(R.string.gm_call_join_muted) + ": " +
                stringResource(
                    if (value == "true") R.string.gm_value_on else R.string.gm_value_off,
                )
            "forwards" -> stringResource(R.string.gm_detail_forwards, value)
            "reactions" -> stringResource(R.string.gm_detail_reactions, value)
            "avg_chars" -> stringResource(R.string.gm_detail_avg_chars, value)
            "deleted" -> stringResource(R.string.gm_detail_deleted, value)
            "kicked" -> stringResource(R.string.gm_detail_kicked, value)
            "banned" -> stringResource(R.string.gm_detail_banned, value)
            else -> when (token) {
                "true" -> stringResource(R.string.gm_value_on)
                "false" -> stringResource(R.string.gm_value_off)
                else -> token
            }
        }
    }
    return parts.joinToString(" · ")
}

// ---------------------------------------------------------------- A21 admin log

@Composable
internal fun GmAdminLogDialog(context: GmContext, onDismiss: () -> Unit) {
    val writer = remember { GmWriter(context, onDismiss) }
    var query by remember { mutableStateOf("") }
    var appliedQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("") }
    var page by remember { mutableStateOf<AdminLogPage?>(null) }
    var maxId by remember { mutableStateOf(0L) }
    LaunchedEffect(appliedQuery, filter, maxId) {
        val loaded = writer.load {
            context.client.getAdminLog(context.peerId, appliedQuery, filter, maxId, 50)
        }
        if (loaded != null) {
            page = if (maxId == 0L) {
                loaded
            } else {
                page?.copy(
                    events = page!!.events + loaded.events,
                    nextMaxId = loaded.nextMaxId,
                ) ?: loaded
            }
        }
    }
    val filters = listOf(
        "" to R.string.gm_log_all,
        "join" to R.string.gm_log_join,
        "leave" to R.string.gm_log_leave,
        "invite" to R.string.gm_log_invite,
        "ban" to R.string.gm_log_ban,
        "unban" to R.string.gm_log_unban,
        "kick" to R.string.gm_log_kick,
        "unkick" to R.string.gm_log_unkick,
        "promote" to R.string.gm_log_promote,
        "demote" to R.string.gm_log_demote,
        "info" to R.string.gm_log_info,
        "settings" to R.string.gm_log_settings,
        "pinned" to R.string.gm_log_pinned,
        "edit" to R.string.gm_log_edit,
        "delete" to R.string.gm_log_delete,
        "group_call" to R.string.gm_log_group_call,
        "invites" to R.string.gm_log_invites,
        "send" to R.string.gm_log_send,
        "forums" to R.string.gm_log_forums,
        "sub_extend" to R.string.gm_log_sub_extend,
        "edit_rank" to R.string.gm_log_edit_rank,
    )
    GmDialogShell(
        title = stringResource(R.string.gm_admin_log),
        busy = writer.busy,
        error = writer.error,
        onDismiss = onDismiss,
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(stringResource(R.string.profile_manage_search)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(onClick = {
            appliedQuery = query
            maxId = 0L
            page = null
        }) {
            Text(stringResource(R.string.profile_manage_search))
        }
        filters.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { (value, label) ->
                    FilterChip(
                        selected = filter == value,
                        onClick = {
                            filter = value
                            maxId = 0L
                            page = null
                        },
                        label = { Text(stringResource(label)) },
                    )
                }
            }
        }
        page?.events?.forEach { event ->
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(
                    stringResource(gmAdminLogActionLabel(event.action)) +
                        if (event.detail.isNotBlank()) {
                            " · " + gmLocalizedDetail(event.detail)
                        } else {
                            ""
                        },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    event.userTitle.ifBlank { event.userId.value.toString() } +
                        " · " + gmDate(event.date),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (page?.events?.isEmpty() == true) {
            Text(stringResource(R.string.profile_panel_empty))
        }
        if (page != null && page!!.nextMaxId != 0L && page!!.events.isNotEmpty()) {
            TextButton(onClick = { maxId = page!!.nextMaxId }) {
                Text(stringResource(R.string.profile_show_more))
            }
        }
    }
}


private fun gmAdminLogActionLabel(action: String): Int = when (action) {
    "ChangeTitle" -> R.string.gm_log_action_change_title
    "ChangeAbout" -> R.string.gm_log_action_change_about
    "ChangeUsername" -> R.string.gm_log_action_change_username
    "ChangePhoto" -> R.string.gm_log_action_change_photo
    "ToggleInvites" -> R.string.gm_log_action_toggle_invites
    "ToggleSignatures" -> R.string.gm_log_action_toggle_signatures
    "UpdatePinned" -> R.string.gm_log_action_update_pinned
    "EditMessage" -> R.string.gm_log_action_edit_message
    "DeleteMessage" -> R.string.gm_log_action_delete_message
    "ParticipantJoin" -> R.string.gm_log_action_participant_join
    "ParticipantLeave" -> R.string.gm_log_action_participant_leave
    "ParticipantInvite" -> R.string.gm_log_action_participant_invite
    "ParticipantToggleBan" -> R.string.gm_log_action_participant_toggle_ban
    "ParticipantToggleAdmin" -> R.string.gm_log_action_participant_toggle_admin
    "ChangeStickerSet" -> R.string.gm_log_action_change_sticker_set
    "TogglePreHistoryHidden" -> R.string.gm_log_action_toggle_pre_history_hidden
    "DefaultBannedRights" -> R.string.gm_log_action_default_banned_rights
    "StopPoll" -> R.string.gm_log_action_stop_poll
    "ChangeLinkedChat" -> R.string.gm_log_action_change_linked_chat
    "ChangeLocation" -> R.string.gm_log_action_change_location
    "ToggleSlowMode" -> R.string.gm_log_action_toggle_slow_mode
    "StartGroupCall" -> R.string.gm_log_action_start_group_call
    "DiscardGroupCall" -> R.string.gm_log_action_discard_group_call
    "ParticipantMute" -> R.string.gm_log_action_participant_mute
    "ParticipantUnmute" -> R.string.gm_log_action_participant_unmute
    "ToggleGroupCallSetting" -> R.string.gm_log_action_toggle_group_call_setting
    "ParticipantJoinByInvite" -> R.string.gm_log_action_participant_join_by_invite
    "ExportedInviteDelete" -> R.string.gm_log_action_exported_invite_delete
    "ExportedInviteRevoke" -> R.string.gm_log_action_exported_invite_revoke
    "ExportedInviteEdit" -> R.string.gm_log_action_exported_invite_edit
    "ParticipantVolume" -> R.string.gm_log_action_participant_volume
    "ChangeHistoryTtl" -> R.string.gm_log_action_change_history_ttl
    "ParticipantJoinByRequest" -> R.string.gm_log_action_participant_join_by_request
    "ToggleNoForwards" -> R.string.gm_log_action_toggle_no_forwards
    "SendMessage" -> R.string.gm_log_action_send_message
    "ChangeAvailableReactions" -> R.string.gm_log_action_change_available_reactions
    "ChangeUsernames" -> R.string.gm_log_action_change_usernames
    "ToggleForum" -> R.string.gm_log_action_toggle_forum
    "CreateTopic" -> R.string.gm_log_action_create_topic
    "EditTopic" -> R.string.gm_log_action_edit_topic
    "DeleteTopic" -> R.string.gm_log_action_delete_topic
    "PinTopic" -> R.string.gm_log_action_pin_topic
    "ToggleAntiSpam" -> R.string.gm_log_action_toggle_anti_spam
    "ChangePeerColor" -> R.string.gm_log_action_change_peer_color
    "ChangeProfilePeerColor" -> R.string.gm_log_action_change_profile_peer_color
    "ChangeWallpaper" -> R.string.gm_log_action_change_wallpaper
    "ChangeEmojiStatus" -> R.string.gm_log_action_change_emoji_status
    "ChangeEmojiStickerSet" -> R.string.gm_log_action_change_emoji_sticker_set
    "ToggleSignatureProfiles" -> R.string.gm_log_action_toggle_signature_profiles
    "ParticipantSubExtend" -> R.string.gm_log_action_participant_sub_extend
    "ToggleAutotranslation" -> R.string.gm_log_action_toggle_autotranslation
    "ParticipantEditRank" -> R.string.gm_log_action_participant_edit_rank
    else -> R.string.gm_admin_log
}

// ---------------------------------------------------------------- A22 view as / send as

@Composable
internal fun GmViewAsDialog(
    context: GmContext,
    state: ProfileStore.State,
    onDismiss: () -> Unit,
) {
    val profile = state.profile
    GmDialogShell(
        title = stringResource(R.string.gm_view_as),
        busy = false,
        error = null,
        onDismiss = onDismiss,
    ) {
        Text(
            stringResource(R.string.gm_view_as_text),
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(12.dp))
        // Subscriber rendering: exactly the public surface, no Manage rows.
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            androidx.compose.foundation.layout.Box(
                modifier = Modifier
                    .padding(end = 12.dp)
                    .background(
                        MaterialTheme.colorScheme.primaryContainer,
                        androidx.compose.foundation.shape.CircleShape,
                    )
                    .padding(18.dp),
                contentAlignment = androidx.compose.ui.Alignment.Center,
            ) {
                Text(
                    profile?.title?.take(1)?.uppercase().orEmpty(),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Column {
                Text(
                    profile?.title.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    stringResource(
                        if (context.settings.isBroadcast) {
                            R.string.profile_subscribers_count
                        } else {
                            R.string.profile_members_count
                        },
                        context.settings.participantsCount,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                profile?.username?.let { username ->
                    Text(
                        "@$username",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        profile?.about?.takeIf { it.isNotBlank() }?.let { about ->
            Spacer(Modifier.height(8.dp))
            Text(about, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = {
            context.component.onOpenPeer(context.peerId)
            onDismiss()
        }) {
            Text(
                stringResource(
                    if (context.settings.isBroadcast) {
                        R.string.profile_open_channel
                    } else {
                        R.string.profile_message
                    },
                ),
            )
        }
        // Broadcast subscribers never see a member list.
        if (!context.settings.isBroadcast && state.members.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.profile_tab_members),
                style = MaterialTheme.typography.titleSmall,
            )
            state.members.take(20).forEach { member ->
                Text(
                    member.title.ifBlank { member.id.value.toString() },
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
internal fun GmSendAsDialog(context: GmContext, onDismiss: () -> Unit) {
    val writer = remember { GmWriter(context, onDismiss) }
    val scope = rememberCoroutineScope()
    var peers by remember { mutableStateOf<List<PeerRef>?>(null) }
    LaunchedEffect(Unit) {
        peers = writer.load { context.client.getSendAsPeers(context.peerId) }
    }
    GmDialogShell(
        title = stringResource(R.string.gm_send_as),
        busy = writer.busy,
        error = writer.error,
        onDismiss = onDismiss,
    ) {
        peers?.forEach { peer ->
            GmSwitchRow(
                label = peer.title.ifBlank { peer.peerId.value.toString() } +
                    if (peer.premiumRequired) {
                        " · " + stringResource(R.string.gm_premium_required)
                    } else {
                        ""
                    },
                checked = peer.peerId == context.settings.defaultSendAsId,
            ) { checked ->
                if (checked) {
                    scope.launch {
                        writer.run {
                            context.client.saveDefaultSendAs(context.peerId, peer.peerId)
                        }
                    }
                }
            }
        }
        if (peers?.isEmpty() == true) {
            Text(stringResource(R.string.profile_panel_empty))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.gm_send_as_default_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(R.string.gm_send_as_per_message_failed),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

// ---------------------------------------------------------------- A23 similar channels

@Composable
internal fun GmSimilarDialog(context: GmContext, onDismiss: () -> Unit) {
    val writer = remember { GmWriter(context, onDismiss) }
    val scope = rememberCoroutineScope()
    var peers by remember { mutableStateOf<List<PeerRef>?>(null) }
    LaunchedEffect(Unit) {
        peers = writer.load { context.client.getSimilarChannels(context.peerId) }
    }
    GmDialogShell(
        title = stringResource(R.string.gm_similar_channels),
        busy = writer.busy,
        error = writer.error,
        onDismiss = onDismiss,
    ) {
        peers?.forEach { peer ->
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(
                    peer.title.ifBlank { peer.peerId.value.toString() },
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    listOfNotNull(
                        peer.username?.let { "@$it" },
                        peer.membersCount.takeIf { it > 0 }?.let {
                            stringResource(R.string.profile_subscribers_count, it)
                        },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        context.component.onOpenPeer(peer.peerId)
                        onDismiss()
                    }) {
                        Text(stringResource(R.string.profile_open_channel))
                    }
                    TextButton(onClick = {
                        scope.launch {
                            writer.load { context.client.joinChat(peer.peerId) }
                        }
                    }) {
                        Text(stringResource(R.string.gm_join))
                    }
                }
            }
        }
        if (peers?.isEmpty() == true) {
            Text(stringResource(R.string.profile_panel_empty))
        }
    }
}

// ---------------------------------------------------------------- A24 boosts

@Composable
internal fun GmBoostsDialog(context: GmContext, onDismiss: () -> Unit) {
    val writer = remember { GmWriter(context, onDismiss) }
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<BoostStatus?>(null) }
    var list by remember { mutableStateOf<BoostList?>(null) }
    var myBoosts by remember { mutableStateOf<List<MyBoost>?>(null) }
    var tick by remember { mutableStateOf(0) }
    var selectedSlots by remember { mutableStateOf<Set<Int>?>(null) }
    LaunchedEffect(tick) {
        status = writer.load { context.client.getBoostStatus(context.peerId) }
        list = writer.load { context.client.getBoostsList(context.peerId, "", 50) }
        myBoosts = writer.load { context.client.getMyBoosts() }
    }
    GmDialogShell(
        title = stringResource(R.string.gm_boosts),
        busy = writer.busy,
        error = writer.error,
        onDismiss = onDismiss,
    ) {
        status?.let { value ->
            GmInfoRow(stringResource(R.string.gm_boost_level), value.level.toString())
            GmInfoRow(stringResource(R.string.gm_boost_count), value.boosts.toString())
            if (value.nextLevelBoosts > 0) {
                GmInfoRow(
                    stringResource(R.string.gm_boost_next_level),
                    value.nextLevelBoosts.toString(),
                )
            }
            if (value.premiumAudienceTotal > 0) {
                GmInfoRow(
                    stringResource(R.string.gm_boost_premium_audience),
                    String.format(
                        "%.1f%%",
                        value.premiumAudiencePart * 100.0 / value.premiumAudienceTotal,
                    ),
                )
            }
            if (value.boostUrl.isNotBlank()) {
                GmInfoRow(stringResource(R.string.gm_boost_url), value.boostUrl)
            }
            if (value.myBoost) {
                Text(stringResource(R.string.gm_boost_applied_by_you))
            }
        }
        val freeSlots = myBoosts?.filter { it.peerId.value == 0L } ?: emptyList()
        if (freeSlots.isNotEmpty()) {
            val chosen = selectedSlots ?: freeSlots.map { it.slot }.toSet()
            freeSlots.forEach { boost ->
                GmSwitchRow(
                    label = stringResource(R.string.gm_boost_my_slot, boost.slot),
                    checked = boost.slot in chosen,
                ) { checked ->
                    selectedSlots = if (checked) {
                        chosen + boost.slot
                    } else {
                        chosen - boost.slot
                    }
                }
            }
            TextButton(
                onClick = {
                    scope.launch {
                        val result = writer.load {
                            context.client.applyBoost(context.peerId, chosen.toList())
                        }
                        if (result != null) {
                            selectedSlots = null
                            tick++
                        }
                    }
                },
                enabled = chosen.isNotEmpty(),
            ) {
                Text(stringResource(R.string.gm_boost_apply))
            }
        }
        myBoosts?.filter { it.peerId.value != 0L }?.forEach { boost ->
            GmInfoRow(
                stringResource(R.string.gm_boost_my_slot, boost.slot),
                boost.title.ifBlank { boost.peerId.value.toString() } +
                    " · " + gmDate(boost.expires),
            )
        }
        list?.boosts?.forEach { boost ->
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(
                    boost.userTitle.ifBlank { boost.userId.value.toString() },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    gmDate(boost.date) + " - " + gmDate(boost.expires) +
                        if (boost.multiplier > 1) " · x" + boost.multiplier else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (list?.boosts?.isEmpty() == true) {
            Text(stringResource(R.string.profile_panel_empty))
        }
        val nextOffset = list?.nextOffset
        if (!nextOffset.isNullOrBlank()) {
            TextButton(onClick = {
                scope.launch {
                    val page = writer.load {
                        context.client.getBoostsList(context.peerId, nextOffset, 50)
                    }
                    if (page != null) {
                        list = page.copy(
                            boosts = (list?.boosts ?: emptyList()) + page.boosts,
                        )
                    }
                }
            }) {
                Text(stringResource(R.string.profile_show_more))
            }
        }
    }
}

/** Store amounts arrive in minor units; show them as people read prices. */
private fun gmHumanPrice(currency: String, amountMinor: Long): String {
    val major = amountMinor / 100
    val minor = (amountMinor % 100).toInt()
    val value = if (minor == 0) {
        major.toString()
    } else {
        String.format("%d.%02d", major, minor)
    }
    return if (currency.isBlank()) value else "$currency $value"
}

// ---------------------------------------------------------------- A24 giveaway

@Composable
internal fun GmGiveawayDialog(context: GmContext, onDismiss: () -> Unit) {
    val writer = remember { GmWriter(context, onDismiss) }
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<BoostStatus?>(null) }
    var options by remember { mutableStateOf<List<GiveawayOption>?>(null) }
    var onlyNew by remember { mutableStateOf(false) }
    var winnersVisible by remember { mutableStateOf(true) }
    var days by remember { mutableStateOf("7") }
    var prize by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        status = writer.load { context.client.getBoostStatus(context.peerId) }
        options = writer.load { context.client.getStarsGiveawayOptions() }
    }
    GmDialogShell(
        title = stringResource(R.string.gm_giveaway),
        busy = writer.busy,
        error = writer.error,
        onDismiss = onDismiss,
    ) {
        GmSwitchRow(stringResource(R.string.gm_giveaway_only_new), onlyNew) {
            onlyNew = it
        }
        GmSwitchRow(stringResource(R.string.gm_giveaway_winners_visible), winnersVisible) {
            winnersVisible = it
        }
        OutlinedTextField(
            value = days,
            onValueChange = { days = it.filter(Char::isDigit) },
            label = { Text(stringResource(R.string.gm_giveaway_days)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = prize,
            onValueChange = { prize = it },
            label = { Text(stringResource(R.string.gm_giveaway_prize)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.gm_giveaway_prepaid),
            style = MaterialTheme.typography.titleSmall,
        )
        status?.prepaidGiveaways?.forEach { giveaway ->
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(
                    if (giveaway.stars > 0) {
                        stringResource(
                            R.string.gm_giveaway_stars_item,
                            giveaway.stars,
                            giveaway.quantity,
                        )
                    } else {
                        stringResource(
                            R.string.gm_giveaway_premium_item,
                            giveaway.months,
                            giveaway.quantity,
                        )
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                TextButton(
                    onClick = {
                        scope.launch {
                            writer.run {
                                val until = (System.currentTimeMillis() / 1000L).toInt() +
                                    (days.toIntOrNull() ?: 7) * 86400
                                context.client.launchPrepaidGiveaway(
                                    context.peerId,
                                    giveaway.id,
                                    giveaway.stars,
                                    giveaway.quantity,
                                    giveaway.months,
                                    until,
                                    onlyNew,
                                    winnersVisible,
                                    prize.takeIf { it.isNotBlank() },
                                )
                            }
                        }
                    },
                    enabled = days.toIntOrNull() != null,
                ) {
                    Text(stringResource(R.string.gm_giveaway_launch))
                }
            }
        }
        if (status?.prepaidGiveaways?.isEmpty() == true) {
            Text(stringResource(R.string.profile_panel_empty))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.gm_giveaway_options),
            style = MaterialTheme.typography.titleSmall,
        )
        options?.forEach { option ->
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                GmInfoRow(
                    stringResource(
                        R.string.gm_giveaway_option_item,
                        option.stars,
                        option.yearlyBoosts,
                    ),
                    gmHumanPrice(option.currency, option.amount),
                )
                if (option.winnerCounts.isNotEmpty()) {
                    Text(
                        stringResource(
                            R.string.gm_giveaway_winner_counts,
                            option.winnerCounts.joinToString(", "),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Text(
            stringResource(R.string.gm_giveaway_buy_unavailable),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

// ---------------------------------------------------------------- A24 Stars

@Composable
internal fun GmStarsDialog(context: GmContext, onDismiss: () -> Unit) {
    val writer = remember { GmWriter(context, onDismiss) }
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<GroupStarsStatus?>(null) }
    var revenue by remember { mutableStateOf<StarsRevenue?>(null) }
    var inbound by remember { mutableStateOf(true) }
    var password by remember { mutableStateOf("") }
    var withdrawalUrl by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(inbound) {
        status = writer.load {
            context.client.getStarsTransactions(context.peerId, "", 50, inbound)
        }
        if (revenue == null) {
            revenue = writer.load { context.client.getStarsRevenue(context.peerId) }
        }
    }
    GmDialogShell(
        title = stringResource(R.string.gm_stars),
        busy = writer.busy,
        error = writer.error,
        onDismiss = onDismiss,
    ) {
        status?.let { value ->
            GmInfoRow(
                stringResource(R.string.gm_stars_balance),
                value.balance.toString(),
            )
        }
        revenue?.let { value ->
            GmInfoRow(stringResource(R.string.gm_stars_current), value.current.toString())
            GmInfoRow(
                stringResource(R.string.gm_stars_available),
                value.available.toString(),
            )
            GmInfoRow(stringResource(R.string.gm_stars_overall), value.overall.toString())
            if (value.nextWithdrawalAt > 0) {
                GmInfoRow(
                    stringResource(R.string.gm_stars_next_withdrawal),
                    gmDate(value.nextWithdrawalAt),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = inbound,
                onClick = { inbound = true },
                label = { Text(stringResource(R.string.gm_stars_inbound)) },
            )
            FilterChip(
                selected = !inbound,
                onClick = { inbound = false },
                label = { Text(stringResource(R.string.gm_stars_outbound)) },
            )
        }
        status?.history?.forEach { tx ->
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(
                    (tx.title ?: tx.description ?: tx.id) + " · " + tx.amount,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    gmDate(tx.date),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (status?.history?.isEmpty() == true) {
            Text(stringResource(R.string.profile_panel_empty))
        }
        Spacer(Modifier.height(8.dp))
        if (revenue?.withdrawalEnabled == false) {
            Text(
                stringResource(R.string.gm_stars_withdrawal_disabled),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text(stringResource(R.string.profile_manage_password)) },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(
            onClick = {
                scope.launch {
                    withdrawalUrl = writer.load {
                        context.client.getStarsWithdrawalUrl(context.peerId, password)
                    }
                }
            },
            enabled = revenue?.withdrawalEnabled == true,
        ) {
            Text(stringResource(R.string.gm_stars_withdrawal_url))
        }
        withdrawalUrl?.let { url ->
            Text(url, style = MaterialTheme.typography.bodySmall)
        }
    }
}

// ---------------------------------------------------------------- A24 affiliate

@Composable
internal fun GmAffiliateDialog(context: GmContext, onDismiss: () -> Unit) {
    val writer = remember { GmWriter(context, onDismiss) }
    val scope = rememberCoroutineScope()
    var connected by remember { mutableStateOf<List<StarRefBot>?>(null) }
    var suggested by remember { mutableStateOf<List<SuggestedStarRefBot>?>(null) }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(tick) {
        connected = writer.load { context.client.getConnectedStarRefBots(context.peerId) }
        suggested = writer.load { context.client.getSuggestedStarRefBots(context.peerId) }
    }
    GmDialogShell(
        title = stringResource(R.string.gm_affiliate),
        busy = writer.busy,
        error = writer.error,
        onDismiss = onDismiss,
    ) {
        Text(
            stringResource(R.string.gm_affiliate_connected),
            style = MaterialTheme.typography.titleSmall,
        )
        connected?.forEach { bot ->
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(
                    bot.title.ifBlank { bot.botId.value.toString() } +
                        (bot.username?.let { " @$it" } ?: ""),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    stringResource(
                        R.string.gm_affiliate_commission,
                        bot.commissionPermille / 10.0,
                    ) + " · " + bot.url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = {
                    scope.launch {
                        val result = writer.load {
                            context.client.editConnectedStarRefBot(
                                context.peerId,
                                bot.url,
                                !bot.revoked,
                            )
                        }
                        if (result != null) tick++
                    }
                }) {
                    Text(
                        stringResource(
                            if (bot.revoked) {
                                R.string.gm_affiliate_restore
                            } else {
                                R.string.gm_affiliate_revoke
                            },
                        ),
                    )
                }
            }
        }
        if (connected?.isEmpty() == true) {
            Text(stringResource(R.string.profile_panel_empty))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.gm_affiliate_suggested),
            style = MaterialTheme.typography.titleSmall,
        )
        suggested?.forEach { bot ->
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(
                    bot.title.ifBlank { bot.botId.value.toString() } +
                        (bot.username?.let { " @$it" } ?: ""),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    stringResource(
                        R.string.gm_affiliate_commission,
                        bot.commissionPermille / 10.0,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = {
                    scope.launch {
                        val result = writer.load {
                            context.client.connectStarRefBot(context.peerId, bot.botId)
                        }
                        if (result != null) tick++
                    }
                }) {
                    Text(stringResource(R.string.gm_affiliate_connect))
                }
            }
        }
        if (suggested?.isEmpty() == true) {
            Text(stringResource(R.string.profile_panel_empty))
        }
    }
}

// ---------------------------------------------------------------- A38 suggested posts

@Composable
internal fun GmSuggestedPostsDialog(context: GmContext, onDismiss: () -> Unit) {
    val writer = remember { GmWriter(context, onDismiss) }
    val scope = rememberCoroutineScope()
    val caps = context.caps
    val monoforumId = if (context.settings.monoforum) {
        context.peerId
    } else {
        context.settings.linkedMonoforumId
    }
    var text by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var sendSchedule by remember { mutableStateOf(0) }
    var approveSchedule by remember { mutableStateOf(0) }
    var comment by remember { mutableStateOf("") }
    var pending by remember {
        mutableStateOf<List<org.monogram.core.models.SuggestedPostItem>?>(null)
    }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(tick) {
        if (caps.suggestedReview && monoforumId != null) {
            pending = writer.load {
                context.client.getSuggestedPosts(monoforumId, 50)
            }
        }
    }
    GmDialogShell(
        title = stringResource(R.string.gm_suggested_posts),
        busy = writer.busy,
        error = writer.error,
        onDismiss = onDismiss,
    ) {
        monoforumId?.let { monoforum ->
            TextButton(onClick = {
                context.component.onOpenPeer(monoforum)
                onDismiss()
            }) {
                Text(stringResource(R.string.gm_open_direct_messages))
            }
        }
        if (context.settings.pendingSuggestions.isNotEmpty()) {
            GmInfoRow(
                stringResource(R.string.gm_suggested_pending),
                context.settings.pendingSuggestions.joinToString(", "),
            )
        }
        if (caps.suggestedReview) {
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.gm_suggested_pending),
                style = MaterialTheme.typography.titleSmall,
            )
            GmScheduleField(
                label = stringResource(R.string.gm_suggested_schedule),
                epochSeconds = approveSchedule,
                onChange = { approveSchedule = it },
            )
            OutlinedTextField(
                value = comment,
                onValueChange = { comment = it },
                label = { Text(stringResource(R.string.gm_suggested_comment)) },
                modifier = Modifier.fillMaxWidth(),
            )
            pending?.forEach { item ->
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Text(
                        item.fromTitle.ifBlank { item.fromId.value.toString() } +
                            " · " + gmDate(item.date),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    if (item.message.isNotBlank()) {
                        Text(item.message, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (item.priceStars > 0) {
                        Text(
                            stringResource(R.string.gm_suggested_price_stars, item.priceStars),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    when {
                        item.accepted -> Text(
                            stringResource(R.string.gm_suggested_accepted),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        item.rejected -> Text(
                            stringResource(R.string.gm_suggested_rejected),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        monoforumId != null -> Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TextButton(onClick = {
                                scope.launch {
                                    val result = writer.load {
                                        context.client.setSuggestedPostApproval(
                                            monoforumId,
                                            item.id,
                                            approved = true,
                                            scheduleDate = approveSchedule,
                                            rejectComment = null,
                                        )
                                    }
                                    if (result != null) tick++
                                }
                            }) {
                                Text(stringResource(R.string.gm_suggested_approve))
                            }
                            TextButton(onClick = {
                                scope.launch {
                                    val result = writer.load {
                                        context.client.setSuggestedPostApproval(
                                            monoforumId,
                                            item.id,
                                            approved = false,
                                            scheduleDate = 0,
                                            rejectComment = comment.ifBlank { null },
                                        )
                                    }
                                    if (result != null) tick++
                                }
                            }) {
                                Text(stringResource(R.string.gm_suggested_reject))
                            }
                        }
                    }
                }
            }
            if (pending?.isEmpty() == true) {
                Text(stringResource(R.string.profile_panel_empty))
            }
        }
        if (!context.settings.monoforum && monoforumId != null) {
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.gm_suggested_send),
                style = MaterialTheme.typography.titleSmall,
            )
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(R.string.gm_suggested_text)) },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = price,
                onValueChange = { price = it.filter(Char::isDigit) },
                label = { Text(stringResource(R.string.gm_suggested_price)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            GmScheduleField(
                label = stringResource(R.string.gm_suggested_schedule),
                epochSeconds = sendSchedule,
                onChange = { sendSchedule = it },
            )
            TextButton(
                onClick = {
                    scope.launch {
                        val result = writer.load {
                            context.client.sendSuggestedPost(
                                monoforumId,
                                text,
                                price.toLongOrNull() ?: 0L,
                                sendSchedule,
                            )
                        }
                        if (result != null) {
                            text = ""
                            price = ""
                            sendSchedule = 0
                        }
                    }
                },
                enabled = text.isNotBlank(),
            ) {
                Text(stringResource(R.string.gm_suggested_send))
            }
        }
    }
}
