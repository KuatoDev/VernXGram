package id.vern.zetagram.feature.chats.ui

import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.ui.AppAnimatedContent
import id.vern.zetagram.core.ui.components.AppAlertDialog
import id.vern.zetagram.core.ui.components.verticalFadingEdges
import kotlinx.coroutines.launch
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.common.telegram.TelegramError
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.SearchPeer
import id.vern.zetagram.core.ui.components.AppModalSheet
import id.vern.zetagram.core.ui.components.PeerPickerRow
import id.vern.zetagram.core.ui.components.peerStatusLabel
import id.vern.zetagram.core.ui.components.rememberPeerStatusNow
import id.vern.zetagram.core.ui.components.SearchField
import id.vern.zetagram.core.ui.components.toUiMessage
import id.vern.zetagram.core.ui.components.animationsEnabled
import id.vern.zetagram.core.ui.components.appearanceSwitchColors
import id.vern.zetagram.core.ui.components.listItemMotion
import id.vern.zetagram.feature.chats.R
import id.vern.zetagram.network.http.MediaRepository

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
    data class Failed(val error: TelegramError) : ContactsLoadState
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
    onOpenSecretChat: (PeerId) -> Unit = {},
    loadInviteText: (suspend () -> Outcome<String>)? = null,
) {
    val inviteContext = LocalContext.current
    val inviteScope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var retryKey by remember { mutableIntStateOf(0) }
    var loadState by remember { mutableStateOf<ContactsLoadState>(ContactsLoadState.Loading) }
    var inviteError by remember { mutableStateOf<TelegramError?>(null) }
    var secretMode by remember { mutableStateOf(false) }
    LaunchedEffect(retryKey) {
        loadState = ContactsLoadState.Loading
        loadState = when (val result = loadContacts()) {
            is Outcome.Ok -> ContactsLoadState.Loaded(result.value)
            is Outcome.Err -> ContactsLoadState.Failed(result.telegramError)
        }
    }
    AppModalSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxHeight(0.92f),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Text(
            text = stringResource(
                if (secretMode) {
                    R.string.chats_new_secret_chat
                } else {
                    R.string.chats_new_message
                },
            ),
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 12.dp),
        )
        // Secret mode is a switch: on, picking a contact opens a secret
        // chat; off, it opens the regular chat. The whole row toggles.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(MaterialTheme.shapes.large)
                .background(
                    if (secretMode) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                )
                .toggleable(
                    value = secretMode,
                    role = Role.Switch,
                    onValueChange = { secretMode = it },
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(24.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.chats_new_secret_chat),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = stringResource(R.string.chats_new_secret_chat_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = secretMode,
                onCheckedChange = null,
                colors = appearanceSwitchColors(),
                thumbContent = if (secretMode) {
                    {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            modifier = Modifier.size(SwitchDefaults.IconSize),
                        )
                    }
                } else {
                    null
                },
            )
        }
        Spacer(Modifier.height(8.dp))
        val animations = animationsEnabled()
        AppAnimatedContent(
            modifier = Modifier.weight(1f),
            targetState = loadState,
            contentKey = { state ->
                when (state) {
                    ContactsLoadState.Loading -> "loading"
                    is ContactsLoadState.Failed -> "failed"
                    is ContactsLoadState.Loaded -> "loaded"
                }
            },
            transitionSpec = {
                if (animations) {
                    (fadeIn(tween(200)) + slideInVertically(tween(220)) { it / 12 })
                        .togetherWith(fadeOut(tween(140)) + slideOutVertically(tween(160)) { -it / 12 })
                } else {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                }
            },
            label = "contacts-state",
        ) { state ->
        when (state) {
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
                Text(
                    text = state.error.toUiMessage(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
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
                AppAnimatedContent(
                    targetState = contacts.isEmpty(),
                    transitionSpec = {
                        if (animations) {
                            fadeIn(tween(200)) togetherWith fadeOut(tween(140))
                        } else {
                            fadeIn(snap()) togetherWith fadeOut(snap())
                        }
                    },
                    label = "contacts-empty",
                ) { empty ->
                if (empty) {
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
                    val listState = rememberLazyListState()
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight().verticalFadingEdges(listState),
                        state = listState,
                    ) {
                        itemsIndexed(
                            items = contacts,
                            key = { _, it -> it.id.value },
                            contentType = { _, _ -> "contact" },
                        ) { index, chat ->
                            ContactRow(
                                modifier = listItemMotion(index = index),
                                chat = chat,
                                mediaRepository = mediaRepository,
                                showAvatar = showAvatar,
                                untitledLabel = texts.untitled,
                                onClick = {
                                    if (secretMode) {
                                        onOpenSecretChat(chat.id)
                                    } else {
                                        onOpenChat(chat.id)
                                    }
                                },
                            )
                        }
                    }
                }
                }
            }
        }
        }
        SearchField(
            modifier = Modifier.padding(horizontal = 4.dp),
            query = query,
            onQueryChanged = { query = it },
            placeholder = stringResource(R.string.chats_contacts_search),
            closeLabel = stringResource(R.string.chats_search_close),
        )
        Spacer(Modifier.height(8.dp))
        // Bottom actions as a symmetric icon grid, like Telegram; the
        // contact list above the search field stays a list.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NewMessageGridAction(
                icon = Icons.Outlined.Groups,
                label = stringResource(R.string.chats_new_group),
                onClick = onCreateGroup,
                modifier = Modifier.weight(1f),
            )
            NewMessageGridAction(
                icon = Icons.Outlined.Campaign,
                label = stringResource(R.string.chats_new_channel),
                onClick = onCreateChannel,
                modifier = Modifier.weight(1f),
            )
            NewMessageGridAction(
                icon = Icons.Outlined.NearMe,
                label = stringResource(R.string.chats_people_nearby),
                onClick = onOpenNearby,
                modifier = Modifier.weight(1f),
            )
            if (loadInviteText != null) {
                val context = inviteContext
                val scope = inviteScope
                val inviteTitle = stringResource(R.string.chats_invite_friends)
                NewMessageGridAction(
                    icon = Icons.Outlined.PersonAdd,
                    label = inviteTitle,
                    onClick = {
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
                                is Outcome.Err -> inviteError = result.telegramError
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
    }
    inviteError?.let { failure ->
        AppAlertDialog(
            onDismissRequest = { inviteError = null },
            title = { Text(stringResource(R.string.chats_invite_friends_failed)) },
            text = { Text(failure.toUiMessage()) },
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
    modifier: Modifier = Modifier,
    chat: Chat,
    mediaRepository: MediaRepository?,
    showAvatar: Boolean,
    untitledLabel: String,
    onClick: () -> Unit,
) {
    val title = chat.title.ifBlank { untitledLabel }
    val presenceNow = rememberPeerStatusNow(chat.peerStatus, chat.peerStatusAt)
    PeerPickerRow(
        title = title,
        subtitle = peerStatusLabel(chat.peerStatus, chat.peerStatusAt, presenceNow),
        showAvatar = showAvatar,
        avatarFile = rememberChatAvatar(chat = chat, mediaRepository = mediaRepository),
        onClick = onClick,
    )
}

@Composable
private fun NewMessageGridAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick, onClickLabel = label)
            .padding(horizontal = 4.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
