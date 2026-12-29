package id.vern.zetagram.core.models

/** One exported invite link of a group or channel. */
data class ChatInviteLink(
    val link: String,
    val title: String? = null,
    val adminId: PeerId = PeerId(0),
    val date: Int = 0,
    val expireDate: Int? = null,
    val usageLimit: Int? = null,
    val usage: Int? = null,
    val requested: Int? = null,
    val revoked: Boolean = false,
    val permanent: Boolean = false,
    val requestNeeded: Boolean = false,
    /** The pseudo-link standing for public join requests; it has no URL. */
    val publicJoinRequests: Boolean = false,
)

data class ChatInvitesPage(
    val count: Int,
    val invites: List<ChatInviteLink>,
)

/** Preview of an invite link before joining. */
data class InvitePreview(
    val title: String,
    val about: String? = null,
    val participantsCount: Int = 0,
    val isChannel: Boolean = false,
    val isBroadcast: Boolean = false,
    val isMegagroup: Boolean = false,
    val requestNeeded: Boolean = false,
    val verified: Boolean = false,
    val scam: Boolean = false,
    val fake: Boolean = false,
    val alreadyJoined: Boolean = false,
    /** Encoded peer id when the server names the chat, else [PeerId] 0. */
    val chatId: PeerId = PeerId(0),
    val expires: Int? = null,
)

/** A user who joined through an invite link, or asked to join. */
data class ChatInviteImporter(
    val userId: PeerId,
    val name: String,
    val username: String? = null,
    val date: Int = 0,
    val about: String? = null,
    val requested: Boolean = false,
    val approvedBy: PeerId? = null,
)

data class ChatInviteImportersPage(
    val count: Int,
    val importers: List<ChatInviteImporter>,
)
