package id.vern.zetagram.core.models

/** One sticker pack row in the sticker management lists. */
data class ManagedStickerPack(
    val pack: StickerPack,
    val archived: Boolean = false,
    val installed: Boolean = false,
    /** A cover document is a Premium sticker, so the pack holds Premium stickers. */
    val premium: Boolean = false,
)

/** One favorite sticker (`messages.getFavedStickers`). */
data class FavoriteSticker(
    val documentId: Long,
    val alt: String = "",
    val premium: Boolean = false,
)

/** One selectable emoji status (`account.get*EmojiStatuses`). */
data class EmojiStatusOption(
    val documentId: Long,
    val collectibleId: Long? = null,
    val until: Int? = null,
)

/** One audio document that can be saved as profile music. */
data class ProfileMusicTrack(
    val documentId: Long,
    val title: String = "",
    val performer: String = "",
    val duration: Int = 0,
)

/** One username on the account; collectible usernames are not editable. */
data class AccountUsername(
    val username: String,
    val active: Boolean = false,
    val editable: Boolean = false,
)

/**
 * Editable self-profile extras from `users.getFullUser` plus the account's
 * name/profile colors and usernames from the returned `user` object.
 */
data class SelfProfileExtras(
    val birthdayDay: Int? = null,
    val birthdayMonth: Int? = null,
    val birthdayYear: Int? = null,
    val personalChannelId: Long? = null,
    val personalChannelTitle: String? = null,
    val savedMusic: ProfileMusicTrack? = null,
    val emojiStatusDocumentId: Long? = null,
    val emojiStatusCollectibleId: Long? = null,
    val nameColor: Int? = null,
    val nameBackgroundEmojiId: Long? = null,
    /** Collectible accent RGB; separate from the palette [nameColor] id. */
    val nameCollectibleAccentColor: Int? = null,
    val profileColor: Int? = null,
    val profileBackgroundEmojiId: Long? = null,
    /** Collectible accent RGB; separate from the palette [profileColor] id. */
    val profileCollectibleAccentColor: Int? = null,
    val usernames: List<AccountUsername> = emptyList(),
)
