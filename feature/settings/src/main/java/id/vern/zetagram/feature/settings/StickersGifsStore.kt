package id.vern.zetagram.feature.settings

import com.arkivanov.mvikotlin.core.store.Reducer
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.CoroutineExecutor
import kotlinx.coroutines.launch
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.FavoriteSticker
import id.vern.zetagram.core.models.ManagedStickerPack
import id.vern.zetagram.core.models.SavedGif
import id.vern.zetagram.core.models.StickerPack
import id.vern.zetagram.network.bridge.MtprotoClient

interface StickersGifsStore : Store<StickersGifsStore.Intent, StickersGifsStore.State, Nothing> {
    sealed interface Intent {
        data object Refresh : Intent
        data class SetSavedGif(val documentId: Long, val unsave: Boolean) : Intent
        data class InstallPack(val pack: StickerPack, val archived: Boolean = false) : Intent
        data class UninstallPack(val pack: StickerPack) : Intent
        data class SetPackArchived(val pack: StickerPack, val archived: Boolean) : Intent
        data class SetFavoriteSticker(val documentId: Long, val unfave: Boolean) : Intent
        data object ClearError : Intent
    }

    data class State(
        val savedGifs: List<SavedGif> = emptyList(),
        val gifCandidates: List<SavedGif> = emptyList(),
        val installedPacks: List<StickerPack> = emptyList(),
        val emojiPacks: List<StickerPack> = emptyList(),
        val trendingPacks: List<ManagedStickerPack> = emptyList(),
        val archivedPacks: List<ManagedStickerPack> = emptyList(),
        val favoriteStickers: List<FavoriteSticker> = emptyList(),
        val stickerCandidates: List<FavoriteSticker> = emptyList(),
        val loading: Boolean = false,
        val busyKey: String? = null,
        val error: String? = null,
        val loaded: Boolean = false,
    )
}

internal class StickersGifsStoreFactory(
    private val factory: StoreFactory,
    private val client: MtprotoClient,
) {
    fun create(): StickersGifsStore = object : StickersGifsStore,
        Store<StickersGifsStore.Intent, StickersGifsStore.State, Nothing> by factory.create(
            name = "StickersGifsStore",
            initialState = StickersGifsStore.State(),
            executorFactory = { Executor() },
            reducer = Reducer<StickersGifsStore.State, StickersGifsStore.State> { it },
        ) {}

    private inner class Executor :
        CoroutineExecutor<StickersGifsStore.Intent, Nothing, StickersGifsStore.State, StickersGifsStore.State, Nothing>() {
        override fun executeIntent(intent: StickersGifsStore.Intent) {
            when (intent) {
                StickersGifsStore.Intent.ClearError -> dispatch(state().copy(error = null))
                StickersGifsStore.Intent.Refresh -> {
                    if (state().loading) return
                    dispatch(state().copy(loading = true, error = null))
                    scope.launch {
                        refresh()
                        dispatch(state().copy(loading = false, loaded = true))
                    }
                }
                else -> {
                    if (state().busyKey != null) return
                    val key = busyKey(intent)
                    dispatch(state().copy(busyKey = key, error = null))
                    scope.launch {
                        val result = when (intent) {
                            is StickersGifsStore.Intent.SetSavedGif ->
                                client.setSavedGif(intent.documentId, intent.unsave)
                            is StickersGifsStore.Intent.InstallPack ->
                                client.installStickerSet(
                                    intent.pack.id,
                                    intent.pack.accessHash,
                                    intent.archived,
                                )
                            is StickersGifsStore.Intent.UninstallPack ->
                                client.uninstallStickerSet(intent.pack.id, intent.pack.accessHash)
                            is StickersGifsStore.Intent.SetPackArchived ->
                                client.setStickerSetArchived(
                                    intent.pack.id,
                                    intent.pack.accessHash,
                                    intent.archived,
                                )
                            is StickersGifsStore.Intent.SetFavoriteSticker ->
                                client.setFavoriteSticker(intent.documentId, intent.unfave)
                            else -> Outcome.Ok(true)
                        }
                        when (result) {
                            is Outcome.Ok -> refresh()
                            is Outcome.Err -> dispatch(state().copy(error = result.message))
                        }
                        dispatch(state().copy(busyKey = null))
                    }
                }
            }
        }

        private fun busyKey(intent: StickersGifsStore.Intent): String = when (intent) {
            is StickersGifsStore.Intent.SetSavedGif -> "gif:${intent.documentId}"
            is StickersGifsStore.Intent.InstallPack -> "pack:${intent.pack.id}"
            is StickersGifsStore.Intent.UninstallPack -> "pack:${intent.pack.id}"
            is StickersGifsStore.Intent.SetPackArchived -> "pack:${intent.pack.id}"
            is StickersGifsStore.Intent.SetFavoriteSticker -> "sticker:${intent.documentId}"
            else -> "busy"
        }

        private suspend fun refresh() {
            val errors = mutableListOf<String>()
            suspend fun <T> load(result: Outcome<T>, apply: (T) -> Unit) {
                when (result) {
                    is Outcome.Ok -> apply(result.value)
                    is Outcome.Err -> errors += result.message
                }
            }
            load(client.getSavedGifs()) { gifs ->
                dispatch(state().copy(savedGifs = gifs))
            }
            load(client.getGifCandidates()) { candidates ->
                val savedIds = state().savedGifs.map { it.documentId }.toSet()
                dispatch(
                    state().copy(
                        gifCandidates = candidates.filter { it.documentId !in savedIds },
                    ),
                )
            }
            load(client.getAllStickers()) { catalog ->
                dispatch(state().copy(installedPacks = catalog.sets))
            }
            load(client.getEmojiStickers()) { catalog ->
                dispatch(state().copy(emojiPacks = catalog.sets))
            }
            load(client.getTrendingStickerSets()) { packs ->
                val installedIds = state().installedPacks.map { it.id }.toSet()
                dispatch(
                    state().copy(
                        trendingPacks = packs.map { row ->
                            row.copy(installed = row.installed || row.pack.id in installedIds)
                        },
                    ),
                )
            }
            load(client.getArchivedStickerSets()) { packs ->
                dispatch(state().copy(archivedPacks = packs))
            }
            load(client.getFavoriteStickers()) { stickers ->
                dispatch(state().copy(favoriteStickers = stickers))
            }
            load(client.getStickerCandidates()) { candidates ->
                val favoriteIds = state().favoriteStickers.map { it.documentId }.toSet()
                dispatch(
                    state().copy(
                        stickerCandidates = candidates.filter { it.documentId !in favoriteIds },
                    ),
                )
            }
            if (errors.isNotEmpty()) {
                dispatch(state().copy(error = errors.distinct().joinToString("\n")))
            }
        }
    }
}
