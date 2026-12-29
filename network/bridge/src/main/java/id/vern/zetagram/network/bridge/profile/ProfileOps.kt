package id.vern.zetagram.network.bridge.profile

import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.BlockedPeersPage
import id.vern.zetagram.core.models.BotCallbackAnswer
import id.vern.zetagram.core.models.BotCommand
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.ContactsSearch
import id.vern.zetagram.core.models.CreatedChat
import id.vern.zetagram.core.models.GlobalMessageSearch
import id.vern.zetagram.core.models.EmojiStatusOption
import id.vern.zetagram.core.models.FavoriteSticker
import id.vern.zetagram.core.models.GroupAdminRights
import id.vern.zetagram.core.models.GroupBannedRights
import id.vern.zetagram.core.models.GroupManagementState
import id.vern.zetagram.core.models.InlineBotResults
import id.vern.zetagram.core.models.ManagedStickerPack
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.ParticipantRights
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.Profile
import id.vern.zetagram.core.models.ProfileMemberPage
import id.vern.zetagram.core.models.PrivacyKey
import id.vern.zetagram.core.models.PrivacySettingsValue
import id.vern.zetagram.core.models.ProfileMusicTrack
import id.vern.zetagram.core.models.ProfileTab
import id.vern.zetagram.core.models.ProfileTabCounts
import id.vern.zetagram.core.models.ReactionChoice
import id.vern.zetagram.core.models.SavedGif
import id.vern.zetagram.core.models.ResolvedPeer
import id.vern.zetagram.core.models.SelfProfileExtras
import id.vern.zetagram.core.models.SearchPeer
import id.vern.zetagram.core.models.StickerCatalog
import id.vern.zetagram.core.models.StickerList
import id.vern.zetagram.core.models.StickerPack
import id.vern.zetagram.core.models.UploadItem

interface ProfileOps {
    suspend fun getProfile(peerId: PeerId): Outcome<Profile>

    suspend fun getProfileInBackground(peerId: PeerId): Outcome<Profile> = getProfile(peerId)

    suspend fun refreshProfile(peerId: PeerId): Outcome<Profile> {
        invalidateProfile(peerId)
        return getProfile(peerId)
    }

    fun invalidateProfile(peerId: PeerId) {}

    suspend fun updateSelfName(firstName: String, lastName: String): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun updateSelfBio(bio: String): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun updateSelfUsername(username: String): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun uploadSelfPhoto(item: UploadItem): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun createGroup(title: String, memberIds: List<PeerId>): Outcome<CreatedChat> =
        Outcome.Err("unsupported")

    /** [kind] is `broadcast`, `megagroup`, or `forum`. */
    suspend fun createChannel(
        title: String,
        about: String,
        kind: String,
    ): Outcome<CreatedChat> = Outcome.Err("unsupported")

    suspend fun getGroupManagementState(chatId: PeerId): Outcome<GroupManagementState> =
        Outcome.Err("unsupported")

    /** Returns invitees the server refused to add. */
    suspend fun getParticipantRights(
        chatId: PeerId,
        userId: PeerId,
    ): Outcome<ParticipantRights> = Outcome.Err("unsupported")

    suspend fun inviteChannelMembers(
        chatId: PeerId,
        memberIds: List<PeerId>,
    ): Outcome<List<PeerId>> = Outcome.Err("unsupported")

    /** Returns invitees the server refused to add. */
    suspend fun addGroupMember(
        chatId: PeerId,
        userId: PeerId,
        forwardLimit: Int,
    ): Outcome<List<PeerId>> = Outcome.Err("unsupported")

    suspend fun removeGroupMember(
        chatId: PeerId,
        userId: PeerId,
        revokeHistory: Boolean,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun setChannelAdmin(
        chatId: PeerId,
        userId: PeerId,
        rights: GroupAdminRights,
        rank: String?,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun setGroupAdmin(
        chatId: PeerId,
        userId: PeerId,
        isAdmin: Boolean,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun setChannelRestrictions(
        chatId: PeerId,
        participantId: PeerId,
        rights: GroupBannedRights,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun setGroupTitle(chatId: PeerId, title: String): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun setGroupPhoto(chatId: PeerId, item: UploadItem): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun setGroupAbout(chatId: PeerId, about: String): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun setGroupUsername(chatId: PeerId, username: String): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun setDefaultRestrictions(
        chatId: PeerId,
        rights: GroupBannedRights,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun transferGroupOwnership(
        chatId: PeerId,
        userId: PeerId,
        password: String,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun setForumEnabled(
        chatId: PeerId,
        enabled: Boolean,
        tabs: Boolean,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun animatedEmojiMax(): Outcome<Int> = Outcome.Ok(0)

    suspend fun customEmojiIsFree(documentId: Long): Outcome<Boolean> = Outcome.Ok(false)

    /** Per-tab shared-media result counts from `messages.getSearchCounters`. */
    suspend fun getProfileTabCounts(
        peerId: PeerId,
        tabs: List<ProfileTab> = ProfileTab.entries,
    ): Outcome<ProfileTabCounts> = Outcome.Err("unsupported")

    /** Paged group members or channel participants with owner/admin/rank roles. */
    suspend fun getProfileMembers(
        peerId: PeerId,
        filter: String = "recent",
        query: String = "",
        offset: Int = 0,
        limit: Int = 50,
    ): Outcome<ProfileMemberPage> = Outcome.Err("unsupported")

    /** Groups and channels shared with a user (`messages.getCommonChats`). */
    suspend fun getCommonChats(
        userId: PeerId,
        maxId: Long = 0,
        limit: Int = 50,
    ): Outcome<List<Chat>> = Outcome.Err("unsupported")

    suspend fun contactsSearch(
        query: String,
        limit: Int = 20,
    ): Outcome<ContactsSearch> = Outcome.Err("unsupported")

    /** The account's saved Telegram contacts (`contacts.getContacts`), sorted by title. */
    suspend fun getContacts(): Outcome<List<SearchPeer>> = Outcome.Err("unsupported")

    suspend fun searchGlobal(
        query: String,
        offsetRate: Int = 0,
        offsetPeerId: PeerId = PeerId(0),
        offsetId: Int = 0,
        limit: Int = 40,
        folderId: Int = 0,
    ): Outcome<GlobalMessageSearch> = Outcome.Err("unsupported")

    suspend fun resolveUsername(username: String): Outcome<ResolvedPeer> = Outcome.Err("unsupported")

    suspend fun getInlineBotResults(
        chatId: PeerId,
        botId: PeerId,
        query: String,
        offset: String = "",
    ): Outcome<InlineBotResults> = Outcome.Err("unsupported")

    suspend fun sendInlineBotResult(
        chatId: PeerId,
        queryId: Long,
        resultId: String,
        replyToMsgId: Int = 0,
        topMsgId: Int = 0,
    ): Outcome<Message> = Outcome.Err("unsupported")

    /** The bot's command menu from `userFull.bot_info.commands`; empty when the bot has none. */
    suspend fun getBotCommands(peerId: PeerId): Outcome<List<BotCommand>> =
        Outcome.Err("unsupported")

    suspend fun getBotCallbackAnswer(
        chatId: PeerId,
        messageId: Int,
        dataHex: String,
    ): Outcome<BotCallbackAnswer> = Outcome.Err("unsupported")

    suspend fun getStickerPack(documentId: Long): Outcome<StickerPack> = Outcome.Err("unsupported")

    suspend fun getStickerSet(
        setId: Long,
        accessHash: Long,
    ): Outcome<StickerPack> = Outcome.Err("unsupported")

    suspend fun getAllStickers(hash: Long = 0L): Outcome<StickerCatalog> = Outcome.Err("unsupported")

    suspend fun getEmojiStickers(hash: Long = 0L): Outcome<StickerCatalog> = Outcome.Err("unsupported")

    suspend fun getStickers(
        emoticon: String,
        hash: Long = 0L,
    ): Outcome<StickerList> = Outcome.Err("unsupported")

    suspend fun getBlockedPeers(offset: Int = 0): Outcome<BlockedPeersPage> =
        Outcome.Err("blocked peers unavailable")

    suspend fun getPrivacySettings(key: PrivacyKey): Outcome<PrivacySettingsValue> =
        Outcome.Err("privacy settings unavailable")

    suspend fun setPrivacySettings(value: PrivacySettingsValue): Outcome<PrivacySettingsValue> =
        Outcome.Err("privacy settings unavailable")

    suspend fun addContact(
        peerId: PeerId,
        firstName: String,
        lastName: String,
    ): Outcome<Unit> = Outcome.Err("add contact unavailable")

    suspend fun searchGlobalFiltered(
        query: String,
        filter: String,
        offsetRate: Int = 0,
        offsetPeerId: PeerId = PeerId(0),
        offsetId: Int = 0,
        limit: Int = 40,
        folderId: Int = 0,
    ): Outcome<GlobalMessageSearch> = Outcome.Err("filtered global search unavailable")

    suspend fun getDefaultReaction(): Outcome<ReactionChoice?> =
        Outcome.Err("default reaction unavailable")

    suspend fun getStandardReactions(): Outcome<List<String>> =
        Outcome.Err("standard reactions unavailable")

    suspend fun setDefaultEmojiReaction(emoticon: String): Outcome<Boolean> =
        Outcome.Err("default reaction unavailable")

    suspend fun getGifCandidates(): Outcome<List<SavedGif>> =
        Outcome.Err("saved gifs unavailable")

    suspend fun setSavedGif(documentId: Long, unsave: Boolean): Outcome<Boolean> =
        Outcome.Err("saved gifs unavailable")

    suspend fun installStickerSet(
        setId: Long,
        accessHash: Long,
        archived: Boolean = false,
    ): Outcome<Boolean> = Outcome.Err("sticker sets unavailable")

    suspend fun uninstallStickerSet(setId: Long, accessHash: Long): Outcome<Boolean> =
        Outcome.Err("sticker sets unavailable")

    suspend fun setStickerSetArchived(
        setId: Long,
        accessHash: Long,
        archived: Boolean,
    ): Outcome<Boolean> = Outcome.Err("sticker sets unavailable")

    suspend fun getTrendingStickerSets(): Outcome<List<ManagedStickerPack>> =
        Outcome.Err("sticker sets unavailable")

    suspend fun getArchivedStickerSets(): Outcome<List<ManagedStickerPack>> =
        Outcome.Err("sticker sets unavailable")

    suspend fun getFavoriteStickers(): Outcome<List<FavoriteSticker>> =
        Outcome.Err("favorite stickers unavailable")

    suspend fun getStickerCandidates(): Outcome<List<FavoriteSticker>> =
        Outcome.Err("favorite stickers unavailable")

    suspend fun setFavoriteSticker(documentId: Long, unfave: Boolean): Outcome<Boolean> =
        Outcome.Err("favorite stickers unavailable")

    suspend fun getEmojiStatusOptions(): Outcome<List<EmojiStatusOption>> =
        Outcome.Err("emoji status unavailable")

    suspend fun setEmojiStatus(
        documentId: Long,
        collectibleId: Long? = null,
        until: Int? = null,
    ): Outcome<Boolean> = Outcome.Err("emoji status unavailable")

    suspend fun getDefaultBackgroundEmojis(): Outcome<List<Long>> =
        Outcome.Err("profile color unavailable")

    suspend fun getSelfProfileExtras(): Outcome<SelfProfileExtras> =
        Outcome.Err("profile extras unavailable")

    suspend fun setBirthday(day: Int, month: Int, year: Int?): Outcome<Boolean> =
        Outcome.Err("profile extras unavailable")

    suspend fun setPersonalChannel(channelId: Long): Outcome<Boolean> =
        Outcome.Err("profile extras unavailable")

    suspend fun getMusicCandidates(): Outcome<List<ProfileMusicTrack>> =
        Outcome.Err("profile music unavailable")

    /** Saved-music tracks on a peer profile (`users.getSavedMusic`). */
    suspend fun getPeerProfileMusic(
        peerId: id.vern.zetagram.core.models.PeerId,
        offset: Int = 0,
        limit: Int = 50,
    ): Outcome<List<ProfileMusicTrack>> = Outcome.Err("profile music unavailable")

    suspend fun setProfileMusic(documentId: Long, unsave: Boolean): Outcome<Boolean> =
        Outcome.Err("profile music unavailable")

    suspend fun setProfileColor(
        forProfile: Boolean,
        color: Int?,
        backgroundEmojiId: Long? = null,
    ): Outcome<Boolean> = Outcome.Err("profile color unavailable")

    suspend fun setUsernameActive(username: String, active: Boolean): Outcome<Boolean> =
        Outcome.Err("collectible usernames unavailable")

    suspend fun reorderUsernames(order: List<String>): Outcome<Boolean> =
        Outcome.Err("collectible usernames unavailable")

    suspend fun uploadSelfProfileVideo(item: UploadItem): Outcome<Unit> =
        Outcome.Err("profile video unavailable")
}
