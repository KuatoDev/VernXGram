package id.vern.zetagram.feature.dialog.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.PeerRef
import id.vern.zetagram.core.ui.components.AppModalSheet
import id.vern.zetagram.core.ui.components.PeerAvatar
import id.vern.zetagram.core.ui.components.verticalFadingEdges
import id.vern.zetagram.core.ui.loading.MonogramBusyField
import id.vern.zetagram.core.ui.loading.MonogramLoadingHeroSize
import id.vern.zetagram.core.ui.loading.MonogramLoadingOverlay
import id.vern.zetagram.feature.dialog.BotRequestPeerState
import id.vern.zetagram.feature.dialog.BotShareState
import id.vern.zetagram.feature.dialog.R

@Composable
internal fun SendAsPickerSheet(
    peers: List<PeerRef>,
    loading: Boolean,
    premium: Boolean? = null,
    onSelect: (PeerRef) -> Unit,
    onDismiss: () -> Unit,
) {
    AppModalSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        MonogramLoadingOverlay(
            visible = loading,
            modifier = Modifier.fillMaxWidth(),
            size = MonogramLoadingHeroSize,
            status = stringResource(R.string.dialog_send_as_title),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.dialog_send_as_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
                val visiblePeers = peers.filter { sendAsPeerVisible(premium, it.premiumRequired) }
                if (!loading && visiblePeers.isEmpty()) {
                    Text(
                        text = stringResource(R.string.dialog_send_as_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp),
                    )
                } else {
                    val listState = rememberLazyListState()
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 420.dp).verticalFadingEdges(listState),
                        state = listState,
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        items(
                            visiblePeers,
                            key = { it.peerId.value },
                            contentType = { "send-as-peer" },
                        ) { peer ->
                            BotPeerRow(
                                title = peer.title,
                                subtitle = when {
                                    peer.premiumRequired ->
                                        stringResource(R.string.dialog_send_as_premium)
                                    peer.kind == "channel" ->
                                        stringResource(R.string.dialog_send_as_channel)
                                    peer.kind == "group" ->
                                        stringResource(R.string.dialog_send_as_group)
                                    else -> peer.username?.let { "@$it" }
                                        ?: stringResource(R.string.dialog_send_as_member)
                                },
                                checked = null,
                                enabled = true,
                                onClick = { onSelect(peer) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BotRequestPeerSheet(
    state: BotRequestPeerState,
    onConfirm: (List<PeerId>) -> Unit,
    onOpenBotFather: () -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember(state.messageId, state.spec.buttonId) { mutableStateOf("") }
    var selected by remember(state.messageId, state.spec.buttonId) {
        mutableStateOf<List<PeerId>>(emptyList())
    }
    val shown = remember(state.targets, query) {
        val q = query.trim()
        if (q.isEmpty()) state.targets
        else state.targets.filter { it.title.contains(q, ignoreCase = true) }
    }
    AppModalSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        MonogramLoadingOverlay(
            visible = state.loading || state.sending,
            modifier = Modifier.fillMaxWidth(),
            size = MonogramLoadingHeroSize,
            status = stringResource(R.string.dialog_request_peer_title),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.dialog_request_peer_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
                if (state.spec.kind == "create_bot") {
                    Text(
                        text = stringResource(
                            R.string.dialog_request_peer_create_bot_text,
                            state.spec.suggestedUsername
                                ?.takeIf { it.isNotBlank() }
                                ?.let { " (@$it)" }
                                .orEmpty(),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                    Button(
                        onClick = onOpenBotFather,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                    ) {
                        Text(stringResource(R.string.dialog_request_peer_open_botfather))
                    }
                } else {
                    MonogramBusyField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        busy = state.sending,
                        singleLine = true,
                        shape = MaterialTheme.shapes.large,
                        label = stringResource(R.string.dialog_request_peer_search),
                    )
                    if (!state.loading && shown.isEmpty()) {
                        Text(
                            text = stringResource(R.string.dialog_request_peer_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(24.dp),
                        )
                    } else {
                        val listState2 = rememberLazyListState()
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 380.dp).verticalFadingEdges(listState2),
                            state = listState2,
                            contentPadding = PaddingValues(vertical = 4.dp),
                        ) {
                            items(
                                shown,
                                key = { it.id.value },
                                contentType = { "request-peer-chat" },
                            ) { chat ->
                                val isSelected = chat.id in selected
                                BotPeerRow(
                                    title = chat.title,
                                    subtitle = chatKindLabel(chat),
                                    checked = if (state.spec.multiSelect) isSelected else null,
                                    enabled = !state.sending,
                                    onClick = {
                                        if (state.spec.multiSelect) {
                                            selected = when {
                                                isSelected -> selected - chat.id
                                                selected.size < state.spec.maxQuantity ->
                                                    selected + chat.id
                                                else -> selected
                                            }
                                        } else {
                                            onConfirm(listOf(chat.id))
                                        }
                                    },
                                )
                            }
                        }
                    }
                    if (state.spec.multiSelect) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.dialog_request_peer_selected,
                                    selected.size,
                                    state.spec.maxQuantity,
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                onClick = { onConfirm(selected) },
                                enabled = selected.isNotEmpty() && !state.sending,
                            ) {
                                Text(stringResource(R.string.dialog_request_peer_send))
                            }
                        }
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.padding(horizontal = 12.dp),
                ) {
                    Text(stringResource(R.string.dialog_cancel))
                }
            }
        }
    }
}

@Composable
internal fun BotShareSheet(
    state: BotShareState,
    onSelect: (PeerId) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember(state.preparedId) { mutableStateOf("") }
    val shown = remember(state.targets, query) {
        val q = query.trim()
        if (q.isEmpty()) state.targets
        else state.targets.filter { it.title.contains(q, ignoreCase = true) }
    }
    AppModalSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        MonogramLoadingOverlay(
            visible = state.loading || state.sending,
            modifier = Modifier.fillMaxWidth(),
            size = MonogramLoadingHeroSize,
            status = stringResource(R.string.dialog_bot_share_title),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.dialog_bot_share_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
                MonogramBusyField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    busy = state.sending,
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    label = stringResource(R.string.dialog_forward_search),
                )
                if (!state.loading && shown.isEmpty()) {
                    Text(
                        text = stringResource(R.string.dialog_forward_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp),
                    )
                } else {
                    val listState3 = rememberLazyListState()
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 420.dp).verticalFadingEdges(listState3),
                        state = listState3,
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        items(
                            shown,
                            key = { it.id.value },
                            contentType = { "bot-share-chat" },
                        ) { chat ->
                            BotPeerRow(
                                title = chat.title,
                                subtitle = chatKindLabel(chat),
                                checked = null,
                                enabled = !state.sending,
                                onClick = { onSelect(chat.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun chatKindLabel(chat: Chat): String? = when {
    chat.isBot -> stringResource(R.string.dialog_request_peer_kind_bot)
    chat.isChannel && !chat.isGroup -> stringResource(R.string.dialog_send_as_channel)
    chat.isGroup -> stringResource(R.string.dialog_send_as_group)
    else -> null
}

@Composable
private fun BotPeerRow(
    title: String,
    subtitle: String?,
    checked: Boolean?,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PeerAvatar(title = title, size = 44.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            subtitle?.takeIf { it.isNotBlank() }?.let { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (checked != null) {
            Checkbox(checked = checked, onCheckedChange = { onClick() }, enabled = enabled)
        }
    }
}

/** Premium send-as peers hide only for a known free account; unknown never hides. */
internal fun sendAsPeerVisible(premium: Boolean?, premiumRequired: Boolean): Boolean =
    premium != false || !premiumRequired
