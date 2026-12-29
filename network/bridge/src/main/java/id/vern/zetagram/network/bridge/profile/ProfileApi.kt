package id.vern.zetagram.network.bridge.profile

import id.vern.zetagram.core.common.AppLog
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.BlockedPeer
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
import id.vern.zetagram.core.models.PrivacyKey
import id.vern.zetagram.core.models.PrivacySettingsValue
import id.vern.zetagram.core.models.Profile
import id.vern.zetagram.core.models.ProfileMemberPage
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
import id.vern.zetagram.network.bridge.message.toDto
import id.vern.zetagram.network.bridge.message.toModel as toMessageModel
import id.vern.zetagram.network.bridge.session.DispatchClass
import id.vern.zetagram.network.bridge.session.SessionCore

internal class ProfileApi(
    private val core: SessionCore,
) : ProfileOps {
    private data class CachedProfile(
        val handle: Long,
        val version: SessionCore.ProfileVersion,
        val resolvedPeerVersion: Long,
        val selfPeerVersion: Long,
        val expiresAtMs: Long,
        val profile: Profile,
    )

    private val cacheLock = Any()
    private val cache =
        object : LinkedHashMap<Long, CachedProfile>(32, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, CachedProfile>?): Boolean =
                size > MAX_CACHED_PROFILES
        }
    override suspend fun contactsSearch(
        query: String,
        limit: Int,
    ): Outcome<ContactsSearch> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("contactsSearch failed") { activeHandle ->
            core.native.contactsSearch(activeHandle, query, limit).toModel()
        }
    }

    override suspend fun getContacts(): Outcome<List<SearchPeer>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getContacts failed") { activeHandle ->
            core.native.getContacts(activeHandle).map { it.toModel() }
        }
    }

    override suspend fun searchGlobal(
        query: String,
        offsetRate: Int,
        offsetPeerId: PeerId,
        offsetId: Int,
        limit: Int,
        folderId: Int,
    ): Outcome<GlobalMessageSearch> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("searchGlobal failed") { activeHandle ->
            core.native
                .searchGlobal(
                    activeHandle,
                    query,
                    offsetRate,
                    offsetPeerId.value,
                    offsetId,
                    limit,
                    folderId,
                ).toModel()
        }
    }

    override suspend fun getBotCommands(peerId: PeerId): Outcome<List<BotCommand>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getBotCommands failed") { handle ->
            core.native.getBotCommands(handle, peerId.value).map { dto ->
                BotCommand(command = dto.command, description = dto.description)
            }
        }
    }

    override suspend fun getProfile(peerId: PeerId): Outcome<Profile> = loadProfile(peerId, background = false)

    override suspend fun getProfileInBackground(peerId: PeerId): Outcome<Profile> = loadProfile(peerId, background = true)

    override suspend fun updateSelfName(firstName: String, lastName: String): Outcome<Unit> =
        editSelfProfile("updateSelfName failed") { handle ->
            core.native.updateSelfName(handle, firstName, lastName)
        }

    override suspend fun updateSelfBio(bio: String): Outcome<Unit> =
        editSelfProfile("updateSelfBio failed") { handle ->
            core.native.updateSelfBio(handle, bio)
        }

    override suspend fun updateSelfUsername(username: String): Outcome<Unit> =
        editSelfProfile("updateSelfUsername failed") { handle ->
            core.native.updateSelfUsername(handle, username)
        }

    override suspend fun uploadSelfPhoto(item: UploadItem): Outcome<Unit> =
        editSelfProfile("uploadSelfPhoto failed") { handle ->
            core.native.uploadSelfPhoto(handle, item.toDto())
        }

    override suspend fun createGroup(
        title: String,
        memberIds: List<PeerId>,
    ): Outcome<CreatedChat> = groupWrite("createGroup failed") { handle ->
        core.native.createGroup(handle, title, memberIds.map { it.value }).toModel()
    }

    override suspend fun createChannel(
        title: String,
        about: String,
        kind: String,
    ): Outcome<CreatedChat> = groupWrite("createChannel failed") { handle ->
        core.native.createChannel(handle, title, about, kind).toModel()
    }

    override suspend fun getGroupManagementState(
        chatId: PeerId,
    ): Outcome<GroupManagementState> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getGroupManagementState failed") { handle ->
            core.native.getGroupManagementState(handle, chatId.value).toModel()
        }
    }

    override suspend fun getParticipantRights(
        chatId: PeerId,
        userId: PeerId,
    ): Outcome<ParticipantRights> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getParticipantRights failed") { handle ->
            core.native.getParticipantRights(handle, chatId.value, userId.value).toModel()
        }
    }

    override suspend fun inviteChannelMembers(
        chatId: PeerId,
        memberIds: List<PeerId>,
    ): Outcome<List<PeerId>> = groupWrite("inviteChannelMembers failed", chatId) { handle ->
        core.native.inviteChannelMembers(handle, chatId.value, memberIds.map { it.value })
            .map(::PeerId)
    }

    override suspend fun addGroupMember(
        chatId: PeerId,
        userId: PeerId,
        forwardLimit: Int,
    ): Outcome<List<PeerId>> = groupWrite("addGroupMember failed", chatId) { handle ->
        core.native.addGroupMember(handle, chatId.value, userId.value, forwardLimit)
            .map(::PeerId)
    }

    override suspend fun removeGroupMember(
        chatId: PeerId,
        userId: PeerId,
        revokeHistory: Boolean,
    ): Outcome<Unit> = groupWrite("removeGroupMember failed", chatId) { handle ->
        core.native.removeGroupMember(handle, chatId.value, userId.value, revokeHistory)
    }

    override suspend fun setChannelAdmin(
        chatId: PeerId,
        userId: PeerId,
        rights: GroupAdminRights,
        rank: String?,
    ): Outcome<Unit> = groupWrite("setChannelAdmin failed", chatId) { handle ->
        core.native.setChannelAdmin(handle, chatId.value, userId.value, rights.toDto(), rank)
    }

    override suspend fun setGroupAdmin(
        chatId: PeerId,
        userId: PeerId,
        isAdmin: Boolean,
    ): Outcome<Unit> = groupWrite("setGroupAdmin failed", chatId) { handle ->
        core.native.setGroupAdmin(handle, chatId.value, userId.value, isAdmin)
    }

    override suspend fun setChannelRestrictions(
        chatId: PeerId,
        participantId: PeerId,
        rights: GroupBannedRights,
    ): Outcome<Unit> = groupWrite("setChannelRestrictions failed", chatId) { handle ->
        core.native.setChannelRestrictions(
            handle,
            chatId.value,
            participantId.value,
            rights.toDto(),
        )
    }

    override suspend fun setGroupTitle(chatId: PeerId, title: String): Outcome<Unit> =
        groupWrite("setGroupTitle failed", chatId) { handle ->
            core.native.setGroupTitle(handle, chatId.value, title)
        }

    override suspend fun setGroupPhoto(chatId: PeerId, item: UploadItem): Outcome<Unit> =
        groupWrite("setGroupPhoto failed", chatId) { handle ->
            core.native.setGroupPhoto(handle, chatId.value, item.toDto())
        }

    override suspend fun setGroupAbout(chatId: PeerId, about: String): Outcome<Unit> =
        groupWrite("setGroupAbout failed", chatId) { handle ->
            core.native.setGroupAbout(handle, chatId.value, about)
        }

    override suspend fun setGroupUsername(chatId: PeerId, username: String): Outcome<Unit> =
        groupWrite("setGroupUsername failed", chatId) { handle ->
            core.native.setGroupUsername(handle, chatId.value, username)
        }

    override suspend fun setDefaultRestrictions(
        chatId: PeerId,
        rights: GroupBannedRights,
    ): Outcome<Unit> = groupWrite("setDefaultRestrictions failed", chatId) { handle ->
        core.native.setDefaultRestrictions(handle, chatId.value, rights.toDto())
    }

    override suspend fun transferGroupOwnership(
        chatId: PeerId,
        userId: PeerId,
        password: String,
    ): Outcome<Unit> = groupWrite("transferGroupOwnership failed", chatId) { handle ->
        core.native.transferGroupOwnership(handle, chatId.value, userId.value, password)
    }

    override suspend fun setForumEnabled(
        chatId: PeerId,
        enabled: Boolean,
        tabs: Boolean,
    ): Outcome<Unit> = groupWrite("setForumEnabled failed", chatId) { handle ->
        core.native.setForumEnabled(handle, chatId.value, enabled, tabs)
    }

    private suspend fun <T> groupWrite(
        fallback: String,
        chatId: PeerId? = null,
        block: (Long) -> T,
    ): Outcome<T> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite(fallback) { handle ->
            val result = block(handle)
            if (chatId != null) {
                synchronized(cacheLock) { cache.remove(chatId.value) }
                core.invalidateProfile(chatId.value)
            }
            result
        }
    }

    private suspend fun editSelfProfile(
        fallback: String,
        block: (Long) -> Unit,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite(fallback) { handle ->
            block(handle)
            synchronized(cacheLock) { cache.entries.removeAll { it.value.profile.isSelf } }
            core.invalidateProfile(0L)
            core.invalidateProfiles()
        }
    }

    override fun invalidateProfile(peerId: PeerId) {
        val removed = synchronized(cacheLock) { cache.remove(peerId.value) }
        core.invalidateProfile(peerId.value)
        val resolvedId = removed?.profile?.id?.value
        if (resolvedId != null && resolvedId != peerId.value) {
            core.invalidateProfile(resolvedId)
        }
    }

    private suspend fun loadProfile(
        peerId: PeerId,
        background: Boolean,
    ): Outcome<Profile> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        cachedProfileIfFresh(peerId.value)?.let { return Outcome.Ok(it) }
        val version = core.profileVersion(peerId.value)
        val selfPeerVersion = core.peerProfileGeneration(0L)
        val aliasGeneration = if (peerId.value == 0L) core.profileInvalidationGeneration.get() else 0L
        return core.coalesce("getProfile:${peerId.value}:${version.global}:${version.peer}:$selfPeerVersion:$aliasGeneration", background = background) {
            cachedProfileIfFresh(peerId.value)?.let { return@coalesce Outcome.Ok(it) }
            val dispatchClass = if (background) DispatchClass.BACKGROUND_READ else DispatchClass.INTERACTIVE_READ
            core.rpc("getProfile failed", dispatchClass, degradeHome = true) { handle ->
                core.native.getProfile(handle, peerId.value).toModel().also { profile ->
                    storeCachedProfile(peerId.value, handle, version, selfPeerVersion, aliasGeneration, profile)
                }
            }
        }
    }

    private fun cachedProfileIfFresh(peerId: Long): Profile? {
        val handle = core.activeHandleOrZero()
        if (handle == 0L) return null
        val version = core.profileVersion(peerId)
        val now = core.clock.elapsedMs()
        return synchronized(cacheLock) {
            val entry = cache[peerId] ?: return@synchronized null
            val valid =
                entry.handle == handle &&
                    entry.version == version &&
                    core.peerProfileGeneration(entry.profile.id.value) == entry.resolvedPeerVersion &&
                    (!entry.profile.isSelf || core.peerProfileGeneration(0L) == entry.selfPeerVersion) &&
                    now < entry.expiresAtMs
            if (valid) {
                entry.profile
            } else {
                cache.remove(peerId)
                null
            }
        }
    }

    private fun storeCachedProfile(
        peerId: Long,
        handle: Long,
        version: SessionCore.ProfileVersion,
        selfPeerVersion: Long,
        aliasGeneration: Long,
        profile: Profile,
    ) {
        if (!core.isCurrentHandle(handle) || core.profileVersion(peerId) != version) return
        if (profile.isSelf && core.peerProfileGeneration(0L) != selfPeerVersion) return
        val resolvedPeerVersion = core.peerProfileGeneration(profile.id.value)
        if (peerId == 0L && core.profileInvalidationGeneration.get() != aliasGeneration) return
        val entry =
            CachedProfile(
                handle = handle,
                version = version,
                resolvedPeerVersion = resolvedPeerVersion,
                selfPeerVersion = selfPeerVersion,
                expiresAtMs = core.clock.elapsedMs() + PROFILE_CACHE_TTL_MS,
                profile = profile,
            )
        synchronized(cacheLock) {
            cache[peerId] = entry
        }
    }

    companion object {
        internal const val PROFILE_CACHE_TTL_MS = 30_000L
        private const val MAX_CACHED_PROFILES = 256
    }

    override suspend fun animatedEmojiMax(): Outcome<Int> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("animatedEmojiMax failed") { activeHandle ->
            core.native.animatedEmojiMax(
                activeHandle,
            )
        }
    }

    override suspend fun customEmojiIsFree(documentId: Long): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("customEmojiIsFree failed") { activeHandle ->
            core.native.customEmojiIsFree(activeHandle, documentId)
        }
    }

    override suspend fun getProfileTabCounts(
        peerId: PeerId,
        tabs: List<ProfileTab>,
    ): Outcome<ProfileTabCounts> {
        if (tabs.isEmpty()) return Outcome.Ok(ProfileTabCounts())
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getProfileTabCounts failed") { activeHandle ->
            val raw =
                core.native.getSearchCounters(activeHandle, peerId.value, tabs.map { it.wire })
            val json = org.json.JSONObject(raw)
            val counts = LinkedHashMap<ProfileTab, Int>()
            val inexact = LinkedHashSet<ProfileTab>()
            json.keys().forEach { key ->
                val tab = ProfileTab.fromWire(key) ?: return@forEach
                val entry = json.optJSONObject(key) ?: return@forEach
                counts[tab] = entry.optInt("count", 0)
                if (entry.optBoolean("inexact", false)) inexact += tab
            }
            AppLog.api("getProfileTabCounts", "ok filters=${counts.size} bytes=${raw.length}")
            ProfileTabCounts(counts = counts, inexact = inexact)
        }
    }

    override suspend fun getProfileMembers(
        peerId: PeerId,
        filter: String,
        query: String,
        offset: Int,
        limit: Int,
    ): Outcome<ProfileMemberPage> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getProfileMembers failed") { activeHandle ->
            val raw =
                core.native.getParticipants(
                    activeHandle,
                    peerId.value,
                    filter,
                    query,
                    offset,
                    limit,
                )
            parseProfileMembers(raw).also { page ->
                AppLog.api("getProfileMembers", "ok count=${page.members.size} total=${page.count}")
            }
        }
    }

    override suspend fun getCommonChats(
        userId: PeerId,
        maxId: Long,
        limit: Int,
    ): Outcome<List<Chat>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getCommonChats failed") { activeHandle ->
            val raw = core.native.getCommonChats(activeHandle, userId.value, maxId, limit)
            parseCommonChats(raw).also { chats ->
                AppLog.api("getCommonChats", "ok count=${chats.size} bytes=${raw.length}")
            }
        }
    }

    override suspend fun getStickerPack(documentId: Long): Outcome<StickerPack> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getStickerPack failed") { activeHandle ->
            core.native.getStickerPack(activeHandle, documentId).toModel()
        }
    }

    override suspend fun getStickerSet(
        setId: Long,
        accessHash: Long,
    ): Outcome<StickerPack> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getStickerSet failed") { activeHandle ->
            core.native.getStickerSet(activeHandle, setId, accessHash).toModel()
        }
    }

    override suspend fun getAllStickers(hash: Long): Outcome<StickerCatalog> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getAllStickers failed") { activeHandle ->
            core.native.getAllStickers(activeHandle, hash).toModel()
        }
    }

    override suspend fun getEmojiStickers(hash: Long): Outcome<StickerCatalog> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getEmojiStickers failed") { activeHandle ->
            core.native.getEmojiStickers(activeHandle, hash).toModel()
        }
    }

    override suspend fun getStickers(
        emoticon: String,
        hash: Long,
    ): Outcome<StickerList> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getStickers failed") { activeHandle ->
            core.native.getStickers(activeHandle, emoticon, hash).toModel()
        }
    }

    override suspend fun resolveUsername(username: String): Outcome<ResolvedPeer> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("resolveUsername failed") { activeHandle ->
            core.native.resolveUsername(activeHandle, username).toModel()
        }
    }

    override suspend fun getInlineBotResults(
        chatId: PeerId,
        botId: PeerId,
        query: String,
        offset: String,
    ): Outcome<InlineBotResults> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getInlineBotResults failed") { activeHandle ->
            core.native
                .getInlineBotResults(
                    activeHandle,
                    chatId.value,
                    botId.value,
                    query,
                    offset,
                ).toModel()
        }
    }

    override suspend fun sendInlineBotResult(
        chatId: PeerId,
        queryId: Long,
        resultId: String,
        replyToMsgId: Int,
        topMsgId: Int,
    ): Outcome<Message> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("sendInlineBotResult failed") { activeHandle ->
            core.native
                .sendInlineBotResult(
                    activeHandle,
                    chatId.value,
                    queryId,
                    resultId,
                    replyToMsgId,
                    topMsgId,
                ).toMessageModel()
        }
    }

    override suspend fun getBotCallbackAnswer(
        chatId: PeerId,
        messageId: Int,
        dataHex: String,
    ): Outcome<BotCallbackAnswer> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getBotCallbackAnswer failed") { activeHandle ->
            core.native
                .getBotCallbackAnswer(activeHandle, chatId.value, messageId, dataHex)
                .toModel()
        }
    }

    override suspend fun getBlockedPeers(offset: Int): Outcome<BlockedPeersPage> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getBlockedPeers failed") { activeHandle ->
            val page = core.native.getBlockedPeers(activeHandle, offset)
            BlockedPeersPage(
                peers = page.peers.map { peer ->
                    BlockedPeer(
                        id = PeerId(peer.id),
                        title = peer.title,
                        username = peer.username,
                        canUnblock = peer.canUnblock,
                    )
                },
                nextOffset = page.nextOffset,
            )
        }
    }

    override suspend fun getPrivacySettings(key: PrivacyKey): Outcome<PrivacySettingsValue> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getPrivacySettings failed") { activeHandle ->
            core.native.getPrivacySettings(activeHandle, key.toDto()).toModel()
        }
    }

    override suspend fun setPrivacySettings(
        value: PrivacySettingsValue,
    ): Outcome<PrivacySettingsValue> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("setPrivacySettings failed") { activeHandle ->
            core.native.setPrivacySettings(activeHandle, value.toDto()).toModel()
        }
    }

    override suspend fun addContact(
        peerId: PeerId,
        firstName: String,
        lastName: String,
    ): Outcome<Unit> {
        if (firstName.isBlank()) return Outcome.Err("contact first name required")
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("addContact failed") { activeHandle ->
            core.native.addContact(activeHandle, peerId.value, firstName.trim(), lastName.trim())
        }
    }

    override suspend fun searchGlobalFiltered(
        query: String,
        filter: String,
        offsetRate: Int,
        offsetPeerId: PeerId,
        offsetId: Int,
        limit: Int,
        folderId: Int,
    ): Outcome<GlobalMessageSearch> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("searchGlobalFiltered failed") { activeHandle ->
            core.native
                .searchGlobalFiltered(
                    activeHandle,
                    query,
                    filter,
                    offsetRate,
                    offsetPeerId.value,
                    offsetId,
                    limit,
                    folderId,
                ).toModel()
        }
    }

    override suspend fun getDefaultReaction(): Outcome<ReactionChoice?> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getDefaultReaction failed") { activeHandle ->
            core.native.getDefaultReaction(activeHandle)?.let { choice ->
                ReactionChoice(emoticon = choice.emoticon, documentId = choice.documentId)
            }
        }
    }

    override suspend fun getStandardReactions(): Outcome<List<String>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getStandardReactions failed") { activeHandle ->
            core.native.getStandardReactions(activeHandle)
        }
    }

    override suspend fun setDefaultEmojiReaction(emoticon: String): Outcome<Boolean> {
        if (emoticon.isBlank()) return Outcome.Err("default reaction emoticon required")
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("setDefaultEmojiReaction failed") { activeHandle ->
            core.native.setDefaultEmojiReaction(activeHandle, emoticon)
        }
    }

    override suspend fun getGifCandidates(): Outcome<List<SavedGif>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getGifCandidates failed") { handle ->
            core.native.getGifCandidates(handle).map { it.toSavedGifModel() }
        }
    }

    override suspend fun setSavedGif(documentId: Long, unsave: Boolean): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("setSavedGif failed") { handle ->
            core.native.setSavedGif(handle, documentId, unsave)
        }
    }

    override suspend fun installStickerSet(
        setId: Long,
        accessHash: Long,
        archived: Boolean,
    ): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("installStickerSet failed") { handle ->
            core.native.installStickerSet(handle, setId, accessHash, archived)
        }
    }

    override suspend fun uninstallStickerSet(
        setId: Long,
        accessHash: Long,
    ): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("uninstallStickerSet failed") { handle ->
            core.native.uninstallStickerSet(handle, setId, accessHash)
        }
    }

    override suspend fun setStickerSetArchived(
        setId: Long,
        accessHash: Long,
        archived: Boolean,
    ): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("setStickerSetArchived failed") { handle ->
            core.native.setStickerSetArchived(handle, setId, accessHash, archived)
        }
    }

    override suspend fun getTrendingStickerSets(): Outcome<List<ManagedStickerPack>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getTrendingStickerSets failed") { handle ->
            core.native.getTrendingStickerSets(handle).map { it.toModel() }
        }
    }

    override suspend fun getArchivedStickerSets(): Outcome<List<ManagedStickerPack>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getArchivedStickerSets failed") { handle ->
            core.native.getArchivedStickerSets(handle).map { it.toModel() }
        }
    }

    override suspend fun getFavoriteStickers(): Outcome<List<FavoriteSticker>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getFavoriteStickers failed") { handle ->
            core.native.getFavoriteStickers(handle).map { it.toModel() }
        }
    }

    override suspend fun getStickerCandidates(): Outcome<List<FavoriteSticker>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getStickerCandidates failed") { handle ->
            core.native.getStickerCandidates(handle).map { it.toModel() }
        }
    }

    override suspend fun setFavoriteSticker(
        documentId: Long,
        unfave: Boolean,
    ): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("setFavoriteSticker failed") { handle ->
            core.native.setFavoriteSticker(handle, documentId, unfave)
        }
    }

    override suspend fun getEmojiStatusOptions(): Outcome<List<EmojiStatusOption>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getEmojiStatusOptions failed") { handle ->
            core.native.getEmojiStatusOptions(handle).map { it.toModel() }
        }
    }

    override suspend fun setEmojiStatus(
        documentId: Long,
        collectibleId: Long?,
        until: Int?,
    ): Outcome<Boolean> = editSelfProfileResult("setEmojiStatus failed") { handle ->
        core.native.setEmojiStatus(handle, documentId, collectibleId, until)
    }

    override suspend fun getDefaultBackgroundEmojis(): Outcome<List<Long>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getDefaultBackgroundEmojis failed") { handle ->
            core.native.getDefaultBackgroundEmojis(handle)
        }
    }

    override suspend fun getSelfProfileExtras(): Outcome<SelfProfileExtras> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getSelfProfileExtras failed") { handle ->
            core.native.getSelfProfileExtras(handle).toModel()
        }
    }

    override suspend fun setBirthday(day: Int, month: Int, year: Int?): Outcome<Boolean> =
        editSelfProfileResult("setBirthday failed") { handle ->
            core.native.setBirthday(handle, day, month, year)
        }

    override suspend fun setPersonalChannel(channelId: Long): Outcome<Boolean> =
        editSelfProfileResult("setPersonalChannel failed") { handle ->
            core.native.setPersonalChannel(handle, channelId)
        }

    override suspend fun getMusicCandidates(): Outcome<List<ProfileMusicTrack>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getMusicCandidates failed") { handle ->
            core.native.getMusicCandidates(handle).map { it.toModel() }
        }
    }

    override suspend fun setProfileMusic(
        documentId: Long,
        unsave: Boolean,
    ): Outcome<Boolean> = editSelfProfileResult("setProfileMusic failed") { handle ->
        core.native.setProfileMusic(handle, documentId, unsave)
    }

    override suspend fun getPeerProfileMusic(
        peerId: PeerId,
        offset: Int,
        limit: Int,
    ): Outcome<List<ProfileMusicTrack>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("users.getSavedMusic failed") { handle ->
            core.native.getPeerProfileMusic(handle, peerId.value, offset, limit)
                .map { it.toModel() }
        }
    }

    override suspend fun setProfileColor(
        forProfile: Boolean,
        color: Int?,
        backgroundEmojiId: Long?,
    ): Outcome<Boolean> = editSelfProfileResult("setProfileColor failed") { handle ->
        core.native.setProfileColor(handle, forProfile, color, backgroundEmojiId)
    }

    override suspend fun setUsernameActive(
        username: String,
        active: Boolean,
    ): Outcome<Boolean> = editSelfProfileResult("setUsernameActive failed") { handle ->
        core.native.setUsernameActive(handle, username, active)
    }

    override suspend fun reorderUsernames(order: List<String>): Outcome<Boolean> =
        editSelfProfileResult("reorderUsernames failed") { handle ->
            core.native.reorderUsernames(handle, order)
        }

    override suspend fun uploadSelfProfileVideo(item: UploadItem): Outcome<Unit> =
        editSelfProfile("uploadSelfProfileVideo failed") { handle ->
            core.native.uploadSelfProfileVideo(handle, item.toDto())
        }

    private suspend fun editSelfProfileResult(
        fallback: String,
        block: (Long) -> Boolean,
    ): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite(fallback) { handle ->
            val result = block(handle)
            synchronized(cacheLock) { cache.entries.removeAll { it.value.profile.isSelf } }
            core.invalidateProfile(0L)
            core.invalidateProfiles()
            result
        }
    }
}
