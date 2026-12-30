package id.vern.zetagram.feature.folders.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.common.ChatLock
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.Folder
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.ui.AppearanceSettings
import id.vern.zetagram.core.ui.DownloadSettings
import id.vern.zetagram.core.ui.FolderIcon
import id.vern.zetagram.core.ui.FolderIconSettings
import id.vern.zetagram.core.ui.components.AppStatusBanner
import id.vern.zetagram.core.ui.components.AppTopBarScrollLayout
import id.vern.zetagram.core.ui.components.AppSyncStatus
import id.vern.zetagram.core.ui.components.FolderIconPickerSheet
import id.vern.zetagram.core.ui.components.ItemPosition
import id.vern.zetagram.core.ui.components.MonogramPlaceholder
import id.vern.zetagram.core.ui.components.PeerPickerRow
import id.vern.zetagram.core.ui.components.SearchField
import id.vern.zetagram.core.ui.components.peerStatusLabel
import id.vern.zetagram.core.ui.components.rememberPeerStatusNow
import id.vern.zetagram.core.ui.components.SectionHeader
import id.vern.zetagram.core.ui.components.SettingsCard
import id.vern.zetagram.core.ui.components.SettingsGroupCorner
import id.vern.zetagram.core.ui.components.SettingsGroupGap
import id.vern.zetagram.core.ui.components.SettingsTile
import id.vern.zetagram.core.ui.components.listItemMotion
import id.vern.zetagram.core.ui.components.verticalFadingEdges
import id.vern.zetagram.feature.folders.FoldersComponent
import id.vern.zetagram.feature.folders.FoldersStore
import id.vern.zetagram.feature.folders.R
import id.vern.zetagram.feature.folders.SharedFolderActions

private val FolderRowIconSize = 40.dp
private val FolderRowHeight = 64.dp

@Composable
fun FoldersListScreen(
    state: FoldersStore.State,
    accountUserId: Long?,
    innerPadding: PaddingValues,
    onMove: (Int, Int) -> Unit,
    onCommitOrder: () -> Unit,
    onOpen: (Folder) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    loadFolderTags: (suspend () -> id.vern.zetagram.core.common.Outcome<id.vern.zetagram.core.models.FolderTags>)? = null,
    setFolderTagsEnabled: (suspend (Boolean) -> id.vern.zetagram.core.common.Outcome<Unit>)? = null,
    setFolderColor: (suspend (Int, Int?) -> id.vern.zetagram.core.common.Outcome<Unit>)? = null,
    loadSuggestedFolders: (suspend () -> id.vern.zetagram.core.common.Outcome<List<id.vern.zetagram.core.models.SuggestedFolder>>)? = null,
    addSuggestedFolder: (suspend (String) -> id.vern.zetagram.core.common.Outcome<Unit>)? = null,
) {
    val appearance by AppearanceSettings.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    remember(context) { FolderIconSettings.install(context.applicationContext) }
    val folderIconRevision by FolderIconSettings.revision.collectAsStateWithLifecycle()
    val folderIcons =
        remember(folderIconRevision, accountUserId) {
            accountUserId?.let { FolderIconSettings.iconsFor(it) } ?: emptyMap()
        }
    val rows = state.reorderableFolders
    // Moving All chats (the default folder) is Premium; reordering own
    // folders stays free, so free accounts cannot cross the All chats row.
    val download by DownloadSettings.state.collectAsStateWithLifecycle()
    val allChatsIndex = rows.indexOfFirst { it.id == 0 }
    AppTopBarScrollLayout(
        modifier = modifier.fillMaxSize(),
        header = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = innerPadding.calculateTopPadding()),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface),
                ) {
                    AppStatusBanner(sync = AppSyncStatus.Hidden, error = state.error, onRetry = onRetry)
                }
            }
        },
    ) { headerHeight ->
        Box(Modifier.fillMaxSize()) {
            when {
                !state.loaded -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = headerHeight),
                    ) {
                        FoldersSkeleton()
                    }
                }

                state.folders.isEmpty() && state.error == null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = headerHeight),
                    ) {
                        FoldersEmptyState()
                    }
                }

                else -> {
                    val listState = rememberLazyListState()
                    LazyColumn(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .wrapContentWidth(Alignment.CenterHorizontally)
                                .widthIn(max = 720.dp).verticalFadingEdges(listState, topInset = headerHeight),
                        state = listState,
                        contentPadding =
                            PaddingValues(
                                start = 16.dp,
                                top = headerHeight + 8.dp,
                                end = 16.dp,
                                bottom =
                                    WindowInsets.navigationBars
                                        .asPaddingValues()
                                        .calculateBottomPadding() + 16.dp,
                            ),
                        verticalArrangement = Arrangement.spacedBy(SettingsGroupGap),
                    ) {
                        item(key = "folders-show-all-toggle") {
                            SettingsCard(position = ItemPosition.STANDALONE) {
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = FolderRowHeight)
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier =
                                            Modifier
                                                .size(FolderRowIconSize)
                                                .background(
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                                    shape = CircleShape,
                                                ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Folder,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp),
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    Spacer(Modifier.width(16.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.folders_show_all_chats),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    Switch(
                                        checked = appearance.showAllChats,
                                        onCheckedChange = { AppearanceSettings.setShowAllChats(it) },
                                    )
                                }
                            }
                        }
                        rows.forEachIndexed { index, folder ->
                            if (folder.id == 0 && !appearance.showAllChats) return@forEachIndexed
                            item(key = "folder-${folder.id}", contentType = "folder-row") {
                                val count =
                                    if (folder.id == 0) {
                                        remember(state.chats) { state.allChatsCount }
                                    } else {
                                        remember(state.chats, folder) { state.count(folder) }
                                    }
                                FolderRow(
                                    folder = folder,
                                    icon = folderIcons[folder.id]?.imageVector ?: Icons.Outlined.Folder,
                                    count = count,
                                    canReorder = rows.size > 1 &&
                                        (download.premium != false || folder.id != 0),
                                    onMove = { delta ->
                                        val target = index + delta
                                        val crossesAllChats = download.premium == false &&
                                            allChatsIndex >= 0 &&
                                            ((index < allChatsIndex && target >= allChatsIndex) ||
                                                (index > allChatsIndex && target <= allChatsIndex))
                                        if (!crossesAllChats) onMove(index, target)
                                    },
                                    onCommitOrder = onCommitOrder,
                                    onOpen = if (folder.id > 1) ({ onOpen(folder) }) else null,
                                    modifier = listItemMotion(index = index),
                                )
                            }
                        }
                        if (loadFolderTags != null && setFolderTagsEnabled != null &&
                            setFolderColor != null && loadSuggestedFolders != null &&
                            addSuggestedFolder != null
                        ) {
                            item(key = "folders-tags-suggested") {
                                FolderTagsAndSuggestedSection(
                                    folders = state.userFolders,
                                    loadTags = loadFolderTags,
                                    setTagsEnabled = setFolderTagsEnabled,
                                    setFolderColor = setFolderColor,
                                    loadSuggested = loadSuggestedFolders,
                                    addSuggested = addSuggestedFolder,
                                    onFoldersChanged = onRetry,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderRow(
    folder: Folder,
    icon: ImageVector,
    count: Int,
    canReorder: Boolean,
    onMove: (Int) -> Unit,
    onCommitOrder: () -> Unit,
    onOpen: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val dragAccumulator = remember { mutableFloatStateOf(0f) }
    val move = rememberUpdatedState(onMove)
    val commitOrder = rememberUpdatedState(onCommitOrder)
    val threshold = with(androidx.compose.ui.platform.LocalDensity.current) { FolderRowHeight.toPx() / 2f }
    val title =
        if (folder.id == 0) {
            stringResource(R.string.folders_all_chats)
        } else {
            folder.title.ifBlank { stringResource(R.string.folders_new) }
        }
    SettingsCard(modifier = modifier, position = ItemPosition.STANDALONE) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = FolderRowHeight)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(FolderRowIconSize)
                        .background(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            shape = CircleShape,
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.folders_chat_count, count),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (canReorder) {
                Box(
                    modifier =
                        Modifier
                            .size(40.dp)
                            .pointerInput(folder.id, threshold) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    down.consume()
                                    dragAccumulator.value = 0f
                                    try {
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull() ?: break
                                            if (!change.pressed) break
                                            val dy = change.positionChange().y
                                            change.consume()
                                            dragAccumulator.value += dy
                                            if (dragAccumulator.value <= -threshold) {
                                                dragAccumulator.value = 0f
                                                move.value(-1)
                                            } else if (dragAccumulator.value >= threshold) {
                                                dragAccumulator.value = 0f
                                                move.value(1)
                                            }
                                        }
                                    } finally {
                                        dragAccumulator.value = 0f
                                        commitOrder.value()
                                    }
                                }
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DragHandle,
                        contentDescription = stringResource(R.string.folders_reorder),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun FoldersSkeleton() {
    val description = stringResource(R.string.folders_loading)
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .semantics { contentDescription = description },
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(SettingsGroupCorner),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column {
                repeat(4) { index ->
                    if (index > 0) {
                        Box(
                            modifier =
                                Modifier
                                    .padding(start = 16.dp)
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                        )
                    }
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(FolderRowHeight)
                                .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MonogramPlaceholder(
                            modifier = Modifier.size(FolderRowIconSize),
                            shape = CircleShape,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            MonogramPlaceholder(
                                modifier = Modifier.fillMaxWidth(0.44f).height(14.dp),
                                shape = MaterialTheme.shapes.extraSmall,
                            )
                            Spacer(Modifier.height(6.dp))
                            MonogramPlaceholder(
                                modifier = Modifier.fillMaxWidth(0.22f).height(11.dp),
                                shape = MaterialTheme.shapes.extraSmall,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FoldersEmptyState() {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Folder,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.folders_empty),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
fun FoldersEditorScreen(
    folder: Folder,
    chats: List<Chat>,
    accountUserId: Long?,
    innerPadding: PaddingValues,
    onChange: (Folder) -> Unit,
    onDelete: (Folder) -> Unit,
    modifier: Modifier = Modifier,
    sharedState: FoldersComponent.SharedFolderState? = null,
    sharedActions: SharedFolderActions? = null,
) {
    // Same local per-account icon choice as the folder long-press menu; until the
    // account is known the row stays hidden rather than storing under a wrong account.
    val context = LocalContext.current
    remember(context) { FolderIconSettings.install(context.applicationContext) }
    val folderIconRevision by FolderIconSettings.revision.collectAsStateWithLifecycle()
    val currentFolderIcon =
        remember(folderIconRevision, accountUserId, folder.id) {
            accountUserId?.let { FolderIconSettings.iconFor(it, folder.id) } ?: FolderIcon.Forum
        }
    var folderIconPickerOpen by rememberSaveable(folder.id) { mutableStateOf(false) }
    var includeQuery by rememberSaveable { mutableStateOf("") }
    val excludeQueryState = rememberSaveable { mutableStateOf("") }
    var excludeQuery by excludeQueryState
    val chatLock by ChatLock.state.collectAsStateWithLifecycle()
    val hiddenLockedIds = if (chatLock.sessionUnlocked) emptySet() else chatLock.lockedIds
    val includeSelected = remember(folder.chatIds) { folder.chatIds.toSet() }
    val includeRows = remember(chats, includeSelected, includeQuery, hiddenLockedIds) {
        folderChatRows(chats, includeSelected, includeQuery, hiddenLockedIds)
    }
    val excludeSelected = remember(folder.excludeChatIds) { folder.excludeChatIds.toSet() }
    val excludeRows = remember(chats, excludeSelected, excludeQuery, hiddenLockedIds) {
        folderChatRows(chats, excludeSelected, excludeQuery, hiddenLockedIds)
    }
    val includeHeading = stringResource(R.string.folders_include_chats)
    val includeEmpty = stringResource(R.string.folders_include_empty)
    val excludeHeading = stringResource(R.string.folders_exclude_chats)
    val excludeEmpty = stringResource(R.string.folders_exclude_empty)
    val includeTypes =
        listOf(
            FolderTypeChip(
                label = stringResource(R.string.folders_include_contacts),
                icon = Icons.Outlined.Person,
                selected = folder.includeContacts,
                onToggle = { onChange(folder.copy(includeContacts = !folder.includeContacts)) },
            ),
            FolderTypeChip(
                label = stringResource(R.string.folders_include_non_contacts),
                icon = Icons.Outlined.PersonAdd,
                selected = folder.includeNonContacts,
                onToggle = { onChange(folder.copy(includeNonContacts = !folder.includeNonContacts)) },
            ),
            FolderTypeChip(
                label = stringResource(R.string.folders_include_groups),
                icon = Icons.Outlined.Groups,
                selected = folder.includeGroups,
                onToggle = { onChange(folder.copy(includeGroups = !folder.includeGroups)) },
            ),
            FolderTypeChip(
                label = stringResource(R.string.folders_include_channels),
                icon = Icons.Outlined.Campaign,
                selected = folder.includeChannels,
                onToggle = { onChange(folder.copy(includeChannels = !folder.includeChannels)) },
            ),
            FolderTypeChip(
                label = stringResource(R.string.folders_include_bots),
                icon = Icons.Outlined.SmartToy,
                selected = folder.includeBots,
                onToggle = { onChange(folder.copy(includeBots = !folder.includeBots)) },
            ),
        )
    val listState2 = rememberLazyListState()
    LazyColumn(
        modifier =
            modifier
                .fillMaxSize()
                .wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = 720.dp).verticalFadingEdges(listState2, topInset = innerPadding.calculateTopPadding()),
        state = listState2,
        contentPadding =
            PaddingValues(
                start = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                end = 16.dp,
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item(key = "name-heading") { SectionHeader(stringResource(R.string.folders_name)) }
        item(key = "name-fields") {
            OutlinedTextField(
                value = folder.title,
                onValueChange = { onChange(folder.copy(title = it)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = MaterialTheme.shapes.extraLarge,
            )
        }
        // Visible entry for the same picker the folder long-press menu opens, so the
        // icon can be changed from the editor without discovering the long press.
        // Only a custom folder can carry a chosen icon: All chats and the archive
        // keep their fixed icons.
        if (folder.id > 0 && accountUserId != null) {
            item(key = "icon-row") {
                SettingsTile(
                    modifier = Modifier.padding(top = SettingsGroupGap),
                    icon = currentFolderIcon.imageVector,
                    title = stringResource(R.string.folders_folder_icon_change),
                    iconColor = MaterialTheme.colorScheme.primary,
                    position = ItemPosition.STANDALONE,
                    onClick = { folderIconPickerOpen = true },
                    trailingContent = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
            }
        }
        item(key = "types-heading") { SectionHeader(stringResource(R.string.folders_include_types)) }
        item(key = "types") {
            SettingsCard(position = ItemPosition.STANDALONE) {
                FlowRow(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    includeTypes.forEach { chip ->
                        FilterChip(
                            selected = chip.selected,
                            onClick = chip.onToggle,
                            label = { Text(chip.label) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (chip.selected) Icons.Outlined.Check else chip.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                        )
                    }
                }
            }
        }
        item(key = "exclude-heading") { SectionHeader(stringResource(R.string.folders_exclude)) }
        item(key = "exclude-muted", contentType = "switch-row") {
            FolderSwitchRow(
                icon = Icons.Outlined.NotificationsOff,
                title = stringResource(R.string.folders_exclude_muted),
                checked = folder.excludeMuted,
                position = ItemPosition.TOP,
                onToggle = { onChange(folder.copy(excludeMuted = it)) },
            )
        }
        item(key = "exclude-read", contentType = "switch-row") {
            FolderSwitchRow(
                icon = Icons.Outlined.DoneAll,
                title = stringResource(R.string.folders_exclude_read),
                checked = folder.excludeRead,
                position = ItemPosition.MIDDLE,
                onToggle = { onChange(folder.copy(excludeRead = it)) },
            )
        }
        item(key = "exclude-archived", contentType = "switch-row") {
            FolderSwitchRow(
                icon = Icons.Outlined.Inventory2,
                title = stringResource(R.string.folders_exclude_archived),
                checked = folder.excludeArchived,
                position = ItemPosition.BOTTOM,
                onToggle = { onChange(folder.copy(excludeArchived = it)) },
            )
        }
        folderChatPicker(
            heading = includeHeading,
            emptyHint = includeEmpty,
            query = includeQuery,
            onQueryChange = { includeQuery = it },
            selected = includeSelected,
            rows = includeRows,
            keyPrefix = "inc",
            onToggle = { chat ->
                val included = chat.id in includeSelected
                onChange(
                    folder.copy(
                        chatIds =
                            if (included) {
                                folder.chatIds.filterNot { it == chat.id }
                            } else {
                                folder.chatIds + chat.id
                            },
                    ),
                )
            },
        )
        folderChatPicker(
            heading = excludeHeading,
            emptyHint = excludeEmpty,
            query = excludeQuery,
            onQueryChange = { excludeQuery = it },
            selected = excludeSelected,
            rows = excludeRows,
            keyPrefix = "exc",
            onToggle = { chat ->
                val excluded = chat.id in excludeSelected
                onChange(
                    folder.copy(
                        excludeChatIds =
                            if (excluded) {
                                folder.excludeChatIds.filterNot { it == chat.id }
                            } else {
                                folder.excludeChatIds + chat.id
                            },
                    ),
                )
            },
        )
        if (folder.id > 1 && sharedActions != null) {
            item(key = "shared-folder") {
                SharedFolderSection(
                    folder = folder,
                    chats = chats,
                    state = sharedState,
                    actions = sharedActions,
                )
            }
        }
        if (folder.id > 1) {
            item(key = "delete") {
                Spacer(Modifier.height(16.dp))
                TextButton(
                    onClick = { onDelete(folder) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.folders_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
    if (folderIconPickerOpen && folder.id > 0 && accountUserId != null) {
        FolderIconPickerSheet(
            title = stringResource(R.string.folders_folder_icon),
            folderLabel = folder.title.ifBlank { stringResource(R.string.folders_new) },
            selected = currentFolderIcon,
            onDismiss = { folderIconPickerOpen = false },
            onPick = { icon ->
                FolderIconSettings.setIcon(accountUserId, folder.id, icon)
                folderIconPickerOpen = false
            },
        )
    }
}

private data class FolderTypeChip(
    val label: String,
    val icon: ImageVector,
    val selected: Boolean,
    val onToggle: () -> Unit,
)

@Composable
private fun FolderSwitchRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    position: ItemPosition,
    onToggle: (Boolean) -> Unit,
) {
    SettingsTile(
        icon = icon,
        title = title,
        iconColor = MaterialTheme.colorScheme.secondary,
        position = position,
        onClick = { onToggle(!checked) },
        trailingContent = {
            Switch(checked = checked, onCheckedChange = onToggle)
        },
    )
}

private fun androidx.compose.foundation.lazy.LazyListScope.folderChatPicker(
    heading: String,
    emptyHint: String,
    query: String,
    onQueryChange: (String) -> Unit,
    selected: Set<PeerId>,
    rows: List<Chat>,
    keyPrefix: String,
    onToggle: (Chat) -> Unit,
) {
    item(key = "$keyPrefix-heading", contentType = "section-header") { SectionHeader(heading) }
    item(key = "$keyPrefix-search", contentType = "search-field") {
        SearchField(
            query = query,
            onQueryChanged = onQueryChange,
            placeholder = stringResource(R.string.folders_search_chats),
            closeLabel = stringResource(R.string.folders_clear_search),
        )
    }
    if (rows.isEmpty()) {
        item(key = "$keyPrefix-empty", contentType = "empty-hint") {
            Text(
                text = emptyHint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
    } else {
        itemsIndexed(
            rows,
            key = { _, chat -> "$keyPrefix-${chat.id.value}" },
            contentType = { _, _ -> "chat-picker-row" },
        ) { _, chat ->
            val presenceNow = rememberPeerStatusNow(chat.peerStatus, chat.peerStatusAt)
            PeerPickerRow(
                title = chat.title.ifBlank { stringResource(R.string.folders_untitled_chat) },
                subtitle = peerStatusLabel(chat.peerStatus, chat.peerStatusAt, presenceNow)
                    ?: stringResource(
                        when {
                            chat.isChannel -> R.string.folders_shared_kind_channel
                            chat.isGroup -> R.string.folders_shared_kind_group
                            chat.isBot -> R.string.folders_shared_kind_bot
                            else -> R.string.folders_shared_kind_user
                        },
                    ),
                selected = chat.id in selected,
                onClick = { onToggle(chat) },
            )
        }
    }
}

private fun folderChatRows(
    chats: List<Chat>,
    selected: Set<PeerId>,
    query: String,
    hiddenLockedIds: Set<Long> = emptySet(),
): List<Chat> {
    // Locked chats stay unnamed here too, even when a folder already contains them.
    val visible = chats.filter { it.id.value !in hiddenLockedIds }
    val chosen = visible.filter { it.id in selected }
    val needle = query.trim()
    if (needle.isEmpty()) return chosen
    val matches = visible.filter { it.title.contains(needle, ignoreCase = true) }
    return (
        chosen.filter { it.title.contains(needle, ignoreCase = true) } +
            matches.filter { it.id !in selected }
    ).distinctBy { it.id.value }.take(24)
}
