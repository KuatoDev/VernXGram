package id.vern.zetagram.feature.dialog.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Forward
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import id.vern.zetagram.network.http.MediaRepository
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.DisplayedChatAction
import id.vern.zetagram.core.models.ForumTopicsView
import id.vern.zetagram.core.models.displayedChatAction
import id.vern.zetagram.core.models.peerAvatarCacheKey
import id.vern.zetagram.core.ui.ForumTopicsViewSettings
import id.vern.zetagram.core.ui.components.AppSyncStatus
import id.vern.zetagram.core.ui.components.LocalNavChatMorphEnabled
import id.vern.zetagram.core.ui.components.LocalNavMorphWindow
import id.vern.zetagram.core.ui.components.LocalNavSharedActive
import id.vern.zetagram.core.ui.components.OnlineLeaseExpiry
import id.vern.zetagram.core.ui.components.PeerAvatar
import id.vern.zetagram.core.ui.components.PeerPresence
import id.vern.zetagram.core.ui.components.SponsorBadge
import id.vern.zetagram.core.ui.components.TypingDots
import id.vern.zetagram.core.ui.components.liveActionTransition
import id.vern.zetagram.core.ui.components.navChatAvatarKey
import id.vern.zetagram.core.ui.components.navChatTitleKey
import id.vern.zetagram.core.ui.components.navSharedBounds
import id.vern.zetagram.core.ui.components.peerStatusLabel
import id.vern.zetagram.core.ui.components.rememberPeerStatusNow
import id.vern.zetagram.core.ui.components.typingStatusText
import id.vern.zetagram.core.ui.components.uiLabel
import id.vern.zetagram.core.ui.rememberCacheGeneration
import id.vern.zetagram.core.ui.rememberEnsuredFile
import id.vern.zetagram.core.ui.rememberStrippedPreview
import id.vern.zetagram.feature.dialog.DialogComponent
import id.vern.zetagram.feature.dialog.DialogStore
import id.vern.zetagram.feature.dialog.R
import id.vern.zetagram.network.http.MediaPriority
import id.vern.zetagram.network.http.peerPhotoSmallCacheKey
import id.vern.zetagram.core.ui.AppAnimatedContent
import id.vern.zetagram.core.ui.animationsEnabled
import id.vern.zetagram.core.ui.menu.AppDropdownMenu
import id.vern.zetagram.core.ui.components.AppTopBar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DialogTopBar(
    component: DialogComponent,
    state: DialogStore.State,
    title: String,
    syncStatus: AppSyncStatus,
    showSearch: Boolean,
    onToggleSearch: () -> Unit,
    onOpenEmojiStatus: (Long) -> Unit,
    selectedMessageCount: Int,
    onTranslateSelected: (() -> Unit)?,
    canForwardSelected: Boolean,
    canDeleteSelected: Boolean,
    onClearSelectedMessages: () -> Unit,
    onForwardSelectedMessages: () -> Unit,
    onDeleteSelectedMessages: () -> Unit,
) {
    val hasScheduledMessages by component.hasScheduledMessages.collectAsStateWithLifecycle(
        initialValue = false,
    )
    val topicsViewRevision by ForumTopicsViewSettings.revision.collectAsStateWithLifecycle()
    val topicsView = remember(topicsViewRevision, state.chatId.value) {
        ForumTopicsViewSettings.viewFor(state.chatId.value)
    }
    if (selectedMessageCount > 0) {
        AppTopBar(
            windowInsets = WindowInsets.statusBars,
            title = {
                Text(
                    text = pluralStringResource(
                        R.plurals.dialog_messages_selected,
                        selectedMessageCount,
                        selectedMessageCount,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            navigationIcon = {
                IconButton(onClick = onClearSelectedMessages) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.dialog_cancel),
                    )
                }
            },
            actions = {
                if (onTranslateSelected != null) {
                    IconButton(onClick = onTranslateSelected) {
                        Icon(
                            Icons.Outlined.Translate,
                            stringResource(R.string.dialog_tools_translate)
                        )
                    }
                }
                if (canDeleteSelected) {
                    IconButton(onClick = onDeleteSelectedMessages) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.dialog_delete),
                        )
                    }
                }
                IconButton(
                    enabled = canForwardSelected,
                    onClick = onForwardSelectedMessages,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Forward,
                        contentDescription = stringResource(R.string.dialog_forward),
                    )
                }
            },
        )
        return
    }
    CompositionLocalProvider(
        LocalDialogMedia provides component.mediaRepository,
    ) {
        val mediaRepository = component.mediaRepository
        val userDownloads by remember(mediaRepository) {
            mediaRepository?.userDownloads ?: MutableStateFlow(emptyMap())
        }.collectAsStateWithLifecycle()
        var showDownloads by remember { mutableStateOf(false) }
        var showSecretChat by remember { mutableStateOf(component.openSecretChatInitially) }
        Column(modifier = Modifier.fillMaxWidth()) {
            AppTopBar(
                windowInsets = WindowInsets.statusBars,
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.clickable(onClick = component::onOpenProfile),
                    ) {
                        if (state.inForumTopic) {
                            TopicIcon(
                                id.vern.zetagram.core.models.ForumTopic(
                                    id = state.threadTopId,
                                    title = title,
                                    iconColor = state.topicIconColor,
                                    iconEmojiId = state.topicIconEmojiId,
                                ),
                            )
                        } else {
                            val key = peerAvatarCacheKey(state.chatId, state.photoCacheKey)
                            val generation = remember(mediaRepository, key) {
                                mediaRepository?.cacheGeneration(
                                    listOf(
                                        key, peerPhotoSmallCacheKey(key)
                                    )
                                )
                            }
                            val chatAvatar = rememberEnsuredFile(
                                generation = rememberCacheGeneration(generation),
                                identity = Triple(mediaRepository, state.chatId, key),
                                resolve = { mediaRepository?.cachedFile(key) },
                                ensure = {
                                    val repo = mediaRepository ?: return@rememberEnsuredFile null
                                    when (val result = repo.ensureLocalAvatar(
                                        state.chatId, key, MediaPriority.VISIBLE
                                    )) {
                                        is Outcome.Ok -> result.value
                                        is Outcome.Err -> null
                                    }
                                },
                            )
                            PeerAvatar(
                                title = title,
                                modifier = Modifier.navSharedBounds(
                                    navChatAvatarKey(state.chatId.value),
                                    enterFromShared = true,
                                    chatPairTravel = true,
                                ),
                                size = 38.dp,
                                imageFile = chatAvatar,
                                previewBytes = rememberStrippedPreview(
                                    Triple(
                                        mediaRepository,
                                        state.chatId,
                                        state.photoCacheKey,
                                    ),
                                ) {
                                    component.mediaRepository?.peerInlineThumbJpeg(
                                        state.chatId,
                                        state.photoCacheKey,
                                    )
                                },
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .navSharedBounds(
                                            navChatTitleKey(state.chatId.value),
                                            enterFromShared = true,
                                            chatPairTravel = true,
                                        ),
                                )
                                SponsorBadge(peerId = state.chatId.value, size = 18.dp)
                                state.emojiStatusDocumentId?.let { documentId ->
                                    CustomEmojiGlyph(
                                        documentId = documentId,
                                        size = 18.dp,
                                        onClick = { onOpenEmojiStatus(documentId) },
                                    )
                                }
                            }
                            DialogStatusLine(
                                chatId = state.chatId.value,
                                enabled = !state.isSelf,
                                status = state.peerStatus,
                                statusAt = state.peerStatusAt,
                                onExpired = component::onRefreshPresence,
                                typing = displayedChatAction(
                                    state.typingUsers.values,
                                    named = state.isGroup || state.isChannel,
                                ),
                                syncLabel = syncStatus.uiLabel(),
                                stats = chatStatsSubtitle(
                                    isChannel = state.isChannel,
                                    isGroup = state.isGroup,
                                    members = state.membersCount,
                                    online = state.onlineCount,
                                ),
                                channelLabel = stringResource(R.string.dialog_channel),
                                groupLabel = stringResource(R.string.dialog_group),
                                isChannel = state.isChannel,
                                isGroup = state.isGroup,
                            )
                        }
                        val secretGateway = component.secretChatGateway()
                        if (showSecretChat && secretGateway != null) {
                            SecretChatSheet(
                                gateway = secretGateway,
                                peerUserId = state.chatId.value,
                                peerTitle = state.title,
                                knownPremium = component.premiumAvailable,
                                onDismiss = { showSecretChat = false },
                            )
                        }
                    }
                },
                navigationIcon = {
                    if (component.showBackButton) {
                        IconButton(onClick = component::onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = stringResource(R.string.dialog_back),
                            )
                        }
                    }
                },
                actions = {
                    if (userDownloads.isNotEmpty()) {
                        IconButton(onClick = { showDownloads = true }) {
                            Icon(
                                imageVector = Icons.Outlined.Download,
                                contentDescription = stringResource(R.string.dialog_downloads),
                            )
                        }
                    }
                    if (hasScheduledMessages) {
                        IconButton(onClick = component::onOpenScheduledQueue) {
                            Icon(
                                Icons.Outlined.Schedule,
                                stringResource(R.string.dialog_scheduled_messages),
                            )
                        }
                    }
                    // 1:1 calls only: a real user peer, never a bot, group,
                    // channel, forum topic, or Saved Messages.
                    if (state.chatId.value > 0 && !state.isSelf && !state.isBot &&
                        !state.isGroup && !state.isChannel && !state.inForumTopic
                    ) {
                        IconButton(onClick = { component.onStartCall(video = false) }) {
                            Icon(
                                imageVector = Icons.Outlined.Call,
                                contentDescription = stringResource(
                                    id.vern.zetagram.core.ui.R.string.call_voice_action,
                                ),
                            )
                        }
                        IconButton(onClick = { component.onStartCall(video = true) }) {
                            Icon(
                                imageVector = Icons.Outlined.Videocam,
                                contentDescription = stringResource(
                                    id.vern.zetagram.core.ui.R.string.call_video_action,
                                ),
                            )
                        }
                    }
                    if (state.inForumTopic) {
                        TopicsViewMenu(view = topicsView) { selected ->
                            ForumTopicsViewSettings.setView(state.chatId.value, selected)
                            if (selected == ForumTopicsView.List) {
                                component.onOpenTopicsList()
                            }
                        }
                    }
                    IconButton(
                        onClick = onToggleSearch,
                    ) {
                        Icon(
                            imageVector = if (showSearch) Icons.Outlined.Close else Icons.Outlined.Search,
                            contentDescription = stringResource(
                                if (showSearch) R.string.dialog_search_close else R.string.dialog_search,
                            ),
                        )
                    }
                    val clearOffer = clearHistoryOffer(state)
                    if (!showSearch) {
                        var menuExpanded by remember { mutableStateOf(false) }
                        var confirmClear by remember { mutableStateOf(false) }
                        var overflowAction by remember {
                            mutableStateOf<DialogOverflowAction?>(null)
                        }
                        var showAutoDelete by remember { mutableStateOf(false) }
                        Box {
                            if (state.clearingHistory) {
                                CircularProgressIndicator(
                                    modifier = Modifier
                                        .padding(horizontal = 12.dp)
                                        .size(20.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                IconButton(onClick = { menuExpanded = true }) {
                                    Icon(
                                        imageVector = Icons.Outlined.MoreVert,
                                        contentDescription = stringResource(R.string.dialog_more_options),
                                    )
                                }
                            }
                            AppDropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                            ) {
                                if (!state.isSelf) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(
                                                    if (state.muted) {
                                                        R.string.dialog_unmute
                                                    } else {
                                                        R.string.dialog_mute
                                                    },
                                                ),
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (state.muted) {
                                                    Icons.Outlined.Notifications
                                                } else {
                                                    Icons.Outlined.NotificationsOff
                                                },
                                                contentDescription = null,
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            component.onToggleMute()
                                        },
                                    )
                                }
                                if (!state.isSelf && !state.isBot && state.threadTopId == 0) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(
                                                    R.string.dialog_auto_delete,
                                                ),
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.Timer,
                                                contentDescription = null,
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            showAutoDelete = true
                                            component.onLoadAutoDelete()
                                        },
                                    )
                                }
                                if (!state.isSelf && !state.isBot && !state.isGroup &&
                                    !state.isChannel && state.threadTopId == 0 &&
                                    state.chatId.value > 0 &&
                                    component.secretChatGateway() != null
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(
                                                    R.string.dialog_secret_chat,
                                                ),
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.Lock,
                                                contentDescription = null,
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            showSecretChat = true
                                        },
                                    )
                                }
                                if (state.isSelf) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    R.string.dialog_saved_sublists_title,
                                                ),
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.CollectionsBookmark,
                                                contentDescription = null,
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            overflowAction =
                                                DialogOverflowAction.SavedSublists
                                        },
                                    )
                                    // Saved message tags are Premium.
                                    if (component.premiumAvailable != false) DropdownMenuItem(
                                        text = {
                                            Text(stringResource(R.string.dialog_saved_tags_title))
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.LocalOffer,
                                                contentDescription = null,
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            overflowAction = DialogOverflowAction.SavedTags
                                        },
                                    )
                                }
                                if (!state.isSelf && state.chatId.value > 0 &&
                                    !state.isGroup && !state.isChannel
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    if (state.blockedByMe) {
                                                        R.string.dialog_unblock_action
                                                    } else {
                                                        R.string.dialog_block_action
                                                    },
                                                ),
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (state.blockedByMe) {
                                                    Icons.Outlined.LockOpen
                                                } else {
                                                    Icons.Outlined.Block
                                                },
                                                contentDescription = null,
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            overflowAction = DialogOverflowAction.Block
                                        },
                                    )
                                }
                                if (!state.isSelf) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(stringResource(R.string.dialog_report_action))
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.Flag,
                                                contentDescription = null,
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            overflowAction = DialogOverflowAction.Report
                                        },
                                    )
                                    if (!state.isChannel &&
                                        (state.isBot || state.threadTopId != 0)
                                    ) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    stringResource(R.string.dialog_auto_delete_title),
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Outlined.Timer,
                                                    contentDescription = null,
                                                )
                                            },
                                            onClick = {
                                                menuExpanded = false
                                                overflowAction = DialogOverflowAction.AutoDelete
                                            },
                                        )
                                    }
                                }
                                DropdownMenuItem(
                                    text = {
                                        Text(stringResource(R.string.dialog_wallpaper_title))
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Image,
                                            contentDescription = null,
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        overflowAction = DialogOverflowAction.Wallpaper
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(R.string.dialog_add_to_folder_title),
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Folder,
                                            contentDescription = null,
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        overflowAction = DialogOverflowAction.AddToFolder
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(stringResource(R.string.dialog_shortcut_action))
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.AddToHomeScreen,
                                            contentDescription = null,
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        overflowAction = DialogOverflowAction.Shortcut
                                    },
                                )
                                run {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(
                                                    if ((state.isGroup || state.isChannel) &&
                                                        !state.isSelf
                                                    ) {
                                                        R.string.dialog_leave_action
                                                    } else {
                                                        R.string.dialog_delete_chat_action
                                                    },
                                                ),
                                                color = MaterialTheme.colorScheme.error,
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Outlined.ExitToApp,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error,
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            overflowAction = DialogOverflowAction.LeaveDelete
                                        },
                                    )
                                }
                                if (clearOffer.visible) DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.dialog_clear_history),
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        confirmClear = true
                                    },
                                )
                            }
                        }
                        DialogOverflowActionHost(
                            action = overflowAction,
                            state = state,
                            component = component,
                            onDismiss = { overflowAction = null },
                        )
                        if (confirmClear) {
                            ClearHistoryDialog(
                                offer = clearOffer,
                                onDismiss = { confirmClear = false },
                                onConfirm = { forEveryone ->
                                    confirmClear = false
                                    component.onClearHistory(deleteRevoke(forEveryone))
                                },
                            )
                        }
                        if (showAutoDelete) {
                            var pendingPeriod by remember { mutableStateOf<Int?>(null) }
                            LaunchedEffect(
                                pendingPeriod,
                                state.autoDeleteBusy,
                                state.autoDeletePeriod,
                                state.autoDeleteError,
                            ) {
                                val pending = pendingPeriod
                                if (pending != null && !state.autoDeleteBusy &&
                                    state.autoDeletePeriod == pending &&
                                    state.autoDeleteError == null
                                ) {
                                    pendingPeriod = null
                                    showAutoDelete = false
                                }
                            }
                            AutoDeleteSheet(
                                periodSeconds = state.autoDeletePeriod,
                                busy = state.autoDeleteBusy,
                                error = state.autoDeleteError,
                                failedPeriodSeconds = state.autoDeleteFailedPeriod,
                                onDismiss = { showAutoDelete = false },
                                onRetry = { component.onLoadAutoDelete() },
                                onSelect = { period ->
                                    pendingPeriod = period
                                    component.onSetAutoDelete(period)
                                },
                            )
                        }
                    }
                },
            )
            if (!showSearch) {
                DialogTranslationMenu(state.textTools, component::onTextTools)
            }
            if (userDownloads.isNotEmpty()) {
                DialogDownloadProgressBarSection(
                    mediaRepository = mediaRepository,
                    downloads = userDownloads,
                )
            }
        }
        if (showDownloads && userDownloads.isNotEmpty()) {
            val downloadProgress by remember(mediaRepository) {
                mediaRepository?.downloadProgress ?: MutableStateFlow(emptyMap())
            }.collectAsStateWithLifecycle()
            DialogDownloadsSheet(
                downloads = userDownloads,
                progress = downloadProgress,
                onCancel = { key -> mediaRepository?.cancel(key) },
                onDismiss = { showDownloads = false },
            )
        }
    }
}

@Composable
private fun DialogDownloadProgressBarSection(
    mediaRepository: MediaRepository?,
    downloads: Map<String, id.vern.zetagram.network.http.UserDownload>,
) {
    val downloadProgress by remember(mediaRepository) {
        mediaRepository?.downloadProgress ?: MutableStateFlow(emptyMap())
    }.collectAsStateWithLifecycle()
    DialogDownloadProgressBar(
        downloads = downloads,
        progress = downloadProgress,
    )
}

@Composable
private fun DialogStatusLine(
    chatId: Long,
    enabled: Boolean,
    status: String?,
    statusAt: Long?,
    onExpired: () -> Unit,
    typing: DisplayedChatAction?,
    syncLabel: String?,
    stats: String?,
    channelLabel: String,
    groupLabel: String,
    isChannel: Boolean,
    isGroup: Boolean,
) {
    val live by PeerPresence.flow(chatId).collectAsState()
    val presenceStatus = if (enabled) live?.status ?: status else null
    val presenceAt = if (enabled) live?.statusAt ?: statusAt else null
    val presenceNow = rememberPeerStatusNow(presenceStatus, presenceAt)
    OnlineLeaseExpiry(presenceStatus, presenceAt, onExpired)
    val fallback =
        syncLabel ?: peerStatusLabel(presenceStatus, presenceAt, presenceNow) ?: stats ?: when {
            isChannel -> channelLabel
            isGroup -> groupLabel
            else -> null
        }
    // A presence change landing inside the open/close morph window
    // swaps the subtitle statically; its 220/160ms fade (and the typing
    // slide) would otherwise run alongside the avatar/title morph.
    val morphWindow = LocalNavChatMorphEnabled.current &&
        (LocalNavMorphWindow.current || !LocalNavSharedActive.current)
    val animations = animationsEnabled() && !morphWindow
    // liveActionTransition only zeroes its fades when disabled; the
    // slide needs a snap spec of its own inside the window.
    val offsetSpec = if (morphWindow) {
        androidx.compose.animation.core.snap()
    } else {
        id.vern.zetagram.core.ui.components.ControlMotion.offset()
    }
    AppAnimatedContent(
        targetState = typing?.action to (typing?.names ?: emptyList()) to fallback,
        transitionSpec = {
            val typingNow = targetState.first.first != null || initialState.first.first != null
            if (typingNow) {
                liveActionTransition(animations, offsetSpec)
            } else {
                fadeIn(tween(if (animations) 220 else 0)) togetherWith
                    fadeOut(tween(if (animations) 160 else 0))
            }
        },
        contentKey = { (liveAction, subtitle) -> liveAction.first ?: subtitle.orEmpty() },
        label = "dialog-status",
    ) { (liveAction, subtitle) ->
        val (action, names) = liveAction
        if (action != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TypingDots(
                    dotSize = 4.dp,
                    dotColor = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = typingStatusText(names, action),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
            }
        } else {
            subtitle?.let { statusText ->
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (syncLabel != null) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                )
            }
        }
    }
}
