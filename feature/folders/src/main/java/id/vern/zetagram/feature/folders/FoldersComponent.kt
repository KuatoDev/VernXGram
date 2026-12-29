package id.vern.zetagram.feature.folders

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.stateFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.common.telegram.TelegramError
import id.vern.zetagram.core.database.OfflineWarmup
import id.vern.zetagram.core.models.Folder
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.SharedFolderChat
import id.vern.zetagram.core.models.SharedFolderInvite
import id.vern.zetagram.core.models.SharedFolderRights
import id.vern.zetagram.network.bridge.MtprotoClient

@OptIn(ExperimentalCoroutinesApi::class)
class FoldersComponent(
    componentContext: ComponentContext,
    storeFactory: StoreFactory,
    private val client: MtprotoClient,
    warmup: OfflineWarmup?,
    // Read live: the active account can be adopted after this component is created.
    // Folder icons are stored per account, so the editor needs the current one.
    val accountUserId: () -> Long?,
) : ComponentContext by componentContext, SharedFolderActions {
    private val store =
        instanceKeeper.getStore {
            FoldersStoreFactory(storeFactory, client, warmup).create()
        }

    val state: StateFlow<FoldersStore.State> = store.stateFlow

    /** The folder being edited. The host screen owns the app bar, so the draft lives here. */
    private val editingState = MutableStateFlow<Folder?>(null)
    val editing: StateFlow<Folder?> = editingState.asStateFlow()

    fun onRefresh() = store.accept(FoldersStore.Intent.Refresh)

    suspend fun loadFolderTags() = client.getFolderTags()

    suspend fun setFolderTagsEnabled(enabled: Boolean) = client.setFolderTagsEnabled(enabled)

    suspend fun setFolderColor(folderId: Int, color: Int?) =
        client.setFolderColor(folderId, color)

    suspend fun loadSuggestedFolders() = client.getSuggestedFolders()

    suspend fun addSuggestedFolder(title: String) = client.addSuggestedFolder(title)

    fun onHydrateChats() = store.accept(FoldersStore.Intent.HydrateChats)

    fun onMoveFolder(
        from: Int,
        to: Int,
    ) = store.accept(FoldersStore.Intent.Move(from = from, to = to))

    fun onCommitFolderOrder() = store.accept(FoldersStore.Intent.CommitOrder)

    fun onEditFolder(folder: Folder) {
        editingState.value = folder
        onLoadShared(folder.id)
    }

    fun onNewFolder() {
        val nextId = (state.value.userFolders.maxOfOrNull { it.id } ?: 1) + 1
        editingState.value = Folder(id = nextId, title = "")
        clearShared()
    }

    fun onChangeFolder(folder: Folder) {
        editingState.value = folder
    }

    fun onSaveEdit() {
        val draft = editingState.value ?: return
        editingState.value = null
        clearShared()
        store.accept(FoldersStore.Intent.Save(draft))
    }

    fun onDeleteEdit() {
        val draft = editingState.value ?: return
        editingState.value = null
        clearShared()
        store.accept(FoldersStore.Intent.Delete(draft.id))
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    init {
        lifecycle.doOnDestroy { scope.cancel() }
    }

    /** Shared-folder (chatlist) state for the folder open in the editor. */
    data class SharedFolderState(
        val folderId: Int,
        val loading: Boolean = true,
        val rights: SharedFolderRights? = null,
        val invites: List<SharedFolderInvite> = emptyList(),
        val inviteChats: List<SharedFolderChat> = emptyList(),
        /** New chats in a joined shared folder; null until loaded. */
        val updates: List<SharedFolderChat>? = null,
        val error: TelegramError? = null,
    )

    private val sharedState = MutableStateFlow<SharedFolderState?>(null)
    val shared: StateFlow<SharedFolderState?> = sharedState.asStateFlow()

    private var loadSharedJob: Job? = null

    private fun clearShared() {
        loadSharedJob?.cancel()
        loadSharedJob = null
        sharedState.value = null
    }

    /** Loads invite rights, then invites (owner) or updates (joined member). */
    override fun onLoadShared(folderId: Int) {
        if (editingState.value?.id != folderId) return
        if (folderId <= 1) {
            clearShared()
            return
        }
        loadSharedJob?.cancel()
        sharedState.value = SharedFolderState(folderId = folderId)
        loadSharedJob = scope.launch {
            when (val rights = client.getSharedFolderRights(folderId)) {
                is Outcome.Err -> {
                    if (!isActive) return@launch
                    updateShared(folderId) {
                        it.copy(loading = false, error = rights.telegramError)
                    }
                }

                is Outcome.Ok -> {
                    if (!isActive) return@launch
                    if (sharedState.value?.folderId != folderId) return@launch
                    sharedState.value = SharedFolderState(
                        folderId = folderId,
                        loading = false,
                        rights = rights.value,
                    )
                    when {
                        rights.value.hasMyInvites -> reloadInvites(folderId)
                        rights.value.shared -> reloadUpdates(folderId)
                        else -> Unit
                    }
                }
            }
        }
    }

    private suspend fun reloadInvites(folderId: Int) {
        when (val result = client.getSharedFolderInvites(folderId)) {
            is Outcome.Ok -> {
                updateShared(folderId) {
                    it.copy(
                        invites = result.value.invites,
                        inviteChats = result.value.chats,
                        error = null,
                    )
                }
            }

            is Outcome.Err -> {
                updateShared(folderId) { it.copy(error = result.telegramError) }
            }
        }
    }

    private suspend fun reloadUpdates(folderId: Int) {
        when (val result = client.getSharedFolderUpdates(folderId)) {
            is Outcome.Ok -> {
                updateShared(folderId) { it.copy(updates = result.value, error = null) }
            }

            is Outcome.Err -> {
                updateShared(folderId) { it.copy(error = result.telegramError) }
            }
        }
    }

    private fun updateShared(
        folderId: Int,
        change: (SharedFolderState) -> SharedFolderState,
    ) {
        val current = sharedState.value ?: return
        if (current.folderId != folderId) return
        sharedState.value = change(current)
    }

    override suspend fun onCreateSharedInvite(
        folderId: Int,
        title: String,
        chatIds: List<PeerId>,
    ): Outcome<SharedFolderInvite> {
        val result = client.exportSharedFolderInvite(folderId, title, chatIds)
        if (result is Outcome.Ok) {
            // The folder is a shared folder now; refresh the list and the draft.
            editingState.value?.takeIf { it.id == folderId }?.let { draft ->
                editingState.value = draft.copy(shared = true)
            }
            store.accept(FoldersStore.Intent.Refresh)
            onLoadShared(folderId)
        }
        return result
    }

    override suspend fun onEditSharedInvite(
        folderId: Int,
        slug: String,
        title: String?,
        chatIds: List<PeerId>?,
    ): Outcome<SharedFolderInvite> {
        val result = client.editSharedFolderInvite(folderId, slug, title, chatIds)
        if (result is Outcome.Ok) reloadInvites(folderId)
        return result
    }

    override suspend fun onDeleteSharedInvite(
        folderId: Int,
        slug: String,
    ): Outcome<Unit> {
        val result = client.deleteSharedFolderInvite(folderId, slug)
        if (result is Outcome.Ok) reloadInvites(folderId)
        return result
    }

    override suspend fun onJoinSharedUpdates(
        folderId: Int,
        chatIds: List<PeerId>,
    ): Outcome<Unit> {
        val result = client.joinSharedFolderUpdates(folderId, chatIds)
        if (result is Outcome.Ok) {
            reloadUpdates(folderId)
            store.accept(FoldersStore.Intent.Refresh)
        }
        return result
    }

    override suspend fun onHideSharedUpdates(folderId: Int): Outcome<Unit> {
        val result = client.hideSharedFolderUpdates(folderId)
        if (result is Outcome.Ok) {
            updateShared(folderId) { it.copy(updates = emptyList(), error = null) }
        }
        return result
    }

    override suspend fun onLoadLeaveSuggestions(
        folderId: Int,
    ): Outcome<List<SharedFolderChat>> = client.getSharedFolderLeaveSuggestions(folderId)

    override suspend fun onLeaveSharedFolder(
        folderId: Int,
        chatIds: List<PeerId>,
    ): Outcome<Unit> {
        val result = client.leaveSharedFolder(folderId, chatIds)
        if (result is Outcome.Ok) {
            if (sharedState.value?.folderId == folderId) clearShared()
            if (editingState.value?.id == folderId) editingState.value = null
            store.accept(FoldersStore.Intent.Refresh)
        }
        return result
    }

    /** Closes the editor when it is open. Returns true when the back press was consumed. */
    fun onCancelEdit(): Boolean {
        if (editingState.value == null) return false
        editingState.value = null
        clearShared()
        return true
    }
}

/** Shared-folder operations the folder editor drives; implemented by [FoldersComponent]. */
interface SharedFolderActions {
    fun onLoadShared(folderId: Int)

    suspend fun onCreateSharedInvite(
        folderId: Int,
        title: String,
        chatIds: List<PeerId>,
    ): Outcome<SharedFolderInvite>

    suspend fun onEditSharedInvite(
        folderId: Int,
        slug: String,
        title: String?,
        chatIds: List<PeerId>?,
    ): Outcome<SharedFolderInvite>

    suspend fun onDeleteSharedInvite(
        folderId: Int,
        slug: String,
    ): Outcome<Unit>

    suspend fun onJoinSharedUpdates(
        folderId: Int,
        chatIds: List<PeerId>,
    ): Outcome<Unit>

    suspend fun onHideSharedUpdates(folderId: Int): Outcome<Unit>

    suspend fun onLoadLeaveSuggestions(folderId: Int): Outcome<List<SharedFolderChat>>

    suspend fun onLeaveSharedFolder(
        folderId: Int,
        chatIds: List<PeerId>,
    ): Outcome<Unit>
}
