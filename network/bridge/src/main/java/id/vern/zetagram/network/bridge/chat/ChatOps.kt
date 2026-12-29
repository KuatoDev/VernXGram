package id.vern.zetagram.network.bridge.chat

import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.ArchiveSettings
import id.vern.zetagram.core.models.Chat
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
import id.vern.zetagram.core.models.SavedDialogsPage
import id.vern.zetagram.core.models.SharedFolderChat
import id.vern.zetagram.core.models.SharedFolderInvite
import id.vern.zetagram.core.models.SharedFolderInvites
import id.vern.zetagram.core.models.SharedFolderPreview
import id.vern.zetagram.core.models.SharedFolderRights
import id.vern.zetagram.network.bridge.DialogPage

data class JoinMembership(
    val joined: Boolean,
    val canSendPlain: Boolean,
    val canSendPhotos: Boolean,
    val canSendPolls: Boolean = false,
)

interface ChatOps {
    suspend fun getChats(): Outcome<List<Chat>>

    suspend fun getChatsPage(): Outcome<DialogPage> = getChats().withoutDialogOffset()

    suspend fun loadMoreChats(
        offsetDate: Int,
        offsetId: Int,
        offsetPeerId: Long,
    ): Outcome<List<Chat>>

    suspend fun getFolders(): Outcome<List<Folder>>

    suspend fun getFolderDialogs(ids: List<PeerId>): Outcome<List<Chat>> = Outcome.Ok(emptyList())

    suspend fun updateFolder(folder: Folder): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun deleteFolder(id: Int): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun updateFolderOrder(order: List<Int>): Outcome<Unit> = Outcome.Err("unsupported")

    /** Creates a shared-folder invite link (`chatlists.exportChatlistInvite`). */
    suspend fun exportSharedFolderInvite(
        filterId: Int,
        title: String,
        chatIds: List<PeerId>,
    ): Outcome<SharedFolderInvite> = Outcome.Err("unsupported")

    /** Null [title]/[chatIds] leaves that part of the invite unchanged. */
    suspend fun editSharedFolderInvite(
        filterId: Int,
        slug: String,
        title: String?,
        chatIds: List<PeerId>?,
    ): Outcome<SharedFolderInvite> = Outcome.Err("unsupported")

    suspend fun deleteSharedFolderInvite(
        filterId: Int,
        slug: String,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun getSharedFolderInvites(filterId: Int): Outcome<SharedFolderInvites> =
        Outcome.Err("unsupported")

    /** Preview of a `t.me/addlist/<slug>` link before joining. */
    suspend fun checkSharedFolderInvite(slug: String): Outcome<SharedFolderPreview> =
        Outcome.Err("unsupported")

    suspend fun joinSharedFolderInvite(
        slug: String,
        chatIds: List<PeerId>,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    /** Chats a joined shared folder gained; empty when there is nothing new. */
    suspend fun getSharedFolderUpdates(filterId: Int): Outcome<List<SharedFolderChat>> =
        Outcome.Err("unsupported")

    suspend fun joinSharedFolderUpdates(
        filterId: Int,
        chatIds: List<PeerId>,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun hideSharedFolderUpdates(filterId: Int): Outcome<Unit> =
        Outcome.Err("unsupported")

    /** Chats the server suggests also leaving when leaving the shared folder. */
    suspend fun getSharedFolderLeaveSuggestions(
        filterId: Int,
    ): Outcome<List<SharedFolderChat>> = Outcome.Err("unsupported")

    /** Leaves the shared folder; only [chatIds] are also left as chats. */
    suspend fun leaveSharedFolder(
        filterId: Int,
        chatIds: List<PeerId>,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun getSharedFolderRights(filterId: Int): Outcome<SharedFolderRights> =
        Outcome.Err("unsupported")

    /** Archive (`folders.editPeerFolders` folder 1) or unarchive (folder 0) one dialog. */
    suspend fun setChatArchived(
        chatId: PeerId,
        archived: Boolean,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    /**
     * Deletes a user or basic-group dialog (`messages.deleteHistory` without
     * `just_clear`, so the chat leaves the list); [revoke] deletes for both
     * sides where supported. Channels and megagroups use [leaveChat].
     */
    suspend fun deleteChat(
        chatId: PeerId,
        maxId: Int,
        revoke: Boolean,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    /** Leaves a channel/megagroup or basic group without destroying it. */
    suspend fun leaveChat(chatId: PeerId): Outcome<Unit> = Outcome.Err("unsupported")

    /** Server archive behaviour from `account.getGlobalPrivacySettings`. */
    suspend fun getArchiveSettings(): Outcome<ArchiveSettings> = Outcome.Err("unsupported")

    suspend fun setArchiveSettings(settings: ArchiveSettings): Outcome<ArchiveSettings> =
        Outcome.Err("unsupported")

    /**
     * Unread archived chats reported by the server; null when the server
     * did not report it (never a fabricated zero).
     */
    suspend fun getArchiveUnreadChats(): Outcome<Int?> = Outcome.Err("unsupported")

    /** Saved Messages sublists, paged by the previous page cursor. */
    suspend fun getSavedDialogs(
        offsetDate: Int = 0,
        offsetId: Int = 0,
        offsetPeerId: Long = 0,
        limit: Int = 50,
    ): Outcome<SavedDialogsPage> = Outcome.Err("saved dialogs unavailable")

    /** Saved messages forwarded from one sublist peer, newest first. */
    suspend fun getSavedHistory(
        peerId: PeerId,
        limit: Int = 50,
        offsetId: Int = 0,
    ): Outcome<List<Message>> = Outcome.Err("saved history unavailable")

    suspend fun toggleSavedDialogPin(peerId: PeerId, pinned: Boolean): Outcome<Boolean> =
        Outcome.Err("saved dialogs unavailable")

    suspend fun reorderPinnedSavedDialogs(peerIds: List<PeerId>): Outcome<Boolean> =
        Outcome.Err("saved dialogs unavailable")

    suspend fun deleteSavedHistory(peerId: PeerId): Outcome<Unit> =
        Outcome.Err("saved dialogs unavailable")

    /**
     * One page of a folder's dialogs (`messages.getDialogs` with `folder_id`).
     * The main list keeps using [loadMoreChats]; a folder pages its own stream so a rule-based
     * folder can grow past whatever the main page happened to contain.
     */
    suspend fun loadMoreFolderChats(
        folderId: Int,
        offsetDate: Int,
        offsetId: Int,
        offsetPeerId: Long,
    ): Outcome<List<Chat>> = Outcome.Err("unsupported")

    suspend fun loadMoreFolderChatsPage(
        folderId: Int,
        offsetDate: Int,
        offsetId: Int,
        offsetPeerId: Long,
    ): Outcome<DialogPage> = loadMoreFolderChats(folderId, offsetDate, offsetId, offsetPeerId).withoutDialogOffset()

    suspend fun loadDialogCatalogPage(
        folderId: Int,
        offsetDate: Int,
        offsetId: Int,
        offsetPeerId: Long,
    ): Outcome<DialogPage> = loadMoreFolderChatsPage(folderId, offsetDate, offsetId, offsetPeerId)

    suspend fun readHistory(
        chatId: PeerId,
        maxId: Int,
    ): Outcome<Unit>

    /** https://core.telegram.org/method/messages.markDialogUnread */
    suspend fun markDialogUnread(
        chatId: PeerId,
        unread: Boolean,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun readDiscussion(
        chatId: PeerId,
        msgId: Int,
        readMaxId: Int,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun setTyping(
        chatId: PeerId,
        typing: Boolean,
    ): Outcome<Unit>

    suspend fun updateStatus(offline: Boolean): Outcome<Unit> = Outcome.Ok(Unit)

    suspend fun getForumTopics(
        chatId: PeerId,
        offsetDate: Int = 0,
        offsetId: Int = 0,
        offsetTopic: Int = 0,
        limit: Int = 40,
    ): Outcome<ForumTopicsPage> = Outcome.Err("unsupported")

    suspend fun getForumTopicsById(
        chatId: PeerId,
        topicIds: List<Int>,
    ): Outcome<ForumTopicsPage> = Outcome.Err("unsupported")

    /** Hide or unhide the General topic. https://core.telegram.org/method/messages.editForumTopic */
    suspend fun editForumTopicHidden(
        chatId: PeerId,
        topicId: Int,
        hidden: Boolean,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    /** Create a topic; [randomId] stays stable across retries of one creation. Caller needs manage-topics rights. */
    suspend fun createForumTopic(
        chatId: PeerId,
        title: String,
        randomId: Long,
        iconColor: Int?,
        iconEmojiId: Long?,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    /** Edit title and/or icon; [iconEmojiId] 0 removes the custom emoji. Caller needs manage-topics rights. */
    suspend fun editForumTopic(
        chatId: PeerId,
        topicId: Int,
        title: String?,
        iconEmojiId: Long?,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    /** Pin or unpin a topic. Caller needs manage-topics rights. */
    suspend fun pinForumTopic(
        chatId: PeerId,
        topicId: Int,
        pinned: Boolean,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    /** Reorder pinned topics; rejected by the server when the pinned set changed. */
    suspend fun reorderPinnedForumTopics(
        chatId: PeerId,
        order: List<Int>,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    /** Delete a topic and its history. Caller needs manage-topics rights; General cannot be deleted. */
    suspend fun deleteForumTopic(
        chatId: PeerId,
        topicId: Int,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    /** This account's notification settings for one topic. */
    suspend fun getForumTopicNotifications(
        chatId: PeerId,
        topicId: Int,
    ): Outcome<NotifySettings> = Outcome.Err("unsupported")

    /**
     * Write only the changed notification fields for one topic. Null fields
     * stay absent so inheritance is preserved; [sound] "keep" leaves the
     * current sound untouched.
     */
    suspend fun setForumTopicNotifications(
        chatId: PeerId,
        topicId: Int,
        showPreviews: Boolean? = null,
        silent: Boolean? = null,
        muteUntil: Int? = null,
        storiesMuted: Boolean? = null,
        storiesHideSender: Boolean? = null,
        sound: String = "keep",
    ): Outcome<Unit> = Outcome.Err("unsupported")

    /** Mute or unmute one topic for this account; [muteUntil] 0 unmutes. */
    suspend fun setForumTopicMute(
        chatId: PeerId,
        topicId: Int,
        muteUntil: Int,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun getGroupAdminTags(chatId: PeerId): Outcome<Map<PeerId, String>> = Outcome.Ok(emptyMap())

    suspend fun joinChat(chatId: PeerId): Outcome<JoinMembership> = Outcome.Err("unsupported")

    suspend fun noteLocalChat(chat: Chat) = Unit

    suspend fun unblockUser(chatId: PeerId): Outcome<Unit> = Outcome.Err("unsupported")

    /** Creator or admin with the `invite_users` right in this group/channel. */
    suspend fun canManageInvites(chatId: PeerId): Outcome<Boolean> = Outcome.Err("unsupported")

    suspend fun exportChatInvite(
        chatId: PeerId,
        title: String?,
        expireDate: Int?,
        usageLimit: Int?,
        requestNeeded: Boolean,
    ): Outcome<ChatInviteLink> = Outcome.Err("unsupported")

    suspend fun editChatInvite(
        chatId: PeerId,
        link: String,
        title: String?,
        expireDate: Int?,
        usageLimit: Int?,
        requestNeeded: Boolean?,
        revoked: Boolean,
    ): Outcome<ChatInviteLink> = Outcome.Err("unsupported")

    /** Own invite links; cursor is the last link's date and URL. */
    suspend fun getChatInvites(
        chatId: PeerId,
        revoked: Boolean,
        offsetDate: Int?,
        offsetLink: String?,
        limit: Int,
    ): Outcome<ChatInvitesPage> = Outcome.Err("unsupported")

    suspend fun deleteChatInvite(chatId: PeerId, link: String): Outcome<Unit> =
        Outcome.Err("unsupported")

    suspend fun checkChatInvite(hash: String): Outcome<InvitePreview> =
        Outcome.Err("unsupported")

    /** Joins via invite hash; value is the joined peer id, or 0 when unnamed. */
    suspend fun joinChatInvite(hash: String): Outcome<PeerId> = Outcome.Err("unsupported")

    /** Users who joined via [link] (null = all), or pending requests when [requested]. */
    suspend fun getChatInviteImporters(
        chatId: PeerId,
        link: String?,
        requested: Boolean,
        offsetDate: Int?,
        offsetUserId: PeerId?,
        limit: Int,
    ): Outcome<ChatInviteImportersPage> = Outcome.Err("unsupported")

    suspend fun resolveChatJoinRequest(
        chatId: PeerId,
        userId: PeerId,
        approved: Boolean,
    ): Outcome<Unit> = Outcome.Err("unsupported")

    suspend fun resolveAllChatJoinRequests(
        chatId: PeerId,
        link: String?,
        approved: Boolean,
    ): Outcome<Unit> = Outcome.Err("unsupported")
    suspend fun pinChat(
        chatId: PeerId,
        pinned: Boolean,
        folderId: Int = 0,
    ): Outcome<Unit> = Outcome.Err("pin chat unavailable")

    suspend fun blockUser(chatId: PeerId): Outcome<Unit> =
        Outcome.Err("block user unavailable")

    suspend fun setChatActivity(
        chatId: PeerId,
        topicId: Int = 0,
        action: ChatActionKind,
        progress: Int = 0,
    ): Outcome<Unit> = Outcome.Err("chat activity unavailable")
}

private fun Outcome<List<Chat>>.withoutDialogOffset(): Outcome<DialogPage> =
    when (this) {
        is Outcome.Ok -> Outcome.Ok(DialogPage(value, nextOffset = null))
        is Outcome.Err -> this
    }
