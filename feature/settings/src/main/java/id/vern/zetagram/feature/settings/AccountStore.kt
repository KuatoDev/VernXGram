package id.vern.zetagram.feature.settings

import com.arkivanov.mvikotlin.core.store.Reducer
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.CoroutineExecutor
import java.io.File
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import id.vern.zetagram.core.common.AccountLocalSettings
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.ChatThemeOption
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.TelegramTheme
import id.vern.zetagram.core.models.TwoStepState
import id.vern.zetagram.core.models.Wallpaper
import id.vern.zetagram.network.bridge.DialogOffset
import id.vern.zetagram.network.bridge.MtprotoClient

interface AccountStore : Store<AccountStore.Intent, AccountStore.State, Nothing> {
    sealed interface Intent {
        data object Refresh : Intent

        data object RefreshThemes : Intent

        data class UpdateTwoStep(
            val currentPassword: String?,
            val newPassword: String?,
            val hint: String,
            val email: String?,
        ) : Intent

        data class LoadTwoStepEmail(val currentPassword: String) : Intent

        data class DeleteAccount(val reason: String, val password: String?) : Intent

        data class SetTtlDays(val days: Int) : Intent

        data class SendChangePhoneCode(val phone: String) : Intent

        data class ChangePhone(val phone: String, val code: String) : Intent

        data class InstallTheme(val theme: TelegramTheme) : Intent

        data class SaveTheme(val theme: TelegramTheme, val unsave: Boolean) : Intent

        data class CreateTheme(
            val title: String,
            val slug: String,
            val accentColor: Int,
            val dark: Boolean,
        ) : Intent

        data class SetChatTheme(
            val chatId: PeerId,
            val emoticon: String?,
            val giftSlug: String? = null,
        ) : Intent

        data class SetChatWallpaper(
            val chatId: PeerId,
            val wallpaper: Wallpaper?,
            val forBoth: Boolean,
        ) : Intent

        data class ImportHistory(val chatId: PeerId, val filePath: String) : Intent

        /** Show the primary (permanent) invite link; never creates one. */
        data class ExportInvite(val chatId: PeerId) : Intent

        /** Create a new invite link after explicit user confirmation. */
        data class CreateInviteConfirmed(val chatId: PeerId) : Intent

        data object ClearInvite : Intent

        data object ConsumeAppliedTheme : Intent

        data object ClearExport : Intent

        /** Local UI outcome (file write/read) surfaced like a store message. */
        data class LocalMessage(val key: String) : Intent

        data class LocalError(val text: String) : Intent

        /** Build a JSON export of the chat list plus one chat's history. */
        data class ExportData(val chatId: PeerId?) : Intent

        data object DismissMessage : Intent
    }

    data class State(
        val loading: Boolean = false,
        val twoStep: TwoStepState? = null,
        val twoStepEmail: String? = null,
        val ttlDays: Int? = null,
        val changePhoneHash: String? = null,
        val themes: List<TelegramTheme> = emptyList(),
        val chatThemes: List<ChatThemeOption> = emptyList(),
        val chats: List<Chat> = emptyList(),
        /** The last full chat-list load failed; [chats] may be missing entries. */
        val chatsIncomplete: Boolean = false,
        val message: String? = null,
        val error: String? = null,
        val accountDeleted: Boolean = false,
        val inviteLink: String? = null,
        /** No primary invite link exists; UI must confirm before creating. */
        val inviteNeedsCreate: PeerId? = null,
        val exportJson: String? = null,
        val exportTruncated: Boolean = false,
        /** Set only after the server confirms install/create (Outcome.Ok). */
        val appliedThemeDark: Boolean? = null,
        val appliedThemeAccent: Int? = null,
    )
}

internal class AccountStoreFactory(
    private val factory: StoreFactory,
    private val client: MtprotoClient,
) {
    fun create(): AccountStore =
        object :
            AccountStore,
            Store<AccountStore.Intent, AccountStore.State, Nothing> by factory.create(
                name = "AccountStore",
                initialState = AccountStore.State(),
                executorFactory = { Executor() },
                reducer = Reducer<AccountStore.State, AccountStore.State> { it },
            ) {}

    private inner class Executor :
        CoroutineExecutor<
            AccountStore.Intent,
            Nothing,
            AccountStore.State,
            AccountStore.State,
            Nothing,
            >() {
        private val mutex = Mutex()

        override fun executeIntent(intent: AccountStore.Intent) {
            when (intent) {
                AccountStore.Intent.DismissMessage ->
                    dispatch(state().copy(message = null, error = null))
                AccountStore.Intent.ClearInvite ->
                    dispatch(state().copy(inviteLink = null, inviteNeedsCreate = null))
                AccountStore.Intent.ConsumeAppliedTheme ->
                    dispatch(
                        state().copy(appliedThemeDark = null, appliedThemeAccent = null),
                    )
                AccountStore.Intent.ClearExport ->
                    dispatch(state().copy(exportJson = null, exportTruncated = false))
                is AccountStore.Intent.LocalMessage ->
                    dispatch(state().copy(message = intent.key, error = null))
                is AccountStore.Intent.LocalError ->
                    dispatch(state().copy(error = intent.text, message = null))
                else -> Unit
            }
            if (intent == AccountStore.Intent.DismissMessage ||
                intent == AccountStore.Intent.ClearInvite ||
                intent == AccountStore.Intent.ConsumeAppliedTheme ||
                intent == AccountStore.Intent.ClearExport ||
                intent is AccountStore.Intent.LocalMessage ||
                intent is AccountStore.Intent.LocalError
            ) {
                return
            }
            scope.launch {
                mutex.withLock {
                    dispatch(state().copy(loading = true, error = null))
                    when (intent) {
                        AccountStore.Intent.Refresh -> refresh()
                        AccountStore.Intent.RefreshThemes -> refreshThemes()
                        is AccountStore.Intent.UpdateTwoStep ->
                            when (
                                val result = client.updateTwoStep(
                                    intent.currentPassword,
                                    intent.newPassword,
                                    intent.hint,
                                    intent.email,
                                )
                            ) {
                                is Outcome.Ok -> {
                                    dispatch(state().copy(message = "two_step_updated"))
                                    refresh()
                                }
                                is Outcome.Err -> failure(result)
                            }
                        is AccountStore.Intent.LoadTwoStepEmail ->
                            when (val result = client.getTwoStepEmail(intent.currentPassword)) {
                                is Outcome.Ok ->
                                    dispatch(state().copy(twoStepEmail = result.value))
                                is Outcome.Err -> failure(result)
                            }
                        is AccountStore.Intent.DeleteAccount ->
                            when (
                                val result =
                                    client.deleteAccount(intent.reason, intent.password)
                            ) {
                                is Outcome.Ok ->
                                    dispatch(
                                        state().copy(
                                            accountDeleted = true,
                                            message = "account_deleted",
                                        ),
                                    )
                                is Outcome.Err -> failure(result)
                            }
                        is AccountStore.Intent.SetTtlDays ->
                            when (val result = client.setAccountTtlDays(intent.days)) {
                                is Outcome.Ok ->
                                    dispatch(
                                        state().copy(
                                            ttlDays = intent.days,
                                            message = "ttl_updated",
                                        ),
                                    )
                                is Outcome.Err -> failure(result)
                            }
                        is AccountStore.Intent.SendChangePhoneCode ->
                            when (val result = client.sendChangePhoneCode(intent.phone)) {
                                is Outcome.Ok ->
                                    dispatch(
                                        state().copy(
                                            changePhoneHash = result.value.phoneCodeHash,
                                            message = "change_phone_code_sent",
                                        ),
                                    )
                                is Outcome.Err -> failure(result)
                            }
                        is AccountStore.Intent.ChangePhone -> {
                            val hash = state().changePhoneHash
                            if (hash == null) {
                                dispatch(state().copy(error = "change_phone_code_missing"))
                            } else {
                                when (
                                    val result =
                                        client.changePhone(intent.phone, hash, intent.code)
                                ) {
                                    is Outcome.Ok ->
                                        dispatch(
                                            state().copy(
                                                changePhoneHash = null,
                                                message = "phone_changed",
                                            ),
                                        )
                                    is Outcome.Err -> failure(result)
                                }
                            }
                        }
                        is AccountStore.Intent.InstallTheme ->
                            when (
                                val result = client.installTheme(
                                    intent.theme.id,
                                    intent.theme.accessHash,
                                    intent.theme.dark,
                                )
                            ) {
                                is Outcome.Ok ->
                                    dispatch(
                                        state().copy(
                                            message = "theme_installed",
                                            appliedThemeDark = intent.theme.dark,
                                            appliedThemeAccent = intent.theme.accentColor,
                                        ),
                                    )
                                is Outcome.Err -> failure(result)
                            }
                        is AccountStore.Intent.SaveTheme ->
                            when (
                                val result = client.saveTheme(
                                    intent.theme.id,
                                    intent.theme.accessHash,
                                    intent.unsave,
                                )
                            ) {
                                is Outcome.Ok -> {
                                    // The server catalog carries no saved flag,
                                    // so the bookmark is a device-local mirror
                                    // flipped only after the server confirms.
                                    AccountLocalSettings.setThemeSaved(
                                        intent.theme.id,
                                        saved = !intent.unsave,
                                    )
                                    dispatch(
                                        state().copy(
                                            message = if (intent.unsave) {
                                                "theme_unsaved"
                                            } else {
                                                "theme_saved"
                                            },
                                        ),
                                    )
                                }
                                is Outcome.Err -> failure(result)
                            }
                        is AccountStore.Intent.CreateTheme ->
                            when (
                                val result = client.createTheme(
                                    intent.title,
                                    intent.slug,
                                    intent.accentColor,
                                    intent.dark,
                                )
                            ) {
                                is Outcome.Ok -> {
                                    val created = result.value
                                    dispatch(
                                        state().copy(
                                            themes = listOf(created) + state().themes,
                                            message = "theme_created",
                                        ),
                                    )
                                    when (
                                        val installed = client.installTheme(
                                            created.id,
                                            created.accessHash,
                                            created.dark,
                                        )
                                    ) {
                                        is Outcome.Ok -> dispatch(
                                            state().copy(
                                                appliedThemeDark = created.dark,
                                                appliedThemeAccent =
                                                    created.accentColor ?: intent.accentColor,
                                            ),
                                        )
                                        is Outcome.Err -> failure(installed)
                                    }
                                }
                                is Outcome.Err -> failure(result)
                            }
                        is AccountStore.Intent.SetChatTheme ->
                            when (
                                val result =
                                    client.setChatTheme(
                                        intent.chatId,
                                        intent.emoticon,
                                        intent.giftSlug,
                                    )
                            ) {
                                is Outcome.Ok ->
                                    dispatch(state().copy(message = "chat_theme_set"))
                                is Outcome.Err -> failure(result)
                            }
                        is AccountStore.Intent.SetChatWallpaper ->
                            when (
                                val result = client.setChatWallpaper(
                                    intent.chatId,
                                    intent.wallpaper?.id ?: 0L,
                                    intent.wallpaper?.accessHash ?: 0L,
                                    intent.forBoth,
                                    revert = intent.wallpaper == null,
                                )
                            ) {
                                is Outcome.Ok ->
                                    dispatch(state().copy(message = "chat_wallpaper_set"))
                                is Outcome.Err -> failure(result)
                            }
                        is AccountStore.Intent.ImportHistory -> {
                            try {
                                when (
                                    val result =
                                        client.importHistory(intent.chatId, intent.filePath)
                                ) {
                                    is Outcome.Ok ->
                                        dispatch(state().copy(message = "history_imported"))
                                    is Outcome.Err -> failure(result)
                                }
                            } finally {
                                // The staged copy never outlives the import:
                                // success, failure and cancellation all clean up.
                                withContext(NonCancellable) {
                                    File(intent.filePath).delete()
                                }
                            }
                        }
                        is AccountStore.Intent.ExportInvite -> {
                            dispatch(
                                state().copy(inviteLink = null, inviteNeedsCreate = null),
                            )
                            exportInvite(intent.chatId)
                        }
                        is AccountStore.Intent.CreateInviteConfirmed ->
                            when (
                                val result = client.exportChatInvite(
                                    intent.chatId,
                                    null,
                                    null,
                                    null,
                                    false,
                                )
                            ) {
                                is Outcome.Ok -> dispatch(
                                    state().copy(
                                        inviteLink = result.value.link,
                                        inviteNeedsCreate = null,
                                    ),
                                )
                                is Outcome.Err -> failure(result)
                            }
                        is AccountStore.Intent.ExportData -> exportData(intent.chatId)
                        AccountStore.Intent.DismissMessage,
                        AccountStore.Intent.ClearInvite,
                        AccountStore.Intent.ConsumeAppliedTheme,
                        AccountStore.Intent.ClearExport,
                        is AccountStore.Intent.LocalMessage,
                        is AccountStore.Intent.LocalError -> Unit
                    }
                    dispatch(state().copy(loading = false))
                }
            }
        }

        private suspend fun refresh() {
            when (val result = client.getTwoStepState()) {
                is Outcome.Ok -> dispatch(state().copy(twoStep = result.value))
                is Outcome.Err -> failure(result)
            }
            when (val result = client.getAccountTtlDays()) {
                is Outcome.Ok -> dispatch(state().copy(ttlDays = result.value))
                is Outcome.Err -> failure(result)
            }
            loadChats()
        }

        private suspend fun refreshThemes() {
            when (val result = client.getThemes()) {
                is Outcome.Ok -> dispatch(state().copy(themes = result.value))
                is Outcome.Err -> failure(result)
            }
            when (val result = client.getChatThemes()) {
                is Outcome.Ok -> dispatch(state().copy(chatThemes = result.value))
                is Outcome.Err -> failure(result)
            }
            if (state().chats.isEmpty()) {
                loadChats()
            }
        }

        private suspend fun loadChats() {
            when (val result = loadAllChats()) {
                is Outcome.Ok ->
                    dispatch(
                        state().copy(chats = result.value, chatsIncomplete = false),
                    )
                is Outcome.Err -> {
                    dispatch(state().copy(chatsIncomplete = true))
                    failure(result)
                }
            }
        }

        /**
         * Every page of the main dialog list, not just the first one: the
         * pickers and the export must reach chats past the first page, and
         * an incomplete scan is a named FAILED instead of a silently
         * truncated list. A slice page without a cursor, or a repeated
         * cursor, can never prove completeness.
         */
        private suspend fun loadAllChats(): Outcome<List<Chat>> {
            val rows = LinkedHashMap<PeerId, Chat>()
            var offset = DialogOffset(0, 0, 0L)
            val seen = mutableSetOf(offset)
            while (true) {
                val page = when (
                    val result = client.loadDialogCatalogPage(
                        0,
                        offset.date,
                        offset.id,
                        offset.peerId,
                    )
                ) {
                    is Outcome.Ok -> result.value
                    is Outcome.Err -> return result
                }
                for (chat in page.chats) {
                    if (chat.id !in rows) rows[chat.id] = chat
                }
                if (page.terminal == true) break
                val next = page.nextOffset ?: return Outcome.Err(
                    "FAILED: chat list incomplete " +
                        "(${rows.size} chats loaded, no cursor for the rest)",
                )
                if (!seen.add(next)) {
                    return Outcome.Err(
                        "FAILED: chat list incomplete " +
                            "(${rows.size} chats loaded, repeated cursor)",
                    )
                }
                offset = next
            }
            return Outcome.Ok(rows.values.toList())
        }

        /**
         * Pages through every exported invite link before deciding none is
         * primary; an incomplete scan is a named FAILED, never a false
         * "no primary link" that would create a duplicate.
         */
        private suspend fun exportInvite(chatId: PeerId) {
            val seen = mutableSetOf<String>()
            var offsetDate: Int? = null
            var offsetLink: String? = null
            var total = Int.MAX_VALUE
            while (seen.size < total) {
                val page = when (
                    val result = client.getChatInvites(
                        chatId,
                        revoked = false,
                        offsetDate = offsetDate,
                        offsetLink = offsetLink,
                        limit = 50,
                    )
                ) {
                    is Outcome.Ok -> result.value
                    is Outcome.Err -> {
                        failure(result)
                        return
                    }
                }
                total = page.count
                val primary = page.invites.firstOrNull {
                    it.permanent && !it.revoked && it.link.isNotBlank()
                }
                if (primary != null) {
                    dispatch(state().copy(inviteLink = primary.link))
                    return
                }
                val fresh = page.invites.filter { seen.add(it.link) }
                if (fresh.isEmpty()) break
                val last = page.invites.last()
                if (last.date == offsetDate && last.link == offsetLink) break
                offsetDate = last.date
                offsetLink = last.link
            }
            if (seen.size < total) {
                dispatch(
                    state().copy(
                        error = "FAILED: invite link scan incomplete " +
                            "(${seen.size} of $total checked)",
                    ),
                )
            } else {
                dispatch(state().copy(inviteNeedsCreate = chatId))
            }
        }

        private suspend fun exportData(chatId: PeerId?) {
            // The exported chat list is loaded complete at export time; a
            // partial list fails the export instead of shipping silently.
            val chats = when (val result = loadAllChats()) {
                is Outcome.Ok -> result.value
                is Outcome.Err -> {
                    dispatch(state().copy(chatsIncomplete = true))
                    failure(result)
                    return
                }
            }
            dispatch(state().copy(chats = chats, chatsIncomplete = false))
            val json = StringBuilder()
            json.append("{\"chats\":[")
            chats.forEachIndexed { index, chat ->
                if (index > 0) json.append(',')
                json.append("{\"id\":").append(chat.id.value)
                    .append(",\"title\":").append(jsonString(chat.title))
                    .append(",\"group\":").append(chat.isGroup)
                    .append(",\"channel\":").append(chat.isChannel)
                    .append('}')
            }
            json.append(']')
            var truncated = false
            if (chatId != null) {
                // Paging semantics (vendor dialogs/history.rs): the request
                // passes offset_id/add_offset straight to messages.getHistory;
                // nextOffsetId is the oldest raw id of the page and the next
                // page starts strictly older than it. Dedup by id anyway so
                // a boundary repeat can never duplicate a message, and use
                // rawCount so filtered service rows do not end the scan.
                val messages = mutableListOf<id.vern.zetagram.core.models.Message>()
                val seenIds = mutableSetOf<Int>()
                var offsetId = 0
                var exhausted = false
                while (messages.size < 1000 && !exhausted) {
                    val page = when (
                        val result = client.getOlderHistoryPage(chatId, 100, offsetId)
                    ) {
                        is Outcome.Ok -> result.value
                        is Outcome.Err -> {
                            failure(result)
                            return
                        }
                    }
                    if (page.rawCount == 0) {
                        exhausted = true
                        break
                    }
                    for (message in page.messages) {
                        if (seenIds.add(message.id.id)) messages += message
                    }
                    val next = page.nextOffsetId
                    if (next == null || next <= 0 || (offsetId != 0 && next >= offsetId)) {
                        exhausted = true
                    } else {
                        offsetId = next
                        if (page.rawCount < 100) exhausted = true
                    }
                }
                if (messages.size > 1000) {
                    // More arrived in the last page than the export keeps.
                    truncated = true
                    while (messages.size > 1000) messages.removeAt(messages.lastIndex)
                } else if (messages.size == 1000 && !exhausted) {
                    // Exactly at the limit: truncated only if a further
                    // message actually exists beyond the boundary.
                    when (val probe = client.getOlderHistoryPage(chatId, 1, offsetId)) {
                        is Outcome.Ok -> truncated = probe.value.rawCount > 0
                        is Outcome.Err -> {
                            failure(probe)
                            return
                        }
                    }
                }
                json.append(",\"chat_id\":").append(chatId.value)
                    .append(",\"messages\":[")
                messages.asReversed().forEachIndexed { index, message ->
                    if (index > 0) json.append(',')
                    json.append("{\"id\":").append(message.id.id)
                        .append(",\"date\":").append(message.date)
                        .append(",\"outgoing\":").append(message.outgoing)
                        .append(",\"text\":").append(jsonString(message.text.orEmpty()))
                        .append(",\"media_kind\":")
                        .append(jsonString(message.mediaKind.orEmpty()))
                        .append('}')
                }
                json.append(']')
            }
            json.append(",\"truncated\":").append(truncated)
                .append(",\"message_limit\":1000}")
            // No success message here: the UI reports it after the file
            // write actually succeeds.
            dispatch(
                state().copy(exportJson = json.toString(), exportTruncated = truncated),
            )
        }

        private fun jsonString(value: String): String = buildString {
            append('"')
            for (char in value) {
                when (char) {
                    '"' -> append("\\\"")
                    '\\' -> append("\\\\")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> if (char < ' ') {
                        append("\\u%04x".format(char.code))
                    } else {
                        append(char)
                    }
                }
            }
            append('"')
        }

        private fun failure(result: Outcome.Err) {
            dispatch(state().copy(error = result.message))
        }
    }
}
