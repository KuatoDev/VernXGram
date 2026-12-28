package org.monogram.network.bridge.groupmanage

import org.monogram.core.common.Outcome
import org.monogram.core.models.AdminLogPage
import org.monogram.core.models.BannedParticipantsPage
import org.monogram.core.models.BoostList
import org.monogram.core.models.BoostStatus
import org.monogram.core.models.ChatStatistics
import org.monogram.core.models.GiveawayOption
import org.monogram.core.models.GroupCallParticipantsPage
import org.monogram.core.models.GroupCallState
import org.monogram.core.models.GroupManageSettings
import org.monogram.core.models.MyBoost
import org.monogram.core.models.PeerId
import org.monogram.core.models.PeerRef
import org.monogram.core.models.RtmpStreamUrl
import org.monogram.core.models.StarRefBot
import org.monogram.core.models.SuggestedPostItem
import org.monogram.core.models.StarsRevenue
import org.monogram.core.models.GroupStarsStatus
import org.monogram.core.models.SuggestedStarRefBot
import org.monogram.core.models.WelcomeMessage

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
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun inviteToGroupCall(
        callId: Long,
        callAccessHash: Long,
        userIds: List<PeerId>,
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
