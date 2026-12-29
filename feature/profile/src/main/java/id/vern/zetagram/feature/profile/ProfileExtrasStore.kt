package id.vern.zetagram.feature.profile

import com.arkivanov.mvikotlin.core.store.Reducer
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.CoroutineExecutor
import kotlinx.coroutines.launch
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.EmojiStatusOption
import id.vern.zetagram.core.models.ProfileMusicTrack
import id.vern.zetagram.core.models.SelfProfileExtras
import id.vern.zetagram.core.models.UploadItem
import id.vern.zetagram.network.bridge.MtprotoClient

interface ProfileExtrasStore :
    Store<ProfileExtrasStore.Intent, ProfileExtrasStore.State, Nothing> {
    sealed interface Intent {
        data object Refresh : Intent
        data class SetEmojiStatus(val option: EmojiStatusOption?) : Intent
        data class SetBirthday(val day: Int, val month: Int, val year: Int?) : Intent
        data class SetPersonalChannel(val channelId: Long) : Intent
        data class SetProfileMusic(val documentId: Long, val unsave: Boolean) : Intent
        data class SetProfileColor(
            val forProfile: Boolean,
            val color: Int?,
            val backgroundEmojiId: Long? = null,
        ) : Intent
        data class SetUsernameActive(val username: String, val active: Boolean) : Intent
        data class MoveUsername(val username: String, val up: Boolean) : Intent
        data class UploadProfileVideo(val item: UploadItem) : Intent
        data object ClearError : Intent
    }

    data class State(
        val extras: SelfProfileExtras? = null,
        val emojiStatusOptions: List<EmojiStatusOption> = emptyList(),
        val backgroundEmojis: List<Long> = emptyList(),
        val musicCandidates: List<ProfileMusicTrack> = emptyList(),
        val channelCandidates: List<Chat> = emptyList(),
        val loading: Boolean = false,
        val busyKey: String? = null,
        val error: String? = null,
        // Which editor action failed, in busyKey terms; null means the
        // error came from loading, so the popup can title itself by context.
        val errorActionKey: String? = null,
        val loaded: Boolean = false,
    )
}

internal class ProfileExtrasStoreFactory(
    private val factory: StoreFactory,
    private val client: MtprotoClient,
) {
    fun create(): ProfileExtrasStore = object : ProfileExtrasStore,
        Store<ProfileExtrasStore.Intent, ProfileExtrasStore.State, Nothing> by factory.create(
            name = "ProfileExtrasStore",
            initialState = ProfileExtrasStore.State(),
            executorFactory = { Executor() },
            reducer = Reducer<ProfileExtrasStore.State, ProfileExtrasStore.State> { it },
        ) {}

    private inner class Executor :
        CoroutineExecutor<ProfileExtrasStore.Intent, Nothing, ProfileExtrasStore.State, ProfileExtrasStore.State, Nothing>() {
        override fun executeIntent(intent: ProfileExtrasStore.Intent) {
            when (intent) {
                ProfileExtrasStore.Intent.ClearError ->
                    dispatch(state().copy(error = null, errorActionKey = null))
                ProfileExtrasStore.Intent.Refresh -> {
                    if (state().loading) return
                    dispatch(state().copy(loading = true, error = null, errorActionKey = null))
                    scope.launch {
                        refresh()
                        dispatch(state().copy(loading = false, loaded = true))
                    }
                }
                else -> {
                    if (state().busyKey != null) return
                    dispatch(
                        state().copy(
                            busyKey = busyKey(intent),
                            error = null,
                            errorActionKey = null,
                        ),
                    )
                    scope.launch {
                        val result: Outcome<*> = when (intent) {
                            is ProfileExtrasStore.Intent.SetEmojiStatus -> client.setEmojiStatus(
                                documentId = intent.option?.documentId ?: 0L,
                                collectibleId = intent.option?.collectibleId,
                                until = intent.option?.until,
                            )
                            is ProfileExtrasStore.Intent.SetBirthday ->
                                client.setBirthday(intent.day, intent.month, intent.year)
                            is ProfileExtrasStore.Intent.SetPersonalChannel ->
                                client.setPersonalChannel(intent.channelId)
                            is ProfileExtrasStore.Intent.SetProfileMusic ->
                                client.setProfileMusic(intent.documentId, intent.unsave)
                            is ProfileExtrasStore.Intent.SetProfileColor -> client.setProfileColor(
                                forProfile = intent.forProfile,
                                color = intent.color,
                                backgroundEmojiId = intent.backgroundEmojiId,
                            )
                            is ProfileExtrasStore.Intent.SetUsernameActive ->
                                client.setUsernameActive(intent.username, intent.active)
                            is ProfileExtrasStore.Intent.MoveUsername -> moveUsername(intent)
                            is ProfileExtrasStore.Intent.UploadProfileVideo ->
                                client.uploadSelfProfileVideo(intent.item)
                            else -> Outcome.Ok(true)
                        }
                        when (result) {
                            is Outcome.Ok -> refresh()
                            is Outcome.Err -> dispatch(
                                state().copy(
                                    error = result.message,
                                    errorActionKey = busyKey(intent),
                                ),
                            )
                        }
                        dispatch(state().copy(busyKey = null))
                    }
                }
            }
        }

        private fun busyKey(intent: ProfileExtrasStore.Intent): String = when (intent) {
            is ProfileExtrasStore.Intent.SetEmojiStatus -> "emoji-status"
            is ProfileExtrasStore.Intent.SetBirthday -> "birthday"
            is ProfileExtrasStore.Intent.SetPersonalChannel -> "personal-channel"
            is ProfileExtrasStore.Intent.SetProfileMusic -> "music:${intent.documentId}"
            is ProfileExtrasStore.Intent.SetProfileColor ->
                if (intent.forProfile) "profile-color" else "name-color"
            is ProfileExtrasStore.Intent.SetUsernameActive -> "username:${intent.username}"
            is ProfileExtrasStore.Intent.MoveUsername -> "username:${intent.username}"
            is ProfileExtrasStore.Intent.UploadProfileVideo -> "profile-video"
            else -> "busy"
        }

        private suspend fun moveUsername(
            intent: ProfileExtrasStore.Intent.MoveUsername,
        ): Outcome<Boolean> {
            val usernames = state().extras?.usernames.orEmpty().map { it.username }
            val index = usernames.indexOf(intent.username)
            if (index < 0) return Outcome.Err("username not found")
            val target = if (intent.up) index - 1 else index + 1
            if (target !in usernames.indices) return Outcome.Ok(true)
            val order = usernames.toMutableList()
            val moved = order.removeAt(index)
            order.add(target, moved)
            return client.reorderUsernames(order)
        }

        private suspend fun refresh() {
            val errors = mutableListOf<String>()
            suspend fun <T> load(result: Outcome<T>, apply: (T) -> Unit) {
                when (result) {
                    is Outcome.Ok -> apply(result.value)
                    is Outcome.Err -> errors += result.message
                }
            }
            load(client.getSelfProfileExtras()) { extras ->
                dispatch(state().copy(extras = extras))
            }
            load(client.getEmojiStatusOptions()) { options ->
                dispatch(state().copy(emojiStatusOptions = options))
            }
            load(client.getDefaultBackgroundEmojis()) { emojis ->
                dispatch(state().copy(backgroundEmojis = emojis))
            }
            load(client.getMusicCandidates()) { tracks ->
                val savedId = state().extras?.savedMusic?.documentId
                dispatch(
                    state().copy(
                        musicCandidates = tracks.filter { it.documentId != savedId },
                    ),
                )
            }
            load(client.getChats()) { chats ->
                dispatch(
                    state().copy(
                        channelCandidates = chats.filter { it.isChannel && !it.isGroup && !it.left },
                    ),
                )
            }
            if (errors.isNotEmpty()) {
                dispatch(
                    state().copy(
                        error = errors.distinct().joinToString("\n"),
                        errorActionKey = null,
                    ),
                )
            }
        }
    }
}
