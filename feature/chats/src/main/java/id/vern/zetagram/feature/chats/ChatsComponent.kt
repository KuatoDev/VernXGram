package id.vern.zetagram.feature.chats

import android.content.Context
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.stateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.common.SecretChatGateway
import id.vern.zetagram.core.common.push.NotificationLocalStore
import id.vern.zetagram.core.database.OfflineWarmup
import id.vern.zetagram.core.database.SessionMetadataStore
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.CreatedChat
import id.vern.zetagram.core.models.Folder
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.NearbyResult
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.SearchPeer
import id.vern.zetagram.network.bridge.MtprotoClient
import id.vern.zetagram.network.bridge.session.ProxyConnectionStatus
import id.vern.zetagram.network.http.MediaRepository

@OptIn(ExperimentalCoroutinesApi::class)
class ChatsComponent(
    componentContext: ComponentContext,
    storeFactory: StoreFactory,
    private val client: MtprotoClient,
    warmup: OfflineWarmup?,
    sessionStore: SessionMetadataStore?,
    notifications: NotificationLocalStore? = null,
    val mediaRepository: MediaRepository? = null,
    private val onOpenChat: (PeerId, Boolean, Int, Int, Int) -> Unit,
    private val onWarmChat: (PeerId, Boolean) -> Unit = { _, _ -> },
    private val onOpenProfile: (PeerId) -> Unit = {},
    private val onOpenSecretChat: (PeerId) -> Unit = {},
    val secretChatGateway: () -> SecretChatGateway? = { null },
    private val onOpenSelfProfile: () -> Unit = {},
    private val onOpenSettings: () -> Unit = {},
    private val onOpenCalls: () -> Unit = {},
    private val onOpenProxy: () -> Unit = {},
    private val onOpenFolders: () -> Unit = {},
    val accountMenuItems: StateFlow<List<AccountMenuItem>?> = MutableStateFlow(emptyList()),
    private val onSwitchAccount: (Long) -> Unit = {},
    private val onAddAccount: () -> Unit = {},
) : ComponentContext by componentContext {
    private val store =
        instanceKeeper.getStore {
            ChatsStoreFactory(storeFactory, client, warmup, sessionStore, notifications).create()
        }

    val state: StateFlow<ChatsStore.State> = store.stateFlow

    internal suspend fun observeConnectionStatus(context: Context) {
        withContext(Dispatchers.Main.immediate) {
            client.observeConnectionStatus(context).collect { status ->
                store.accept(ChatsStore.Intent.ConnectionStatusChanged(status))
            }
        }
    }

    internal val storiesClient: MtprotoClient get() = client

    fun onRefresh() = store.accept(ChatsStore.Intent.Refresh)

    suspend fun loadContacts(): Outcome<List<SearchPeer>> = client.getContacts()

    /** Account key the People Nearby visibility state is stored under. */
    val nearbyAccountKey: String get() = client.accountSessionKey

    suspend fun loadNearby(
        latitude: Double,
        longitude: Double,
        accuracyRadiusMeters: Int?,
        selfExpiresSeconds: Int?,
    ): Outcome<NearbyResult> = client.getNearbyPeers(
        latitude = latitude,
        longitude = longitude,
        accuracyRadiusMeters = accuracyRadiusMeters,
        selfExpiresSeconds = selfExpiresSeconds,
    )

    suspend fun createGroup(title: String, memberIds: List<PeerId>): Outcome<CreatedChat> =
        client.createGroup(title, memberIds)

    suspend fun createChannel(
        title: String,
        about: String,
        kind: String,
    ): Outcome<CreatedChat> = client.createChannel(title, about, kind)

    fun onLoadMore() = store.accept(ChatsStore.Intent.LoadMore)

    fun onQueryChanged(value: String) = store.accept(ChatsStore.Intent.QueryChanged(value))

    fun onRetrySearch() = store.accept(ChatsStore.Intent.RetrySearch)

    fun onSearchFilterChanged(filter: String) =
        store.accept(ChatsStore.Intent.SearchFilterChanged(filter))

    fun onSetPinned(
        chatId: PeerId,
        pinned: Boolean,
        folderId: Int = 0,
    ) = store.accept(ChatsStore.Intent.SetPinned(chatId, pinned, folderId))

    fun onMarkRead(chatIds: List<PeerId>) = store.accept(ChatsStore.Intent.MarkRead(chatIds))

    fun onSetArchived(
        chatId: PeerId,
        archived: Boolean,
    ) = store.accept(ChatsStore.Intent.SetArchived(chatId, archived))

    fun onSetMuted(
        chatId: PeerId,
        muted: Boolean,
    ) = store.accept(ChatsStore.Intent.SetMuted(chatId, muted))

    suspend fun loadInviteText(): Outcome<String> = client.getInviteText()

    suspend fun loadFolderTags(): Outcome<id.vern.zetagram.core.models.FolderTags> =
        client.getFolderTags()

    fun onMarkUnread(
        chatId: PeerId,
        unread: Boolean,
    ) = store.accept(ChatsStore.Intent.MarkUnread(chatId, unread))

    fun onDeleteChat(
        chat: Chat,
        revoke: Boolean,
    ) = store.accept(ChatsStore.Intent.DeleteChat(chat, revoke))

    fun onDismissDeleteError() = store.accept(ChatsStore.Intent.DismissDeleteError)

    fun onDismissPinError() = store.accept(ChatsStore.Intent.DismissPinError)

    fun onDismissMuteError() = store.accept(ChatsStore.Intent.DismissMuteError)

    fun onFolderSelected(
        folderId: Int?,
        folder: Folder?,
    ) = store.accept(ChatsStore.Intent.FolderSelected(folderId, folder))

    fun onFolderBadgeFiltersChanged(folders: List<Folder>) = store.accept(ChatsStore.Intent.FolderBadgeFiltersChanged(folders))

    internal fun setFolderBadgeListVisible(visible: Boolean) = store.accept(ChatsStore.Intent.FolderBadgeListVisible(visible))

    fun onFolderUnderfilled(
        folderId: Int,
        remainingPages: Int,
    ) = store.accept(ChatsStore.Intent.FolderUnderfilled(folderId, remainingPages))

    fun onPreviewChat(chat: Chat) = store.accept(ChatsStore.Intent.PreviewChat(chat))

    fun onDismissPreview() = store.accept(ChatsStore.Intent.DismissPreview)

    fun onChatPress(
        id: PeerId,
        pressed: Boolean,
    ) {
        val chat = state.value.chat(id)
        if (!pressed || (chat != null && !chat.isForum && !chat.left && chat.canView)) {
            onWarmChat(id, pressed)
        }
    }

    fun onChatClick(id: PeerId) {
        openChat(id, messageId = 0)
    }

    fun onChatReplyClick(
        id: PeerId,
        lastMessageId: Int,
    ) {
        openChat(id, messageId = 0, replyToMessageId = lastMessageId)
    }

    fun onSearchMessageClick(message: Message) {
        val listedForum = state.value.chat(message.id.chatId)?.isForum == true
        val (peer, messageId, threadTopMsgId) = searchMessageJump(message, listedForum)
        openChat(peer, messageId, threadTopMsgId = threadTopMsgId)
    }

    private fun openChat(
        id: PeerId,
        messageId: Int,
        replyToMessageId: Int = 0,
        threadTopMsgId: Int = 0,
    ) {
        val forum = state.value.chat(id)?.isForum == true || threadTopMsgId > 0
        onOpenChat(id, forum, messageId, replyToMessageId, threadTopMsgId)
    }

    fun onPeerProfile(id: PeerId) = onOpenProfile(id)

    fun onSecretChatClick(id: PeerId) = onOpenSecretChat(id)

    fun onOpenSelfProfile() = onOpenSelfProfile.invoke()

    fun onOpenSettings() = onOpenSettings.invoke()

    fun onOpenCalls() = onOpenCalls.invoke()

    fun onOpenProxy() = onOpenProxy.invoke()

    fun onOpenFolders() = onOpenFolders.invoke()

    fun switchAccount(userId: Long) = onSwitchAccount(userId)

    fun addAccount() = onAddAccount()

    fun proxyConnectionStatus(): ProxyConnectionStatus = client.proxyConnectionStatus()
}
