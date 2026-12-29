package id.vern.zetagram.network.bridge.account

import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.AuthSession
import id.vern.zetagram.core.models.AuthState
import id.vern.zetagram.core.models.ChatThemeOption
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.TelegramTheme
import id.vern.zetagram.core.models.TwoStepState
import id.vern.zetagram.network.bridge.session.SessionCore

internal class AccountApi(
    private val core: SessionCore,
) : AccountOps {
    private suspend fun connected(): Outcome<Unit> = core.ensureConnected()

    override suspend fun getTwoStepState(): Outcome<TwoStepState> {
        when (val result = connected()) {
            is Outcome.Err -> return result
            is Outcome.Ok -> Unit
        }
        return core.rpc("account.getPassword failed") { handle ->
            val dto = core.native.getTwoStepState(handle)
            TwoStepState(
                hasPassword = dto.hasPassword,
                hint = dto.hint,
                hasRecovery = dto.hasRecovery,
                emailUnconfirmedPattern = dto.emailUnconfirmedPattern,
                pendingResetDate = dto.pendingResetDate,
            )
        }
    }

    override suspend fun getTwoStepEmail(currentPassword: String): Outcome<String?> {
        when (val result = connected()) {
            is Outcome.Err -> return result
            is Outcome.Ok -> Unit
        }
        return core.rpc("account.getPasswordSettings failed") { handle ->
            core.native.getTwoStepEmail(handle, currentPassword)
        }
    }

    override suspend fun updateTwoStep(
        currentPassword: String?,
        newPassword: String?,
        hint: String,
        email: String?,
    ): Outcome<Unit> {
        when (val result = connected()) {
            is Outcome.Err -> return result
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("account.updatePasswordSettings failed") { handle ->
            core.native.updateTwoStep(handle, currentPassword, newPassword, hint, email)
        }
    }

    override suspend fun deleteAccount(reason: String, password: String?): Outcome<Unit> {
        when (val result = connected()) {
            is Outcome.Err -> return result
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("account.deleteAccount failed") { handle ->
            core.native.deleteAccount(handle, reason, password)
        }
    }

    override suspend fun getAccountTtlDays(): Outcome<Int> {
        when (val result = connected()) {
            is Outcome.Err -> return result
            is Outcome.Ok -> Unit
        }
        return core.rpc("account.getAccountTTL failed") { handle ->
            core.native.getAccountTtlDays(handle)
        }
    }

    override suspend fun setAccountTtlDays(days: Int): Outcome<Unit> {
        when (val result = connected()) {
            is Outcome.Err -> return result
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("account.setAccountTTL failed") { handle ->
            core.native.setAccountTtlDays(handle, days)
        }
    }

    override suspend fun sendChangePhoneCode(phone: String): Outcome<AuthState.AwaitingCode> {
        when (val result = connected()) {
            is Outcome.Err -> return result
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("account.sendChangePhoneCode failed") { handle ->
            val sent = core.native.sendChangePhoneCode(handle, phone)
            AuthState.AwaitingCode(
                phone = sent.phone,
                phoneCodeHash = sent.phoneCodeHash,
                codeType = sent.codeType,
                codeLength = sent.codeLength,
            )
        }
    }

    override suspend fun changePhone(
        phone: String,
        phoneCodeHash: String,
        phoneCode: String,
    ): Outcome<Unit> {
        when (val result = connected()) {
            is Outcome.Err -> return result
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("account.changePhone failed") { handle ->
            core.native.changePhone(handle, phone, phoneCodeHash, phoneCode)
        }
    }

    override suspend fun terminateOtherSessions(): Outcome<Unit> {
        when (val result = connected()) {
            is Outcome.Err -> return result
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("auth.resetAuthorizations failed") { handle ->
            core.native.terminateOtherSessions(handle)
        }
    }

    override suspend fun signUp(
        phone: String,
        phoneCodeHash: String,
        firstName: String,
        lastName: String,
    ): Outcome<AuthState.Authorized> {
        when (val result = core.connect()) {
            is Outcome.Err -> return result
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("auth.signUp failed") { handle ->
            val signedIn = core.native.signUp(handle, phone, phoneCodeHash, firstName, lastName)
            core.maybeStartUpdates(handle)
            AuthState.Authorized(
                AuthSession(userId = PeerId(signedIn.userId), dcId = signedIn.dcId),
            )
        }
    }

    override suspend fun getThemes(): Outcome<List<TelegramTheme>> {
        when (val result = connected()) {
            is Outcome.Err -> return result
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("account.getThemes failed") { handle ->
            core.native.getThemes(handle).map { it.toModel() }
        }
    }

    override suspend fun installTheme(id: Long, accessHash: Long, dark: Boolean): Outcome<Unit> {
        when (val result = connected()) {
            is Outcome.Err -> return result
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("account.installTheme failed") { handle ->
            core.native.installTheme(handle, id, accessHash, dark)
        }
    }

    override suspend fun saveTheme(id: Long, accessHash: Long, unsave: Boolean): Outcome<Unit> {
        when (val result = connected()) {
            is Outcome.Err -> return result
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("account.saveTheme failed") { handle ->
            core.native.saveTheme(handle, id, accessHash, unsave)
        }
    }

    override suspend fun createTheme(
        title: String,
        slug: String,
        accentColor: Int,
        dark: Boolean,
    ): Outcome<TelegramTheme> {
        when (val result = connected()) {
            is Outcome.Err -> return result
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("account.createTheme failed") { handle ->
            core.native.createTheme(handle, title, slug, accentColor, dark).toModel()
        }
    }

    override suspend fun getChatThemes(): Outcome<List<ChatThemeOption>> {
        when (val result = connected()) {
            is Outcome.Err -> return result
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("account.getChatThemes failed") { handle ->
            core.native.getChatThemes(handle).map { dto ->
                ChatThemeOption(
                    emoticon = dto.emoticon,
                    giftSlug = dto.giftSlug,
                    giftTitle = dto.giftTitle,
                )
            }
        }
    }

    override suspend fun setChatTheme(
        chatId: PeerId,
        emoticon: String?,
        giftSlug: String?,
    ): Outcome<Unit> {
        when (val result = connected()) {
            is Outcome.Err -> return result
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("messages.setChatTheme failed") { handle ->
            core.native.setChatTheme(handle, chatId.value, emoticon, giftSlug)
        }
    }

    override suspend fun setChatWallpaper(
        chatId: PeerId,
        wallpaperId: Long,
        accessHash: Long,
        forBoth: Boolean,
        revert: Boolean,
    ): Outcome<Unit> {
        when (val result = connected()) {
            is Outcome.Err -> return result
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("messages.setChatWallPaper failed") { handle ->
            core.native.setChatWallpaper(
                handle,
                chatId.value,
                wallpaperId,
                accessHash,
                forBoth,
                revert,
            )
        }
    }

    override suspend fun importHistory(chatId: PeerId, filePath: String): Outcome<String> {
        when (val result = connected()) {
            is Outcome.Err -> return result
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("messages.initHistoryImport failed") { handle ->
            core.native.importHistory(handle, chatId.value, filePath)
        }
    }
}

private fun uniffi.monogram_mtproto.ThemeDto.toModel() = TelegramTheme(
    id = id,
    accessHash = accessHash,
    slug = slug,
    title = title,
    emoticon = emoticon,
    installsCount = installsCount,
    creator = creator,
    isDefault = isDefault,
    forChat = forChat,
    accentColor = accentColor,
    dark = dark,
)
