package id.vern.zetagram.network.bridge.groupmanage

import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.AdminLogPage
import id.vern.zetagram.core.models.BannedParticipantsPage
import id.vern.zetagram.core.models.BoostList
import id.vern.zetagram.core.models.BoostStatus
import id.vern.zetagram.core.models.ChatStatistics
import id.vern.zetagram.core.models.GiveawayOption
import id.vern.zetagram.core.models.GroupCallParticipantsPage
import id.vern.zetagram.core.models.ConferenceCallRef
import id.vern.zetagram.core.models.GroupCallConnection
import id.vern.zetagram.core.models.GroupCallState
import id.vern.zetagram.core.models.GroupManageSettings
import id.vern.zetagram.core.models.MyBoost
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.PeerRef
import id.vern.zetagram.core.models.RtmpStreamUrl
import id.vern.zetagram.core.models.StarRefBot
import id.vern.zetagram.core.models.SuggestedPostItem
import id.vern.zetagram.core.models.StarsRevenue
import id.vern.zetagram.core.models.GroupStarsStatus
import id.vern.zetagram.core.models.SuggestedStarRefBot
import id.vern.zetagram.core.models.WelcomeMessage

/**
 * Group/channel management: video chats and live streams, statistics,
 * admin log, send-as, similar channels, boosts/Stars/giveaways,
 * suggested posts and the Manage settings. Rights are enforced by the
 * server; the UI only offers what the account's rights allow.
 */
interface GroupManageOps {
    suspend fun getGroupManageSettings(chatId: PeerId): Outcome<GroupManageSettings> =
        Outcome.Err("unsupported")

    suspend fun setSlowMode(chatId: PeerId, seconds: Int): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun setSignatures(
        chatId: PeerId,
        enabled: Boolean,
        profiles: Boolean,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun getDiscussionGroups(chatId: PeerId): Outcome<List<PeerRef>> =
        Outcome.Err("unsupported")

    /** `groupId` null unlinks the discussion group. */
    suspend fun setDiscussionGroup(chatId: PeerId, groupId: PeerId?): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun setDirectMessagesPrice(
        chatId: PeerId,
        stars: Long,
        broadcastAllowed: Boolean,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun setNoForwards(chatId: PeerId, enabled: Boolean): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun setPreHistoryHidden(chatId: PeerId, enabled: Boolean): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun setGroupHistoryTtl(chatId: PeerId, period: Int): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun setJoinRequest(
        chatId: PeerId,
        enabled: Boolean,
        applyToInvites: Boolean,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun setAntiSpam(chatId: PeerId, enabled: Boolean): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun setAvailableReactions(
        chatId: PeerId,
        mode: String,
        reactions: List<String>,
        limit: Int,
        allowCustom: Boolean,
        paidEnabled: Boolean?,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun setChannelEmojiStatus(chatId: PeerId, documentId: Long): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun setChannelColor(
        chatId: PeerId,
        forProfile: Boolean,
        color: Int,
        backgroundEmojiId: Long,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun getBannedParticipants(
        chatId: PeerId,
        kicked: Boolean,
        offset: Int,
        limit: Int,
    ): Outcome<BannedParticipantsPage> = Outcome.Err("unsupported")

    suspend fun deleteGroupOrChannel(chatId: PeerId): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun getWelcomeMessages(chatId: PeerId): Outcome<List<WelcomeMessage>> =
        Outcome.Err("unsupported")

    suspend fun sendWelcomeMessage(chatId: PeerId, message: String): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun deleteWelcomeMessage(chatId: PeerId, messageId: Int): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun deleteAllWelcomeMessages(chatId: PeerId): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun createGroupCall(
        chatId: PeerId,
        title: String?,
        scheduleDate: Int,
        rtmp: Boolean,
    ): Outcome<GroupCallState> = Outcome.Err("unsupported")

    suspend fun getGroupCall(
        callId: Long,
        callAccessHash: Long,
        limit: Int,
    ): Outcome<GroupCallState> = Outcome.Err("unsupported")

    suspend fun getGroupCallParticipants(
        callId: Long,
        callAccessHash: Long,
        offset: String,
        limit: Int,
    ): Outcome<GroupCallParticipantsPage> = Outcome.Err("unsupported")

    suspend fun startScheduledGroupCall(
        callId: Long,
        callAccessHash: Long,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun discardGroupCall(callId: Long, callAccessHash: Long): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun editGroupCallTitle(
        callId: Long,
        callAccessHash: Long,
        title: String,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun setGroupCallSettings(
        callId: Long,
        callAccessHash: Long,
        joinMuted: Boolean?,
        messagesEnabled: Boolean?,
        resetInviteHash: Boolean,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun setGroupCallRecord(
        callId: Long,
        callAccessHash: Long,
        start: Boolean,
        video: Boolean,
        title: String?,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun editGroupCallParticipant(
        callId: Long,
        callAccessHash: Long,
        peerId: PeerId,
        muted: Boolean?,
        raiseHand: Boolean?,
        volume: Int?,
        videoStopped: Boolean? = null,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun inviteToGroupCall(
        callId: Long,
        callAccessHash: Long,
        userIds: List<PeerId>,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    /** Join the group call media; [joinAsId] 0 joins as the account. */
    suspend fun joinGroupCall(
        callId: Long,
        callAccessHash: Long,
        joinAsId: PeerId,
        muted: Boolean,
        videoStopped: Boolean,
        paramsJson: String,
    ): Outcome<GroupCallConnection> = Outcome.Err("unsupported")

    suspend fun leaveGroupCall(
        callId: Long,
        callAccessHash: Long,
        source: Int,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    /** Create a conference call and join it (`phone.createConferenceCall`). */
    suspend fun createConferenceCall(
        muted: Boolean,
        videoStopped: Boolean,
        paramsJson: String,
    ): Outcome<ConferenceCallRef> = Outcome.Err("unsupported")

    suspend fun inviteConferenceCallParticipant(
        callId: Long,
        callAccessHash: Long,
        userId: PeerId,
        video: Boolean,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun getRtmpUrl(chatId: PeerId, revoke: Boolean): Outcome<RtmpStreamUrl> =
        Outcome.Err("unsupported")

    suspend fun getGroupCallJoinAs(chatId: PeerId): Outcome<List<PeerRef>> =
        Outcome.Err("unsupported")

    suspend fun saveGroupCallJoinAs(chatId: PeerId, joinAsId: PeerId): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun setGroupCallStartSubscription(
        callId: Long,
        callAccessHash: Long,
        subscribed: Boolean,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun getChatStats(chatId: PeerId, broadcast: Boolean): Outcome<ChatStatistics> =
        Outcome.Err("unsupported")

    suspend fun getAdminLog(
        chatId: PeerId,
        query: String,
        filter: String,
        maxId: Long,
        limit: Int,
    ): Outcome<AdminLogPage> = Outcome.Err("unsupported")

    suspend fun getSendAsPeers(chatId: PeerId): Outcome<List<PeerRef>> =
        Outcome.Err("unsupported")

    suspend fun saveDefaultSendAs(chatId: PeerId, sendAsId: PeerId): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun getSimilarChannels(chatId: PeerId): Outcome<List<PeerRef>> =
        Outcome.Err("unsupported")

    suspend fun getBoostStatus(chatId: PeerId): Outcome<BoostStatus> =
        Outcome.Err("unsupported")

    suspend fun getBoostsList(
        chatId: PeerId,
        offset: String,
        limit: Int,
    ): Outcome<BoostList> = Outcome.Err("unsupported")

    suspend fun applyBoost(chatId: PeerId, slots: List<Int>): Outcome<List<MyBoost>> =
        Outcome.Err("unsupported")

    suspend fun getMyBoosts(): Outcome<List<MyBoost>> = Outcome.Err("unsupported")

    suspend fun launchPrepaidGiveaway(
        chatId: PeerId,
        giveawayId: Long,
        stars: Long,
        quantity: Int,
        months: Int,
        untilDate: Int,
        onlyNewSubscribers: Boolean,
        winnersAreVisible: Boolean,
        prizeDescription: String?,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun getStarsGiveawayOptions(): Outcome<List<GiveawayOption>> =
        Outcome.Err("unsupported")

    suspend fun getStarsStatus(chatId: PeerId): Outcome<GroupStarsStatus> =
        Outcome.Err("unsupported")

    suspend fun getStarsTransactions(
        chatId: PeerId,
        offset: String,
        limit: Int,
        inbound: Boolean,
    ): Outcome<GroupStarsStatus> = Outcome.Err("unsupported")

    suspend fun getStarsRevenue(chatId: PeerId): Outcome<StarsRevenue> =
        Outcome.Err("unsupported")

    suspend fun getStarsWithdrawalUrl(chatId: PeerId, password: String): Outcome<String> =
        Outcome.Err("unsupported")

    suspend fun getConnectedStarRefBots(chatId: PeerId): Outcome<List<StarRefBot>> =
        Outcome.Err("unsupported")

    suspend fun getSuggestedStarRefBots(
        chatId: PeerId,
    ): Outcome<List<SuggestedStarRefBot>> = Outcome.Err("unsupported")

    suspend fun connectStarRefBot(
        chatId: PeerId,
        botId: PeerId,
    ): Outcome<List<StarRefBot>> = Outcome.Err("unsupported")

    suspend fun editConnectedStarRefBot(
        chatId: PeerId,
        link: String,
        revoked: Boolean,
    ): Outcome<List<StarRefBot>> = Outcome.Err("unsupported")

    suspend fun sendSuggestedPost(
        monoforumChatId: PeerId,
        message: String,
        priceStars: Long,
        scheduleDate: Int,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun getSuggestedPosts(
        monoforumChatId: PeerId,
        limit: Int,
    ): Outcome<List<SuggestedPostItem>> = Outcome.Err("unsupported")

    suspend fun setSuggestedPostApproval(
        monoforumChatId: PeerId,
        messageId: Int,
        approved: Boolean,
        scheduleDate: Int,
        rejectComment: String?,
    ): Outcome<Unit> = Outcome.Err("unsupported")
}
