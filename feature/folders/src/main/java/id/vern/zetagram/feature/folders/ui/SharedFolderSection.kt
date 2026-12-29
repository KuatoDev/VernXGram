package id.vern.zetagram.feature.folders.ui

import android.content.ClipData
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.ui.components.verticalFadingEdges
import kotlinx.coroutines.launch
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.common.telegram.TelegramError
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.Folder
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.SharedFolderChat
import id.vern.zetagram.core.models.SharedFolderInvite
import id.vern.zetagram.core.models.SharedFolderPreview
import id.vern.zetagram.core.ui.components.AppAlertDialog
import id.vern.zetagram.core.ui.components.PeerPickerRow
import id.vern.zetagram.core.ui.components.PeerPickerSheet
import id.vern.zetagram.core.ui.components.SearchField
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import id.vern.zetagram.core.ui.components.AppearanceSecondaryButton
import id.vern.zetagram.core.ui.components.ItemPosition
import id.vern.zetagram.core.ui.components.SectionHeader
import id.vern.zetagram.core.ui.components.SettingsTile
import id.vern.zetagram.core.ui.components.toUiMessage
import id.vern.zetagram.feature.folders.FoldersComponent
import id.vern.zetagram.feature.folders.R
import id.vern.zetagram.feature.folders.SharedFolderActions

/**
 * Shared-folder (chatlist) controls inside the folder editor: invite links for
 * the owner, folder updates and leaving for a joined member. Which controls
 * show follows `dialogFilterChatlist.has_my_invites` from the server.
 */
@Composable
fun SharedFolderSection(
    folder: Folder,
    chats: List<Chat>,
    state: FoldersComponent.SharedFolderState?,
    actions: SharedFolderActions,
) {
    if (folder.id <= 1 || state == null || state.folderId != folder.id) return
    val scope = rememberCoroutineScope()
    var createOpen by remember(folder.id) { mutableStateOf(false) }
    var editingInvite by remember(folder.id) { mutableStateOf<SharedFolderInvite?>(null) }
    var leaveOpen by remember(folder.id) { mutableStateOf(false) }
    var actionError by remember(folder.id) { mutableStateOf<TelegramError?>(null) }
    var busy by remember(folder.id) { mutableStateOf(false) }

    val eligible = remember(folder.chatIds, chats) {
        val byId = chats.associateBy { it.id }
        folder.chatIds.mapNotNull { byId[it] }
            .filter { it.isGroup || it.isChannel || it.isBot }
            .map { chat ->
                SharedFolderChat(
                    chatId = chat.id,
                    title = chat.title,
                    kind = when {
                        chat.isBot -> "bot"
                        chat.isChannel && !chat.isGroup -> "channel"
                        else -> "group"
                    },
                )
            }
    }

    val rights = state.rights
    SectionHeader(stringResource(R.string.folders_shared_title))
    when {
        state.loading -> {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Text(
                    text = stringResource(R.string.folders_shared_loading),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        rights == null -> {
            SharedFolderError(
                message = state.error,
                onRetry = { actions.onLoadShared(folder.id) },
            )
        }

        !rights.shared -> {
            Text(
                text = stringResource(R.string.folders_shared_about),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            if (eligible.isEmpty()) {
                Text(
                    text = stringResource(R.string.folders_shared_no_eligible),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            } else {
                SettingsTile(
                    icon = Icons.Outlined.Share,
                    title = stringResource(R.string.folders_shared_share),
                    iconColor = MaterialTheme.colorScheme.primary,
                    position = ItemPosition.STANDALONE,
                    onClick = { createOpen = true },
                )
            }
        }

        rights.hasMyInvites -> {
            SectionHeader(stringResource(R.string.folders_shared_links))
            if (state.invites.isEmpty()) {
                Text(
                    text = stringResource(R.string.folders_shared_no_links),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            } else {
                state.invites.forEachIndexed { index, invite ->
                    SettingsTile(
                        icon = Icons.Outlined.Link,
                        title = invite.title.ifBlank { stringResource(R.string.folders_shared_invite_link) },
                        subtitle = stringResource(
                            R.string.folders_chat_count,
                            invite.chatIds.size,
                        ),
                        iconColor = MaterialTheme.colorScheme.primary,
                        position = itemPosition(index, state.invites.size),
                        onClick = { editingInvite = invite },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (eligible.isEmpty()) {
                Text(
                    text = stringResource(R.string.folders_shared_no_eligible),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            } else {
                SettingsTile(
                    icon = Icons.Outlined.Link,
                    title = stringResource(R.string.folders_shared_create_link),
                    iconColor = MaterialTheme.colorScheme.primary,
                    position = ItemPosition.STANDALONE,
                    onClick = { createOpen = true },
                )
            }
        }

        else -> {
            // Joined shared folder: new chats from the owner, and leaving.
            SectionHeader(stringResource(R.string.folders_shared_updates))
            val updates = state.updates
            when {
                updates == null -> {
                    SharedFolderError(
                        message = state.error,
                        onRetry = { actions.onLoadShared(folder.id) },
                    )
                }

                updates.isEmpty() -> {
                    Text(
                        text = stringResource(R.string.folders_shared_no_updates),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }

                else -> {
                    Text(
                        text = stringResource(R.string.folders_shared_updates_about),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                    var selected by remember(folder.id, updates) {
                        mutableStateOf(updates.map { it.chatId }.toSet())
                    }
                    var query by remember(folder.id) { mutableStateOf("") }
                    SearchField(
                        query = query,
                        onQueryChanged = { query = it },
                        placeholder = stringResource(R.string.folders_search_chats),
                        closeLabel = stringResource(R.string.folders_clear_search),
                    )
                    val listState = rememberLazyListState()
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 384.dp).verticalFadingEdges(listState),
                        state = listState,
                    ) {
                    items(
                        updates.filter { chat ->
                            query.isBlank() ||
                                chat.title.contains(query, ignoreCase = true)
                        },
                        key = { it.chatId.value },
                        contentType = { "shared-update" },
                    ) { chat ->
                        PeerPickerRow(
                            title = chat.title.ifBlank { stringResource(sharedFolderKindLabel(chat.kind)) },
                            subtitle = if (chat.alreadyJoined) {
                                stringResource(R.string.folders_shared_joined)
                            } else {
                                stringResource(sharedFolderKindLabel(chat.kind))
                            },
                            selected = chat.alreadyJoined || chat.chatId in selected,
                            enabled = !chat.alreadyJoined,
                            onClick = {
                                if (!chat.alreadyJoined) {
                                    selected = if (chat.chatId in selected) {
                                        selected - chat.chatId
                                    } else {
                                        selected + chat.chatId
                                    }
                                }
                            },
                        )
                    }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppearanceSecondaryButton(
                            onClick = {
                                busy = true
                                actionError = null
                                scope.launch {
                                    val result = actions.onJoinSharedUpdates(
                                        folder.id,
                                        updates.map { it.chatId }.filter { it in selected },
                                    )
                                    busy = false
                                    if (result is Outcome.Err) {
                                        actionError = result.telegramError
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                            enabled = !busy && selected.isNotEmpty(),
                        ) {
                            Text(stringResource(R.string.folders_shared_join_selected))
                        }
                        AppearanceSecondaryButton(
                            onClick = {
                                busy = true
                                actionError = null
                                scope.launch {
                                    val result = actions.onHideSharedUpdates(folder.id)
                                    busy = false
                                    if (result is Outcome.Err) {
                                        actionError = result.telegramError
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                            enabled = !busy,
                        ) {
                            Text(stringResource(R.string.folders_shared_hide_updates))
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            SettingsTile(
                icon = Icons.AutoMirrored.Outlined.ExitToApp,
                title = stringResource(R.string.folders_shared_leave),
                iconColor = MaterialTheme.colorScheme.error,
                titleColor = MaterialTheme.colorScheme.error,
                position = ItemPosition.STANDALONE,
                onClick = { leaveOpen = true },
            )
        }
    }
    if (rights?.hasMyInvites == true && state.error != null) {
        SharedFolderError(
            message = state.error,
            onRetry = { actions.onLoadShared(folder.id) },
        )
    }
    actionError?.let { failure ->
        Text(
            text = failure.toUiMessage(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
    }

    if (createOpen) {
        SharedFolderInviteDialog(
            title = stringResource(R.string.folders_shared_create_link),
            initialName = folder.title,
            options = eligible,
            initialSelected = eligible.map { it.chatId }.toSet(),
            confirmLabel = stringResource(R.string.folders_shared_create),
            onDismiss = { createOpen = false },
            onConfirm = { name, chatIds ->
                actions.onCreateSharedInvite(folder.id, name, chatIds)
            },
        )
    }
    editingInvite?.let { invite ->
        val options = remember(invite, eligible, state.inviteChats) {
            val known = eligible.map { it.chatId }.toSet()
            eligible + state.inviteChats.filter { it.chatId !in known }
        }
        SharedFolderInviteDialog(
            title = stringResource(R.string.folders_shared_edit_link),
            initialName = invite.title,
            options = options,
            initialSelected = invite.chatIds.toSet(),
            confirmLabel = stringResource(R.string.folders_save),
            invite = invite,
            onDismiss = { editingInvite = null },
            onConfirm = { name, chatIds ->
                actions.onEditSharedInvite(folder.id, invite.slug, name, chatIds)
            },
            onDelete = {
                actions.onDeleteSharedInvite(folder.id, invite.slug)
            },
        )
    }
    if (leaveOpen) {
        SharedFolderLeaveDialog(
            folder = folder,
            chats = chats,
            actions = actions,
            onDismiss = { leaveOpen = false },
        )
    }
}

@Composable
private fun SharedFolderError(
    message: TelegramError?,
    onRetry: () -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        if (message != null) {
            Text(
                text = message.toUiMessage(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        AppearanceSecondaryButton(onClick = onRetry) {
            Text(stringResource(R.string.folders_refresh))
        }
    }
}

@Composable
private fun SharedFolderInviteDialog(
    title: String,
    initialName: String,
    options: List<SharedFolderChat>,
    initialSelected: Set<PeerId>,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: suspend (String, List<PeerId>) -> Outcome<*>,
    invite: SharedFolderInvite? = null,
    onDelete: (suspend () -> Outcome<Unit>)? = null,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    var name by remember { mutableStateOf(initialName) }
    var selected by remember { mutableStateOf(initialSelected) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<TelegramError?>(null) }
    var copied by remember { mutableStateOf(false) }
    var deleteConfirm by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val copiedLabel = stringResource(R.string.folders_shared_copied)
    val shareLabel = stringResource(R.string.folders_shared_share_link)

    PeerPickerSheet(
        title = title,
        onDismiss = { if (!busy) onDismiss() },
        query = query,
        onQueryChange = { query = it },
        searchPlaceholder = stringResource(R.string.folders_search_chats),
        searchCloseLabel = stringResource(R.string.folders_clear_search),
        header = {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                if (invite != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = invite.url,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                scope.launch {
                                    clipboard.setClipEntry(
                                        ClipEntry(ClipData.newPlainText("", invite.url)),
                                    )
                                }
                                copied = true
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = stringResource(R.string.folders_shared_copy),
                            )
                        }
                        IconButton(
                            onClick = {
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, invite.url)
                                }
                                context.startActivity(Intent.createChooser(send, shareLabel))
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = shareLabel,
                            )
                        }
                    }
                    if (copied) {
                        Text(
                            text = copiedLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.folders_shared_link_title)) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.extraLarge,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.folders_shared_choose_chats),
                    style = MaterialTheme.typography.titleSmall,
                )
                error?.let { failure ->
                    Text(
                        text = failure.toUiMessage(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        footer = {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                if (onDelete != null) {
                    AppearanceSecondaryButton(
                        onClick = { deleteConfirm = true },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !busy,
                        contentColor = MaterialTheme.colorScheme.error,
                    ) {
                        Text(stringResource(R.string.folders_shared_delete_link))
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextButton(onClick = onDismiss, enabled = !busy, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.folders_shared_cancel))
                    }
                    Button(
                        onClick = {
                            busy = true
                            error = null
                            scope.launch {
                                val result = onConfirm(
                                    name.trim(),
                                    options.map { it.chatId }.filter { it in selected },
                                )
                                busy = false
                                when (result) {
                                    is Outcome.Ok -> onDismiss()
                                    is Outcome.Err -> error = result.telegramError
                                }
                            }
                        },
                        enabled = !busy && selected.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(confirmLabel)
                    }
                }
            }
        },
    ) {
        sharedFolderChatItems(
            chats = options,
            selected = selected,
            query = query,
            onToggle = { chatId ->
                selected = if (chatId in selected) {
                    selected - chatId
                } else {
                    selected + chatId
                }
            },
        )
    }
    if (deleteConfirm && onDelete != null) {
        AppAlertDialog(
            onDismissRequest = { if (!busy) deleteConfirm = false },
            title = { Text(stringResource(R.string.folders_shared_delete_link)) },
            text = { Text(stringResource(R.string.folders_shared_delete_link_text)) },
            confirmButton = {
                AppearanceSecondaryButton(
                    onClick = {
                        busy = true
                        error = null
                        scope.launch {
                            val result = onDelete()
                            busy = false
                            when (result) {
                                is Outcome.Ok -> {
                                    deleteConfirm = false
                                    onDismiss()
                                }

                                is Outcome.Err -> {
                                    deleteConfirm = false
                                    error = result.telegramError
                                }
                            }
                        }
                    },
                    enabled = !busy,
                    contentColor = MaterialTheme.colorScheme.error,
                ) {
                    Text(stringResource(R.string.folders_shared_delete_link))
                }
            },
            dismissButton = {
                AppearanceSecondaryButton(
                    onClick = { deleteConfirm = false },
                    enabled = !busy,
                ) {
                    Text(stringResource(R.string.folders_shared_cancel))
                }
            },
        )
    }
}

@Composable
private fun SharedFolderLeaveDialog(
    folder: Folder,
    chats: List<Chat>,
    actions: SharedFolderActions,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var suggestions by remember(folder.id) { mutableStateOf<List<SharedFolderChat>?>(null) }
    var selected by remember(folder.id) { mutableStateOf<Set<PeerId>>(emptySet()) }
    var busy by remember(folder.id) { mutableStateOf(false) }
    var error by remember(folder.id) { mutableStateOf<TelegramError?>(null) }
    var loadFailed by remember(folder.id) { mutableStateOf(false) }
    var reloadKey by remember(folder.id) { mutableStateOf(0) }
    var query by remember(folder.id) { mutableStateOf("") }

    androidx.compose.runtime.LaunchedEffect(folder.id, reloadKey) {
        busy = true
        error = null
        loadFailed = false
        suggestions = null
        when (val result = actions.onLoadLeaveSuggestions(folder.id)) {
            is Outcome.Ok -> {
                val titles = chats.associate { it.id to it.title }
                suggestions = result.value.map { suggestion ->
                    if (suggestion.title.isBlank()) {
                        suggestion.copy(title = titles[suggestion.chatId].orEmpty())
                    } else {
                        suggestion
                    }
                }
                selected = result.value.map { it.chatId }.toSet()
            }

            is Outcome.Err -> {
                error = result.telegramError
                loadFailed = true
                suggestions = emptyList()
            }
        }
        busy = false
    }

    PeerPickerSheet(
        title = stringResource(R.string.folders_shared_leave),
        onDismiss = { if (!busy) onDismiss() },
        query = query,
        onQueryChange = { query = it },
        searchPlaceholder = stringResource(R.string.folders_search_chats),
        searchCloseLabel = stringResource(R.string.folders_clear_search),
        header = {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(stringResource(R.string.folders_shared_leave_text))
                if (suggestions == null) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                }
                error?.let { failure ->
                    Text(
                        text = failure.toUiMessage(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                if (loadFailed) {
                    AppearanceSecondaryButton(
                        onClick = { reloadKey++ },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        enabled = !busy,
                    ) {
                        Text(stringResource(R.string.folders_refresh))
                    }
                }
            }
        },
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextButton(onClick = onDismiss, enabled = !busy, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.folders_shared_cancel))
                }
                Button(
                    onClick = {
                        busy = true
                        error = null
                        scope.launch {
                            val result = actions.onLeaveSharedFolder(
                                folder.id,
                                suggestions.orEmpty().map { it.chatId }.filter { it in selected },
                            )
                            busy = false
                            when (result) {
                                is Outcome.Ok -> onDismiss()
                                is Outcome.Err -> error = result.telegramError
                            }
                        }
                    },
                    enabled = !busy && suggestions != null && !loadFailed,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.folders_shared_leave_confirm))
                }
            }
        },
    ) {
        sharedFolderChatItems(
            chats = suggestions.orEmpty(),
            selected = selected,
            query = query,
            onToggle = { chatId ->
                selected = if (chatId in selected) {
                    selected - chatId
                } else {
                    selected + chatId
                }
            },
        )
    }
}

/** Preview/join dialog for an opened `t.me/addlist/<slug>` link. */
@Composable
fun SharedFolderJoinDialog(
    preview: SharedFolderPreview?,
    busy: Boolean,
    error: TelegramError?,
    onJoin: (List<PeerId>) -> Unit,
    onDismiss: () -> Unit,
) {
    val missing = remember(preview) {
        preview?.chats?.filter { !it.alreadyJoined }.orEmpty()
    }
    var selected by remember(preview) {
        mutableStateOf(missing.map { it.chatId }.toSet())
    }
    var query by remember(preview) { mutableStateOf("") }
    val title = when {
        preview == null -> stringResource(R.string.folders_shared_title)
        preview.title.isNotBlank() && preview.emoticon.isNotBlank() ->
            "${preview.emoticon} ${preview.title}"

        preview.title.isNotBlank() -> preview.title
        else -> stringResource(R.string.folders_shared_title)
    }
    PeerPickerSheet(
        title = title,
        onDismiss = { if (!busy) onDismiss() },
        query = query,
        onQueryChange = { query = it },
        searchPlaceholder = stringResource(R.string.folders_search_chats),
        searchCloseLabel = stringResource(R.string.folders_clear_search),
        header = {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                if (preview?.alreadyJoined == true) {
                    Text(stringResource(R.string.folders_shared_already))
                    Spacer(Modifier.height(8.dp))
                }
                if (missing.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.folders_shared_choose_join),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                error?.let { failure ->
                    Text(
                        text = failure.toUiMessage(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                if (busy) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                }
            }
        },
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextButton(onClick = onDismiss, enabled = !busy, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.folders_shared_cancel))
                }
                if (preview != null && (!preview.alreadyJoined || missing.isNotEmpty())) {
                    Button(
                        onClick = {
                            onJoin(missing.map { it.chatId }.filter { it in selected })
                        },
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            stringResource(
                                if (preview.alreadyJoined) {
                                    R.string.folders_shared_join_selected
                                } else {
                                    R.string.folders_shared_add
                                },
                            ),
                        )
                    }
                }
            }
        },
    ) {
        if (missing.isNotEmpty()) {
            sharedFolderChatItems(
                chats = preview?.chats.orEmpty(),
                selected = selected,
                query = query,
                onToggle = { chatId ->
                    selected = if (chatId in selected) {
                        selected - chatId
                    } else {
                        selected + chatId
                    }
                },
            )
        } else if (!preview?.chats.isNullOrEmpty()) {
            sharedFolderChatItems(
                chats = preview.chats,
                selected = emptySet(),
                query = query,
                onToggle = {},
            )
        }
    }
}

private fun LazyListScope.sharedFolderChatItems(
    chats: List<SharedFolderChat>,
    selected: Set<PeerId>,
    query: String,
    onToggle: (PeerId) -> Unit,
) {
    val visible = chats.filter { chat ->
        query.isBlank() || chat.title.contains(query, ignoreCase = true)
    }
    items(visible, key = { it.chatId.value }, contentType = { "shared-chat" }) { chat ->
        val already = chat.alreadyJoined
        PeerPickerRow(
            title = chat.title.ifBlank { stringResource(sharedFolderKindLabel(chat.kind)) },
            subtitle = if (already) {
                stringResource(R.string.folders_shared_joined)
            } else {
                stringResource(sharedFolderKindLabel(chat.kind))
            },
            selected = already || chat.chatId in selected,
            enabled = !already,
            onClick = { if (!already) onToggle(chat.chatId) },
        )
    }
}


private fun sharedFolderKindLabel(kind: String): Int = when (kind) {
    "bot" -> R.string.folders_shared_kind_bot
    "channel" -> R.string.folders_shared_kind_channel
    "group" -> R.string.folders_shared_kind_group
    else -> R.string.folders_shared_kind_user
}

private fun itemPosition(
    index: Int,
    size: Int,
): ItemPosition = when {
    size <= 1 -> ItemPosition.STANDALONE
    index == 0 -> ItemPosition.TOP
    index == size - 1 -> ItemPosition.BOTTOM
    else -> ItemPosition.MIDDLE
}
