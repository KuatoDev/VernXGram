package id.vern.zetagram.network.bridge.chat

import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.Folder
import id.vern.zetagram.core.models.ForumTopic
import id.vern.zetagram.core.models.ForumTopicsPage
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.SharedFolderChat
import id.vern.zetagram.core.models.SharedFolderInvite
import id.vern.zetagram.core.models.SharedFolderInvites
import id.vern.zetagram.core.models.SharedFolderPreview
import id.vern.zetagram.core.models.SharedFolderRights
import id.vern.zetagram.core.models.isForcedVerifiedChat
import uniffi.monogram_mtproto.ChatDto
import uniffi.monogram_mtproto.FolderDto
import uniffi.monogram_mtproto.ForumTopicDto
import uniffi.monogram_mtproto.ForumTopicsPageDto
import uniffi.monogram_mtproto.SharedFolderChatDto
import uniffi.monogram_mtproto.SharedFolderInviteDto
import uniffi.monogram_mtproto.SharedFolderInvitesDto
import uniffi.monogram_mtproto.SharedFolderPreviewDto
import uniffi.monogram_mtproto.SharedFolderRightsDto

internal fun List<ChatDto>.toChatModels(assignPinOrder: Boolean = true): List<Chat> {
    var pin = 0
    return map { dto ->
        dto.toModel(pinnedOrder = if (assignPinOrder && dto.pinned) pin++ else Int.MAX_VALUE)
    }
}

internal fun ChatDto.toModel(pinnedOrder: Int = Int.MAX_VALUE): Chat = Chat(
    id = PeerId(id),
    title = title,
    isChannel = isChannel,
    isGroup = isGroup,
    isForum = isForum,
    left = left,
    unreadCount = unreadCount,
    lastMessagePreview = lastMessagePreview,
    lastMessageOutgoing = lastMessageOutgoing,
    pinnedOrder = pinnedOrder,
    lastMessageDate = lastMessageDate,
    photoCacheKey = photoCacheKey,
    photoKnown = photoKnown,
    lastMediaThumbCacheKey = lastMediaThumbCacheKey,
    lastMessageId = lastMessageId,
    canView = canView,
    accessKnown = writeAccessKnown,
    canSendPlain = canSendPlain,
    canSendPhotos = canSendPhotos,
    canSendPolls = canSendPolls,
    canForward = canForward,
    canDeleteOthers = canDeleteOthers,
    canManageTopics = canManageTopics,
    archived = archived,
    muted = muted,
    muteOverride = muteOverride,
    unreadMark = unreadMark,
    unreadMentionsCount = unreadMentionsCount,
    unreadReactionsCount = unreadReactionsCount,
    isContact = isContact,
    isBot = isBot,
    isVerified = isVerified || isForcedVerifiedChat(id),
    pinned = pinned,
    readInboxMaxId = readInboxMaxId,
    readOutboxMaxId = readOutboxMaxId,
    peerStatus = peerStatus,
    peerStatusAt = peerStatusAt,
    emojiStatusDocumentId = emojiStatusDocumentId,
)

internal fun FolderDto.toModel(): Folder = Folder(
    id = id,
    title = title,
    chatIds = chatIds.map(::PeerId),
    pinnedChatIds = pinnedChatIds.map(::PeerId),
    excludeChatIds = excludeChatIds.map(::PeerId),
    includeContacts = includeContacts,
    includeNonContacts = includeNonContacts,
    includeGroups = includeGroups,
    includeChannels = includeChannels,
    includeBots = includeBots,
    excludeMuted = excludeMuted,
    excludeRead = excludeRead,
    excludeArchived = excludeArchived,
    shared = shared,
)

internal fun Folder.toDto(): FolderDto = FolderDto(
    id = id,
    title = title,
    chatIds = chatIds.map { it.value },
    excludeChatIds = excludeChatIds.map { it.value },
    includeContacts = includeContacts,
    includeNonContacts = includeNonContacts,
    includeGroups = includeGroups,
    includeChannels = includeChannels,
    includeBots = includeBots,
    excludeMuted = excludeMuted,
    excludeRead = excludeRead,
    excludeArchived = excludeArchived,
    // Folder emoji is not a feature: always send empty so a save clears
    // any emoticon the server auto-assigned or another client set.
    emoticon = "",
    pinnedChatIds = pinnedChatIds.map { it.value },
    shared = shared,
)

internal fun SharedFolderChatDto.toModel(): SharedFolderChat = SharedFolderChat(
    chatId = PeerId(chatId),
    title = title,
    kind = kind,
    alreadyJoined = alreadyJoined,
)

internal fun SharedFolderInviteDto.toModel(): SharedFolderInvite = SharedFolderInvite(
    title = title,
    url = url,
    slug = slug,
    chatIds = chatIds.map(::PeerId),
)

internal fun SharedFolderInvitesDto.toModel(): SharedFolderInvites = SharedFolderInvites(
    invites = invites.map { it.toModel() },
    chats = chats.map { it.toModel() },
)

internal fun SharedFolderPreviewDto.toModel(): SharedFolderPreview = SharedFolderPreview(
    alreadyJoined = alreadyJoined,
    filterId = filterId,
    title = title,
    emoticon = emoticon,
    chats = chats.map { it.toModel() },
)

internal fun SharedFolderRightsDto.toModel(): SharedFolderRights = SharedFolderRights(
    shared = shared,
    hasMyInvites = hasMyInvites,
)

internal fun ForumTopicDto.toModel(pinnedOrder: Int = Int.MAX_VALUE): ForumTopic = ForumTopic(
    id = id,
    title = title,
    iconColor = iconColor,
    iconEmojiId = iconEmojiId,
    topMessageId = topMessage,
    topMessageDate = topMessageDate,
    date = date,
    unreadCount = unreadCount,
    unreadMentionsCount = unreadMentionsCount,
    readInboxMaxId = readInboxMaxId,
    pinned = pinned,
    closed = closed,
    hidden = hidden,
    short = short,
    deleted = deleted,
    lastMessagePreview = lastMessagePreview,
    pinnedOrder = if (pinned) pinnedOrder else Int.MAX_VALUE,
    muteUntil = muteUntil,
    hasNotifySettings = hasNotifySettings,
)

internal fun ForumTopicsPageDto.toModel(): ForumTopicsPage {
    var pin = 0
    return ForumTopicsPage(
        count = count,
        topics = topics
            .map { it.toModel(pinnedOrder = if (it.pinned) pin++ else Int.MAX_VALUE) }
            .filterNot { it.deleted },
    )
}
