package id.vern.zetagram.core.models

/**
 * Current Manage settings of one group/channel plus the capabilities the
 * signed-in account has for them. Capabilities follow Telegram's rights:
 * an option the account has no right for is not offered at all, and the
 * server stays authoritative for every write.
 */
data class GroupManageSettings(
    /** `chat` basic group, `group` megagroup, `channel` broadcast channel. */
    val kind: String,
    val slowmodeSeconds: Int = 0,
    val signatures: Boolean = false,
    val signatureProfiles: Boolean = false,
    val noforwards: Boolean = false,
    val joinRequest: Boolean = false,
    val hiddenPrehistory: Boolean = false,
    val antispam: Boolean = false,
    val canViewStats: Boolean = false,
    val canViewRevenue: Boolean = false,
    val canViewStarsRevenue: Boolean = false,
    val canDelete: Boolean = false,
    val linkedChatId: PeerId? = null,
    val linkedMonoforumId: PeerId? = null,
    val monoforum: Boolean = false,
    val ttlPeriod: Int = 0,
    /** `all`, `some` or `none`. */
    val reactionsMode: String = "all",
    val reactions: List<String> = emptyList(),
    val reactionsLimit: Int = 0,
    val reactionsAllowCustom: Boolean = false,
    val paidReactionsAvailable: Boolean = false,
    val emojiStatusDocumentId: Long = 0,
    val color: Int = -1,
    val profileColor: Int = -1,
    val backgroundEmojiId: Long = 0,
    val profileBackgroundEmojiId: Long = 0,
    val boostsApplied: Int = 0,
    val boostsUnrestrict: Int = 0,
    val participantsCount: Int = 0,
    val kickedCount: Int = 0,
    val bannedCount: Int = 0,
    val callId: Long = 0,
    val callAccessHash: Long = 0,
    val defaultSendAsId: PeerId? = null,
    val groupcallJoinAsId: PeerId? = null,
    val hasWelcomeMessages: Boolean = false,
    val paidMessagesStars: Long = 0,
    val broadcastMessagesAllowed: Boolean = false,
    val participantsHidden: Boolean = false,
    val pendingSuggestions: List<String> = emptyList(),
) {
    val isBasicGroup: Boolean get() = kind == "chat"
    val isMegagroup: Boolean get() = kind == "group"
    val isBroadcast: Boolean get() = kind == "channel"
    val hasGroupCall: Boolean get() = callId != 0L
}

/** What this account may do in Manage, from its rights and the settings. */
data class GroupManageCapabilities(
    val slowMode: Boolean = false,
    val signatures: Boolean = false,
    val linkedDiscussion: Boolean = false,
    val directMessages: Boolean = false,
    val contentProtection: Boolean = false,
    val historyVisibility: Boolean = false,
    val historyTtl: Boolean = false,
    val joinByRequest: Boolean = false,
    val bannedLists: Boolean = false,
    val welcomeMessages: Boolean = false,
    val deleteChat: Boolean = false,
    val antiSpam: Boolean = false,
    val availableReactions: Boolean = false,
    val emojiStatus: Boolean = false,
    val channelColor: Boolean = false,
    val groupCall: Boolean = false,
    val manageGroupCall: Boolean = false,
    val statistics: Boolean = false,
    val adminLog: Boolean = false,
    val sendAs: Boolean = false,
    val similarChannels: Boolean = false,
    val boosts: Boolean = false,
    val giveaway: Boolean = false,
    val stars: Boolean = false,
    val affiliate: Boolean = false,
    val suggestedPosts: Boolean = false,
    val suggestedReview: Boolean = false,
) {
    val any: Boolean
        get() = slowMode || signatures || linkedDiscussion || directMessages ||
            contentProtection || historyVisibility || historyTtl || joinByRequest ||
            bannedLists || welcomeMessages || deleteChat || antiSpam ||
            availableReactions || emojiStatus || channelColor || groupCall ||
            statistics || adminLog || sendAs || similarChannels || boosts ||
            giveaway || stars || affiliate || suggestedPosts
}

fun groupManageCapabilities(
    management: GroupManagementState,
    settings: GroupManageSettings,
): GroupManageCapabilities {
    // Left or banned-from-viewing accounts get no management surface at
    // all, similar channels and boosts included.
    if (management.left || management.bannedRights.viewMessages) {
        return GroupManageCapabilities()
    }
    val creator = management.creator
    val rights = management.adminRights
    val changeInfo = creator || rights.changeInfo
    // Default member permissions count where Telegram applies them
    // (history TTL and available reactions follow change-info defaults).
    val defaultChangeInfo = management.canChangeInfo
    val banUsers = creator || rights.banUsers
    val linkedPeers = creator || rights.manageLinkedPeers
    return GroupManageCapabilities(
        slowMode = settings.isMegagroup && banUsers,
        signatures = settings.isBroadcast && changeInfo,
        linkedDiscussion = settings.isBroadcast && (changeInfo || linkedPeers),
        directMessages = settings.isBroadcast &&
            (creator || rights.manageDirectMessages || linkedPeers),
        contentProtection = creator,
        historyVisibility = settings.isMegagroup && changeInfo,
        historyTtl = defaultChangeInfo,
        joinByRequest = !settings.isBasicGroup && (creator || rights.inviteUsers),
        bannedLists = !settings.isBasicGroup && banUsers,
        welcomeMessages = !settings.isBroadcast &&
            (creator || rights.manageWelcomeMessages),
        deleteChat = creator && (settings.isBasicGroup || settings.canDelete),
        antiSpam = settings.isMegagroup && banUsers,
        availableReactions = defaultChangeInfo,
        emojiStatus = settings.isBroadcast && changeInfo,
        channelColor = settings.isBroadcast && changeInfo,
        groupCall = true,
        manageGroupCall = creator || rights.manageCall,
        statistics = settings.canViewStats,
        adminLog = !settings.isBasicGroup && (creator || management.isAdmin),
        sendAs = !settings.isBasicGroup &&
            (creator || rights.postMessages || rights.anonymous || settings.isMegagroup),
        similarChannels = settings.isBroadcast,
        boosts = !settings.isBasicGroup,
        // Giveaway launch and the affiliate program are not creator-only
        // in Telegram: posting admins launch prepaid giveaways, and the
        // Stars affiliate follows the server's revenue visibility. The
        // server stays authoritative for both writes.
        giveaway = !settings.isBasicGroup && (creator || rights.postMessages),
        stars = settings.canViewStarsRevenue || settings.canViewRevenue,
        affiliate = settings.isBroadcast &&
            (creator || settings.canViewStarsRevenue),
        suggestedPosts = settings.monoforum || settings.linkedMonoforumId != null,
        suggestedReview = (settings.monoforum || settings.linkedMonoforumId != null) &&
            (creator || rights.manageDirectMessages || rights.postMessages),
    )
}

data class PeerRef(
    val peerId: PeerId,
    val title: String,
    val username: String? = null,
    val kind: String = "user",
    val premiumRequired: Boolean = false,
    val membersCount: Int = 0,
)

data class GroupCallParticipant(
    val peerId: PeerId,
    val title: String,
    val muted: Boolean = false,
    val canSelfUnmute: Boolean = false,
    val left: Boolean = false,
    val isSelf: Boolean = false,
    val raiseHandRating: Long = 0,
    val volume: Int = 0,
    val source: Int = 0,
    val date: Int = 0,
    val videoJoined: Boolean = false,
    val about: String? = null,
    /** Video SSRCs this participant publishes; empty when no video. */
    val videoSources: List<Int> = emptyList(),
) {
    val handRaised: Boolean get() = raiseHandRating > 0
}

data class GroupCallState(
    val id: Long,
    val accessHash: Long,
    val title: String? = null,
    val participantsCount: Int = 0,
    val joinMuted: Boolean = false,
    val canChangeJoinMuted: Boolean = false,
    val messagesEnabled: Boolean = false,
    val canChangeMessagesEnabled: Boolean = false,
    val recordStartDate: Int = 0,
    val recordVideoActive: Boolean = false,
    val scheduleDate: Int = 0,
    val scheduleSubscribed: Boolean = false,
    val rtmpStream: Boolean = false,
    val creator: Boolean = false,
    val canStartVideo: Boolean = false,
    val inviteLink: String? = null,
    val participants: List<GroupCallParticipant> = emptyList(),
    val nextOffset: String = "",
) {
    val recording: Boolean get() = recordStartDate > 0
    val scheduled: Boolean get() = scheduleDate > 0
}

data class GroupCallParticipantsPage(
    val count: Int,
    val participants: List<GroupCallParticipant>,
    val nextOffset: String = "",
)

data class RtmpStreamUrl(val url: String, val key: String)

/** SFU transport parameters (`updateGroupCallConnection` DataJSON). */
data class GroupCallConnection(val paramsJson: String)

/** Conference call created and joined in one step, with its transport. */
data class ConferenceCallRef(
    val callId: Long,
    val accessHash: Long,
    val paramsJson: String,
    /** Invite slug for the migrate discard reason; null if export failed. */
    val slug: String? = null,
)

data class StatMetric(val key: String, val current: Double, val previous: Double)

data class StatTop(
    val key: String,
    val peerId: PeerId,
    val title: String,
    val value: Long,
    val detail: String = "",
)

data class StatGraph(
    val key: String,
    val series: List<List<Double>>,
    val error: String? = null,
)

data class ChatStatistics(
    val periodMin: Int,
    val periodMax: Int,
    val metrics: List<StatMetric>,
    val tops: List<StatTop>,
    val graphs: List<StatGraph> = emptyList(),
)

data class SuggestedPostItem(
    val id: Int,
    val date: Int,
    val message: String,
    val priceStars: Long = 0,
    val accepted: Boolean = false,
    val rejected: Boolean = false,
    val scheduleDate: Int = 0,
    val fromId: PeerId,
    val fromTitle: String = "",
)

data class AdminLogEvent(
    val id: Long,
    val date: Int,
    val userId: PeerId,
    val userTitle: String,
    val action: String,
    val detail: String = "",
)

data class AdminLogPage(val events: List<AdminLogEvent>, val nextMaxId: Long)

data class BannedParticipant(
    val peerId: PeerId,
    val title: String,
    val username: String? = null,
    val date: Int = 0,
    val kickedBy: Long = 0,
    val left: Boolean = false,
    val untilDate: Int = 0,
)

data class BannedParticipantsPage(
    val count: Int,
    val participants: List<BannedParticipant>,
)

data class PrepaidGiveaway(
    val id: Long,
    val months: Int = 0,
    val quantity: Int = 0,
    val date: Int = 0,
    val stars: Long = 0,
)

data class BoostStatus(
    val level: Int,
    val boosts: Int,
    val currentLevelBoosts: Int,
    val nextLevelBoosts: Int = 0,
    val myBoost: Boolean = false,
    val mySlots: List<Int> = emptyList(),
    val boostUrl: String = "",
    val prepaidGiveaways: List<PrepaidGiveaway> = emptyList(),
    val premiumAudiencePart: Double = 0.0,
    val premiumAudienceTotal: Double = 0.0,
)

data class BoostEntry(
    val id: String,
    val userId: PeerId,
    val userTitle: String,
    val date: Int,
    val expires: Int,
    val gift: Boolean = false,
    val giveaway: Boolean = false,
    val multiplier: Int = 1,
    val stars: Long = 0,
)

data class BoostList(
    val count: Int,
    val boosts: List<BoostEntry>,
    val nextOffset: String? = null,
)

data class MyBoost(
    val slot: Int,
    val peerId: PeerId,
    val title: String,
    val date: Int,
    val expires: Int,
    val cooldownUntil: Int = 0,
)

data class GiveawayOption(
    val stars: Long,
    val yearlyBoosts: Int,
    val currency: String,
    val amount: Long,
    val winnerCounts: List<Int>,
)

data class StarsTransaction(
    val id: String,
    val amount: Long,
    val nanos: Int = 0,
    val date: Int,
    val title: String? = null,
    val description: String? = null,
    val refund: Boolean = false,
    val pending: Boolean = false,
    val failed: Boolean = false,
)

data class GroupStarsStatus(
    val balance: Long,
    val balanceNanos: Int = 0,
    val history: List<StarsTransaction> = emptyList(),
    val nextOffset: String? = null,
)

data class StarsRevenue(
    val current: Long,
    val available: Long,
    val overall: Long,
    val withdrawalEnabled: Boolean = false,
    val nextWithdrawalAt: Int = 0,
    val usdRate: Double = 0.0,
)

data class StarRefBot(
    val botId: PeerId,
    val title: String,
    val username: String? = null,
    val url: String,
    val commissionPermille: Int,
    val durationMonths: Int = 0,
    val participants: Long = 0,
    val revenue: Long = 0,
    val revoked: Boolean = false,
    val date: Int = 0,
)

data class SuggestedStarRefBot(
    val botId: PeerId,
    val title: String,
    val username: String? = null,
    val commissionPermille: Int,
    val durationMonths: Int = 0,
    val endDate: Int = 0,
    val dailyRevenue: Long = 0,
)

data class WelcomeMessage(
    val id: Int,
    val message: String,
    val date: Int,
    val fromId: PeerId,
)
