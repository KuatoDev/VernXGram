package id.vern.zetagram.network.bridge.groupmanage

import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.AdminLogEvent
import id.vern.zetagram.core.models.AdminLogPage
import id.vern.zetagram.core.models.BannedParticipant
import id.vern.zetagram.core.models.BannedParticipantsPage
import id.vern.zetagram.core.models.BoostEntry
import id.vern.zetagram.core.models.BoostList
import id.vern.zetagram.core.models.BoostStatus
import id.vern.zetagram.core.models.ChatStatistics
import id.vern.zetagram.core.models.GiveawayOption
import id.vern.zetagram.core.models.GroupCallParticipant
import id.vern.zetagram.core.models.GroupCallParticipantsPage
import id.vern.zetagram.core.models.ConferenceCallRef
import id.vern.zetagram.core.models.GroupCallConnection
import id.vern.zetagram.core.models.GroupCallState
import id.vern.zetagram.core.models.GroupManageSettings
import id.vern.zetagram.core.models.MyBoost
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.PeerRef
import id.vern.zetagram.core.models.PrepaidGiveaway
import id.vern.zetagram.core.models.RtmpStreamUrl
import id.vern.zetagram.core.models.StarRefBot
import id.vern.zetagram.core.models.StatGraph
import id.vern.zetagram.core.models.SuggestedPostItem
import id.vern.zetagram.core.models.StatMetric
import id.vern.zetagram.core.models.StatTop
import id.vern.zetagram.core.models.StarsRevenue
import id.vern.zetagram.core.models.GroupStarsStatus
import id.vern.zetagram.core.models.StarsTransaction
import id.vern.zetagram.core.models.SuggestedStarRefBot
import id.vern.zetagram.core.models.WelcomeMessage
import id.vern.zetagram.network.bridge.session.SessionCore
import uniffi.monogram_mtproto.AdminLogPageDto
import uniffi.monogram_mtproto.BannedParticipantsDto
import uniffi.monogram_mtproto.BoostListDto
import uniffi.monogram_mtproto.BoostStatusDto
import uniffi.monogram_mtproto.ChatStatsDto
import uniffi.monogram_mtproto.GiveawayOptionDto
import uniffi.monogram_mtproto.GroupCallDto
import uniffi.monogram_mtproto.GroupCallParticipantDto
import uniffi.monogram_mtproto.GroupCallParticipantsDto
import uniffi.monogram_mtproto.GroupManageSettingsDto
import uniffi.monogram_mtproto.MyBoostDto
import uniffi.monogram_mtproto.PeerRefDto
import uniffi.monogram_mtproto.RtmpUrlDto
import uniffi.monogram_mtproto.StarRefBotDto
import uniffi.monogram_mtproto.SuggestedPostDto
import uniffi.monogram_mtproto.StarsRevenueDto
import uniffi.monogram_mtproto.GroupStarsStatusDto
import uniffi.monogram_mtproto.SuggestedStarRefDto
import uniffi.monogram_mtproto.WelcomeMessageDto

internal class GroupManageApi(
    private val core: SessionCore,
) : GroupManageOps {

    private suspend fun <T> read(fallback: String, block: (Long) -> T): Outcome<T> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc(fallback) { handle -> block(handle) }
    }

    private suspend fun <T> write(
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
            if (chatId != null) core.invalidateProfile(chatId.value)
            result
        }
    }

    override suspend fun getGroupManageSettings(
        chatId: PeerId,
    ): Outcome<GroupManageSettings> = read("getGroupManageSettings failed") { handle ->
        core.native.getGroupManageSettings(handle, chatId.value).toModel()
    }

    override suspend fun setSlowMode(chatId: PeerId, seconds: Int): Outcome<Unit> =
        write("setSlowMode failed", chatId) { handle ->
            core.native.setSlowMode(handle, chatId.value, seconds)
        }

    override suspend fun setSignatures(
        chatId: PeerId,
        enabled: Boolean,
        profiles: Boolean,
    ): Outcome<Unit> = write("setSignatures failed", chatId) { handle ->
        core.native.setSignatures(handle, chatId.value, enabled, profiles)
    }

    override suspend fun getDiscussionGroups(chatId: PeerId): Outcome<List<PeerRef>> =
        read("getDiscussionGroups failed") { handle ->
            core.native.getDiscussionGroups(handle, chatId.value).map { it.toModel() }
        }

    override suspend fun setDiscussionGroup(
        chatId: PeerId,
        groupId: PeerId?,
    ): Outcome<Unit> = write("setDiscussionGroup failed", chatId) { handle ->
        core.native.setDiscussionGroup(handle, chatId.value, groupId?.value ?: 0L)
    }

    override suspend fun setDirectMessagesPrice(
        chatId: PeerId,
        stars: Long,
        broadcastAllowed: Boolean,
    ): Outcome<Unit> = write("setDirectMessagesPrice failed", chatId) { handle ->
        core.native.setDirectMessagesPrice(handle, chatId.value, stars, broadcastAllowed)
    }

    override suspend fun setNoForwards(chatId: PeerId, enabled: Boolean): Outcome<Unit> =
        write("setNoForwards failed", chatId) { handle ->
            core.native.setNoForwards(handle, chatId.value, enabled)
        }

    override suspend fun setPreHistoryHidden(
        chatId: PeerId,
        enabled: Boolean,
    ): Outcome<Unit> = write("setPreHistoryHidden failed", chatId) { handle ->
        core.native.setPreHistoryHidden(handle, chatId.value, enabled)
    }

    override suspend fun setGroupHistoryTtl(chatId: PeerId, period: Int): Outcome<Unit> =
        write("setGroupHistoryTtl failed", chatId) { handle ->
            core.native.setGroupHistoryTtl(handle, chatId.value, period)
        }

    override suspend fun setJoinRequest(
        chatId: PeerId,
        enabled: Boolean,
        applyToInvites: Boolean,
    ): Outcome<Unit> = write("setJoinRequest failed", chatId) { handle ->
        core.native.setJoinRequest(handle, chatId.value, enabled, applyToInvites)
    }

    override suspend fun setAntiSpam(chatId: PeerId, enabled: Boolean): Outcome<Unit> =
        write("setAntiSpam failed", chatId) { handle ->
            core.native.setAntiSpam(handle, chatId.value, enabled)
        }

    override suspend fun setAvailableReactions(
        chatId: PeerId,
        mode: String,
        reactions: List<String>,
        limit: Int,
        allowCustom: Boolean,
        paidEnabled: Boolean?,
    ): Outcome<Unit> = write("setAvailableReactions failed", chatId) { handle ->
        core.native.setAvailableReactions(
            handle,
            chatId.value,
            mode,
            reactions,
            limit,
            allowCustom,
            paidEnabled,
        )
    }

    override suspend fun setChannelEmojiStatus(
        chatId: PeerId,
        documentId: Long,
    ): Outcome<Unit> = write("setChannelEmojiStatus failed", chatId) { handle ->
        core.native.setChannelEmojiStatus(handle, chatId.value, documentId)
    }

    override suspend fun setChannelColor(
        chatId: PeerId,
        forProfile: Boolean,
        color: Int,
        backgroundEmojiId: Long,
    ): Outcome<Unit> = write("setChannelColor failed", chatId) { handle ->
        core.native.setChannelColor(
            handle,
            chatId.value,
            forProfile,
            color,
            backgroundEmojiId,
        )
    }

    override suspend fun getBannedParticipants(
        chatId: PeerId,
        kicked: Boolean,
        offset: Int,
        limit: Int,
    ): Outcome<BannedParticipantsPage> = read("getBannedParticipants failed") { handle ->
        core.native.getBannedParticipants(handle, chatId.value, kicked, offset, limit)
            .toModel()
    }

    override suspend fun deleteGroupOrChannel(chatId: PeerId): Outcome<Unit> =
        write("deleteGroupOrChannel failed", chatId) { handle ->
            core.native.deleteGroupOrChannel(handle, chatId.value)
        }

    override suspend fun getWelcomeMessages(
        chatId: PeerId,
    ): Outcome<List<WelcomeMessage>> = read("getWelcomeMessages failed") { handle ->
        core.native.getWelcomeMessages(handle, chatId.value).map { it.toModel() }
    }

    override suspend fun sendWelcomeMessage(
        chatId: PeerId,
        message: String,
    ): Outcome<Unit> = write("sendWelcomeMessage failed", chatId) { handle ->
        core.native.sendWelcomeMessage(handle, chatId.value, message)
    }

    override suspend fun deleteWelcomeMessage(
        chatId: PeerId,
        messageId: Int,
    ): Outcome<Unit> = write("deleteWelcomeMessage failed", chatId) { handle ->
        core.native.deleteWelcomeMessage(handle, chatId.value, messageId)
    }

    override suspend fun deleteAllWelcomeMessages(chatId: PeerId): Outcome<Unit> =
        write("deleteAllWelcomeMessages failed", chatId) { handle ->
            core.native.deleteAllWelcomeMessages(handle, chatId.value)
        }

    override suspend fun createGroupCall(
        chatId: PeerId,
        title: String?,
        scheduleDate: Int,
        rtmp: Boolean,
    ): Outcome<GroupCallState> = write("createGroupCall failed", chatId) { handle ->
        core.native.createGroupCall(handle, chatId.value, title, scheduleDate, rtmp)
            .toModel()
    }

    override suspend fun getGroupCall(
        callId: Long,
        callAccessHash: Long,
        limit: Int,
    ): Outcome<GroupCallState> = read("getGroupCall failed") { handle ->
        core.native.getGroupCall(handle, callId, callAccessHash, limit).toModel()
    }

    override suspend fun getGroupCallParticipants(
        callId: Long,
        callAccessHash: Long,
        offset: String,
        limit: Int,
    ): Outcome<GroupCallParticipantsPage> =
        read("getGroupCallParticipants failed") { handle ->
            core.native.getGroupCallParticipants(handle, callId, callAccessHash, offset, limit)
                .toModel()
        }

    override suspend fun startScheduledGroupCall(
        callId: Long,
        callAccessHash: Long,
    ): Outcome<Unit> = write("startScheduledGroupCall failed") { handle ->
        core.native.startScheduledGroupCall(handle, callId, callAccessHash)
    }

    override suspend fun discardGroupCall(
        callId: Long,
        callAccessHash: Long,
    ): Outcome<Unit> = write("discardGroupCall failed") { handle ->
        core.native.discardGroupCall(handle, callId, callAccessHash)
    }

    override suspend fun editGroupCallTitle(
        callId: Long,
        callAccessHash: Long,
        title: String,
    ): Outcome<Unit> = write("editGroupCallTitle failed") { handle ->
        core.native.editGroupCallTitle(handle, callId, callAccessHash, title)
    }

    override suspend fun setGroupCallSettings(
        callId: Long,
        callAccessHash: Long,
        joinMuted: Boolean?,
        messagesEnabled: Boolean?,
        resetInviteHash: Boolean,
    ): Outcome<Unit> = write("setGroupCallSettings failed") { handle ->
        core.native.setGroupCallSettings(
            handle,
            callId,
            callAccessHash,
            joinMuted,
            messagesEnabled,
            resetInviteHash,
        )
    }

    override suspend fun setGroupCallRecord(
        callId: Long,
        callAccessHash: Long,
        start: Boolean,
        video: Boolean,
        title: String?,
    ): Outcome<Unit> = write("setGroupCallRecord failed") { handle ->
        core.native.setGroupCallRecord(handle, callId, callAccessHash, start, video, title)
    }

    override suspend fun editGroupCallParticipant(
        callId: Long,
        callAccessHash: Long,
        peerId: PeerId,
        muted: Boolean?,
        raiseHand: Boolean?,
        volume: Int?,
        videoStopped: Boolean?,
    ): Outcome<Unit> = write("editGroupCallParticipant failed") { handle ->
        core.native.editGroupCallParticipant(
            handle,
            callId,
            callAccessHash,
            peerId.value,
            muted,
            raiseHand,
            volume,
            videoStopped,
        )
    }

    override suspend fun inviteToGroupCall(
        callId: Long,
        callAccessHash: Long,
        userIds: List<PeerId>,
    ): Outcome<Unit> = write("inviteToGroupCall failed") { handle ->
        core.native.inviteToGroupCall(
            handle,
            callId,
            callAccessHash,
            userIds.map { it.value },
        )
    }

    override suspend fun joinGroupCall(
        callId: Long,
        callAccessHash: Long,
        joinAsId: PeerId,
        muted: Boolean,
        videoStopped: Boolean,
        paramsJson: String,
    ): Outcome<GroupCallConnection> = write("joinGroupCall failed") { handle ->
        val dto = core.native.joinGroupCall(
            handle,
            callId,
            callAccessHash,
            joinAsId.value,
            muted,
            videoStopped,
            paramsJson,
        )
        GroupCallConnection(paramsJson = dto.paramsJson)
    }

    override suspend fun leaveGroupCall(
        callId: Long,
        callAccessHash: Long,
        source: Int,
    ): Outcome<Unit> = write("leaveGroupCall failed") { handle ->
        core.native.leaveGroupCall(handle, callId, callAccessHash, source)
    }

    override suspend fun createConferenceCall(
        muted: Boolean,
        videoStopped: Boolean,
        paramsJson: String,
    ): Outcome<ConferenceCallRef> = write("createConferenceCall failed") { handle ->
        val dto = core.native.createConferenceCall(handle, muted, videoStopped, paramsJson)
        ConferenceCallRef(
            callId = dto.callId,
            accessHash = dto.callAccessHash,
            paramsJson = dto.paramsJson,
            slug = dto.slug,
        )
    }

    override suspend fun inviteConferenceCallParticipant(
        callId: Long,
        callAccessHash: Long,
        userId: PeerId,
        video: Boolean,
    ): Outcome<Unit> = write("inviteConferenceCallParticipant failed") { handle ->
        core.native.inviteConferenceCallParticipant(
            handle,
            callId,
            callAccessHash,
            userId.value,
            video,
        )
    }

    override suspend fun getRtmpUrl(
        chatId: PeerId,
        revoke: Boolean,
    ): Outcome<RtmpStreamUrl> = read("getRtmpUrl failed") { handle ->
        core.native.getRtmpUrl(handle, chatId.value, revoke).toModel()
    }

    override suspend fun getGroupCallJoinAs(chatId: PeerId): Outcome<List<PeerRef>> =
        read("getGroupCallJoinAs failed") { handle ->
            core.native.getGroupCallJoinAs(handle, chatId.value).map { it.toModel() }
        }

    override suspend fun saveGroupCallJoinAs(
        chatId: PeerId,
        joinAsId: PeerId,
    ): Outcome<Unit> = write("saveGroupCallJoinAs failed", chatId) { handle ->
        core.native.saveGroupCallJoinAs(handle, chatId.value, joinAsId.value)
    }

    override suspend fun setGroupCallStartSubscription(
        callId: Long,
        callAccessHash: Long,
        subscribed: Boolean,
    ): Outcome<Unit> = write("setGroupCallStartSubscription failed") { handle ->
        core.native.setGroupCallStartSubscription(handle, callId, callAccessHash, subscribed)
    }

    override suspend fun getChatStats(
        chatId: PeerId,
        broadcast: Boolean,
    ): Outcome<ChatStatistics> = read("getChatStats failed") { handle ->
        core.native.getChatStats(handle, chatId.value, broadcast).toModel()
    }

    override suspend fun getAdminLog(
        chatId: PeerId,
        query: String,
        filter: String,
        maxId: Long,
        limit: Int,
    ): Outcome<AdminLogPage> = read("getAdminLog failed") { handle ->
        core.native.getAdminLog(handle, chatId.value, query, filter, maxId, limit).toModel()
    }

    override suspend fun getSendAsPeers(chatId: PeerId): Outcome<List<PeerRef>> =
        read("getSendAsPeers failed") { handle ->
            core.native.getSendAsPeers(handle, chatId.value).map { it.toModel() }
        }

    override suspend fun saveDefaultSendAs(
        chatId: PeerId,
        sendAsId: PeerId,
    ): Outcome<Unit> = write("saveDefaultSendAs failed", chatId) { handle ->
        core.native.saveDefaultSendAs(handle, chatId.value, sendAsId.value)
    }

    override suspend fun getSimilarChannels(chatId: PeerId): Outcome<List<PeerRef>> =
        read("getSimilarChannels failed") { handle ->
            core.native.getSimilarChannels(handle, chatId.value).map { it.toModel() }
        }

    override suspend fun getBoostStatus(chatId: PeerId): Outcome<BoostStatus> =
        read("getBoostStatus failed") { handle ->
            core.native.getBoostStatus(handle, chatId.value).toModel()
        }

    override suspend fun getBoostsList(
        chatId: PeerId,
        offset: String,
        limit: Int,
    ): Outcome<BoostList> = read("getBoostsList failed") { handle ->
        core.native.getBoostsList(handle, chatId.value, offset, limit).toModel()
    }

    override suspend fun applyBoost(
        chatId: PeerId,
        slots: List<Int>,
    ): Outcome<List<MyBoost>> = write("applyBoost failed", chatId) { handle ->
        core.native.applyBoost(handle, chatId.value, slots).map { it.toModel() }
    }

    override suspend fun getMyBoosts(): Outcome<List<MyBoost>> =
        read("getMyBoosts failed") { handle ->
            core.native.getMyBoosts(handle).map { it.toModel() }
        }

    override suspend fun launchPrepaidGiveaway(
        chatId: PeerId,
        giveawayId: Long,
        stars: Long,
        quantity: Int,
        months: Int,
        untilDate: Int,
        onlyNewSubscribers: Boolean,
        winnersAreVisible: Boolean,
        prizeDescription: String?,
    ): Outcome<Unit> = write("launchPrepaidGiveaway failed", chatId) { handle ->
        core.native.launchPrepaidGiveaway(
            handle,
            chatId.value,
            giveawayId,
            stars,
            quantity,
            months,
            untilDate,
            onlyNewSubscribers,
            winnersAreVisible,
            prizeDescription,
        )
    }

    override suspend fun getStarsGiveawayOptions(): Outcome<List<GiveawayOption>> =
        read("getStarsGiveawayOptions failed") { handle ->
            core.native.getStarsGiveawayOptions(handle).map { it.toModel() }
        }

    override suspend fun getStarsStatus(chatId: PeerId): Outcome<GroupStarsStatus> =
        read("getStarsStatus failed") { handle ->
            core.native.getStarsStatus(handle, chatId.value).toModel()
        }

    override suspend fun getStarsTransactions(
        chatId: PeerId,
        offset: String,
        limit: Int,
        inbound: Boolean,
    ): Outcome<GroupStarsStatus> = read("getStarsTransactions failed") { handle ->
        core.native.getStarsTransactions(handle, chatId.value, offset, limit, inbound)
            .toModel()
    }

    override suspend fun getStarsRevenue(chatId: PeerId): Outcome<StarsRevenue> =
        read("getStarsRevenue failed") { handle ->
            core.native.getStarsRevenue(handle, chatId.value).toModel()
        }

    override suspend fun getStarsWithdrawalUrl(
        chatId: PeerId,
        password: String,
    ): Outcome<String> = write("getStarsWithdrawalUrl failed") { handle ->
        core.native.getStarsWithdrawalUrl(handle, chatId.value, password)
    }

    override suspend fun getConnectedStarRefBots(
        chatId: PeerId,
    ): Outcome<List<StarRefBot>> = read("getConnectedStarRefBots failed") { handle ->
        core.native.getConnectedStarRefBots(handle, chatId.value).map { it.toModel() }
    }

    override suspend fun getSuggestedStarRefBots(
        chatId: PeerId,
    ): Outcome<List<SuggestedStarRefBot>> =
        read("getSuggestedStarRefBots failed") { handle ->
            core.native.getSuggestedStarRefBots(handle, chatId.value).map { it.toModel() }
        }

    override suspend fun connectStarRefBot(
        chatId: PeerId,
        botId: PeerId,
    ): Outcome<List<StarRefBot>> = write("connectStarRefBot failed", chatId) { handle ->
        core.native.connectStarRefBot(handle, chatId.value, botId.value)
            .map { it.toModel() }
    }

    override suspend fun editConnectedStarRefBot(
        chatId: PeerId,
        link: String,
        revoked: Boolean,
    ): Outcome<List<StarRefBot>> =
        write("editConnectedStarRefBot failed", chatId) { handle ->
            core.native.editConnectedStarRefBot(handle, chatId.value, link, revoked)
                .map { it.toModel() }
        }

    override suspend fun sendSuggestedPost(
        monoforumChatId: PeerId,
        message: String,
        priceStars: Long,
        scheduleDate: Int,
    ): Outcome<Unit> = write("sendSuggestedPost failed", monoforumChatId) { handle ->
        core.native.sendSuggestedPost(
            handle,
            monoforumChatId.value,
            message,
            priceStars,
            scheduleDate,
        )
    }

    override suspend fun getSuggestedPosts(
        monoforumChatId: PeerId,
        limit: Int,
    ): Outcome<List<SuggestedPostItem>> = read("getSuggestedPosts failed") { handle ->
        core.native.getSuggestedPosts(handle, monoforumChatId.value, limit)
            .map { it.toModel() }
    }

    override suspend fun setSuggestedPostApproval(
        monoforumChatId: PeerId,
        messageId: Int,
        approved: Boolean,
        scheduleDate: Int,
        rejectComment: String?,
    ): Outcome<Unit> =
        write("setSuggestedPostApproval failed", monoforumChatId) { handle ->
            core.native.setSuggestedPostApproval(
                handle,
                monoforumChatId.value,
                messageId,
                approved,
                scheduleDate,
                rejectComment,
            )
        }
}

private fun Long.peerOrNull(): PeerId? = takeIf { it != 0L }?.let(::PeerId)

private fun GroupManageSettingsDto.toModel() = GroupManageSettings(
    kind = kind,
    slowmodeSeconds = slowmodeSeconds,
    signatures = signatures,
    signatureProfiles = signatureProfiles,
    noforwards = noforwards,
    joinRequest = joinRequest,
    hiddenPrehistory = hiddenPrehistory,
    antispam = antispam,
    canViewStats = canViewStats,
    canViewRevenue = canViewRevenue,
    canViewStarsRevenue = canViewStarsRevenue,
    canDelete = canDelete,
    linkedChatId = linkedChatId.peerOrNull(),
    linkedMonoforumId = linkedMonoforumId.peerOrNull(),
    monoforum = monoforum,
    ttlPeriod = ttlPeriod,
    reactionsMode = reactionsMode,
    reactions = reactions,
    reactionsLimit = reactionsLimit,
    reactionsAllowCustom = reactionsAllowCustom,
    paidReactionsAvailable = paidReactionsAvailable,
    emojiStatusDocumentId = emojiStatusDocumentId,
    color = color,
    profileColor = profileColor,
    backgroundEmojiId = backgroundEmojiId,
    profileBackgroundEmojiId = profileBackgroundEmojiId,
    boostsApplied = boostsApplied,
    boostsUnrestrict = boostsUnrestrict,
    participantsCount = participantsCount,
    kickedCount = kickedCount,
    bannedCount = bannedCount,
    callId = callId,
    callAccessHash = callAccessHash,
    defaultSendAsId = defaultSendAsId.peerOrNull(),
    groupcallJoinAsId = groupcallJoinAsId.peerOrNull(),
    hasWelcomeMessages = hasWelcomeMessages,
    paidMessagesStars = paidMessagesStars,
    broadcastMessagesAllowed = broadcastMessagesAllowed,
    participantsHidden = participantsHidden,
    pendingSuggestions = pendingSuggestions,
)

private fun PeerRefDto.toModel() = PeerRef(
    peerId = PeerId(peerId),
    title = title,
    username = username,
    kind = kind,
    premiumRequired = premiumRequired,
    membersCount = membersCount,
)

private fun GroupCallParticipantDto.toModel() = GroupCallParticipant(
    peerId = PeerId(peerId),
    title = title,
    muted = muted,
    canSelfUnmute = canSelfUnmute,
    left = left,
    isSelf = isSelf,
    raiseHandRating = raiseHandRating,
    volume = volume,
    source = source,
    date = date,
    videoJoined = videoJoined,
    about = about,
    videoSources = videoSources,
)

private fun GroupCallDto.toModel() = GroupCallState(
    id = id,
    accessHash = accessHash,
    title = title,
    participantsCount = participantsCount,
    joinMuted = joinMuted,
    canChangeJoinMuted = canChangeJoinMuted,
    messagesEnabled = messagesEnabled,
    canChangeMessagesEnabled = canChangeMessagesEnabled,
    recordStartDate = recordStartDate,
    recordVideoActive = recordVideoActive,
    scheduleDate = scheduleDate,
    scheduleSubscribed = scheduleSubscribed,
    rtmpStream = rtmpStream,
    creator = creator,
    canStartVideo = canStartVideo,
    inviteLink = inviteLink,
    participants = participants.map { it.toModel() },
    nextOffset = nextOffset,
)

private fun GroupCallParticipantsDto.toModel() = GroupCallParticipantsPage(
    count = count,
    participants = participants.map { it.toModel() },
    nextOffset = nextOffset,
)

private fun RtmpUrlDto.toModel() = RtmpStreamUrl(url = url, key = key)

private fun ChatStatsDto.toModel() = ChatStatistics(
    periodMin = periodMin,
    periodMax = periodMax,
    metrics = metrics.map { StatMetric(it.key, it.current, it.previous) },
    tops = tops.map { StatTop(it.key, PeerId(it.peerId), it.title, it.value, it.detail) },
    graphs = graphs.map { StatGraph(it.key, it.series, it.error) },
)

private fun AdminLogPageDto.toModel() = AdminLogPage(
    events = events.map {
        AdminLogEvent(
            id = it.id,
            date = it.date,
            userId = PeerId(it.userId),
            userTitle = it.userTitle,
            action = it.action,
            detail = it.detail,
        )
    },
    nextMaxId = nextMaxId,
)

private fun BannedParticipantsDto.toModel() = BannedParticipantsPage(
    count = count,
    participants = participants.map {
        BannedParticipant(
            peerId = PeerId(it.peerId),
            title = it.title,
            username = it.username,
            date = it.date,
            kickedBy = it.kickedBy,
            left = it.left,
            untilDate = it.untilDate,
        )
    },
)

private fun BoostStatusDto.toModel() = BoostStatus(
    level = level,
    boosts = boosts,
    currentLevelBoosts = currentLevelBoosts,
    nextLevelBoosts = nextLevelBoosts,
    myBoost = myBoost,
    mySlots = mySlots,
    boostUrl = boostUrl,
    prepaidGiveaways = prepaidGiveaways.map {
        PrepaidGiveaway(
            id = it.id,
            months = it.months,
            quantity = it.quantity,
            date = it.date,
            stars = it.stars,
        )
    },
    premiumAudiencePart = premiumAudiencePart,
    premiumAudienceTotal = premiumAudienceTotal,
)

private fun BoostListDto.toModel() = BoostList(
    count = count,
    boosts = boosts.map {
        BoostEntry(
            id = it.id,
            userId = PeerId(it.userId),
            userTitle = it.userTitle,
            date = it.date,
            expires = it.expires,
            gift = it.gift,
            giveaway = it.giveaway,
            multiplier = it.multiplier,
            stars = it.stars,
        )
    },
    nextOffset = nextOffset,
)

private fun MyBoostDto.toModel() = MyBoost(
    slot = slot,
    peerId = PeerId(peerId),
    title = title,
    date = date,
    expires = expires,
    cooldownUntil = cooldownUntil,
)

private fun GiveawayOptionDto.toModel() = GiveawayOption(
    stars = stars,
    yearlyBoosts = yearlyBoosts,
    currency = currency,
    amount = amount,
    winnerCounts = winnerCounts,
)

private fun GroupStarsStatusDto.toModel() = GroupStarsStatus(
    balance = balance,
    balanceNanos = balanceNanos,
    history = history.map {
        StarsTransaction(
            id = it.id,
            amount = it.amount,
            nanos = it.nanos,
            date = it.date,
            title = it.title,
            description = it.description,
            refund = it.refund,
            pending = it.pending,
            failed = it.failed,
        )
    },
    nextOffset = nextOffset,
)

private fun StarsRevenueDto.toModel() = StarsRevenue(
    current = current,
    available = available,
    overall = overall,
    withdrawalEnabled = withdrawalEnabled,
    nextWithdrawalAt = nextWithdrawalAt,
    usdRate = usdRate,
)

private fun StarRefBotDto.toModel() = StarRefBot(
    botId = PeerId(botId),
    title = title,
    username = username,
    url = url,
    commissionPermille = commissionPermille,
    durationMonths = durationMonths,
    participants = participants,
    revenue = revenue,
    revoked = revoked,
    date = date,
)

private fun SuggestedStarRefDto.toModel() = SuggestedStarRefBot(
    botId = PeerId(botId),
    title = title,
    username = username,
    commissionPermille = commissionPermille,
    durationMonths = durationMonths,
    endDate = endDate,
    dailyRevenue = dailyRevenue,
)

private fun WelcomeMessageDto.toModel() = WelcomeMessage(
    id = id,
    message = message,
    date = date,
    fromId = PeerId(fromId),
)

private fun SuggestedPostDto.toModel() = SuggestedPostItem(
    id = id,
    date = date,
    message = message,
    priceStars = priceStars,
    accepted = accepted,
    rejected = rejected,
    scheduleDate = scheduleDate,
    fromId = PeerId(fromId),
    fromTitle = fromTitle,
)
