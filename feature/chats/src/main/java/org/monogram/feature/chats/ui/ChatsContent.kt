package org.monogram.feature.chats.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MarkChatRead
import androidx.compose.material.icons.outlined.MarkChatUnread
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.arkivanov.essenty.backhandler.BackCallback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.monogram.core.common.AppLog
import org.monogram.core.common.ChatLock
import org.monogram.core.common.Outcome
import org.monogram.core.common.PerfLog
import org.monogram.core.common.home.ChatHomeShortcut
import org.monogram.core.common.home.HomeShortcutChat
import org.monogram.core.models.ARCHIVE_FOLDER_ID
import org.monogram.core.models.Chat
import org.monogram.core.models.Folder
import org.monogram.core.models.PeerId
import org.monogram.core.models.Profile
import org.monogram.core.models.isHiddenInternalChat
import org.monogram.core.models.peerAvatarCacheKey
import org.monogram.core.ui.AppearanceSettings
import org.monogram.core.ui.ExpressiveDefaults
import org.monogram.core.ui.FolderIcon
import org.monogram.core.ui.FolderIconSettings
import org.monogram.core.ui.collectWhenActive
import org.monogram.core.ui.components.AppModalSheet
import org.monogram.core.ui.components.AppStatusBanner
import org.monogram.core.ui.components.AppSyncStatus
import org.monogram.core.ui.components.ChatListSkeleton
import org.monogram.core.ui.components.FolderChipItem
import org.monogram.core.ui.components.FolderChipRow
import org.monogram.core.ui.components.FolderChips
import org.monogram.core.ui.components.FolderFloatingTabBar
import org.monogram.core.ui.components.SearchField
import org.monogram.core.ui.components.UnreadCountRow
import org.monogram.core.ui.components.isPeerOnline
import org.monogram.core.ui.media.MediaPlaybackHolder
import org.monogram.core.ui.media.showsMiniPlayer
import org.monogram.core.ui.menu.AppMenuGroup
import org.monogram.core.ui.menu.AppMenuItem
import org.monogram.core.ui.menu.AppMenuPopup
import org.monogram.core.ui.menu.AppMenuSurface
import org.monogram.core.ui.perf.RecompositionProbe
import org.monogram.core.ui.perf.perfSpan
import org.monogram.core.ui.rememberCacheGeneration
import org.monogram.core.ui.rememberEnsuredFile
import org.monogram.core.ui.rememberStrippedPreview
import org.monogram.feature.chats.ChatsComponent
import org.monogram.feature.chats.FolderBadgeCounter
import org.monogram.feature.chats.FolderListScroll
import org.monogram.feature.chats.R
import org.monogram.feature.chats.archivePreviewTitles
import org.monogram.feature.chats.clampFolderScroll
import org.monogram.feature.chats.defaultFolderId
import org.monogram.feature.chats.folderChipItems
import org.monogram.feature.chats.folderScrollKey
import org.monogram.feature.chats.folderUnreadBadge
import org.monogram.feature.chats.matchesSearchQuery
import org.monogram.feature.chats.onFolderChipClick
import org.monogram.feature.chats.showsFolderChipRow
import org.monogram.feature.chats.usesCompactFolderPill
import org.monogram.feature.chats.unreadChatIds
import org.monogram.feature.chats.visibleChats
import org.monogram.network.bridge.ConnectionStatus
import org.monogram.network.http.MediaPriority
import org.monogram.network.http.MediaRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsContent(
    component: ChatsComponent,
    folders: List<Folder> = emptyList(),
    modifier: Modifier = Modifier,
    selectedChatId: Long? = null,
    listActive: Boolean = true,
    selectingRecipient: Boolean = false,
    onCancelSelection: () -> Unit = {},
    recipientIds: Set<Long> = emptySet(),
    recipientSelectionEnabled: Boolean = true,
    canSelectRecipient: (Chat) -> Boolean = { true },
    onToggleRecipient: (Long) -> Unit = {},
    selectionBottomBar: @Composable () -> Unit = {},
) {
    val state = collectWhenActive(component.state, listActive)
    val folderSnapshot =
        remember(folders) {
            folders.map { folder ->
                folder.copy(
                    chatIds = folder.chatIds.toList(),
                    pinnedChatIds = folder.pinnedChatIds.toList(),
                    excludeChatIds = folder.excludeChatIds.toList(),
                )
            }
        }
    if (listActive && !selectingRecipient) {
        LifecycleStartEffect(component) {
            component.setFolderBadgeListVisible(true)
            onStopOrDispose { component.setFolderBadgeListVisible(false) }
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(component, lifecycle, folderSnapshot, listActive, selectingRecipient) {
        if (listActive && !selectingRecipient) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                component.onFolderBadgeFiltersChanged(folderSnapshot)
            }
        }
    }
    val applicationContext = LocalContext.current.applicationContext
    LaunchedEffect(component, applicationContext, lifecycle, listActive, selectingRecipient) {
        if (listActive && !selectingRecipient) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                component.observeConnectionStatus(applicationContext)
            }
        }
    }
    val startupDraws = remember(component) { BooleanArray(2) }
    var proxyStatus by remember { mutableStateOf(component.proxyConnectionStatus()) }
    LaunchedEffect(component, lifecycle, listActive) {
        if (!listActive) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                proxyStatus = component.proxyConnectionStatus()
                delay(750)
            }
        }
    }
    val appearance by AppearanceSettings.state.collectAsStateWithLifecycle()
    val cancelSelection by rememberUpdatedState(onCancelSelection)
    DisposableEffect(component, selectingRecipient, listActive) {
        val callback =
            BackCallback(isEnabled = selectingRecipient && listActive) { cancelSelection() }
        component.backHandler.register(callback)
        onDispose { component.backHandler.unregister(callback) }
    }
    var selectedFolderId by rememberSaveable { mutableStateOf<Int?>(null) }
    // The list opens on the first folder; a tap or the archive outranks that default.
    var folderChoiceMade by rememberSaveable { mutableStateOf(false) }
    val defaultFolder =
        remember(folders, appearance.showAllChats) {
            defaultFolderId(
                folders,
                appearance.showAllChats,
            )
        }
    var archiveOpen by rememberSaveable { mutableStateOf(false) }
    var contactsOpen by rememberSaveable { mutableStateOf(false) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var folderMenu by remember { mutableStateOf<FolderChipItem?>(null) }
    var folderIconPicker by remember { mutableStateOf<FolderChipItem?>(null) }
    var rowMenu by remember { mutableStateOf<Chat?>(null) }
    remember(applicationContext) { ChatLock.install(applicationContext) }
    remember(applicationContext) { FolderIconSettings.install(applicationContext) }
    val folderIconRevision by FolderIconSettings.revision.collectAsStateWithLifecycle()
    val chatLock by ChatLock.state.collectAsStateWithLifecycle()
    val hiddenLockedIds = if (chatLock.sessionUnlocked) emptySet() else chatLock.lockedIds
    var lockAuthOpen by remember { mutableStateOf(false) }
    var lockSetupChat by remember { mutableStateOf<Chat?>(null) }
    var archiveConfirmChat by remember { mutableStateOf<Chat?>(null) }
    val toggleChatLock: (Chat) -> Unit = { chat ->
        when {
            chat.id.value in chatLock.lockedIds -> ChatLock.removeLock(chat.id.value)
            chatLock.hasPassword -> ChatLock.lockChat(chat.id.value)
            else -> lockSetupChat = chat
        }
    }
    val toggleChatLockState = rememberUpdatedState(toggleChatLock)
    val stableToggleChatLock: (Chat) -> Unit = remember { { chat -> toggleChatLockState.value(chat) } }
    val openLockedChatsState = rememberUpdatedState {
        if (chatLock.sessionUnlocked) ChatLock.relock() else lockAuthOpen = true
    }
    val stableOpenLockedChats: () -> Unit = remember { { openLockedChatsState.value() } }
    var searchFocusRequest by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    val archiveListState = rememberLazyListState()
    var primaryListState by remember { mutableStateOf<LazyListState?>(null) }
    var folderMoving by remember { mutableStateOf(false) }
    val searchFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val texts = chatListTexts()
    LaunchedEffect(selectingRecipient) {
        if (selectingRecipient) {
            folderMenu = null
            rowMenu = null
            component.onDismissPreview()
        }
    }
    var folderScroll by rememberSaveable(stateSaver = FolderScrollSaver) {
        mutableStateOf(emptyMap<Int, FolderListScroll>())
    }
    val homeFolderId = selectedFolderId.takeUnless { it == ARCHIVE_FOLDER_ID }
    val viewingArchive = archiveOpen || selectedFolderId == ARCHIVE_FOLDER_ID
    val selectFolder: (Int?) -> Unit = { id ->
        val activeList = primaryListState ?: listState
        val next =
            onFolderChipClick(
                selectedId = homeFolderId,
                tappedId = id,
                currentScroll =
                    FolderListScroll(
                        index = activeList.firstVisibleItemIndex,
                        offset = activeList.firstVisibleItemScrollOffset,
                    ),
                saved = folderScroll,
            )
        folderScroll = next.saved
        selectedFolderId = next.selectedId
        folderChoiceMade = true
        if (next.scrollToTop) {
            scope.launch { (primaryListState ?: listState).animateScrollToItem(0) }
        }
    }
    val selectFolderState = rememberUpdatedState(selectFolder)
    val stableSelectFolder: (Int?) -> Unit = remember { { id -> selectFolderState.value(id) } }
    val openFoldersState = rememberUpdatedState(component::onOpenFolders)
    val stableOpenFolders: () -> Unit = remember { { openFoldersState.value() } }
    val chipLongPressState =
        rememberUpdatedState<(FolderChipItem) -> Unit>(
            newValue = { item -> folderMenu = item },
        )
    val stableChipLongPress: (FolderChipItem) -> Unit =
        remember {
            { item -> chipLongPressState.value(item) }
        }
    val loadMoreState = rememberUpdatedState(component::onLoadMore)
    val stableLoadMore: () -> Unit = remember { { loadMoreState.value() } }
    val retrySearchState = rememberUpdatedState(component::onRetrySearch)
    val stableRetrySearch: () -> Unit = remember { { retrySearchState.value() } }
    val openChatState = rememberUpdatedState(component::onChatClick)
    val stableOpenChat: (PeerId) -> Unit = remember { { id -> openChatState.value(id) } }
    val onChatPress =
        remember(component, listActive) {
            { id: PeerId, pressed: Boolean -> if (listActive || !pressed) component.onChatPress(id, pressed) }
        }
    val openSearchMessageState = rememberUpdatedState(component::onSearchMessageClick)
    val stableOpenSearchMessage: (org.monogram.core.models.Message) -> Unit =
        remember { { message -> openSearchMessageState.value(message) } }
    val openAvatarState = rememberUpdatedState(component::onPeerProfile)
    val stableOpenAvatar: (PeerId) -> Unit = remember { { id -> openAvatarState.value(id) } }
    val markReadState = rememberUpdatedState(component::onMarkRead)
    val stableMarkReadIds: (List<PeerId>) -> Unit = remember { { ids -> markReadState.value(ids) } }
    val stableMarkReadOne: (PeerId) -> Unit = remember { { id -> markReadState.value(listOf(id)) } }
    val markUnreadState =
        rememberUpdatedState<(PeerId) -> Unit>(
            newValue = { id -> component.onMarkUnread(id, true) },
        )
    val stableMarkUnread: (PeerId) -> Unit = remember { { id -> markUnreadState.value(id) } }
    val queryState = rememberUpdatedState(component::onQueryChanged)
    val stableQueryChanged: (String) -> Unit = remember { { value -> queryState.value(value) } }
    val stableDismissFolderMenu = remember { { folderMenu = null } }
    val stableDismissRowMenu = remember { { rowMenu = null } }
    val stableRowMenu: (Chat) -> Unit = remember { { chat -> rowMenu = chat } }
    val previewState = rememberUpdatedState(component::onPreviewChat)
    val stablePreview: (Chat) -> Unit = remember { { chat -> previewState.value(chat) } }
    val homeContext = LocalContext.current.applicationContext
    val selfIdState = rememberUpdatedState(state.self?.id?.value)
    val addToHomeState =
        rememberUpdatedState<(Chat) -> Unit> { chat ->
            if (ChatLock.isLocked(chat.id.value)) return@rememberUpdatedState
            val accountUserId = selfIdState.value ?: return@rememberUpdatedState
            val mediaRepository = component.mediaRepository
            scope.launch {
                val pinned = withContext(Dispatchers.IO) {
                    ChatHomeShortcut.requestPin(
                        homeContext,
                        HomeShortcutChat(
                            accountUserId = accountUserId,
                            chatId = chat.id.value,
                            title = chat.title,
                            unreadCount = chat.unreadCount,
                            avatarFile = if (chat.photoKnown && chat.photoCacheKey == null) {
                                null
                            } else {
                                mediaRepository?.cachedFile(
                                    peerAvatarCacheKey(chat.id, chat.photoCacheKey),
                                )
                            },
                        ),
                    )
                }
                if (!pinned) {
                    android.widget.Toast.makeText(
                        homeContext,
                        homeContext.getString(
                            R.string.chats_add_to_home_screen_unsupported,
                        ),
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
    val stableAddToHome: (Chat) -> Unit =
        remember { { chat -> addToHomeState.value(chat) } }
    // Keep pinned shortcut badges and widgets in step with the real chat data.
    // Keyed on what the home screen shows, so typing indicators do not churn it.
    val homeSyncSignature =
        remember(state.chats, chatLock.lockedIds) {
            state.chats.filter { it.id.value !in chatLock.lockedIds }.joinToString(";") {
                "${it.id.value}:${it.unreadCount}:${it.lastMessageDate}:${it.title}"
            }
        }
    LaunchedEffect(homeSyncSignature, state.self?.id, listActive, selectingRecipient) {
        if (!listActive || selectingRecipient) return@LaunchedEffect
        val accountUserId = state.self?.id?.value ?: return@LaunchedEffect
        if (state.chats.isEmpty()) return@LaunchedEffect
        delay(600)
        val mediaRepository = component.mediaRepository
        withContext(Dispatchers.IO) {
            ChatHomeShortcut.refreshPinned(
                homeContext,
                state.chats.filter { !ChatLock.isLocked(it.id.value) }.map { chat ->
                    HomeShortcutChat(
                        accountUserId = accountUserId,
                        chatId = chat.id.value,
                        title = chat.title,
                        unreadCount = chat.unreadCount,
                        avatarFile = if (chat.photoKnown && chat.photoCacheKey == null) {
                            null
                        } else {
                            mediaRepository?.cachedFile(
                                peerAvatarCacheKey(chat.id, chat.photoCacheKey),
                            )
                        },
                    )
                },
            )
            ChatHomeShortcut.requestWidgetRefresh(homeContext)
        }
    }
    val markFolderReadState =
        rememberUpdatedState<(List<PeerId>) -> Unit> { ids ->
            folderMenu = null
            markReadState.value(ids)
        }
    val stableMarkFolderRead: (List<PeerId>) -> Unit =
        remember { { ids -> markFolderReadState.value(ids) } }
    val editFoldersState =
        rememberUpdatedState {
            folderMenu = null
            openFoldersState.value()
        }
    val stableEditFolders: () -> Unit = remember { { editFoldersState.value() } }
    val changeFolderIconState =
        rememberUpdatedState<(FolderChipItem) -> Unit> { item ->
            folderMenu = null
            folderIconPicker = item
        }
    val stableChangeFolderIcon: (FolderChipItem) -> Unit =
        remember { { item -> changeFolderIconState.value(item) } }
    val activeFolder = folders.firstOrNull { !viewingArchive && it.id == homeFolderId }
    LaunchedEffect(homeFolderId, viewingArchive, activeFolder) {
        if (!viewingArchive && homeFolderId != null && activeFolder == null) return@LaunchedEffect
        component.onFolderSelected(
            if (viewingArchive) ARCHIVE_FOLDER_ID else homeFolderId,
            activeFolder,
        )
    }
    // Folders arrive after the first frame; a selected folder that vanished also lands here.
    LaunchedEffect(defaultFolder, folders, archiveOpen, appearance.showAllChats) {
        if (archiveOpen) return@LaunchedEffect
        val current = selectedFolderId
        val missing =
            (current != null && current != ARCHIVE_FOLDER_ID && folders.isNotEmpty() && folders.none { it.id == current }) ||
                (current == null && !appearance.showAllChats && defaultFolder != null)
        if (missing) {
            selectedFolderId = defaultFolder
            folderChoiceMade = defaultFolder != null
        }
        if ((current == null || missing) && !folderChoiceMade && defaultFolder != null) {
            selectedFolderId = defaultFolder
        }
    }
    val closeArchive = {
        searchOpen = false
        component.onQueryChanged("")
        archiveOpen = false
        if (selectedFolderId == ARCHIVE_FOLDER_ID) selectedFolderId = null
    }
    val openArchive = {
        searchOpen = false
        component.onQueryChanged("")
        archiveOpen = true
        folderChoiceMade = true
    }
    val openArchiveState = rememberUpdatedState(openArchive)
    val stableOpenArchive: () -> Unit = remember { { openArchiveState.value() } }
    DisposableEffect(component, viewingArchive) {
        val callback =
            BackCallback(isEnabled = viewingArchive) {
                searchOpen = false
                component.onQueryChanged("")
                archiveOpen = false
                if (selectedFolderId == ARCHIVE_FOLDER_ID) selectedFolderId = null
            }
        component.backHandler.register(callback)
        onDispose { component.backHandler.unregister(callback) }
    }

    LaunchedEffect(searchFocusRequest) {
        if (searchFocusRequest <= 0) return@LaunchedEffect
        // Wait for the search field to enter the composition before focusing it.
        repeat(2) { withFrameNanos { } }
        runCatching { searchFocus.requestFocus() }.onFailure {
            AppLog.warn(
                "chats",
                "search focus unavailable",
            )
        }
    }

    val allChatsLabel = stringResource(R.string.chats_folder_all)
    val archiveLabel = stringResource(R.string.chats_folder_archive)
    val brandLabel = stringResource(R.string.chats_brand)
    // Account display name from the raw first/last name only, never the profile
    // title or username; the brand label stands until a real name loads.
    val accountName = state.self?.let { self ->
        listOfNotNull(self.firstName, self.lastName)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" ")
            .takeIf { it.isNotEmpty() }
    }
    val selfOnline = isPeerOnline(state.self?.status, null)
    val selfPeerId = state.self?.id
    val openAvatarsInProfile = appearance.openProfileOnAvatarTap
    val showChatAvatars = appearance.showChatAvatars
    val showReadStatus = appearance.showReadStatus
    val hidePhotoPreviews = appearance.hidePhotoPreviews
    val showMutedCounter = appearance.showMutedCounter
    val markReadLabel = stringResource(R.string.chats_mark_read)
    val markAllReadLabel = stringResource(R.string.chats_mark_all_read)
    val markUnreadLabel = stringResource(R.string.chats_mark_unread)
    val previewLabel = stringResource(R.string.chats_preview_action)
    val addToHomeLabel = stringResource(R.string.chats_add_to_home_screen)
    val lockChatLabel = stringResource(R.string.chats_lock_chat)
    val removeLockLabel = stringResource(R.string.chats_remove_lock)
    val manageFoldersLabel = stringResource(R.string.chats_folder_manage)
    val changeFolderIconLabel = stringResource(R.string.chats_folder_icon_change)
    val searchPeopleLabel = stringResource(R.string.chats_search_people)
    val searchGlobalChatsLabel = stringResource(R.string.chats_search_global_chats)
    val searchMessagesLabel = stringResource(R.string.chats_search_messages)
    val searchRetryLabel = stringResource(R.string.chats_search_retry)
    val foldersAtBottom = appearance.foldersAtBottom
    val showAllChats = appearance.showAllChats
    val folderActivation = state.folderActivation?.takeIf { it.folderId == homeFolderId }
    val folderRows =
        remember(state.chats, folderActivation?.cachedMembers, hiddenLockedIds) {
            val cached = folderActivation?.cachedMembers.orEmpty()
            val rows =
                if (cached.isEmpty()) state.chats else (state.chats + cached).distinctBy { it.id }
            rows.withoutLocked(hiddenLockedIds)
        }
    val knownChatRows =
        remember(folderRows, state.cachedBadgeRows, state.folderBadgeCatalogRows, hiddenLockedIds) {
            (folderRows + state.cachedBadgeRows + state.folderBadgeCatalogRows)
                .distinctBy { it.id }
                .withoutLocked(hiddenLockedIds)
        }
    // Every archive action (swipe and long-press menu, both panes) funnels
    // through here: archiving asks first, unarchiving runs at once. Nothing
    // is sent to the store until the dialog is confirmed, so cancelling
    // leaves the chat untouched and the swiped row settles back.
    val setArchivedState =
        rememberUpdatedState<(PeerId, Boolean) -> Unit> { chatId, archived ->
            if (archived) {
                archiveConfirmChat =
                    knownChatRows.firstOrNull { it.id == chatId }
                        ?: Chat(id = chatId, title = "")
            } else {
                component.onSetArchived(chatId, false)
            }
        }
    val stableSetArchived: (PeerId, Boolean) -> Unit =
        remember { { chatId, archived -> setArchivedState.value(chatId, archived) } }
    val folderBadgeCounter = remember(component) { FolderBadgeCounter() }
    val badgeSourceRows =
        if (state.folderBadgeCatalogComplete == true) {
            state.folderBadgeCatalogRows.withoutLocked(hiddenLockedIds)
        } else {
            knownChatRows
        }
    val badges =
        remember(badgeSourceRows, state.folderBadgeCatalogComplete, folderSnapshot, hiddenLockedIds) {
            perfSpan("chips") {
                val startedAt = if (PerfLog.isEnabled()) PerfLog.nowMs() else null
                val badges = folderBadgeCounter.update(badgeSourceRows, folderSnapshot)
                if (startedAt != null) {
                    PerfLog.mark(
                        "chats:folder_badges",
                        PerfLog.nowMs() - startedAt,
                        "rows=${badgeSourceRows.size} folders=${badges.size} complete=${state.folderBadgeCatalogComplete}",
                    )
                }
                badges
            }
        }
    // Folder icons are a local per-account choice; until the account is known every
    // folder shows the default and the change-icon entry stays hidden.
    val accountUserId = state.self?.id?.value
    val folderIcons =
        remember(folderIconRevision, accountUserId) {
            accountUserId?.let { FolderIconSettings.iconsFor(it) } ?: emptyMap()
        }
    val chipItems =
        remember(badges, folderSnapshot, showMutedCounter, allChatsLabel, showAllChats, folderIcons) {
            FolderChips(
                folderChipItems(badges, folderSnapshot, allChatsLabel, showMutedCounter, showAllChats, folderIcons),
            )
        }
    val showFolderChips = remember(chipItems) { showsFolderChipRow(chipItems.items) }
    val chipFolderIds = remember(chipItems) { chipItems.items.map { it.id } }
    val allChats = remember { ChatListSnapshot() }
    val shownChats = remember { ChatListSnapshot() }
    val archivedChats = remember { ChatListSnapshot() }
    remember(knownChatRows) { allChats.replace(knownChatRows) }
    val visibleRows =
        remember(folderRows, folders, homeFolderId) {
            visibleChats(folderRows, folders, homeFolderId)
        }
    val filteredRows =
        remember(visibleRows, state.query) {
            perfSpan("shownChats") { filterChats(visibleRows, state.query) }
        }
    remember(filteredRows) { shownChats.replace(filteredRows) }
    val archivedSlice =
        remember(state.chats, hiddenLockedIds) {
            perfSpan("archiveSlice") {
                visibleChats(state.chats, emptyList(), ARCHIVE_FOLDER_ID)
                    .withoutLocked(hiddenLockedIds)
            }
        }
    val filteredArchiveRows =
        remember(archivedSlice, state.query) {
            perfSpan("archivedChats") { filterChats(archivedSlice, state.query) }
        }
    remember(filteredArchiveRows) { archivedChats.replace(filteredArchiveRows) }
    val archivedPreview =
        remember(archivedSlice) {
            folderUnreadBadge(archivedSlice)
        }
    val archivedTitles =
        remember(archivedSlice, texts.untitled) {
            archivePreviewTitles(
                chats = archivedSlice,
                untitledLabel = texts.untitled,
            )
        }
    // Counted for visibility only: the header never prints totals.
    val archivedCount = archivedSlice.size
    val visibleSearchPeople =
        remember(state.searchPeople, hiddenLockedIds) {
            state.searchPeople.filter { it.id.value !in hiddenLockedIds }
        }
    val visibleSearchChats =
        remember(state.searchChats, hiddenLockedIds) {
            state.searchChats.filter { it.id.value !in hiddenLockedIds }
        }
    val visibleSearchMessages =
        remember(state.searchMessages, hiddenLockedIds) {
            state.searchMessages.filter { it.id.chatId.value !in hiddenLockedIds }
        }
    val visibleListedChats =
        remember(state.chats, hiddenLockedIds) { state.chats.withoutLocked(hiddenLockedIds) }
    // Relocking with a preview sheet open closes it instead of leaving
    // locked history on screen.
    LaunchedEffect(chatLock.sessionUnlocked, state.preview?.chat?.id) {
        val previewChatId = state.preview?.chat?.id?.value
        if (previewChatId != null && ChatLock.blocksOpen(previewChatId)) {
            component.onDismissPreview()
        }
    }
    val layoutDirection = LocalLayoutDirection.current

    AnimatedContent(
        targetState = viewingArchive,
        modifier = modifier.fillMaxSize(),
        transitionSpec = {
            val dir = if (layoutDirection == LayoutDirection.Ltr) 1 else -1
            if (targetState) {
                slideInHorizontally { it * dir } togetherWith slideOutHorizontally { -it / 4 * dir }
            } else {
                slideInHorizontally { -it / 4 * dir } togetherWith slideOutHorizontally { it * dir }
            }
        },
        label = "archive-screen",
    ) { archive ->
        RecompositionProbe(if (archive) "ChatsPaneArchive" else "ChatsPaneHome")
        val paneChats = if (archive) archivedChats else shownChats
        val paneListState = if (archive) archiveListState else (primaryListState ?: listState)
        val paneEmpty = paneChats.isEmpty
        val measuredModifier =
            if (PerfLog.isEnabled() && listActive && !selectingRecipient) {
                Modifier.drawWithContent {
                    drawContent()
                    if (!paneEmpty && !startupDraws[0]) {
                        startupDraws[0] = true
                        PerfLog.event("startup:chats_draw")
                    }
                    if (!startupDraws[1] && !paneEmpty && !state.fromCache && !state.loading && !state.syncing && state.error == null) {
                        startupDraws[1] = true
                        PerfLog.event("startup:chats_settled_draw")
                    }
                }
            } else {
                Modifier
            }
        val atTop by remember(paneListState) {
            derivedStateOf {
                paneListState.firstVisibleItemIndex == 0 && paneListState.firstVisibleItemScrollOffset <= AtTopTolerance
            }
        }
        val unreadChats = paneChats.unmutedUnread
        val overlayTitle =
            when (state.connectionStatus) {
                ConnectionStatus.Idle, ConnectionStatus.Connected -> null
                ConnectionStatus.WaitingForNetwork -> stringResource(R.string.chats_waiting_network)
                ConnectionStatus.Connecting -> stringResource(org.monogram.core.ui.R.string.status_connecting)
                ConnectionStatus.Updating -> stringResource(org.monogram.core.ui.R.string.status_syncing)
                ConnectionStatus.ConnectingToProxy -> stringResource(R.string.chats_connecting_to_proxy)
            }
        val subtitle =
            if (overlayTitle == null && unreadChats > 0) {
                pluralStringResource(R.plurals.chats_unread_chats, unreadChats, unreadChats)
            } else {
                null
            }
        val canOpenProxyFromTitle =
            state.connectionStatus == ConnectionStatus.Connecting || state.connectionStatus == ConnectionStatus.ConnectingToProxy
        val folderTitle =
            when {
                archive -> archiveLabel
                homeFolderId == null -> allChatsLabel
                else -> folders.firstOrNull { it.id == homeFolderId }?.title ?: allChatsLabel
            }
        val markAllIds = remember(knownChatRows, archive) { unreadChatIds(knownChatRows, archive) }
        // The compose FAB floats above the mini-player and, when folders sit at
        // the bottom, above the floating tab bar (the same 72.dp reserves the
        // list padding uses for each).
        val fabContext = LocalContext.current
        val fabBottom by animateDpAsState(
            targetValue = 16.dp +
                (if (MediaPlaybackHolder.session(fabContext).showsMiniPlayer()) 72.dp else 0.dp) +
                (if (foldersAtBottom && showFolderChips) 72.dp else 0.dp),
            animationSpec = tween(220),
            label = "newMessageFabBottom",
        )

        Scaffold(
            modifier = measuredModifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.surface,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                if (selectingRecipient) {
                    androidx.compose.material3.TopAppBar(
                        title = {
                            Text(
                                text = stringResource(R.string.chats_share_recipient),
                                maxLines = 1,
                            )
                        },
                        navigationIcon = {
                            androidx.compose.material3.IconButton(onClick = onCancelSelection) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.chats_share_cancel),
                                )
                            }
                        },
                        actions = {
                            androidx.compose.material3.IconButton(
                                onClick = {
                                    searchOpen = !searchOpen
                                    if (searchOpen) searchFocusRequest += 1
                                },
                            ) {
                                Icon(
                                    imageVector = if (searchOpen) Icons.Outlined.Close else Icons.Outlined.Search,
                                    contentDescription =
                                        stringResource(
                                            if (searchOpen) R.string.chats_search_close else R.string.chats_search,
                                        ),
                                )
                            }
                        },
                    )
                } else {
                    val rawAccounts by component.accountMenuItems.collectAsStateWithLifecycle()
                    val fallbackResources = androidx.compose.ui.platform.LocalResources.current
                    val resolvedAccounts = remember(rawAccounts, state.self, fallbackResources) {
                        val self = state.self
                        rawAccounts.orEmpty().map { account ->
                            self
                                ?.takeIf {
                                    account.active && account.title ==
                                        fallbackResources.getString(
                                            R.string.chats_account_fallback,
                                            account.userId,
                                        ) && it.id.value == account.userId && it.title.isNotBlank()
                                }?.let { account.copy(title = it.title) } ?: account
                        }
                    }
                    ChatsTopBar(
                        atTop = atTop,
                        topTitle = if (archive) archiveLabel else accountName ?: brandLabel,
                        titleEmojiDocumentId = if (archive) null else state.self?.emojiStatusDocumentId,
                        folderTitle = folderTitle,
                        folderSubtitle = subtitle,
                        overlayTitle = overlayTitle,
                        overlayTitleAction = if (canOpenProxyFromTitle) component::onOpenProxy else null,
                        archive = archive,
                        selfTitle = state.self?.title ?: stringResource(R.string.chats_profile),
                        selfAvatar =
                            rememberSelfAvatar(
                                self = state.self,
                                mediaRepository = component.mediaRepository,
                            ),
                        selfPreview =
                            rememberStrippedPreview(
                                Triple(
                                    component.mediaRepository,
                                    state.self?.id,
                                    state.self?.avatarCacheKey,
                                ),
                            ) {
                                state.self?.id?.let {
                                    component.mediaRepository?.peerInlineThumbJpeg(
                                        it,
                                        state.self?.avatarCacheKey,
                                    )
                                }
                            },
                        selfOnline = selfOnline,
                        mediaRepository = component.mediaRepository,
                        searchOpen = searchOpen,
                        onBack = closeArchive,
                        onToggleSearch = { searchOpen = !searchOpen },
                        onOpenProfile = component::onOpenSelfProfile,
                        onOpenSettings = component::onOpenSettings,
                        onOpenProxy = component::onOpenProxy,
                        onMarkAllRead = { component.onMarkRead(markAllIds) },
                        searchLabel = stringResource(R.string.chats_search),
                        searchCloseLabel = stringResource(R.string.chats_search_close),
                        backLabel = stringResource(R.string.chats_back),
                        profileLabel = stringResource(R.string.chats_my_profile),
                        settingsLabel = stringResource(R.string.chats_settings),
                        markAllReadLabel = markAllReadLabel,
                        markAllReadEnabled = markAllIds.isNotEmpty(),
                        accountMenuItems = resolvedAccounts,
                        onSwitchAccount = component::switchAccount,
                        onAddAccount = component::addAccount,
                        accountMenuLabel = stringResource(R.string.chats_accounts),
                        addAccountLabel = stringResource(R.string.chats_add_account),
                        proxyStatus = proxyStatus,
                        proxyStatusLabel = stringResource(R.string.chats_proxy_status),
                    )
                }
            },
            bottomBar = {
                if (selectingRecipient) selectionBottomBar()
            },
        ) { inner ->
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(
                            top = inner.calculateTopPadding(),
                            bottom = inner.calculateBottomPadding(),
                        ),
            ) {
                AnimatedVisibility(
                    visible = searchOpen,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    SearchField(
                        query = state.query,
                        onQueryChanged = component::onQueryChanged,
                        placeholder = stringResource(R.string.chats_search),
                        closeLabel = stringResource(R.string.chats_search_close),
                        focusRequester = searchFocus,
                        busy = state.searchLoading && !state.searchLoadingMore,
                        busyLabel = stringResource(R.string.chats_loading),
                    )
                }
                AppStatusBanner(
                    sync = rememberPagingProgress(state.loadingMore && state.query.isBlank()),
                    error = if (state.query.isNotBlank()) state.searchError else state.error,
                    onRetry =
                        if (state.query.isNotBlank()) {
                            component::onRetrySearch
                        } else {
                            component::onRefresh
                        },
                )
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxSize(),
                ) {
                    if (!archive && !searchOpen && !foldersAtBottom && showFolderChips) {
                        Box {
                            FolderChipRow(
                                chips = chipItems,
                                selectedId = homeFolderId,
                                onSelect = stableSelectFolder,
                                onManage = if (selectingRecipient) null else stableOpenFolders,
                                manageContentDescription = if (selectingRecipient) null else manageFoldersLabel,
                                onLongPress = if (selectingRecipient) null else stableChipLongPress,
                            )
                            if (!selectingRecipient) {
                                AppMenuPopup(
                                    expanded = folderMenu != null,
                                    onDismiss = stableDismissFolderMenu,
                                ) {
                                    FolderChipMenu(
                                        chats = allChats.items(),
                                        folders = folders,
                                        folderId = folderMenu?.id,
                                        chips = chipItems,
                                        selectedId = homeFolderId,
                                        archiveLabel = archiveLabel,
                                        markReadLabel = markReadLabel,
                                        editLabel = manageFoldersLabel,
                                        changeIconLabel = changeFolderIconLabel,
                                        onMarkRead = stableMarkFolderRead,
                                        onEditFolders = stableEditFolders,
                                        onChangeIcon = if (accountUserId != null) stableChangeFolderIcon else null,
                                        onSelectFolder = { id ->
                                            folderMenu = null
                                            stableSelectFolder(id)
                                        },
                                        onOpenArchive = {
                                            folderMenu = null
                                            stableOpenArchive()
                                        },
                                    )
                                }
                            }
                        }
                    }
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxSize(),
                    ) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = state.loading && paneEmpty && !folderMoving,
                            modifier = Modifier.fillMaxSize(),
                            enter = fadeIn(animationSpec = tween(180)),
                            exit = fadeOut(animationSpec = tween(220)),
                        ) {
                            ChatListSkeleton(showAvatar = appearance.showChatAvatars)
                        }
                        if (archive) {
                            ChatsLazyList(
                                chats = paneChats,
                                listState = paneListState,
                                archive = true,
                                searchOpen = searchOpen,
                                query = state.query,
                                homeFolderId = homeFolderId,
                                archivedTitles = archivedTitles,
                                archivedUnmuted = archivedPreview.unmuted,
                                archivedMuted = if (showMutedCounter) archivedPreview.muted else 0,
                                showArchiveRow = false,
                                loading = state.loading,
                                error = state.error,
                                hasMore = state.hasMore,
                                loadingMore = state.loadingMore,
                                selectedChatId = selectedChatId,
                                selectingRecipient = selectingRecipient,
                                recipientIds = recipientIds,
                                recipientSelectionEnabled = recipientSelectionEnabled,
                                canSelectRecipient = canSelectRecipient,
                                onToggleRecipient = onToggleRecipient,
                                selfPeerId = selfPeerId,
                                showAvatar = showChatAvatars,
                                showReadStatus = showReadStatus,
                                hidePhotoPreviews = hidePhotoPreviews,
                                openAvatarsInProfile = openAvatarsInProfile,
                                texts = texts,
                                mediaRepository = component.mediaRepository,
                                rowMenuId = rowMenu?.id?.value,
                                onSelectFolder = stableSelectFolder,
                                onOpenArchive = stableOpenArchive,
                                onOpenChat = stableOpenChat,
                                onChatPress = onChatPress,
                                onOpenAvatar = stableOpenAvatar,
                                onRowMenu = stableRowMenu,
                                onDismissRowMenu = stableDismissRowMenu,
                                onMarkRead = stableMarkReadOne,
                                onMarkUnread = stableMarkUnread,
                                    onSetArchived = stableSetArchived,
                                    doNotUnarchiveBySwipe = appearance.doNotUnarchiveBySwipe,
                                onClearSearch = stableQueryChanged,
                                onLoadMore = stableLoadMore,
                                enableIdlePaging = listActive,
                                markReadLabel = markReadLabel,
                                markUnreadLabel = markUnreadLabel,
                                previewLabel = previewLabel,
                                onPreviewChat = stablePreview,
                                addToHomeLabel = addToHomeLabel,
                                onAddToHomeScreen = stableAddToHome,
                                lockedIds = chatLock.lockedIds,
                                lockChatLabel = lockChatLabel,
                                removeLockLabel = removeLockLabel,
                                onToggleChatLock = stableToggleChatLock,
                                showLockedRow = false,
                                lockedSessionUnlocked = chatLock.sessionUnlocked,
                                onOpenLockedChats = stableOpenLockedChats,
                                foldersAtBottom = foldersAtBottom && showFolderChips,
                                searchPeople = visibleSearchPeople,
                                searchChats = visibleSearchChats,
                                searchMessages = visibleSearchMessages,
                                searchLoading = state.searchLoading,
                                searchLoadingMore = state.searchLoadingMore,
                                searchHasMore = state.searchHasMore,
                                searchError = state.searchError,
                                searchPeopleLabel = searchPeopleLabel,
                                searchChatsLabel = searchGlobalChatsLabel,
                                searchMessagesLabel = searchMessagesLabel,
                                searchRetryLabel = searchRetryLabel,
                                listedChats = if (state.query.isNotBlank()) visibleListedChats else emptyList(),
                                onOpenSearchMessage = stableOpenSearchMessage,
                                onRetrySearch = stableRetrySearch,
                            )
                        } else {
                            FolderTransition(
                                folderIds = chipFolderIds,
                                selectedId = homeFolderId,
                                enabled = !searchOpen && state.query.isBlank(),
                                onSelect = stableSelectFolder,
                                motionEnabled = listMotionEnabled(),
                                onMoving = { folderMoving = it },
                            ) { folderId, isPrimary ->
                                val pageChats =
                                    if (folderId == homeFolderId) {
                                        shownChats
                                    } else {
                                        val neighborRows =
                                            remember(
                                                state.chats,
                                                folders,
                                                folderId,
                                                state.query,
                                                hiddenLockedIds,
                                            ) {
                                                filterChats(
                                                    visibleChats(state.chats, folders, folderId)
                                                        .withoutLocked(hiddenLockedIds),
                                                    state.query,
                                                )
                                            }
                                        remember(folderId) { ChatListSnapshot() }.also { snapshot ->
                                            remember(snapshot, neighborRows) {
                                                snapshot.replace(neighborRows)
                                            }
                                        }
                                    }
                                val restored =
                                    clampFolderScroll(
                                        folderScroll[folderScrollKey(folderId)],
                                        pageChats.size,
                                    )
                                val pageListState =
                                    rememberLazyListState(
                                        initialFirstVisibleItemIndex = restored.index,
                                        initialFirstVisibleItemScrollOffset = restored.offset,
                                    )
                                SideEffect {
                                    if (isPrimary) primaryListState = pageListState
                                }
                                val activePage = folderId == homeFolderId
                                ChatsLazyList(
                                    chats = pageChats,
                                    listState = pageListState,
                                    archive = false,
                                    searchOpen = searchOpen,
                                    query = state.query,
                                    homeFolderId = folderId,
                                    archivedTitles = archivedTitles,
                                    archivedUnmuted = archivedPreview.unmuted,
                                    archivedMuted = if (showMutedCounter) archivedPreview.muted else 0,
                                    showArchiveRow = folderId == null && !searchOpen && state.query.isBlank() && archivedCount > 0 && !appearance.hideArchive,
                                    loading = state.loading && activePage,
                                    error = state.error,
                                    hasMore = state.hasMore && activePage,
                                    loadingMore = state.loadingMore && activePage,
                                    selectedChatId = selectedChatId,
                                    selectingRecipient = selectingRecipient,
                                    recipientIds = recipientIds,
                                    recipientSelectionEnabled = recipientSelectionEnabled,
                                    canSelectRecipient = canSelectRecipient,
                                    onToggleRecipient = onToggleRecipient,
                                    selfPeerId = selfPeerId,
                                    showAvatar = showChatAvatars,
                                    showReadStatus = showReadStatus,
                                    hidePhotoPreviews = hidePhotoPreviews,
                                    openAvatarsInProfile = openAvatarsInProfile,
                                    texts = texts,
                                    mediaRepository = component.mediaRepository,
                                    rowMenuId = rowMenu?.id?.value,
                                    onSelectFolder = stableSelectFolder,
                                    onOpenArchive = stableOpenArchive,
                                    onOpenChat = stableOpenChat,
                                    onChatPress = onChatPress,
                                    onOpenAvatar = stableOpenAvatar,
                                    onRowMenu = stableRowMenu,
                                    onDismissRowMenu = stableDismissRowMenu,
                                    onMarkRead = stableMarkReadOne,
                                    onMarkUnread = stableMarkUnread,
                                    onSetArchived = stableSetArchived,
                                    doNotUnarchiveBySwipe = appearance.doNotUnarchiveBySwipe,
                                    onClearSearch = stableQueryChanged,
                                    onLoadMore = stableLoadMore,
                                    enableIdlePaging = listActive,
                                    folderDiscoveryPages =
                                        if (activePage && !state.syncing) {
                                            folderActivation?.remainingPages
                                                ?: 0
                                        } else {
                                            0
                                        },
                                    onFolderUnderfilled = component::onFolderUnderfilled,
                                    markReadLabel = markReadLabel,
                                    markUnreadLabel = markUnreadLabel,
                                    previewLabel = previewLabel,
                                    onPreviewChat = stablePreview,
                                    addToHomeLabel = addToHomeLabel,
                                    onAddToHomeScreen = stableAddToHome,
                                    lockedIds = chatLock.lockedIds,
                                    lockChatLabel = lockChatLabel,
                                    removeLockLabel = removeLockLabel,
                                    onToggleChatLock = stableToggleChatLock,
                                    showLockedRow = folderId == null && !searchOpen && state.query.isBlank() &&
                                        !selectingRecipient && chatLock.lockedIds.isNotEmpty(),
                                    lockedSessionUnlocked = chatLock.sessionUnlocked,
                                    onOpenLockedChats = stableOpenLockedChats,
                                    foldersAtBottom = foldersAtBottom && showFolderChips,
                                    searchPeople = visibleSearchPeople,
                                    searchChats = visibleSearchChats,
                                    searchMessages = visibleSearchMessages,
                                    searchLoading = state.searchLoading,
                                    searchLoadingMore = state.searchLoadingMore,
                                    searchHasMore = state.searchHasMore,
                                    searchError = state.searchError,
                                    searchPeopleLabel = searchPeopleLabel,
                                    searchChatsLabel = searchGlobalChatsLabel,
                                    searchMessagesLabel = searchMessagesLabel,
                                    searchRetryLabel = searchRetryLabel,
                                    listedChats = if (state.query.isNotBlank()) visibleListedChats else emptyList(),
                                    onOpenSearchMessage = stableOpenSearchMessage,
                                    onRetrySearch = stableRetrySearch,
                                    bottomFabClearance = !selectingRecipient,
                                )
                            }
                        }
                        if (lockAuthOpen) {
                            ChatLockAuthDialog(
                                onUnlocked = { lockAuthOpen = false },
                                onDismiss = { lockAuthOpen = false },
                            )
                        }
                        lockSetupChat?.let { chat ->
                            ChatLockSetupDialog(
                                onCreated = {
                                    ChatLock.lockChat(chat.id.value)
                                    ChatLock.relock()
                                    lockSetupChat = null
                                },
                                onDismiss = { lockSetupChat = null },
                            )
                        }
                        if (foldersAtBottom && !archive && !searchOpen && showFolderChips) {
                            FloatingFolderBar(
                                chips = chipItems,
                                selectedId = homeFolderId,
                                allChats = allChats,
                                folders = folders,
                                folderMenu = folderMenu,
                                markReadLabel = markReadLabel,
                                manageFoldersLabel = manageFoldersLabel,
                                changeFolderIconLabel = changeFolderIconLabel,
                                onChangeFolderIcon = if (accountUserId != null) stableChangeFolderIcon else null,
                                archiveLabel = archiveLabel,
                                archivedUnread = archivedPreview.unmuted,
                                archivedMuted = if (showMutedCounter) archivedPreview.muted else 0,
                                onOpenArchive = stableOpenArchive,
                                onSelectFolder = stableSelectFolder,
                                onManageFolders = stableOpenFolders,
                                onFolderLongPress = stableChipLongPress,
                                onDismissFolderMenu = stableDismissFolderMenu,
                                onMarkFolderRead = stableMarkFolderRead,
                                onEditFolders = stableEditFolders,
                                folderManagementEnabled = !selectingRecipient,
                                modifier = Modifier.align(Alignment.BottomCenter),
                            )
                        }
                        androidx.compose.animation.AnimatedVisibility(
                            visible = !archive && !searchOpen && !selectingRecipient,
                            enter = fadeIn(animationSpec = tween(180)) +
                                scaleIn(animationSpec = tween(180), initialScale = 0.8f),
                            exit = fadeOut(animationSpec = tween(150)) +
                                scaleOut(animationSpec = tween(150), targetScale = 0.8f),
                            modifier = Modifier.align(Alignment.BottomEnd),
                        ) {
                            FloatingActionButton(
                                onClick = { contactsOpen = true },
                                shape = CircleShape,
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier
                                    .navigationBarsPadding()
                                    .padding(end = 16.dp, bottom = fabBottom),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = stringResource(R.string.chats_new_message),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    folderIconPicker?.let { folder ->
        val folderId = folder.id
        if (accountUserId != null && folderId != null && folderId > 0) {
            FolderIconPickerSheet(
                folderLabel = folder.label,
                selected = folderIcons[folderId] ?: FolderIcon.Forum,
                onDismiss = { folderIconPicker = null },
                onPick = { icon ->
                    FolderIconSettings.setIcon(accountUserId, folderId, icon)
                    folderIconPicker = null
                },
            )
        }
    }
    if (contactsOpen) {
        ContactPickerSheet(
            chats = knownChatRows,
            selfPeerId = selfPeerId,
            mediaRepository = component.mediaRepository,
            showAvatar = showChatAvatars,
            texts = texts,
            loadContacts = component::loadContacts,
            onDismiss = { contactsOpen = false },
            onOpenChat = { id ->
                contactsOpen = false
                stableOpenChat(id)
            },
        )
    }
    archiveConfirmChat?.let { chat ->
        val chatTitle =
            when {
                chat.id == selfPeerId -> texts.savedMessages
                chat.title.isNotBlank() -> chat.title
                else -> texts.untitled
            }
        AlertDialog(
            onDismissRequest = { archiveConfirmChat = null },
            icon = {
                Icon(Icons.Outlined.Inventory2, contentDescription = null)
            },
            title = { Text(stringResource(R.string.chats_archive_confirm_title)) },
            text = {
                Text(stringResource(R.string.chats_archive_confirm_text, chatTitle))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        archiveConfirmChat = null
                        component.onSetArchived(chat.id, true)
                    },
                ) {
                    Text(stringResource(R.string.chats_archive_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { archiveConfirmChat = null }) {
                    Text(stringResource(R.string.chats_share_cancel))
                }
            },
        )
    }
    state.preview?.let { preview ->
        ChatPreviewSheet(
            preview = preview,
            texts = texts,
            onDismiss = component::onDismissPreview,
            onRetry = { component.onPreviewChat(preview.chat) },
            onOpenChat = {
                component.onDismissPreview()
                component.onChatClick(preview.chat.id)
            },
        )
    }
}

/** Per-chat long-press actions: preview without marking read, plus mark read / mark unread. */
@Composable
internal fun ChatRowMenu(
    unread: Boolean,
    archived: Boolean,
    markReadLabel: String,
    markUnreadLabel: String,
    previewLabel: String,
    onPreview: () -> Unit,
    onMarkRead: () -> Unit,
    onMarkUnread: () -> Unit,
    addToHomeLabel: String = "",
    onAddToHomeScreen: (() -> Unit)? = null,
    archiveLabel: String,
    unarchiveLabel: String,
    onSetArchived: (Boolean) -> Unit,
    locked: Boolean = false,
    lockChatLabel: String = "",
    removeLockLabel: String = "",
    onToggleLock: (() -> Unit)? = null,
) {
    AppMenuSurface {
        AppMenuGroup {
            AppMenuItem(
                text = previewLabel,
                icon = Icons.Outlined.Visibility,
                onClick = onPreview,
            )
            if (unread) {
                AppMenuItem(
                    text = markReadLabel,
                    icon = Icons.Outlined.MarkChatRead,
                    onClick = onMarkRead,
                )
            } else {
                AppMenuItem(
                    text = markUnreadLabel,
                    icon = Icons.Outlined.MarkChatUnread,
                    onClick = onMarkUnread,
                )
            }
            if (onAddToHomeScreen != null && addToHomeLabel.isNotBlank()) {
                AppMenuItem(
                    text = addToHomeLabel,
                    icon = Icons.Outlined.PushPin,
                    onClick = onAddToHomeScreen,
                )
            }
            AppMenuItem(
                text = if (archived) unarchiveLabel else archiveLabel,
                icon = Icons.Outlined.Inventory2,
                onClick = { onSetArchived(!archived) },
            )
            if (onToggleLock != null) {
                AppMenuItem(
                    text = if (locked) removeLockLabel else lockChatLabel,
                    icon = if (locked) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                    onClick = onToggleLock,
                )
            }
        }
    }
}

private fun List<Chat>.withoutLocked(hiddenIds: Set<Long>): List<Chat> =
    if (hiddenIds.isEmpty()) this else filter { it.id.value !in hiddenIds }

@Composable
private fun FloatingFolderBar(
    chips: FolderChips,
    selectedId: Int?,
    allChats: ChatListSnapshot,
    folders: List<Folder>,
    folderMenu: FolderChipItem?,
    markReadLabel: String,
    manageFoldersLabel: String,
    changeFolderIconLabel: String,
    onChangeFolderIcon: ((FolderChipItem) -> Unit)?,
    archiveLabel: String,
    archivedUnread: Int,
    archivedMuted: Int,
    onOpenArchive: () -> Unit,
    onSelectFolder: (Int?) -> Unit,
    onManageFolders: () -> Unit,
    onFolderLongPress: (FolderChipItem) -> Unit,
    onDismissFolderMenu: () -> Unit,
    onMarkFolderRead: (List<PeerId>) -> Unit,
    onEditFolders: () -> Unit,
    folderManagementEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val miniPlayerPad = if (MediaPlaybackHolder.session(context).showsMiniPlayer()) 72.dp else 0.dp
    // More than four folder tabs collapse into one compact pill opening the picker panel;
    // four or fewer keep the floating tab bar. The pill is the same height as the tab bar,
    // so the contacts FAB clearance above it does not change between the two modes.
    val compact = usesCompactFolderPill(chips.items)
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(compact) {
        if (!compact) pickerOpen = false
    }
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .navigationBarsPadding()
                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp + miniPlayerPad),
    ) {
        Box(modifier = Modifier.align(Alignment.Center)) {
            if (compact) {
                val selected = chips.items.firstOrNull { it.id == selectedId } ?: chips.items.first()
                CompactFolderPill(
                    folder = selected,
                    pickerTitle = stringResource(R.string.chats_folder_picker_title),
                    onClick = { pickerOpen = true },
                    onLongClick = if (folderManagementEnabled) {
                        { onFolderLongPress(selected) }
                    } else {
                        null
                    },
                )
            } else {
                FolderFloatingTabBar(
                    chips = chips,
                    selectedId = selectedId,
                    onSelect = onSelectFolder,
                    onManage = if (folderManagementEnabled) onManageFolders else null,
                    manageContentDescription = if (folderManagementEnabled) manageFoldersLabel else null,
                    onLongPress = if (folderManagementEnabled) onFolderLongPress else null,
                )
            }
            if (folderManagementEnabled) {
                AppMenuPopup(
                    expanded = folderMenu != null,
                    onDismiss = onDismissFolderMenu,
                ) {
                    FolderChipMenu(
                        chats = allChats.items(),
                        folders = folders,
                        folderId = folderMenu?.id,
                        chips = chips,
                        selectedId = selectedId,
                        archiveLabel = archiveLabel,
                        markReadLabel = markReadLabel,
                        editLabel = manageFoldersLabel,
                        changeIconLabel = changeFolderIconLabel,
                        onMarkRead = onMarkFolderRead,
                        onEditFolders = onEditFolders,
                        onChangeIcon = onChangeFolderIcon,
                        onSelectFolder = { id ->
                            onDismissFolderMenu()
                            onSelectFolder(id)
                        },
                        onOpenArchive = {
                            onDismissFolderMenu()
                            onOpenArchive()
                        },
                    )
                }
            }
        }
    }
    if (compact && pickerOpen) {
        FolderPickerSheet(
            chips = chips,
            selectedId = selectedId,
            archiveLabel = archiveLabel,
            archivedUnread = archivedUnread,
            archivedMuted = archivedMuted,
            manageFoldersLabel = manageFoldersLabel,
            folderManagementEnabled = folderManagementEnabled,
            onDismiss = { pickerOpen = false },
            onSelectFolder = { id ->
                pickerOpen = false
                onSelectFolder(id)
            },
            onOpenArchive = {
                pickerOpen = false
                onOpenArchive()
            },
            onManageFolders = {
                pickerOpen = false
                onManageFolders()
            },
        )
    }
}

/**
 * The collapsed bottom bar for more than four folders: the active folder as one compact pill.
 * Tap opens the picker panel; long press keeps the folder menu with Archived Chats.
 */
@Composable
private fun CompactFolderPill(
    folder: FolderChipItem,
    pickerTitle: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier
                .height(56.dp)
                .clip(CircleShape)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    role = Role.Button,
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
                .semantics { contentDescription = "$pickerTitle: ${folder.label}" }
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                folder.icon.imageVector,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = folder.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 180.dp),
            )
            if (folder.showsBadge && (folder.unread > 0 || folder.mutedUnread > 0)) {
                UnreadCountRow(
                    unmuted = folder.unread,
                    muted = folder.mutedUnread,
                    compact = true,
                )
            }
            Icon(
                Icons.Outlined.GridView,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private data class FolderPickerTile(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val unread: Int,
    val mutedUnread: Int,
    val onClick: () -> Unit,
)

/**
 * Folder picker rising from the bottom: the active folder full width on top, the remaining
 * folders in a two-column grid, with Archived Chats and Manage folders among them so neither
 * path disappears when the tab bar collapses. Picking anything closes the panel.
 */
@Composable
private fun FolderPickerSheet(
    chips: FolderChips,
    selectedId: Int?,
    archiveLabel: String,
    archivedUnread: Int,
    archivedMuted: Int,
    manageFoldersLabel: String,
    folderManagementEnabled: Boolean,
    onDismiss: () -> Unit,
    onSelectFolder: (Int?) -> Unit,
    onOpenArchive: () -> Unit,
    onManageFolders: () -> Unit,
) {
    val selected = chips.items.firstOrNull { it.id == selectedId } ?: chips.items.first()
    val tiles = buildList {
        chips.items.filter { it !== selected }.forEach { folder ->
            add(
                FolderPickerTile(
                    key = "folder-${folder.id}",
                    label = folder.label,
                    icon = folder.icon.imageVector,
                    unread = if (folder.showsBadge) folder.unread else 0,
                    mutedUnread = if (folder.showsBadge) folder.mutedUnread else 0,
                    onClick = { onSelectFolder(folder.id) },
                ),
            )
        }
        if (folderManagementEnabled) {
            add(
                FolderPickerTile(
                    key = "archive",
                    label = archiveLabel,
                    icon = Icons.Outlined.Inventory2,
                    unread = archivedUnread,
                    mutedUnread = archivedMuted,
                    onClick = onOpenArchive,
                ),
            )
            add(
                FolderPickerTile(
                    key = "manage",
                    label = manageFoldersLabel,
                    icon = Icons.Outlined.Edit,
                    unread = 0,
                    mutedUnread = 0,
                    onClick = onManageFolders,
                ),
            )
        }
    }
    AppModalSheet(onDismissRequest = onDismiss) {
        Text(
            text = stringResource(R.string.chats_folder_picker_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 12.dp),
        )
        FolderPickerTileRow(
            label = selected.label,
            icon = selected.icon.imageVector,
            unread = if (selected.showsBadge) selected.unread else 0,
            mutedUnread = if (selected.showsBadge) selected.mutedUnread else 0,
            selected = true,
            onClick = { onSelectFolder(selected.id) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .padding(top = 10.dp),
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(tiles, key = { it.key }) { tile ->
                FolderPickerTileRow(
                    label = tile.label,
                    icon = tile.icon,
                    unread = tile.unread,
                    mutedUnread = tile.mutedUnread,
                    selected = false,
                    onClick = tile.onClick,
                )
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun FolderPickerTileRow(
    label: String,
    icon: ImageVector,
    unread: Int,
    mutedUnread: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Button,
                onClick = onClick,
            ),
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = contentColor,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (unread > 0 || mutedUnread > 0) {
                UnreadCountRow(
                    unmuted = unread,
                    muted = mutedUnread,
                    compact = true,
                )
            }
            if (selected) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = contentColor,
                )
            }
        }
    }
}

/**
 * Long-press on a chat folder tab: the folder list with Archived Chats among
 * them, then the actions for the pressed folder.
 */
@Composable
internal fun FolderChipMenu(
    chats: List<Chat>,
    folders: List<Folder>,
    folderId: Int?,
    chips: FolderChips,
    selectedId: Int?,
    archiveLabel: String,
    markReadLabel: String,
    editLabel: String,
    changeIconLabel: String,
    onMarkRead: (List<PeerId>) -> Unit,
    onEditFolders: () -> Unit,
    onChangeIcon: ((FolderChipItem) -> Unit)? = null,
    onSelectFolder: (Int?) -> Unit,
    onOpenArchive: () -> Unit,
) {
    val unread =
        remember(folderId, chats, folders) {
            if (folderId == null) {
                emptyList()
            } else {
                visibleChats(chats, folders, folderId).filter { it.unreadCount > 0 }.map { it.id }
            }
        }
    AppMenuSurface {
        AppMenuGroup {
            chips.items.forEach { chip ->
                AppMenuItem(
                    text = chip.label,
                    icon = chip.icon.imageVector,
                    selected = chip.id == selectedId,
                    onClick = { onSelectFolder(chip.id) },
                )
            }
            AppMenuItem(
                text = archiveLabel,
                icon = Icons.Outlined.Inventory2,
                onClick = onOpenArchive,
            )
        }
        AppMenuGroup {
            AppMenuItem(
                text = markReadLabel,
                icon = Icons.Outlined.MarkChatRead,
                enabled = unread.isNotEmpty(),
                onClick = { onMarkRead(unread) },
            )
            // Only a custom folder can carry a chosen icon: All chats (no id) and the
            // archive keep their fixed icons, so the entry appears for neither.
            val pressedFolder = chips.items.firstOrNull { it.id == folderId && (it.id ?: 0) > 0 }
            if (onChangeIcon != null && pressedFolder != null) {
                AppMenuItem(
                    text = changeIconLabel,
                    icon = Icons.Outlined.Palette,
                    onClick = { onChangeIcon(pressedFolder) },
                )
            }
            AppMenuItem(
                text = editLabel,
                icon = Icons.Outlined.Edit,
                onClick = onEditFolders,
            )
        }
    }
}

/**
 * Icon picker for one folder: every locally available folder icon in a grid, the current
 * one ringed. Picking applies at once and closes; the choice is stored on this device
 * only and never sent to the server.
 */
@Composable
private fun FolderIconPickerSheet(
    folderLabel: String,
    selected: FolderIcon,
    onDismiss: () -> Unit,
    onPick: (FolderIcon) -> Unit,
) {
    AppModalSheet(onDismissRequest = onDismiss) {
        Text(
            text = stringResource(R.string.chats_folder_icon_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp),
        )
        Text(
            text = folderLabel,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 12.dp),
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(5),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp),
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(FolderIcon.entries, key = { it.name }) { icon ->
                val isSelected = icon == selected
                val interactionSource = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .height(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                        )
                        .then(
                            if (isSelected) {
                                Modifier.border(
                                    2.dp,
                                    MaterialTheme.colorScheme.primary,
                                    RoundedCornerShape(16.dp),
                                )
                            } else {
                                Modifier
                            },
                        )
                        .selectable(
                            selected = isSelected,
                            interactionSource = interactionSource,
                            indication = ripple(),
                            role = Role.RadioButton,
                            onClick = { onPick(icon) },
                        )
                        .semantics { contentDescription = "$folderLabel: ${icon.name}" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        icon.imageVector,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun rememberSelfAvatar(
    self: Profile?,
    mediaRepository: MediaRepository?,
) = rememberEnsuredFile(
    generation =
        rememberCacheGeneration(
            remember(mediaRepository, self?.id, self?.avatarCacheKey) {
                self?.id?.let {
                    mediaRepository?.cacheGeneration(
                        peerAvatarCacheKey(
                            it,
                            self.avatarCacheKey,
                        ),
                    )
                }
            },
        ),
    identity = Triple(mediaRepository, self?.id?.value, self?.avatarCacheKey),
    resolve = {
        self?.avatarCacheKey?.let { mediaRepository?.cachedFile(it) }
    },
    ensure = {
        val repo = mediaRepository ?: return@rememberEnsuredFile null
        val peer = self?.id ?: return@rememberEnsuredFile null
        when (
            val result =
                repo.ensureLocalAvatar(
                    peer,
                    peerAvatarCacheKey(peer, self.avatarCacheKey),
                    MediaPriority.THUMB,
                )
        ) {
            is Outcome.Ok -> result.value
            is Outcome.Err -> null
        }
    },
)

@Composable
private fun rememberPagingProgress(loadingMore: Boolean): AppSyncStatus {
    if (!loadingMore) return AppSyncStatus.Hidden
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(220)
        shown = true
    }
    return if (shown) AppSyncStatus.LoadingMore else AppSyncStatus.Hidden
}

private fun filterChats(
    chats: List<Chat>,
    query: String,
): List<Chat> {
    val q = query.trim()
    if (q.isEmpty()) return chats
    return chats.filter { !isHiddenInternalChat(it.id.value) && it.matchesSearchQuery(q) }
}

/** Scroll slop that still counts as "the list is at the top". */
private const val AtTopTolerance = 8

private val FolderScrollSaver =
    listSaver<Map<Int, FolderListScroll>, Int>(
        save = { entries ->
            entries.flatMap { (id, scroll) ->
                listOf(
                    id,
                    scroll.index,
                    scroll.offset,
                )
            }
        },
        restore = { values ->
            values.chunked(3).associate { (id, index, offset) -> id to FolderListScroll(index, offset) }
        },
    )

@Composable
internal fun FolderEmptyState(
    archive: Boolean,
    filtered: Boolean,
    query: String,
    selectingRecipient: Boolean = false,
    onShowAll: () -> Unit,
    onClearSearch: (String) -> Unit,
) {
    val motion = listMotionEnabled()
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    val enterFloat = spring<Float>(dampingRatio = 0.6f, stiffness = 800f)
    val enterDp = spring<androidx.compose.ui.unit.Dp>(dampingRatio = 0.6f, stiffness = 800f)
    val badgeScale by animateFloatAsState(
        targetValue = if (appeared || !motion) 1f else 0.82f,
        animationSpec = if (motion) enterFloat else snap(),
        label = "emptyBadge",
    )
    val badgeAlpha by animateFloatAsState(
        targetValue = if (appeared || !motion) 1f else 0f,
        animationSpec = if (motion) tween(180) else snap(),
        label = "emptyBadgeAlpha",
    )
    val textAlpha by animateFloatAsState(
        targetValue = if (appeared || !motion) 1f else 0f,
        animationSpec = if (motion) tween(220, delayMillis = 60) else snap(),
        label = "emptyText",
    )
    val textShift by animateDpAsState(
        targetValue = if (appeared || !motion) 0.dp else 14.dp,
        animationSpec = if (motion) enterDp else snap(),
        label = "emptyTextShift",
    )
    val icon =
        when {
            archive -> Icons.Outlined.Inventory2
            query.isNotBlank() -> Icons.Outlined.SearchOff
            else -> Icons.Outlined.Forum
        }
    val title =
        when {
            selectingRecipient && query.isBlank() -> stringResource(R.string.chats_share_empty)
            archive -> stringResource(R.string.chats_archive_empty)
            query.isNotBlank() -> stringResource(R.string.chats_search_empty)
            filtered -> stringResource(R.string.chats_folder_empty)
            else -> stringResource(R.string.chats_empty)
        }
    val body =
        when {
            selectingRecipient && query.isBlank() -> stringResource(R.string.chats_share_empty_body)
            archive -> stringResource(R.string.chats_archive_empty_body)
            query.isNotBlank() -> stringResource(R.string.chats_search_empty_body, query)
            filtered -> stringResource(R.string.chats_folder_empty_body)
            else -> stringResource(R.string.chats_empty_body)
        }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            shape = RoundedCornerShape(32.dp),
            modifier =
                Modifier
                    .size(96.dp)
                    .graphicsLayer {
                        scaleX = badgeScale
                        scaleY = badgeScale
                        alpha = badgeAlpha
                    },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(40.dp))
            }
        }
        Spacer(Modifier.height(20.dp))
        Column(
            modifier =
                Modifier.graphicsLayer {
                    alpha = textAlpha
                    translationY = textShift.toPx()
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (query.isNotBlank()) {
                Spacer(Modifier.height(20.dp))
                FilledTonalButton(
                    onClick = { onClearSearch("") },
                    shapes = ExpressiveDefaults.buttonShapesFor(ButtonDefaults.MediumContainerHeight),
                ) {
                    Text(stringResource(R.string.chats_search_clear))
                }
            } else if (filtered) {
                Spacer(Modifier.height(20.dp))
                FilledTonalButton(
                    onClick = onShowAll,
                    shapes = ExpressiveDefaults.buttonShapesFor(ButtonDefaults.MediumContainerHeight),
                ) {
                    Text(stringResource(R.string.chats_empty_show_all))
                }
            }
        }
    }
}

@Composable
private fun listMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) > 0f
    }
}
