package id.vern.zetagram.network.bridge.account

import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.AuthState
import id.vern.zetagram.core.models.ChatThemeOption
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.TelegramTheme
import id.vern.zetagram.core.models.TwoStepState

interface AccountOps {
    suspend fun getTwoStepState(): Outcome<TwoStepState> = Outcome.Err("unsupported")

    suspend fun getTwoStepEmail(currentPassword: String): Outcome<String?> =
        Outcome.Err("unsupported")

    /**
     * Set, change or remove the cloud password and/or recovery email.
     * [newPassword] non-empty sets/changes, empty removes, null keeps the
     * password and only updates the recovery email.
     */
    suspend fun updateTwoStep(
        currentPassword: String?,
        newPassword: String?,
        hint: String,
        email: String?,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun deleteAccount(reason: String, password: String?): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun getAccountTtlDays(): Outcome<Int> = Outcome.Err("unsupported")

    suspend fun setAccountTtlDays(days: Int): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun sendChangePhoneCode(phone: String): Outcome<AuthState.AwaitingCode> =
        Outcome.Err("unsupported")

    suspend fun changePhone(
        phone: String,
        phoneCodeHash: String,
        phoneCode: String,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    /** Terminate every other session (`auth.resetAuthorizations`). */
    suspend fun terminateOtherSessions(): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun signUp(
        phone: String,
        phoneCodeHash: String,
        firstName: String,
        lastName: String,
    ): Outcome<AuthState.Authorized> = Outcome.Err("unsupported")

    suspend fun getThemes(): Outcome<List<TelegramTheme>> = Outcome.Err("unsupported")

    suspend fun installTheme(id: Long, accessHash: Long, dark: Boolean): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun saveTheme(id: Long, accessHash: Long, unsave: Boolean): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun createTheme(
        title: String,
        slug: String,
        accentColor: Int,
        dark: Boolean,
    ): Outcome<TelegramTheme> = Outcome.Err("unsupported")

    suspend fun getChatThemes(): Outcome<List<ChatThemeOption>> = Outcome.Err("unsupported")

    /** Per-chat theme; both null clears it back to the default. */
    suspend fun setChatTheme(
        chatId: PeerId,
        emoticon: String?,
        giftSlug: String? = null,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun setChatWallpaper(
        chatId: PeerId,
        wallpaperId: Long,
        accessHash: Long,
        forBoth: Boolean,
        revert: Boolean,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    /** Import a WhatsApp-style history file into [chatId]; returns the parsed chat title. */
    suspend fun importHistory(chatId: PeerId, filePath: String): Outcome<String> =
        Outcome.Err("unsupported")
}
