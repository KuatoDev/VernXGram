package id.vern.zetagram.feature.settings

import com.arkivanov.mvikotlin.core.store.Reducer
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.CoroutineExecutor
import kotlinx.coroutines.launch
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.common.telegram.TelegramError
import id.vern.zetagram.core.models.ARCHIVE_FOLDER_ID
import id.vern.zetagram.core.models.ArchiveSettings
import id.vern.zetagram.network.bridge.chat.ChatOps

interface ArchiveSettingsStore : Store<ArchiveSettingsStore.Intent, ArchiveSettingsStore.State, Nothing> {
    sealed interface Intent {
        data object Refresh : Intent

        data class SetKeepArchivedUnmuted(val enabled: Boolean) : Intent

        data class SetKeepArchivedFolders(val enabled: Boolean) : Intent

        data class SetArchiveAndMuteNewNoncontactPeers(val enabled: Boolean) : Intent
    }

    data class State(
        val settings: ArchiveSettings? = null,
        /** The folders option only exists while the account has a custom folder. */
        val hasFolders: Boolean = false,
        /** Folder presence could not be loaded; the page offers a retry. */
        val foldersLoadFailed: Boolean = false,
        val loading: Boolean = false,
        val saving: Boolean = false,
        /** A save failed; the toggle was reverted. */
        val error: TelegramError? = null,
        /** Settings or folders failed to load; the page offers a retry. */
        val loadError: TelegramError? = null,
    )
}

internal class ArchiveSettingsStoreFactory(
    private val factory: StoreFactory,
    private val client: ChatOps,
) {
    fun create(): ArchiveSettingsStore = object : ArchiveSettingsStore,
        Store<ArchiveSettingsStore.Intent, ArchiveSettingsStore.State, Nothing> by factory.create(
            name = "ArchiveSettingsStore",
            initialState = ArchiveSettingsStore.State(),
            executorFactory = { Executor() },
            reducer = Reducer<ArchiveSettingsStore.State, ArchiveSettingsStore.State> { it },
        ) {}

    private inner class Executor :
        CoroutineExecutor<ArchiveSettingsStore.Intent, Nothing, ArchiveSettingsStore.State, ArchiveSettingsStore.State, Nothing>() {
        override fun executeIntent(intent: ArchiveSettingsStore.Intent) {
            when (intent) {
                ArchiveSettingsStore.Intent.Refresh -> refresh()
                is ArchiveSettingsStore.Intent.SetKeepArchivedUnmuted ->
                    save { it.copy(keepArchivedUnmuted = intent.enabled) }

                is ArchiveSettingsStore.Intent.SetKeepArchivedFolders ->
                    save { it.copy(keepArchivedFolders = intent.enabled) }

                is ArchiveSettingsStore.Intent.SetArchiveAndMuteNewNoncontactPeers ->
                    save { it.copy(archiveAndMuteNewNoncontactPeers = intent.enabled) }
            }
        }

        private fun refresh() {
            if (state().loading) return
            dispatch(state().copy(loading = true, error = null, loadError = null))
            scope.launch {
                when (val result = client.getArchiveSettings()) {
                    is Outcome.Ok -> dispatch(state().copy(settings = result.value))
                    is Outcome.Err -> dispatch(state().copy(loadError = result.telegramError))
                }
                when (val folders = client.getFolders()) {
                    is Outcome.Ok -> dispatch(
                        state().copy(
                            hasFolders = folders.value.any { it.id != 0 && it.id != ARCHIVE_FOLDER_ID },
                            foldersLoadFailed = false,
                        ),
                    )

                    is Outcome.Err -> dispatch(
                        state().copy(
                            foldersLoadFailed = true,
                            loadError = state().loadError ?: folders.telegramError,
                        ),
                    )
                }
                dispatch(state().copy(loading = false))
            }
        }

        private fun save(change: (ArchiveSettings) -> ArchiveSettings) {
            val current = state().settings ?: return
            if (state().saving) return
            val next = change(current)
            if (next == current) return
            dispatch(state().copy(settings = next, saving = true, error = null))
            scope.launch {
                when (val result = client.setArchiveSettings(next)) {
                    is Outcome.Ok -> dispatch(state().copy(settings = result.value, saving = false))
                    is Outcome.Err -> dispatch(
                        state().copy(settings = current, saving = false, error = result.telegramError),
                    )
                }
            }
        }
    }
}
