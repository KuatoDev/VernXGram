package id.vern.zetagram.core.models

/** Server two-step verification state (`account.getPassword`). */
data class TwoStepState(
    val hasPassword: Boolean,
    val hint: String?,
    val hasRecovery: Boolean,
    val emailUnconfirmedPattern: String?,
    val pendingResetDate: Int?,
)

/** One entry of the server theme catalog (`account.getThemes`). */
data class TelegramTheme(
    val id: Long,
    val accessHash: Long,
    val slug: String,
    val title: String,
    val emoticon: String?,
    val installsCount: Int?,
    val creator: Boolean,
    val isDefault: Boolean,
    val forChat: Boolean,
    val accentColor: Int?,
    val dark: Boolean,
)

/**
 * One entry of the server chat-theme catalog (`account.getChatThemes`):
 * an emoticon theme, or a unique-gift theme applied by [giftSlug].
 */
data class ChatThemeOption(
    val emoticon: String?,
    val giftSlug: String?,
    val giftTitle: String?,
)
