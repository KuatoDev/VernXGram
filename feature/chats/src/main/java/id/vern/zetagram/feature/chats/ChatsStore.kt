package id.vern.zetagram.feature.chats

import com.arkivanov.mvikotlin.core.store.Store
import id.vern.zetagram.core.common.telegram.TelegramError
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.Folder
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.Profile
import id.vern.zetagram.core.models.SearchPeer
import id.vern.zetagram.network.bridge.ConnectionStatus

const val MUTE_LOCKED: String = "\u0000locked"

interface ChatsStore : Store<ChatsStore.Intent, ChatsStore.State, Nothing> {
    sealed interface Intent {
        data class ConnectionStatusChanged(
            val value: ConnectionStatus,
        ) : Intent

        data object Refresh : Intent

        data object LoadMore : Intent

        data class FolderBadgeFiltersChanged(
            val folders: List<Folder>,
        ) : Intent

        data class FolderBadgeListVisible(
            val visible: Boolean,
        ) : Intent

        data class FolderUnderfilled(
            val folderId: Int,
            val remainingPages: Int,
        ) : Intent

        /** The list switched to a folder (`null` = All chats); paging follows that folder. */
        data class FolderSelected(
            val folderId: Int?,
            val folder: Folder? = null,
        ) : Intent

        /** Manual unread mark toggle (`messages.markDialogUnread`). */
        data class MarkUnread(
            val chatId: PeerId,
            val unread: Boolean,
        ) : Intent

        data class QueryChanged(
            val value: String,
        ) : Intent

        data object RetrySearch : Intent

        data class SearchFilterChanged(
            val filter: String,
        ) : Intent

        data class SetPinned(
            val chatId: PeerId,
            val pinned: Boolean,
            val folderId: Int = 0,
        ) : Intent

        /** Archive or unarchive one dialog (`folders.editPeerFolders`). */
        data class SetArchived(
            val chatId: PeerId,
            val archived: Boolean,
        ) : Intent

        data class SetMuted(
            val chatId: PeerId,
            val muted: Boolean,
        ) : Intent

        /** Marks whole chats as read (folder menus); unread chats only. */
        data class MarkRead(
            val chatIds: List<PeerId>,
        ) : Intent

        /** Loads recent history for the preview sheet; never marks the chat read. */
        data class PreviewChat(
            val chat: Chat,
        ) : Intent

        data object DismissPreview : Intent

        /** Deletes or leaves one chat after its confirmation dialog; [revoke] is private chats only. */
        data class DeleteChat(
            val chat: Chat,
            val revoke: Boolean,
        ) : Intent

        data object DismissDeleteError : Intent

        data object DismissPinError : Intent

        data object DismissMuteError : Intent
    }

    /** A failed delete or leave, shown with the server error instead of a silent no-op. */
    data class DeleteChatError(
        val error: TelegramError,
        val leave: Boolean,
    )

    data class ChatPreview(
        val chat: Chat,
        val messages: List<Message> = emptyList(),
        val loading: Boolean = true,
        val error: TelegramError? = null,
    )

    data class FolderActivation(
        val folderId: Int,
        val cachedMembers: List<Chat>,
        val remainingPages: Int,
        val explicitIds: Set<PeerId>,
        val hasRules: Boolean,
    ) {
        internal val explicitComplete: Boolean get() = !hasRules && cachedMembers.size == explicitIds.size
    }

    data class State(
        val chats: List<Chat> = emptyList(),
        val query: String = "",
        val loading: Boolean = false,
        val syncing: Boolean = false,
        val loadingMore: Boolean = false,
        val hasMore: Boolean = true,
        val folderActivation: FolderActivation? = null,
        val error: TelegramError? = null,
        val fromCache: Boolean = false,
        val self: Profile? = null,
        val searchPeople: List<SearchPeer> = emptyList(),
        val searchChats: List<SearchPeer> = emptyList(),
        val searchMessages: List<Message> = emptyList(),
        val searchLoading: Boolean = false,
        val searchLoadingMore: Boolean = false,
        val searchHasMore: Boolean = false,
        val searchError: TelegramError? = null,
        val searchFilter: String = "",
        val connectionStatus: ConnectionStatus = ConnectionStatus.Idle,
        val cachedBadgeRows: List<Chat> = emptyList(),
        val folderBadgeCatalogRows: List<Chat> = emptyList(),
        val folderBadgeCatalogComplete: Boolean? = null,
        val preview: ChatPreview? = null,
        val deletingChatId: PeerId? = null,
        val deleteError: DeleteChatError? = null,
        val pinningChatId: PeerId? = null,
        val pinError: TelegramError? = null,
        val muteError: String? = null,
    ) {
        internal fun chat(id: PeerId): Chat? =
            chats.firstOrNull { it.id == id }
                ?: folderActivation?.cachedMembers?.firstOrNull { it.id == id }
    }
}
