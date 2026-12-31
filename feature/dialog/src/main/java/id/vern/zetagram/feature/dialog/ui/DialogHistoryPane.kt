package id.vern.zetagram.feature.dialog.ui

import android.content.ClipData
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.vern.zetagram.core.ui.components.verticalFadingEdges
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import id.vern.zetagram.core.database.OutgoingSendSyncState
import id.vern.zetagram.core.database.entity.OutgoingMediaSend
import id.vern.zetagram.core.database.entity.OutgoingSendPhase
import id.vern.zetagram.core.database.entity.OutgoingTextSendEntity
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.MessageViewer
import id.vern.zetagram.core.models.MessageViewers
import id.vern.zetagram.core.models.OutboxReadState
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.Profile
import id.vern.zetagram.core.models.ReactionChoice
import id.vern.zetagram.core.ui.AppearanceSettings
import id.vern.zetagram.core.ui.animationsEnabled
import id.vern.zetagram.core.ui.ifAnimations
import id.vern.zetagram.core.ui.components.ChatWallpaper
import id.vern.zetagram.core.ui.components.LocalMediaAnimationEnabled
import id.vern.zetagram.core.ui.components.LocalNavChatMorphEnabled
import id.vern.zetagram.core.ui.components.LocalNavMorphWindow
import id.vern.zetagram.core.ui.components.LocalNavSharedActive
import id.vern.zetagram.core.ui.components.MediaScrollGate
import id.vern.zetagram.core.ui.components.MessageListSkeleton
import id.vern.zetagram.core.ui.components.RegisterBlurOverlayRoot
import id.vern.zetagram.core.ui.components.UnreadBadge
import id.vern.zetagram.core.ui.components.listItemMotion
import id.vern.zetagram.core.ui.components.toUiMessage
import id.vern.zetagram.core.ui.loading.MonogramLoading
import id.vern.zetagram.core.ui.loading.MonogramLoadingListSize
import id.vern.zetagram.core.ui.menu.AppMenuPlacementState
import id.vern.zetagram.core.ui.menu.AppMenuScrimPopup
import id.vern.zetagram.feature.dialog.ComposerPanels
import id.vern.zetagram.feature.dialog.DialogComponent
import id.vern.zetagram.feature.dialog.DialogStore
import id.vern.zetagram.feature.dialog.DialogTextToolsState
import id.vern.zetagram.feature.dialog.DialogTime
import id.vern.zetagram.feature.dialog.R
import id.vern.zetagram.feature.dialog.TextToolsAction
import id.vern.zetagram.feature.dialog.albumSlice
import id.vern.zetagram.feature.dialog.canSummarizeMessage
import id.vern.zetagram.feature.dialog.followBottomFromScroll
import id.vern.zetagram.feature.dialog.historyPagingAllowed
import id.vern.zetagram.feature.dialog.historyRowKeys
import id.vern.zetagram.feature.dialog.isAlbumHead
import id.vern.zetagram.feature.dialog.messageRowIndex
import id.vern.zetagram.feature.dialog.replyQuoteText
import id.vern.zetagram.feature.dialog.shouldFollowIncomingNewest
import id.vern.zetagram.feature.dialog.shouldPageNewer
import id.vern.zetagram.feature.dialog.shouldPageOlder
import id.vern.zetagram.feature.dialog.unreadDividerIndex
import id.vern.zetagram.feature.dialog.visibleAlbumMessageIds
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import id.vern.zetagram.core.ui.AppAnimatedVisibility
import id.vern.zetagram.core.ui.appAnimateFloatAsState
import id.vern.zetagram.core.ui.appAnimateDpAsState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun DialogHistoryPane(
    component: DialogComponent,
    state: DialogStore.State,
    composer: MutableState<TextFieldValue>,
    selectingMessageId: MutableState<Int?>,
    selectedMessageIds: MutableState<List<Int>>,
    openedPack: MutableState<OpenedPack?>,
    instantViewUrl: MutableState<String?>,
    instantViewHash: MutableIntState,
    pendingDeleteIds: MutableState<List<Int>>,
    taskDraftFor: MutableState<Pair<Int, Int>?>,
    peerListId: MutableState<Int?>,
    peerListKind: MutableState<String?>,
    peerListFilter: MutableState<String?>,
    clipboard: androidx.compose.ui.platform.Clipboard,
    attachScope: kotlinx.coroutines.CoroutineScope,
    modifier: Modifier = Modifier,
    topContentPadding: Dp = 0.dp,
) {
    val isSearching = state.searchQuery.isNotBlank()
    val displayMessages = remember(
        isSearching,
        state.messages,
        state.outgoingTextSends,
        state.outgoingMediaSends,
    ) {
        if (!isSearching) {
            outgoingHistoryMessages(
                state.messages,
                state.outgoingTextSends,
                state.outgoingMediaSends,
            )
        } else {
            state.messages
        }
    }
    val state = remember(state, displayMessages) {
        if (displayMessages === state.messages) state else state.copy(messages = displayMessages)
    }
    // The cache window is composed on the first frame, inside the
    // open morph: 1000.dp each way meant roughly four viewports of
    // heavy bubbles (markup, media effects, flows) composing and
    // recomposing while the screen slid, which dropped frames the
    // morph alone never would. Ahead still prefetches about half a
    // screen of older history for scrolling (media lookahead is
    // 35% of the viewport), behind covers the return direction.
    val listState = rememberLazyListState(
        cacheWindow = LazyLayoutCacheWindow(ahead = 360.dp, behind = 180.dp),
    )
    var lastScrolledAnchorRequest by rememberSaveable(state.chatId.value) {
        mutableStateOf<String?>(
            null,
        )
    }
    val messageHeads = remember(state.messages) {
        state.messages.mapIndexedNotNull { index, message ->
            if (isAlbumHead(state.messages, index)) index to message else null
        }
    }
    val rowKeys = remember(messageHeads) { historyRowKeys(messageHeads) }
    val rowMessageIndicesByKey: Map<Any, Int> = remember(messageHeads, rowKeys) {
        messageHeads.indices.associate { rowKeys[it] to messageHeads[it].first }
    }
    val messageById = remember(state.messages, state.pinnedMessages) {
        (state.pinnedMessages + state.messages).associateBy { it.id.id }
    }
    var followBottom by rememberSaveable(state.chatId.value) { mutableStateOf(false) }
    var previousFromCache by rememberSaveable(state.chatId.value) { mutableStateOf(false) }
    var previousCount by rememberSaveable(state.chatId.value) { mutableIntStateOf(0) }
    var previousNewestId by rememberSaveable(state.chatId.value) { mutableStateOf<Int?>(null) }
    var menuMessageId by remember { mutableStateOf<Int?>(null) }
    var extraAction by remember { mutableStateOf<Pair<Message, MessageExtraAction>?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }
    val menuVisibility = remember { MutableTransitionState(false) }
    menuVisibility.targetState = menuExpanded
    var menuTouch by remember { mutableStateOf<Offset?>(null) }
    var selectingMessageId by selectingMessageId
    var selectedIds by selectedMessageIds
    val selectedSet = remember(selectedIds) { selectedIds.toSet() }
    var openedPack by openedPack
    var instantViewUrl by instantViewUrl
    var instantViewHash by instantViewHash
    var pendingDeleteIds by pendingDeleteIds
    var taskDraftFor by taskDraftFor
    var peerListId by peerListId
    var peerListKind by peerListKind
    var peerListFilter by peerListFilter
    LaunchedEffect(menuExpanded, menuVisibility.isIdle, menuVisibility.currentState) {
        if (!menuExpanded && menuVisibility.isIdle && !menuVisibility.currentState) {
            menuMessageId = null
        }
    }
    val menuMessage = remember(menuMessageId, messageById) {
        menuMessageId?.let(messageById::get)
    }
    val selectingMessage = remember(selectingMessageId, messageById) {
        selectingMessageId?.let(messageById::get)
    }
    val multiSelecting = selectedIds.isNotEmpty()
    androidx.activity.compose.BackHandler(enabled = menuExpanded && selectingMessageId == null) {
        val effect = backOutMessageSelection(selectedIds, selectingMessageId, menuOpen = true)
        selectedIds = effect.selectedIds
        selectingMessageId = effect.textSelectionId
        menuExpanded = effect.showMenu
    }

    fun applyHistoryGesture(
        row: List<Message>,
        gesture: HistoryMessageGesture,
        touch: Offset?,
        forText: Boolean = false,
    ) {
        val effect = historyMessageGesture(selectedIds, selectingMessageId, row, gesture, forText)
        selectedIds = effect.selectedIds
        selectingMessageId = effect.textSelectionId
        val headId = row.firstOrNull()?.id?.id
        if (effect.showMenu && headId != null) {
            menuTouch = touch
            menuMessageId = headId
            menuExpanded = true
            component.onLoadReadReceipts(headId)
        } else if (gesture == HistoryMessageGesture.LongPress) {
            menuExpanded = false
        }
    }

    val appearance by AppearanceSettings.state.collectAsStateWithLifecycle()
    val pinned =
        state.pinnedMessages.getOrNull(state.pinnedIndex) ?: state.pinnedMessages.firstOrNull()
    val showPinned = !state.isCommentThread && pinned != null
    val pinPreviewId = pinned?.id?.id?.takeIf { showPinned }
    val composerReplyId = state.replyTo?.id?.id
    LaunchedEffect(component, pinPreviewId, composerReplyId) {
        component.onTextTools(TextToolsAction.VisiblePreviews(setOfNotNull(pinPreviewId, composerReplyId)))
    }
    // A bar we already had on the first frame must not slide in again on the next open.
    val pinWasReady = remember { showPinned }
    // Inside the open/close morph window the avatar/title transform is
    // the only animation: a pinned bar arriving (or leaving) then, and
    // the list padding it pushes, change statically instead of sliding
    // and fading alongside the morph. Inactive covers the closing morph
    // and the retained pane under the profile.
    val morphWindow = LocalNavChatMorphEnabled.current &&
        (LocalNavMorphWindow.current || !LocalNavSharedActive.current)
    val topPadding by appAnimateDpAsState(
        targetValue = if (showPinned) 88.dp else 8.dp,
        animationSpec = if (pinWasReady || morphWindow) snap() else tween(),
        label = "pinned-top-padding",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .collapseComposerOnTap({ composer.value.selection.length > 0 }) {
                composer.value = collapseComposerSelection(composer.value)
            },
    ) {
        ChatWallpaper(
            appearance.wallpaperPath,
            appearance.wallpaperDim,
            appearance.wallpaperMode,
            Modifier.fillMaxSize(),
            generatedStyle = appearance.generatedWallpaperStyle,
        )
        if (state.messages.isEmpty()) {
            if (state.loading) {
                MessageListSkeleton(modifier = Modifier.fillMaxSize().padding(top = topContentPadding))
            } else {
                Text(
                    text = stringResource(R.string.dialog_empty),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topContentPadding)
                        .padding(24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            val timeContext = LocalContext.current
            val timeLocale = LocalLocale.current.platformLocale
            val timeConfiguration = LocalConfiguration.current
            val timeConfig = remember(timeContext, timeLocale, timeConfiguration) {
                MessageTimeConfig(
                    zone = ZoneId.systemDefault(),
                    locale = timeLocale,
                    use24Hour = android.text.format.DateFormat.is24HourFormat(timeContext),
                )
            }
            CompositionLocalProvider(
                LocalDialogMedia provides component.mediaRepository,
                LocalMessageTimeConfig provides timeConfig,
                // Looping media (video, gif, animated sticker and
                // custom emoji) parks during the morph window like
                // every other in-room animation: starting decoders
                // and frame loops on the open/close frames stacked
                // work on the one avatar/title morph. It starts
                // when the window clears; expanded never gates.
                LocalMediaAnimationEnabled provides
                    (LocalMediaAnimationEnabled.current && !morphWindow &&
                        state.composerPanel != ComposerPanels.EMOJI),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    val listScope = rememberCoroutineScope()
                    LaunchedEffect(listState) {
                        snapshotFlow {
                            Triple(
                                listState.isScrollInProgress,
                                listState.firstVisibleItemIndex,
                                listState.firstVisibleItemScrollOffset,
                            )
                        }.collect { (scrolling, index, offset) ->
                            followBottom = followBottomFromScroll(
                                currentlyFollowing = followBottom,
                                scrolling = scrolling,
                                firstVisibleIndex = index,
                                firstVisibleOffset = offset,
                            )
                        }
                    }
                    LaunchedEffect(
                        state.messages.firstOrNull()?.id?.id,
                        state.messages.size,
                        state.fromCache,
                    ) {
                        val cacheToNetwork = previousFromCache && !state.fromCache
                        val newestId = state.messages.firstOrNull()?.id?.id
                        val grew = state.messages.size > previousCount && previousCount > 0
                        val newestArrived =
                            newestId != null && newestId != previousNewestId && previousCount > 0
                        val olderPageGrew = grew && !newestArrived
                        previousCount = state.messages.size
                        previousNewestId = newestId
                        if (shouldFollowIncomingNewest(
                                followBottom = followBottom,
                                scrolling = listState.isScrollInProgress,
                                newestArrived = newestArrived,
                                olderPageGrew = olderPageGrew,
                                cacheToNetwork = cacheToNetwork,
                            )
                        ) {
                            listState.scrollToItem(0)
                        }
                        previousFromCache = state.fromCache
                    }
                    val zone = timeConfig.zone
                    val unreadAt = remember(
                        state.messages,
                        state.unreadCount,
                        state.readInboxMaxId,
                        state.hasNewer,
                    ) {
                        unreadDividerIndex(
                            state.messages,
                            state.unreadCount,
                            state.readInboxMaxId,
                            state.hasNewer,
                        )
                    }
                    val unreadRow = remember(unreadAt, state.messages) {
                        unreadAt?.let { messageRowIndex(state.messages, state.messages[it].id.id) }
                    }
                    LaunchedEffect(
                        state.anchorRequestId,
                        state.anchorMessageId,
                        state.messages.size,
                        state.anchorAtTop,
                    ) {
                        val anchor = state.anchorMessageId ?: return@LaunchedEffect
                        if (state.anchorRequestId == lastScrolledAnchorRequest) return@LaunchedEffect
                        val alreadyVisible =
                            !state.anchorAtTop && listState.firstVisibleItemIndex == 0 && state.messages.firstOrNull()?.id?.id == anchor
                        if (alreadyVisible) {
                            lastScrolledAnchorRequest = state.anchorRequestId
                            return@LaunchedEffect
                        }
                        val index = messageRowIndex(state.messages, anchor)
                        if (index >= 0) {
                            if (state.anchorAtTop || index > 1) followBottom = false
                            listState.scrollToItem(index)
                            if (state.anchorAtTop) {
                                // A reversed list aligns the row to the bottom edge; the first unread
                                // belongs at the top edge with the unread messages below it.
                                repeat(3) {
                                    withFrameNanos { }
                                    val layout = listState.layoutInfo
                                    val row =
                                        layout.visibleItemsInfo.firstOrNull { it.index == index }
                                            ?: return@repeat
                                    val height =
                                        layout.viewportSize.height - layout.beforeContentPadding - layout.afterContentPadding
                                    listState.scrollToItem(index, row.size - height)
                                }
                            }
                            lastScrolledAnchorRequest = state.anchorRequestId
                        }
                    }
                    val latestHeadsSize = rememberUpdatedState(messageHeads.size)
                    LaunchedEffect(
                        listState,
                        state.hasOlder,
                        state.loadingOlder,
                        state.loading,
                        state.searchQuery,
                    ) {
                        if (!historyPagingAllowed(state.searchQuery)) return@LaunchedEffect
                        snapshotFlow {
                            val last =
                                listState.layoutInfo.visibleItemsInfo.maxOfOrNull { it.index }
                            last?.let {
                                shouldPageOlder(
                                    lastVisibleIndex = it,
                                    size = latestHeadsSize.value,
                                    hasOlder = true,
                                    loadingOlder = false,
                                    firstVisibleIndex = listState.firstVisibleItemIndex,
                                )
                            }
                        }.collect { nearEdge ->
                            if (nearEdge != null) component.onOlderViewport(nearEdge)
                        }
                    }
                    LaunchedEffect(
                        listState,
                        state.hasNewer,
                        state.loadingNewer,
                        state.loading,
                        state.searchQuery,
                    ) {
                        if (!historyPagingAllowed(state.searchQuery)) return@LaunchedEffect
                        snapshotFlow {
                            shouldPageNewer(
                                listState.firstVisibleItemIndex,
                                hasNewer = true,
                                loadingNewer = false
                            )
                        }.collect(component::onNewerViewport)
                    }
                    val latestMessages = rememberUpdatedState(state.messages)
                    val latestRowIndices = rememberUpdatedState(rowMessageIndicesByKey)
                    val lastSavedScrollId = remember(state.chatId) { intArrayOf(Int.MIN_VALUE) }
                    LaunchedEffect(listState, state.chatId) {
                        snapshotFlow {
                            val scrolling = listState.isScrollInProgress
                            val key =
                                listState.layoutInfo.visibleItemsInfo.minByOrNull { it.index }?.key
                            // Layout can still describe the previous history after recomposition.
                            val index = latestRowIndices.value[key]
                            val atLiveEdge =
                                index == 0 && id.vern.zetagram.feature.dialog.isHistoryLiveEdge(
                                    listState.firstVisibleItemIndex,
                                    listState.canScrollBackward,
                                )
                            Triple(scrolling, index?.let { latestMessages.value.getOrNull(it)?.id?.id }, atLiveEdge)
                        }.collect { (scrolling, id, atLiveEdge) ->
                            if (scrolling || id == null) return@collect
                            if (lastSavedScrollId[0] != id) {
                                lastSavedScrollId[0] = id
                                component.onSaveScroll(id)
                            }
                            component.onVisibleNewest(id, atLiveEdge)
                        }
                    }
                    LaunchedEffect(listState, state.chatId) {
                        snapshotFlow {
                            visibleAlbumMessageIds(
                                latestMessages.value,
                                listState.layoutInfo.visibleItemsInfo.mapTo(HashSet()) { it.key },
                                latestRowIndices.value,
                            )
                        }.collect(component::onVisibleWindow)
                    }
                    val scrollGate = remember { Any() }
                    DisposableEffect(scrollGate) {
                        onDispose { MediaScrollGate.set(scrollGate, false) }
                    }
                    LaunchedEffect(listState, scrollGate) {
                        snapshotFlow { listState.isScrollInProgress }.collect {
                            MediaScrollGate.set(scrollGate, it)
                        }
                    }
                    val slice = remember(
                        state.chatId,
                        state.messages,
                        state.outgoingTextSends,
                        state.outgoingMediaSends,
                        state.outgoingSendSync,
                        state.senders,
                        state.senderTags,
                        state.textTools,
                        state.recentReactions,
                        unreadAt,
                        state.loadingOlder,
                        state.isGroup,
                        state.isChannel,
                        state.isBot,
                        state.inForumTopic,
                        state.threadTopId,
                        state.canView,
                        state.canSendPlain,
                        state.canSendPhotos,
                        state.canForward,
                        state.canDeleteOthers,
                        state.canPinMessages,
                        state.pinnedMessages,
                        state.left,
                        state.isSelf,
                        state.canCreateChecklist,
                        state.checklistMutations,
                        state.pollVotesInFlight,
                        appearance.showReadStatus,
                    ) {
                        HistoryRenderSlice(
                            chatId = state.chatId,
                            messages = state.messages,
                            outgoingTextSends = state.outgoingTextSends,
                            outgoingMediaSends = state.outgoingMediaSends,
                            outgoingSendSync = state.outgoingSendSync,
                            senders = state.senders,
                            senderTags = state.senderTags,
                            textTools = state.textTools,
                            recentReactions = state.recentReactions,
                            unreadAt = unreadAt,
                            loadingOlder = state.loadingOlder,
                            isGroup = state.isGroup,
                            isChannel = state.isChannel,
                            isBot = state.isBot,
                            inForumTopic = state.inForumTopic,
                            threadTopId = state.threadTopId,
                            canView = state.canView,
                            canSendPlain = state.canSendPlain,
                            canSendPhotos = state.canSendPhotos,
                            canForward = state.canForward,
                            canDeleteOthers = state.canDeleteOthers,
                            canPinMessages = state.canPinMessages,
                            pinnedMessages = state.pinnedMessages,
                            left = state.left,
                            isSelf = state.isSelf,
                            canCreateChecklist = state.canCreateChecklist,
                            checklistMutations = state.checklistMutations,
                            pollVotesInFlight = state.pollVotesInFlight,
                            botBusyMessageId = state.botBusyMessageId,
                            botBusyButtonIndex = state.botBusyButtonIndex,
                            showReadStatus = appearance.showReadStatus,
                        )
                    }
                    val menuViewers = menuMessage?.id?.id?.let(state.messageViewers::get)
                    val menuOutboxState = menuMessage?.id?.id?.let(state.outboxReadStates::get)
                    val onApplyGesture = remember(component) {
                        { row: List<Message>, gesture: HistoryMessageGesture, touch: Offset?, forText: Boolean ->
                            applyHistoryGesture(row, gesture, touch, forText)
                        }
                    }
                    val onOpenBubbleMenu = remember(component) {
                        { msgId: Int, position: Offset? ->
                            menuTouch = position
                            menuMessageId = msgId
                            menuExpanded = true
                            component.onLoadReadReceipts(msgId)
                        }
                    }
                    val onOpenReplyTaskDraft = remember { { msgId: Int, nextId: Int -> taskDraftFor = msgId to nextId } }
                    val onOpenEmojiPack = remember { { docId: Long, emoji: Boolean -> openedPack = OpenedPack(docId, emojiPack = emoji) } }
                    val onOpenIv = remember {
                        { preview: id.vern.zetagram.core.models.WebpagePreview ->
                            instantViewUrl = preview.url
                            instantViewHash = preview.hash
                        }
                    }
                    val onOpenReactionsList = remember(component) {
                        { msgId: Int, reaction: id.vern.zetagram.core.models.MessageReaction ->
                            component.onLoadReactionUsers(msgId)
                            peerListId = msgId
                            peerListKind = "reactions"
                            peerListFilter = peerListInitialFilter("reactions", reaction)
                        }
                    }
                    val onOpenPollVotersList = remember(component) {
                        { msgId: Int ->
                            component.onLoadPollVoters(msgId)
                            peerListId = msgId
                            peerListKind = "poll"
                            peerListFilter = peerListInitialFilter("poll")
                        }
                    }
                    val onOpenDeleteIds = remember { { ids: List<Int> -> pendingDeleteIds = ids } }
                    val onDismissMenu = remember { { menuExpanded = false } }
                    val onExtraAction = remember {
                        { message: Message, action: MessageExtraAction ->
                            extraAction = message to action
                        }
                    }
                    HistoryMessagesLazyList(
                        slice = slice,
                        listState = listState,
                        topPadding = topContentPadding + topPadding,
                        messageHeads = messageHeads,
                        rowKeys = rowKeys,
                        messageById = messageById,
                        zone = zone,
                        selectedSet = selectedSet,
                        multiSelecting = multiSelecting,
                        selectingMessageId = selectingMessageId,
                        hasSelectingMessage = selectingMessage != null,
                        menuMessage = menuMessage,
                        menuExpanded = menuExpanded,
                        menuVisibility = menuVisibility,
                        menuTouch = menuTouch,
                        menuViewers = menuViewers,
                        menuOutboxState = menuOutboxState,
                        component = component,
                        clipboard = clipboard,
                        attachScope = attachScope,
                        onApplyGesture = onApplyGesture,
                        onOpenBubbleMenu = onOpenBubbleMenu,
                        onDismissMenu = onDismissMenu,
                        onOpenTaskDraft = onOpenReplyTaskDraft,
                        onOpenStickerPack = onOpenEmojiPack,
                        onOpenInstantView = onOpenIv,
                        onOpenReactionUsers = onOpenReactionsList,
                        onOpenPollVoters = onOpenPollVotersList,
                        onDeleteIds = onOpenDeleteIds,
                        onExtraAction = onExtraAction,
                    )
                    MessageExtraActionHost(
                        action = extraAction?.second,
                        message = extraAction?.first,
                        state = state,
                        component = component,
                        clipboard = clipboard,
                        onDismiss = { extraAction = null },
                    )
                    HistoryScrollFabs(
                        listState = listState,
                        unreadReactionsCount = state.unreadReactionsCount,
                        unreadMentionsCount = state.unreadMentionsCount,
                        unreadCount = if (unreadAt != null) state.unreadCount else 0,
                        unreadRow = unreadRow,
                        hasNewer = state.hasNewer,
                        onJumpUnreadReaction = component::onJumpUnreadReaction,
                        onJumpMention = component::onJumpMention,
                        onJumpUnread = component::onJumpUnread,
                        onJumpLatest = {
                            followBottom = true
                            if (!state.hasNewer) {
                                listScope.launch { listState.scrollToItem(0) }
                            }
                            component.onJumpLatest()
                        },
                    )
                }
            }
            val hasInlineHits = state.inlineResults?.results?.isNotEmpty() == true
            val showInline =
                state.inlineQuery != null && (state.inlineLoading || hasInlineHits || (state.inlineResults != null && !state.inlineError))
            if (showInline) {
                InlineBotResultsOverlay(
                    query = state.inlineQuery!!,
                    page = state.inlineResults,
                    loading = state.inlineLoading,
                    error = state.inlineError,
                    mediaRepository = component.mediaRepository,
                    onSelect = component::onSendInlineResult,
                    onLoadMore = component::onLoadMoreInlineResults,
                    onRetry = component::onRetryInlineResults,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            } else {
                val showMentions =
                    state.mentionToken != null && (state.mentionLoading || state.mentionCandidates.isNotEmpty() || state.isGroup || state.isChannel)
                MentionOverlayHost(
                    visible = showMentions,
                    handle = state.mentionToken.orEmpty(),
                    candidates = state.mentionCandidates,
                    loading = state.mentionLoading,
                    mediaRepository = component.mediaRepository,
                    onSelect = component::onSelectMention,
                    hasMore = state.mentionHasMore,
                    onLoadMore = component::onLoadMoreMentions,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
            HistoryDateOverlay(
                listState = listState,
                messageHeads = messageHeads,
                showPinned = showPinned,
                topContentPadding = topContentPadding,
            )
            AppAnimatedVisibility(
                visible = showPinned,
                enter = if (pinWasReady || morphWindow) {
                    EnterTransition.None
                } else {
                    (fadeIn() + slideInVertically { -it }).ifAnimations(animationsEnabled())
                },
                exit = if (morphWindow) {
                    ExitTransition.None
                } else {
                    (fadeOut() + slideOutVertically { -it })
                        .ifAnimations(animationsEnabled())
                },
                modifier = Modifier.align(Alignment.TopCenter).padding(top = topContentPadding),
            ) {
                if (pinned != null) {
                    PinnedMessageBar(
                        pinned = pinned,
                        translation = state.textTools.translatedPreview(pinned)?.text,
                        total = state.pinnedMessages.size,
                        mediaRepository = component.mediaRepository,
                        onJump = component::onNextPinned,
                        onOpenList = component::onOpenPinnedList,
                    )
                }
            }
        }
    }
}

private class RowHold {
    var selected: Boolean = false
    var coordinates: LayoutCoordinates? = null
    var onToggle: (Offset) -> Unit = {}
    var onLongPress: () -> Unit = {}
}

private fun Modifier.messageSelectionTouch(hold: RowHold): Modifier =
    semantics(mergeDescendants = true) {
        role = Role.Checkbox
        toggleableState = if (hold.selected) ToggleableState.On else ToggleableState.Off
        onClick {
            hold.onToggle(Offset.Zero)
            true
        }
    }.pointerInput(hold) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val slop = viewConfiguration.touchSlop
            var claimed = false
            val completed = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis + 48) {
                var current = down
                while (current.pressed) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id }
                        ?: return@withTimeoutOrNull false
                    if (change.isConsumed) {
                        claimed = true
                        return@withTimeoutOrNull false
                    }
                    val delta = change.position - down.position
                    if (delta.x * delta.x + delta.y * delta.y > slop * slop) {
                        return@withTimeoutOrNull false
                    }
                    current = change
                }
                if (!current.isConsumed) {
                    current.consume()
                    hold.onToggle(current.position)
                }
                true
            }
            if (completed == null && !claimed && !down.isConsumed) {
                hold.onLongPress()
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null || !change.pressed) break
                    change.consume()
                }
            }
        }
    }

private val SelectionGap = 2.dp

@Composable
private fun Modifier.joinedSelectionHighlight(
    selected: Boolean,
    extendAbove: Boolean,
    extendBelow: Boolean,
    color: Color,
): Modifier {
    val progress by appAnimateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "selection-highlight",
    )
    if (progress == 0f) return this
    return graphicsLayer { clip = false }.drawBehind {
        val gap = SelectionGap.toPx()
        val grow = (1f - progress) * 6.dp.toPx()
        val top = (if (extendAbove) -gap else 0f) + grow
        val bottom = (if (extendBelow) gap else 0f) - grow
        drawRect(
            color = color.copy(alpha = color.alpha * progress),
            topLeft = Offset(0f, top),
            size = Size(size.width, (size.height - top + bottom).coerceAtLeast(0f)),
        )
    }
}

private val UncertainSendPhases = setOf(
    OutgoingSendPhase.FAILED,
    OutgoingSendPhase.UNCERTAIN,
)

@Immutable
private data class HistoryRenderSlice(
    val chatId: PeerId,
    val messages: List<Message>,
    val outgoingTextSends: List<OutgoingTextSendEntity>,
    val outgoingMediaSends: List<OutgoingMediaSend>,
    val outgoingSendSync: OutgoingSendSyncState,
    val senders: Map<PeerId, Profile>,
    val senderTags: Map<PeerId, String>,
    val textTools: DialogTextToolsState,
    val recentReactions: List<ReactionChoice>,
    val unreadAt: Int?,
    val loadingOlder: Boolean,
    val isGroup: Boolean,
    val isChannel: Boolean,
    val isBot: Boolean,
    val inForumTopic: Boolean,
    val threadTopId: Int,
    val canView: Boolean,
    val canSendPlain: Boolean,
    val canSendPhotos: Boolean,
    val canForward: Boolean,
    val canDeleteOthers: Boolean,
    val canPinMessages: Boolean,
    val pinnedMessages: List<Message>,
    val left: Boolean,
    val isSelf: Boolean,
    val canCreateChecklist: Boolean,
    val checklistMutations: Set<Int>,
    val pollVotesInFlight: Set<Int>,
    val botBusyMessageId: Int?,
    val botBusyButtonIndex: Int,
    val showReadStatus: Boolean,
) {
    fun canSummarize(message: Message): Boolean =
        DialogStore.State(
            chatId = chatId,
            isBot = isBot,
            canForward = canForward,
            textTools = textTools,
        ).canSummarizeMessage(message)

    fun menuActions(message: Message) = messageMenuActions(
        DialogStore.State(
            chatId = chatId,
            messages = messages,
            isGroup = isGroup,
            isChannel = isChannel,
            isBot = isBot,
            isSelf = isSelf,
            canView = canView,
            canSendPlain = canSendPlain,
            canSendPhotos = canSendPhotos,
            canForward = canForward,
            canDeleteOthers = canDeleteOthers,
            canPinMessages = canPinMessages,
            pinnedMessages = pinnedMessages,
            left = left,
            textTools = textTools,
        ),
        message,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun HistoryMessagesLazyList(
    slice: HistoryRenderSlice,
    listState: androidx.compose.foundation.lazy.LazyListState,
    topPadding: Dp,
    messageHeads: List<Pair<Int, Message>>,
    rowKeys: List<String>,
    messageById: Map<Int, Message>,
    zone: ZoneId,
    selectedSet: Set<Int>,
    multiSelecting: Boolean,
    selectingMessageId: Int?,
    hasSelectingMessage: Boolean,
    menuMessage: Message?,
    menuExpanded: Boolean,
    menuVisibility: MutableTransitionState<Boolean>,
    menuTouch: Offset?,
    menuViewers: MessageViewers?,
    menuOutboxState: OutboxReadState?,
    component: DialogComponent,
    clipboard: androidx.compose.ui.platform.Clipboard,
    attachScope: kotlinx.coroutines.CoroutineScope,
    onApplyGesture: (List<Message>, HistoryMessageGesture, Offset?, Boolean) -> Unit,
    onOpenBubbleMenu: (Int, Offset?) -> Unit,
    onDismissMenu: () -> Unit,
    onOpenTaskDraft: (Int, Int) -> Unit,
    onOpenStickerPack: (Long, Boolean) -> Unit,
    onOpenInstantView: (id.vern.zetagram.core.models.WebpagePreview) -> Unit,
    onOpenReactionUsers: (Int, id.vern.zetagram.core.models.MessageReaction) -> Unit,
    onOpenPollVoters: (Int) -> Unit,
    onDeleteIds: (List<Int>) -> Unit,
    onExtraAction: (Message, MessageExtraAction) -> Unit = { _, _ -> },
) {
    // No stagger on the chat room's first appearance: rows fading in
    // 35ms apart while the avatar/title morph in stacked a second
    // animation over the whole screen. Appearance and placement stay
    // off for the morph window (and while this pane is inactive, the
    // closing morph); the spec returning afterwards does not replay
    // for rows already placed, and a message arriving later fades and
    // glides exactly as before.
    val morphWindow = LocalNavChatMorphEnabled.current &&
        (LocalNavMorphWindow.current || !LocalNavSharedActive.current)
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds().verticalFadingEdges(listState, reverseLayout = true, topInset = topPadding),
        state = listState,
        contentPadding = PaddingValues(
            top = topPadding,
            bottom = 8.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        reverseLayout = true,
    ) {
        itemsIndexed(
            items = messageHeads,
            key = { index, _ -> rowKeys[index] },
            contentType = { _, (index, msg) ->
                val next = slice.messages.getOrNull(index + 1)
                if (msg.groupedId != null && msg.groupedId == next?.groupedId) {
                    "album"
                } else {
                    msg.mediaKind ?: "text"
                }
            },
        ) { rowIndex, (index, message) ->
            val album = albumSlice(slice.messages, index)
            val olderMessage = slice.messages.getOrNull(index + album.size)
            val newerMessage = slice.messages.getOrNull(index - 1)
            val joinsOlder = message.belongsToSameBlockAs(olderMessage, zone)
            val joinsNewer = message.belongsToSameBlockAs(newerMessage, zone)
            val newDay = olderMessage == null || !DialogTime.sameLocalDay(
                message.date,
                olderMessage.date,
                zone,
            )
            Column(
                // Reverse layout: row 0 is the newest message, so the
                // stagger runs newest-first and a just-arrived message
                // leads; rows past the first screenful get no delay, so
                // scrolling back through history never waits on it.
                listItemMotion(
                    index = rowIndex,
                    animateAppearance = !morphWindow,
                    animatePlacement = !morphWindow,
                ),
            ) {
                if (newDay) {
                    Box(Modifier.padding(horizontal = 10.dp)) {
                        DialogDateSeparator(
                            epochSeconds = message.date,
                            zone = zone,
                        )
                    }
                }
                if (index == slice.unreadAt) {
                    Text(
                        text = stringResource(R.string.dialog_unread),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                val selectableForForwarding = album.all(::isForwardSelectionCandidate)
                val selectedForForwarding = album.any { it.id.id in selectedSet }
                val newer = newerMessage
                val selectionColor = MaterialTheme.colorScheme.secondaryContainer
                val hold = remember(message.id.id) { RowHold() }
                hold.selected = selectedForForwarding
                val rowModifier = Modifier
                    .onGloballyPositioned {
                        hold.coordinates = it
                    }
                    .joinedSelectionHighlight(
                        selected = selectedForForwarding,
                        extendAbove = olderMessage != null && olderMessage.id.id in selectedSet && !newDay,
                        extendBelow = newer != null && newer.id.id in selectedSet && DialogTime.sameLocalDay(
                            message.date,
                            newer.date,
                            zone,
                        ),
                        color = selectionColor,
                    )
                    .then(
                        if (selectableForForwarding && selectingMessageId != message.id.id &&
                            (multiSelecting || selectingMessageId != null)
                        ) {
                            hold.onToggle = { local ->
                                val window = hold.coordinates?.localToWindow(local)
                                onApplyGesture(album, HistoryMessageGesture.Tap, window, false)
                            }
                            hold.onLongPress = {
                                val textSelection = hold.selected
                                onApplyGesture(album, HistoryMessageGesture.LongPress, null, textSelection)
                            }
                            Modifier.messageSelectionTouch(hold)
                        } else {
                            Modifier
                        },
                    )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(rowModifier)
                        .padding(horizontal = 10.dp),
                ) {
                    val outgoingSend = outgoingBubbleSend(
                        message,
                        slice.outgoingTextSends,
                        slice.outgoingMediaSends,
                    )
                    val sendFailed = outgoingSend?.phase in UncertainSendPhases
                    val bubbleMessage = if (outgoingSend != null) {
                        message.copy(
                            pending = !sendFailed,
                            failed = sendFailed,
                        )
                    } else {
                        message
                    }
                    val quoted = message.replyToMsgId?.let(messageById::get)
                    val explicitQuote = message.replyQuoteText()
                    val translatedQuote = if (explicitQuote != null) {
                        explicitQuote.takeIf { slice.textTools.chatEnabled && slice.textTools.showChatTranslation }
                            ?.let(slice.textTools.replyTranslations::get)
                    } else {
                        quoted?.let(slice.textTools::translatedPreview)
                    }
                    val caption = album.firstOrNull { !it.text.isNullOrBlank() }
                    val textToolsMessage = caption ?: message
                    val inlineTool =
                        slice.textTools.translations[textToolsMessage.id.id]?.takeIf {
                            if (it.summary) {
                                !slice.isBot
                            } else {
                                it.manual || (slice.textTools.chatEnabled && slice.textTools.showChatTranslation)
                            }
                        }
                    SwipeToReply(
                        enabled = menuMessage == null && !hasSelectingMessage && !multiSelecting && message.mediaKind != "service" && !message.pending && message.id.id > 0 && (slice.canSendPlain || slice.canSendPhotos),
                        onReply = {
                            component.onReply(
                                message,
                                focusComposer = true,
                            )
                        },
                        content = {
                            MessageBubble(
                                onRetrySend = outgoingSend?.takeIf { sendFailed }
                                    ?.let { send ->
                                        {
                                            if (send.media) {
                                                component.onRetryMediaSend(send.id)
                                            } else {
                                                component.onRetryTextSend(send.id)
                                            }
                                        }
                                    },
                                sendUncertain = outgoingSend?.phase == OutgoingSendPhase.UNCERTAIN,
                                sendError = outgoingSend?.let { send ->
                                    (slice.outgoingSendSync.errors[send.id]
                                        ?: slice.outgoingSendSync.error)?.toUiMessage()
                                },
                                onMarkupButton = { button, buttonIndex ->
                                    component.onBotButton(
                                        message.id.id,
                                        button,
                                        fromKeyboard = false,
                                        buttonIndex = buttonIndex,
                                    )
                                },
                                markupBusyIndex = slice.botBusyButtonIndex.takeIf {
                                    slice.botBusyMessageId == message.id.id
                                },
                                checklistBusy = message.id.id in slice.checklistMutations,
                                onRemoveChecklistItem = if (slice.canCreateChecklist) {
                                    { itemId ->
                                        component.onRemoveChecklistItem(message, itemId)
                                    }
                                } else {
                                    null
                                },
                                onEditChecklistItem = if (slice.canCreateChecklist) {
                                    { itemId ->
                                        component.onEditChecklistItem(message, itemId)
                                    }
                                } else {
                                    null
                                },
                                onToggleChecklist = if (slice.canView) {
                                    { itemId ->
                                        component.onToggleChecklist(message.id.id, itemId)
                                    }
                                } else {
                                    null
                                },
                                onClosePoll = component::onClosePoll.takeIf { slice.canView },
                                pollVoting = message.id.id in slice.pollVotesInFlight,
                                onPollVote = component::onVotePoll.takeIf { slice.canView },
                                onAddChecklistItem = if (slice.canView) {
                                    onOpenTaskDraft
                                } else {
                                    null
                                },
                                selectable = selectedForForwarding,
                                message = if (album.size > 1 && caption != null) {
                                    bubbleMessage.copy(
                                        text = caption.text,
                                        entities = caption.entities,
                                    )
                                } else {
                                    bubbleMessage
                                },
                                album = album,
                                inlineTranslation = inlineTool,
                                translatedQuote = translatedQuote,
                                onRetryTranslation = {
                                    val isSummary = inlineTool?.summary == true
                                    component.onTextTools(
                                        TextToolsAction.MessageTool(
                                            textToolsMessage.id.id,
                                            summary = isSummary,
                                            manual = !isSummary,
                                        ),
                                    )
                                },
                                onSummarize = if (slice.canSummarize(textToolsMessage)) {
                                    {
                                        component.onTextTools(
                                            TextToolsAction.MessageTool(
                                                textToolsMessage.id.id,
                                                summary = true,
                                            ),
                                        )
                                    }
                                } else {
                                    null
                                },
                                sender = slice.senders[message.senderId],
                                senderTag = slice.senderTags[message.senderId],
                                showSender = slice.isGroup && !message.outgoing && !joinsOlder,
                                showReadStatus = !slice.isChannel && slice.showReadStatus,
                                showAvatar = slice.isGroup && !message.outgoing && !joinsNewer,
                                joinsMessageAbove = joinsOlder,
                                joinsMessageBelow = joinsNewer,
                                mediaRepository = component.mediaRepository,
                                reserveAvatarGutter = slice.isGroup && !message.outgoing,
                                onOpenSender = message.senderId?.let { id ->
                                    { component.onOpenPeer(id) }
                                },
                                onOpenForwardSource = message.fwdFromId?.let { id ->
                                    { component.onOpenPeer(PeerId(id)) }
                                },
                                passClicks = multiSelecting,
                                isListScrolling = { listState.isScrollInProgress },
                                onOpenMenu = if (multiSelecting || selectingMessageId != null) {
                                    null
                                } else {
                                    { position -> onOpenBubbleMenu(message.id.id, position) }
                                },
                                onLongPress = if (selectingMessageId != null || !selectableForForwarding) {
                                    null
                                } else {
                                    {
                                        val textSelection = album.all { it.id.id in selectedSet }
                                        onApplyGesture(album, HistoryMessageGesture.LongPress, null, textSelection)
                                    }
                                },
                                onOpenStickerPack = onOpenStickerPack,
                                onInstantView = onOpenInstantView,
                                quoted = quoted,
                                quotedSender = quoted?.senderId?.let { slice.senders[it]?.title },
                                hideTopicRootReply = slice.inForumTopic && message.replyToMsgId == slice.threadTopId,
                                onReact = { emoji, doc ->
                                    component.onReact(message.id.id, emoji, doc)
                                },
                                onShowReactionUsers = if (slice.isChannel) {
                                    null
                                } else {
                                    { reaction -> onOpenReactionUsers(message.id.id, reaction) }
                                },
                                onShowPollVoters = { onOpenPollVoters(message.id.id) },
                                onAddReaction = { onOpenBubbleMenu(message.id.id, null) },
                                onComments = message.discussionPeerId?.let {
                                    { component.onOpenComments(message) }
                                },
                                onQuoteClick = message.replyToMsgId?.takeIf { it > 0 }
                                    ?.let { target ->
                                        { component.onJumpToMessage(target) }
                                    },
                                modifier = Modifier.padding(top = if (joinsOlder) 0.dp else 6.dp),
                            )
                        },
                    )
                    if (menuMessage?.id == message.id && (!menuVisibility.isIdle || menuVisibility.currentState || menuVisibility.targetState)) {
                        val menuPlacement = remember { AppMenuPlacementState() }
                        AppMenuScrimPopup(
                            visible = menuExpanded,
                            onDismiss = onDismissMenu,
                        )
                        Popup(
                            popupPositionProvider = rememberMessageMenuPosition(
                                outgoing = message.outgoing,
                                touch = menuTouch,
                                placementState = menuPlacement,
                            ),
                            onDismissRequest = onDismissMenu,
                            // Keep the editor focused. A focusable PopupWindow makes Android hide the IME.
                            properties = PopupProperties(
                                focusable = false,
                                clippingEnabled = false,
                            ),
                        ) {
                            // Register the menu popup root so a nested
                            // overlay's backdrop snapshot captures this
                            // menu below it.
                            RegisterBlurOverlayRoot()
                            MessageActionMenu(
                                expanded = menuExpanded,
                                visibilityState = menuVisibility,
                                message = menuMessage,
                                actions = slice.menuActions(message),
                                outgoing = message.outgoing,
                                growth = menuPlacement.growth,
                                seenByRow = if (slice.isGroup && !slice.isChannel) {
                                    {
                                        MessageSeenByRow(
                                            viewers = menuViewers,
                                            mediaRepository = component.mediaRepository,
                                            viewerAvatar = { viewer ->
                                                viewer.avatarCacheKey?.let {
                                                    component.mediaRepository?.cachedFile(it)
                                                }
                                                    ?: component.mediaRepository?.cachedAvatar(
                                                        PeerId(viewer.peerId.value),
                                                    )
                                            },
                                            onOpenProfile = { id ->
                                                component.onOpenPeer(PeerId(id))
                                            },
                                        )
                                    }
                                } else {
                                    {
                                        OutboxReadRow(
                                            state = menuOutboxState,
                                            onOpenPrivacy = null,
                                        )
                                    }
                                },
                                onDismiss = onDismissMenu,
                                onReply = component::onReply,
                                onCopy = { copied ->
                                    copied.text?.takeIf { it.isNotBlank() }?.let {
                                        attachScope.launch {
                                            clipboard.setClipEntry(
                                                ClipEntry(
                                                    ClipData.newPlainText("text", it),
                                                ),
                                            )
                                        }
                                    }
                                },
                                onEdit = component::onEdit,
                                onRetryTranslationAvailability = {
                                    component.onTextTools(TextToolsAction.RetryAvailability)
                                },
                                onTranslate = {
                                    component.onTextTools(
                                        TextToolsAction.MessageTool(it.id.id, manual = true),
                                    )
                                },
                                onSummarize = {
                                    component.onTextTools(
                                        TextToolsAction.MessageTool(it.id.id, summary = true),
                                    )
                                },
                                onTranscribe = {
                                    component.onMediaCreation(
                                        id.vern.zetagram.feature.dialog.MediaCreationAction
                                            .Transcribe(it.id.id),
                                    )
                                },
                                onDelete = { onDeleteIds(listOf(it.id.id)) },
                                onPin = { pinnedMessage, pinned ->
                                    component.onPinMessage(pinnedMessage.id.id, pinned)
                                },
                                onForward = component::onForwardPick,
                                onExtraAction = onExtraAction,
                                onReact = { emoji, doc ->
                                    component.onReact(message.id.id, emoji, doc)
                                },
                                recentReactions = slice.recentReactions,
                            )
                        }
                    }
                }
            }
        }
        if (slice.loadingOlder) {
            item(key = "loading-older", contentType = "loading-older") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    MonogramLoading(size = MonogramLoadingListSize)
                }
            }
        }
    }
}

@Composable
private fun BoxScope.HistoryScrollFabs(
    listState: androidx.compose.foundation.lazy.LazyListState,
    unreadReactionsCount: Int,
    unreadMentionsCount: Int,
    unreadCount: Int,
    unreadRow: Int?,
    hasNewer: Boolean,
    onJumpUnreadReaction: () -> Unit,
    onJumpMention: () -> Unit,
    onJumpUnread: () -> Unit,
    onJumpLatest: () -> Unit,
) {
    val scrolledAway by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 }
    }
    val aboveUnread by remember(listState, unreadRow) {
        derivedStateOf { unreadRow != null && listState.firstVisibleItemIndex > unreadRow }
    }
    // A jump button whose count lands inside the morph window appears
    // statically; its fade+scale would stack on the avatar/title morph.
    // Expanded (morph disabled) keeps the old fade+scale.
    val morphWindow = LocalNavChatMorphEnabled.current &&
        (LocalNavMorphWindow.current || !LocalNavSharedActive.current)
    // Badges sit on the end corner; the outward offset flips in RTL.
    val badgeOffsetX = if (LocalLayoutDirection.current == LayoutDirection.Rtl) (-8).dp else 8.dp
    Column(
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(16.dp),
        horizontalAlignment = Alignment.End,
    ) {
        AppAnimatedVisibility(
            visible = unreadReactionsCount > 0,
            enter = if (morphWindow) {
                EnterTransition.None
            } else {
                (fadeIn() + scaleIn(initialScale = 0.82f))
                    .ifAnimations(animationsEnabled())
            },
            exit = if (morphWindow) {
                ExitTransition.None
            } else {
                (fadeOut() + scaleOut(targetScale = 0.82f))
                    .ifAnimations(animationsEnabled())
            },
        ) {
            Box {
                SmallFloatingActionButton(
                    onClick = onJumpUnreadReaction,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Favorite,
                        contentDescription = stringResource(R.string.dialog_jump_unread_reaction),
                    )
                }
                UnreadBadge(
                    count = unreadReactionsCount,
                    muted = false,
                    compact = true,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = badgeOffsetX, y = (-8).dp),
                )
            }
        }
        if (unreadReactionsCount > 0 && unreadMentionsCount > 0) {
            Spacer(Modifier.height(8.dp))
        }
        AppAnimatedVisibility(
            visible = unreadMentionsCount > 0,
            enter = if (morphWindow) {
                EnterTransition.None
            } else {
                (fadeIn() + scaleIn(initialScale = 0.82f))
                    .ifAnimations(animationsEnabled())
            },
            exit = if (morphWindow) {
                ExitTransition.None
            } else {
                (fadeOut() + scaleOut(targetScale = 0.82f))
                    .ifAnimations(animationsEnabled())
            },
        ) {
            Box {
                val mentionJump = stringResource(R.string.dialog_jump_mention)
                SmallFloatingActionButton(
                    onClick = onJumpMention,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics {
                        contentDescription = mentionJump
                    },
                ) {
                    Text(
                        text = "@",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                UnreadBadge(
                    count = unreadMentionsCount,
                    muted = false,
                    compact = true,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = badgeOffsetX, y = (-8).dp),
                )
            }
        }
        if ((unreadMentionsCount > 0 || unreadReactionsCount > 0) && scrolledAway) {
            Spacer(Modifier.height(8.dp))
        }
        AppAnimatedVisibility(
            visible = scrolledAway,
            enter = if (morphWindow) {
                EnterTransition.None
            } else {
                (fadeIn() + scaleIn(initialScale = 0.82f))
                    .ifAnimations(animationsEnabled())
            },
            exit = if (morphWindow) {
                ExitTransition.None
            } else {
                (fadeOut() + scaleOut(targetScale = 0.82f))
                    .ifAnimations(animationsEnabled())
            },
        ) {
            Box {
                SmallFloatingActionButton(
                    onClick = {
                        if (aboveUnread) {
                            onJumpUnread()
                        } else {
                            onJumpLatest()
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowDown,
                        contentDescription = if (aboveUnread) {
                            stringResource(R.string.dialog_jump_unread)
                        } else {
                            stringResource(R.string.dialog_jump_latest)
                        },
                    )
                }
                UnreadBadge(
                    count = unreadCount,
                    muted = false,
                    compact = true,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = badgeOffsetX, y = (-8).dp),
                )
            }
        }
    }
}

@Composable
private fun BoxScope.HistoryDateOverlay(
    listState: androidx.compose.foundation.lazy.LazyListState,
    messageHeads: List<Pair<Int, Message>>,
    showPinned: Boolean,
    topContentPadding: Dp = 0.dp,
) {
    var overlayDay by remember { mutableStateOf<Pair<LocalDate, Long>?>(null) }
    var dateOverlayVisible by remember { mutableStateOf(false) }
    var inlineSeparatorInBand by remember { mutableStateOf(false) }
    val overlayZone = remember { ZoneId.systemDefault() }
    val latestHeads = rememberUpdatedState(messageHeads)
    val density = LocalDensity.current
    val overlayBandTopPx = with(density) {
        (topContentPadding + if (showPinned) 88.dp else 8.dp).roundToPx()
    }
    val separatorHeightPx = with(density) { DateSeparatorHeight.roundToPx() }
    LaunchedEffect(listState, overlayZone, overlayBandTopPx, separatorHeightPx) {
        snapshotFlow {
            val scrolling = listState.isScrollInProgress
            val layoutInfo = listState.layoutInfo
            val visibleItems = layoutInfo.visibleItemsInfo
            val topIndex = visibleItems.maxByOrNull { it.index }?.index
            val heads = latestHeads.value
            val date = topIndex?.let { heads.getOrNull(it)?.second?.date }
            // The floating chip sits in the same top-center band the inline
            // day separator scrolls through; while a separator is in that
            // band the two chips stack (e.g. Sunday over Saturday), so the
            // floating chip yields to the inline one until it passes.
            val separatorInBand = visibleItems.any { item ->
                val head = heads.getOrNull(item.index)?.second
                val older = heads.getOrNull(item.index + 1)?.second
                head != null &&
                    (older == null || !DialogTime.sameLocalDay(head.date, older.date, overlayZone)) &&
                    dateSeparatorOverlapsOverlayBand(
                        itemOffsetPx = item.offset,
                        itemSizePx = item.size,
                        viewportEndOffsetPx = layoutInfo.viewportEndOffset,
                        bandTopPx = overlayBandTopPx,
                        separatorHeightPx = separatorHeightPx,
                    )
            }
            Triple(scrolling, date, separatorInBand)
        }.collect { (scrolling, date, separatorInBand) ->
            inlineSeparatorInBand = separatorInBand
            if (date != null) {
                val day = Instant.ofEpochSecond(date).atZone(overlayZone).toLocalDate()
                if (overlayDay?.first != day) {
                    overlayDay = day to date
                }
            }
            if (scrolling) {
                dateOverlayVisible = true
            } else {
                delay(1_000)
                if (!listState.isScrollInProgress) dateOverlayVisible = false
            }
        }
    }
    AppAnimatedVisibility(
        visible = dateOverlayVisible && overlayDay != null && !inlineSeparatorInBand,
        enter = fadeIn().ifAnimations(animationsEnabled()),
        exit = fadeOut().ifAnimations(animationsEnabled()),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = topContentPadding + if (showPinned) 88.dp else 8.dp),
    ) {
        overlayDay?.second?.let { epoch ->
            DialogDateSeparator(epochSeconds = epoch, zone = overlayZone)
        }
    }
}

/** Inline day separator slot: 10.dp vertical padding around the chip. */
internal val DateSeparatorHeight = 48.dp

/**
 * True while a row whose first element is the inline day separator passes
 * through the floating date chip's band at the top of the list.
 *
 * The history list is `reverseLayout = true`, so [itemOffsetPx] is measured
 * from the start of the list in scroll direction, which is the visual
 * bottom: it grows as the row moves up, and a row in the top band has an
 * offset near [viewportEndOffsetPx], not near zero. The row's visual top
 * edge is therefore `viewportEndOffsetPx - itemOffsetPx - itemSizePx`
 * (viewportEndOffset is the layout height minus the before-content
 * padding, here the bottom padding). The separator occupies the first
 * [separatorHeightPx] of its row, so its visual span starts at that top
 * edge; [itemSizePx] also counts the inter-row spacing above the row,
 * which shifts the span up by that spacing at most.
 */
internal fun dateSeparatorOverlapsOverlayBand(
    itemOffsetPx: Int,
    itemSizePx: Int,
    viewportEndOffsetPx: Int,
    bandTopPx: Int,
    separatorHeightPx: Int,
): Boolean {
    val separatorTopPx = viewportEndOffsetPx - itemOffsetPx - itemSizePx
    return separatorTopPx < bandTopPx + separatorHeightPx &&
        separatorTopPx + separatorHeightPx > bandTopPx
}
