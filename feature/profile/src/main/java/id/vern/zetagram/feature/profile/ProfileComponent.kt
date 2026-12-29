package id.vern.zetagram.feature.profile

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.stateFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.StateFlow
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.database.SessionMetadataStore
import id.vern.zetagram.core.models.GroupAdminRights
import id.vern.zetagram.core.models.GroupBannedRights
import id.vern.zetagram.core.models.ParticipantRights
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.SearchPeer
import id.vern.zetagram.core.models.UploadItem
import id.vern.zetagram.network.bridge.MtprotoClient
import id.vern.zetagram.network.http.MediaRepository

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileComponent(
    componentContext: ComponentContext,
    storeFactory: StoreFactory,
    private val client: MtprotoClient,
    sessionStore: SessionMetadataStore?,
    val mediaRepository: MediaRepository?,
    private val peerId: PeerId,
    private val onBack: () -> Unit,
    private val onOpenChat: (PeerId) -> Unit = {},
    private val onOpenProfile: (PeerId) -> Unit = onOpenChat,
    private val onStartCallRequest: (PeerId, Boolean) -> Unit = { _, _ -> },
    private val onOpenSecretChat: (PeerId) -> Unit = {},
) : ComponentContext by componentContext {

    private val store = instanceKeeper.getStore {
        ProfileStoreFactory(storeFactory, client, sessionStore, peerId).create()
    }

    val state: StateFlow<ProfileStore.State> = store.stateFlow

    private val extrasStore by lazy {
        instanceKeeper.getStore("profile-extras") {
            ProfileExtrasStoreFactory(storeFactory, client).create()
        }
    }
    val extrasState: StateFlow<ProfileExtrasStore.State> by lazy { extrasStore.stateFlow }

    fun onProfileExtras(intent: ProfileExtrasStore.Intent) = extrasStore.accept(intent)

    fun onRefresh() = store.accept(ProfileStore.Intent.Refresh)
    fun onBack() = onBack.invoke()
    fun onMessage() = onOpenChat(peerId)

    fun onSecretChat() {
        val target = state.value.profile?.id?.takeIf { it.value > 0 } ?: peerId
        if (target.value > 0) onOpenSecretChat.invoke(target)
    }

    fun onStartCall(video: Boolean) {
        val target = state.value.profile?.id?.takeIf { it.value > 0 } ?: peerId
        if (target.value > 0) onStartCallRequest.invoke(target, video)
    }

    fun onOpenPeer(peer: PeerId) = onOpenProfile(peer)

    fun onOpenCommonChat(peer: PeerId) = onOpenChat(peer)

    fun onSelectPanel(panel: ProfilePanel) = store.accept(ProfileStore.Intent.SelectPanel(panel))

    fun onLoadMore(panel: ProfilePanel) = store.accept(ProfileStore.Intent.LoadMore(panel))

    fun onSaveSelfProfile(
        firstName: String,
        lastName: String,
        bio: String,
        username: String,
        photo: UploadItem?,
    ) = store.accept(
        ProfileStore.Intent.SaveSelfProfile(firstName, lastName, bio, username, photo),
    )

    fun onClearEditError() = store.accept(ProfileStore.Intent.ClearEditError)

    fun onSetInvitesRevoked(revoked: Boolean) =
        store.accept(ProfileStore.Intent.SetInvitesRevoked(revoked))

    fun onLoadMoreInvites() = store.accept(ProfileStore.Intent.LoadMoreInvites)

    fun onCreateInvite(
        title: String?,
        expireDate: Int?,
        usageLimit: Int?,
        requestNeeded: Boolean,
    ) = store.accept(
        ProfileStore.Intent.CreateInvite(title, expireDate, usageLimit, requestNeeded),
    )

    fun onEditInvite(
        link: String,
        title: String?,
        expireDate: Int?,
        usageLimit: Int?,
        requestNeeded: Boolean?,
        revoked: Boolean,
    ) = store.accept(
        ProfileStore.Intent.EditInvite(
            link,
            title,
            expireDate,
            usageLimit,
            requestNeeded,
            revoked,
        ),
    )

    fun onDeleteInvite(link: String) = store.accept(ProfileStore.Intent.DeleteInvite(link))

    fun onOpenImporters(link: String?) = store.accept(ProfileStore.Intent.OpenImporters(link))

    fun onLoadMoreImporters() = store.accept(ProfileStore.Intent.LoadMoreImporters)

    fun onCloseImporters() = store.accept(ProfileStore.Intent.CloseImporters)

    fun onLoadMoreJoinRequests() = store.accept(ProfileStore.Intent.LoadMoreJoinRequests)

    fun onResolveJoinRequest(userId: PeerId, approved: Boolean) =
        store.accept(ProfileStore.Intent.ResolveJoinRequest(userId, approved))

    fun onResolveAllJoinRequests(approved: Boolean) =
        store.accept(ProfileStore.Intent.ResolveAllJoinRequests(approved))

    fun onClearInviteError() = store.accept(ProfileStore.Intent.ClearInviteError)
    suspend fun loadParticipantRights(userId: PeerId): Outcome<ParticipantRights> =
        client.getParticipantRights(peerId, userId)

    suspend fun loadContacts(): Outcome<List<SearchPeer>> = client.getContacts()

    fun onSaveGroupEdit(
        title: String?,
        about: String?,
        username: String?,
        photo: UploadItem?,
    ) = store.accept(ProfileStore.Intent.SaveGroupEdit(title, about, username, photo))

    fun onAddMembers(memberIds: List<PeerId>) =
        store.accept(ProfileStore.Intent.AddMembers(memberIds))

    fun onRemoveMember(userId: PeerId, revokeHistory: Boolean) =
        store.accept(ProfileStore.Intent.RemoveMember(userId, revokeHistory))

    fun onSetChannelAdmin(userId: PeerId, rights: GroupAdminRights, rank: String?) =
        store.accept(ProfileStore.Intent.SetChannelAdmin(userId, rights, rank))

    fun onSetGroupAdmin(userId: PeerId, isAdmin: Boolean) =
        store.accept(ProfileStore.Intent.SetGroupAdmin(userId, isAdmin))

    fun onSetRestrictions(userId: PeerId, rights: GroupBannedRights) =
        store.accept(ProfileStore.Intent.SetRestrictions(userId, rights))

    fun onSetDefaultRestrictions(rights: GroupBannedRights) =
        store.accept(ProfileStore.Intent.SetDefaultRestrictions(rights))

    fun onTransferOwnership(userId: PeerId, password: String) =
        store.accept(ProfileStore.Intent.TransferOwnership(userId, password))

    fun onSetForum(enabled: Boolean, tabs: Boolean) =
        store.accept(ProfileStore.Intent.SetForum(enabled, tabs))

    /** Group/channel management calls; rights stay server-enforced. */
    val manageClient: MtprotoClient get() = client

    fun onClearManagementError() =
        store.accept(ProfileStore.Intent.ClearManagementError)
    fun onBlockUser() = store.accept(ProfileStore.Intent.BlockUser)

    fun onUnblockUser() = store.accept(ProfileStore.Intent.UnblockUser)

    fun onAddContact(firstName: String, lastName: String) =
        store.accept(ProfileStore.Intent.AddContact(firstName, lastName))

    fun onClearActionError() = store.accept(ProfileStore.Intent.ClearActionError)
}
