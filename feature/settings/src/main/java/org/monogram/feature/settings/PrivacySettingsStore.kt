package org.monogram.feature.settings

import com.arkivanov.mvikotlin.core.store.Reducer
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.CoroutineExecutor
import kotlinx.coroutines.launch
import org.monogram.core.common.Outcome
import org.monogram.core.models.BlockedPeer
import org.monogram.core.models.PeerId
import org.monogram.core.models.ReactionChoice
import org.monogram.network.bridge.MtprotoClient

interface PrivacySettingsStore :
    Store<PrivacySettingsStore.Intent, PrivacySettingsStore.State, Nothing> {
    sealed interface Intent {
        data object Refresh : Intent

        data object LoadMoreBlocked : Intent

        data class Unblock(val peerId: PeerId) : Intent

        data class SetDefaultReaction(val emoticon: String) : Intent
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
            }
        }

        private fun refresh() {
            if (state().loading) return
            dispatch(state().copy(loading = true, error = null))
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
