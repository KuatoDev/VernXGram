package id.vern.zetagram.core.models

/** `chatAdminRights` as granted to one administrator; every flag defaults off. */
data class GroupAdminRights(
    val changeInfo: Boolean = false,
    val postMessages: Boolean = false,
    val editMessages: Boolean = false,
    val deleteMessages: Boolean = false,
    val banUsers: Boolean = false,
    val inviteUsers: Boolean = false,
    val pinMessages: Boolean = false,
    val addAdmins: Boolean = false,
    val anonymous: Boolean = false,
    val manageCall: Boolean = false,
    val other: Boolean = false,
    val manageTopics: Boolean = false,
    val postStories: Boolean = false,
    val editStories: Boolean = false,
    val deleteStories: Boolean = false,
    val manageDirectMessages: Boolean = false,
    val manageRanks: Boolean = false,
    val manageLinkedPeers: Boolean = false,
    val manageWelcomeMessages: Boolean = false,
) {
    val isEmpty: Boolean
        get() = this == GroupAdminRights()
}

/**
 * `chatBannedRights`: a set flag forbids the action. Used for one member's
 * restrictions and for the chat-wide default restrictions alike.
 */
data class GroupBannedRights(
    val viewMessages: Boolean = false,
    val sendMessages: Boolean = false,
    val sendMedia: Boolean = false,
    val sendStickers: Boolean = false,
    val sendGifs: Boolean = false,
    val sendGames: Boolean = false,
    val sendInline: Boolean = false,
    val embedLinks: Boolean = false,
    val sendPolls: Boolean = false,
    val changeInfo: Boolean = false,
    val inviteUsers: Boolean = false,
    val pinMessages: Boolean = false,
    val manageTopics: Boolean = false,
    val sendPhotos: Boolean = false,
    val sendVideos: Boolean = false,
    val sendRoundVideos: Boolean = false,
    val sendAudios: Boolean = false,
    val sendVoices: Boolean = false,
    val sendDocs: Boolean = false,
    val sendPlain: Boolean = false,
    val editRank: Boolean = false,
    val sendReactions: Boolean = false,
    val manageLinkedPeers: Boolean = false,
    val untilDate: Int = 0,
)

/** A group or channel the server just created, plus invitees it refused. */
data class CreatedChat(
    val chatId: PeerId,
    val missingInviteeIds: List<PeerId> = emptyList(),
)

/**
 * The signed-in account's standing in one group or channel, read from the
 * full-chat object. Management options follow Telegram's rights exactly:
 * an option the account has no right for is not offered at all, and the
 * server stays authoritative for every write.
 */
data class GroupManagementState(
    /** `chat` basic group, `group` megagroup, `channel` broadcast channel. */
    val kind: String,
    val selfId: PeerId,
    val creator: Boolean = false,
    val left: Boolean = false,
    val isAdmin: Boolean = false,
    val adminRights: GroupAdminRights = GroupAdminRights(),
    val bannedRights: GroupBannedRights = GroupBannedRights(),
    val defaultBannedRights: GroupBannedRights = GroupBannedRights(),
    val forum: Boolean = false,
    val forumTabs: Boolean = false,
    val canSetUsername: Boolean = false,
) {
    val isBasicGroup: Boolean get() = kind == "chat"
    val isMegagroup: Boolean get() = kind == "group"
    val isBroadcast: Boolean get() = kind == "channel"

    private val member: Boolean get() = !left

    /**
     * Title, photo and description follow `change_info`: creator or the
     * admin right, or — in basic groups and megagroups — the default member
     * permission unless this member is personally restricted. Broadcast
     * subscribers never change info.
     */
    val canChangeInfo: Boolean
        get() = member && (creator || adminRights.changeInfo ||
            ((isBasicGroup || isMegagroup) && !defaultBannedRights.changeInfo &&
                !bannedRights.changeInfo))

    val canChangeAbout: Boolean
        get() = canChangeInfo

    val canAddMembers: Boolean
        get() = member && (creator || adminRights.inviteUsers ||
            ((isBasicGroup || isMegagroup) && !defaultBannedRights.inviteUsers &&
                !bannedRights.inviteUsers))

    val canRemoveMembers: Boolean
        get() = member && (creator || adminRights.banUsers || (isBasicGroup && isAdmin))

    /** Restrict or ban one member (`channels.editBanned`); never in basic groups. */
    val canRestrictMembers: Boolean
        get() = member && !isBasicGroup && (creator || adminRights.banUsers)

    /** Basic groups: only the creator appoints admins. Else `add_admins`. */
    val canAddAdmins: Boolean
        get() = member && (creator || (!isBasicGroup && adminRights.addAdmins))

    /** Default member permissions on basic groups and megagroups, `ban_users`. */
    val canEditDefaultRestrictions: Boolean
        get() = member && (isBasicGroup || isMegagroup) &&
            (creator || adminRights.banUsers)

    val canSetPublicUsername: Boolean
        get() = member && !isBasicGroup && (creator || canSetUsername)

    val canToggleForum: Boolean
        get() = member && isMegagroup && creator

    val canTransferOwnership: Boolean
        get() = member && creator

    val hasAnyManagement: Boolean
        get() = canChangeInfo || canChangeAbout || canAddMembers || canRemoveMembers ||
            canRestrictMembers || canAddAdmins || canEditDefaultRestrictions ||
            canSetPublicUsername || canToggleForum || canTransferOwnership
}

/** One channel/megagroup participant's current admin and banned rights. */
data class ParticipantRights(
    val isAdmin: Boolean = false,
    val adminRights: GroupAdminRights = GroupAdminRights(),
    val bannedRights: GroupBannedRights = GroupBannedRights(),
    val rank: String? = null,
)
