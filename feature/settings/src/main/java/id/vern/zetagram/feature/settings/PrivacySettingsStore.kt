package id.vern.zetagram.feature.settings

import com.arkivanov.mvikotlin.core.store.Reducer
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.CoroutineExecutor
import kotlinx.coroutines.launch
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.BlockedPeer
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.PrivacyKey
import id.vern.zetagram.core.models.PrivacySettingsValue
import id.vern.zetagram.core.models.ReactionChoice
import id.vern.zetagram.core.models.SearchPeer
import id.vern.zetagram.network.bridge.DialogOffset
import id.vern.zetagram.network.bridge.MtprotoClient

interface PrivacySettingsStore :
    Store<PrivacySettingsStore.Intent, PrivacySettingsStore.State, Nothing> {
    sealed interface Intent {
        data object Refresh : Intent

        data object LoadMoreBlocked : Intent

        data class Unblock(val peerId: PeerId) : Intent

        data class SetDefaultReaction(val emoticon: String) : Intent

        data class RetryPrivacy(val key: PrivacyKey) : Intent

        data class UpdatePrivacy(val value: PrivacySettingsValue) : Intent
    }

    data class State(
        val blocked: List<BlockedPeer> = emptyList(),
        val blockedNextOffset: Int? = null,
        val blockedLoaded: Boolean = false,
        val defaultReaction: ReactionChoice? = null,
        val standardReactions: List<String> = emptyList(),
        val loading: Boolean = false,
        val loadingMore: Boolean = false,
        val savingReaction: Boolean = false,
        val unblockingId: Long? = null,
        val error: String? = null,
        val privacy: Map<PrivacyKey, PrivacySettingsValue> = emptyMap(),
        val privacyLoading: Set<PrivacyKey> = emptySet(),
        val privacySaving: Set<PrivacyKey> = emptySet(),
        val privacyErrors: Map<PrivacyKey, String> = emptyMap(),
        val exceptionContacts: List<SearchPeer> = emptyList(),
        val exceptionChats: List<Chat> = emptyList(),
        val exceptionPeersLoading: Boolean = false,
        val exceptionPeersError: String? = null,
    )
}

internal class PrivacySettingsStoreFactory(
    private val factory: StoreFactory,
    private val client: MtprotoClient,
) {
    fun create(): PrivacySettingsStore = object : PrivacySettingsStore,
        Store<PrivacySettingsStore.Intent, PrivacySettingsStore.State, Nothing> by factory.create(
            name = "PrivacySettingsStore",
            initialState = PrivacySettingsStore.State(),
            executorFactory = { Executor() },
            reducer = Reducer<PrivacySettingsStore.State, PrivacySettingsStore.State> { it },
        ) {}

    private inner class Executor :
        CoroutineExecutor<
            PrivacySettingsStore.Intent,
            Nothing,
            PrivacySettingsStore.State,
            PrivacySettingsStore.State,
            Nothing,
            >() {
        override fun executeIntent(intent: PrivacySettingsStore.Intent) {
            when (intent) {
                PrivacySettingsStore.Intent.Refresh -> refresh()
                PrivacySettingsStore.Intent.LoadMoreBlocked -> loadMoreBlocked()
                is PrivacySettingsStore.Intent.Unblock -> unblock(intent.peerId)
                is PrivacySettingsStore.Intent.SetDefaultReaction ->
                    setDefaultReaction(intent.emoticon)

                is PrivacySettingsStore.Intent.RetryPrivacy -> loadPrivacy(intent.key)
                is PrivacySettingsStore.Intent.UpdatePrivacy -> updatePrivacy(intent.value)
            }
        }

        private fun refresh() {
            if (state().loading) return
            dispatch(state().copy(loading = true, error = null))
            PrivacyKey.entries.forEach { loadPrivacy(it) }
            loadExceptionPeers()
            scope.launch {
                when (val blocked = client.getBlockedPeers(0)) {
                    is Outcome.Ok -> dispatch(
                        state().copy(
                            blocked = blocked.value.peers,
                            blockedNextOffset = blocked.value.nextOffset,
                            blockedLoaded = true,
                        ),
                    )

                    is Outcome.Err -> dispatch(state().copy(error = blocked.message))
                }
                when (val standard = client.getStandardReactions()) {
                    is Outcome.Ok -> dispatch(
                        state().copy(standardReactions = standard.value),
                    )

                    is Outcome.Err -> dispatch(
                        state().copy(error = state().error ?: standard.message),
                    )
                }
                when (val current = client.getDefaultReaction()) {
                    is Outcome.Ok -> dispatch(
                        state().copy(defaultReaction = current.value),
                    )

                    is Outcome.Err -> dispatch(
                        state().copy(error = state().error ?: current.message),
                    )
                }
                dispatch(state().copy(loading = false))
            }
        }

        private fun loadMoreBlocked() {
            val offset = state().blockedNextOffset ?: return
            if (state().loadingMore || state().loading) return
            dispatch(state().copy(loadingMore = true, error = null))
            scope.launch {
                when (val page = client.getBlockedPeers(offset)) {
                    is Outcome.Ok -> dispatch(
                        state().copy(
                            blocked = (state().blocked + page.value.peers)
                                .distinctBy { it.id.value },
                            blockedNextOffset = page.value.nextOffset,
                            loadingMore = false,
                        ),
                    )

                    is Outcome.Err -> dispatch(
                        state().copy(loadingMore = false, error = page.message),
                    )
                }
            }
        }

        private fun unblock(peerId: PeerId) {
            if (state().unblockingId != null) return
            dispatch(state().copy(unblockingId = peerId.value, error = null))
            scope.launch {
                when (val result = client.unblockUser(peerId)) {
                    is Outcome.Ok -> dispatch(
                        state().copy(
                            blocked = state().blocked.filterNot { it.id == peerId },
                            unblockingId = null,
                        ),
                    )

                    is Outcome.Err -> dispatch(
                        state().copy(unblockingId = null, error = result.message),
                    )
                }
            }
        }

        private fun loadPrivacy(key: PrivacyKey) {
            if (key in state().privacyLoading || key in state().privacySaving) return
            dispatch(
                state().copy(
                    privacyLoading = state().privacyLoading + key,
                    privacyErrors = state().privacyErrors - key,
                ),
            )
            scope.launch {
                when (val result = client.getPrivacySettings(key)) {
                    is Outcome.Ok -> dispatch(
                        state().copy(
                            privacy = state().privacy + (key to result.value),
                            privacyLoading = state().privacyLoading - key,
                        ),
                    )

                    is Outcome.Err -> dispatch(
                        state().copy(
                            privacyLoading = state().privacyLoading - key,
                            privacyErrors = state().privacyErrors +
                                (key to "PRIVACY_LOAD_FAILED_${key.name}: ${result.message}"),
                        ),
                    )
                }
            }
        }

        private fun updatePrivacy(value: PrivacySettingsValue) {
            val key = value.key
            if (key in state().privacySaving || key in state().privacyLoading ||
                key !in state().privacy
            ) {
                return
            }
            dispatch(
                state().copy(
                    privacySaving = state().privacySaving + key,
                    privacyErrors = state().privacyErrors - key,
                ),
            )
            scope.launch {
                when (val result = client.setPrivacySettings(value)) {
                    is Outcome.Ok -> dispatch(
                        state().copy(
                            privacy = state().privacy + (key to result.value),
                            privacySaving = state().privacySaving - key,
                        ),
                    )

                    is Outcome.Err -> dispatch(
                        state().copy(
                            privacySaving = state().privacySaving - key,
                            privacyErrors = state().privacyErrors +
                                (key to "PRIVACY_SAVE_FAILED_${key.name}: ${result.message}"),
                        ),
                    )
                }
            }
        }

        private fun loadExceptionPeers() {
            if (state().exceptionPeersLoading) return
            dispatch(
                state().copy(exceptionPeersLoading = true, exceptionPeersError = null),
            )
            scope.launch {
                var failure: String? = null
                when (val contacts = client.getContacts()) {
                    is Outcome.Ok -> dispatch(
                        state().copy(exceptionContacts = contacts.value),
                    )

                    is Outcome.Err -> failure =
                        "PRIVACY_EXCEPTION_CONTACTS_LOAD_FAILED: ${contacts.message}"
                }
                val collectedChats = mutableListOf<Chat>()
                val seenOffsets = mutableSetOf<DialogOffset>()
                var page = client.getChatsPage()
                while (true) {
                    when (val result = page) {
                        is Outcome.Ok -> {
                            collectedChats += result.value.chats
                            val offset = result.value.nextOffset
                            if (offset == null || result.value.terminal == true ||
                                !seenOffsets.add(offset)
                            ) {
                                break
                            }
                            page = client.loadDialogCatalogPage(
                                0,
                                offset.date,
                                offset.id,
                                offset.peerId,
                            )
                        }

                        is Outcome.Err -> {
                            failure = failure
                                ?: "PRIVACY_EXCEPTION_CHATS_LOAD_FAILED: ${result.message}"
                            break
                        }
                    }
                }
                dispatch(
                    state().copy(
                        exceptionChats = collectedChats.distinctBy { it.id },
                    ),
                )
                dispatch(
                    state().copy(
                        exceptionPeersLoading = false,
                        exceptionPeersError = failure,
                    ),
                )
            }
        }

        private fun setDefaultReaction(emoticon: String) {
            if (state().savingReaction || emoticon.isBlank()) return
            if (state().defaultReaction?.documentId == 0L &&
                state().defaultReaction?.emoticon == emoticon
            ) {
                return
            }
            val previous = state().defaultReaction
            dispatch(
                state().copy(
                    defaultReaction = ReactionChoice(emoticon = emoticon),
                    savingReaction = true,
                    error = null,
                ),
            )
            scope.launch {
                when (val result = client.setDefaultEmojiReaction(emoticon)) {
                    is Outcome.Ok -> {
                        if (result.value) {
                            dispatch(state().copy(savingReaction = false))
                        } else {
                            dispatch(
                                state().copy(
                                    defaultReaction = previous,
                                    savingReaction = false,
                                    error = "DEFAULT_REACTION_REJECTED: " +
                                        "server rejected the default reaction",
                                ),
                            )
                        }
                    }

                    is Outcome.Err -> dispatch(
                        state().copy(
                            defaultReaction = previous,
                            savingReaction = false,
                            error = result.message,
                        ),
                    )
                }
            }
        }
    }
}
