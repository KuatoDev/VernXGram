package id.vern.zetagram.network.bridge.chat

import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.FolderTags
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.ReportFlow
import id.vern.zetagram.core.models.ReportReasonKind
import id.vern.zetagram.core.models.SavedTagMessage
import id.vern.zetagram.core.models.SavedTag
import id.vern.zetagram.core.models.SuggestedFolder
import id.vern.zetagram.network.bridge.session.SessionCore

interface ChatListOps {
    suspend fun reportChat(
        chatId: PeerId,
        reason: ReportReasonKind,
        message: String = "",
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun reportMessage(
        chatId: PeerId,
        messageId: Int,
        option: ByteArray,
        message: String,
    ): Outcome<ReportFlow> = Outcome.Err("unsupported")

    suspend fun getSavedTags(): Outcome<List<SavedTag>> = Outcome.Err("unsupported")

    suspend fun updateSavedTag(
        tag: SavedTag,
        title: String?,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun searchSavedTagMessages(
        tag: SavedTag,
        offsetId: Int = 0,
    ): Outcome<List<SavedTagMessage>> = Outcome.Err("unsupported")

    suspend fun getInviteText(): Outcome<String> = Outcome.Err("unsupported")

    suspend fun getFolderTags(): Outcome<FolderTags> = Outcome.Err("unsupported")

    suspend fun setFolderTagsEnabled(enabled: Boolean): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun setFolderColor(folderId: Int, color: Int?): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun getSuggestedFolders(): Outcome<List<SuggestedFolder>> =
        Outcome.Err("unsupported")

    suspend fun addSuggestedFolder(title: String): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun getHistoryTtl(chatId: PeerId): Outcome<Int> =
        Outcome.Err("unsupported")

    suspend fun setFolderMembership(
        folderId: Int,
        chatId: PeerId,
        included: Boolean,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun setHistoryTtl(chatId: PeerId, periodSeconds: Int): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun setChatWallpaper(
        chatId: PeerId,
        wallpaperId: Long,
        accessHash: Long,
        forBoth: Boolean,
        blur: Boolean = false,
        intensity: Int? = null,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun sendQuotedReply(
        targetChatId: PeerId,
        sourceChatId: PeerId,
        sourceMessageId: Int,
        quoteText: String,
        text: String,
    ): Outcome<Unit> = Outcome.Err("unsupported")
}

internal class ChatListApi(
    private val core: SessionCore,
) : ChatListOps {
    override suspend fun reportChat(
        chatId: PeerId,
        reason: ReportReasonKind,
        message: String,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("account.reportPeer failed") { handle ->
            core.native.reportChat(handle, chatId.value, reason.wire, message)
        }
    }

    override suspend fun reportMessage(
        chatId: PeerId,
        messageId: Int,
        option: ByteArray,
        message: String,
    ): Outcome<ReportFlow> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("messages.report failed") { handle ->
            val dto = core.native.reportMessage(handle, chatId.value, messageId, option, message)
            when (dto.kind) {
                "choose_option" -> ReportFlow.ChooseOption(
                    title = dto.title,
                    options = dto.options.map {
                        ReportFlow.ChooseOption.Option(it.text, it.option)
                    },
                )
                "add_comment" -> ReportFlow.AddComment(dto.commentOption, dto.commentOptional)
                "reported" -> ReportFlow.Reported
                else -> throw IllegalStateException("report result not recognized: ${dto.kind}")
            }
        }
    }

    override suspend fun getSavedTags(): Outcome<List<SavedTag>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("messages.getSavedReactionTags failed") { handle ->
            core.native.getSavedReactionTags(handle).map { dto ->
                SavedTag(
                    emoticon = dto.emoticon,
                    documentId = dto.documentId,
                    title = dto.title,
                    count = dto.count,
                )
            }
        }
    }

    override suspend fun updateSavedTag(
        tag: SavedTag,
        title: String?,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("messages.updateSavedReactionTag failed") { handle ->
            core.native.updateSavedReactionTag(handle, tag.emoticon, tag.documentId, title)
        }
    }

    override suspend fun searchSavedTagMessages(
        tag: SavedTag,
        offsetId: Int,
    ): Outcome<List<SavedTagMessage>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("messages.search saved_reaction failed") { handle ->
            core.native.searchSavedTagMessages(handle, tag.emoticon, tag.documentId, offsetId)
                .map { SavedTagMessage(it.id, it.text, it.date) }
        }
    }

    override suspend fun getHistoryTtl(chatId: PeerId): Outcome<Int> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("messages.getPeerDialogs ttl failed") { handle ->
            core.native.getHistoryTtl(handle, chatId.value)
        }
    }

    override suspend fun setFolderMembership(
        folderId: Int,
        chatId: PeerId,
        included: Boolean,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("messages.updateDialogFilter membership failed") { handle ->
            core.native.updateFolderMembership(handle, folderId, chatId.value, included)
            core.invalidateFolders()
            Unit
        }
    }

    override suspend fun getInviteText(): Outcome<String> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("help.getInviteText failed") { handle ->
            core.native.getInviteText(handle)
        }
    }

    override suspend fun getFolderTags(): Outcome<FolderTags> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("messages.getDialogFilters failed") { handle ->
            val dto = core.native.getFolderTags(handle)
            FolderTags(
                tagsEnabled = dto.tagsEnabled,
                colors = dto.colors.associate { it.folderId to it.color },
            )
        }
    }

    override suspend fun setFolderTagsEnabled(enabled: Boolean): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("messages.toggleDialogFilterTags failed") { handle ->
            core.native.setFolderTagsEnabled(handle, enabled)
            core.invalidateFolders()
            Unit
        }
    }

    override suspend fun setFolderColor(folderId: Int, color: Int?): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("messages.updateDialogFilter color failed") { handle ->
            core.native.setFolderColor(handle, folderId, color)
            core.invalidateFolders()
            Unit
        }
    }

    override suspend fun getSuggestedFolders(): Outcome<List<SuggestedFolder>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("messages.getSuggestedDialogFilters failed") { handle ->
            core.native.getSuggestedFolders(handle).map { dto ->
                SuggestedFolder(title = dto.title, description = dto.description)
            }
        }
    }

    override suspend fun addSuggestedFolder(title: String): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("messages.updateDialogFilter suggested failed") { handle ->
            core.native.addSuggestedFolder(handle, title)
            core.invalidateFolders()
            Unit
        }
    }

    override suspend fun setHistoryTtl(chatId: PeerId, periodSeconds: Int): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("messages.setHistoryTTL failed") { handle ->
            core.native.setHistoryTtl(handle, chatId.value, periodSeconds)
        }
    }

    override suspend fun setChatWallpaper(
        chatId: PeerId,
        wallpaperId: Long,
        accessHash: Long,
        forBoth: Boolean,
        blur: Boolean,
        intensity: Int?,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("messages.setChatWallPaper failed") { handle ->
            core.native.setChatWallpaper(
                handle,
                chatId.value,
                wallpaperId,
                accessHash,
                forBoth,
                blur,
                intensity,
            )
        }
    }

    override suspend fun sendQuotedReply(
        targetChatId: PeerId,
        sourceChatId: PeerId,
        sourceMessageId: Int,
        quoteText: String,
        text: String,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("messages.sendMessage quoted reply failed") { handle ->
            core.native.sendQuotedReply(
                handle,
                targetChatId.value,
                sourceChatId.value,
                sourceMessageId,
                quoteText,
                text,
                kotlin.random.Random.nextLong(),
            )
        }
    }
}
