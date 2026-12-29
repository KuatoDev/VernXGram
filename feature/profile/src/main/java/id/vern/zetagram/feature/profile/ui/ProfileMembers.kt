package id.vern.zetagram.feature.profile.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.ProfileMember
import id.vern.zetagram.core.models.peerAvatarCacheKey
import id.vern.zetagram.core.ui.components.PeerAvatar
import id.vern.zetagram.core.ui.components.isPeerOnline
import id.vern.zetagram.core.ui.components.listItemMotion
import id.vern.zetagram.core.ui.components.peerStatusLabel
import id.vern.zetagram.core.ui.components.rememberPeerStatusNow
import id.vern.zetagram.core.ui.rememberCacheGeneration
import id.vern.zetagram.core.ui.rememberEnsuredFile
import id.vern.zetagram.core.ui.rememberStrippedPreview
import id.vern.zetagram.feature.profile.ProfileComponent
import id.vern.zetagram.feature.profile.ProfilePanel
import id.vern.zetagram.feature.profile.ProfileStore
import id.vern.zetagram.feature.profile.R
import id.vern.zetagram.network.http.MediaPriority
import id.vern.zetagram.network.http.MediaRepository

internal fun LazyListScope.membersPanel(
    state: ProfileStore.State,
    component: ProfileComponent,
    onMemberMenu: (ProfileMember) -> Unit = {},
) {
    if (state.members.isEmpty() && state.membersLoading) {
        item(key = "members-loading") { Box(listItemMotion(index = 0)) { PanelLoading() } }
        return
    }
    if (state.members.isEmpty()) {
        item(key = "members-empty") { Box(listItemMotion(index = 0)) { PanelEmpty(stringResource(R.string.profile_panel_empty)) } }
        return
    }
    itemsIndexed(
        items = state.members,
        key = { _, member -> "member:${member.id.value}" },
        contentType = { _, _ -> "member" },
    ) { index, member ->
        MemberRow(
            modifier = listItemMotion(index = index),
            member = member,
            repository = component.mediaRepository,
            onClick = { component.onOpenPeer(member.id) },
            onMenu = if (memberActionsAvailable(state.management, member)) {
                { onMemberMenu(member) }
            } else {
                null
            },
        )
    }
    item(key = "members-more") {
        // Reached by scrolling: no stagger delay.
        Box(listItemMotion(index = 0)) {
        PanelLoadMore(
            loading = state.membersLoading,
            end = state.membersEnd,
            onLoadMore = { component.onLoadMore(ProfilePanel.Members) },
        )
        }
    }
}

internal fun LazyListScope.commonGroupsPanel(
    state: ProfileStore.State,
    component: ProfileComponent,
) {
    if (state.commonChats.isEmpty() && state.commonChatsLoading) {
        item(key = "common-loading") { Box(listItemMotion(index = 0)) { PanelLoading() } }
        return
    }
    if (state.commonChats.isEmpty()) {
        item(key = "common-empty") { Box(listItemMotion(index = 0)) { PanelEmpty(stringResource(R.string.profile_panel_empty)) } }
        return
    }
    itemsIndexed(
        items = state.commonChats,
        key = { _, chat -> "common:${chat.id.value}" },
        contentType = { _, _ -> "common-group" },
    ) { index, chat ->
        CommonGroupRow(
            modifier = listItemMotion(index = index),
            chat = chat,
            repository = component.mediaRepository,
            onClick = { component.onOpenCommonChat(chat.id) },
        )
    }
}

@Composable
private fun MemberRow(
    modifier: Modifier = Modifier,
    member: ProfileMember,
    repository: MediaRepository?,
    onClick: () -> Unit,
    onMenu: (() -> Unit)? = null,
) {
    val avatarKey = member.avatarCacheKey?.let { peerAvatarCacheKey(member.id, it) }
    val avatar = rememberEnsuredFile(
        generation = rememberCacheGeneration(
            remember(repository, avatarKey) {
                avatarKey?.let {
                    repository?.cacheGeneration(
                        it
                    )
                }
            },
        ),
        identity = Triple(repository, member.id.value, avatarKey),
        resolve = { avatarKey?.let { repository?.cachedFile(it) } },
        deferWhileScrolling = true,
        ensure = {
            val repo = repository ?: return@rememberEnsuredFile null
            val key = avatarKey ?: return@rememberEnsuredFile null
            when (val result = repo.ensureLocalAvatar(member.id, key, MediaPriority.VISIBLE)) {
                is Outcome.Ok -> result.value
                is Outcome.Err -> null
            }
        },
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PeerAvatar(
            title = member.title,
            size = 44.dp,
            imageFile = avatar,
            previewBytes = rememberStrippedPreview(
                identity = Triple(repository, member.id, avatarKey),
                demand = avatar == null && avatarKey != null,
            ) {
                avatarKey?.let { repository?.peerInlineThumbJpeg(member.id, it) }
            },
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = member.title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val presenceNow = rememberPeerStatusNow(member.status, member.statusAt)
            val presence = peerStatusLabel(member.status, member.statusAt, presenceNow)
            val subtitle = presence ?: member.username?.let { "@$it" }
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (presence != null &&
                        isPeerOnline(member.status, member.statusAt, presenceNow)
                    ) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onMenu != null) {
            IconButton(onClick = onMenu) {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = stringResource(R.string.profile_manage_member_actions),
                )
            }
        }
        memberBadge(member)?.let { badge ->
            Spacer(Modifier.width(8.dp))
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/** Custom rank wins over the generic role, matching Telegram's member list. */
@Composable
private fun memberBadge(member: ProfileMember): String? {
    if (!member.rank.isNullOrBlank()) return member.rank
    return when (profileMemberBadge(member)) {
        ProfileMemberBadge.Owner -> stringResource(R.string.profile_role_owner)
        ProfileMemberBadge.Admin -> stringResource(R.string.profile_role_admin)
        null -> null
    }
}

internal enum class ProfileMemberBadge { Owner, Admin }

/** Generic badge shown when the member has no custom rank. */
internal fun profileMemberBadge(member: ProfileMember): ProfileMemberBadge? = when {
    member.isOwner -> ProfileMemberBadge.Owner
    member.isAdmin -> ProfileMemberBadge.Admin
    else -> null
}

@Composable
private fun CommonGroupRow(
    modifier: Modifier = Modifier,
    chat: Chat,
    repository: MediaRepository?,
    onClick: () -> Unit,
) {
    val avatarKey = chat.photoCacheKey?.let { peerAvatarCacheKey(chat.id, it) }
    val avatar = rememberEnsuredFile(
        generation = rememberCacheGeneration(
            remember(repository, avatarKey) {
                avatarKey?.let {
                    repository?.cacheGeneration(
                        it
                    )
                }
            },
        ),
        identity = Triple(repository, chat.id.value, avatarKey),
        resolve = { avatarKey?.let { repository?.cachedFile(it) } },
        deferWhileScrolling = true,
        ensure = {
            val repo = repository ?: return@rememberEnsuredFile null
            val key = avatarKey ?: return@rememberEnsuredFile null
            when (val result = repo.ensureLocalAvatar(chat.id, key, MediaPriority.VISIBLE)) {
                is Outcome.Ok -> result.value
                is Outcome.Err -> null
            }
        },
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PeerAvatar(
            title = chat.title,
            size = 44.dp,
            imageFile = avatar,
            previewBytes = rememberStrippedPreview(
                identity = Triple(repository, chat.id, avatarKey),
                demand = avatar == null && avatarKey != null,
            ) {
                avatarKey?.let { repository?.peerInlineThumbJpeg(chat.id, it) }
            },
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = chat.title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
