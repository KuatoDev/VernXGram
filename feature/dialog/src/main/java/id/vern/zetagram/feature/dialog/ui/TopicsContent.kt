package id.vern.zetagram.feature.dialog.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import id.vern.zetagram.core.ui.components.AppScaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.vern.zetagram.core.ui.components.verticalFadingEdges
import kotlin.random.Random
import id.vern.zetagram.core.models.ForumIo
import id.vern.zetagram.core.models.ForumTopic
import id.vern.zetagram.core.models.ForumTopicsView
import id.vern.zetagram.core.ui.components.AppStatusBanner
import id.vern.zetagram.core.ui.components.AppSyncStatus
import id.vern.zetagram.core.ui.ForumTopicsViewSettings
import id.vern.zetagram.core.ui.components.MessageListSkeleton
import id.vern.zetagram.core.ui.components.UnreadBadge
import id.vern.zetagram.core.ui.components.listItemMotion
import id.vern.zetagram.core.ui.theme.MonogramTheme
import id.vern.zetagram.feature.dialog.DialogComponent
import id.vern.zetagram.feature.dialog.DialogStore
import id.vern.zetagram.feature.dialog.R
import id.vern.zetagram.core.ui.animationsEnabled
import id.vern.zetagram.core.ui.menu.AppDropdownMenu
import id.vern.zetagram.core.ui.components.AppTopBar
import id.vern.zetagram.core.ui.components.AppTopBarScrollLayout

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopicsContent(
    component: DialogComponent,
    state: DialogStore.State,
    modifier: Modifier = Modifier,
) {
    CompositionLocalProvider(LocalDialogMedia provides component.mediaRepository) {
        val revision by ForumTopicsViewSettings.revision.collectAsStateWithLifecycle()
        val view = remember(revision, state.chatId.value) {
            ForumTopicsViewSettings.viewFor(state.chatId.value)
        }
        var autoOpened by remember(state.chatId.value) { mutableStateOf(false) }
        var creatingTopic by remember(state.chatId.value) { mutableStateOf(false) }
        var createRandomId by remember(state.chatId.value) { mutableLongStateOf(0L) }
        var editingTopic by remember(state.chatId.value) { mutableStateOf<ForumTopic?>(null) }
        var deletingTopic by remember(state.chatId.value) { mutableStateOf<ForumTopic?>(null) }
        var notificationsTopic by remember(state.chatId.value) { mutableStateOf<ForumTopic?>(null) }
        var reorderingPinned by remember(state.chatId.value) { mutableStateOf(false) }
        var submittedAction by remember(state.chatId.value) { mutableStateOf<Int?>(null) }
        var sawSubmittedInFlight by remember(state.chatId.value) { mutableStateOf(false) }
        LaunchedEffect(state.topicActionsInFlight, state.topicActionError, submittedAction) {
            val submitted = submittedAction ?: return@LaunchedEffect
            if (submitted in state.topicActionsInFlight) {
                sawSubmittedInFlight = true
            } else if (sawSubmittedInFlight && state.topicActionError == null) {
                creatingTopic = false
                editingTopic = null
                deletingTopic = null
                reorderingPinned = false
                submittedAction = null
                sawSubmittedInFlight = false
            }
        }
        LaunchedEffect(view, state.topics) {
            if (view == ForumTopicsView.Tabs && !autoOpened) {
                ForumIo.defaultTabTopic(state.topics)?.let { topic ->
                    autoOpened = true
                    component.onSwitchTopic(topic)
                }
            }
        }
        val title = state.title.ifBlank { stringResource(R.string.dialog_title, state.chatId.value) }
        val sync = when {
            state.loadingTopics && state.topics.isEmpty() -> AppSyncStatus.Connecting
            state.loadingTopics -> AppSyncStatus.LoadingMore
            else -> AppSyncStatus.Hidden
        }
        AppScaffold(
            modifier = modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.surface,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                AppTopBar(
                    windowInsets = WindowInsets.statusBars,
                    title = {
                        Text(text = title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    navigationIcon = {
                        if (component.showBackButton) IconButton(onClick = component::onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = stringResource(R.string.dialog_back),
                            )
                        }
                    },
                    actions = {
                        TopicsViewMenu(
                            view = view,
                            onCreateTopic = if (state.canManageTopics) {
                                {
                                    component.onClearTopicActionError()
                                    createRandomId = generateSequence { Random.nextLong() }
                                        .first { it != 0L }
                                    component.onLoadEmojiCatalog()
                                    creatingTopic = true
                                }
                            } else {
                                null
                            },
                            onReorderPinnedTopics = if (
                                state.canManageTopics &&
                                state.topics.count { it.pinned && !it.hidden } >= 2
                            ) {
                                {
                                    component.onClearTopicActionError()
                                    reorderingPinned = true
                                }
                            } else {
                                null
                            },
                        ) { selected ->
                            ForumTopicsViewSettings.setView(state.chatId.value, selected)
                        }
                    },
                )
            },
        ) { inner ->
            // The topics list fills the screen and scrolls behind the
            // frosted top bar; the banner stays pinned in the header,
            // whose measured height is the list's top content padding,
            // so the resting layout is unchanged.
            AppTopBarScrollLayout(
                modifier = Modifier.fillMaxSize(),
                header = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = inner.calculateTopPadding()),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface),
                        ) {
                            val topicActionError = state.topicActionError
                            if (topicActionError != null) {
                                AppStatusBanner(
                                    text = stringResource(
                                        R.string.dialog_topic_action_failed,
                                        topicActionErrorDetail(topicActionError),
                                    ),
                                    failed = true,
                                    progress = false,
                                    onRetry = component::onRefresh,
                                )
                            } else {
                                AppStatusBanner(
                                    sync = sync,
                                    error = state.error,
                                    onRetry = component::onRefresh,
                                )
                            }
                        }
                    }
                },
            ) { headerHeight ->
                TopicsList(
                    modifier = Modifier.fillMaxSize(),
                    topContentPadding = headerHeight,
                    topics = state.topics,
                    loading = state.loadingTopics && state.topics.isEmpty(),
                    empty = !state.loadingTopics && state.topics.isEmpty() && state.error == null,
                    hasMore = state.hasMoreTopics,
                    canHideGeneral = ForumIo.canHideGeneral(state.canManageTopics),
                    canManageTopics = state.canManageTopics,
                    actionsInFlight = state.topicActionsInFlight,
                    onOpen = component::onOpenTopic,
                    onLoadMore = component::onLoadMoreTopics,
                    onToggleHidden = component::onToggleTopicHidden,
                    onPinTopic = component::onPinTopic,
                    onEditTopic = { topic ->
                        component.onClearTopicActionError()
                        component.onLoadEmojiCatalog()
                        editingTopic = topic
                    },
                    onDeleteTopic = { topic ->
                        component.onClearTopicActionError()
                        deletingTopic = topic
                    },
                    onTopicNotifications = { topic ->
                        component.onClearTopicActionError()
                        notificationsTopic = topic
                    },
                )
            }
        }
        if (creatingTopic) {
            TopicEditorDialog(
                topic = null,
                emojiSets = state.emojiSets,
                emojiLoaded = state.emojiSetsLoaded,
                saving = 0 in state.topicActionsInFlight,
                error = state.topicActionError,
                onDismiss = {
                    creatingTopic = false
                    submittedAction = null
                    sawSubmittedInFlight = false
                    component.onClearTopicActionError()
                },
                onSubmit = { title, iconColor, iconEmojiId ->
                    submittedAction = 0
                    sawSubmittedInFlight = false
                    component.onCreateTopic(title, createRandomId, iconColor, iconEmojiId)
                },
            )
        }
        editingTopic?.let { topic ->
            TopicEditorDialog(
                topic = topic,
                emojiSets = state.emojiSets,
                emojiLoaded = state.emojiSetsLoaded,
                saving = topic.id in state.topicActionsInFlight,
                error = state.topicActionError,
                onDismiss = {
                    editingTopic = null
                    submittedAction = null
                    sawSubmittedInFlight = false
                    component.onClearTopicActionError()
                },
                onSubmit = { title, _, iconEmojiId ->
                    val titleChange = title.takeIf { it != topic.title }
                    val iconChange = when {
                        iconEmojiId == topic.iconEmojiId -> null
                        iconEmojiId == null -> 0L
                        else -> iconEmojiId
                    }
                    if (titleChange == null && iconChange == null) {
                        editingTopic = null
                    } else {
                        submittedAction = topic.id
                        sawSubmittedInFlight = false
                        component.onEditTopic(topic.id, titleChange, iconChange)
                    }
                },
            )
        }
        deletingTopic?.let { topic ->
            TopicDeleteDialog(
                topic = topic,
                deleting = topic.id in state.topicActionsInFlight,
                error = state.topicActionError,
                onDismiss = {
                    deletingTopic = null
                    submittedAction = null
                    sawSubmittedInFlight = false
                    component.onClearTopicActionError()
                },
                onConfirm = {
                    submittedAction = topic.id
                    sawSubmittedInFlight = false
                    component.onDeleteTopic(topic.id)
                },
            )
        }
        if (reorderingPinned) {
            TopicReorderDialog(
                pinnedTopics = ForumIo.sortForumTopics(state.topics)
                    .filter { it.pinned && !it.hidden },
                saving = 0 in state.topicActionsInFlight,
                error = state.topicActionError,
                onDismiss = {
                    reorderingPinned = false
                    submittedAction = null
                    sawSubmittedInFlight = false
                    component.onClearTopicActionError()
                },
                onSave = { order ->
                    submittedAction = 0
                    sawSubmittedInFlight = false
                    component.onReorderPinnedTopics(order)
                },
            )
        }
        notificationsTopic?.let { topic ->
            TopicNotificationsDialog(
                topic = topic,
                settings = state.topicNotifySettings[topic.id],
                loading = topic.id in state.topicNotifyLoading,
                saving = topic.id in state.topicActionsInFlight,
                error = state.topicActionError,
                onDismiss = {
                    notificationsTopic = null
                    component.onClearTopicActionError()
                },
                onLoad = { component.onLoadTopicNotifications(topic.id) },
                onSetNotifications = { settings ->
                    component.onSetTopicNotifications(topic.id, settings)
                },
                onSetMute = { muteUntil -> component.onSetTopicMute(topic.id, muteUntil) },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TopicsList(
    topics: List<ForumTopic>,
    loading: Boolean,
    empty: Boolean,
    hasMore: Boolean,
    onOpen: (ForumTopic) -> Unit,
    onLoadMore: () -> Unit,
    onToggleHidden: (Int, Boolean) -> Unit = { _, _ -> },
    canHideGeneral: Boolean = false,
    canManageTopics: Boolean = false,
    actionsInFlight: Set<Int> = emptySet(),
    onPinTopic: (Int, Boolean) -> Unit = { _, _ -> },
    onEditTopic: (ForumTopic) -> Unit = {},
    onDeleteTopic: (ForumTopic) -> Unit = {},
    onTopicNotifications: (ForumTopic) -> Unit = {},
    modifier: Modifier = Modifier,
    topContentPadding: Dp = 0.dp,
) {
    when {
        loading -> MessageListSkeleton(
            modifier = modifier
                .fillMaxSize()
                .padding(top = topContentPadding),
        )
        empty -> Box(
            modifier = modifier
                .fillMaxSize()
                .padding(top = topContentPadding)
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.dialog_topics_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        else -> {
            val density = LocalDensity.current
            val hiddenTopics = remember(topics) {
                ForumIo.sortForumTopics(topics).filter { it.hidden }
            }
            val visibleTopics = remember(topics) {
                ForumIo.sortForumTopics(topics).filter { !it.hidden }
            }
            val hiddenCount = hiddenTopics.size
            var pullState by remember { mutableStateOf(ForumIo.ArchivePullState()) }
            LaunchedEffect(hiddenCount) {
                if (hiddenCount <= 0) pullState = ForumIo.ArchivePullState()
            }
            val listState = rememberLazyListState()
            val rowHeightPx = with(density) { 72.dp.toPx() }
            val snapPx = with(density) { 48.dp.toPx() }
            val peekPx = remember { Animatable(0f) }
            val peekTarget = ForumIo.archivePeekPx(
                hiddenCount = hiddenCount,
                revealed = pullState.revealed,
                pulledPx = pullState.pulledPx,
                rowHeightPx = rowHeightPx,
            )
            val animations = animationsEnabled()
            LaunchedEffect(peekTarget, pullState.revealed, pullState.pulledPx, animations) {
                if (!animations || ForumIo.archivePullFollowsFinger(pullState)) {
                    peekPx.snapTo(peekTarget)
                } else {
                    peekPx.animateTo(
                        peekTarget,
                        spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    )
                }
            }
            val pull = remember(hiddenCount, snapPx) {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        val atTop = listState.firstVisibleItemIndex == 0 &&
                            listState.firstVisibleItemScrollOffset == 0
                        val before = pullState
                        val next = ForumIo.archivePullOnScroll(
                            state = before,
                            atTop = atTop,
                            hiddenCount = hiddenCount,
                            deltaY = available.y,
                            snapPx = snapPx,
                        )
                        if (next != before) pullState = next
                        val consumed = when {
                            next.revealed && !before.revealed -> available.y
                            next.pulledPx != before.pulledPx -> available.y
                            else -> 0f
                        }
                        return Offset(0f, consumed)
                    }

                    override suspend fun onPreFling(available: Velocity): Velocity {
                        val released = ForumIo.archivePullOnRelease(pullState)
                        if (released != pullState) pullState = released
                        return if (released.pulledPx == 0f && !released.revealed) {
                            available
                        } else {
                            Velocity.Zero
                        }
                    }

                    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                        val released = ForumIo.archivePullOnRelease(pullState)
                        if (released != pullState) pullState = released
                        return Velocity.Zero
                    }
                }
            }
            LaunchedEffect(listState, hasMore, visibleTopics.size) {
                snapshotFlow {
                    val info = listState.layoutInfo
                    val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                    last >= visibleTopics.lastIndex - 3
                }.collect { nearEnd ->
                    if (nearEnd && hasMore) onLoadMore()
                }
            }
            val peekDp = with(density) { peekPx.value.toDp() }
            LazyColumn(
                modifier = modifier
                    .fillMaxSize()
                    .nestedScroll(pull).verticalFadingEdges(listState, topInset = topContentPadding),
                state = listState,
                contentPadding = PaddingValues(top = topContentPadding, bottom = 16.dp),
            ) {
                if (hiddenCount > 0) {
                    item(key = "archive-peek", contentType = "topic-archive") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(peekDp)
                                .clipToBounds(),
                        ) {
                            Column {
                                hiddenTopics.forEach { topic ->
                                    TopicRow(
                                        topic = topic,
                                        canHideGeneral = canHideGeneral,
                                        canManageTopics = canManageTopics,
                                        actionInFlight = topic.id in actionsInFlight,
                                        onClick = { onOpen(topic) },
                                        onToggleHidden = { id, hidden ->
                                            if (hidden) pullState = ForumIo.ArchivePullState()
                                            onToggleHidden(id, hidden)
                                        },
                                        onPinTopic = onPinTopic,
                                        onEditTopic = onEditTopic,
                                        onDeleteTopic = onDeleteTopic,
                                        onTopicNotifications = onTopicNotifications,
                                    )
                                }
                            }
                        }
                    }
                }
                itemsIndexed(visibleTopics, key = { _, it -> it.id }, contentType = { _, _ -> "topic" }) { index, topic ->
                    TopicRow(
                        modifier = listItemMotion(index = index),
                        topic = topic,
                        canHideGeneral = canHideGeneral,
                        canManageTopics = canManageTopics,
                        actionInFlight = topic.id in actionsInFlight,
                        onClick = { onOpen(topic) },
                        onToggleHidden = { id, hidden ->
                            if (hidden) pullState = ForumIo.ArchivePullState()
                            onToggleHidden(id, hidden)
                        },
                        onPinTopic = onPinTopic,
                        onEditTopic = onEditTopic,
                        onDeleteTopic = onDeleteTopic,
                        onTopicNotifications = onTopicNotifications,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TopicRow(
    topic: ForumTopic,
    onClick: () -> Unit,
    onToggleHidden: (Int, Boolean) -> Unit = { _, _ -> },
    canHideGeneral: Boolean = false,
    canManageTopics: Boolean = false,
    actionInFlight: Boolean = false,
    onPinTopic: (Int, Boolean) -> Unit = { _, _ -> },
    onEditTopic: (ForumTopic) -> Unit = {},
    onDeleteTopic: (ForumTopic) -> Unit = {},
    onTopicNotifications: (ForumTopic) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    val muteUntil = topic.muteUntil
    val unreadLabel = buildString {
        if (topic.unreadCount > 0) {
            append(stringResource(R.string.dialog_topic_unread, topic.unreadCount))
        }
        if (topic.unreadMentionsCount > 0) {
            if (isNotEmpty()) append(" · ")
            append(stringResource(R.string.dialog_topic_mentions, topic.unreadMentionsCount))
        }
    }
    val description = buildString {
        append(topic.title)
        if (topic.pinned) {
            append(" · ")
            append(stringResource(R.string.dialog_topic_pinned))
        }
        if (topic.closed) {
            append(" · ")
            append(stringResource(R.string.dialog_topic_closed))
        }
        if (topic.hidden) {
            append(" · ")
            append(stringResource(R.string.dialog_topic_hidden))
        }
        if (muteUntil != null &&
            muteUntil > (System.currentTimeMillis() / 1000L).toInt()
        ) {
            append(" · ")
            append(stringResource(R.string.dialog_topic_muted))
        }
        if (unreadLabel.isNotEmpty()) {
            append(" · ")
            append(unreadLabel)
        }
    }
    Box(modifier) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = { menu = true },
            )
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(modifier = Modifier.width(52.dp), contentAlignment = Alignment.Center) {
            TopicIcon(topic)
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (topic.pinned) {
                    Icon(
                        imageVector = Icons.Outlined.PushPin,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = topic.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (topic.closed) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val preview = topic.lastMessagePreview
            if (!preview.isNullOrBlank()) {
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            if (actionInFlight) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp))
            }
            if (muteUntil != null &&
                muteUntil > (System.currentTimeMillis() / 1000L).toInt()
            ) {
                Icon(
                    imageVector = Icons.Outlined.NotificationsOff,
                    contentDescription = stringResource(R.string.dialog_topic_muted),
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (topic.unreadMentionsCount > 0) {
                Text(
                    text = "@${topic.unreadMentionsCount}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            UnreadBadge(count = topic.unreadCount, muted = false)
        }
    }
        AppDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            if (canManageTopics && !topic.isGeneral) {
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(
                                if (topic.pinned) {
                                    R.string.dialog_unpin_message
                                } else {
                                    R.string.dialog_pin_message
                                },
                            ),
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Outlined.PushPin, contentDescription = null)
                    },
                    onClick = {
                        menu = false
                        onPinTopic(topic.id, !topic.pinned)
                    },
                )
            }
            if (canManageTopics) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.dialog_edit)) },
                    leadingIcon = {
                        Icon(Icons.Outlined.Edit, contentDescription = null)
                    },
                    onClick = {
                        menu = false
                        onEditTopic(topic)
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.dialog_topic_notifications)) },
                leadingIcon = {
                    Icon(Icons.Outlined.Notifications, contentDescription = null)
                },
                onClick = {
                    menu = false
                    onTopicNotifications(topic)
                },
            )
            if (topic.isGeneral && canHideGeneral) {
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(
                                if (topic.hidden) R.string.dialog_topic_show_general
                                else R.string.dialog_topic_hide_general,
                            ),
                        )
                    },
                    leadingIcon = {
                        Icon(
                            if (topic.hidden) {
                                Icons.Outlined.Visibility
                            } else {
                                Icons.Outlined.VisibilityOff
                            },
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        menu = false
                        onToggleHidden(topic.id, !topic.hidden)
                    },
                )
            }
            if (canManageTopics && !topic.isGeneral) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.dialog_delete),
                            color = MaterialTheme.colorScheme.error,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                    },
                    onClick = {
                        menu = false
                        onDeleteTopic(topic)
                    },
                )
            }
        }
    }
}

@Composable
internal fun TopicIcon(topic: ForumTopic) {
    val emojiId = topic.iconEmojiId
    if (emojiId != null && emojiId != 0L) {
        CustomEmojiGlyph(documentId = emojiId, size = 28.dp)
        return
    }
    val fill = Color(0xFF000000L or (topic.iconColor.toLong() and 0xFFFFFF))
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(fill),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = topic.title.firstOrNull()?.uppercaseChar()?.toString() ?: "#",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
        )
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TopicsListPreview() {
    MonogramTheme {
        TopicsList(
            topics = listOf(
                ForumTopic(id = 1, title = "General", unreadCount = 2, pinned = true),
                ForumTopic(
                    id = 8,
                    title = "Bugs",
                    unreadCount = 4,
                    unreadMentionsCount = 1,
                    lastMessagePreview = "Need a repro",
                    iconColor = 0x6FB9F0,
                ),
                ForumTopic(id = 9, title = "Closed", closed = true),
            ),
            loading = false,
            empty = false,
            hasMore = false,
            onOpen = {},
            onLoadMore = {},
        )
    }
}
