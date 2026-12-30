package id.vern.zetagram.feature.dialog.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.peerAvatarCacheKey
import id.vern.zetagram.core.ui.components.AppModalSheet
import id.vern.zetagram.core.ui.components.PeerPickerRow
import id.vern.zetagram.core.ui.components.listItemMotion
import id.vern.zetagram.core.ui.components.peerStatusLabel
import id.vern.zetagram.core.ui.components.rememberPeerStatusNow
import id.vern.zetagram.core.ui.components.verticalFadingEdges
import id.vern.zetagram.core.ui.loading.MonogramBusyField
import id.vern.zetagram.core.ui.loading.MonogramLoadingHeroSize
import id.vern.zetagram.core.ui.loading.MonogramLoadingOverlay
import id.vern.zetagram.core.ui.rememberEnsuredFile
import id.vern.zetagram.core.ui.rememberStrippedPreview
import id.vern.zetagram.feature.dialog.R
import id.vern.zetagram.network.http.MediaRepository

@Composable
fun ForwardPickerSheet(
    targets: List<Chat>,
    query: String,
    forwarding: Boolean,
    mediaRepository: MediaRepository?,
    onQuery: (String) -> Unit,
    onSelect: (PeerId, Boolean, Boolean) -> Unit,
    onDismiss: () -> Unit,
    hasMediaCaption: Boolean = false,
) {
    var dropAuthor by remember { mutableStateOf(false) }
    var dropMediaCaptions by remember { mutableStateOf(false) }
    val shown = remember(targets, query) {
        val q = query.trim()
        if (q.isEmpty()) {
            targets
        } else {
            targets.filter {
                it.title.contains(q, ignoreCase = true) || it.lastMessagePreview.orEmpty()
                    .contains(q, ignoreCase = true)
            }
        }
    }
    AppModalSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxHeight(0.92f),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        MonogramLoadingOverlay(
            visible = forwarding,
            modifier = Modifier.fillMaxWidth().weight(1f),
            size = MonogramLoadingHeroSize,
            status = stringResource(R.string.dialog_forwarding),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .padding(bottom = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.dialog_forward_to),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
                MonogramBusyField(
                    value = query,
                    onValueChange = onQuery,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    busy = forwarding,
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    label = stringResource(R.string.dialog_forward_search),
                )
                ForwardOptionRow(
                    label = stringResource(R.string.dialog_forward_hide_sender),
                    checked = dropAuthor,
                    enabled = !forwarding,
                    onCheckedChange = { dropAuthor = it },
                )
                if (hasMediaCaption) {
                    ForwardOptionRow(
                        label = stringResource(R.string.dialog_forward_hide_caption),
                        checked = dropMediaCaptions,
                        enabled = !forwarding,
                        onCheckedChange = { dropMediaCaptions = it },
                    )
                }
                if (shown.isEmpty()) {
                    Text(
                        text = stringResource(R.string.dialog_forward_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp),
                    )
                } else {
                    val listState = rememberLazyListState()
                    LazyColumn(
                        modifier = Modifier.weight(1f).verticalFadingEdges(listState),
                        state = listState,
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        itemsIndexed(
                            shown,
                            key = { _, chat -> chat.id.value },
                            contentType = { _, _ -> "forward-chat" },
                        ) { index, chat ->
                            ForwardChatRow(
                                modifier = listItemMotion(index = index),
                                chat = chat,
                                mediaRepository = mediaRepository,
                                enabled = !forwarding,
                                onClick = { onSelect(chat.id, dropAuthor, dropMediaCaptions) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ForwardChatRow(
    modifier: Modifier = Modifier,
    chat: Chat,
    mediaRepository: MediaRepository?,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val cacheGeneration = mediaRepository?.cacheGeneration?.collectAsState()?.value ?: 0L
    val key = peerAvatarCacheKey(chat.id, chat.photoCacheKey)
    val avatarFile = rememberEnsuredFile(
        generation = cacheGeneration,
        identity = Triple(mediaRepository, chat.id.value, key),
        resolve = {
            mediaRepository?.cachedFile(key)
        },
        ensure = {
            val repo = mediaRepository ?: return@rememberEnsuredFile null
            when (val result = repo.ensureLocalAvatar(chat.id, key)) {
                is Outcome.Ok -> result.value
                is Outcome.Err -> null
            }
        },
    )
    val presenceNow = rememberPeerStatusNow(chat.peerStatus, chat.peerStatusAt)
    PeerPickerRow(
        modifier = modifier,
        title = chat.title,
        subtitle = peerStatusLabel(chat.peerStatus, chat.peerStatusAt, presenceNow)
            ?: chat.lastMessagePreview?.takeIf { it.isNotBlank() },
        enabled = enabled,
        avatarFile = avatarFile,
        avatarPreviewBytes = rememberStrippedPreview(Triple(mediaRepository, chat.id, key)) {
            mediaRepository?.peerInlineThumbJpeg(chat.id, key)
        },
        onClick = onClick,
    )
}

@Composable
private fun ForwardOptionRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}
