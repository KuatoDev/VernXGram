package id.vern.zetagram.feature.settings

import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.AuthState
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.FavoriteSticker
import id.vern.zetagram.core.models.Folder
import id.vern.zetagram.core.models.ManagedStickerPack
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.Profile
import id.vern.zetagram.core.models.SavedGif
import id.vern.zetagram.core.models.StickerCatalog
import id.vern.zetagram.core.models.StickerPack
import id.vern.zetagram.network.bridge.MtprotoClient
import id.vern.zetagram.network.bridge.MtprotoUpdate
import id.vern.zetagram.network.bridge.UpdatesCursor

@OptIn(ExperimentalCoroutinesApi::class)
class StickersGifsStoreTest {
    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun refreshFiltersCandidatesAlreadySavedOrFavorite() = runTest {
        val client = StubClient()
        val store = StickersGifsStoreFactory(DefaultStoreFactory(), client).create()
        try {
            store.accept(StickersGifsStore.Intent.Refresh)
            advanceUntilIdle()
            assertEquals(listOf(1L), store.state.savedGifs.map { it.documentId })
            assertEquals(listOf(2L), store.state.gifCandidates.map { it.documentId })
            assertEquals(listOf(10L), store.state.installedPacks.map { it.id })
            assertEquals(listOf(20L), store.state.trendingPacks.map { it.pack.id })
            assertEquals(listOf(30L), store.state.archivedPacks.map { it.pack.id })
            assertEquals(listOf(100L), store.state.favoriteStickers.map { it.documentId })
            assertEquals(listOf(200L), store.state.stickerCandidates.map { it.documentId })
            assertNull(store.state.error)
            assertFalse(store.state.loading)
        } finally {
            store.dispose()
        }
    }

    @Test
    fun actionsCallClientAndSurfaceErrors() = runTest {
        val client = StubClient()
        val store = StickersGifsStoreFactory(DefaultStoreFactory(), client).create()
        try {
            store.accept(StickersGifsStore.Intent.SetSavedGif(1L, unsave = true))
            advanceUntilIdle()
            assertEquals(listOf("gif:1:true"), client.calls)
            assertNull(store.state.busyKey)

            client.failNext = true
            store.accept(
                StickersGifsStore.Intent.InstallPack(
                    StickerPack(
                        id = 20L,
                        title = "Trending",
                        shortName = "trending",
                        count = 1,
                        isEmoji = false,
                        accessHash = 7L,
                    ),
                ),
            )
            advanceUntilIdle()
            assertEquals("install failed", store.state.error)
            assertNull(store.state.busyKey)
        } finally {
            store.dispose()
        }
    }

    private class StubClient : MtprotoClient {
        val calls = mutableListOf<String>()
        var failNext = false

        override suspend fun getSavedGifs() =
            Outcome.Ok(listOf(SavedGif(documentId = 1L, cacheKey = "doc:1")))

        override suspend fun getGifCandidates() = Outcome.Ok(
            listOf(
                SavedGif(documentId = 1L, cacheKey = "doc:1"),
                SavedGif(documentId = 2L, cacheKey = "doc:2"),
            ),
        )

        override suspend fun setSavedGif(documentId: Long, unsave: Boolean): Outcome<Boolean> {
            calls += "gif:$documentId:$unsave"
            return Outcome.Ok(true)
        }

        override suspend fun getAllStickers(hash: Long) = Outcome.Ok(
            StickerCatalog(
                hash = 0L,
                notModified = false,
                sets = listOf(
                    StickerPack(10L, "Installed", "installed", 1, false, accessHash = 1L),
                ),
            ),
        )

        override suspend fun getEmojiStickers(hash: Long) =
            Outcome.Ok(StickerCatalog(hash = 0L, notModified = false))

        override suspend fun getTrendingStickerSets() = Outcome.Ok(
            listOf(
                ManagedStickerPack(
                    StickerPack(20L, "Trending", "trending", 1, false, accessHash = 7L),
                ),
            ),
        )

        override suspend fun getArchivedStickerSets() = Outcome.Ok(
            listOf(
                ManagedStickerPack(
                    StickerPack(30L, "Archived", "archived", 1, false, accessHash = 8L),
                    archived = true,
                    installed = true,
                ),
            ),
        )

        override suspend fun installStickerSet(
            setId: Long,
            accessHash: Long,
            archived: Boolean,
        ): Outcome<Boolean> {
            calls += "install:$setId:$accessHash:$archived"
            return if (failNext) Outcome.Err("install failed") else Outcome.Ok(true)
        }

        override suspend fun getFavoriteStickers() =
            Outcome.Ok(listOf(FavoriteSticker(documentId = 100L, alt = "x")))

        override suspend fun getStickerCandidates() = Outcome.Ok(
            listOf(
                FavoriteSticker(documentId = 100L, alt = "x"),
                FavoriteSticker(documentId = 200L, alt = "y"),
            ),
        )

        override suspend fun connect() = Outcome.Ok(Unit)
        override suspend fun sendAuthCode(phone: String) = unused<AuthState.AwaitingCode>()
        override suspend fun signIn(phone: String, phoneCodeHash: String, code: String) =
            unused<AuthState>()
        override suspend fun checkPassword(password: String) = unused<AuthState.Authorized>()
        override suspend fun getChats() = Outcome.Ok(emptyList<Chat>())
        override suspend fun loadMoreChats(offsetDate: Int, offsetId: Int, offsetPeerId: Long) =
            Outcome.Ok(emptyList<Chat>())
        override suspend fun getFolders() = Outcome.Ok(emptyList<Folder>())
        override suspend fun getHistory(chatId: PeerId, limit: Int) =
            Outcome.Ok(emptyList<Message>())
        override suspend fun getHistoryPage(
            chatId: PeerId,
            limit: Int,
            offsetId: Int,
            offsetDate: Int,
            addOffset: Int,
        ) = Outcome.Ok(emptyList<Message>())
        override suspend fun searchMessages(chatId: PeerId, query: String, limit: Int) =
            Outcome.Ok(emptyList<Message>())
        override suspend fun getPinnedMessages(chatId: PeerId, limit: Int) =
            Outcome.Ok(emptyList<Message>())
        override suspend fun sendText(
            chatId: PeerId,
            text: String,
            replyToMsgId: Int,
            entitiesJson: String?,
            topMsgId: Int,
            webpageUrl: String?,
            randomId: Long,
        ) = unused<Message>()
        override suspend fun sendPhoto(
            chatId: PeerId,
            path: String,
            caption: String,
            replyToMsgId: Int,
            topMsgId: Int,
            entitiesJson: String?,
        ) = unused<Message>()
        override suspend fun editText(
            chatId: PeerId,
            messageId: Int,
            text: String,
            entitiesJson: String?,
        ) = unused<Message>()
        override suspend fun deleteMessage(chatId: PeerId, messageId: Int, revoke: Boolean) =
            Outcome.Ok(Unit)
        override suspend fun forwardMessage(fromChatId: PeerId, messageId: Int, toChatId: PeerId) =
            Outcome.Ok(emptyList<Message>())
        override suspend fun readHistory(chatId: PeerId, maxId: Int) = Outcome.Ok(Unit)
        override suspend fun setTyping(chatId: PeerId, typing: Boolean) = Outcome.Ok(Unit)
        override suspend fun getProfile(peerId: PeerId): Outcome<Profile> =
            Outcome.Err("offline")
        override suspend fun downloadMessageMedia(
            chatId: PeerId,
            messageId: Int,
            destPath: String,
        ) = unused<String>()
        override suspend fun downloadMessageThumb(
            chatId: PeerId,
            messageId: Int,
            destPath: String,
        ) = unused<String>()
        override suspend fun getUpdatesState() = Outcome.Ok(UpdatesCursor(0, 0, 0, 0))
        override fun updates(): Flow<MtprotoUpdate> = MutableSharedFlow()
        override fun sessionLost(): Flow<Unit> = emptyFlow()
        override fun libraryVersion() = "test"
        override suspend fun logout(): Outcome<Unit> = Outcome.Ok(Unit)
        override fun close() = Unit
        private fun <T> unused(): Outcome<T> = Outcome.Err("unused")
    }
}
