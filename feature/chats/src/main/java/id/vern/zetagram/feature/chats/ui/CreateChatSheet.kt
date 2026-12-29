package id.vern.zetagram.feature.chats.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.common.telegram.TelegramError
import id.vern.zetagram.core.models.CreatedChat
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.SearchPeer
import id.vern.zetagram.core.ui.components.toUiMessage
import id.vern.zetagram.core.ui.menu.AppMenuGroup
import id.vern.zetagram.core.ui.menu.AppMenuItem
import id.vern.zetagram.core.ui.menu.AppMenuPopup
import id.vern.zetagram.core.ui.menu.AppMenuSurface
import id.vern.zetagram.core.ui.components.PeerPickerRow
import id.vern.zetagram.core.ui.components.PeerPickerSheet
import id.vern.zetagram.feature.chats.R

internal enum class CreateChatKind { Group, Channel }

@Composable
internal fun CreateChatDialog(
    kind: CreateChatKind,
    selfPeerId: PeerId?,
    loadContacts: suspend () -> Outcome<List<SearchPeer>>,
    createGroup: suspend (String, List<PeerId>) -> Outcome<CreatedChat>,
    createChannel: suspend (String, String, String) -> Outcome<CreatedChat>,
    onDismiss: () -> Unit,
    onCreated: (CreatedChat) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var title by remember(kind) { mutableStateOf("") }
    var about by remember(kind) { mutableStateOf("") }
    var channelKind by remember(kind) { mutableStateOf("broadcast") }
    var contacts by remember(kind) { mutableStateOf<List<SearchPeer>?>(null) }
    var selected by remember(kind) { mutableStateOf<Set<PeerId>>(emptySet()) }
    var query by remember(kind) { mutableStateOf("") }
    var saving by remember(kind) { mutableStateOf(false) }
    var error by remember(kind) { mutableStateOf<TelegramError?>(null) }
    LaunchedEffect(kind) {
        if (kind == CreateChatKind.Group) {
            when (val result = loadContacts()) {
                is Outcome.Ok -> contacts = result.value.filter {
                    !it.isBot && !it.isGroup && !it.isChannel && it.id != selfPeerId
                }

                is Outcome.Err -> error = result.telegramError
            }
        }
    }
    val shown = remember(contacts, query) {
        val needle = query.trim()
        contacts.orEmpty().filter { contact ->
            needle.isEmpty() || contact.title.contains(needle, ignoreCase = true) ||
                contact.username?.contains(needle, ignoreCase = true) == true
        }
    }
    PeerPickerSheet(
        title = stringResource(
            if (kind == CreateChatKind.Group) R.string.chats_new_group
            else R.string.chats_new_channel,
        ),
        onDismiss = { if (!saving) onDismiss() },
        query = if (kind == CreateChatKind.Group) query else null,
        onQueryChange = { query = it },
        searchPlaceholder = stringResource(R.string.chats_contacts_search),
        searchCloseLabel = stringResource(R.string.chats_search_close),
        header = {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.chats_create_title)) },
                    singleLine = true,
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (kind == CreateChatKind.Channel) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = about,
                        onValueChange = { about = it },
                        label = { Text(stringResource(R.string.chats_create_description)) },
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    val kindOptions = listOf(
                        "broadcast" to R.string.chats_create_kind_channel,
                        "megagroup" to R.string.chats_create_kind_supergroup,
                        "forum" to R.string.chats_create_kind_forum,
                    )
                    var kindMenuOpen by remember(kind) { mutableStateOf(false) }
                    Box {
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .clickable(enabled = !saving) { kindMenuOpen = true }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.chats_create_kind),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = stringResource(
                                    kindOptions.first { it.first == channelKind }.second,
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Icon(
                                imageVector = Icons.Outlined.KeyboardArrowDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        AppMenuPopup(
                            expanded = kindMenuOpen,
                            onDismiss = { kindMenuOpen = false },
                        ) {
                            AppMenuSurface {
                                AppMenuGroup {
                                    kindOptions.forEach { (value, labelRes) ->
                                        AppMenuItem(
                                            text = stringResource(labelRes),
                                            selected = channelKind == value,
                                            onClick = {
                                                channelKind = value
                                                kindMenuOpen = false
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.chats_create_members),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                error?.let { failure ->
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = failure.toUiMessage(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextButton(onClick = onDismiss, enabled = !saving, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.chats_share_cancel))
                }
                Button(
                    onClick = {
                        saving = true
                        error = null
                        scope.launch {
                            val result = if (kind == CreateChatKind.Group) {
                                createGroup(title.trim(), selected.toList())
                            } else {
                                createChannel(title.trim(), about, channelKind)
                            }
                            saving = false
                            when (result) {
                                is Outcome.Ok -> onCreated(result.value)
                                is Outcome.Err -> error = result.telegramError
                            }
                        }
                    },
                    enabled = !saving && title.isNotBlank() &&
                        (kind == CreateChatKind.Channel || selected.isNotEmpty()),
                    modifier = Modifier.weight(1f),
                ) {
                    if (saving) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                    }
                    Text(stringResource(R.string.chats_create_action))
                }
            }
        },
    ) {
        if (kind == CreateChatKind.Group) {
            val loaded = contacts
            when {
                loaded == null && error == null -> item(key = "create-contacts-loading") {
                    Row(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        Spacer(Modifier.size(16.dp))
                        Text(stringResource(R.string.chats_contacts_loading))
                    }
                }
                loaded != null && shown.isEmpty() -> item(key = "create-contacts-empty") {
                    Text(
                        text = stringResource(
                            if (query.isBlank()) R.string.chats_contacts_empty
                            else R.string.chats_search_empty,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 24.dp),
                    )
                }
                else -> items(shown, key = { it.id.value }, contentType = { "contact" }) { contact ->
                    PeerPickerRow(
                        title = contact.title,
                        subtitle = contact.username?.takeIf { it.isNotBlank() }?.let { "@$it" },
                        selected = contact.id in selected,
                        enabled = !saving,
                        onClick = {
                            selected = if (contact.id in selected) {
                                selected - contact.id
                            } else {
                                selected + contact.id
                            }
                        },
                    )
                }
            }
        }
    }
}
