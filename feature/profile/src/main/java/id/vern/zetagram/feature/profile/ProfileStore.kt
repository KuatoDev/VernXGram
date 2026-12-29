package id.vern.zetagram.feature.profile

import com.arkivanov.mvikotlin.core.store.Reducer
import com.arkivanov.mvikotlin.core.store.SimpleBootstrapper
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.CoroutineExecutor
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.common.telegram.TelegramError
import id.vern.zetagram.core.database.SessionMetadataStore
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.ChatInviteImporter
import id.vern.zetagram.core.models.ChatInviteLink
import id.vern.zetagram.core.models.GroupAdminRights
import id.vern.zetagram.core.models.GroupBannedRights
import id.vern.zetagram.core.models.GroupManagementState
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.Profile
import id.vern.zetagram.core.models.ProfileMember
import id.vern.zetagram.core.models.ProfileTab
import id.vern.zetagram.core.models.ProfileTabCounts
import id.vern.zetagram.core.models.UploadItem
import id.vern.zetagram.network.bridge.MtprotoClient

/** A selectable section of the profile screen. */
sealed interface ProfilePanel {
    /** Group members or channel subscribers/administrators. */
    data object Members : ProfilePanel

    /** Photos/videos, files, links, GIFs, voice, or music. */
    data class SharedMedia(val tab: ProfileTab) : ProfilePanel

    /** Groups and channels shared with a user. */
    data object CommonGroups : ProfilePanel

    /** Invite links and join requests; admins with the invite right only. */
    data object Invites : ProfilePanel
}

interface ProfileStore : Store<ProfileStore.Intent, ProfileStore.State, Nothing> {
    sealed interface Intent {
        data object Refresh : Intent
        data class SelectPanel(val panel: ProfilePanel) : Intent
        data class LoadMore(val panel: ProfilePanel) : Intent
        data class SaveSelfProfile(
            val firstName: String,
            val lastName: String,
            val bio: String,
            val username: String,
            val photo: UploadItem?,
        ) : Intent

        data object ClearEditError : Intent
        data class SetInvitesRevoked(val revoked: Boolean) : Intent
        data object LoadMoreInvites : Intent
        data class CreateInvite(
            val title: String?,
            val expireDate: Int?,
            val usageLimit: Int?,
            val requestNeeded: Boolean,
        ) : Intent

        data class EditInvite(
            val link: String,
            val title: String?,
            val expireDate: Int?,
            val usageLimit: Int?,
            val requestNeeded: Boolean?,
            val revoked: Boolean,
        ) : Intent

        data class DeleteInvite(val link: String) : Intent
        data class OpenImporters(val link: String?) : Intent
        data object LoadMoreImporters : Intent
        data object CloseImporters : Intent
        data object LoadMoreJoinRequests : Intent
        data class ResolveJoinRequest(val userId: PeerId, val approved: Boolean) : Intent
        data class ResolveAllJoinRequests(val approved: Boolean) : Intent
        data object ClearInviteError : Intent

        data class SaveGroupEdit(
            val title: String?,
            val about: String?,
            val username: String?,
            val photo: UploadItem?,
        ) : Intent

        data class AddMembers(val memberIds: List<PeerId>) : Intent
        data class RemoveMember(val userId: PeerId, val revokeHistory: Boolean) : Intent
        data class SetChannelAdmin(
            val userId: PeerId,
            val rights: GroupAdminRights,
            val rank: String?,
        ) : Intent

        data class SetGroupAdmin(val userId: PeerId, val isAdmin: Boolean) : Intent
        data class SetRestrictions(
            val userId: PeerId,
            val rights: GroupBannedRights,
        ) : Intent

        data class SetDefaultRestrictions(val rights: GroupBannedRights) : Intent
        data class TransferOwnership(val userId: PeerId, val password: String) : Intent
        data class SetForum(val enabled: Boolean, val tabs: Boolean) : Intent
        data object ClearManagementError : Intent

        data object BlockUser : Intent

        data object UnblockUser : Intent

        data class AddContact(
            val firstName: String,
            val lastName: String,
        ) : Intent

        data object ClearActionError : Intent
    }

    data class State(
        val peerId: PeerId,
        val profile: Profile? = null,
        val loading: Boolean = false,
        val error: TelegramError? = null,
        val tabCounts: ProfileTabCounts = ProfileTabCounts(),
        val panels: List<ProfilePanel> = emptyList(),
        val selectedPanel: ProfilePanel? = null,
        /** True once the user picks a panel, so automatic selection stops overriding it. */
        val explicitSelection: Boolean = false,
        val sharedMedia: Map<ProfileTab, List<Message>> = emptyMap(),
        val sharedMediaLoading: Set<ProfileTab> = emptySet(),
        val sharedMediaEnd: Set<ProfileTab> = emptySet(),
        val sharedMediaError: TelegramError? = null,
        val members: List<ProfileMember> = emptyList(),
        val membersTotal: Int = 0,
        val membersLoading: Boolean = false,
        val membersEnd: Boolean = false,
        /** `null` while unknown; `false` when the server refuses to list participants. */
        val membersAvailable: Boolean? = null,
        val commonChats: List<Chat> = emptyList(),
        val commonChatsCount: Int = 0,
        val commonChatsLoading: Boolean = false,
        val editSaving: Boolean = false,
        val editError: String? = null,
        val editSavedCount: Int = 0,
        /** `null` while unknown; invite management shows only on `true`. */
        val canManageInvites: Boolean? = null,
        val invites: List<ChatInviteLink> = emptyList(),
        val invitesCount: Int = 0,
        val invitesLoading: Boolean = false,
        val invitesRevokedShown: Boolean = false,
        val inviteBusy: Boolean = false,
        val inviteError: String? = null,
        val joinRequests: List<ChatInviteImporter> = emptyList(),
        val joinRequestsCount: Int = 0,
        val joinRequestsLoading: Boolean = false,
        val importersOpen: Boolean = false,
        val importersLink: String? = null,
        val importers: List<ChatInviteImporter> = emptyList(),
        val importersCount: Int = 0,
        val importersLoading: Boolean = false,
        val importersError: String? = null,
        val inviteMutationCount: Int = 0,
        val management: GroupManagementState? = null,
        val managementSaving: Boolean = false,
        val managementError: String? = null,
        val managementSavedCount: Int = 0,
        val missingInviteeIds: List<PeerId> = emptyList(),
        val actionSaving: Boolean = false,
        val actionError: String? = null,
        val contactSavedCount: Int = 0,
    )
}

internal class ProfileStoreFactory(
    private val storeFactory: StoreFactory,
    private val client: MtprotoClient,
    private val sessionStore: SessionMetadataStore?,
    private val peerId: PeerId,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    fun create(): ProfileStore = object : ProfileStore,
        Store<ProfileStore.Intent, ProfileStore.State, Nothing> by storeFactory.create(
            name = "ProfileStore",
            initialState = ProfileStore.State(peerId = peerId),
            bootstrapper = SimpleBootstrapper(Unit),
            executorFactory = ::ExecutorImpl,
            reducer = ReducerImpl,
        ) {}

    private sealed interface Msg {
        data class Loading(val value: Boolean) : Msg
        data class CachedHydrated(
            val profile: Profile,
            val tabCounts: ProfileTabCounts?,
            val members: List<ProfileMember>,
            val membersTotal: Int,
            val membersEnd: Boolean,
            val hasMembers: Boolean,
            val sharedMedia: Map<ProfileTab, List<Message>>,
            val commonChats: List<Chat>,
        ) : Msg
        data class ProfileLoaded(val profile: Profile) : Msg
        data class Error(val value: TelegramError?) : Msg
        data class TabCounts(val value: ProfileTabCounts) : Msg
        data class PanelSelected(val panel: ProfilePanel, val explicit: Boolean = false) : Msg
        data class SharedMediaLoading(val tab: ProfileTab, val value: Boolean) : Msg
        data class SharedMediaPage(
            val tab: ProfileTab,
            val messages: List<Message>,
            val end: Boolean,
            val replace: Boolean = false,
        ) : Msg

        data class SharedMediaError(val value: TelegramError?) : Msg
        data class MembersLoading(val value: Boolean) : Msg
        data class MembersLoaded(
            val members: List<ProfileMember>,
            val total: Int,
            val appended: Boolean,
            val end: Boolean,
        ) : Msg

        data class MembersUnavailable(val value: Boolean) : Msg
        data class CommonChatsLoading(val value: Boolean) : Msg
        data class CommonChatsLoaded(val chats: List<Chat>, val total: Int) : Msg
        data class EditSaving(val value: Boolean) : Msg
        data class EditError(val value: String?) : Msg
        data object EditSaved : Msg
        data class CanManageInvites(val value: Boolean) : Msg
        data class InvitesLoading(val value: Boolean) : Msg
        data class InvitesRevokedShown(val value: Boolean) : Msg
        data class InvitesLoaded(
            val invites: List<ChatInviteLink>,
            val count: Int,
            val appended: Boolean,
        ) : Msg

        data class InviteBusy(val value: Boolean) : Msg
        data class InviteError(val value: String?) : Msg
        data class JoinRequestsLoading(val value: Boolean) : Msg
        data class JoinRequestsLoaded(
            val requests: List<ChatInviteImporter>,
            val count: Int,
            val appended: Boolean,
        ) : Msg

        data class ImportersOpened(val link: String?) : Msg
        data object ImportersClosed : Msg
        data class ImportersLoading(val value: Boolean) : Msg
        data class ImportersLoaded(
            val importers: List<ChatInviteImporter>,
            val count: Int,
            val appended: Boolean,
        ) : Msg

        data class ImportersError(val value: String?) : Msg
        data object InviteMutated : Msg
        data class ManagementLoaded(val value: GroupManagementState?) : Msg
        data class ManagementSaving(val value: Boolean) : Msg
        data class ManagementError(val value: String?) : Msg
        data class ManagementSaved(val missingInviteeIds: List<PeerId>) : Msg
        data class ActionSaving(val value: Boolean) : Msg
        data class ActionError(val value: String?) : Msg
        data class BlockedChanged(val blocked: Boolean) : Msg
        data object ContactSaved : Msg
    }

    private inner class ExecutorImpl :
        CoroutineExecutor<ProfileStore.Intent, Unit, ProfileStore.State, Msg, Nothing>() {
        private var invitesLoadGeneration = 0

        override fun executeAction(action: Unit) {
            load(initial = true)
        }

        override fun executeIntent(intent: ProfileStore.Intent) {
            when (intent) {
                ProfileStore.Intent.Refresh -> load(initial = false)
                is ProfileStore.Intent.SelectPanel -> select(intent.panel)
                is ProfileStore.Intent.LoadMore -> when (val panel = intent.panel) {
                    is ProfilePanel.SharedMedia -> loadMediaPage(panel.tab, reset = false)
                    ProfilePanel.Members -> loadMembers(reset = false)
                    ProfilePanel.CommonGroups -> Unit
                    ProfilePanel.Invites -> loadInvites(reset = false)
                }
                is ProfileStore.Intent.SaveSelfProfile -> saveSelfProfile(intent)
                ProfileStore.Intent.ClearEditError -> dispatch(Msg.EditError(null))
                is ProfileStore.Intent.SetInvitesRevoked -> {
                    dispatch(Msg.InvitesRevokedShown(intent.revoked))
                    loadInvites(reset = true, revoked = intent.revoked)
                }

                ProfileStore.Intent.LoadMoreInvites -> loadInvites(reset = false)
                is ProfileStore.Intent.CreateInvite -> mutateInvite {
                    client.exportChatInvite(
                        resolvedQueryPeerId(),
                        intent.title,
                        intent.expireDate,
                        intent.usageLimit,
                        intent.requestNeeded,
                    )
                }

                is ProfileStore.Intent.EditInvite -> mutateInvite {
                    client.editChatInvite(
                        resolvedQueryPeerId(),
                        intent.link,
                        intent.title,
                        intent.expireDate,
                        intent.usageLimit,
                        intent.requestNeeded,
                        intent.revoked,
                    )
                }

                is ProfileStore.Intent.DeleteInvite -> mutateInvite {
                    client.deleteChatInvite(resolvedQueryPeerId(), intent.link)
                }

                is ProfileStore.Intent.OpenImporters -> {
                    dispatch(Msg.ImportersOpened(intent.link))
                    loadImporters(reset = true, link = intent.link)
                }

                ProfileStore.Intent.LoadMoreImporters -> loadImporters(reset = false)
                ProfileStore.Intent.CloseImporters -> dispatch(Msg.ImportersClosed)
                ProfileStore.Intent.LoadMoreJoinRequests -> loadJoinRequests(reset = false)
                is ProfileStore.Intent.ResolveJoinRequest -> mutateInvite {
                    client.resolveChatJoinRequest(
                        resolvedQueryPeerId(),
                        intent.userId,
                        intent.approved,
                    )
                }

                is ProfileStore.Intent.ResolveAllJoinRequests -> mutateInvite {
                    client.resolveAllChatJoinRequests(
                        resolvedQueryPeerId(),
                        null,
                        intent.approved,
                    )
                }

                ProfileStore.Intent.ClearInviteError -> dispatch(Msg.InviteError(null))
                is ProfileStore.Intent.SaveGroupEdit -> saveGroupEdit(intent)
                is ProfileStore.Intent.AddMembers -> addMembers(intent.memberIds)
                is ProfileStore.Intent.RemoveMember -> managementWrite(
                    "removeGroupMember",
                    { it.isBasicGroup && it.canRemoveMembers },
                ) {
                    client.removeGroupMember(peerId, intent.userId, intent.revokeHistory)
                }

                is ProfileStore.Intent.SetChannelAdmin -> managementWrite(
                    "setChannelAdmin",
                    { !it.isBasicGroup && it.canAddAdmins && adminTargetAllowed(intent.userId) },
                ) {
                    client.setChannelAdmin(peerId, intent.userId, intent.rights, intent.rank)
                }

                is ProfileStore.Intent.SetGroupAdmin -> managementWrite(
                    "setGroupAdmin",
                    { it.isBasicGroup && it.canAddAdmins && adminTargetAllowed(intent.userId) },
                ) {
                    client.setGroupAdmin(peerId, intent.userId, intent.isAdmin)
                }

                is ProfileStore.Intent.SetRestrictions -> managementWrite(
                    "setChannelRestrictions",
                    { it.canRestrictMembers },
                ) {
                    client.setChannelRestrictions(peerId, intent.userId, intent.rights)
                }

                is ProfileStore.Intent.SetDefaultRestrictions -> managementWrite(
                    "setDefaultRestrictions",
                    { it.canEditDefaultRestrictions },
                ) {
                    client.setDefaultRestrictions(peerId, intent.rights)
                }

                is ProfileStore.Intent.TransferOwnership -> managementWrite(
                    "transferGroupOwnership",
                    { it.canTransferOwnership },
                ) {
                    client.transferGroupOwnership(peerId, intent.userId, intent.password)
                }

                is ProfileStore.Intent.SetForum -> managementWrite(
                    "setForumEnabled",
                    { it.canToggleForum },
                ) {
                    client.setForumEnabled(peerId, intent.enabled, intent.tabs)
                }

                ProfileStore.Intent.ClearManagementError ->
                    dispatch(Msg.ManagementError(null))
                ProfileStore.Intent.BlockUser -> setBlocked(blocked = true)
                ProfileStore.Intent.UnblockUser -> setBlocked(blocked = false)
                is ProfileStore.Intent.AddContact -> addContact(intent)
                ProfileStore.Intent.ClearActionError -> dispatch(Msg.ActionError(null))
            }
        }

        private fun saveSelfProfile(intent: ProfileStore.Intent.SaveSelfProfile) {
            val profile = state().profile
            if (profile == null || !profile.isSelf || state().editSaving) return
            dispatch(Msg.EditSaving(true))
            dispatch(Msg.EditError(null))
            scope.launch {
                var applied = false
                suspend fun step(result: Outcome<Unit>): Boolean = when (result) {
                    is Outcome.Ok -> {
                        applied = true
                        true
                    }

                    is Outcome.Err -> {
                        dispatch(Msg.EditError(result.message))
                        false
                    }
                }
                val firstName = intent.firstName.trim()
                val lastName = intent.lastName.trim()
                val username = intent.username.trim().removePrefix("@").trim()
                val nameChanged = firstName != profile.firstName.orEmpty().trim() ||
                    lastName != profile.lastName.orEmpty().trim()
                val ok = (!nameChanged || step(client.updateSelfName(firstName, lastName))) &&
                    (intent.bio == profile.about.orEmpty() || step(client.updateSelfBio(intent.bio))) &&
                    (username == profile.username.orEmpty() || step(client.updateSelfUsername(username))) &&
                    (intent.photo == null || step(client.uploadSelfPhoto(intent.photo)))
                dispatch(Msg.EditSaving(false))
                if (ok) dispatch(Msg.EditSaved)
                if (ok || applied) load(initial = false)
            }
        }

        private fun loadManagement() {
            val kind = state().profile?.kind
            if (kind != "chat" && kind != "group" && kind != "channel") {
                dispatch(Msg.ManagementLoaded(null))
                return
            }
            scope.launch {
                when (val result = client.getGroupManagementState(peerId)) {
                    is Outcome.Ok -> dispatch(Msg.ManagementLoaded(result.value))
                    // No rights read, no management options: never guess rights.
                    is Outcome.Err -> dispatch(Msg.ManagementLoaded(null))
                }
            }
        }

        /**
         * Admin-target gate, checked again in the executor: the owner and
         * oneself are never targets, and a non-creator cannot edit or demote
         * an administrator promoted by someone else. An unknown target (not
         * in the loaded member list) stays the server's call.
         */
        private fun adminTargetAllowed(userId: PeerId): Boolean {
            val management = state().management ?: return false
            if (userId == management.selfId) return false
            val target = state().members.firstOrNull { it.id == userId } ?: return true
            if (target.isOwner) return false
            return !(target.isAdmin && !management.creator)
        }

        private fun managementWrite(
            operation: String,
            allowed: (GroupManagementState) -> Boolean,
            block: suspend () -> Outcome<Unit>,
        ) {
            val management = state().management
            if (management == null || !allowed(management)) {
                dispatch(Msg.ManagementError("$operation failed: no right"))
                return
            }
            if (state().managementSaving) return
            dispatch(Msg.ManagementSaving(true))
            dispatch(Msg.ManagementError(null))
            scope.launch {
                when (val result = block()) {
                    is Outcome.Ok -> {
                        dispatch(Msg.ManagementSaved(emptyList()))
                        load(initial = false)
                    }

                    is Outcome.Err -> dispatch(Msg.ManagementError(result.message))
                }
                dispatch(Msg.ManagementSaving(false))
            }
        }

        private fun saveGroupEdit(intent: ProfileStore.Intent.SaveGroupEdit) {
            val management = state().management
            val denied = when {
                management == null -> "saveGroupEdit"
                intent.title != null && !management.canChangeInfo -> "setGroupTitle"
                intent.photo != null && !management.canChangeInfo -> "setGroupPhoto"
                intent.about != null && !management.canChangeAbout -> "setGroupAbout"
                intent.username != null && !management.canSetPublicUsername ->
                    "setGroupUsername"

                else -> null
            }
            if (denied != null) {
                dispatch(Msg.ManagementError("$denied failed: no right"))
                return
            }
            if (state().managementSaving) return
            dispatch(Msg.ManagementSaving(true))
            dispatch(Msg.ManagementError(null))
            scope.launch {
                var applied = false
                suspend fun step(result: Outcome<Unit>): Boolean = when (result) {
                    is Outcome.Ok -> {
                        applied = true
                        true
                    }

                    is Outcome.Err -> {
                        dispatch(Msg.ManagementError(result.message))
                        false
                    }
                }
                val ok = (intent.title == null ||
                    step(client.setGroupTitle(peerId, intent.title))) &&
                    (intent.about == null || step(client.setGroupAbout(peerId, intent.about))) &&
                    (intent.username == null ||
                        step(client.setGroupUsername(peerId, intent.username))) &&
                    (intent.photo == null || step(client.setGroupPhoto(peerId, intent.photo)))
                dispatch(Msg.ManagementSaving(false))
                if (ok) dispatch(Msg.ManagementSaved(emptyList()))
                if (ok || applied) load(initial = false)
            }
        }

        private fun addMembers(memberIds: List<PeerId>) {
            val management = state().management
            if (management == null || !management.canAddMembers) {
                val operation = if (management?.isBasicGroup == true) {
                    "addGroupMember"
                } else {
                    "inviteChannelMembers"
                }
                dispatch(Msg.ManagementError("$operation failed: no right"))
                return
            }
            if (state().managementSaving || memberIds.isEmpty()) return
            dispatch(Msg.ManagementSaving(true))
            dispatch(Msg.ManagementError(null))
            scope.launch {
                val missing = mutableListOf<PeerId>()
                var failure: String? = null
                if (management.isBasicGroup) {
                    for (memberId in memberIds) {
                        when (val result = client.addGroupMember(peerId, memberId, 100)) {
                            is Outcome.Ok -> missing += result.value
                            is Outcome.Err -> {
                                failure = result.message
                                break
                            }
                        }
                    }
                } else {
                    when (val result = client.inviteChannelMembers(peerId, memberIds)) {
                        is Outcome.Ok -> missing += result.value
                        is Outcome.Err -> failure = result.message
                    }
                }
                dispatch(Msg.ManagementSaving(false))
                if (failure == null) {
                    dispatch(Msg.ManagementSaved(missing))
                } else {
                    dispatch(Msg.ManagementError(failure))
                }
                load(initial = false)
            }
        }

        private fun setBlocked(blocked: Boolean) {
            val profile = state().profile ?: return
            if (profile.isSelf || profile.id.value <= 0 || state().actionSaving) return
            dispatch(Msg.ActionSaving(true))
            dispatch(Msg.ActionError(null))
            scope.launch {
                val result = if (blocked) {
                    client.blockUser(profile.id)
                } else {
                    client.unblockUser(profile.id)
                }
                dispatch(Msg.ActionSaving(false))
                when (result) {
                    is Outcome.Ok -> {
                        dispatch(Msg.BlockedChanged(blocked))
                        load(initial = false)
                    }

                    is Outcome.Err -> dispatch(Msg.ActionError(result.message))
                }
            }
        }

        private fun addContact(intent: ProfileStore.Intent.AddContact) {
            val profile = state().profile ?: return
            if (profile.isSelf || profile.id.value <= 0 || state().actionSaving) return
            if (intent.firstName.isBlank()) {
                dispatch(Msg.ActionError("contact first name required"))
                return
            }
            dispatch(Msg.ActionSaving(true))
            dispatch(Msg.ActionError(null))
            scope.launch {
                val result = client.addContact(
                    profile.id,
                    intent.firstName.trim(),
                    intent.lastName.trim(),
                )
                dispatch(Msg.ActionSaving(false))
                when (result) {
                    is Outcome.Ok -> {
                        dispatch(Msg.ContactSaved)
                        load(initial = false)
                    }

                    is Outcome.Err -> dispatch(Msg.ActionError(result.message))
                }
            }
        }

        private suspend fun resolvedCachePeerId(): Long = when {
            peerId.value != 0L -> peerId.value
            else -> sessionStore?.readAuthorizedUserId()?.value ?: 0L
        }

        private suspend fun resolvedStoragePeerId(): Long =
            state().profile?.id?.value?.takeIf { it != 0L } ?: resolvedCachePeerId()

        /**
         * Peer for server queries. The own profile opens with the self alias `0`, which only
         * `getProfile` resolves natively; search and counters need the real user id (the Saved
         * Messages peer), so resolve the alias from the loaded profile or the authorized id.
         */
        private suspend fun resolvedQueryPeerId(): PeerId = when {
            peerId.value != 0L -> peerId
            else -> state().profile?.id?.takeIf { it.value != 0L }
                ?: sessionStore?.readAuthorizedUserId()?.takeIf { it.value != 0L }
                ?: peerId
        }

        private fun load(initial: Boolean) {
            dispatch(Msg.Error(null))
            scope.launch {
                val cachedProfile = if (initial && sessionStore != null) {
                    val cachePeerId = resolvedCachePeerId()
                    val profile = if (cachePeerId != 0L) sessionStore.readProfile(cachePeerId) else null
                    if (profile != null) {
                        val countsDeferred = async { sessionStore.readProfileTabCounts(cachePeerId) }
                        val membersDeferred = async { sessionStore.readProfileMembers(cachePeerId) }
                        val mediaDeferred = async { sessionStore.readProfileMedia(cachePeerId) }
                        val commonDeferred = async { sessionStore.readProfileCommonChats(cachePeerId) }
                        val cachedMembers = membersDeferred.await()
                        val cachedMedia = mediaDeferred.await()?.filterValues { it.isNotEmpty() }.orEmpty()
                        val cachedCommon = commonDeferred.await()?.takeIf { it.isNotEmpty() }.orEmpty()
                        dispatch(
                            Msg.CachedHydrated(
                                profile = profile,
                                tabCounts = countsDeferred.await(),
                                members = cachedMembers?.members.orEmpty(),
                                membersTotal = cachedMembers?.count ?: 0,
                                membersEnd = cachedMembers != null && cachedMembers.members.size < MEMBER_PAGE_SIZE,
                                hasMembers = cachedMembers != null,
                                sharedMedia = cachedMedia,
                                commonChats = cachedCommon,
                            ),
                        )
                    }
                    profile
                } else {
                    null
                }
                if (cachedProfile == null) dispatch(Msg.Loading(true))
                val profileRequest = async { client.getProfile(peerId) }
                var countsSkippedForSelfAlias = false
                val countsRequest = async {
                    val queryPeerId = resolvedQueryPeerId()
                    // Self alias unresolved yet: wait for the profile's real id below instead
                    // of sending a counters query the server side cannot resolve.
                    if (queryPeerId.value == 0L) {
                        countsSkippedForSelfAlias = true
                        null
                    } else {
                        loadTabCounts(queryPeerId)
                    }
                }
                val result = profileRequest.await()
                val profile = (result as? Outcome.Ok)?.value ?: cachedProfile
                if (profile == null) {
                    countsRequest.cancel()
                    if (result is Outcome.Err) dispatch(Msg.Error(result.telegramError))
                    dispatch(Msg.Loading(false))
                    return@launch
                }
                if (result is Outcome.Ok) {
                    dispatch(Msg.ProfileLoaded(result.value))
                    withContext(ioDispatcher) { sessionStore?.upsertProfile(result.value) }
                }
                // Carry values locally: the reducer has not necessarily applied the
                // dispatches above by the time follow-up work starts.
                // Counts run concurrently but only affect automatic panel selection.
                val counts = countsRequest.await()
                    ?: if (countsSkippedForSelfAlias && profile.id.value != 0L) {
                        loadTabCounts(profile.id)
                    } else {
                        null
                    }
                if (counts != null) {
                    val storagePeerId = profile.id.value.takeIf { it != 0L } ?: resolvedCachePeerId()
                    if (storagePeerId != 0L) {
                        withContext(ioDispatcher) {
                            sessionStore?.saveProfileTabCounts(storagePeerId, counts)
                        }
                    }
                }
                loadPanelsForPeer(profile, counts)
                loadManagement()
                dispatch(Msg.Loading(false))
            }
        }

        private suspend fun loadTabCounts(queryPeerId: PeerId): ProfileTabCounts? {
            return when (val result = client.getProfileTabCounts(queryPeerId)) {
                is Outcome.Ok -> {
                    dispatch(Msg.TabCounts(result.value))
                    result.value
                }

                is Outcome.Err -> null
            }
        }

        /**
         * Loads the member list for groups and for channels that allow it, plus the shared
         * groups of a user, then opens the first useful panel.
         */
        private fun loadPanelsForPeer(profile: Profile, counts: ProfileTabCounts?) {
            if (profile.kind == "chat" || profile.kind == "group" || (profile.kind == "channel" && profile.canViewParticipants == true)) {
                loadMembers(reset = true)
            }
            if (!profile.isSelf && !profile.isBot && (profile.commonChatsCount ?: 0) > 0) {
                loadCommonChats()
            }
            checkInviteRights(profile)
            val membersPanel =
                profile.kind == "chat" || profile.kind == "group" || (profile.kind == "channel" && profile.canViewParticipants == true)
            if (!membersPanel && counts != null) {
                counts.visibleTabs().firstOrNull()?.let { tab ->
                    loadMediaPage(tab, reset = true)
                }
            }
        }

        private fun checkInviteRights(profile: Profile) {
            if (profile.kind !in setOf("chat", "group", "channel")) return
            scope.launch {
                when (val result = client.canManageInvites(resolvedQueryPeerId())) {
                    is Outcome.Ok -> {
                        dispatch(Msg.CanManageInvites(result.value))
                        val current = state()
                        if (result.value &&
                            (current.selectedPanel == ProfilePanel.Invites ||
                                (current.invites.isEmpty() && current.joinRequests.isEmpty()))
                        ) {
                            loadInvites(reset = true)
                            loadJoinRequests(reset = true)
                        }
                    }

                    is Outcome.Err -> dispatch(Msg.CanManageInvites(false))
                }
            }
        }

        private fun loadInvites(reset: Boolean, revoked: Boolean = state().invitesRevokedShown) {
            if (!reset && state().invitesLoading) return
            val generation = ++invitesLoadGeneration
            val last = if (reset) null else state().invites.lastOrNull { it.link.isNotBlank() }
            dispatch(Msg.InvitesLoading(true))
            scope.launch {
                val result = client.getChatInvites(
                    chatId = resolvedQueryPeerId(),
                    revoked = revoked,
                    offsetDate = last?.date,
                    offsetLink = last?.link,
                    limit = INVITE_PAGE_SIZE,
                )
                if (generation != invitesLoadGeneration) return@launch
                when (result) {
                    is Outcome.Ok -> dispatch(
                        Msg.InvitesLoaded(result.value.invites, result.value.count, !reset),
                    )

                    is Outcome.Err -> dispatch(Msg.InviteError(result.message))
                }
                dispatch(Msg.InvitesLoading(false))
            }
        }

        private fun loadJoinRequests(reset: Boolean) {
            if (state().joinRequestsLoading) return
            val last = if (reset) null else state().joinRequests.lastOrNull()
            dispatch(Msg.JoinRequestsLoading(true))
            scope.launch {
                when (
                    val result = client.getChatInviteImporters(
                        chatId = resolvedQueryPeerId(),
                        link = null,
                        requested = true,
                        offsetDate = last?.date,
                        offsetUserId = last?.userId,
                        limit = INVITE_PAGE_SIZE,
                    )
                ) {
                    is Outcome.Ok -> dispatch(
                        Msg.JoinRequestsLoaded(
                            result.value.importers,
                            result.value.count,
                            !reset,
                        ),
                    )

                    is Outcome.Err -> dispatch(Msg.InviteError(result.message))
                }
                dispatch(Msg.JoinRequestsLoading(false))
            }
        }

        private fun loadImporters(reset: Boolean, link: String? = state().importersLink) {
            if (state().importersLoading) return
            val last = if (reset) null else state().importers.lastOrNull()
            dispatch(Msg.ImportersError(null))
            dispatch(Msg.ImportersLoading(true))
            scope.launch {
                when (
                    val result = client.getChatInviteImporters(
                        chatId = resolvedQueryPeerId(),
                        link = link,
                        requested = false,
                        offsetDate = last?.date,
                        offsetUserId = last?.userId,
                        limit = INVITE_PAGE_SIZE,
                    )
                ) {
                    is Outcome.Ok -> {
                        dispatch(Msg.ImportersError(null))
                        dispatch(
                            Msg.ImportersLoaded(
                                result.value.importers,
                                result.value.count,
                                !reset,
                            ),
                        )
                    }

                    is Outcome.Err -> dispatch(Msg.ImportersError(result.message))
                }
                dispatch(Msg.ImportersLoading(false))
            }
        }

        private fun <T> mutateInvite(block: suspend () -> Outcome<T>) {
            if (state().inviteBusy) return
            dispatch(Msg.InviteBusy(true))
            dispatch(Msg.InviteError(null))
            scope.launch {
                when (val result = block()) {
                    is Outcome.Ok -> {
                        dispatch(Msg.InviteMutated)
                        loadInvites(reset = true)
                        loadJoinRequests(reset = true)
                    }

                    is Outcome.Err -> dispatch(Msg.InviteError(result.message))
                }
                dispatch(Msg.InviteBusy(false))
            }
        }

        private fun select(panel: ProfilePanel) {
            dispatch(Msg.PanelSelected(panel, explicit = true))
            loadPanelData(panel)
        }

        /** Loads the data a panel needs, once. */
        private fun loadPanelData(panel: ProfilePanel) {
            when (panel) {
                is ProfilePanel.SharedMedia -> if (state().sharedMedia[panel.tab] == null) loadMediaPage(
                    panel.tab, reset = true
                )

                ProfilePanel.Members -> if (state().members.isEmpty() && state().membersAvailable != false) {
                    loadMembers(reset = true)
                }

                ProfilePanel.CommonGroups -> if (state().commonChats.isEmpty()) loadCommonChats()
                ProfilePanel.Invites -> if (state().invites.isEmpty() && !state().invitesLoading) {
                    loadInvites(reset = true)
                    loadJoinRequests(reset = true)
                }
            }
        }

        private fun loadMediaPage(tab: ProfileTab, reset: Boolean) {
            if (state().sharedMediaLoading.contains(tab)) return
            val offset = if (reset) 0 else state().sharedMedia[tab]?.lastOrNull()?.id?.id ?: 0
            dispatch(Msg.SharedMediaLoading(tab, true))
            dispatch(Msg.SharedMediaError(null))
            scope.launch {
                val result = client.searchMessagesPage(
                    chatId = resolvedQueryPeerId(),
                    query = "",
                    filter = tab.wire,
                    offsetId = offset,
                    addOffset = 0,
                    limit = MEDIA_PAGE_SIZE,
                )
                when (result) {
                    is Outcome.Ok -> {
                        val page = result.value.messages.filter { it.id.id > 0 }
                        val existing =
                            if (reset) emptyList() else state().sharedMedia[tab].orEmpty()
                        val loaded = (existing + page).distinctBy { it.id.id }.size
                        dispatch(
                            Msg.SharedMediaPage(
                                tab = tab,
                                messages = page,
                                end = sharedMediaPageEnded(
                                    pageSize = page.size,
                                    loaded = loaded,
                                    totalCount = result.value.totalCount,
                                    pageLimit = MEDIA_PAGE_SIZE,
                                ),
                                replace = reset,
                            ),
                        )
                        if (reset) {
                            val storagePeerId = resolvedStoragePeerId()
                            if (storagePeerId != 0L) {
                                withContext(ioDispatcher) {
                                    sessionStore?.saveProfileMedia(storagePeerId, tab, page)
                                }
                            }
                        }
                    }

                    is Outcome.Err -> dispatch(Msg.SharedMediaError(result.telegramError))
                }
                dispatch(Msg.SharedMediaLoading(tab, false))
            }
        }

        private fun loadMembers(reset: Boolean) {
            if (state().membersLoading) return
            val offset = if (reset) 0 else state().members.size
            dispatch(Msg.MembersLoading(true))
            scope.launch {
                when (val result =
                    client.getProfileMembers(resolvedQueryPeerId(), "recent", "", offset, MEMBER_PAGE_SIZE)) {
                    is Outcome.Ok -> {
                        val page = result.value
                        dispatch(
                            Msg.MembersLoaded(
                                members = page.members,
                                total = page.count,
                                appended = !reset,
                                end = page.members.size < MEMBER_PAGE_SIZE,
                            ),
                        )
                        dispatch(Msg.MembersUnavailable(false))
                        if (reset) {
                            val storagePeerId = resolvedStoragePeerId()
                            if (storagePeerId != 0L) {
                                withContext(ioDispatcher) {
                                    sessionStore?.saveProfileMembers(storagePeerId, page)
                                }
                            }
                        }
                    }

                    is Outcome.Err -> {
                        // Hide the panel only when Telegram forbids the list, not on a blip.
                        if (reset && state().members.isEmpty() && isParticipantsHidden(result.telegramError)) {
                            dispatch(Msg.MembersUnavailable(true))
                        }
                    }
                }
                dispatch(Msg.MembersLoading(false))
            }
        }

        private fun loadCommonChats() {
            if (state().commonChatsLoading) return
            dispatch(Msg.CommonChatsLoading(true))
            scope.launch {
                when (val result = client.getCommonChats(resolvedQueryPeerId(), 0L, COMMON_CHATS_LIMIT)) {
                    is Outcome.Ok -> {
                        dispatch(
                            Msg.CommonChatsLoaded(
                                chats = result.value,
                                total = state().profile?.commonChatsCount ?: result.value.size,
                            ),
                        )
                        val storagePeerId = resolvedStoragePeerId()
                        if (storagePeerId != 0L) {
                            withContext(ioDispatcher) {
                                sessionStore?.saveProfileCommonChats(storagePeerId, result.value)
                            }
                        }
                    }

                    is Outcome.Err -> Unit
                }
                dispatch(Msg.CommonChatsLoading(false))
            }
        }
    }

    private object ReducerImpl : Reducer<ProfileStore.State, Msg> {
        override fun ProfileStore.State.reduce(msg: Msg): ProfileStore.State = when (msg) {
            is Msg.Loading -> copy(loading = msg.value)
            is Msg.CachedHydrated -> copy(
                profile = msg.profile,
                error = null,
                tabCounts = msg.tabCounts?.let { tabCounts.merge(it) } ?: tabCounts,
                members = if (msg.hasMembers) msg.members else members,
                membersTotal = when {
                    !msg.hasMembers -> membersTotal
                    msg.membersTotal > 0 -> msg.membersTotal
                    else -> msg.members.size
                },
                membersEnd = if (msg.hasMembers) msg.membersEnd else membersEnd,
                sharedMedia = if (msg.sharedMedia.isEmpty()) sharedMedia else sharedMedia + msg.sharedMedia,
                sharedMediaError = null,
                commonChats = if (msg.commonChats.isEmpty()) commonChats else msg.commonChats,
                commonChatsCount = if (msg.commonChats.isEmpty()) commonChatsCount else maxOf(msg.commonChats.size, commonChatsCount),
            ).withPanels()
            is Msg.ProfileLoaded -> copy(profile = msg.profile, error = null).withPanels()
            is Msg.Error -> copy(error = msg.value)
            is Msg.TabCounts -> copy(tabCounts = tabCounts.merge(msg.value)).withPanels()
            is Msg.PanelSelected -> copy(
                selectedPanel = msg.panel,
                explicitSelection = explicitSelection || msg.explicit,
            )

            is Msg.SharedMediaLoading -> copy(
                sharedMediaLoading = if (msg.value) {
                    sharedMediaLoading + msg.tab
                } else {
                    sharedMediaLoading - msg.tab
                },
            )

            is Msg.SharedMediaPage -> copy(
                sharedMedia = sharedMedia + (msg.tab to (if (msg.replace) msg.messages else sharedMedia[msg.tab].orEmpty() + msg.messages).distinctBy { it.id.id }),
                sharedMediaEnd = if (msg.end) sharedMediaEnd + msg.tab else sharedMediaEnd - msg.tab,
                sharedMediaError = null,
            )

            is Msg.SharedMediaError -> copy(sharedMediaError = msg.value)
            is Msg.MembersLoading -> copy(membersLoading = msg.value)
            is Msg.MembersLoaded -> copy(
                members = if (msg.appended) {
                    (members + msg.members).distinctBy { it.id.value }
                } else {
                    msg.members
                },
                membersTotal = if (msg.total > 0) msg.total else msg.members.size,
                membersEnd = msg.end,
            ).withPanels()

            is Msg.MembersUnavailable -> copy(membersAvailable = !msg.value).withPanels()

            is Msg.CommonChatsLoading -> copy(commonChatsLoading = msg.value)
            is Msg.CommonChatsLoaded -> copy(
                commonChats = msg.chats,
                commonChatsCount = maxOf(msg.total, msg.chats.size),
            ).withPanels()
            is Msg.EditSaving -> copy(editSaving = msg.value)
            is Msg.EditError -> copy(editError = msg.value)
            Msg.EditSaved -> copy(editSavedCount = editSavedCount + 1, editError = null)
            is Msg.CanManageInvites -> copy(canManageInvites = msg.value).withPanels()
            is Msg.InvitesLoading -> copy(invitesLoading = msg.value)
            is Msg.InvitesRevokedShown -> copy(invitesRevokedShown = msg.value, invites = emptyList())
            is Msg.InvitesLoaded -> copy(
                invites = if (msg.appended) {
                    (invites + msg.invites).distinctBy { it.link to it.publicJoinRequests }
                } else {
                    msg.invites
                },
                invitesCount = msg.count,
            )

            is Msg.InviteBusy -> copy(inviteBusy = msg.value)
            is Msg.InviteError -> copy(inviteError = msg.value)
            is Msg.JoinRequestsLoading -> copy(joinRequestsLoading = msg.value)
            is Msg.JoinRequestsLoaded -> copy(
                joinRequests = if (msg.appended) {
                    (joinRequests + msg.requests).distinctBy { it.userId.value }
                } else {
                    msg.requests
                },
                joinRequestsCount = msg.count,
            )

            is Msg.ImportersOpened -> copy(
                importersOpen = true,
                importersLink = msg.link,
                importers = emptyList(),
                importersCount = 0,
                importersError = null,
            )

            Msg.ImportersClosed -> copy(importersOpen = false)
            is Msg.ImportersLoading -> copy(importersLoading = msg.value)
            is Msg.ImportersLoaded -> copy(
                importers = if (msg.appended) {
                    (importers + msg.importers).distinctBy { it.userId.value }
                } else {
                    msg.importers
                },
                importersCount = msg.count,
            )

            is Msg.ImportersError -> copy(importersError = msg.value)
            Msg.InviteMutated -> copy(inviteMutationCount = inviteMutationCount + 1)
            is Msg.ManagementLoaded -> copy(management = msg.value)
            is Msg.ManagementSaving -> copy(managementSaving = msg.value)
            is Msg.ManagementError -> copy(managementError = msg.value)
            is Msg.ManagementSaved -> copy(
                managementSavedCount = managementSavedCount + 1,
                managementError = null,
                missingInviteeIds = msg.missingInviteeIds,
            )

            is Msg.ActionSaving -> copy(actionSaving = msg.value)
            is Msg.ActionError -> copy(actionError = msg.value)
            is Msg.BlockedChanged -> copy(
                profile = profile?.copy(blockedByMe = msg.blocked),
                actionError = null,
            )

            Msg.ContactSaved -> copy(
                contactSavedCount = contactSavedCount + 1,
                actionError = null,
            )
        }

        /**
         * Panels follow Telegram's strip: members first, then shared media tabs the server
         * reports as non-empty, then groups in common. A tab with an unknown count stays
         * visible until a known zero hides it.
         */
        private fun ProfileStore.State.withPanels(): ProfileStore.State {
            val profile = profile ?: return this
            val membersVisible = when (profile.kind) {
                // Telegram always offers the member list for groups, even before it loads.
                "chat", "group" -> membersAvailable != false
                "channel" -> profile.canViewParticipants == true && membersAvailable != false
                else -> false
            }
            val panels = buildList {
                if (membersVisible) add(ProfilePanel.Members)
                if (canManageInvites == true) add(ProfilePanel.Invites)
                ProfileTab.entries.forEach { tab ->
                    if (tabCounts.isVisible(tab)) add(ProfilePanel.SharedMedia(tab))
                }
                val commonCount =
                    maxOf(commonChatsCount, profile.commonChatsCount ?: 0, commonChats.size)
                if (!profile.isSelf && !profile.isBot && (commonCount > 0 || commonChats.isNotEmpty())) {
                    add(ProfilePanel.CommonGroups)
                }
            }
            val selected = when {
                explicitSelection && selectedPanel != null && selectedPanel in panels -> selectedPanel
                else -> panels.firstOrNull()
            }
            return copy(panels = panels, selectedPanel = selected)
        }
    }

    private companion object {
        const val MEDIA_PAGE_SIZE = 40
        const val MEMBER_PAGE_SIZE = 50
        const val COMMON_CHATS_LIMIT = 100
        const val INVITE_PAGE_SIZE = 50
    }
}

internal fun sharedMediaPageEnded(
    pageSize: Int,
    loaded: Int,
    totalCount: Int,
    pageLimit: Int,
): Boolean = when {
    pageSize == 0 -> true
    totalCount > 0 -> loaded >= totalCount
    else -> pageSize < pageLimit
}

private fun isParticipantsHidden(error: TelegramError): Boolean {
    if (error.kind == TelegramError.Kind.Privacy) return true
    val type = error.type.uppercase()
    return type.contains("ADMIN_REQUIRED") || type.contains("CHANNEL_PRIVATE") || type.contains("CHAT_FORBIDDEN") || type.contains(
        "PARTICIPANTS"
    ) && type.contains("HIDDEN")
}
