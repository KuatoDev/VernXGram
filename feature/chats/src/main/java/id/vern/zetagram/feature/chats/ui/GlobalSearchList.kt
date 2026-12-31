package id.vern.zetagram.feature.chats.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyRowItems
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.ui.components.horizontalFadingEdges
import id.vern.zetagram.feature.chats.R
import id.vern.zetagram.core.ui.components.toUiMessage
import id.vern.zetagram.core.common.telegram.TelegramError
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.SearchPeer
import id.vern.zetagram.core.ui.components.ChatRowMetrics
import id.vern.zetagram.core.ui.components.SectionHeader
import id.vern.zetagram.core.ui.components.listItemMotion
import id.vern.zetagram.feature.chats.titleForSearchMessage
import id.vern.zetagram.feature.chats.toChat
import id.vern.zetagram.feature.chats.toSearchChat
import id.vern.zetagram.network.http.MediaRepository

internal fun LazyListScope.globalSearchSections(
    // Chat morph window: search rows stay static like the chat rows.
    morphWindow: Boolean,
    query: String,
    localCount: Int,
    people: List<SearchPeer>,
    foundChats: List<SearchPeer>,
    messages: List<Message>,
    listedChats: List<Chat>,
    searchLoading: Boolean,
    searchLoadingMore: Boolean,
    searchError: TelegramError?,
    retryLabel: String,
    peopleLabel: String,
    chatsLabel: String,
    messagesLabel: String,
    selectedChatId: Long?,
    selfPeerId: PeerId?,
    selectingRecipient: Boolean,
    recipientIds: Set<Long>,
    recipientSelectionEnabled: Boolean,
    canSelectRecipient: (Chat) -> Boolean,
    onToggleRecipient: (Long) -> Unit,
    showAvatar: Boolean,
    showReadStatus: Boolean,
    hidePhotoPreviews: Boolean = false,
    openAvatarsInProfile: Boolean,
    texts: ChatListTexts,
    mediaRepository: MediaRepository?,
    onOpenChat: (PeerId) -> Unit,
    onOpenAvatar: (PeerId) -> Unit,
    onOpenMessage: (Message) -> Unit,
    onRetrySearch: () -> Unit,
    searchFilter: String = "",
    onSearchFilterChanged: (String) -> Unit = {},
) {
    if (query.isBlank()) return
    item(key = "search-filter-chips", contentType = "search-filter") {
        val filters = listOf(
            "" to stringResource(R.string.chats_search_filter_all),
            "photos" to stringResource(R.string.chats_search_filter_photos),
            "videos" to stringResource(R.string.chats_search_filter_videos),
            "document" to stringResource(R.string.chats_search_filter_files),
            "url" to stringResource(R.string.chats_search_filter_links),
            "voice" to stringResource(R.string.chats_search_filter_voice),
            "music" to stringResource(R.string.chats_search_filter_music),
            "gif" to stringResource(R.string.chats_search_filter_gifs),
        )
        val listState = rememberLazyListState()
        LazyRow(
            modifier = listItemMotion(
                index = 0,
                animateAppearance = !morphWindow,
                animatePlacement = !morphWindow,
            ).fillMaxWidth().horizontalFadingEdges(listState),
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            lazyRowItems(filters, key = { it.first }) { (filter, label) ->
                FilterChip(
                    selected = searchFilter == filter,
                    onClick = { onSearchFilterChanged(filter) },
                    label = {
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                )
            }
        }
    }
    if (people.isNotEmpty()) {
        item(key = "search-people-header", contentType = "search-header") {
            SearchSectionHeader(peopleLabel, showAvatar)
        }
        itemsIndexed(
            items = people,
            key = { _, it -> "search-people-${it.id.value}" },
            contentType = { _, _ -> "search-peer" },
        ) { index, peer ->
            val chat = androidx.compose.runtime.remember(peer, texts.untitled) {
                peer.toChat().let { if (it.title.isBlank()) it.copy(title = texts.untitled) else it }
            }
            SearchResultRow(
                modifier = listItemMotion(
                    index = index + 1,
                    animateAppearance = !morphWindow,
                    animatePlacement = !morphWindow,
                ),
                chat = chat,
                selected = chat.id.value == selectedChatId,
                selectingRecipient = selectingRecipient,
                recipientIds = recipientIds,
                recipientSelectionEnabled = recipientSelectionEnabled,
                canSelectRecipient = canSelectRecipient,
                onToggleRecipient = onToggleRecipient,
                savedMessages = chat.id == selfPeerId,
                mediaRepository = mediaRepository,
                showAvatar = showAvatar,
                showReadStatus = false,
                hidePhotoPreviews = hidePhotoPreviews,
                openAvatarsInProfile = openAvatarsInProfile,
                texts = texts,
                onOpenChat = onOpenChat,
                onOpenAvatar = onOpenAvatar,
            )
        }
    }
    if (foundChats.isNotEmpty()) {
        item(key = "search-chats-header", contentType = "search-header") {
            SearchSectionHeader(chatsLabel, showAvatar)
        }
        itemsIndexed(
            items = foundChats,
            key = { _, it -> "search-chats-${it.id.value}" },
            contentType = { _, _ -> "search-peer" },
        ) { index, peer ->
            val chat = androidx.compose.runtime.remember(peer, texts.untitled) {
                peer.toChat().let { if (it.title.isBlank()) it.copy(title = texts.untitled) else it }
            }
            SearchResultRow(
                modifier = listItemMotion(
                    index = index + 1,
                    animateAppearance = !morphWindow,
                    animatePlacement = !morphWindow,
                ),
                chat = chat,
                selected = chat.id.value == selectedChatId,
                selectingRecipient = selectingRecipient,
                recipientIds = recipientIds,
                recipientSelectionEnabled = recipientSelectionEnabled,
                canSelectRecipient = canSelectRecipient,
                onToggleRecipient = onToggleRecipient,
                savedMessages = chat.id == selfPeerId,
                mediaRepository = mediaRepository,
                showAvatar = showAvatar,
                showReadStatus = false,
                hidePhotoPreviews = hidePhotoPreviews,
                openAvatarsInProfile = openAvatarsInProfile,
                texts = texts,
                onOpenChat = onOpenChat,
                onOpenAvatar = onOpenAvatar,
            )
        }
    }
    if (messages.isNotEmpty()) {
        item(key = "search-messages-header", contentType = "search-header") {
            SearchSectionHeader(messagesLabel, showAvatar)
        }
        itemsIndexed(
            items = messages,
            key = { _, it -> "search-msg-${it.id.chatId.value}-${it.id.id}" },
            contentType = { _, _ -> "search-message" },
        ) { index, message ->
            val title = androidx.compose.runtime.remember(
                message.id.chatId,
                message.senderName,
                listedChats,
                people,
                foundChats,
                texts.untitled,
            ) {
                titleForSearchMessage(message, listedChats, people, foundChats, texts.untitled)
            }
            val chat = androidx.compose.runtime.remember(message, title) { message.toSearchChat(title) }
            val onClick = androidx.compose.runtime.remember(onOpenMessage, message) {
                { _: PeerId -> onOpenMessage(message) }
            }
            SearchResultRow(
                modifier = listItemMotion(
                    index = index + 1,
                    animateAppearance = !morphWindow,
                    animatePlacement = !morphWindow,
                ),
                chat = chat,
                selected = false,
                selectingRecipient = selectingRecipient,
                recipientIds = recipientIds,
                recipientSelectionEnabled = recipientSelectionEnabled,
                canSelectRecipient = canSelectRecipient,
                onToggleRecipient = onToggleRecipient,
                savedMessages = chat.id == selfPeerId,
                mediaRepository = mediaRepository,
                showAvatar = showAvatar,
                showReadStatus = showReadStatus,
                hidePhotoPreviews = hidePhotoPreviews,
                openAvatarsInProfile = openAvatarsInProfile,
                texts = texts,
                onOpenChat = onClick,
                onOpenAvatar = onOpenAvatar,
            )
        }
    }
    if (searchLoading && localCount == 0 && people.isEmpty() && foundChats.isEmpty() && messages.isEmpty()) {
        item(key = "search-loading", contentType = "search-status") {
            Box(
                modifier = listItemMotion(
                    index = 0,
                    animateAppearance = !morphWindow,
                    animatePlacement = !morphWindow,
                ).fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
    }
    if (searchLoadingMore) {
        item(key = "search-loading-more", contentType = "search-status") {
            Box(
                modifier = listItemMotion(
                    index = 0,
                    animateAppearance = !morphWindow,
                    animatePlacement = !morphWindow,
                ).fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
    }
    if (searchError != null && people.isEmpty() && foundChats.isEmpty() && messages.isEmpty() && localCount == 0) {
        item(key = "search-error", contentType = "search-status") {
            Column(
                modifier = listItemMotion(
                    index = 0,
                    animateAppearance = !morphWindow,
                    animatePlacement = !morphWindow,
                ).fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = searchError.toUiMessage(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                TextButton(onClick = onRetrySearch) {
                    Text(retryLabel)
                }
            }
        }
    }
}

@Composable
private fun SearchSectionHeader(text: String, showAvatar: Boolean) {
    val titleStart = ChatRowMetrics.SideInset + ChatRowMetrics.ContentPaddingH +
        if (showAvatar) ChatRowMetrics.AvatarSize + ChatRowMetrics.AvatarGap else 0.dp
    SectionHeader(
        text = text,
        modifier = Modifier.padding(start = titleStart - 4.dp),
    )
}

@Composable
private fun SearchResultRow(
    modifier: Modifier = Modifier,
    chat: Chat,
    selected: Boolean,
    selectingRecipient: Boolean,
    recipientIds: Set<Long>,
    recipientSelectionEnabled: Boolean,
    canSelectRecipient: (Chat) -> Boolean,
    onToggleRecipient: (Long) -> Unit,
    savedMessages: Boolean,
    mediaRepository: MediaRepository?,
    showAvatar: Boolean,
    showReadStatus: Boolean,
    hidePhotoPreviews: Boolean = false,
    openAvatarsInProfile: Boolean,
    texts: ChatListTexts,
    onOpenChat: (PeerId) -> Unit,
    onOpenAvatar: (PeerId) -> Unit,
) {
    ChatListItem(
        modifier = modifier,
        chat = chat,
        selected = selected,
        selectingRecipient = selectingRecipient,
        recipientSelected = chat.id.value in recipientIds,
        recipientSelectionEnabled = recipientSelectionEnabled,
        canSelectRecipient = canSelectRecipient(chat),
        onToggleRecipient = onToggleRecipient,
        savedMessages = savedMessages,
        mediaRepository = mediaRepository,
        showAvatar = showAvatar,
        showReadStatus = showReadStatus,
        hidePhotoPreviews = hidePhotoPreviews,
        openAvatarsInProfile = openAvatarsInProfile,
        texts = texts,
        rowMenuOpen = false,
        onOpenChat = onOpenChat,
        onOpenAvatar = onOpenAvatar,
        onRowMenu = {},
        onDismissRowMenu = {},
        onMarkRead = {},
        onMarkUnread = {},
        markReadLabel = "",
        markUnreadLabel = "",
    )
}

internal fun globalSearchLeadingCount(
    people: List<SearchPeer>,
    foundChats: List<SearchPeer>,
    messages: List<Message>,
    searchLoading: Boolean,
    searchLoadingMore: Boolean,
    searchError: TelegramError?,
    localCount: Int,
): Int {
    var count = 0
    if (people.isNotEmpty()) count += 1 + people.size
    if (foundChats.isNotEmpty()) count += 1 + foundChats.size
    if (messages.isNotEmpty()) count += 1 + messages.size
    if (searchLoading && localCount == 0 && people.isEmpty() && foundChats.isEmpty() && messages.isEmpty()) {
        count += 1
    }
    if (searchLoadingMore) count += 1
    if (searchError != null && people.isEmpty() && foundChats.isEmpty() && messages.isEmpty() && localCount == 0) {
        count += 1
    }
    return count
}
