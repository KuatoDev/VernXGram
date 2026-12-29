package id.vern.zetagram.network.bridge.chat

import kotlinx.coroutines.delay
import id.vern.zetagram.core.common.AppLog
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.ArchiveSettings
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.ChatInviteImporter
import id.vern.zetagram.core.models.ChatInviteImportersPage
import id.vern.zetagram.core.models.ChatInviteLink
import id.vern.zetagram.core.models.ChatInvitesPage
import id.vern.zetagram.core.models.InvitePreview
import id.vern.zetagram.core.models.ChatActionKind
import id.vern.zetagram.core.models.Folder
import id.vern.zetagram.core.models.ForumTopicsPage
import id.vern.zetagram.core.models.NotifySettings
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.SavedDialog
import id.vern.zetagram.core.models.SavedDialogsPage
import id.vern.zetagram.core.models.SharedFolderChat
import id.vern.zetagram.core.models.SharedFolderInvite
import id.vern.zetagram.core.models.SharedFolderInvites
import id.vern.zetagram.core.models.SharedFolderPreview
import id.vern.zetagram.core.models.SharedFolderRights
import id.vern.zetagram.mtproto.MtprotoNative
import id.vern.zetagram.network.bridge.DialogOffset
import id.vern.zetagram.network.bridge.DialogPage
import id.vern.zetagram.network.bridge.MtprotoUpdate
import id.vern.zetagram.network.bridge.session.DispatchClass
import id.vern.zetagram.network.bridge.message.toModel
import id.vern.zetagram.network.bridge.notify.toModel
import id.vern.zetagram.network.bridge.session.SessionCore
import uniffi.monogram_mtproto.ArchiveSettingsDto
import uniffi.monogram_mtproto.ChatDto
import uniffi.monogram_mtproto.ChatInviteImporterDto
import uniffi.monogram_mtproto.ChatInviteImportersPageDto
import uniffi.monogram_mtproto.ChatInviteLinkDto
import uniffi.monogram_mtproto.ChatInvitesPageDto
import uniffi.monogram_mtproto.InvitePreviewDto
import uniffi.monogram_mtproto.DialogsPageDto

internal class ChatApi(
    private val core: SessionCore,
) : ChatOps {
    override suspend fun getChats(): Outcome<List<Chat>> = getChatsPage().chatsOnly()

    override suspend fun getChatsPage(): Outcome<DialogPage> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcResult("getChats failed") {
            var page = sharedChats(idle = false)
            while (page == null) page = sharedChats(idle = false)
            page
        }
    }

    internal suspend fun getChatsIfIdle(): List<Chat>? {
        if (core.dialogRetryDelayMs() > 0L) return null
        when (core.ensureConnected()) {
            is Outcome.Err -> return null
            is Outcome.Ok -> Unit
        }
        return sharedChats(idle = true)?.chats
    }

    internal suspend fun getChatsInBackground(): List<Chat>? {
        if (core.dialogRetryDelayMs() > 0L) return null
        when (core.ensureConnected()) {
            is Outcome.Err -> return null
            is Outcome.Ok -> Unit
        }
        return sharedChats(idle = false, background = true)?.chats
    }

    private suspend fun sharedChats(
        idle: Boolean,
        background: Boolean = false,
    ): DialogPage? =
        core.coalesce("getChats:${core.dialogSnapshotGeneration.get()}") {
            if (!idle) awaitDialogDeadline()
            core.readDialogs(idle = idle, background = background, block = ::fetchChats)
        }

    private fun fetchChats(handle: Long): DialogPage =
        fetchDialogPage({ core.native.getChatsPage(handle) }, { core.native.getChats(handle) })

    private fun fetchDialogPage(
        fetch: () -> DialogsPageDto,
        legacy: () -> List<ChatDto>,
    ): DialogPage {
        val page =
            try {
                fetch()
            } catch (e: UnsupportedOperationException) {
                if (core.native is MtprotoNative.UniFfi) throw e
                // Stub-backed fakes may implement only the original list methods.
                return DialogPage(legacy().toChatModels(), nextOffset = null)
            }
        return DialogPage(
            page.chats.toChatModels(),
            page.nextCursor?.let { DialogOffset(it.offsetDate, it.offsetId, it.offsetPeerId) },
            terminal = !page.isSlice,
            archiveUnreadChats = page.archiveUnreadChats,
        )
    }

    private suspend fun awaitDialogDeadline() {
        while (true) {
            val remaining = core.dialogRetryDelayMs()
            if (remaining == 0L) return
            delay(remaining)
        }
    }

    override suspend fun getFolders(): Outcome<List<Folder>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcResult("getFolders failed") {
            var folders = core.readFolders()
            while (folders == null) folders = core.readFolders()
            folders.map { it.toModel() }
        }
    }

    override suspend fun getFolderDialogs(ids: List<PeerId>): Outcome<List<Chat>> {
        if (ids.isEmpty()) return Outcome.Ok(emptyList())
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getFolderDialogs failed") { handle ->
            core.native.getFolderDialogs(handle, ids.map(PeerId::value)).toChatModels()
        }
    }

    override suspend fun updateFolder(folder: Folder): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("updateFolder failed") { activeHandle ->
            val preserved = core.native.getFolderFields(activeHandle, folder.id)
            try {
                core.native.updateFolder(activeHandle, folder.toDto())
                if (preserved.exists) {
                    core.native.restoreFolderFields(
                        activeHandle,
                        folder.id,
                        preserved.color,
                        preserved.emoticon,
                        preserved.titleNoanimate,
                    )
                }
            } finally {
                core.invalidateFolders()
            }
            Unit
        }
    }

    override suspend fun deleteFolder(id: Int): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("deleteFolder failed") { activeHandle ->
            core.native.deleteFolder(activeHandle, id)
            core.invalidateFolders()
            Unit
        }
    }

    override suspend fun updateFolderOrder(order: List<Int>): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("updateFolderOrder failed") { activeHandle ->
            core.native.updateFolderOrder(activeHandle, order)
            core.invalidateFolders()
            Unit
        }
    }

    override suspend fun exportSharedFolderInvite(
        filterId: Int,
        title: String,
        chatIds: List<PeerId>,
    ): Outcome<SharedFolderInvite> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("exportSharedFolderInvite failed") { activeHandle ->
            val invite = core.native.exportSharedFolderInvite(
                activeHandle,
                filterId,
                title,
                chatIds.map(PeerId::value),
            ).toModel()
            // Exporting turns the folder into a shared folder server-side.
            core.invalidateFolders()
            invite
        }
    }

    override suspend fun editSharedFolderInvite(
        filterId: Int,
        slug: String,
        title: String?,
        chatIds: List<PeerId>?,
    ): Outcome<SharedFolderInvite> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("editSharedFolderInvite failed") { activeHandle ->
            core.native.editSharedFolderInvite(
                activeHandle,
                filterId,
                slug,
                title,
                chatIds?.map(PeerId::value),
            ).toModel()
        }
    }

    override suspend fun deleteSharedFolderInvite(
        filterId: Int,
        slug: String,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("deleteSharedFolderInvite failed") { activeHandle ->
            core.native.deleteSharedFolderInvite(activeHandle, filterId, slug)
        }
    }

    override suspend fun getSharedFolderInvites(
        filterId: Int,
    ): Outcome<SharedFolderInvites> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getSharedFolderInvites failed") { activeHandle ->
            core.native.getSharedFolderInvites(activeHandle, filterId).toModel()
        }
    }

    override suspend fun checkSharedFolderInvite(
        slug: String,
    ): Outcome<SharedFolderPreview> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("checkSharedFolderInvite failed") { activeHandle ->
            core.native.checkSharedFolderInvite(activeHandle, slug).toModel()
        }
    }

    override suspend fun joinSharedFolderInvite(
        slug: String,
        chatIds: List<PeerId>,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("joinSharedFolderInvite failed") { activeHandle ->
            core.native.joinSharedFolderInvite(activeHandle, slug, chatIds.map(PeerId::value))
            core.invalidateFolders()
            Unit
        }
    }

    override suspend fun getSharedFolderUpdates(
        filterId: Int,
    ): Outcome<List<SharedFolderChat>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getSharedFolderUpdates failed") { activeHandle ->
            core.native.getSharedFolderUpdates(activeHandle, filterId).chats.map { it.toModel() }
        }
    }

    override suspend fun joinSharedFolderUpdates(
        filterId: Int,
        chatIds: List<PeerId>,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("joinSharedFolderUpdates failed") { activeHandle ->
            core.native.joinSharedFolderUpdates(
                activeHandle,
                filterId,
                chatIds.map(PeerId::value),
            )
            core.invalidateFolders()
            Unit
        }
    }

    override suspend fun hideSharedFolderUpdates(filterId: Int): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("hideSharedFolderUpdates failed") { activeHandle ->
            core.native.hideSharedFolderUpdates(activeHandle, filterId)
        }
    }

    override suspend fun getSharedFolderLeaveSuggestions(
        filterId: Int,
    ): Outcome<List<SharedFolderChat>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getSharedFolderLeaveSuggestions failed") { activeHandle ->
            core.native.getSharedFolderLeaveSuggestions(activeHandle, filterId)
                .map { it.toModel() }
        }
    }

    override suspend fun leaveSharedFolder(
        filterId: Int,
        chatIds: List<PeerId>,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("leaveSharedFolder failed") { activeHandle ->
            core.native.leaveSharedFolder(activeHandle, filterId, chatIds.map(PeerId::value))
            core.invalidateFolders()
            Unit
        }
    }

    override suspend fun getSharedFolderRights(
        filterId: Int,
    ): Outcome<SharedFolderRights> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getSharedFolderRights failed") { activeHandle ->
            core.native.getSharedFolderRights(activeHandle, filterId).toModel()
        }
    }

    override suspend fun setChatArchived(
        chatId: PeerId,
        archived: Boolean,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("setChatArchived failed") { activeHandle ->
            core.native.archiveChat(activeHandle, chatId.value, archived)
        }
    }

    override suspend fun deleteChat(
        chatId: PeerId,
        maxId: Int,
        revoke: Boolean,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("deleteChat failed") { activeHandle ->
            core.native.deleteDialog(activeHandle, chatId.value, maxId, revoke)
        }
    }

    override suspend fun leaveChat(chatId: PeerId): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("leaveChat failed") { activeHandle ->
            core.native.leaveChat(activeHandle, chatId.value)
        }
    }

    override suspend fun getArchiveSettings(): Outcome<ArchiveSettings> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getArchiveSettings failed") { activeHandle ->
            core.native.getArchiveSettings(activeHandle).toModel()
        }
    }

    override suspend fun setArchiveSettings(settings: ArchiveSettings): Outcome<ArchiveSettings> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("setArchiveSettings failed") { activeHandle ->
            core.native.setArchiveSettings(activeHandle, settings.toDto()).toModel()
        }
    }

    override suspend fun getArchiveUnreadChats(): Outcome<Int?> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getArchiveUnreadChats failed") { activeHandle ->
            core.native.getArchiveUnreadChats(activeHandle)
        }
    }

    override suspend fun getSavedDialogs(
        offsetDate: Int,
        offsetId: Int,
        offsetPeerId: Long,
        limit: Int,
    ): Outcome<SavedDialogsPage> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("messages.getSavedDialogs failed") { activeHandle ->
            val page = core.native.getSavedDialogs(
                activeHandle, offsetDate, offsetId, offsetPeerId, limit,
            )
            SavedDialogsPage(
                count = page.count,
                dialogs = page.dialogs.map { dialog ->
                    SavedDialog(
                        peerId = PeerId(dialog.peerId),
                        title = dialog.title,
                        pinned = dialog.pinned,
                        topMessage = dialog.topMessage,
                        topMessageDate = dialog.topMessageDate,
                        unreadCount = dialog.unreadCount,
                        lastMessagePreview = dialog.lastMessagePreview,
                        avatarCacheKey = dialog.avatarCacheKey,
                    )
                },
                hasNext = page.hasNext,
                nextOffsetDate = page.nextOffsetDate,
                nextOffsetId = page.nextOffsetId,
                nextOffsetPeerId = page.nextOffsetPeerId,
                notModified = page.notModified,
            )
        }
    }

    override suspend fun getSavedHistory(
        peerId: PeerId,
        limit: Int,
        offsetId: Int,
    ): Outcome<List<Message>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("messages.getSavedHistory failed") { activeHandle ->
            core.native.getSavedHistory(activeHandle, peerId.value, limit, offsetId)
                .messages.map { it.toModel() }
        }
    }

    override suspend fun toggleSavedDialogPin(
        peerId: PeerId,
        pinned: Boolean,
    ): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("messages.toggleSavedDialogPin failed") { activeHandle ->
            core.native.toggleSavedDialogPin(activeHandle, peerId.value, pinned)
        }
    }

    override suspend fun reorderPinnedSavedDialogs(
        peerIds: List<PeerId>,
    ): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("messages.reorderPinnedSavedDialogs failed") { activeHandle ->
            core.native.reorderPinnedSavedDialogs(activeHandle, peerIds.map { it.value })
        }
    }

    override suspend fun deleteSavedHistory(peerId: PeerId): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("messages.deleteSavedHistory failed") { activeHandle ->
            core.native.deleteSavedHistory(activeHandle, peerId.value)
        }
    }

    override suspend fun loadMoreChats(
        offsetDate: Int,
        offsetId: Int,
        offsetPeerId: Long,
    ): Outcome<List<Chat>> = loadMoreFolderChats(0, offsetDate, offsetId, offsetPeerId)

    override suspend fun loadMoreFolderChats(
        folderId: Int,
        offsetDate: Int,
        offsetId: Int,
        offsetPeerId: Long,
    ): Outcome<List<Chat>> = loadMoreFolderChatsPage(folderId, offsetDate, offsetId, offsetPeerId).chatsOnly()

    override suspend fun loadMoreFolderChatsPage(
        folderId: Int,
        offsetDate: Int,
        offsetId: Int,
        offsetPeerId: Long,
    ): Outcome<DialogPage> = loadDialogsPage(folderId, offsetDate, offsetId, offsetPeerId, background = false)

    override suspend fun loadDialogCatalogPage(
        folderId: Int,
        offsetDate: Int,
        offsetId: Int,
        offsetPeerId: Long,
    ): Outcome<DialogPage> = loadDialogsPage(folderId, offsetDate, offsetId, offsetPeerId, background = true)

    private suspend fun loadDialogsPage(
        folderId: Int,
        offsetDate: Int,
        offsetId: Int,
        offsetPeerId: Long,
        background: Boolean,
    ): Outcome<DialogPage> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.coalesce("dialogs:$folderId:$offsetDate:$offsetId:$offsetPeerId:$background") {
            val handle = core.activeHandleOrZero()
            var page: DialogPage?
            do {
                awaitDialogDeadline()
                if (!core.isCurrentHandle(handle)) return@coalesce Outcome.Err("Session changed")
                val result =
                    core.rpcResult("loadMoreFolderChats failed") {
                        core.readDialogs(background = background) { activeHandle ->
                            fetchDialogPage(
                                {
                                    core.native.loadMoreChatsPage(
                                        activeHandle,
                                        offsetDate,
                                        offsetId,
                                        offsetPeerId,
                                        folderId,
                                    )
                                },
                                {
                                    core.native.loadMoreChats(
                                        activeHandle,
                                        offsetDate,
                                        offsetId,
                                        offsetPeerId,
                                        folderId,
                                    )
                                },
                            )
                        }
                    }
                page =
                    when (result) {
                        is Outcome.Err -> return@coalesce result
                        is Outcome.Ok -> result.value
                    }
            } while (page == null)
            Outcome.Ok(page)
        }
    }

    private fun Outcome<DialogPage>.chatsOnly(): Outcome<List<Chat>> =
        when (this) {
            is Outcome.Ok -> Outcome.Ok(value.chats)
            is Outcome.Err -> this
        }

    override suspend fun readHistory(
        chatId: PeerId,
        maxId: Int,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core
            .rpcBackground("readHistory failed") { activeHandle ->
                core.native.readHistory(activeHandle, chatId.value, maxId)
            }.also { result ->
                if (result is Outcome.Ok) {
                    core.localUpdates.emit(
                        MtprotoUpdate.ReadHistoryConfirmed(
                            chatId,
                            maxId,
                        ),
                    )
                }
            }
    }

    override suspend fun markDialogUnread(
        chatId: PeerId,
        unread: Boolean,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core
            .rpcBackground("markDialogUnread failed") { activeHandle ->
                core.native.markDialogUnread(activeHandle, chatId.value, unread)
            }.also { result ->
                if (result is Outcome.Ok) {
                    core.localUpdates.emit(MtprotoUpdate.DialogUnreadMark(chatId, unread))
                }
            }
    }

    override suspend fun readDiscussion(
        chatId: PeerId,
        msgId: Int,
        readMaxId: Int,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core
            .rpcBackground("readDiscussion failed") { activeHandle ->
                core.native.readDiscussion(activeHandle, chatId.value, msgId, readMaxId)
            }.also { result ->
                if (result is Outcome.Ok) {
                    core.localUpdates.emit(
                        MtprotoUpdate.DiscussionInbox(
                            chatId,
                            msgId,
                            readMaxId,
                        ),
                    )
                }
            }
    }

    override suspend fun setTyping(
        chatId: PeerId,
        typing: Boolean,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("setTyping failed") { activeHandle ->
            core.native.setTyping(activeHandle, chatId.value, typing)
        }
    }

    override suspend fun updateStatus(offline: Boolean): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        if (!core.onNativeClass(DispatchClass.BACKGROUND_READ) { activeHandle ->
                core.native.isAuthorized(activeHandle)
            }
        ) {
            return Outcome.Ok(
                Unit,
            )
        }
        return core.rpcBackground("account.updateStatus failed") { activeHandle ->
            core.native.updateStatus(activeHandle, offline)
        }
    }

    override suspend fun getGroupAdminTags(chatId: PeerId): Outcome<Map<PeerId, String>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getGroupAdminTags failed") { activeHandle ->
            val json =
                org.json.JSONObject(core.native.getGroupAdminTags(activeHandle, chatId.value))
            buildMap {
                json.keys().forEach { key ->
                    key.toLongOrNull()?.let { put(PeerId(it), json.getString(key)) }
                }
            }
        }
    }

    override suspend fun getForumTopics(
        chatId: PeerId,
        offsetDate: Int,
        offsetId: Int,
        offsetTopic: Int,
        limit: Int,
    ): Outcome<ForumTopicsPage> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        AppLog.api("getForumTopics", "start chat=${chatId.value}")
        return core.coalesce("getForumTopics:${chatId.value}:$offsetDate:$offsetId:$offsetTopic:$limit") {
            core.rpc("getForumTopics failed") { activeHandle ->
                core.native
                    .getForumTopics(
                        activeHandle,
                        chatId.value,
                        offsetDate,
                        offsetId,
                        offsetTopic,
                        limit,
                    ).toModel()
            }
        }
    }

    override suspend fun getForumTopicsById(
        chatId: PeerId,
        topicIds: List<Int>,
    ): Outcome<ForumTopicsPage> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getForumTopicsById failed") { activeHandle ->
            core.native.getForumTopicsById(activeHandle, chatId.value, topicIds).toModel()
        }
    }

    override suspend fun editForumTopicHidden(
        chatId: PeerId,
        topicId: Int,
        hidden: Boolean,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("editForumTopicHidden failed") { activeHandle ->
            core.native.editForumTopicHidden(activeHandle, chatId.value, topicId, hidden)
        }
    }

    override suspend fun createForumTopic(
        chatId: PeerId,
        title: String,
        randomId: Long,
        iconColor: Int?,
        iconEmojiId: Long?,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("createForumTopic failed") { activeHandle ->
            core.native.createForumTopic(
                activeHandle,
                chatId.value,
                title,
                randomId,
                iconColor,
                iconEmojiId,
            )
        }
    }

    override suspend fun editForumTopic(
        chatId: PeerId,
        topicId: Int,
        title: String?,
        iconEmojiId: Long?,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("editForumTopic failed") { activeHandle ->
            core.native.editForumTopic(activeHandle, chatId.value, topicId, title, iconEmojiId)
        }
    }

    override suspend fun pinForumTopic(
        chatId: PeerId,
        topicId: Int,
        pinned: Boolean,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("pinForumTopic failed") { activeHandle ->
            core.native.pinForumTopic(activeHandle, chatId.value, topicId, pinned)
        }
    }

    override suspend fun reorderPinnedForumTopics(
        chatId: PeerId,
        order: List<Int>,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("reorderPinnedForumTopics failed") { activeHandle ->
            core.native.reorderPinnedForumTopics(activeHandle, chatId.value, order, false)
        }
    }

    override suspend fun deleteForumTopic(
        chatId: PeerId,
        topicId: Int,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("deleteForumTopic failed") { activeHandle ->
            core.native.deleteForumTopic(activeHandle, chatId.value, topicId)
        }
    }

    override suspend fun getForumTopicNotifications(
        chatId: PeerId,
        topicId: Int,
    ): Outcome<NotifySettings> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getForumTopicNotifications failed") { activeHandle ->
            core.native.getForumTopicNotifications(activeHandle, chatId.value, topicId).toModel()
        }
    }

    override suspend fun setForumTopicNotifications(
        chatId: PeerId,
        topicId: Int,
        showPreviews: Boolean?,
        silent: Boolean?,
        muteUntil: Int?,
        storiesMuted: Boolean?,
        storiesHideSender: Boolean?,
        sound: String,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("setForumTopicNotifications failed") { activeHandle ->
            core.native.setForumTopicNotifications(
                activeHandle,
                chatId.value,
                topicId,
                showPreviews,
                silent,
                muteUntil,
                storiesMuted,
                storiesHideSender,
                sound,
            )
        }
    }

    override suspend fun setForumTopicMute(
        chatId: PeerId,
        topicId: Int,
        muteUntil: Int,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("setForumTopicMute failed") { activeHandle ->
            core.native.setForumTopicMute(activeHandle, chatId.value, topicId, muteUntil)
        }
    }

    override suspend fun joinChat(chatId: PeerId): Outcome<JoinMembership> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("channels.joinChannel failed") { activeHandle ->
            core.native.joinChat(activeHandle, chatId.value).let { joined ->
                JoinMembership(
                    joined = joined.joined,
                    canSendPlain = joined.canSendPlain,
                    canSendPhotos = joined.canSendPhotos,
                    canSendPolls = joined.canSendPolls,
                )
            }
        }
    }

    override suspend fun noteLocalChat(chat: Chat) {
        core.localUpdates.emit(MtprotoUpdate.ChatsChanged(listOf(chat)))
    }

    override suspend fun unblockUser(chatId: PeerId): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("contacts.unblock failed") { activeHandle ->
            core.native.unblockUser(activeHandle, chatId.value)
        }
    }

    override suspend fun canManageInvites(chatId: PeerId): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("canManageInvites failed") { activeHandle ->
            core.native.canManageInvites(activeHandle, chatId.value)
        }
    }

    override suspend fun exportChatInvite(
        chatId: PeerId,
        title: String?,
        expireDate: Int?,
        usageLimit: Int?,
        requestNeeded: Boolean,
    ): Outcome<ChatInviteLink> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("messages.exportChatInvite failed") { activeHandle ->
            core.native.exportChatInvite(
                activeHandle,
                chatId.value,
                title,
                expireDate,
                usageLimit,
                requestNeeded,
            ).toModel()
        }
    }

    override suspend fun editChatInvite(
        chatId: PeerId,
        link: String,
        title: String?,
        expireDate: Int?,
        usageLimit: Int?,
        requestNeeded: Boolean?,
        revoked: Boolean,
    ): Outcome<ChatInviteLink> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("messages.editExportedChatInvite failed") { activeHandle ->
            core.native.editChatInvite(
                activeHandle,
                chatId.value,
                link,
                title,
                expireDate,
                usageLimit,
                requestNeeded,
                revoked,
            ).toModel()
        }
    }

    override suspend fun getChatInvites(
        chatId: PeerId,
        revoked: Boolean,
        offsetDate: Int?,
        offsetLink: String?,
        limit: Int,
    ): Outcome<ChatInvitesPage> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("messages.getExportedChatInvites failed") { activeHandle ->
            core.native.getChatInvites(
                activeHandle,
                chatId.value,
                revoked,
                offsetDate,
                offsetLink,
                limit,
            ).toModel()
        }
    }

    override suspend fun deleteChatInvite(chatId: PeerId, link: String): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("messages.deleteExportedChatInvite failed") { activeHandle ->
            core.native.deleteChatInvite(activeHandle, chatId.value, link)
        }
    }

    override suspend fun checkChatInvite(hash: String): Outcome<InvitePreview> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("messages.checkChatInvite failed") { activeHandle ->
            core.native.checkChatInvite(activeHandle, hash).toModel()
        }
    }

    override suspend fun joinChatInvite(hash: String): Outcome<PeerId> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("messages.importChatInvite failed") { activeHandle ->
            PeerId(core.native.joinChatInvite(activeHandle, hash))
        }
    }

    override suspend fun getChatInviteImporters(
        chatId: PeerId,
        link: String?,
        requested: Boolean,
        offsetDate: Int?,
        offsetUserId: PeerId?,
        limit: Int,
    ): Outcome<ChatInviteImportersPage> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("messages.getChatInviteImporters failed") { activeHandle ->
            core.native.getChatInviteImporters(
                activeHandle,
                chatId.value,
                link,
                requested,
                offsetDate,
                offsetUserId?.value,
                limit,
            ).toModel()
        }
    }

    override suspend fun resolveChatJoinRequest(
        chatId: PeerId,
        userId: PeerId,
        approved: Boolean,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("messages.hideChatJoinRequest failed") { activeHandle ->
            core.native.resolveChatJoinRequest(activeHandle, chatId.value, userId.value, approved)
        }
    }

    override suspend fun resolveAllChatJoinRequests(
        chatId: PeerId,
        link: String?,
        approved: Boolean,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("messages.hideAllChatJoinRequests failed") { activeHandle ->
            core.native.resolveAllChatJoinRequests(activeHandle, chatId.value, link, approved)
        }
    }

    override suspend fun pinChat(
        chatId: PeerId,
        pinned: Boolean,
        folderId: Int,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("pinChat failed") { activeHandle ->
            if (folderId > 1) {
                core.native.pinChatInFolder(activeHandle, folderId, chatId.value, pinned)
                core.invalidateFolders()
            } else {
                core.native.pinChat(activeHandle, chatId.value, pinned)
            }
            Unit
        }
    }

    override suspend fun blockUser(chatId: PeerId): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("contacts.block failed") { activeHandle ->
            core.native.blockUser(activeHandle, chatId.value)
        }
    }

    override suspend fun setChatActivity(
        chatId: PeerId,
        topicId: Int,
        action: ChatActionKind,
        progress: Int,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("setChatActivity failed") { activeHandle ->
            core.native.setChatActivity(
                activeHandle, chatId.value, topicId, action.wire, progress,
            )
        }
    }
}

private fun ChatInviteLinkDto.toModel(): ChatInviteLink = ChatInviteLink(
    link = link,
    title = title,
    adminId = PeerId(adminId),
    date = date,
    expireDate = expireDate,
    usageLimit = usageLimit,
    usage = usage,
    requested = requested,
    revoked = revoked,
    permanent = permanent,
    requestNeeded = requestNeeded,
    publicJoinRequests = publicJoinRequests,
)

private fun ChatInvitesPageDto.toModel(): ChatInvitesPage = ChatInvitesPage(
    count = count,
    invites = invites.map { it.toModel() },
)

private fun InvitePreviewDto.toModel(): InvitePreview = InvitePreview(
    title = title,
    about = about,
    participantsCount = participantsCount,
    isChannel = isChannel,
    isBroadcast = isBroadcast,
    isMegagroup = isMegagroup,
    requestNeeded = requestNeeded,
    verified = verified,
    scam = scam,
    fake = fake,
    alreadyJoined = alreadyJoined,
    chatId = PeerId(chatId),
    expires = expires,
)

private fun ChatInviteImporterDto.toModel(): ChatInviteImporter = ChatInviteImporter(
    userId = PeerId(userId),
    name = name,
    username = username,
    date = date,
    about = about,
    requested = requested,
    approvedBy = approvedBy?.let(::PeerId),
)

private fun ChatInviteImportersPageDto.toModel(): ChatInviteImportersPage =
    ChatInviteImportersPage(
        count = count,
        importers = importers.map { it.toModel() },
    )

private fun ArchiveSettingsDto.toModel(): ArchiveSettings =
    ArchiveSettings(
        keepArchivedUnmuted = keepArchivedUnmuted,
        keepArchivedFolders = keepArchivedFolders,
        archiveAndMuteNewNoncontactPeers = archiveAndMuteNewNoncontactPeers,
    )

private fun ArchiveSettings.toDto(): ArchiveSettingsDto =
    ArchiveSettingsDto(
        keepArchivedUnmuted = keepArchivedUnmuted,
        keepArchivedFolders = keepArchivedFolders,
        archiveAndMuteNewNoncontactPeers = archiveAndMuteNewNoncontactPeers,
    )
