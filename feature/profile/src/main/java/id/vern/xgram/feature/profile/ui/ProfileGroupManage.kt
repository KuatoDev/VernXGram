package id.vern.xgram.feature.profile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AddReaction
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.HowToReg
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WavingHand
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import id.vern.xgram.core.ui.components.verticalFadingEdges
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch
import id.vern.xgram.core.common.Outcome
import id.vern.xgram.core.models.GroupManageCapabilities
import id.vern.xgram.core.models.GroupManageSettings
import id.vern.xgram.core.models.PeerId
import id.vern.xgram.core.models.PeerRef
import id.vern.xgram.core.models.groupManageCapabilities
import id.vern.xgram.core.ui.R as CoreR
import id.vern.xgram.core.ui.components.AppAlertDialog
import id.vern.xgram.core.ui.components.PeerPickerRow
import id.vern.xgram.core.ui.components.PeerPickerSheet
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import id.vern.xgram.core.ui.components.RollingNumberText
import id.vern.xgram.feature.profile.ProfileComponent
import id.vern.xgram.feature.profile.ProfileStore
import id.vern.xgram.feature.profile.R
import id.vern.xgram.core.ui.menu.AppDropdownMenu

internal class GmContext(
    val component: ProfileComponent,
    val peerId: PeerId,
    val settings: GroupManageSettings,
    val caps: GroupManageCapabilities,
    val members: List<id.vern.xgram.core.models.ProfileMember>,
    val reload: () -> Unit,
) {
    val client get() = component.manageClient
}

internal enum class GmDialog {
    VideoChat, Statistics, AdminLog, ViewAs, SendAs, Similar, Boosts,
    Giveaway, Stars, Affiliate, SuggestedPosts, SlowMode, Signatures,
    LinkedDiscussion, DirectMessages, History, Banned, Welcome, Delete,
    Reactions, EmojiStatus, ChannelColor, JoinRequest,
}

/**
 * Manage options beyond the basic edit/admins/permissions rows: video
 * chats, statistics, admin log, send-as, similar channels, boosts,
 * giveaways, Stars, suggested posts and the channel/group settings.
 * Rows follow the account's rights; no right, no row.
 */
@Composable
internal fun ProfileGroupManageSection(
    state: ProfileStore.State,
    component: ProfileComponent,
) {
    val management = state.management ?: return
    var settings by remember(state.peerId) { mutableStateOf<GroupManageSettings?>(null) }
    var loadError by remember(state.peerId) { mutableStateOf<String?>(null) }
    var reloadTick by remember(state.peerId) { mutableStateOf(0) }
    var dialog by remember(state.peerId) { mutableStateOf<GmDialog?>(null) }
    var busy by remember(state.peerId) { mutableStateOf(false) }
    var writeError by remember(state.peerId) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(state.peerId, reloadTick) {
        when (val result = component.manageClient.getGroupManageSettings(state.peerId)) {
            is Outcome.Ok -> {
                settings = result.value
                loadError = null
            }
            is Outcome.Err -> loadError = result.message
        }
    }

    val current = settings ?: run {
        loadError?.let { message ->
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        return
    }
    val caps = groupManageCapabilities(management, current)
    if (!caps.any) return
    val context = GmContext(component, state.peerId, current, caps, state.members) {
        reloadTick++
    }

    fun toggle(write: suspend () -> Outcome<Unit>) {
        if (busy) return
        busy = true
        writeError = null
        scope.launch {
            when (val result = write()) {
                is Outcome.Ok -> reloadTick++
                is Outcome.Err -> writeError = result.message
            }
            busy = false
        }
    }

    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        if (caps.groupCall) {
            GmRow(
                label = stringResource(
                    if (current.isBroadcast) R.string.gm_live_stream
                    else R.string.gm_video_chat,
                ),
                icon = if (current.isBroadcast) {
                    Icons.Outlined.LiveTv
                } else {
                    Icons.Outlined.Videocam
                },
            ) { dialog = GmDialog.VideoChat }
        }
        if (caps.statistics) {
            GmRow(
                stringResource(R.string.gm_statistics),
                icon = Icons.Outlined.BarChart,
            ) { dialog = GmDialog.Statistics }
        }
        if (caps.adminLog) {
            GmRow(
                stringResource(R.string.gm_admin_log),
                icon = Icons.Outlined.History,
            ) { dialog = GmDialog.AdminLog }
        }
        if (management.creator || management.isAdmin) {
            GmRow(
                stringResource(R.string.gm_view_as),
                icon = Icons.Outlined.Visibility,
            ) { dialog = GmDialog.ViewAs }
        }
        if (caps.sendAs) {
            GmRow(
                stringResource(R.string.gm_send_as),
                icon = Icons.AutoMirrored.Outlined.Send,
            ) { dialog = GmDialog.SendAs }
        }
        if (caps.similarChannels) {
            GmRow(
                stringResource(R.string.gm_similar_channels),
                icon = Icons.Outlined.Explore,
            ) { dialog = GmDialog.Similar }
        }
        if (caps.boosts) {
            GmRow(
                stringResource(R.string.gm_boosts),
                icon = Icons.Outlined.RocketLaunch,
            ) { dialog = GmDialog.Boosts }
        }
        if (caps.giveaway) {
            GmRow(
                stringResource(R.string.gm_giveaway),
                icon = Icons.Outlined.CardGiftcard,
            ) { dialog = GmDialog.Giveaway }
        }
        if (caps.stars) {
            GmRow(
                stringResource(R.string.gm_stars),
                icon = Icons.Outlined.Star,
            ) { dialog = GmDialog.Stars }
        }
        if (caps.affiliate) {
            GmRow(
                stringResource(R.string.gm_affiliate),
                icon = Icons.Outlined.Link,
            ) { dialog = GmDialog.Affiliate }
        }
        if (caps.suggestedPosts) {
            GmRow(
                stringResource(R.string.gm_suggested_posts),
                icon = Icons.Outlined.Mail,
            ) { dialog = GmDialog.SuggestedPosts }
        }
        if (caps.slowMode) {
            GmRow(
                label = stringResource(R.string.gm_slow_mode),
                icon = Icons.Outlined.Timer,
                value = if (current.slowmodeSeconds > 0) {
                    stringResource(R.string.gm_seconds, current.slowmodeSeconds)
                } else {
                    stringResource(R.string.gm_off)
                },
            ) { dialog = GmDialog.SlowMode }
        }
        if (caps.signatures) {
            GmRow(
                stringResource(R.string.gm_sign_messages),
                icon = Icons.Outlined.Draw,
            ) { dialog = GmDialog.Signatures }
        }
        if (caps.linkedDiscussion) {
            GmRow(
                stringResource(R.string.gm_linked_discussion),
                icon = Icons.Outlined.Forum,
            ) { dialog = GmDialog.LinkedDiscussion }
        }
        if (caps.directMessages) {
            GmRow(
                stringResource(R.string.gm_direct_messages),
                icon = Icons.AutoMirrored.Outlined.Chat,
            ) { dialog = GmDialog.DirectMessages }
        }
        if (caps.contentProtection) {
            GmSwitchRow(
                label = stringResource(R.string.gm_content_protection),
                checked = current.noforwards,
                enabled = !busy,
                icon = Icons.Outlined.Lock,
            ) { enabled ->
                toggle {
                    component.manageClient.setNoForwards(state.peerId, enabled)
                }
            }
        }
        if (caps.historyVisibility || caps.historyTtl) {
            GmRow(
                stringResource(R.string.gm_history),
                icon = Icons.Outlined.Schedule,
            ) { dialog = GmDialog.History }
        }
        if (caps.joinByRequest) {
            GmRow(
                stringResource(R.string.gm_join_by_request),
                icon = Icons.Outlined.HowToReg,
            ) { dialog = GmDialog.JoinRequest }
        }
        if (caps.bannedLists) {
            GmRow(
                stringResource(R.string.gm_banned_restricted),
                icon = Icons.Outlined.Block,
            ) { dialog = GmDialog.Banned }
        }
        if (caps.welcomeMessages) {
            GmRow(
                stringResource(R.string.gm_welcome_message),
                icon = Icons.Outlined.WavingHand,
            ) { dialog = GmDialog.Welcome }
        }
        if (caps.antiSpam) {
            GmSwitchRow(
                label = stringResource(R.string.gm_anti_spam),
                checked = current.antispam,
                enabled = !busy,
                icon = Icons.Outlined.Shield,
            ) { enabled ->
                toggle { component.manageClient.setAntiSpam(state.peerId, enabled) }
            }
        }
        if (caps.availableReactions) {
            GmRow(
                stringResource(R.string.gm_available_reactions),
                icon = Icons.Outlined.AddReaction,
            ) { dialog = GmDialog.Reactions }
        }
        if (caps.emojiStatus) {
            GmRow(
                stringResource(R.string.gm_emoji_status),
                icon = Icons.Outlined.SentimentSatisfied,
            ) { dialog = GmDialog.EmojiStatus }
        }
        if (caps.channelColor) {
            GmRow(
                stringResource(R.string.gm_channel_color),
                icon = Icons.Outlined.Palette,
            ) { dialog = GmDialog.ChannelColor }
        }
        if (caps.deleteChat) {
            GmRow(
                stringResource(R.string.gm_delete_chat),
                icon = Icons.Outlined.Delete,
                destructive = true,
            ) { dialog = GmDialog.Delete }
        }
        if (busy) {
            Spacer(Modifier.height(8.dp))
            CircularProgressIndicator(modifier = Modifier.size(20.dp))
        }
        writeError?.let { message ->
            Spacer(Modifier.height(8.dp))
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }

    when (dialog) {
        null -> Unit
        GmDialog.VideoChat -> GmVideoChatDialog(context) { dialog = null }
        GmDialog.Statistics -> GmStatisticsDialog(context) { dialog = null }
        GmDialog.AdminLog -> GmAdminLogDialog(context) { dialog = null }
        GmDialog.ViewAs -> GmViewAsDialog(context, state) { dialog = null }
        GmDialog.SendAs -> GmSendAsDialog(context) { dialog = null }
        GmDialog.Similar -> GmSimilarDialog(context) { dialog = null }
        GmDialog.Boosts -> GmBoostsDialog(context) { dialog = null }
        GmDialog.Giveaway -> GmGiveawayDialog(context) { dialog = null }
        GmDialog.Stars -> GmStarsDialog(context) { dialog = null }
        GmDialog.Affiliate -> GmAffiliateDialog(context) { dialog = null }
        GmDialog.SuggestedPosts -> GmSuggestedPostsDialog(context) { dialog = null }
        GmDialog.SlowMode -> GmSlowModeDialog(context) { dialog = null }
        GmDialog.Signatures -> GmSignaturesDialog(context) { dialog = null }
        GmDialog.LinkedDiscussion -> GmLinkedDiscussionDialog(context) { dialog = null }
        GmDialog.DirectMessages -> GmDirectMessagesDialog(context) { dialog = null }
        GmDialog.History -> GmHistoryDialog(context) { dialog = null }
        GmDialog.Banned -> GmBannedDialog(context) { dialog = null }
        GmDialog.Welcome -> GmWelcomeDialog(context) { dialog = null }
        GmDialog.Delete -> GmDeleteDialog(context) { dialog = null }
        GmDialog.Reactions -> GmReactionsDialog(context) { dialog = null }
        GmDialog.EmojiStatus -> GmEmojiStatusDialog(context) { dialog = null }
        GmDialog.ChannelColor -> GmChannelColorDialog(context) { dialog = null }
        GmDialog.JoinRequest -> GmJoinRequestDialog(context) { dialog = null }
    }
}

@Composable
internal fun GmRow(
    label: String,
    icon: ImageVector? = null,
    value: String? = null,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val contentColor = if (destructive) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (destructive) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(16.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = contentColor,
            modifier = Modifier.weight(1f),
        )
        if (value != null) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(4.dp))
        }
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun GmSwitchRow(
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(16.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

/**
 * Single choice with many options: one row opening a dropdown menu,
 * never a list of switches, checkboxes or radio rows.
 */
@Composable
internal fun <T> GmDropdownRow(
    label: String?,
    selectedLabel: String,
    options: List<Pair<T, String>>,
    selected: T?,
    enabled: Boolean = true,
    optionLeading: (@Composable (T) -> Unit)? = null,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .clickable(enabled = enabled) { expanded = true }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (label != null) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = selectedLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text = selectedLabel,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
            }
            Icon(
                imageVector = Icons.Outlined.ArrowDropDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        AppDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, optionLabel) ->
                DropdownMenuItem(
                    text = { Text(optionLabel) },
                    leadingIcon = optionLeading?.let { leading ->
                        { leading(value) }
                    },
                    trailingIcon = if (value == selected) {
                        {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                            )
                        }
                    } else {
                        null
                    },
                    onClick = {
                        expanded = false
                        onSelect(value)
                    },
                )
            }
        }
    }
}

/** Peer title for display; a blank title never falls back to a raw ID. */
@Composable
internal fun gmPeerTitle(peer: PeerRef): String = peer.title.ifBlank {
    stringResource(
        when (peer.kind) {
            "channel" -> R.string.profile_unknown_channel
            "chat", "group" -> R.string.profile_unknown_group
            else -> R.string.profile_unknown_user
        },
    )
}

@Composable
internal fun GmDialogShell(
    title: String,
    busy: Boolean,
    error: String?,
    confirmLabel: String? = null,
    confirmEnabled: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit = onDismiss,
    content: @Composable () -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalFadingEdges().verticalScroll(rememberScrollState())) {
                content()
                if (busy) {
                    Spacer(Modifier.height(12.dp))
                    CircularProgressIndicator(modifier = Modifier.size(20.dp))
                }
                error?.let { message ->
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !busy && confirmEnabled) {
                Text(confirmLabel ?: stringResource(R.string.gm_close))
            }
        },
        dismissButton = if (confirmLabel != null) {
            {
                TextButton(onClick = onDismiss, enabled = !busy) {
                    Text(stringResource(R.string.profile_edit_cancel))
                }
            }
        } else {
            null
        },
    )
}

/** Peer-list manage panels (send-as, banned, linked group…) as a full sheet. */
@Composable
internal fun GmPeerSheet(
    title: String,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    query: String? = null,
    onQueryChange: ((String) -> Unit)? = null,
    header: @Composable (() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    PeerPickerSheet(
        title = title,
        onDismiss = { if (!busy) onDismiss() },
        query = query,
        onQueryChange = onQueryChange,
        searchPlaceholder = stringResource(R.string.profile_manage_search),
        searchCloseLabel = stringResource(CoreR.string.search_close),
        header = {
            header?.invoke()
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp).size(20.dp),
                )
            }
            error?.let { message ->
                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
        },
        footer = {
            TextButton(
                onClick = onDismiss,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(stringResource(R.string.gm_close))
            }
        },
        content = content,
    )
}

@Composable
internal fun GmInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun GmInfoRowLong(label: String, value: Long) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        RollingNumberText(value = value, style = MaterialTheme.typography.bodyMedium)
    }
}

internal fun gmDate(epochSeconds: Int): String =
    if (epochSeconds <= 0) {
        "-"
    } else {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
            .format(Date(epochSeconds * 1000L))
    }

/** Runs one write; on success reloads settings and closes. */
internal class GmWriter(
    private val context: GmContext,
    private val onDismiss: () -> Unit,
) {
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)

    suspend fun run(write: suspend () -> Outcome<Unit>) {
        if (busy) return
        busy = true
        error = null
        when (val result = write()) {
            is Outcome.Ok -> {
                context.reload()
                onDismiss()
            }
            is Outcome.Err -> error = result.message
        }
        busy = false
    }

    suspend fun <T> load(block: suspend () -> Outcome<T>): T? {
        busy = true
        error = null
        val value = when (val result = block()) {
            is Outcome.Ok -> result.value
            is Outcome.Err -> {
                error = result.message
                null
            }
        }
        busy = false
        return value
    }
}

// ---------------------------------------------------------------- B12 dialogs

@Composable
private fun GmSlowModeDialog(context: GmContext, onDismiss: () -> Unit) {
    val writer = remember { GmWriter(context, onDismiss) }
    val scope = rememberCoroutineScope()
    var seconds by remember { mutableStateOf(context.settings.slowmodeSeconds) }
    val options = listOf(0, 10, 30, 60, 300, 900, 3600)
    GmDialogShell(
        title = stringResource(R.string.gm_slow_mode),
        busy = writer.busy,
        error = writer.error,
        confirmLabel = stringResource(R.string.profile_edit_save),
        onDismiss = onDismiss,
        onConfirm = {
            scope.launch {
                writer.run { context.client.setSlowMode(context.peerId, seconds) }
            }
        },
    ) {
        val optionLabels = options.map { option ->
            option to if (option == 0) {
                stringResource(R.string.gm_off)
            } else {
                stringResource(R.string.gm_seconds, option)
            }
        }
        GmDropdownRow(
            label = null,
            selectedLabel = optionLabels.firstOrNull { it.first == seconds }?.second
                ?: stringResource(R.string.gm_seconds, seconds),
            options = optionLabels,
            selected = seconds,
            onSelect = { seconds = it },
        )
    }
}

@Composable
private fun GmSignaturesDialog(context: GmContext, onDismiss: () -> Unit) {
    val writer = remember { GmWriter(context, onDismiss) }
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf(context.settings.signatures) }
    var profiles by remember { mutableStateOf(context.settings.signatureProfiles) }
    GmDialogShell(
        title = stringResource(R.string.gm_sign_messages),
        busy = writer.busy,
        error = writer.error,
        confirmLabel = stringResource(R.string.profile_edit_save),
        onDismiss = onDismiss,
        onConfirm = {
            scope.launch {
                writer.run {
                    context.client.setSignatures(context.peerId, enabled, profiles)
                }
            }
        },
    ) {
        GmSwitchRow(
            stringResource(R.string.gm_sign_messages_toggle),
            enabled,
        ) { enabled = it }
        GmSwitchRow(
            stringResource(R.string.gm_sign_profiles),
            profiles,
            enabled = enabled,
        ) { profiles = it }
    }
}

@Composable
private fun GmLinkedDiscussionDialog(context: GmContext, onDismiss: () -> Unit) {
    val writer = remember { GmWriter(context, onDismiss) }
    val scope = rememberCoroutineScope()
    var groups by remember { mutableStateOf<List<id.vern.xgram.core.models.PeerRef>?>(null) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        groups = writer.load { context.client.getDiscussionGroups(context.peerId) }
    }
    val visible = groups.orEmpty().filter { group ->
        group.peerId != context.settings.linkedChatId &&
            (query.isBlank() || group.title.contains(query, ignoreCase = true) ||
                group.username?.contains(query, ignoreCase = true) == true)
    }
    GmPeerSheet(
        title = stringResource(R.string.gm_linked_discussion),
        busy = writer.busy,
        error = writer.error,
        onDismiss = onDismiss,
        query = query,
        onQueryChange = { query = it },
        header = {
            context.settings.linkedChatId?.let { linked ->
                Column(modifier = Modifier.padding(horizontal = 8.dp)) {
                    GmRow(
                        stringResource(R.string.gm_open_linked_group),
                        icon = Icons.Outlined.Forum,
                    ) {
                        context.component.onOpenPeer(linked)
                        onDismiss()
                    }
                    GmRow(
                        stringResource(R.string.gm_unlink_discussion),
                        icon = Icons.Outlined.Link,
                        destructive = true,
                    ) {
                        scope.launch {
                            writer.run { context.client.setDiscussionGroup(context.peerId, null) }
                        }
                    }
                }
            }
        },
    ) {
        if (groups != null && visible.isEmpty()) {
            item(key = "linked-empty") {
                Text(
                    text = stringResource(R.string.profile_panel_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 24.dp),
                )
            }
        } else {
            items(visible, key = { it.peerId.value }, contentType = { "group" }) { group ->
                PeerPickerRow(
                    title = group.title.ifBlank {
                        stringResource(R.string.profile_unknown_group)
                    },
                    subtitle = listOfNotNull(
                        group.username?.takeIf { it.isNotBlank() }?.let { "@$it" },
                        group.membersCount.takeIf { it > 0 }?.let {
                            stringResource(R.string.profile_members_count, it)
                        },
                    ).joinToString(" \u00b7 ").ifBlank { null },
                    enabled = !writer.busy,
                    onClick = {
                        scope.launch {
                            writer.run {
                                context.client.setDiscussionGroup(context.peerId, group.peerId)
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun GmDirectMessagesDialog(context: GmContext, onDismiss: () -> Unit) {
    val writer = remember { GmWriter(context, onDismiss) }
    val scope = rememberCoroutineScope()
    var stars by remember {
        mutableStateOf(context.settings.paidMessagesStars.toString())
    }
    var allowed by remember {
        mutableStateOf(context.settings.broadcastMessagesAllowed)
    }
    GmDialogShell(
        title = stringResource(R.string.gm_direct_messages),
        busy = writer.busy,
        error = writer.error,
        confirmLabel = stringResource(R.string.profile_edit_save),
        confirmEnabled = stars.toLongOrNull() != null,
        onDismiss = onDismiss,
        onConfirm = {
            scope.launch {
                writer.run {
                    context.client.setDirectMessagesPrice(
                        context.peerId,
                        stars.toLongOrNull() ?: 0L,
                        allowed,
                    )
                }
            }
        },
    ) {
        context.settings.linkedMonoforumId?.let { monoforum ->
            GmRow(
                stringResource(R.string.gm_open_direct_messages),
                icon = Icons.AutoMirrored.Outlined.Chat,
            ) {
                context.component.onOpenPeer(monoforum)
                onDismiss()
            }
        }
        GmSwitchRow(stringResource(R.string.gm_direct_messages_allowed), allowed) {
            allowed = it
        }
        OutlinedTextField(
            value = stars,
            onValueChange = { stars = it.filter(Char::isDigit) },
            label = { Text(stringResource(R.string.gm_direct_messages_price)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun GmHistoryDialog(context: GmContext, onDismiss: () -> Unit) {
    val writer = remember { GmWriter(context, onDismiss) }
    val scope = rememberCoroutineScope()
    var hidden by remember { mutableStateOf(context.settings.hiddenPrehistory) }
    var ttl by remember { mutableStateOf(context.settings.ttlPeriod) }
    val ttlOptions = listOf(0, 86400, 604800, 2678400)
    GmDialogShell(
        title = stringResource(R.string.gm_history),
        busy = writer.busy,
        error = writer.error,
        confirmLabel = stringResource(R.string.profile_edit_save),
        onDismiss = onDismiss,
        onConfirm = {
            scope.launch {
                writer.run {
                    if (context.caps.historyVisibility &&
                        hidden != context.settings.hiddenPrehistory
                    ) {
                        val result =
                            context.client.setPreHistoryHidden(context.peerId, hidden)
                        if (result is Outcome.Err) return@run result
                    }
                    if (ttl != context.settings.ttlPeriod) {
                        context.client.setGroupHistoryTtl(context.peerId, ttl)
                    } else {
                        Outcome.Ok(Unit)
                    }
                }
            }
        },
    ) {
        if (context.caps.historyVisibility) {
            GmSwitchRow(stringResource(R.string.gm_history_hidden), hidden) {
                hidden = it
            }
        }
        val ttlLabels = ttlOptions.map { option ->
            option to when (option) {
                0 -> stringResource(R.string.gm_off)
                86400 -> stringResource(R.string.gm_ttl_1day)
                604800 -> stringResource(R.string.gm_ttl_1week)
                else -> stringResource(R.string.gm_ttl_1month)
            }
        }
        GmDropdownRow(
            label = stringResource(R.string.gm_history_ttl),
            selectedLabel = ttlLabels.firstOrNull { it.first == ttl }?.second
                ?: stringResource(R.string.gm_off),
            options = ttlLabels,
            selected = ttl,
            onSelect = { ttl = it },
        )
    }
}

@Composable
private fun GmBannedDialog(context: GmContext, onDismiss: () -> Unit) {
    val writer = remember { GmWriter(context, onDismiss) }
    val scope = rememberCoroutineScope()
    var kicked by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var page by remember {
        mutableStateOf<id.vern.xgram.core.models.BannedParticipantsPage?>(null)
    }
    var offset by remember { mutableStateOf(0) }
    LaunchedEffect(kicked, offset) {
        val loaded = writer.load {
            context.client.getBannedParticipants(context.peerId, kicked, offset, 50)
        }
        if (loaded != null) {
            page = if (offset == 0) {
                loaded
            } else {
                page?.copy(
                    count = loaded.count,
                    participants = page!!.participants + loaded.participants,
                ) ?: loaded
            }
        }
    }
    val visible = page?.participants.orEmpty().filter { participant ->
        query.isBlank() || participant.title.contains(query, ignoreCase = true) ||
            participant.username?.contains(query, ignoreCase = true) == true
    }
    GmPeerSheet(
        title = stringResource(R.string.gm_banned_restricted),
        busy = writer.busy,
        error = writer.error,
        onDismiss = onDismiss,
        query = query,
        onQueryChange = { query = it },
        header = {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = !kicked,
                    onClick = { kicked = false; offset = 0; page = null },
                    label = { Text(stringResource(R.string.gm_restricted)) },
                )
                FilterChip(
                    selected = kicked,
                    onClick = { kicked = true; offset = 0; page = null },
                    label = { Text(stringResource(R.string.gm_removed)) },
                )
            }
        },
    ) {
        if (page != null && visible.isEmpty()) {
            item(key = "banned-empty") {
                Text(
                    text = stringResource(R.string.profile_panel_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 24.dp),
                )
            }
        } else {
            items(visible, key = { it.peerId.value }, contentType = { "banned" }) { participant ->
                PeerPickerRow(
                    title = participant.title.ifBlank { participant.peerId.value.toString() },
                    subtitle = listOfNotNull(
                        participant.username?.takeIf { it.isNotBlank() }?.let { "@$it" },
                        gmDate(participant.date).takeIf { participant.date > 0 },
                        participant.untilDate.takeIf { it > 0 }?.let {
                            stringResource(R.string.gm_until, gmDate(it))
                        },
                    ).joinToString(" \u00b7 ").ifBlank { null },
                    enabled = !writer.busy,
                    trailing = {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    writer.run {
                                        context.client.setChannelRestrictions(
                                            context.peerId,
                                            participant.peerId,
                                            id.vern.xgram.core.models.GroupBannedRights(),
                                        )
                                    }
                                }
                            },
                            enabled = !writer.busy,
                        ) {
                            Text(stringResource(R.string.profile_manage_unban))
                        }
                    },
                )
            }
        }
        val loadedCount = page?.participants?.size ?: 0
        if (page != null && loadedCount < page!!.count) {
            item(key = "banned-more") {
                TextButton(
                    onClick = { offset = loadedCount },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.profile_show_more))
                }
            }
        }
    }
}

@Composable
private fun GmWelcomeDialog(context: GmContext, onDismiss: () -> Unit) {
    val writer = remember { GmWriter(context, onDismiss) }
    val scope = rememberCoroutineScope()
    var messages by remember {
        mutableStateOf<List<id.vern.xgram.core.models.WelcomeMessage>?>(null)
    }
    var draft by remember { mutableStateOf("") }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(tick) {
        messages = writer.load { context.client.getWelcomeMessages(context.peerId) }
    }
    GmDialogShell(
        title = stringResource(R.string.gm_welcome_message),
        busy = writer.busy,
        error = writer.error,
        onDismiss = onDismiss,
    ) {
        messages?.forEach { message ->
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Text(message.message, style = MaterialTheme.typography.bodyLarge)
                Text(
                    gmDate(message.date),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = {
                    scope.launch {
                        val result = writer.load {
                            context.client.deleteWelcomeMessage(context.peerId, message.id)
                        }
                        if (result != null) tick++
                    }
                }) {
                    Text(stringResource(R.string.profile_invite_delete))
                }
            }
        }
        if (messages?.isEmpty() == true) {
            Text(stringResource(R.string.profile_panel_empty))
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            label = { Text(stringResource(R.string.gm_welcome_new)) },
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(
            onClick = {
                scope.launch {
                    val result = writer.load {
                        context.client.sendWelcomeMessage(context.peerId, draft)
                    }
                    if (result != null) {
                        draft = ""
                        tick++
                    }
                }
            },
            enabled = draft.isNotBlank() && !writer.busy,
        ) {
            Text(stringResource(R.string.profile_manage_add))
        }
        if (!messages.isNullOrEmpty()) {
            TextButton(onClick = {
                scope.launch {
                    val result = writer.load {
                        context.client.deleteAllWelcomeMessages(context.peerId)
                    }
                    if (result != null) tick++
                }
            }) {
                Text(stringResource(R.string.gm_welcome_delete_all))
            }
        }
    }
}

@Composable
private fun GmDeleteDialog(context: GmContext, onDismiss: () -> Unit) {
    val writer = remember { GmWriter(context, onDismiss) }
    val scope = rememberCoroutineScope()
    GmDialogShell(
        title = stringResource(R.string.gm_delete_chat),
        busy = writer.busy,
        error = writer.error,
        confirmLabel = stringResource(R.string.profile_invite_delete),
        onDismiss = onDismiss,
        onConfirm = {
            scope.launch {
                writer.run { context.client.deleteGroupOrChannel(context.peerId) }
            }
        },
    ) {
        Text(stringResource(R.string.gm_delete_chat_text))
    }
}

@Composable
private fun GmJoinRequestDialog(context: GmContext, onDismiss: () -> Unit) {
    val writer = remember { GmWriter(context, onDismiss) }
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf(context.settings.joinRequest) }
    var applyToInvites by remember { mutableStateOf(false) }
    GmDialogShell(
        title = stringResource(R.string.gm_join_by_request),
        busy = writer.busy,
        error = writer.error,
        confirmLabel = stringResource(R.string.profile_edit_save),
        onDismiss = onDismiss,
        onConfirm = {
            scope.launch {
                writer.run {
                    context.client.setJoinRequest(
                        context.peerId,
                        enabled,
                        applyToInvites,
                    )
                }
            }
        },
    ) {
        GmSwitchRow(stringResource(R.string.gm_join_by_request_toggle), enabled) {
            enabled = it
            if (!it) applyToInvites = false
        }
        GmSwitchRow(
            stringResource(R.string.gm_join_apply_to_invites),
            applyToInvites,
            enabled = enabled,
        ) { applyToInvites = it }
    }
}

@Composable
private fun GmReactionsDialog(context: GmContext, onDismiss: () -> Unit) {
    val writer = remember { GmWriter(context, onDismiss) }
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(context.settings.reactionsMode) }
    // Custom and paid reactions already set stay selected and are sent
    // back unchanged unless the admin removes them here.
    var selected by remember { mutableStateOf(context.settings.reactions.toSet()) }
    var allowCustom by remember {
        mutableStateOf(context.settings.reactionsAllowCustom)
    }
    var paidEnabled by remember {
        mutableStateOf<Boolean?>(null)
    }
    var limit by remember {
        mutableStateOf(
            context.settings.reactionsLimit.takeIf { it > 0 }?.toString() ?: "",
        )
    }
    val standard = listOf(
        "❤", "👍", "👎", "🔥", "🥰", "👏", "😁", "🤔", "🤯", "😱",
        "🤬", "😢", "🎉", "🤩", "🤮", "💩", "🙏", "👌", "🕊", "🤡",
        "🥱", "🥴", "😍", "🐳", "❤‍🔥", "🌚", "🌭", "💯", "🤣", "⚡",
        "🍌", "🏆", "💔", "🤨", "😐", "🍓", "🍾", "💋", "🖕", "😈",
        "😴", "😭", "🤓", "👻", "👨‍💻", "👀", "🎃", "🙈", "😇", "😨",
        "🤝", "✍", "🤗", "🫡", "🎅", "🎄", "☃", "💅", "🤪", "🗿",
        "🆒", "💘", "🙉", "🦄", "😘", "💊", "🙊", "😎", "👾", "🤷‍♂",
        "🤷", "🤷‍♀", "😡",
    )
    GmDialogShell(
        title = stringResource(R.string.gm_available_reactions),
        busy = writer.busy,
        error = writer.error,
        confirmLabel = stringResource(R.string.profile_edit_save),
        onDismiss = onDismiss,
        onConfirm = {
            scope.launch {
                writer.run {
                    context.client.setAvailableReactions(
                        context.peerId,
                        mode,
                        if (mode == "some") selected.toList() else emptyList(),
                        limit.toIntOrNull() ?: 0,
                        allowCustom,
                        paidEnabled,
                    )
                }
            }
        },
    ) {
        val modeLabels = listOf(
            "all" to stringResource(R.string.gm_reactions_all),
            "some" to stringResource(R.string.gm_reactions_some),
            "none" to stringResource(R.string.gm_reactions_none),
        )
        GmDropdownRow(
            label = null,
            selectedLabel = modeLabels.firstOrNull { it.first == mode }?.second
                ?: modeLabels.first().second,
            options = modeLabels,
            selected = mode,
            onSelect = { mode = it },
        )
        if (mode == "all") {
            GmSwitchRow(stringResource(R.string.gm_reactions_allow_custom), allowCustom) {
                allowCustom = it
            }
        }
        if (mode == "some") {
            Spacer(Modifier.height(8.dp))
            standard.chunked(8).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { emoticon ->
                        FilterChip(
                            selected = emoticon in selected,
                            onClick = {
                                selected = if (emoticon in selected) {
                                    selected - emoticon
                                } else {
                                    selected + emoticon
                                }
                            },
                            label = { Text(emoticon) },
                        )
                    }
                }
            }
            val special = selected.filter { it == "paid" || it.startsWith("custom:") }
            if (special.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.gm_reactions_special),
                    style = MaterialTheme.typography.titleSmall,
                )
                special.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (item.startsWith("custom:")) {
                            item.removePrefix("custom:").toLongOrNull()?.let { documentId ->
                                GmCustomEmoji(documentId, context.component)
                                Spacer(Modifier.width(8.dp))
                            }
                        }
                        Text(
                            if (item == "paid") {
                                stringResource(R.string.gm_reactions_paid)
                            } else {
                                stringResource(R.string.gm_reactions_custom)
                            },
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { selected = selected - item }) {
                            Text(stringResource(R.string.profile_invite_delete))
                        }
                    }
                }
            }
        }
        if (context.settings.paidReactionsAvailable) {
            val paidLabels = listOf<Pair<Boolean?, String>>(
                null to stringResource(R.string.gm_reactions_paid_keep),
                true to stringResource(R.string.gm_on),
                false to stringResource(R.string.gm_off),
            )
            GmDropdownRow(
                label = stringResource(R.string.gm_reactions_paid),
                selectedLabel = paidLabels.first { it.first == paidEnabled }.second,
                options = paidLabels,
                selected = paidEnabled,
                onSelect = { paidEnabled = it },
            )
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = limit,
            onValueChange = { limit = it.filter(Char::isDigit) },
            label = { Text(stringResource(R.string.gm_reactions_limit)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            stringResource(R.string.gm_reactions_limit_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun GmEmojiStatusDialog(context: GmContext, onDismiss: () -> Unit) {
    val writer = remember { GmWriter(context, onDismiss) }
    val scope = rememberCoroutineScope()
    var documentId by remember {
        mutableStateOf(context.settings.emojiStatusDocumentId)
    }
    GmDialogShell(
        title = stringResource(R.string.gm_emoji_status),
        busy = writer.busy,
        error = writer.error,
        confirmLabel = stringResource(R.string.profile_edit_save),
        onDismiss = onDismiss,
        onConfirm = {
            scope.launch {
                writer.run {
                    context.client.setChannelEmojiStatus(context.peerId, documentId)
                }
            }
        },
    ) {
        GmEmojiPicker(context, documentId) { documentId = it }
    }
}

@Composable
private fun GmChannelColorDialog(context: GmContext, onDismiss: () -> Unit) {
    val writer = remember { GmWriter(context, onDismiss) }
    val scope = rememberCoroutineScope()
    var forProfile by remember { mutableStateOf(false) }
    var color by remember { mutableStateOf(context.settings.color) }
    var backgroundEmojiId by remember {
        mutableStateOf(context.settings.backgroundEmojiId)
    }
    // Telegram peer colour palette indexes.
    val palette = listOf(
        Color(0xFFE17076), Color(0xFFFAA774), Color(0xFFA695E7),
        Color(0xFF7BC862), Color(0xFF6EC9CB), Color(0xFF65AADD),
        Color(0xFFEE7AAE),
    )
    GmDialogShell(
        title = stringResource(R.string.gm_channel_color),
        busy = writer.busy,
        error = writer.error,
        confirmLabel = stringResource(R.string.profile_edit_save),
        onDismiss = onDismiss,
        onConfirm = {
            scope.launch {
                writer.run {
                    context.client.setChannelColor(
                        context.peerId,
                        forProfile,
                        color,
                        backgroundEmojiId,
                    )
                }
            }
        },
    ) {
        GmDropdownRow(
            label = stringResource(R.string.gm_color_apply_to),
            selectedLabel = stringResource(
                if (forProfile) {
                    R.string.gm_color_for_profile
                } else {
                    R.string.gm_channel_color
                },
            ),
            options = listOf(
                false to stringResource(R.string.gm_channel_color),
                true to stringResource(R.string.gm_color_for_profile),
            ),
            selected = forProfile,
            onSelect = { profile ->
                forProfile = profile
                // Channel and profile colours have separate background emoji;
                // switching target reloads that target's own values.
                color = if (profile) {
                    context.settings.profileColor
                } else {
                    context.settings.color
                }
                backgroundEmojiId = if (profile) {
                    context.settings.profileBackgroundEmojiId
                } else {
                    context.settings.backgroundEmojiId
                }
            },
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            palette.forEachIndexed { index, swatch ->
                Box(
                    modifier = Modifier.size(36.dp)
                        .background(swatch, CircleShape)
                        .border(
                            width = if (color == index) 3.dp else 0.dp,
                            color = MaterialTheme.colorScheme.primary,
                            shape = CircleShape,
                        )
                        .clickable { color = index },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = { color = -1 }) {
            Text(stringResource(R.string.gm_color_none))
        }
        Text(
            stringResource(R.string.gm_background_emoji),
            style = MaterialTheme.typography.titleSmall,
        )
        GmEmojiPicker(context, backgroundEmojiId) { backgroundEmojiId = it }
    }
}

// ---------------------------------------------------------------- pickers

/** Date + time picker returning epoch seconds; 0 means not scheduled. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun GmScheduleField(
    label: String,
    epochSeconds: Int,
    onChange: (Int) -> Unit,
) {
    var showPicker by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label + if (epochSeconds > 0) ": " + gmDate(epochSeconds) else "",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { showPicker = true }) {
            Text(stringResource(R.string.gm_schedule_pick))
        }
        if (epochSeconds > 0) {
            TextButton(onClick = { onChange(0) }) {
                Text(stringResource(R.string.gm_schedule_clear))
            }
        }
    }
    if (showPicker) {
        val zone = remember { java.time.ZoneId.systemDefault() }
        val initial = remember(epochSeconds) {
            if (epochSeconds > 0) {
                java.time.Instant.ofEpochSecond(epochSeconds.toLong()).atZone(zone)
            } else {
                java.time.Instant.now().atZone(zone).plusHours(1)
            }
        }
        val dateState = androidx.compose.material3.rememberDatePickerState(
            initialSelectedDateMillis = initial.toLocalDate()
                .atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        val timeState = androidx.compose.material3.rememberTimePickerState(
            initialHour = initial.hour,
            initialMinute = initial.minute,
            is24Hour = true,
        )
        AppAlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text(label) },
            text = {
                Column(modifier = Modifier.verticalFadingEdges().verticalScroll(rememberScrollState())) {
                    androidx.compose.material3.DatePicker(state = dateState)
                    androidx.compose.material3.TimeInput(state = timeState)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val millis = dateState.selectedDateMillis
                    if (millis != null) {
                        val date = java.time.Instant.ofEpochMilli(millis)
                            .atZone(java.time.ZoneOffset.UTC).toLocalDate()
                        val picked = date.atTime(timeState.hour, timeState.minute)
                            .atZone(zone).toEpochSecond()
                        onChange(picked.toInt())
                    }
                    showPicker = false
                }) {
                    Text(stringResource(android.R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) {
                    Text(stringResource(R.string.profile_edit_cancel))
                }
            },
        )
    }
}

/** One custom emoji glyph, downloaded through the media repository. */
@Composable
internal fun GmCustomEmoji(documentId: Long, component: ProfileComponent) {
    val mediaRepository = component.mediaRepository
    var file by remember(documentId) { mutableStateOf<java.io.File?>(null) }
    LaunchedEffect(documentId) {
        val repo = mediaRepository ?: return@LaunchedEffect
        file = repo.cachedFile("emoji:$documentId")
            ?: when (val result = repo.ensureCustomEmoji(documentId)) {
                is Outcome.Ok -> result.value
                is Outcome.Err -> null
            }
    }
    id.vern.xgram.core.ui.components.EmojiStatusMark(file = file, size = 28.dp)
}

/**
 * Custom emoji picker over the account's emoji sticker packs:
 * pack list first, then the pack's emoji. No manual document IDs.
 */
@Composable
internal fun GmEmojiPicker(
    context: GmContext,
    selectedDocumentId: Long,
    onPick: (Long) -> Unit,
) {
    val writer = remember { GmWriter(context) {} }
    val scope = rememberCoroutineScope()
    var packs by remember {
        mutableStateOf<List<id.vern.xgram.core.models.StickerPack>?>(null)
    }
    var documents by remember { mutableStateOf<List<Long>?>(null) }
    LaunchedEffect(Unit) {
        packs = writer.load { context.client.getEmojiStickers(0L) }?.sets
    }
    if (selectedDocumentId != 0L) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GmCustomEmoji(selectedDocumentId, context.component)
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = { onPick(0L) }) {
                Text(stringResource(R.string.gm_emoji_clear))
            }
        }
    }
    writer.error?.let { message ->
        Text(
            message,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    val docs = documents
    if (docs == null) {
        val packList = packs.orEmpty()
        if (packList.isNotEmpty()) {
            GmDropdownRow(
                label = stringResource(R.string.gm_emoji_pack),
                selectedLabel = stringResource(R.string.gm_linked_pick),
                options = packList.map { pack ->
                    pack to pack.title.ifBlank { pack.shortName }
                },
                selected = null,
                optionLeading = { pack ->
                    pack.previewDocumentIds.firstOrNull()?.let { documentId ->
                        GmCustomEmoji(documentId, context.component)
                    }
                },
                onSelect = { pack ->
                    scope.launch {
                        documents = writer.load {
                            context.client.getStickerSet(pack.id, pack.accessHash)
                        }?.previewDocumentIds
                    }
                },
            )
        }
        if (packs?.isEmpty() == true) {
            Text(stringResource(R.string.profile_panel_empty))
        }
    } else {
        TextButton(onClick = { documents = null }) {
            Text(stringResource(R.string.profile_back))
        }
        docs.chunked(6).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { documentId ->
                    Box(
                        modifier = Modifier.size(40.dp)
                            .border(
                                width = if (documentId == selectedDocumentId) {
                                    2.dp
                                } else {
                                    0.dp
                                },
                                color = MaterialTheme.colorScheme.primary,
                                shape = CircleShape,
                            )
                            .clickable { onPick(documentId) },
                        contentAlignment = Alignment.Center,
                    ) {
                        GmCustomEmoji(documentId, context.component)
                    }
                }
            }
        }
        if (docs.isEmpty()) {
            Text(stringResource(R.string.profile_panel_empty))
        }
    }
}
