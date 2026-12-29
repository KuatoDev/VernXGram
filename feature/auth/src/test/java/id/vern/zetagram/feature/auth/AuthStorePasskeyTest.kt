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
class AuthStorePasskeyTest {
    @Before fun setup() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanup() { Dispatchers.resetMain() }

    @Test fun cancellationReleasesLoadingAndAllowsAnotherRequest() = runTest {
        val store = AuthStoreFactory(DefaultStoreFactory(), Client().asMtprotoClient()).create()
        try {
            store.accept(AuthStore.Intent.StartPasskeyLogin)
            advanceUntilIdle()
            assertNotNull(store.state.passkeyOptions)
            store.accept(AuthStore.Intent.PasskeyResult(null))
            advanceUntilIdle()
            assertFalse(store.state.loading)
            assertNull(store.state.passkeyOptions)
            assertNull(store.state.error)
            store.accept(AuthStore.Intent.StartPasskeyLogin)
            advanceUntilIdle()
            assertNotNull(store.state.passkeyOptions)
        } finally { store.dispose() }
    }

    @Test fun passwordRequiredContinuesToExistingPasswordScreen() = runTest {
        val store = AuthStoreFactory(DefaultStoreFactory(), Client().asMtprotoClient()).create()
        try {
            store.accept(AuthStore.Intent.StartPasskeyLogin)
            advanceUntilIdle()
            store.accept(AuthStore.Intent.PasskeyResult(PasskeyCredential("id", "id", "fixture")))
            advanceUntilIdle()
            assertEquals(AuthStore.Phase.PasswordEntry, store.state.phase)
            assertFalse(store.state.loading)
            assertNull(store.state.passkeyOptions)
        } finally { store.dispose() }
    }

    @Test fun providerFailureIsVisibleAndBackClearsPendingRequest() = runTest {
        val store = AuthStoreFactory(DefaultStoreFactory(), Client().asMtprotoClient()).create()
        try {
            store.accept(AuthStore.Intent.StartPasskeyLogin)
            advanceUntilIdle()
            store.accept(AuthStore.Intent.PasskeyResult(null, failed = true))
            advanceUntilIdle()
            assertEquals(AuthStore.Error.PasskeyFailed, store.state.error)
            assertFalse(store.state.loading)
            store.accept(AuthStore.Intent.StartPasskeyLogin)
            advanceUntilIdle()
            store.accept(AuthStore.Intent.BackToPhone)
            assertNull(store.state.passkeyOptions)
            assertFalse(store.state.loading)
        } finally { store.dispose() }
    }

    @Test fun clientDataMismatchStopsBeforeLoginAndAllowsRetry() = runTest {
        val client = Client()
        val store = AuthStoreFactory(DefaultStoreFactory(), client.asMtprotoClient()).create()
        try {
            store.accept(AuthStore.Intent.StartPasskeyLogin)
            advanceUntilIdle()
            store.accept(AuthStore.Intent.PasskeyResult(null, clientDataMismatch = true))
            advanceUntilIdle()
            assertEquals(AuthStore.Error.PasskeyClientDataMismatch, store.state.error)
            assertFalse(store.state.loading)
            assertNull(store.state.passkeyOptions)
            assertEquals(0, client.loginCalls)
            store.accept(AuthStore.Intent.StartPasskeyLogin)
            advanceUntilIdle()
            assertNull(store.state.error)
            assertNotNull(store.state.passkeyOptions)
        } finally { store.dispose() }
    }

    /**
     * Fake adapted to AuthStoreFactory's MtprotoClient parameter: a proxy
     * answering only the session methods AuthStore calls, failing loudly on
     * anything else instead of silently succeeding.
     */
    private class Client {
        var loginCalls = 0

        fun asMtprotoClient(): MtprotoClient =
            Proxy.newProxyInstance(
                MtprotoClient::class.java.classLoader,
                arrayOf(MtprotoClient::class.java),
            ) { _, method, _ ->
                when (method.name) {
                    "initPasskeyLogin" ->
                        Outcome.Ok(PasskeyLoginOptions("options", 2, 123))
                    "finishPasskeyLogin" -> {
                        loginCalls++
                        Outcome.Ok(AuthState.AwaitingPassword)
                    }
                    "connect", "setTestDc", "logout" -> Outcome.Ok(Unit)
                    "sendAuthCode", "signIn", "checkPassword", "resendAuthCode", "signUp" ->
                        Outcome.Err("unused")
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
