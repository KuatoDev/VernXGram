package id.vern.zetagram.core.models

enum class PrivacyKey {
    StatusTimestamp,
    ChatInvite,
    PhoneCall,
    PhoneP2P,
    Forwards,
    ProfilePhoto,
    PhoneNumber,
    AddedByPhone,
    VoiceMessages,
    About,
    Birthday,
    StarGiftsAutoSave,
    NoPaidMessages,
    SavedMusic,
}

enum class PrivacyAudience {
    Everybody,
    MyContacts,
    Nobody,
}

/**
 * Rules of one [PrivacyKey]. User ids are raw Telegram user ids; chat ids
 * are [PeerId.value] encodings: basic groups as `-id`, channels as
 * `-(1_000_000_000_000 + id)`.
 */
data class PrivacySettingsValue(
    val key: PrivacyKey,
    val audience: PrivacyAudience,
    val alwaysAllowUserIds: List<Long> = emptyList(),
    val neverAllowUserIds: List<Long> = emptyList(),
    val alwaysAllowChatIds: List<Long> = emptyList(),
    val neverAllowChatIds: List<Long> = emptyList(),
    val allowCloseFriends: Boolean = false,
    val allowPremium: Boolean = false,
    val bots: Boolean? = null,
    val disallowContacts: Boolean = false,
)

data class BlockedPeer(
    val id: PeerId,
    val title: String,
    val username: String? = null,
    val canUnblock: Boolean = false,
)

data class BlockedPeersPage(
    val peers: List<BlockedPeer>,
    val nextOffset: Int? = null,
)

enum class RichPostingMode {
    Disabled,
    Premium,
    Enabled,
}

data class RichMessagePolicy(
    val posting: RichPostingMode,
    val maxTextLength: Int,
    val maxBlocks: Int,
    val maxDepth: Int,
    val maxMedia: Int,
    val maxTableColumns: Int,
) {
    fun allowsPosting(isPremium: Boolean): Boolean = when (posting) {
        RichPostingMode.Disabled -> false
        RichPostingMode.Premium -> isPremium
        RichPostingMode.Enabled -> true
    }
}
