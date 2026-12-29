package id.vern.zetagram.feature.settings

import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.ArchiveSettings
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.Folder
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.network.bridge.chat.ChatOps

@OptIn(ExperimentalCoroutinesApi::class)
class ArchiveSettingsStoreTest {
    @Before
    fun setup() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun cleanup() {
        Dispatchers.resetMain()
    }

    @Test
    fun refreshLoadsServerSettingsAndFolderPresence() = runTest {
        val client = Client()
        val store = ArchiveSettingsStoreFactory(DefaultStoreFactory(), client).create()
        try {
            store.accept(ArchiveSettingsStore.Intent.Refresh)
            advanceUntilIdle()
            assertEquals(ArchiveSettings(keepArchivedUnmuted = true), store.state.settings)
            assertTrue(store.state.hasFolders)
            assertFalse(store.state.loading)
        } finally {
            store.dispose()
        }
    }

    @Test
    fun toggleSavesWholeSettingsAndKeepsServerAnswer() = runTest {
        val client = Client()
        val store = ArchiveSettingsStoreFactory(DefaultStoreFactory(), client).create()
        try {
            store.accept(ArchiveSettingsStore.Intent.Refresh)
            advanceUntilIdle()
            store.accept(ArchiveSettingsStore.Intent.SetArchiveAndMuteNewNoncontactPeers(true))
            advanceUntilIdle()
            assertEquals(
                ArchiveSettings(
                    keepArchivedUnmuted = true,
                    archiveAndMuteNewNoncontactPeers = true,
                ),
                client.saved,
            )
            assertEquals(client.saved, store.state.settings)
            assertFalse(store.state.saving)
        } finally {
            store.dispose()
        }
    }

    @Test
    fun failedSaveRevertsAndNamesError() = runTest {
        val client = Client(failSave = true)
        val store = ArchiveSettingsStoreFactory(DefaultStoreFactory(), client).create()
        try {
            store.accept(ArchiveSettingsStore.Intent.Refresh)
            advanceUntilIdle()
            store.accept(ArchiveSettingsStore.Intent.SetKeepArchivedFolders(true))
            advanceUntilIdle()
            assertEquals(ArchiveSettings(keepArchivedUnmuted = true), store.state.settings)
            assertNotNull(store.state.error)
            assertFalse(store.state.saving)
        } finally {
            store.dispose()
        }
    }

    @Test
    fun failedFoldersLoadIsNamedAndRetryRecovers() = runTest {
        val client = Client(failFoldersOnce = true)
        val store = ArchiveSettingsStoreFactory(DefaultStoreFactory(), client).create()
        try {
            store.accept(ArchiveSettingsStore.Intent.Refresh)
            advanceUntilIdle()
            assertTrue(store.state.foldersLoadFailed)
            assertNotNull(store.state.loadError)
            assertFalse(store.state.hasFolders)

            store.accept(ArchiveSettingsStore.Intent.Refresh)
            advanceUntilIdle()
            assertFalse(store.state.foldersLoadFailed)
            assertEquals(null, store.state.loadError)
            assertTrue(store.state.hasFolders)
        } finally {
            store.dispose()
        }
    }

    private class Client(
        private val failSave: Boolean = false,
        private var failFoldersOnce: Boolean = false,
    ) : ChatOps {
        var saved: ArchiveSettings? = null

        override suspend fun getChats(): Outcome<List<Chat>> = Outcome.Ok(emptyList())

        override suspend fun loadMoreChats(
            offsetDate: Int,
            offsetId: Int,
            offsetPeerId: Long,
        ): Outcome<List<Chat>> = Outcome.Ok(emptyList())

        override suspend fun getFolders(): Outcome<List<Folder>> {
            if (failFoldersOnce) {
                failFoldersOnce = false
                return Outcome.Err("offline")
            }
            return Outcome.Ok(listOf(Folder(id = 0, title = "All"), Folder(id = 2, title = "Work")))
        }

        override suspend fun readHistory(
            chatId: PeerId,
            maxId: Int,
        ): Outcome<Unit> = Outcome.Ok(Unit)

        override suspend fun setTyping(
            chatId: PeerId,
            typing: Boolean,
        ): Outcome<Unit> = Outcome.Ok(Unit)

        override suspend fun getArchiveSettings(): Outcome<ArchiveSettings> =
            Outcome.Ok(ArchiveSettings(keepArchivedUnmuted = true))

        override suspend fun setArchiveSettings(settings: ArchiveSettings): Outcome<ArchiveSettings> {
            if (failSave) return Outcome.Err("AUTOARCHIVE_NOT_AVAILABLE")
            saved = settings
            return Outcome.Ok(settings)
        }
    }
}
