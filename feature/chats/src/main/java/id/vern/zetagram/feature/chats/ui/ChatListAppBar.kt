package id.vern.zetagram.feature.chats.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.using
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.MarkChatRead
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.peerAvatarCacheKey
import id.vern.zetagram.core.ui.ImageCache
import id.vern.zetagram.core.ui.components.PeerAvatar
import id.vern.zetagram.core.ui.menu.AppMenuDivider
import id.vern.zetagram.core.ui.menu.AppMenuGroup
import id.vern.zetagram.core.ui.menu.AppMenuItem
import id.vern.zetagram.core.ui.menu.AppMenuPopup
import id.vern.zetagram.core.ui.menu.AppMenuSurface
import id.vern.zetagram.core.ui.rememberEnsuredFile
import id.vern.zetagram.core.ui.rememberStrippedPreview
import id.vern.zetagram.feature.chats.AccountMenuItem
import id.vern.zetagram.feature.chats.R
import id.vern.zetagram.network.bridge.session.ProxyConnectionStatus
import id.vern.zetagram.network.http.MediaRepository
import java.io.File
import id.vern.zetagram.core.ui.AppAnimatedContent
import id.vern.zetagram.core.ui.components.AppTopBar

/**
 * One single-row header. At the top of the list it shows the account's display name (with its
 * status emoji inline, when there is one); once the list scrolls it becomes the current folder and
 * its unread line. Search and the account avatar stay in the same trailing slot, on the same row,
 * in both states.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChatsTopBar(
    atTop: Boolean,
    topTitle: String,
    titleEmojiDocumentId: Long?,
    folderTitle: String,
    folderSubtitle: String?,
    overlayTitle: String? = null,
    overlayTitleAction: (() -> Unit)? = null,
    archive: Boolean,
    selfTitle: String,
    selfAvatar: File?,
    selfPreview: ByteArray? = null,
    selfOnline: Boolean,
    mediaRepository: MediaRepository?,
    searchOpen: Boolean,
    onBack: () -> Unit,
    onToggleSearch: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCalls: (() -> Unit)? = null,
    callsLabel: String,
    onOpenProxy: () -> Unit = {},
    onMarkAllRead: () -> Unit,
    searchLabel: String,
    searchCloseLabel: String,
    backLabel: String,
    profileLabel: String,
    settingsLabel: String,
    markAllReadLabel: String,
    markAllReadEnabled: Boolean,
    proxyStatus: ProxyConnectionStatus = ProxyConnectionStatus.Disabled,
    proxyStatusLabel: String,
    accountMenuItems: List<AccountMenuItem> = emptyList(),
    onSwitchAccount: (Long) -> Unit = {},
    onAddAccount: () -> Unit = {},
    accountMenuLabel: String,
    addAccountLabel: String,
    archiveLabel: String,
    onOpenArchive: (() -> Unit)? = null,
) {
    // Pinned single-row bar: it never moves, only its content changes.
    val subtitleText = if (atTop) null else folderSubtitle
    val subtitleSlot: @Composable () -> Unit = {
        AppBarSubtitle(text = subtitleText)
    }

    AppTopBar(
        title = {
            AppBarTitle(
                topTitle = topTitle,
                titleEmojiDocumentId = titleEmojiDocumentId,
                folderTitle = folderTitle,
                atTop = atTop,
                overlayTitle = overlayTitle,
                overlayTitleAction = overlayTitleAction,
                mediaRepository = mediaRepository,
            )
        },
        subtitle = subtitleSlot,
        navigationIcon = {
            if (archive) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = backLabel)
                }
            }
        },
        actions = {
            if (proxyStatus != ProxyConnectionStatus.Disabled) {
                val icon = when (proxyStatus) {
                    ProxyConnectionStatus.Connected -> Icons.Outlined.CloudDone

                    ProxyConnectionStatus.Connecting -> Icons.Outlined.Sync

                    ProxyConnectionStatus.Disconnected,
                    ProxyConnectionStatus.Failed,
                        -> Icons.Outlined.CloudOff

                    ProxyConnectionStatus.Disabled -> Icons.Outlined.CloudOff
                }
                val tint = when (proxyStatus) {
                    ProxyConnectionStatus.Connected -> MaterialTheme.colorScheme.primary
                    ProxyConnectionStatus.Connecting -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.error
                }
                IconButton(onClick = onOpenProxy) {
                    Icon(icon, contentDescription = proxyStatusLabel, tint = tint)
                }
            }
            if (onOpenCalls != null) {
                IconButton(onClick = onOpenCalls) {
                    Icon(Icons.Outlined.Call, contentDescription = callsLabel)
                }
            }
            IconButton(onClick = onToggleSearch) {
                Icon(
                    imageVector = if (searchOpen) Icons.Outlined.Close else Icons.Outlined.Search,
                    contentDescription = if (searchOpen) searchCloseLabel else searchLabel,
                )
            }
            AccountAvatar(
                title = selfTitle,
                imageFile = selfAvatar,
                previewBytes = selfPreview,
                online = selfOnline,
                settingsLabel = settingsLabel,
                profileLabel = profileLabel,
                markAllReadLabel = markAllReadLabel,
                markAllReadEnabled = markAllReadEnabled,
                onOpenSettings = onOpenSettings,
                onOpenProfile = onOpenProfile,
                onMarkAllRead = onMarkAllRead,
                accountMenuItems = accountMenuItems,
                onSwitchAccount = onSwitchAccount,
                onAddAccount = onAddAccount,
                accountMenuLabel = accountMenuLabel,
                addAccountLabel = addAccountLabel,
                archiveLabel = archiveLabel,
                onOpenArchive = onOpenArchive,
            )
        },
    )
}

/**
 * Title swap as a plain crossfade, the Aplikasi-HD way: its AppTopBar title
 * is static text, so nothing here scales. The old fade-plus-scale ran the
 * scale on the expressive spatial spring (bouncy, overshooting past 1.0)
 * around the centre of a left-aligned title, so the text pulsed and its
 * left edge drifted on every swap, while the slower enter fade ghosted
 * over the faster exit. One symmetric effects spec for both directions,
 * and the size follows on the same non-bouncy effects spec instead of
 * AnimatedContent's default bouncy size spring, so the bar height change
 * when the subtitle line appears stays smooth without a pulse.
 */
private fun barSwap(
    fade: FiniteAnimationSpec<Float>,
    size: FiniteAnimationSpec<IntSize>,
): ContentTransform =
    (fadeIn(fade) togetherWith fadeOut(fade)) using
        SizeTransform(clip = false) { _, _ -> size }

/** The one title the bar is showing; see [AppBarTitle] for why the text rides in the state. */
private sealed interface AppBarShownTitle {
    data class Overlay(val text: String) : AppBarShownTitle
    data class Top(val text: String, val emojiDocumentId: Long?) : AppBarShownTitle
    data class Folder(val text: String) : AppBarShownTitle
}

/**
 * Account name with its status emoji inline and small, immediately after the text; the
 * plain folder title once the list scrolls.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AppBarTitle(
    topTitle: String,
    titleEmojiDocumentId: Long?,
    folderTitle: String,
    atTop: Boolean,
    overlayTitle: String?,
    overlayTitleAction: (() -> Unit)?,
    mediaRepository: MediaRepository?,
) {
    val fade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val size = MaterialTheme.motionScheme.fastEffectsSpec<IntSize>()
    // The state carries the text actually on screen. Keying only on
    // (overlay, atTop) left folder and account-name changes outside the
    // animation, so those titles popped instantly while a scroll swap
    // animated; carrying the text also keeps the exiting title showing
    // its own words instead of recomposing into the new ones.
    val shownTitle = when {
        overlayTitle != null -> AppBarShownTitle.Overlay(overlayTitle)
        atTop -> AppBarShownTitle.Top(topTitle, titleEmojiDocumentId)
        else -> AppBarShownTitle.Folder(folderTitle)
    }
    AppAnimatedContent(
        targetState = shownTitle,
        transitionSpec = { barSwap(fade, size) },
        label = "appBarTitle",
    ) { shown ->
        if (shown is AppBarShownTitle.Overlay) {
            val title = shown.text
            val onClick = overlayTitleAction?.takeIf { title == overlayTitle }
            Text(
                text = title,
                modifier = if (onClick == null) Modifier else Modifier.clickable(
                    role = Role.Button, onClick = onClick
                ),
                style = MaterialTheme.typography.titleLargeEmphasized,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else if (shown is AppBarShownTitle.Top) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = shown.text,
                    modifier = Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (shown.emojiDocumentId != null) {
                    ChatEmojiStatus(
                        documentId = shown.emojiDocumentId,
                        mediaRepository = mediaRepository,
                    )
                }
            }
        } else {
            Text(
                text = (shown as AppBarShownTitle.Folder).text,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Unread line under the folder title; nothing at all while the list is at the top. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AppBarSubtitle(text: String?) {
    val fade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val size = MaterialTheme.motionScheme.fastEffectsSpec<IntSize>()
    AppAnimatedContent(
        targetState = text,
        transitionSpec = { barSwap(fade, size) },
        label = "appBarSubtitle",
    ) { subtitle ->
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AccountMenuAvatar(account: AccountMenuItem) {
    val repo = account.mediaRepository
    if (repo == null) {
        PeerAvatar(title = account.title, size = 32.dp)
        return
    }
    val peerId = PeerId(account.userId)
    val cacheKey = peerAvatarCacheKey(peerId, account.avatarCacheKey)
    val generation by repo.cacheGeneration.collectAsStateWithLifecycle()
    val identity = Triple(repo, account.userId, cacheKey)
    val preview = rememberStrippedPreview(identity) { repo.peerInlineThumbJpeg(peerId, cacheKey) }
    val file = rememberEnsuredFile(
        generation = generation,
        identity = identity,
        resolve = { repo.cachedFile(cacheKey) },
        ensure = {
            when (val result = repo.ensureLocalAvatar(peerId, cacheKey)) {
                is Outcome.Ok -> result.value
                is Outcome.Err -> null
            }
        },
        demand = !account.needsSignIn && !account.unavailable,
    )
    ImageCache.AccountScope(repo.cacheRoot) {
        PeerAvatar(title = account.title, size = 32.dp, imageFile = file, previewBytes = preview)
    }
}

@Composable
private fun AccountAvatar(
    title: String,
    imageFile: File?,
    previewBytes: ByteArray?,
    online: Boolean,
    settingsLabel: String,
    profileLabel: String,
    markAllReadLabel: String,
    markAllReadEnabled: Boolean,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit,
    onMarkAllRead: () -> Unit,
    accountMenuItems: List<AccountMenuItem>,
    onSwitchAccount: (Long) -> Unit,
    onAddAccount: () -> Unit,
    accountMenuLabel: String,
    addAccountLabel: String,
    archiveLabel: String,
    onOpenArchive: (() -> Unit)?,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .combinedClickable(
                    onClick = onOpenSettings,
                    onLongClick = { menuOpen = true },
                    onLongClickLabel = accountMenuLabel,
                )
                .semantics { contentDescription = settingsLabel },
            contentAlignment = Alignment.Center,
        ) {
            Box(modifier = Modifier.size(32.dp)) {
                PeerAvatar(
                    title = title,
                    size = 32.dp,
                    imageFile = imageFile,
                    previewBytes = previewBytes,
                )
                if (online) {
                    OnlineDot(modifier = Modifier.align(Alignment.BottomEnd))
                }
            }
        }
        AppMenuPopup(
            expanded = menuOpen,
            onDismiss = { menuOpen = false },
            alignToAnchorEnd = true,
        ) {
            AppMenuSurface(scrollState = rememberScrollState()) {
                AppMenuGroup {
                    Text(
                        text = accountMenuLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                    accountMenuItems.forEach { account ->
                        AppMenuItem(
                            text = account.title,
                            supportingText = when {
                                account.unavailable -> stringResource(R.string.chats_account_unavailable)
                                account.needsSignIn -> stringResource(R.string.chats_account_sign_in_required)
                                else -> null
                            },
                            enabled = !account.unavailable,
                            selected = account.active,
                            leading = {
                                if (account.active) {
                                    PeerAvatar(
                                        title = title,
                                        size = 32.dp,
                                        imageFile = imageFile,
                                        previewBytes = previewBytes,
                                    )
                                } else {
                                    AccountMenuAvatar(account)
                                }
                            },
                            onClick = {
                                menuOpen = false
                                if (!account.active) onSwitchAccount(account.userId)
                            },
                        )
                    }
                }
                AppMenuDivider()
                AppMenuGroup {
                    // Only set when the account has no custom folder, so no
                    // floating tab exists to long-press for Archived Chats.
                    if (onOpenArchive != null) {
                        AppMenuItem(
                            text = archiveLabel,
                            icon = Icons.Outlined.Inventory2,
                            onClick = {
                                menuOpen = false
                                onOpenArchive()
                            },
                        )
                    }
                    AppMenuItem(
                        text = addAccountLabel,
                        icon = Icons.Outlined.Add,
                        onClick = {
                            menuOpen = false
                            onAddAccount()
                        },
                    )
                    AppMenuItem(
                        text = profileLabel,
                        icon = Icons.Outlined.Person,
                        onClick = {
                            menuOpen = false
                            onOpenProfile()
                        },
                    )
                    AppMenuItem(
                        text = markAllReadLabel,
                        icon = Icons.Outlined.MarkChatRead,
                        enabled = markAllReadEnabled,
                        onClick = {
                            menuOpen = false
                            onMarkAllRead()
                        },
                    )
                }
            }
        }
    }
}
