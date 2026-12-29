package id.vern.zetagram.core.models

/**
 * Published Telegram account limits per tier (https://limits.tginfo.me, the source linked
 * from the feature request). The server enforces every value here; this table only lets the
 * client show the account's tier and stop work the server would reject anyway. It grants
 * nothing: a Premium value applies only when the server reports the account as Premium.
 */
data class PremiumLimit(
    val free: Long,
    val premium: Long,
) {
    fun forTier(isPremium: Boolean): Long = if (isPremium) premium else free
}

object PremiumLimits {
    /** Single uploaded file, bytes. */
    val uploadFileBytes = PremiumLimit(2L * 1024 * 1024 * 1024, 4L * 1024 * 1024 * 1024)

    /** Characters in one message. */
    val messageLength = PremiumLimit(4_096, 8_192)

    /** Characters in a media caption. */
    val captionLength = PremiumLimit(1_024, 4_096)

    /** Characters in the account bio. */
    val bioLength = PremiumLimit(70, 140)

    /** Pinned chats in the main list. */
    val pinnedChats = PremiumLimit(5, 10)

    /** Chat folders. */
    val folders = PremiumLimit(10, 30)

    /** Manually added chats per folder. */
    val chatsPerFolder = PremiumLimit(100, 200)

    /** Channels and supergroups the account can join, combined. */
    val joinedChannelsAndGroups = PremiumLimit(500, 1_000)

    /** Saved GIFs. */
    val savedGifs = PremiumLimit(200, 400)

    /** Public usernames owned by the account, groups included. */
    val publicUsernames = PremiumLimit(10, 20)
}
