package id.vern.zetagram.feature.auth

import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.*
import java.lang.reflect.Proxy
import id.vern.zetagram.network.bridge.MtprotoClient

@OptIn(ExperimentalCoroutinesApi::class)
class AuthStoreQrLoginTest {
    @Before fun setup() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanup() { Dispatchers.resetMain() }

    @Test fun scannedQrWithPasswordGoesStraightToPasswordEntryAndStays() = runTest {
        val client = Client(
            exports = ArrayDeque(
                listOf(Outcome.Ok(code()), Outcome.Ok(QrLogin.AwaitingPassword)),
            ),
            polls = ArrayDeque(listOf(Outcome.Ok(true))),
        )
        val store = AuthStoreFactory(DefaultStoreFactory(), client.asMtprotoClient()).create()
        try {
            store.accept(AuthStore.Intent.StartQrLogin)
            advanceTimeBy(2_000)
            runCurrent()
            assertEquals(AuthStore.Phase.PasswordEntry, store.state.phase)
            assertFalse(store.state.loading)
            assertNull(store.state.error)

            // No background token refresh may supersede the pending
            // authorization while the user is on the password step.
            advanceTimeBy(60_000)
            runCurrent()
            assertEquals(AuthStore.Phase.PasswordEntry, store.state.phase)
            assertEquals(2, client.exportCalls)
            assertEquals(1, client.pollCalls)

            store.accept(AuthStore.Intent.SubmitPassword("cloud-password"))
            advanceUntilIdle()
            val phase = store.state.phase
            assertTrue(phase is AuthStore.Phase.Authorized)
            assertEquals(42L, (phase as AuthStore.Phase.Authorized).session.userId.value)
        } finally { store.dispose() }
    }

    @Test fun scannedQrWithoutPasswordAuthorizesDirectly() = runTest {
        val session = AuthSession(PeerId(42), 2)
        val client = Client(
            exports = ArrayDeque(
                listOf(Outcome.Ok(code()), Outcome.Ok(QrLogin.Authorized(session))),
            ),
            polls = ArrayDeque(listOf(Outcome.Ok(true))),
        )
        val store = AuthStoreFactory(DefaultStoreFactory(), client.asMtprotoClient()).create()
        try {
            store.accept(AuthStore.Intent.StartQrLogin)
            advanceTimeBy(2_000)
            runCurrent()
            assertEquals(AuthStore.Phase.Authorized(session), store.state.phase)
            assertFalse(store.state.loading)
            assertNull(store.state.error)
            assertEquals(2, client.exportCalls)
        } finally { store.dispose() }
    }

    @Test fun exportPasswordNeededErrorGoesToPasswordEntry() = runTest {
        val client = Client(
            exports = ArrayDeque(
                listOf(
                    Outcome.Ok(code()),
                    Outcome.Err("RPC 401: SESSION_PASSWORD_NEEDED"),
                ),
            ),
            polls = ArrayDeque(listOf(Outcome.Ok(true))),
        )
        val store = AuthStoreFactory(DefaultStoreFactory(), client.asMtprotoClient()).create()
        try {
            store.accept(AuthStore.Intent.StartQrLogin)
            advanceTimeBy(2_000)
            runCurrent()
            assertEquals(AuthStore.Phase.PasswordEntry, store.state.phase)
            assertFalse(store.state.loading)
            assertNull(store.state.error)
        } finally { store.dispose() }
    }

    @Test fun pollPasswordNeededErrorGoesToPasswordEntry() = runTest {
        val client = Client(
            exports = ArrayDeque(listOf(Outcome.Ok(code()))),
            polls = ArrayDeque(listOf(Outcome.Err("RPC 401: SESSION_PASSWORD_NEEDED"))),
        )
        val store = AuthStoreFactory(DefaultStoreFactory(), client.asMtprotoClient()).create()
        try {
            store.accept(AuthStore.Intent.StartQrLogin)
            advanceTimeBy(2_000)
            runCurrent()
            assertEquals(AuthStore.Phase.PasswordEntry, store.state.phase)
            assertFalse(store.state.loading)
            assertNull(store.state.error)
            assertEquals(1, client.exportCalls)
        } finally { store.dispose() }
    }

    private fun code() = QrLogin.Code(
        link = "tg://login?token=fixture",
        expires = (System.currentTimeMillis() / 1000 + 3600).toInt(),
    )

    /**
     * Fake adapted to AuthStoreFactory's MtprotoClient parameter: a proxy
     * answering only the session methods AuthStore calls, failing loudly on
     * anything else instead of silently succeeding.
     */
    private class Client(
        private val exports: ArrayDeque<Outcome<QrLogin>>,
        private val polls: ArrayDeque<Outcome<Boolean>>,
    ) {
        var exportCalls = 0
        var pollCalls = 0

        fun asMtprotoClient(): MtprotoClient =
            Proxy.newProxyInstance(
                MtprotoClient::class.java.classLoader,
                arrayOf(MtprotoClient::class.java),
            ) { _, method, _ ->
                when (method.name) {
                    "exportLoginToken" -> {
                        exportCalls++
                        exports.removeFirst()
                    }
                    "pollLoginToken" -> {
                        pollCalls++
                        polls.removeFirst()
                    }
                    "checkPassword" ->
                        Outcome.Ok(AuthState.Authorized(AuthSession(PeerId(42), 2)))
                    "connect", "setTestDc", "logout" -> Outcome.Ok(Unit)
                    "sendAuthCode", "signIn", "resendAuthCode", "signUp" -> Outcome.Err("unused")
                    "usesTestDc" -> Outcome.Ok(false)
                    "libraryVersion" -> "fixture"
                    "close" -> Unit
                    "toString" -> "FakeMtprotoClient"
                    "hashCode" -> 0
                    "equals" -> false
                    else -> error("unexpected ${method.name}")
                }
            } as MtprotoClient
    }
}
