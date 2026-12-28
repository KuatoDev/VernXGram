package org.monogram.feature.chats.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.monogram.core.common.Outcome
import org.monogram.core.models.CreatedChat
import org.monogram.core.models.PeerId
import org.monogram.core.models.SearchPeer
import org.monogram.core.ui.components.AppAlertDialog
import org.monogram.feature.chats.R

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
    var saving by remember(kind) { mutableStateOf(false) }
    var error by remember(kind) { mutableStateOf<String?>(null) }
    LaunchedEffect(kind) {
        if (kind == CreateChatKind.Group) {
            when (val result = loadContacts()) {
                is Outcome.Ok -> contacts = result.value.filter {
                    !it.isBot && !it.isGroup && !it.isChannel && it.id != selfPeerId
                }

                is Outcome.Err -> error = result.message
            }
        }
    }
    AppAlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = {
            Text(
                stringResource(
                    if (kind == CreateChatKind.Group) {
                        R.string.chats_new_group
                    } else {
                        R.string.chats_new_channel
                    },
                ),
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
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
                    listOf(
                        "broadcast" to R.string.chats_create_kind_channel,
                        "megagroup" to R.string.chats_create_kind_supergroup,
                        "forum" to R.string.chats_create_kind_forum,
                    ).forEach { (value, labelRes) ->
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .clickable(enabled = !saving) { channelKind = value }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = channelKind == value,
                                onCheckedChange = { if (it) channelKind = value },
                                enabled = !saving,
                            )
                            Text(
                                stringResource(labelRes),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.chats_create_members),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(Modifier.height(8.dp))
                    val loaded = contacts
                    when {
                        loaded == null && error == null -> Row(
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(16.dp))
                            Text(stringResource(R.string.chats_contacts_loading))
                        }

                        loaded != null -> {
                            if (loaded.isEmpty()) {
                                Text(stringResource(R.string.chats_contacts_empty))
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                                ) {
                                    items(loaded, key = { it.id.value }) { contact ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth()
                                                .clickable(enabled = !saving) {
                                                    selected = if (contact.id in selected) {
                                                        selected - contact.id
                                                    } else {
                                                        selected + contact.id
                                                    }
                                                }
                                                .padding(vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Checkbox(
                                                checked = contact.id in selected,
                                                onCheckedChange = { checked ->
                                                    selected = if (checked) {
                                                        selected + contact.id
                                                    } else {
                                                        selected - contact.id
                                                    }
                                                },
                                                enabled = !saving,
                                            )
                                            Text(
                                                text = contact.title,
                                                style = MaterialTheme.typography.bodyLarge,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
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
            TextButton(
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
                            is Outcome.Err -> error = result.message
                        }
                    }
                },
                enabled = !saving && title.isNotBlank() &&
                    (kind == CreateChatKind.Channel || selected.isNotEmpty()),
            ) {
                if (saving) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                }
                Text(stringResource(R.string.chats_create_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) {
                Text(stringResource(R.string.chats_share_cancel))
            }
        },
    )
}
