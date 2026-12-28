package org.monogram.feature.chats.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.monogram.core.common.Outcome
import org.monogram.core.models.Chat
import org.monogram.core.models.PeerId
import org.monogram.core.models.SearchPeer
import org.monogram.core.ui.components.AppModalSheet
import org.monogram.core.ui.components.PeerAvatar
import org.monogram.core.ui.components.SearchField
import org.monogram.feature.chats.R
import org.monogram.network.http.MediaRepository

/**
 * The account's saved contacts, merged with the dialogs already loaded so a
 * contact that has a dialog keeps its avatar and online state, while a
 * contact that was never messaged still appears. Bots, groups, channels and
 * the signed-in account itself never appear; the result is sorted by title.
 */
internal fun contactChats(
    chats: List<Chat>,
    contacts: List<SearchPeer>,
    selfPeerId: PeerId?,
    query: String,
): List<Chat> {
    val q = query.trim()
    val knownById = chats.associateBy { it.id }
    val fromContacts = contacts
        .filter { contact ->
            !contact.isBot && !contact.isGroup && !contact.isChannel &&
                contact.id != selfPeerId
        }
        .map { contact ->
            knownById[contact.id]?.takeIf { !it.isGroup && !it.isChannel && !it.isBot }
                ?: Chat(
                    id = contact.id,
                    title = contact.title,
                    isContact = true,
                )
        }
    val contactIds = fromContacts.mapTo(mutableSetOf()) { it.id }
    val knownOnly = chats.filter { chat ->
        chat.isContact && !chat.isGroup && !chat.isChannel && !chat.isBot &&
            chat.id != selfPeerId && chat.id !in contactIds
    }
    val usernames = contacts.associate { it.id to it.username }
    return (fromContacts + knownOnly)
        .filter { chat ->
            q.isEmpty() || chat.title.contains(q, ignoreCase = true) ||
                usernames[chat.id]?.contains(q, ignoreCase = true) == true
        }
        .sortedBy { it.title.lowercase() }
}

private sealed interface ContactsLoadState {
    data object Loading : ContactsLoadState
    data class Failed(val message: String) : ContactsLoadState
    data class Loaded(val contacts: List<SearchPeer>) : ContactsLoadState
}

@Composable
internal fun ContactPickerSheet(
    chats: List<Chat>,
    selfPeerId: PeerId?,
    mediaRepository: MediaRepository?,
    showAvatar: Boolean,
    texts: ChatListTexts,
    loadContacts: suspend () -> Outcome<List<SearchPeer>>,
    onDismiss: () -> Unit,
    onOpenChat: (PeerId) -> Unit,
    onCreateGroup: () -> Unit = {},
    onCreateChannel: () -> Unit = {},
    onOpenNearby: () -> Unit = {},
    loadInviteText: (suspend () -> Outcome<String>)? = null,
) {
    val inviteContext = LocalContext.current
    val inviteScope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var retryKey by remember { mutableIntStateOf(0) }
    var loadState by remember { mutableStateOf<ContactsLoadState>(ContactsLoadState.Loading) }
    var inviteError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(retryKey) {
        loadState = ContactsLoadState.Loading
        loadState = when (val result = loadContacts()) {
            is Outcome.Ok -> ContactsLoadState.Loaded(result.value)
            is Outcome.Err -> ContactsLoadState.Failed(result.message)
        }
    }
    AppModalSheet(onDismissRequest = onDismiss) {
        Text(
            text = stringResource(R.string.chats_new_message),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 8.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onCreateGroup)
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.chats_new_group),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onCreateChannel)
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.chats_new_channel),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenNearby)
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.chats_people_nearby),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        if (loadInviteText != null) {
            val context = inviteContext
            val scope = inviteScope
            val inviteTitle = stringResource(R.string.chats_invite_friends)
            Row(
                modifier = Modifier.fillMaxWidth().clickable {
                    scope.launch {
                        when (val result = loadInviteText()) {
                            is Outcome.Ok -> {
                                val send = android.content.Intent(
                                    android.content.Intent.ACTION_SEND,
                                ).apply {
                                    type = "text/plain"
                                    putExtra(android.content.Intent.EXTRA_TEXT, result.value)
                                }
                                context.startActivity(
                                    android.content.Intent.createChooser(send, inviteTitle),
                                )
                            }
                            is Outcome.Err -> inviteError = result.message
                        }
                    }
                }.padding(horizontal = 24.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = inviteTitle,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        SearchField(
            query = query,
            onQueryChanged = { query = it },
            placeholder = stringResource(R.string.chats_contacts_search),
            closeLabel = stringResource(R.string.chats_search_close),
        )
        when (val state = loadState) {
            ContactsLoadState.Loading -> Row(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(16.dp))
                Text(
                    text = stringResource(R.string.chats_contacts_loading),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            is ContactsLoadState.Failed -> Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 24.dp),
            ) {
                Text(
                    text = stringResource(R.string.chats_contacts_load_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                if (state.message.isNotBlank()) {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                TextButton(
                    onClick = { retryKey++ },
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    Text(text = stringResource(R.string.chats_search_retry))
                }
            }

            is ContactsLoadState.Loaded -> {
                val contacts = remember(chats, state.contacts, selfPeerId, query) {
                    contactChats(chats, state.contacts, selfPeerId, query)
                }
                if (contacts.isEmpty()) {
                    Text(
                        text = stringResource(
                            if (query.isBlank()) {
                                R.string.chats_contacts_empty
                            } else {
                                R.string.chats_search_empty
                            },
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 24.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 560.dp),
                    ) {
                        items(
                            items = contacts,
                            key = { it.id.value },
                            contentType = { "contact" },
                        ) { chat ->
                            ContactRow(
                                chat = chat,
                                mediaRepository = mediaRepository,
                                showAvatar = showAvatar,
                                untitledLabel = texts.untitled,
                                onClick = { onOpenChat(chat.id) },
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
    inviteError?.let { message ->
        AlertDialog(
            onDismissRequest = { inviteError = null },
            title = { Text(stringResource(R.string.chats_invite_friends_failed)) },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { inviteError = null }) {
                    Text(stringResource(R.string.chats_share_cancel))
                }
            },
        )
    }
}

@Composable
private fun ContactRow(
    chat: Chat,
    mediaRepository: MediaRepository?,
    showAvatar: Boolean,
    untitledLabel: String,
    onClick: () -> Unit,
) {
    val title = chat.title.ifBlank { untitledLabel }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showAvatar) {
            Box {
                PeerAvatar(
                    title = title,
                    size = 48.dp,
                    imageFile = rememberChatAvatar(chat = chat, mediaRepository = mediaRepository),
                )
                ChatOnlineDot(
                    chat = chat,
                    modifier = Modifier.align(Alignment.BottomEnd),
                )
            }
            Spacer(Modifier.width(12.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}
