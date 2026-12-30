package id.vern.zetagram.feature.profile.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.Profile
import id.vern.zetagram.core.ui.ExpressiveDefaults
import id.vern.zetagram.core.ui.components.EmojiStatusMark
import id.vern.zetagram.core.ui.components.PeerAvatar
import id.vern.zetagram.core.ui.components.RollingNumberText
import id.vern.zetagram.core.ui.components.SponsorBadge
import id.vern.zetagram.core.ui.components.isPeerOnline
import id.vern.zetagram.core.ui.components.navChatAvatarKey
import id.vern.zetagram.core.ui.components.navChatTitleKey
import id.vern.zetagram.core.ui.components.navSharedBounds
import id.vern.zetagram.core.ui.components.peerStatusLabel
import id.vern.zetagram.core.ui.components.rememberPeerStatusNow
import id.vern.zetagram.core.ui.loading.MonogramLoading
import id.vern.zetagram.core.ui.rememberCacheGeneration
import id.vern.zetagram.core.ui.rememberEnsuredFile
import id.vern.zetagram.core.ui.rememberStrippedPreview
import id.vern.zetagram.feature.profile.R
import id.vern.zetagram.network.http.MediaRepository
import id.vern.zetagram.core.ui.appAnimateFloatAsState

private val ProfileAvatarSize = 112.dp
private val ProfileAvatarLoadingSize = 44.dp
private const val ProfileAvatarCollapsedScale = 0.82f

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ProfileHeader(
    profile: Profile,
    avatarFile: java.io.File?,
    avatarState: ProfileAvatar,
    avatarGeneration: Int,
    avatarCollapsed: Boolean,
    mediaRepository: MediaRepository?,
    onOpenAvatar: () -> Unit,
    onRetryAvatar: () -> Unit,
    onMessage: () -> Unit,
    onCopyUsername: (() -> Unit)?,
    snackbar: SnackbarHostState,
    clipboard: Clipboard,
    scope: CoroutineScope,
    modifier: Modifier = Modifier,
) {
    val copied = stringResource(R.string.profile_copied)
    val copiedValue = stringResource(R.string.profile_copied_value)
    val avatarScale = appAnimateFloatAsState(
        targetValue = if (avatarCollapsed) ProfileAvatarCollapsedScale else 1f,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "profileAvatarScale",
    )
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(ProfileAvatarSize)
                // Shared-element destination (root depth 2): the chat
                // top-bar avatar, or the chat-list row avatar when the
                // profile opens straight from the list, morphs into
                // this header avatar instead of the screen only sliding.
                .navSharedBounds(
                    navChatAvatarKey(profile.id.value),
                    enterFromShared = true,
                    solidTravel = true,
                )
                .graphicsLayer {
                    val scale = avatarScale.value
                    scaleX = scale
                    scaleY = scale
                }
                .clip(CircleShape)
                .clickable { onOpenAvatar() },
            contentAlignment = Alignment.Center,
        ) {
            PeerAvatar(
                title = profile.title,
                size = ProfileAvatarSize,
                imageFile = avatarFile,
                previewBytes = rememberStrippedPreview(
                    identity = Triple(mediaRepository, profile.id, profile.avatarCacheKey),
                    demand = avatarFile == null && profile.avatarCacheKey != null,
                ) {
                    profile.avatarCacheKey?.let {
                        mediaRepository?.peerInlineThumbJpeg(
                            profile.id, it
                        )
                    }
                },
            )
            MonogramLoading(
                visible = avatarState is ProfileAvatar.Loading,
                size = ProfileAvatarLoadingSize,
                generation = avatarGeneration,
            )
            if (avatarState is ProfileAvatar.Failed) {
                IconButton(
                    onClick = onRetryAvatar, modifier = Modifier.size(ProfileAvatarLoadingSize)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = stringResource(R.string.profile_retry_avatar),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = profile.title,
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.navSharedBounds(
                        navChatTitleKey(profile.id.value),
                        enterFromShared = true,
                        solidTravel = true,
                    ),
                )
                ProfileEmojiStatus(
                    documentId = profile.emojiStatusDocumentId,
                    mediaRepository = mediaRepository,
                )
                if (profile.isVerified) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = stringResource(R.string.profile_verified),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                SponsorBadge(peerId = profile.id.value, size = 20.dp, gap = 0.dp)
            }
            if (!profile.isSelf) {
                val presenceNow = rememberPeerStatusNow(profile.status, profile.statusAt)
                ProfileSubtitle(
                    profile = profile,
                    nowMillis = presenceNow,
                    color = if (isPeerOnline(profile.status, profile.statusAt, presenceNow)) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (profile.isScam) {
                Text(
                    text = stringResource(R.string.profile_scam),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        if (!profile.isSelf) {
            ProfileActions(
                profile = profile,
                onMessage = onMessage,
                onCopyUsername = onCopyUsername?.let { copy ->
                    {
                        copy()
                        scope.launch { snackbar.showSnackbar(copied) }
                    }
                },
            )
            Spacer(Modifier.height(8.dp))
        }
        ProfileInfoSection(
            profile = profile,
            onCopy = { value ->
                if (value.isNotBlank()) {
                    scope.launch {
                        clipboard.setClipEntry(
                            ClipEntry(
                                android.content.ClipData.newPlainText(
                                    "text", value
                                )
                            )
                        )
                    }
                    scope.launch { snackbar.showSnackbar(copiedValue) }
                }
            },
        )
    }
}

/**
 * Header subtitle. Presence and kind labels stay plain text; the
 * member/subscriber/online counts roll digit by digit when they change,
 * formatted through the same string resources, in the same style, so
 * the header layout is unchanged.
 */
@Composable
private fun ProfileSubtitle(
    profile: Profile,
    nowMillis: Long,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    val style = MaterialTheme.typography.bodySmall
    val context = LocalContext.current
    peerStatusLabel(profile.status, profile.statusAt, nowMillis)?.let { presence ->
        Text(
            text = presence,
            style = style,
            color = color,
            textAlign = TextAlign.Center,
            modifier = modifier,
        )
        return
    }
    if (profile.isBot) {
        Text(
            text = stringResource(R.string.profile_kind_bot),
            style = style,
            color = color,
            textAlign = TextAlign.Center,
            modifier = modifier,
        )
        return
    }
    when (profile.kind) {
        "channel" -> {
            val subscribers = profile.membersCount
            if (subscribers != null) {
                RollingNumberText(
                    value = subscribers.toLong(),
                    modifier = modifier,
                    format = { value ->
                        context.getString(
                            R.string.profile_subscribers_count,
                            value.toInt(),
                        )
                    },
                    style = style,
                    color = color,
                )
            } else {
                Text(
                    text = stringResource(R.string.profile_kind_channel),
                    style = style,
                    color = color,
                    textAlign = TextAlign.Center,
                    modifier = modifier,
                )
            }
        }

        "chat", "group" -> {
            val members = profile.membersCount
            val online = profile.onlineCount?.takeIf { it > 0 }
            when {
                members != null && online != null -> RollingNumberText(
                    value = members.toLong(),
                    modifier = modifier,
                    format = { value ->
                        context.getString(
                            R.string.profile_members_online_count,
                            value.toInt(),
                            online,
                        )
                    },
                    style = style,
                    color = color,
                )

                members != null -> RollingNumberText(
                    value = members.toLong(),
                    modifier = modifier,
                    format = { value ->
                        context.getString(
                            R.string.profile_members_count,
                            value.toInt(),
                        )
                    },
                    style = style,
                    color = color,
                )

                online != null -> RollingNumberText(
                    value = online.toLong(),
                    modifier = modifier,
                    format = { value ->
                        context.getString(
                            R.string.profile_online_count,
                            value.toInt(),
                        )
                    },
                    style = style,
                    color = color,
                )

                else -> Text(
                    text = stringResource(R.string.profile_kind_group),
                    style = style,
                    color = color,
                    textAlign = TextAlign.Center,
                    modifier = modifier,
                )
            }
        }

        else -> Unit
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ProfileActions(
    profile: Profile,
    onMessage: () -> Unit,
    onCopyUsername: (() -> Unit)?,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        FilledTonalButton(
            onClick = onMessage,
            modifier = Modifier
                .weight(1f)
                .height(48.dp),
            shapes = ExpressiveDefaults.largeButtonShapes(),
            contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.Chat,
                contentDescription = null,
                modifier = Modifier.size(ButtonDefaults.IconSize),
            )
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(
                text = when (profile.kind) {
                    "channel" -> stringResource(R.string.profile_open_channel)
                    "chat", "group" -> stringResource(R.string.profile_open_group)
                    else -> stringResource(R.string.profile_message)
                },
            )
        }
        if (onCopyUsername != null) {
            FilledTonalIconButton(
                onClick = onCopyUsername,
                modifier = Modifier.size(48.dp),
                shapes = ExpressiveDefaults.iconButtonShapes(),
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = stringResource(R.string.profile_copy_username),
                )
            }
        }
    }
}

@Composable
private fun ProfileEmojiStatus(
    documentId: Long?,
    mediaRepository: MediaRepository?,
) {
    val id = documentId ?: return
    val key = "emoji:$id"
    val cacheGeneration = rememberCacheGeneration(
        remember(mediaRepository, key) { mediaRepository?.cacheGeneration(key) },
    )
    val file = rememberEnsuredFile(
        generation = cacheGeneration,
        identity = mediaRepository to id,
        resolve = { mediaRepository?.cachedFile(key) },
        ensure = {
            val repo = mediaRepository ?: return@rememberEnsuredFile null
            when (val result = repo.ensureCustomEmoji(id)) {
                is Outcome.Ok -> result.value
                is Outcome.Err -> null
            }
        },
    )
    EmojiStatusMark(file = file, size = 22.dp)
}
