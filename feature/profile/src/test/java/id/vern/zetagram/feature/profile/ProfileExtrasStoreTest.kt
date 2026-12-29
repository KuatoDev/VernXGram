package id.vern.zetagram.feature.profile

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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.AccountUsername
import id.vern.zetagram.core.models.AuthState
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.EmojiStatusOption
import id.vern.zetagram.core.models.Folder
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.Profile
import id.vern.zetagram.core.models.ProfileMusicTrack
import id.vern.zetagram.core.models.SelfProfileExtras
import id.vern.zetagram.network.bridge.MtprotoClient
import id.vern.zetagram.network.bridge.MtprotoUpdate
import id.vern.zetagram.network.bridge.UpdatesCursor

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileExtrasStoreTest {
    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun refreshLoadsExtrasAndFiltersSavedMusic() = runTest {
        val client = StubClient()
        val store = ProfileExtrasStoreFactory(DefaultStoreFactory(), client).create()
        try {
            store.accept(ProfileExtrasStore.Intent.Refresh)
            advanceUntilIdle()
            assertEquals(2, store.state.extras?.birthdayDay)
            assertEquals(listOf(5L), store.state.emojiStatusOptions.map { it.documentId })
            assertEquals(listOf(42L), store.state.backgroundEmojis)
            assertEquals(listOf(9L), store.state.musicCandidates.map { it.documentId })
            assertEquals(
                listOf("channel"),
                store.state.channelCandidates.map { it.title },
            )
            assertNull(store.state.error)
        } finally {
            store.dispose()
        }
    }

    @Test
    fun moveUsernameReordersFullListAndClearEmojiStatusSendsZero() = runTest {
        val client = StubClient()
        val store = ProfileExtrasStoreFactory(DefaultStoreFactory(), client).create()
        try {
            store.accept(ProfileExtrasStore.Intent.Refresh)
            advanceUntilIdle()
            store.accept(ProfileExtrasStore.Intent.MoveUsername("collectible", up = true))
            advanceUntilIdle()
            assertEquals(listOf("collectible", "main"), client.reordered)
            store.accept(ProfileExtrasStore.Intent.SetEmojiStatus(null))
            advanceUntilIdle()
            assertEquals(0L, client.emojiStatusDocumentId)
            store.accept(
                ProfileExtrasStore.Intent.SetEmojiStatus(
                    EmojiStatusOption(documentId = 5L, collectibleId = 9L, until = 123),
                ),
            )
            advanceUntilIdle()
            assertEquals(9L, client.emojiStatusCollectibleId)
            assertEquals(123, client.emojiStatusUntil)
            assertNull(store.state.busyKey)
        } finally {
            store.dispose()
        }
    }

    @Test
    fun actionFailureNamesTheActionAndLoadFailureDoesNot() = runTest {
        val client = StubClient()
        val store = ProfileExtrasStoreFactory(DefaultStoreFactory(), client).create()
        try {
            store.accept(ProfileExtrasStore.Intent.Refresh)
            advanceUntilIdle()
            client.failEmojiStatus = true
            store.accept(
                ProfileExtrasStore.Intent.SetEmojiStatus(
                    EmojiStatusOption(documentId = 5L),
                ),
            )
            advanceUntilIdle()
            assertEquals("PREMIUM_ACCOUNT_REQUIRED", store.state.error)
            assertEquals("emoji-status", store.state.errorActionKey)
            client.failEmojiStatus = false
            client.failExtrasLoad = true
            store.accept(ProfileExtrasStore.Intent.Refresh)
            advanceUntilIdle()
            assertEquals("offline", store.state.error)
            assertNull(store.state.errorActionKey)
        } finally {
            store.dispose()
        }
    }

    private class StubClient : MtprotoClient {
        var reordered: List<String> = emptyList()
        var emojiStatusDocumentId: Long? = null
        var emojiStatusCollectibleId: Long? = null
        var emojiStatusUntil: Int? = null
        var failEmojiStatus: Boolean = false
        var failExtrasLoad: Boolean = false

        override suspend fun getSelfProfileExtras(): Outcome<SelfProfileExtras> =
            if (failExtrasLoad) {
                Outcome.Err("offline")
            } else {
                Outcome.Ok(
                    SelfProfileExtras(
                        birthdayDay = 2,
                        birthdayMonth = 3,
                        savedMusic = ProfileMusicTrack(documentId = 8L, title = "saved"),
                        usernames = listOf(
                            AccountUsername("main", active = true, editable = true),
                            AccountUsername(
                                "collectible",
                                active = true,
                                editable = false,
                            ),
                        ),
                    ),
                )
            }

        override suspend fun getEmojiStatusOptions() =
            Outcome.Ok(listOf(EmojiStatusOption(documentId = 5L)))

        override suspend fun setEmojiStatus(
            documentId: Long,
            collectibleId: Long?,
            until: Int?,
        ): Outcome<Boolean> {
            emojiStatusDocumentId = documentId
            emojiStatusCollectibleId = collectibleId
            emojiStatusUntil = until
            return if (failEmojiStatus) {
                Outcome.Err("PREMIUM_ACCOUNT_REQUIRED")
            } else {
                Outcome.Ok(true)
            }
        }

        override suspend fun getDefaultBackgroundEmojis() = Outcome.Ok(listOf(42L))

        override suspend fun getMusicCandidates() = Outcome.Ok(
            listOf(
                ProfileMusicTrack(documentId = 8L, title = "saved"),
                ProfileMusicTrack(documentId = 9L, title = "other"),
            ),
        )

        override suspend fun reorderUsernames(order: List<String>): Outcome<Boolean> {
            reordered = order
            return Outcome.Ok(true)
        }

        override suspend fun connect() = Outcome.Ok(Unit)
        override suspend fun sendAuthCode(phone: String) = unused<AuthState.AwaitingCode>()
        override suspend fun signIn(phone: String, phoneCodeHash: String, code: String) =
            unused<AuthState>()
        override suspend fun checkPassword(password: String) = unused<AuthState.Authorized>()
        override suspend fun getChats() = Outcome.Ok(
            listOf(
                Chat(id = PeerId(-1000000000001L), title = "channel", isChannel = true),
                Chat(id = PeerId(-2L), title = "group", isGroup = true),
            ),
        )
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
