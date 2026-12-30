package id.vern.zetagram.network.bridge.profile

import id.vern.zetagram.core.models.BotCallbackAnswer
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.ContactsSearch
import id.vern.zetagram.core.models.CreatedChat
import id.vern.zetagram.core.models.GlobalMessageSearch
import id.vern.zetagram.core.models.GroupAdminRights
import id.vern.zetagram.core.models.GroupBannedRights
import id.vern.zetagram.core.models.GroupManagementState
import id.vern.zetagram.core.models.InlineBotResult
import id.vern.zetagram.core.models.InlineBotResults
import id.vern.zetagram.core.models.ParticipantRights
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.PrivacyAudience
import id.vern.zetagram.core.models.PrivacyKey
import id.vern.zetagram.core.models.PrivacySettingsValue
import id.vern.zetagram.core.models.Profile
import id.vern.zetagram.core.models.ProfileExtras
import id.vern.zetagram.core.models.ProfileMember
import id.vern.zetagram.core.models.ProfileMemberPage
import id.vern.zetagram.core.models.ResolvedPeer
import id.vern.zetagram.core.models.SearchPeer
import id.vern.zetagram.core.models.StickerCatalog
import id.vern.zetagram.core.models.StickerList
import id.vern.zetagram.core.models.StickerPack
import id.vern.zetagram.core.models.isForcedVerifiedUser
import id.vern.zetagram.network.bridge.message.toModel as toMessageModel
import uniffi.monogram_mtproto.ProfileDto

internal fun ProfileDto.toModel(): Profile {
    val extra = ProfileExtras.parse(extraJson)
    return Profile(
        id = PeerId(id),
        kind = kind,
        title = title,
        username = username,
        firstName = extra.firstName,
        lastName = extra.lastName,
        about = about,
        avatarCacheKey = avatarCacheKey,
        avatarKnown = avatarKnown,
        isSelf = isSelf,
        status = status,
        statusAt = statusAt,
        phone = extra.phone,
        membersCount = extra.membersCount,
        onlineCount = extra.onlineCount,
        commonChatsCount = extra.commonChatsCount,
        isBot = extra.isBot,
        isVerified = extra.isVerified || isForcedVerifiedUser(id),
        isScam = extra.isScam,
        isPremium = extra.isPremium,
        emojiStatusDocumentId = extra.emojiStatusDocumentId,
        canViewParticipants = extra.canViewParticipants,
        blockedByMe = extra.blockedByMe,
        chatAccess = extra.chatAccess,
    )
}

internal fun parseProfileMembers(json: String): ProfileMemberPage {
    val root = org.json.JSONObject(json)
    val members = root.optJSONArray("members")?.let { array ->
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val id = item.optLong("id", 0L)
            if (id == 0L) return@mapNotNull null
            ProfileMember(
                id = PeerId(item.optLong("peer", id)),
                title = item.optString("title").ifBlank { id.toString() },
                username = item.optString("username").takeIf { it.isNotBlank() },
                avatarCacheKey = item.optString("avatar").takeIf { it.isNotBlank() },
                status = item.optString("status").takeIf { it.isNotBlank() },
                statusAt = item.optLong("status_at", 0L).takeIf { item.has("status_at") },
                role = item.optString("role").ifBlank { ProfileMember.ROLE_MEMBER },
                rank = item.optString("rank").takeIf { it.isNotBlank() },
            )
        }
    } ?: emptyList()
    return ProfileMemberPage(
        count = root.optInt("count", members.size),
        members = members,
    )
}

internal fun parseCommonChats(json: String): List<Chat> {
    val root = org.json.JSONObject(json)
    val chats = root.optJSONArray("chats") ?: return emptyList()
    return (0 until chats.length()).mapNotNull { index ->
        val item = chats.optJSONObject(index) ?: return@mapNotNull null
        val id = item.optLong("id", 0L)
        if (id == 0L) return@mapNotNull null
        val kind = item.optString("kind")
        Chat(
            id = PeerId(id),
            title = item.optString("title").ifBlank { id.toString() },
            isChannel = kind == "channel",
            isGroup = kind == "group" || kind == "chat",
            photoCacheKey = item.optString("avatar").takeIf { it.isNotBlank() },
        )
    }
}

internal fun uniffi.monogram_mtproto.StickerPackDto.toModel(): StickerPack = StickerPack(
    id = id,
    title = title,
    shortName = shortName,
    count = count,
    isEmoji = isEmoji,
    previewDocumentIds = previewDocumentIds,
    accessHash = accessHash,
)

internal fun uniffi.monogram_mtproto.StickerPackDetailDto.toModel(): StickerPack = StickerPack(
    id = id,
    title = title,
    shortName = shortName,
    count = count,
    isEmoji = isEmoji,
    previewDocumentIds = previewDocumentIds,
    accessHash = accessHash,
    premiumDocumentIds = premiumDocumentIds,
)

internal fun uniffi.monogram_mtproto.StickerCatalogDto.toModel() = StickerCatalog(
    hash = hash,
    notModified = notModified,
    sets = sets.map { it.toModel() },
)

internal fun uniffi.monogram_mtproto.StickerSuggestionListDto.toModel() = StickerList(
    hash = hash,
    notModified = notModified,
    documentIds = documentIds,
    premiumDocumentIds = premiumDocumentIds,
)

internal fun uniffi.monogram_mtproto.ResolvedPeerDto.toModel() = ResolvedPeer(
    peerId = PeerId(peerId),
    username = username,
    title = title,
    isBot = isBot,
)

internal fun uniffi.monogram_mtproto.InlineBotResultDto.toModel() = InlineBotResult(
    id = id,
    kind = kind,
    title = title,
    description = description,
    url = url,
    documentId = documentId,
    thumbCacheKey = thumbCacheKey,
)

internal fun uniffi.monogram_mtproto.BotCallbackAnswerDto.toModel() = BotCallbackAnswer(
    alert = alert,
    message = message,
    url = url,
    cacheTime = cacheTime,
)

internal fun uniffi.monogram_mtproto.InlineBotResultsDto.toModel() = InlineBotResults(
    queryId = queryId,
    gallery = gallery,
    nextOffset = nextOffset,
    cacheTime = cacheTime,
    results = results.map { it.toModel() },
)

internal fun uniffi.monogram_mtproto.SearchPeerDto.toModel() = SearchPeer(
    id = PeerId(peerId),
    title = title,
    username = username,
    kind = kind,
    isBot = isBot,
    isGroup = isGroup,
    isChannel = isChannel,
)

internal fun uniffi.monogram_mtproto.ContactsSearchDto.toModel() = ContactsSearch(
    people = people.map { it.toModel() },
    chats = chats.map { it.toModel() },
)

internal fun uniffi.monogram_mtproto.GlobalMessageSearchDto.toModel() = GlobalMessageSearch(
    messages = messages.map { it.toMessageModel() },
    nextRate = nextRate,
    nextPeerId = PeerId(nextPeerId),
    nextOffsetId = nextOffsetId,
)

internal fun uniffi.monogram_mtproto.GroupAdminRightsDto.toModel() = GroupAdminRights(
    changeInfo = changeInfo,
    postMessages = postMessages,
    editMessages = editMessages,
    deleteMessages = deleteMessages,
    banUsers = banUsers,
    inviteUsers = inviteUsers,
    pinMessages = pinMessages,
    addAdmins = addAdmins,
    anonymous = anonymous,
    manageCall = manageCall,
    other = other,
    manageTopics = manageTopics,
    postStories = postStories,
    editStories = editStories,
    deleteStories = deleteStories,
    manageDirectMessages = manageDirectMessages,
    manageRanks = manageRanks,
    manageLinkedPeers = manageLinkedPeers,
    manageWelcomeMessages = manageWelcomeMessages,
)

internal fun GroupAdminRights.toDto() = uniffi.monogram_mtproto.GroupAdminRightsDto(
    changeInfo = changeInfo,
    postMessages = postMessages,
    editMessages = editMessages,
    deleteMessages = deleteMessages,
    banUsers = banUsers,
    inviteUsers = inviteUsers,
    pinMessages = pinMessages,
    addAdmins = addAdmins,
    anonymous = anonymous,
    manageCall = manageCall,
    other = other,
    manageTopics = manageTopics,
    postStories = postStories,
    editStories = editStories,
    deleteStories = deleteStories,
    manageDirectMessages = manageDirectMessages,
    manageRanks = manageRanks,
    manageLinkedPeers = manageLinkedPeers,
    manageWelcomeMessages = manageWelcomeMessages,
)

internal fun uniffi.monogram_mtproto.GroupBannedRightsDto.toModel() = GroupBannedRights(
    viewMessages = viewMessages,
    sendMessages = sendMessages,
    sendMedia = sendMedia,
    sendStickers = sendStickers,
    sendGifs = sendGifs,
    sendGames = sendGames,
    sendInline = sendInline,
    embedLinks = embedLinks,
    sendPolls = sendPolls,
    changeInfo = changeInfo,
    inviteUsers = inviteUsers,
    pinMessages = pinMessages,
    manageTopics = manageTopics,
    sendPhotos = sendPhotos,
    sendVideos = sendVideos,
    sendRoundVideos = sendRoundVideos,
    sendAudios = sendAudios,
    sendVoices = sendVoices,
    sendDocs = sendDocs,
    sendPlain = sendPlain,
    editRank = editRank,
    sendReactions = sendReactions,
    manageLinkedPeers = manageLinkedPeers,
    untilDate = untilDate,
)

internal fun GroupBannedRights.toDto() = uniffi.monogram_mtproto.GroupBannedRightsDto(
    viewMessages = viewMessages,
    sendMessages = sendMessages,
    sendMedia = sendMedia,
    sendStickers = sendStickers,
    sendGifs = sendGifs,
    sendGames = sendGames,
    sendInline = sendInline,
    embedLinks = embedLinks,
    sendPolls = sendPolls,
    changeInfo = changeInfo,
    inviteUsers = inviteUsers,
    pinMessages = pinMessages,
    manageTopics = manageTopics,
    sendPhotos = sendPhotos,
    sendVideos = sendVideos,
    sendRoundVideos = sendRoundVideos,
    sendAudios = sendAudios,
    sendVoices = sendVoices,
    sendDocs = sendDocs,
    sendPlain = sendPlain,
    editRank = editRank,
    sendReactions = sendReactions,
    manageLinkedPeers = manageLinkedPeers,
    untilDate = untilDate,
)

internal fun uniffi.monogram_mtproto.GroupManagementStateDto.toModel() = GroupManagementState(
    kind = kind,
    selfId = PeerId(selfId),
    creator = creator,
    left = left,
    isAdmin = isAdmin,
    adminRights = adminRights.toModel(),
    bannedRights = bannedRights.toModel(),
    defaultBannedRights = defaultBannedRights.toModel(),
    forum = forum,
    forumTabs = forumTabs,
    canSetUsername = canSetUsername,
)

internal fun uniffi.monogram_mtproto.CreatedChatDto.toModel() = CreatedChat(
    chatId = PeerId(chatId),
    missingInviteeIds = missingInviteeIds.map(::PeerId),
)

internal fun uniffi.monogram_mtproto.ParticipantRightsDto.toModel() = ParticipantRights(
    isAdmin = isAdmin,
    adminRights = adminRights.toModel(),
    bannedRights = bannedRights.toModel(),
    rank = rank,
)

internal fun PrivacyKey.toDto(): uniffi.monogram_mtproto.PrivacyKeyDto = when (this) {
    PrivacyKey.StatusTimestamp -> uniffi.monogram_mtproto.PrivacyKeyDto.STATUS_TIMESTAMP
    PrivacyKey.ChatInvite -> uniffi.monogram_mtproto.PrivacyKeyDto.CHAT_INVITE
    PrivacyKey.PhoneCall -> uniffi.monogram_mtproto.PrivacyKeyDto.PHONE_CALL
    PrivacyKey.PhoneP2P -> uniffi.monogram_mtproto.PrivacyKeyDto.PHONE_P2P
    PrivacyKey.Forwards -> uniffi.monogram_mtproto.PrivacyKeyDto.FORWARDS
    PrivacyKey.ProfilePhoto -> uniffi.monogram_mtproto.PrivacyKeyDto.PROFILE_PHOTO
    PrivacyKey.PhoneNumber -> uniffi.monogram_mtproto.PrivacyKeyDto.PHONE_NUMBER
    PrivacyKey.AddedByPhone -> uniffi.monogram_mtproto.PrivacyKeyDto.ADDED_BY_PHONE
    PrivacyKey.VoiceMessages -> uniffi.monogram_mtproto.PrivacyKeyDto.VOICE_MESSAGES
    PrivacyKey.About -> uniffi.monogram_mtproto.PrivacyKeyDto.ABOUT
    PrivacyKey.Birthday -> uniffi.monogram_mtproto.PrivacyKeyDto.BIRTHDAY
    PrivacyKey.StarGiftsAutoSave -> uniffi.monogram_mtproto.PrivacyKeyDto.STAR_GIFTS_AUTO_SAVE
    PrivacyKey.NoPaidMessages -> uniffi.monogram_mtproto.PrivacyKeyDto.NO_PAID_MESSAGES
    PrivacyKey.SavedMusic -> uniffi.monogram_mtproto.PrivacyKeyDto.SAVED_MUSIC
}

private fun uniffi.monogram_mtproto.PrivacyKeyDto.toModel(): PrivacyKey = when (this) {
    uniffi.monogram_mtproto.PrivacyKeyDto.STATUS_TIMESTAMP -> PrivacyKey.StatusTimestamp
    uniffi.monogram_mtproto.PrivacyKeyDto.CHAT_INVITE -> PrivacyKey.ChatInvite
    uniffi.monogram_mtproto.PrivacyKeyDto.PHONE_CALL -> PrivacyKey.PhoneCall
    uniffi.monogram_mtproto.PrivacyKeyDto.PHONE_P2P -> PrivacyKey.PhoneP2P
    uniffi.monogram_mtproto.PrivacyKeyDto.FORWARDS -> PrivacyKey.Forwards
    uniffi.monogram_mtproto.PrivacyKeyDto.PROFILE_PHOTO -> PrivacyKey.ProfilePhoto
    uniffi.monogram_mtproto.PrivacyKeyDto.PHONE_NUMBER -> PrivacyKey.PhoneNumber
    uniffi.monogram_mtproto.PrivacyKeyDto.ADDED_BY_PHONE -> PrivacyKey.AddedByPhone
    uniffi.monogram_mtproto.PrivacyKeyDto.VOICE_MESSAGES -> PrivacyKey.VoiceMessages
    uniffi.monogram_mtproto.PrivacyKeyDto.ABOUT -> PrivacyKey.About
    uniffi.monogram_mtproto.PrivacyKeyDto.BIRTHDAY -> PrivacyKey.Birthday
    uniffi.monogram_mtproto.PrivacyKeyDto.STAR_GIFTS_AUTO_SAVE -> PrivacyKey.StarGiftsAutoSave
    uniffi.monogram_mtproto.PrivacyKeyDto.NO_PAID_MESSAGES -> PrivacyKey.NoPaidMessages
    uniffi.monogram_mtproto.PrivacyKeyDto.SAVED_MUSIC -> PrivacyKey.SavedMusic
}

internal fun PrivacySettingsValue.toDto(): uniffi.monogram_mtproto.PrivacySettingsDto =
    uniffi.monogram_mtproto.PrivacySettingsDto(
        key = key.toDto(),
        audience = when (audience) {
            PrivacyAudience.Everybody -> uniffi.monogram_mtproto.PrivacyAudienceDto.EVERYBODY
            PrivacyAudience.MyContacts -> uniffi.monogram_mtproto.PrivacyAudienceDto.MY_CONTACTS
            PrivacyAudience.Nobody -> uniffi.monogram_mtproto.PrivacyAudienceDto.NOBODY
        },
        alwaysAllowUserIds = alwaysAllowUserIds,
        neverAllowUserIds = neverAllowUserIds,
        alwaysAllowChatIds = alwaysAllowChatIds,
        neverAllowChatIds = neverAllowChatIds,
        allowCloseFriends = allowCloseFriends,
        allowPremium = allowPremium,
        bots = bots,
        disallowContacts = disallowContacts,
    )

internal fun uniffi.monogram_mtproto.PrivacySettingsDto.toModel(): PrivacySettingsValue =
    PrivacySettingsValue(
        key = key.toModel(),
        audience = when (audience) {
            uniffi.monogram_mtproto.PrivacyAudienceDto.EVERYBODY -> PrivacyAudience.Everybody
            uniffi.monogram_mtproto.PrivacyAudienceDto.MY_CONTACTS -> PrivacyAudience.MyContacts
            uniffi.monogram_mtproto.PrivacyAudienceDto.NOBODY -> PrivacyAudience.Nobody
        },
        alwaysAllowUserIds = alwaysAllowUserIds,
        neverAllowUserIds = neverAllowUserIds,
        alwaysAllowChatIds = alwaysAllowChatIds,
        neverAllowChatIds = neverAllowChatIds,
        allowCloseFriends = allowCloseFriends,
        allowPremium = allowPremium,
        bots = bots,
        disallowContacts = disallowContacts,
    )
