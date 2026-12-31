package id.vern.zetagram.feature.chats.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Gif
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.MessageId
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.Presence
import id.vern.zetagram.core.models.chatListMediaLabel
import id.vern.zetagram.core.models.peerAvatarCacheKey
import id.vern.zetagram.core.models.unpackTypingNames
import id.vern.zetagram.core.ui.components.ChatRowMetrics
import id.vern.zetagram.core.ui.components.EmojiStatusMark
import id.vern.zetagram.core.ui.components.MediaScrollGate
import id.vern.zetagram.core.ui.components.OutgoingStatusMark
import id.vern.zetagram.core.ui.components.PeerAvatar
import id.vern.zetagram.core.ui.components.PeerPresence
import id.vern.zetagram.core.ui.components.ServiceAvatar
import id.vern.zetagram.core.ui.components.SponsorBadge
import id.vern.zetagram.core.ui.components.TypingDots
import id.vern.zetagram.core.ui.components.UnreadBadge
import id.vern.zetagram.core.ui.components.UnreadCountRow
import id.vern.zetagram.core.ui.components.formatChatTime
import id.vern.zetagram.core.ui.components.isPeerOnline
import id.vern.zetagram.core.ui.components.liveActionTransition
import id.vern.zetagram.core.ui.components.navChatAvatarKey
import id.vern.zetagram.core.ui.components.navChatTitleKey
import id.vern.zetagram.core.ui.components.navMorphWindowActive
import id.vern.zetagram.core.ui.components.navSharedBounds
import id.vern.zetagram.core.ui.components.rememberPeerStatusNow
import id.vern.zetagram.core.ui.components.typingStatusText
import id.vern.zetagram.core.ui.perf.RecompositionProbe
import id.vern.zetagram.core.ui.rememberCacheGeneration
import id.vern.zetagram.core.ui.rememberEnsuredFile
import id.vern.zetagram.core.ui.rememberStrippedPreview
import id.vern.zetagram.core.ui.serviceMessageCatalog
import id.vern.zetagram.feature.chats.ChatPreviewMedia
import id.vern.zetagram.feature.chats.R
import id.vern.zetagram.feature.chats.chatPreviewMedia
import id.vern.zetagram.feature.chats.splitPreviewSender
import id.vern.zetagram.network.http.MediaPriority
import id.vern.zetagram.network.http.MediaRepository
import id.vern.zetagram.network.http.peerPhotoSmallCacheKey
import java.io.File
import id.vern.zetagram.feature.chats.chatListPreviewText as formatPreviewText
import id.vern.zetagram.core.ui.AppAnimatedContent
import id.vern.zetagram.core.ui.animationsEnabled

internal val ChatRowHeight = 72.dp
internal val ChatRowAvatarSize = ChatRowMetrics.AvatarSize

internal fun avatarTapHandler(
    openProfileOnAvatarTap: Boolean,
    onOpenProfile: () -> Unit,
): (() -> Unit)? = if (openProfileOnAvatarTap) onOpenProfile else null

/** Title and preview line boxes, shared so the archive header lines up with chat names. */
private val ChatRowTitleLineHeight = ChatRowMetrics.TitleLineHeight
private val ChatRowPreviewLineHeight = ChatRowMetrics.PreviewLineHeight

/**
 * The title line box is [ChatRowTitleLineHeight] tall while Android font padding keeps the glyphs at
 * its top, so the cap band the title actually occupies sits [ChatTitleMarkLift] above the box
 * centre. Marks that share the title line (emoji status, muted bell) are lifted onto that band
 * instead of being centred on the box, which otherwise leaves them hanging below the baseline.
 */
private val ChatTitleMarkLift = 3.dp
private val ChatTitleMarkGap = 4.dp
private val ChatMutedMarkSize = 16.dp

private val ChatRowThumbSize = ChatRowMetrics.ThumbSize
private val ChatRowSideInset = ChatRowMetrics.SideInset
private val ChatRowCorner = ChatRowMetrics.Corner
private val ChatRowShape = RoundedCornerShape(ChatRowCorner)
private val ArchiveAvatarShape = RoundedCornerShape(18.dp)
private val PinnedChipShape = RoundedCornerShape(8.dp)
private val ChatThumbShape = RoundedCornerShape(4.dp)

/** Localized labels for the chat-list rows, resolved once per screen. */
@Immutable
internal data class ChatListTexts(
    val you: String,
    val someone: String,
    val untitled: String,
    val savedMessages: String,
    val muted: String,
    val pinned: String,
    val yesterday: String,
    val photo: String,
    val video: String,
    val gif: String,
    val sticker: String,
    val document: String,
    val audio: String,
    val voice: String,
    val link: String,
    val checklist: String,
    val giveaway: String,
    val giveawayResults: String,
    val paidMedia: String,
    val game: String,
    val invoice: String,
    val story: String,
    val liveStream: String,
) {
    fun mediaLabel(kind: String): String? =
        when (kind) {
            "photo" -> photo
            "video" -> video
            "gif" -> gif
            "sticker", "sticker_animated", "sticker_video" -> sticker
            "document" -> document
            "audio" -> audio
            "voice" -> voice
            "video_note" -> video
            "webpage" -> link
            "todo" -> checklist
            "giveaway" -> giveaway
            "giveaway_results" -> giveawayResults
            "paid_media" -> paidMedia
            "game" -> game
            "invoice" -> invoice
            "story" -> story
            "video_stream" -> liveStream
            else -> chatListMediaLabel(kind)
        }
}

@Composable
internal fun chatListTexts(): ChatListTexts =
    ChatListTexts(
        you = stringResource(R.string.chats_preview_you),
        someone = stringResource(id.vern.zetagram.core.ui.R.string.service_someone),
        untitled = stringResource(R.string.chats_untitled),
        savedMessages = stringResource(R.string.chats_saved_messages),
        muted = stringResource(R.string.chats_muted),
        pinned = stringResource(R.string.chats_pinned),
        yesterday = stringResource(R.string.chats_yesterday),
        photo = stringResource(R.string.chats_preview_photo),
        video = stringResource(R.string.chats_preview_video),
        gif = stringResource(R.string.chats_preview_gif),
        sticker = stringResource(R.string.chats_preview_sticker),
        document = stringResource(R.string.chats_preview_document),
        audio = stringResource(R.string.chats_preview_audio),
        voice = stringResource(R.string.chats_preview_voice),
        link = stringResource(R.string.chats_preview_link),
        checklist = stringResource(R.string.chats_preview_checklist),
        giveaway = stringResource(R.string.chats_preview_giveaway),
        giveawayResults = stringResource(R.string.chats_preview_giveaway_results),
        paidMedia = stringResource(R.string.chats_preview_paid_media),
        game = stringResource(R.string.chats_preview_game),
        invoice = stringResource(R.string.chats_preview_invoice),
        story = stringResource(R.string.chats_preview_story),
        liveStream = stringResource(R.string.chats_preview_live_stream),
    )

/**
 * Archive is a service header above the chats, not a conversation: the leading icon shares the
 * avatar column and centre so the title lands on the same name line, but the row keeps service
 * weight (titleSmall, surfaceContainerLow) and previews what is inside (latest archived chats).
 */
@Composable
internal fun ArchiveRow(
    preview: String?,
    unmuted: Int,
    mutedUnread: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = ChatRowHeight)
                .padding(
                    horizontal = ChatRowSideInset,
                    vertical = ChatRowMetrics.ContainerPaddingV,
                ).clip(ChatRowShape)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .clickable(onClick = onClick)
                .padding(
                    horizontal = ChatRowMetrics.ContentPaddingH,
                    vertical = ChatRowMetrics.ContentPaddingV,
                ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(ChatRowAvatarSize)
                    .clip(ArchiveAvatarShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Inventory2,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stringResource(R.string.chats_folder_archive),
                style = MaterialTheme.typography.titleSmallEmphasized,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.heightIn(min = ChatRowTitleLineHeight),
            )
            // Preview-line box: keeps the title on the name line shared with chat rows.
            Box(
                modifier = Modifier.heightIn(min = ChatRowPreviewLineHeight),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (!preview.isNullOrBlank()) {
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        UnreadCountRow(
            unmuted = unmuted,
            muted = mutedUnread,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
internal fun ChatRow(
    chat: Chat,
    selected: Boolean,
    selectingRecipient: Boolean = false,
    recipientSelectable: Boolean = true,
    savedMessages: Boolean,
    mediaRepository: MediaRepository?,
    showAvatar: Boolean,
    showReadStatus: Boolean,
    hidePhotoPreviews: Boolean = false,
    texts: ChatListTexts,
    onClick: () -> Unit,
    onAvatarClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onPress: ((Boolean) -> Unit)? = null,
    folderTagLabel: String? = null,
    folderTagColor: Int? = null,
    secretChat: Boolean = false,
) {
    RecompositionProbe("ChatRow", chat.id.value)
    val time =
        remember(chat.lastMessageDate, texts.yesterday) {
            formatChatTime(chat.lastMessageDate, yesterdayLabel = texts.yesterday)
        }
    val outgoingMark =
        remember(
            showReadStatus,
            savedMessages,
            chat.lastMessageOutgoing,
            chat.isChannel,
            chat.lastMessageId,
            chat.readInboxMaxId,
            chat.readOutboxMaxId,
            chat.unreadCount,
        ) {
            if (!showReadStatus || savedMessages) {
                null
            } else {
                Presence.chatListOutgoingMark(
                    outgoing = chat.lastMessageOutgoing,
                    isChannel = chat.isChannel,
                    lastMessageId = chat.lastMessageId,
                    readInboxMaxId = chat.readInboxMaxId,
                    readOutboxMaxId = chat.readOutboxMaxId,
                    unreadCount = chat.unreadCount,
                )
            }
        }
    val title =
        when {
            savedMessages -> texts.savedMessages
            chat.title.isNotBlank() -> chat.title
            else -> texts.untitled
        }
    val unread = chat.unreadCount
    val loud = unread > 0 && !chat.muted
    ChatRowContainer(
        selected = selected,
        selectingRecipient = selectingRecipient,
        enabled = !selectingRecipient || recipientSelectable,
        onClick = onClick,
        onLongClick = onLongClick,
        onPress = onPress,
        modifier = modifier,
    ) {
        if (showAvatar) {
            val avatarClick =
                if (selectingRecipient) {
                    null
                } else {
                    onAvatarClick ?: onClick
                }
            Box(
                modifier =
                    Modifier
                        .size(ChatRowAvatarSize)
                        .navSharedBounds(
                            navChatAvatarKey(chat.id.value) +
                                if (selectingRecipient) {
                                    "#recipient"
                                } else if (secretChat) {
                                    "#secret"
                                } else {
                                    ""
                                },
                            chatPairTravel = true,
                        )
                        .then(if (avatarClick != null) Modifier.clickable(onClick = avatarClick) else Modifier),
            ) {
                if (savedMessages) {
                    ServiceAvatar(
                        icon = Icons.Outlined.Bookmark,
                        contentDescription = texts.savedMessages,
                        size = ChatRowAvatarSize,
                    )
                } else {
                    val avatarFile =
                        rememberChatAvatar(
                            chat = chat,
                            mediaRepository = mediaRepository,
                        )
                    val previewDemand = avatarFile == null && (!chat.photoKnown || chat.photoCacheKey != null)
                    PeerAvatar(
                        title = title,
                        size = ChatRowAvatarSize,
                        imageFile = avatarFile,
                        previewBytes =
                            rememberStrippedPreview(
                                identity =
                                    Triple(
                                        mediaRepository,
                                        chat.id,
                                        chat.photoCacheKey,
                                    ),
                                demand = previewDemand,
                            ) {
                                mediaRepository?.peerInlineThumbJpeg(
                                    chat.id,
                                    chat.photoCacheKey,
                                )
                            },
                    )
                }
                if (!savedMessages) {
                    ChatOnlineDot(chat, Modifier.align(Alignment.BottomEnd))
                }
            }
            Spacer(Modifier.width(ChatRowMetrics.AvatarGap))
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(ChatRowMetrics.LineSpacing),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (secretChat) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = stringResource(R.string.chats_secret_chat),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .size(ChatMutedMarkSize),
                    )
                }
                Text(
                    text = title,
                    color = if (secretChat) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        Color.Unspecified
                    },
                    style =
                        if (loud) {
                            MaterialTheme.typography.titleMediumEmphasized
                        } else {
                            MaterialTheme.typography.titleMedium
                        },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier
                            .weight(1f, fill = false)
                            .navSharedBounds(
                                navChatTitleKey(chat.id.value) +
                                    if (selectingRecipient) {
                                        "#recipient"
                                    } else if (secretChat) {
                                        "#secret"
                                    } else {
                                        ""
                                    },
                                chatPairTravel = true,
                            )
                            .heightIn(min = ChatRowTitleLineHeight),
                )
                if (!folderTagLabel.isNullOrBlank()) {
                    val tagColor = id.vern.zetagram.core.ui.FolderTagPalette.color(folderTagColor)
                    Text(
                        text = folderTagLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = tagColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .background(
                                color = tagColor.copy(alpha = 0.16f),
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(6.dp),
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                if (chat.isVerified) {
                    Icon(
                        imageVector = Icons.Outlined.Verified,
                        contentDescription = stringResource(R.string.chats_verified),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier =
                            Modifier
                                .offset(y = -ChatTitleMarkLift)
                                .padding(start = ChatTitleMarkGap)
                                .size(ChatMutedMarkSize),
                    )
                }
                SponsorBadge(
                    peerId = chat.id.value,
                    size = ChatMutedMarkSize,
                    gap = ChatTitleMarkGap,
                    modifier = Modifier.offset(y = -ChatTitleMarkLift),
                )
                ChatEmojiStatus(
                    documentId = chat.emojiStatusDocumentId,
                    mediaRepository = mediaRepository,
                )
                if (chat.muted) {
                    Spacer(Modifier.width(ChatTitleMarkGap))
                    Icon(
                        imageVector = Icons.Outlined.NotificationsOff,
                        contentDescription = texts.muted,
                        modifier =
                            Modifier
                                .size(ChatMutedMarkSize)
                                .offset(y = -ChatTitleMarkLift),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            ChatPreviewLine(
                chat = chat,
                texts = texts,
                mediaRepository = mediaRepository,
                loud = loud,
                hidePhotoPreviews = hidePhotoPreviews,
            )
        }
        Spacer(Modifier.width(ChatRowMetrics.RightGap))
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(ChatRowMetrics.RightSpacing),
        ) {
            Row(
                modifier = Modifier.heightIn(min = ChatRowTitleLineHeight),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (outgoingMark != null) {
                    OutgoingStatusMark(
                        pending = outgoingMark.pending,
                        read = outgoingMark.read,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ChatTimeLabel(
                    time = time,
                    pinned = chat.pinned,
                    pinnedLabel = texts.pinned,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showsMentionBadge(chat)) {
                    MentionBadge(
                        muted = chat.muted,
                        description = stringResource(R.string.chats_unread_mentions),
                    )
                }
                if (showsReactionBadge(chat)) {
                    ReactionBadge(
                        muted = chat.muted,
                        description = stringResource(R.string.chats_unread_reactions),
                    )
                }
                UnreadBadge(
                    count = unread,
                    muted = chat.muted,
                    description =
                        if (unread > 0) {
                            pluralStringResource(R.plurals.chats_unread_count, unread, unread)
                        } else {
                            null
                        },
                )
            }
            if (chat.unreadMark && unread == 0 && !showsMentionBadge(chat) &&
                !showsReactionBadge(
                    chat,
                )
            ) {
                UnreadMarkDot(
                    muted = chat.muted,
                    description = stringResource(R.string.chats_marked_unread),
                )
            }
        }
        if (selectingRecipient) {
            Checkbox(
                checked = selected,
                onCheckedChange = null,
                enabled = recipientSelectable,
                modifier =
                    Modifier
                        .size(48.dp)
                        .clearAndSetSemantics { },
                colors =
                    CheckboxDefaults.colors(
                        checkedColor = MaterialTheme.colorScheme.primary,
                        uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        checkmarkColor = MaterialTheme.colorScheme.onPrimary,
                    ),
            )
        }
    }
}

internal fun showsMentionBadge(chat: Chat): Boolean = chat.unreadMentionsCount > 0

internal fun showsReactionBadge(chat: Chat): Boolean = chat.unreadReactionsCount > 0

@Composable
private fun MentionBadge(
    muted: Boolean,
    description: String,
) {
    val scheme = MaterialTheme.colorScheme
    val container = if (muted) scheme.surfaceVariant else scheme.primary
    val content =
        contentColorFor(container).takeIf { it != Color.Unspecified }
            ?: if (muted) scheme.onSurfaceVariant else scheme.onPrimary
    Box(
        modifier =
            Modifier
                .clip(CircleShape)
                .background(container)
                .padding(horizontal = 7.dp, vertical = 2.dp)
                .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "@",
            style = MaterialTheme.typography.labelMedium,
            color = content,
        )
    }
}

@Composable
private fun ReactionBadge(
    muted: Boolean,
    description: String,
) {
    val scheme = MaterialTheme.colorScheme
    val container = if (muted) scheme.surfaceVariant else scheme.primary
    val content =
        contentColorFor(container).takeIf { it != Color.Unspecified }
            ?: if (muted) scheme.onSurfaceVariant else scheme.onPrimary
    Box(
        modifier =
            Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(container)
                .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.EmojiEmotions,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(16.dp),
        )
    }
}

/**
 * `dialog.unread_mark` marker: a chat can be unread with no unread messages, and Telegram shows a
 * dot instead of a counter for it.
 */
@Composable
private fun UnreadMarkDot(
    muted: Boolean,
    description: String,
) {
    Box(
        modifier =
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(
                    if (muted) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primary,
                ).semantics { contentDescription = description },
    )
}

/** Selected rows are a contained 16.dp card, never a full-bleed wash. */
@Composable
private fun ChatRowContainer(
    selected: Boolean,
    selectingRecipient: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onPress: ((Boolean) -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val interactionSource = if (onPress != null) remember { MutableInteractionSource() } else null
    val currentPress = rememberUpdatedState(onPress)
    if (interactionSource != null) {
        LaunchedEffect(interactionSource) {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> currentPress.value?.invoke(true)
                    is PressInteraction.Cancel -> currentPress.value?.invoke(false)
                }
            }
        }
    }
    val clickModifier =
        if (selectingRecipient) {
            Modifier.toggleable(
                value = selected,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = { onClick() },
            )
        } else {
            Modifier.combinedClickable(
                interactionSource = interactionSource,
                onClick = onClick,
                onLongClick = onLongClick,
            )
        }
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = ChatRowHeight)
                .padding(
                    horizontal = ChatRowSideInset,
                    vertical = ChatRowMetrics.ContainerPaddingV,
                ).clip(RoundedCornerShape(ChatRowCorner))
                .background(
                    if (selected) {
                        if (selectingRecipient) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        }
                    } else {
                        Color.Transparent
                    },
                ).then(clickModifier)
                .semantics { if (!selectingRecipient) this.selected = selected }
                .padding(
                    horizontal = ChatRowMetrics.ContentPaddingH,
                    vertical = ChatRowMetrics.ContentPaddingV,
                ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

@Composable
private fun ChatPreviewLine(
    chat: Chat,
    texts: ChatListTexts,
    mediaRepository: MediaRepository?,
    loud: Boolean,
    hidePhotoPreviews: Boolean,
) {
    val bodyColor =
        if (loud) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    var animateTyping by remember(chat.id) { mutableStateOf(chat.typingAction != null) }
    if (chat.typingAction != null) animateTyping = true
    val resources = LocalResources.current
    val serviceTemplate = remember(resources) { serviceMessageCatalog(resources) }
    if (!animateTyping) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = ChatRowPreviewLineHeight)
                    .clipToBounds(),
        ) {
            StaticChatPreviewRow(
                row = chat,
                bodyColor = bodyColor,
                mediaRepository = mediaRepository,
                texts = texts,
                serviceTemplate = serviceTemplate,
                hidePhotoPreviews = hidePhotoPreviews,
            )
        }
        return
    }
    // Static inside the chat morph window: a typing action starting or
    // ending on the push/pop swaps the preview instantly instead of
    // sliding/fading alongside the avatar/title morph (the dots park
    // themselves in TypingDots). liveActionTransition only zeroes its
    // fades when disabled; the slide needs a snap spec of its own.
    val morphWindow = navMorphWindowActive()
    val animations = animationsEnabled() && !morphWindow
    val offsetSpec = if (morphWindow) {
        androidx.compose.animation.core.snap()
    } else {
        id.vern.zetagram.core.ui.components.ControlMotion.offset()
    }
    AppAnimatedContent(
        targetState = chat,
        transitionSpec = { liveActionTransition(animations, offsetSpec) },
        contentKey = { row ->
            row.typingAction?.let { action -> "t:$action:${row.typingName}" }
                ?: "p:${row.lastMessageId}:${row.lastMessagePreview}:${row.lastMessageMediaKind}:${row.lastMessageOutgoing}:${row.lastMessageSenderName}"
        },
        label = "chat-preview",
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = ChatRowPreviewLineHeight)
                .clipToBounds(),
    ) { row ->
        val action = row.typingAction
        if (action != null) {
            Row(
                modifier = Modifier.heightIn(min = ChatRowPreviewLineHeight),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TypingDots(dotColor = MaterialTheme.colorScheme.primary)
                Text(
                    text = typingStatusText(unpackTypingNames(row.typingName), action),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            StaticChatPreviewRow(
                row = row,
                bodyColor = bodyColor,
                mediaRepository = mediaRepository,
                texts = texts,
                serviceTemplate = serviceTemplate,
                hidePhotoPreviews = hidePhotoPreviews,
            )
        }
    }
}

@Composable
private fun StaticChatPreviewRow(
    row: Chat,
    bodyColor: Color,
    mediaRepository: MediaRepository?,
    texts: ChatListTexts,
    serviceTemplate: (String) -> String,
    hidePhotoPreviews: Boolean,
) {
    val media = chatPreviewMedia(row.lastMessageMediaKind)
    val (sender, body) =
        remember(
            row.lastMessagePreview,
            row.lastMessageMediaKind,
            row.lastMessageOutgoing,
            row.lastMessageSenderName,
            row.isGroup,
            row.isChannel,
            texts,
            serviceTemplate,
            hidePhotoPreviews,
        ) {
            val preview =
                formatPreviewText(
                    chat = row,
                    youLabel = texts.you,
                    someoneLabel = texts.someone,
                    mediaLabel = texts::mediaLabel,
                    serviceTemplate = serviceTemplate,
                    hidePhotoLabel = hidePhotoPreviews,
                )
            splitPreviewSender(preview, texts.you)
        }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (mediaRepository != null && media != null &&
            supportsPreviewThumbnail(row, media, hidePhotoPreviews)
        ) {
            LastMessageThumb(row, mediaRepository, media, bodyColor)
        } else if (media != null) {
            ChatPreviewIcon(
                media = media,
                tint = bodyColor,
                hidePhotoPreviews = hidePhotoPreviews,
                photoDescription = texts.photo,
            )
        }
        if (sender != null) {
            Text(
                text = sender,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = bodyColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Pin and time share one chip; plain rows show the time alone. */
@Composable
private fun ChatTimeLabel(
    time: String,
    pinned: Boolean,
    pinnedLabel: String,
) {
    if (time.isEmpty() && !pinned) return
    if (!pinned) {
        Text(
            text = time,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        return
    }
    Surface(
        shape = PinnedChipShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.PushPin,
                contentDescription = pinnedLabel,
                modifier = Modifier.size(12.dp),
            )
            if (time.isNotEmpty()) {
                Text(
                    text = time,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun OnlineDot(modifier: Modifier = Modifier) {
    Box(
        modifier =
            modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .padding(2.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
    )
}

@Composable
internal fun rememberChatAvatar(
    chat: Chat,
    mediaRepository: MediaRepository?,
): File? {
    if (mediaRepository == null || (chat.photoKnown && chat.photoCacheKey == null)) return null
    val key = peerAvatarCacheKey(chat.id, chat.photoCacheKey)
    val generation =
        remember(mediaRepository, key) {
            mediaRepository.cacheGeneration(listOf(key, peerPhotoSmallCacheKey(key)))
        }
    return rememberEnsuredFile(
        generation = rememberCacheGeneration(generation),
        identity = Triple(mediaRepository, chat.id, key),
        demand = true,
        deferWhileScrolling = true,
        resolve = { mediaRepository.cachedSmallAvatar(key) },
        ensure = {
            when (val res = mediaRepository.ensureSmallAvatar(chat.id, key)) {
                is Outcome.Ok -> res.value
                is Outcome.Err -> null
            }
        },
    )
}

@Composable
internal fun ChatOnlineDot(
    chat: Chat,
    modifier: Modifier,
) {
    if (chat.isChannel || chat.isGroup) return
    val live by PeerPresence.flow(chat.id.value).collectAsStateWithLifecycle()
    val status = live?.status ?: chat.peerStatus
    val statusAt = live?.statusAt ?: chat.peerStatusAt
    val now = rememberPeerStatusNow(status, statusAt)
    if (isPeerOnline(status, statusAt, now)) OnlineDot(modifier)
}

@Composable
private fun LastMessageThumb(
    chat: Chat,
    mediaRepository: MediaRepository,
    media: ChatPreviewMedia,
    tint: Color,
) {
    val key = chat.lastMediaThumbCacheKey?.takeIf { it.isNotBlank() }
    val id = MessageId(chat.id, chat.lastMessageId)
    val probe = remember(id, key, chat.lastMessageMediaKind) {
        Message(
            id = id,
            senderId = null,
            text = null,
            date = 0L,
            outgoing = false,
            mediaKind = chat.lastMessageMediaKind,
            thumbCacheKey = key,
        )
    }
    val identity = Triple(mediaRepository, id, key)
    val inline = rememberStrippedPreview(identity) { mediaRepository.inlineThumbJpeg(probe) }
    val file =
        rememberEnsuredFile(
            generation =
                rememberCacheGeneration(
                    remember(mediaRepository, key) { key?.let(mediaRepository::cacheGeneration) },
                ),
            identity = identity,
            demand = key != null,
            deferWhileScrolling = true,
            resolve = { key?.let(mediaRepository::cachedFile) },
            ensure = {
                when (val result = mediaRepository.ensureLocalMessageThumb(probe, MediaPriority.THUMB)) {
                    is Outcome.Ok -> result.value
                    is Outcome.Err -> null
                }
            },
        )
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { ChatRowThumbSize.roundToPx() }
    var failedFile by remember(identity, file) { mutableStateOf(false) }
    val data = file?.takeUnless { failedFile } ?: inline
    val request = remember(context, data, sizePx) {
        data?.let { ImageRequest.Builder(context).data(it).size(sizePx).build() }
    }
    if (request == null) {
        ChatPreviewIcon(media, tint)
        return
    }
    var loaded by remember(request) { mutableStateOf(false) }
    Box(
        Modifier.size(ChatRowThumbSize).clip(ChatThumbShape),
        contentAlignment = Alignment.Center,
    ) {
        if (!loaded) ChatPreviewIcon(media, tint)
        AsyncImage(
            model = request,
            contentDescription = null,
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.Crop,
            onSuccess = { loaded = true },
            onError = { if (data is File) failedFile = true },
        )
    }
}

@Composable
private fun ChatPreviewIcon(
    media: ChatPreviewMedia,
    tint: Color,
    hidePhotoPreviews: Boolean = false,
    photoDescription: String? = null,
) {
    val hiddenPhoto = hidePhotoPreviews && media == ChatPreviewMedia.Photo
    Icon(
        imageVector = if (hiddenPhoto) Icons.Outlined.PhotoCamera else media.icon,
        contentDescription = if (hiddenPhoto) photoDescription else null,
        modifier = Modifier.size(16.dp),
        tint = tint,
    )
}

internal fun supportsPreviewThumbnail(
    chat: Chat,
    media: ChatPreviewMedia?,
    hidePhotoPreviews: Boolean = false,
): Boolean =
    ((media == ChatPreviewMedia.Photo && !hidePhotoPreviews) ||
        media == ChatPreviewMedia.Video || media == ChatPreviewMedia.Gif) &&
        chat.lastMessageId != 0

private val ChatPreviewMedia.icon: ImageVector
    get() =
        when (this) {
            ChatPreviewMedia.Photo -> Icons.Outlined.Image
            ChatPreviewMedia.Video -> Icons.Outlined.Videocam
            ChatPreviewMedia.Gif -> Icons.Outlined.Gif
            ChatPreviewMedia.Sticker -> Icons.Outlined.EmojiEmotions
            ChatPreviewMedia.Voice -> Icons.Outlined.Mic
            ChatPreviewMedia.Audio -> Icons.Outlined.MusicNote
            ChatPreviewMedia.Document -> Icons.AutoMirrored.Outlined.InsertDriveFile
            ChatPreviewMedia.Link -> Icons.Outlined.Link
            ChatPreviewMedia.Checklist -> Icons.Outlined.Checklist
        }

@Composable
internal fun ChatEmojiStatus(
    documentId: Long?,
    mediaRepository: MediaRepository?,
) {
    val id = documentId ?: return
    val key = "emoji:$id"
    val file =
        rememberEnsuredFile(
            generation =
                rememberCacheGeneration(
                    remember(mediaRepository, key) { mediaRepository?.cacheGeneration(key) },
                ),
            identity = mediaRepository to id,
            resolve = { mediaRepository?.cachedFile(key) },
            ensure = {
                val repo = mediaRepository ?: return@rememberEnsuredFile null
                when (val result = repo.ensureCustomEmoji(id, MediaPriority.IDLE)) {
                    is Outcome.Ok -> result.value
                    is Outcome.Err -> null
                }
            },
        )
    EmojiStatusMark(
        file = file,
        size = 18.dp,
        modifier = Modifier.offset(y = -ChatTitleMarkLift),
    )
}
