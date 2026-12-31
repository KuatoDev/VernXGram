package id.vern.zetagram.feature.chats.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.MarkChatRead
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.ui.components.verticalFadingEdges
import kotlinx.coroutines.flow.first
import id.vern.zetagram.core.common.telegram.TelegramError
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.SearchPeer
import id.vern.zetagram.core.ui.ChatSwipeAction
import id.vern.zetagram.core.ui.components.MediaScrollGate
import id.vern.zetagram.core.ui.components.chatListItemMotion
import id.vern.zetagram.core.ui.components.listItemMotion
import id.vern.zetagram.core.ui.components.navMorphWindowActive
import id.vern.zetagram.core.ui.media.MediaPlaybackHolder
import id.vern.zetagram.core.ui.media.showsMiniPlayer
import id.vern.zetagram.core.ui.menu.AppMenuPopup
import id.vern.zetagram.core.ui.perf.RecompositionProbe
import id.vern.zetagram.feature.chats.DeleteChatKind
import id.vern.zetagram.feature.chats.R
import id.vern.zetagram.feature.chats.deleteChatKind
import id.vern.zetagram.feature.chats.recipientPaneIds
import id.vern.zetagram.feature.chats.shouldPageChats
import id.vern.zetagram.network.http.MediaRepository
import id.vern.zetagram.core.ui.animationsEnabled

@Composable
internal fun FolderUnderfillEffect(
    listState: LazyListState,
    folderId: Int,
    remainingPages: Int,
    lastRowKey: Any,
    expectedItems: Int,
    onUnderfilled: (Int, Int) -> Unit,
) {
    val report by rememberUpdatedState(onUnderfilled)
    LaunchedEffect(listState, folderId, remainingPages, lastRowKey, expectedItems) {
        snapshotFlow { listState.isUnderfilled(lastRowKey, expectedItems) }.first { it }
        report(folderId, remainingPages)
    }
}

private fun LazyListState.isUnderfilled(lastRowKey: Any, expectedItems: Int): Boolean {
    val layout = layoutInfo
    if (layout.totalItemsCount != expectedItems || isScrollInProgress ||
        firstVisibleItemIndex != 0 || firstVisibleItemScrollOffset != 0
    ) {
        return false
    }
    val lastRow = layout.visibleItemsInfo.firstOrNull { it.key == lastRowKey } ?: return false
    return lastRowKey == "empty-state" || lastRow.offset + lastRow.size < layout.viewportEndOffset - layout.afterContentPadding
}

@Composable
internal fun ChatsLazyList(
    chats: ChatListSnapshot,
    listState: LazyListState,
    archive: Boolean,
    searchOpen: Boolean,
    query: String,
    homeFolderId: Int?,
    archivedTitles: String?,
    archivedUnmuted: Int,
    archivedMuted: Int,
    showArchiveRow: Boolean,
    loading: Boolean,
    error: TelegramError?,
    hasMore: Boolean,
    loadingMore: Boolean,
    selectedChatId: Long?,
    selfPeerId: PeerId?,
    showAvatar: Boolean,
    showReadStatus: Boolean,
    hidePhotoPreviews: Boolean = false,
    openAvatarsInProfile: Boolean,
    texts: ChatListTexts,
    mediaRepository: MediaRepository?,
    rowMenuId: Long?,
    onSelectFolder: (Int?) -> Unit,
    onOpenArchive: () -> Unit,
    onOpenChat: (PeerId) -> Unit,
    onChatPress: ((PeerId, Boolean) -> Unit)? = null,
    onOpenAvatar: (PeerId) -> Unit,
    onRowMenu: (Chat) -> Unit,
    onDismissRowMenu: () -> Unit,
    onMarkRead: (PeerId) -> Unit,
    onMarkUnread: (PeerId) -> Unit,
    onSetArchived: (PeerId, Boolean) -> Unit = { _, _ -> },
    onSetPinned: ((PeerId, Boolean) -> Unit)? = null,
    doNotUnarchiveBySwipe: Boolean = false,
    swipeAction: ChatSwipeAction = ChatSwipeAction.Archive,
    onSetMuted: ((PeerId, Boolean) -> Unit)? = null,
    onSwipePin: ((PeerId, Boolean) -> Unit)? = null,
    onSwipeReply: ((PeerId, Int) -> Unit)? = null,
    folderTags: Map<Long, Pair<String, Int?>> = emptyMap(),
    folderPinnedIds: Set<Long>? = null,
    onClearSearch: (String) -> Unit,
    onLoadMore: () -> Unit,
    markReadLabel: String,
    markUnreadLabel: String,
    previewLabel: String = "",
    onPreviewChat: (Chat) -> Unit = {},
    lockedIds: Set<Long> = emptySet(),
    lockChatLabel: String = "",
    removeLockLabel: String = "",
    onToggleChatLock: (Chat) -> Unit = {},
    showLockedRow: Boolean = false,
    lockedSessionUnlocked: Boolean = false,
    onOpenLockedChats: () -> Unit = {},
    foldersAtBottom: Boolean = false,
    selectingRecipient: Boolean = false,
    recipientIds: Set<Long> = emptySet(),
    recipientSelectionEnabled: Boolean = true,
    canSelectRecipient: (Chat) -> Boolean = { true },
    onToggleRecipient: (Long) -> Unit = {},
    searchPeople: List<SearchPeer> = emptyList(),
    searchChats: List<SearchPeer> = emptyList(),
    searchMessages: List<Message> = emptyList(),
    searchLoading: Boolean = false,
    searchLoadingMore: Boolean = false,
    searchHasMore: Boolean = false,
    searchError: TelegramError? = null,
    searchPeopleLabel: String = "",
    searchChatsLabel: String = "",
    searchMessagesLabel: String = "",
    searchRetryLabel: String = "",
    listedChats: List<Chat> = emptyList(),
    onOpenSearchMessage: (Message) -> Unit = {},
    onRetrySearch: () -> Unit = {},
    searchFilter: String = "",
    onSearchFilterChanged: (String) -> Unit = {},
    folderDiscoveryPages: Int = 0,
    onFolderUnderfilled: (Int, Int) -> Unit = { _, _ -> },
    enableIdlePaging: Boolean = true,
    addToHomeLabel: String = "",
    onAddToHomeScreen: ((Chat) -> Unit)? = null,
    deleteChatLabel: String = "",
    leaveGroupLabel: String = "",
    leaveChannelLabel: String = "",
    onDeleteChat: ((Chat) -> Unit)? = null,
    bottomFabClearance: Boolean = false,
    topContentPadding: Dp = 0.dp,
    secretRows: List<Chat> = emptyList(),
    onOpenSecretChat: (PeerId) -> Unit = {},
) {
    RecompositionProbe("ChatsLazyList")
    // Chrome/search rows take the same morph gate the chat rows get
    // inside chatListItemMotion: no placement/appearance animation
    // alongside the avatar/title morph.
    val morphWindow = navMorphWindowActive()
    val context = LocalContext.current
    val miniPlayerPad = if (MediaPlaybackHolder.session(context).showsMiniPlayer()) 72.dp else 0.dp
    val paneIds =
        recipientPaneIds(
            paneIds = chats.ids,
            chat = chats::chat,
            selectingRecipient = selectingRecipient,
            canSelectRecipient = canSelectRecipient,
        )
    val searching = query.isNotBlank()
    val searchExtra =
        if (searching) {
            globalSearchLeadingCount(
                people = searchPeople,
                foundChats = searchChats,
                messages = searchMessages,
                searchLoading = searchLoading,
                searchLoadingMore = searchLoadingMore,
                searchError = searchError,
                localCount = paneIds.size,
            )
        } else {
            0
        }
    val leading = (if (showArchiveRow) 1 else 0) + (if (showLockedRow) 1 else 0) +
        secretRows.size
    LaunchedEffect(
        listState,
        paneIds.size,
        searchExtra,
        hasMore,
        loadingMore,
        loading,
        homeFolderId,
        error,
        searching,
        searchHasMore,
        searchLoadingMore,
        archive,
        searchOpen,
        showArchiveRow,
        showLockedRow,
        foldersAtBottom,
    ) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index?.takeIf {
                searching || listState.isScrollInProgress
            }
        }.collect { last ->
            val pageHasMore = if (searching) searchHasMore else hasMore && error == null
            val pageLoading = if (searching) searchLoadingMore else loadingMore
            if (last != null &&
                shouldPageChats(
                    lastVisibleIndex = last,
                    size = paneIds.size + searchExtra,
                    hasMore = pageHasMore,
                    loadingMore = pageLoading,
                    leadingItems = leading,
                    lookahead = if (searching) 4 else 20,
                )
            ) {
                onLoadMore()
            }
        }
    }
    if (!searchOpen && !searching && !selectingRecipient && hasMore && !loading && !loadingMore && error == null) {
        val lastRowKey = paneIds.lastOrNull() ?: "empty-state"
        val expectedItems = leading + paneIds.size.coerceAtLeast(1) + 1
        if (homeFolderId != null && !archive && folderDiscoveryPages > 0) {
            FolderUnderfillEffect(
                listState = listState,
                folderId = homeFolderId,
                remainingPages = folderDiscoveryPages,
                lastRowKey = lastRowKey,
                expectedItems = expectedItems,
                onUnderfilled = onFolderUnderfilled,
            )
        } else if (enableIdlePaging && (archive || homeFolderId == null)) {
            val loadMore by rememberUpdatedState(onLoadMore)
            LaunchedEffect(listState, archive, lastRowKey, expectedItems) {
                snapshotFlow { listState.isUnderfilled(lastRowKey, expectedItems) }.first { it }
                loadMore()
            }
        }
    }
    val scrollGate = remember { Any() }
    DisposableEffect(scrollGate) {
        onDispose { MediaScrollGate.set(scrollGate, false) }
    }
    LaunchedEffect(listState, scrollGate) {
        snapshotFlow { listState.isScrollInProgress }.collect {
            MediaScrollGate.set(
                scrollGate,
                it,
            )
        }
    }
    LazyColumn(
        state = listState,
        // No topInset: the viewport already reaches the top of the screen
        // and scrolled rows pass behind the frosted top bar, so the top
        // fade belongs at the screen's top edge. An inset of the header
        // height masked rows out below the bar instead, leaving the bar
        // sampling empty surface. topContentPadding still sets the
        // resting position below the header.
        modifier = Modifier.fillMaxSize().verticalFadingEdges(listState),
        contentPadding =
            PaddingValues(
                top = topContentPadding,
                bottom =
                    8.dp + miniPlayerPad + (if (foldersAtBottom && !archive && !searchOpen) 72.dp else 0.dp) +
                        (if (bottomFabClearance) 72.dp else 0.dp) +
                        WindowInsets.navigationBars
                            .asPaddingValues()
                            .calculateBottomPadding(),
            ),
    ) {
        if (showArchiveRow) {
            item(key = "archive-row", contentType = "chat-chrome") {
                ArchiveRow(
                    preview = archivedTitles,
                    unmuted = archivedUnmuted,
                    mutedUnread = archivedMuted,
                    onClick = onOpenArchive,
                    modifier = listItemMotion(
                        index = 0,
                        animateAppearance = !morphWindow,
                        animatePlacement = !morphWindow,
                    ),
                )
            }
        }
        if (showLockedRow) {
            item(key = "locked-row", contentType = "chat-chrome") {
                LockedChatsRow(
                    sessionUnlocked = lockedSessionUnlocked,
                    onClick = onOpenLockedChats,
                    modifier = listItemMotion(
                        index = if (showArchiveRow) 1 else 0,
                        animateAppearance = !morphWindow,
                        animatePlacement = !morphWindow,
                    ),
                )
            }
        }
        val searchBusy = searching && (searchLoading || searchLoadingMore)
        val searchHasRows =
            searchPeople.isNotEmpty() || searchChats.isNotEmpty() || searchMessages.isNotEmpty()
        if (!loading && paneIds.isEmpty() && secretRows.isEmpty() && error == null && !searchBusy && !searchHasRows && (searchError == null || !searching)) {
            item(key = "empty-state", contentType = "chat-chrome") {
                Box(
                    modifier = listItemMotion(
                        index = 0,
                        animateAppearance = !morphWindow,
                        animatePlacement = !morphWindow,
                    ),
                ) {
                FolderEmptyState(
                    archive = archive,
                    filtered = homeFolderId != null && !archive,
                    query = query,
                    selectingRecipient = selectingRecipient,
                    onShowAll = { onSelectFolder(null) },
                    onClearSearch = onClearSearch,
                )
                }
            }
        }
        itemsIndexed(
            items = secretRows,
            key = { _, row -> "secret-${row.id.value}" },
            contentType = { _, _ -> "secret-chat-row" },
        ) { index, row ->
            ChatRow(
                chat = row,
                selected = false,
                savedMessages = false,
                mediaRepository = mediaRepository,
                showAvatar = showAvatar,
                showReadStatus = showReadStatus,
                hidePhotoPreviews = hidePhotoPreviews,
                texts = texts,
                secretChat = true,
                onClick = { onOpenSecretChat(row.id) },
                onAvatarClick = { onOpenSecretChat(row.id) },
                modifier = chatListItemMotion(
                    index = (if (showArchiveRow) 1 else 0) +
                        (if (showLockedRow) 1 else 0) + index,
                ),
            )
        }
        itemsIndexed(
            items = paneIds,
            key = { _, id -> id },
            contentType = { _, _ -> "chat-row" },
        ) { index, id ->
            val chat = chats.chat(id) ?: return@itemsIndexed
            val effectivePinned = folderPinnedIds?.contains(chat.id.value) ?: chat.pinned
            ArchiveSwipeRow(
                archived = chat.archived,
                action = swipeAction,
                pinned = effectivePinned,
                enabled = !selectingRecipient && !searching &&
                    !(swipeAction == ChatSwipeAction.Archive && chat.archived && doNotUnarchiveBySwipe),
                onSwipe = {
                    when (swipeAction) {
                        ChatSwipeAction.Archive -> onSetArchived(chat.id, !chat.archived)
                        ChatSwipeAction.Read -> onMarkRead(chat.id)
                        ChatSwipeAction.Pin -> (onSwipePin ?: onSetPinned)?.invoke(chat.id, !effectivePinned)
                        ChatSwipeAction.Reply ->
                            (onSwipeReply ?: { id, _ -> onOpenChat(id) })
                                .invoke(chat.id, chat.lastMessageId)
                    }
                },
                modifier = chatListItemMotion(index = leading + index),
            ) {
            ChatListItem(
                chat = chat,
                selected = id == selectedChatId,
                selectingRecipient = selectingRecipient,
                recipientSelected = id in recipientIds,
                recipientSelectionEnabled = recipientSelectionEnabled,
                canSelectRecipient = true,
                onToggleRecipient = onToggleRecipient,
                savedMessages = chat.id == selfPeerId,
                mediaRepository = mediaRepository,
                showAvatar = showAvatar,
                showReadStatus = showReadStatus,
                hidePhotoPreviews = hidePhotoPreviews,
                openAvatarsInProfile = openAvatarsInProfile,
                texts = texts,
                rowMenuOpen = rowMenuId == id,
                onOpenChat = onOpenChat,
                onChatPress = onChatPress,
                onOpenAvatar = onOpenAvatar,
                onRowMenu = onRowMenu,
                onDismissRowMenu = onDismissRowMenu,
                onMarkRead = onMarkRead,
                onMarkUnread = onMarkUnread,
                onSetArchived = onSetArchived,
                onSetPinned = onSetPinned,
                pinnedOverride = folderPinnedIds?.contains(chat.id.value),
                onSetMuted = onSetMuted,
                folderTag = folderTags[chat.id.value],
                markReadLabel = markReadLabel,
                markUnreadLabel = markUnreadLabel,
                previewLabel = previewLabel,
                onPreviewChat = onPreviewChat,
                addToHomeLabel = addToHomeLabel,
                // A locked chat never gets a home-screen shortcut: the
                // launcher would keep naming it outside the vault.
                onAddToHomeScreen = onAddToHomeScreen?.takeUnless {
                    chat.id.value in lockedIds
                },
                locked = chat.id.value in lockedIds,
                lockChatLabel = lockChatLabel,
                removeLockLabel = removeLockLabel,
                onToggleChatLock = onToggleChatLock,
                deleteLabel =
                    when (deleteChatKind(chat, selfPeerId)) {
                        DeleteChatKind.Channel -> leaveChannelLabel
                        DeleteChatKind.Supergroup -> leaveGroupLabel
                        DeleteChatKind.Saved, DeleteChatKind.User, DeleteChatKind.Bot,
                        DeleteChatKind.BasicGroup ->
                            deleteChatLabel

                    },
                onDeleteChat = onDeleteChat?.let { delete -> { delete(chat) } },
                modifier = Modifier,
            )
            }
        }
        if (!searching && !loading && hasMore && error == null) {
            item(key = "load-more-chats", contentType = "chat-chrome") {
                TextButton(
                    onClick = onLoadMore,
                    enabled = !loadingMore,
                    // Reached by scrolling: no stagger delay.
                    modifier = listItemMotion(
                        index = 0,
                        animateAppearance = !morphWindow,
                        animatePlacement = !morphWindow,
                    ).fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.chats_load_more))
                }
            }
        }
        globalSearchSections(
            morphWindow = morphWindow,
            query = query,
            localCount = paneIds.size,
            people = searchPeople,
            foundChats = searchChats,
            messages = searchMessages,
            listedChats = listedChats.ifEmpty { chats.items() },
            searchLoading = searchLoading,
            searchLoadingMore = searchLoadingMore,
            searchError = searchError,
            retryLabel = searchRetryLabel,
            peopleLabel = searchPeopleLabel,
            chatsLabel = searchChatsLabel,
            messagesLabel = searchMessagesLabel,
            selectedChatId = selectedChatId,
            selfPeerId = selfPeerId,
            selectingRecipient = selectingRecipient,
            recipientIds = recipientIds,
            recipientSelectionEnabled = recipientSelectionEnabled,
            canSelectRecipient = canSelectRecipient,
            onToggleRecipient = onToggleRecipient,
            showAvatar = showAvatar,
            showReadStatus = showReadStatus,
            hidePhotoPreviews = hidePhotoPreviews,
            openAvatarsInProfile = openAvatarsInProfile,
            texts = texts,
            mediaRepository = mediaRepository,
            onOpenChat = onOpenChat,
            onOpenAvatar = onOpenAvatar,
            onOpenMessage = onOpenSearchMessage,
            onRetrySearch = onRetrySearch,
            searchFilter = searchFilter,
            onSearchFilterChanged = onSearchFilterChanged,
        )
    }
}

@Composable
internal fun ChatListItem(
    chat: Chat,
    selected: Boolean,
    selectingRecipient: Boolean = false,
    recipientSelected: Boolean = false,
    recipientSelectionEnabled: Boolean = true,
    canSelectRecipient: Boolean = true,
    onToggleRecipient: (Long) -> Unit = {},
    savedMessages: Boolean,
    mediaRepository: MediaRepository?,
    showAvatar: Boolean,
    showReadStatus: Boolean,
    hidePhotoPreviews: Boolean = false,
    openAvatarsInProfile: Boolean,
    texts: ChatListTexts,
    rowMenuOpen: Boolean,
    onOpenChat: (PeerId) -> Unit,
    onOpenAvatar: (PeerId) -> Unit,
    onRowMenu: (Chat) -> Unit,
    onDismissRowMenu: () -> Unit,
    onMarkRead: (PeerId) -> Unit,
    onMarkUnread: (PeerId) -> Unit,
    markReadLabel: String,
    markUnreadLabel: String,
    previewLabel: String = "",
    onPreviewChat: (Chat) -> Unit = {},
    locked: Boolean = false,
    lockChatLabel: String = "",
    removeLockLabel: String = "",
    onToggleChatLock: (Chat) -> Unit = {},
    modifier: Modifier = Modifier,
    onChatPress: ((PeerId, Boolean) -> Unit)? = null,
    addToHomeLabel: String = "",
    onAddToHomeScreen: ((Chat) -> Unit)? = null,
    onSetArchived: (PeerId, Boolean) -> Unit = { _, _ -> },
    onSetPinned: ((PeerId, Boolean) -> Unit)? = null,
    pinnedOverride: Boolean? = null,
    onSetMuted: ((PeerId, Boolean) -> Unit)? = null,
    folderTag: Pair<String, Int?>? = null,
    deleteLabel: String = "",
    onDeleteChat: (() -> Unit)? = null,
) {
    RecompositionProbe("ChatListItem", chat.id.value)
    val latestChat = rememberUpdatedState(chat)
    val onOpenThisChat =
        remember(onOpenChat, chat.id) {
            { onOpenChat(latestChat.value.id) }
        }
    val onOpenThisAvatar =
        remember(onOpenAvatar, chat.id, openAvatarsInProfile) {
            avatarTapHandler(
                openProfileOnAvatarTap = openAvatarsInProfile,
                onOpenProfile = { onOpenAvatar(latestChat.value.id) },
            )
        }
    val onThisRowMenu =
        remember(onRowMenu, chat.id) {
            { onRowMenu(latestChat.value) }
        }
    val onToggleThisRecipient =
        remember(onToggleRecipient, chat.id) {
            { onToggleRecipient(latestChat.value.id.value) }
        }
    val pressHandler =
        remember(onChatPress, chat.id, selectingRecipient) {
            val press = onChatPress
            if (press == null || selectingRecipient) {
                null
            } else {
                { pressed: Boolean -> press(latestChat.value.id, pressed) }
            }
        }
    val recipientSelectable = recipientSelectionEnabled && canSelectRecipient
    Box {
        ChatRow(
            chat = chat,
            selected = if (selectingRecipient) recipientSelected else selected,
            selectingRecipient = selectingRecipient,
            recipientSelectable = recipientSelectable,
            savedMessages = savedMessages,
            mediaRepository = mediaRepository,
            showAvatar = showAvatar,
            showReadStatus = showReadStatus,
            hidePhotoPreviews = hidePhotoPreviews,
            texts = texts,
            onClick = if (selectingRecipient) onToggleThisRecipient else onOpenThisChat,
            onAvatarClick = if (selectingRecipient) null else onOpenThisAvatar,
            modifier = modifier,
            onLongClick = if (selectingRecipient) null else onThisRowMenu,
            onPress = pressHandler,
            folderTagLabel = folderTag?.first,
            folderTagColor = folderTag?.second,
        )
        if (!selectingRecipient) {
            AppMenuPopup(
                expanded = rowMenuOpen,
                onDismiss = onDismissRowMenu,
                scrim = true,
            ) {
                ChatRowMenu(
                    unread = chat.unreadCount > 0 || chat.unreadMark,
                    archived = chat.archived,
                    markReadLabel = markReadLabel,
                    markUnreadLabel = markUnreadLabel,
                    previewLabel = previewLabel,
                    onPreview = {
                        onDismissRowMenu()
                        onPreviewChat(chat)
                    },
                    archiveLabel = stringResource(R.string.chats_archive_action),
                    unarchiveLabel = stringResource(R.string.chats_unarchive_action),
                    onMarkRead = {
                        onDismissRowMenu()
                        onMarkRead(chat.id)
                    },
                    onMarkUnread = {
                        onDismissRowMenu()
                        onMarkUnread(chat.id)
                    },
                    addToHomeLabel = addToHomeLabel,
                    onAddToHomeScreen = onAddToHomeScreen?.let { add ->
                        {
                            onDismissRowMenu()
                            add(chat)
                        }
                    },
                    onSetArchived = { archived ->
                        onDismissRowMenu()
                        onSetArchived(chat.id, archived)
                    },
                    pinned = pinnedOverride ?: chat.pinned,
                    pinLabel = stringResource(R.string.chats_pin_action),
                    unpinLabel = stringResource(R.string.chats_unpin_action),
                    onSetPinned = onSetPinned?.let { setPinned ->
                        { pinned ->
                            onDismissRowMenu()
                            setPinned(chat.id, pinned)
                        }
                    },
                    muted = chat.muted,
                    muteLabel = stringResource(R.string.chats_mute_action),
                    unmuteLabel = stringResource(R.string.chats_unmute_action),
                    onSetMuted = onSetMuted?.let { setMuted ->
                        { muted ->
                            onDismissRowMenu()
                            setMuted(chat.id, muted)
                        }
                    },
                    locked = locked,
                    lockChatLabel = lockChatLabel,
                    removeLockLabel = removeLockLabel,
                    onToggleLock = {
                        onDismissRowMenu()
                        onToggleChatLock(chat)
                    },
                    deleteLabel = deleteLabel,
                    onDeleteChat = onDeleteChat?.let { delete ->
                        {
                            onDismissRowMenu()
                            delete()
                        }
                    },
                )
            }
        }
    }
}

/**
 * Swipe a chat row to archive it, or to unarchive an archived row. The swipe
 * never dismisses locally; the row moves when the confirmed move is echoed
 * into the list state, and stays put when the server rejects it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArchiveSwipeRow(
    archived: Boolean,
    action: ChatSwipeAction = ChatSwipeAction.Archive,
    pinned: Boolean = false,
    enabled: Boolean,
    onSwipe: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        Box(modifier = modifier) {
            content()
        }
        return
    }
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) onSwipe()
            false
        },
    )
    // The background must not exist at rest: composed unconditionally, its
    // icon and label show on the resting row wherever the foreground does
    // not cover them. Compose it only while the row is actually offset.
    val swiping by remember {
        derivedStateOf {
            runCatching { dismissState.requireOffset() }.getOrDefault(0f) != 0f
        }
    }
    SwipeToDismissBox(
        modifier = modifier,
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        backgroundContent = {
            if (swiping) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = when (action) {
                            ChatSwipeAction.Archive ->
                                if (archived) Icons.Outlined.Unarchive else Icons.Outlined.Inventory2
                            ChatSwipeAction.Read -> Icons.Outlined.MarkChatRead
                            ChatSwipeAction.Pin -> Icons.Outlined.PushPin
                            ChatSwipeAction.Reply -> Icons.AutoMirrored.Outlined.Reply
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        text = stringResource(
                            when (action) {
                                ChatSwipeAction.Archive ->
                                    if (archived) {
                                        R.string.chats_unarchive_action
                                    } else {
                                        R.string.chats_archive_action
                                    }
                                ChatSwipeAction.Read -> R.string.chats_swipe_read_action
                                ChatSwipeAction.Pin ->
                                    if (pinned) R.string.chats_unpin_action else R.string.chats_pin_action
                                ChatSwipeAction.Reply -> R.string.chats_swipe_reply_action
                            },
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        },
        content = {
            // ChatRow is transparent unless selected; keep the sliding
            // foreground opaque so the reveal stays a strip at the edge.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface),
            ) {
                content()
            }
        },
    )
}
