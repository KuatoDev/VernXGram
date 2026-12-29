package id.vern.zetagram.feature.settings

import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import java.lang.reflect.Proxy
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.TwoStepState
import id.vern.zetagram.network.bridge.DialogOffset
import id.vern.zetagram.network.bridge.DialogPage
import id.vern.zetagram.network.bridge.MtprotoClient

@OptIn(ExperimentalCoroutinesApi::class)
class AccountStoreChatsTest {
    @Before
    fun setup() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun cleanup() {
        Dispatchers.resetMain()
    }

    @Test
    fun refreshLoadsEveryDialogPage() = runTest {
        val client = Client(
            pages = mapOf(
                0 to DialogPage(
                    chats = listOf(chat(1), chat(2)),
                    nextOffset = DialogOffset(100, 10, 2L),
                    terminal = false,
                ),
                100 to DialogPage(
                    // Chat 2 repeats at the page boundary; it stays once.
                    chats = listOf(chat(2), chat(3)),
                    nextOffset = DialogOffset(90, 9, 3L),
                    terminal = false,
                ),
                90 to DialogPage(
                    chats = listOf(chat(4)),
                    nextOffset = null,
                    terminal = true,
                ),
            ),
        )
        val store = AccountStoreFactory(DefaultStoreFactory(), client.asMtprotoClient()).create()
        try {
            store.accept(AccountStore.Intent.Refresh)
            advanceUntilIdle()
            assertEquals(listOf(1L, 2L, 3L, 4L), store.state.chats.map { it.id.value })
            assertFalse(store.state.chatsIncomplete)
            assertEquals(listOf(0, 100, 90), client.requestedOffsets)
        } finally {
            store.dispose()
        }
    }

    @Test
    fun sliceWithoutCursorFailsExplicitly() = runTest {
        val client = Client(
            pages = mapOf(
                0 to DialogPage(
                    chats = listOf(chat(1)),
                    nextOffset = null,
                    terminal = false,
                ),
            ),
        )
        val store = AccountStoreFactory(DefaultStoreFactory(), client.asMtprotoClient()).create()
        try {
            store.accept(AccountStore.Intent.Refresh)
            advanceUntilIdle()
            assertTrue(store.state.chatsIncomplete)
            assertTrue(store.state.error.orEmpty().startsWith("FAILED: chat list incomplete"))
            assertTrue(store.state.chats.isEmpty())
        } finally {
            store.dispose()
        }
    }

    @Test
    fun repeatedCursorFailsExplicitly() = runTest {
        val client = Client(
            pages = mapOf(
                0 to DialogPage(
                    chats = listOf(chat(1)),
                    nextOffset = DialogOffset(100, 10, 1L),
                    terminal = false,
                ),
                100 to DialogPage(
                    chats = listOf(chat(2)),
                    nextOffset = DialogOffset(100, 10, 1L),
                    terminal = false,
                ),
            ),
        )
        val store = AccountStoreFactory(DefaultStoreFactory(), client.asMtprotoClient()).create()
        try {
            store.accept(AccountStore.Intent.Refresh)
            advanceUntilIdle()
            assertTrue(store.state.chatsIncomplete)
            assertTrue(store.state.error.orEmpty().contains("repeated cursor"))
        } finally {
            store.dispose()
        }
    }

    @Test
    fun exportIncludesChatsPastFirstPageAndFailsWhenIncomplete() = runTest {
        val complete = Client(
            pages = mapOf(
                0 to DialogPage(
                    chats = listOf(chat(1)),
                    nextOffset = DialogOffset(100, 10, 1L),
                    terminal = false,
                ),
                100 to DialogPage(
                    chats = listOf(chat(2)),
                    nextOffset = null,
                    terminal = true,
                ),
            ),
        )
        val store = AccountStoreFactory(
            DefaultStoreFactory(),
            complete.asMtprotoClient(),
        ).create()
        try {
            store.accept(AccountStore.Intent.ExportData(null))
            advanceUntilIdle()
            val json = store.state.exportJson.orEmpty()
            assertTrue(json.contains("\"title\":\"Chat 1\""))
            assertTrue(json.contains("\"title\":\"Chat 2\""))
            assertFalse(store.state.chatsIncomplete)
        } finally {
            store.dispose()
        }

        val incomplete = Client(
            pages = mapOf(
                0 to DialogPage(
                    chats = listOf(chat(1)),
                    nextOffset = DialogOffset(100, 10, 1L),
                    terminal = false,
                ),
            ),
            failOffsets = setOf(100),
        )
        val failedStore = AccountStoreFactory(
            DefaultStoreFactory(),
            incomplete.asMtprotoClient(),
        ).create()
        try {
            failedStore.accept(AccountStore.Intent.ExportData(null))
            advanceUntilIdle()
            assertNull(failedStore.state.exportJson)
            assertTrue(failedStore.state.chatsIncomplete)
            assertTrue(failedStore.state.error.orEmpty().contains("offline"))
        } finally {
            failedStore.dispose()
        }
    }

    private fun chat(id: Long): Chat = Chat(PeerId(id), "Chat $id")

    /**
     * Fake adapted to AccountStoreFactory's MtprotoClient parameter: a proxy
     * answering only the methods these intents call, failing loudly on
     * anything else instead of silently succeeding.
     */
    private class Client(
        private val pages: Map<Int, DialogPage>,
        private val failOffsets: Set<Int> = emptySet(),
    ) {
        val requestedOffsets = mutableListOf<Int>()

        fun asMtprotoClient(): MtprotoClient =
            Proxy.newProxyInstance(
                MtprotoClient::class.java.classLoader,
                arrayOf(MtprotoClient::class.java),
            ) { _, method, args ->
                when (method.name) {
                    "getTwoStepState" ->
                        Outcome.Ok(TwoStepState(false, null, false, null, null))
                    "getAccountTtlDays" -> Outcome.Ok(365)
                    "loadDialogCatalogPage" -> {
                        val offsetDate = args[1] as Int
                        requestedOffsets += offsetDate
                        if (offsetDate in failOffsets) {
                            Outcome.Err("offline")
                        } else {
                            Outcome.Ok(
                                pages[offsetDate]
                                    ?: error("unexpected offset $offsetDate"),
                            )
                        }
                    }
                    "toString" -> "FakeMtprotoClient"
                    "hashCode" -> 0
                    "equals" -> false
                    else -> error("unexpected ${method.name}")
                }
            } as MtprotoClient
    }
}
