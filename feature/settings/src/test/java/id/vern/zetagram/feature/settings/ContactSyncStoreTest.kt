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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.ContactImportMatch
import id.vern.zetagram.core.models.ContactImportResult
import id.vern.zetagram.core.models.ContactImportSpec
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.network.bridge.message.MessageOps

@OptIn(ExperimentalCoroutinesApi::class)
class ContactSyncStoreTest {
    @Before fun setup() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanup() { Dispatchers.resetMain() }

    private fun client(
        delete: suspend () -> Outcome<Unit> = { error("delete must not be called") },
        import: suspend (List<ContactImportSpec>) -> Outcome<ContactImportResult> =
            { error("import must not be called") },
    ): MessageOps {
        val unused = Proxy.newProxyInstance(
            MessageOps::class.java.classLoader,
            arrayOf(MessageOps::class.java),
        ) { _, method, _ -> error("Unexpected API: ${method.name}") } as MessageOps
        return object : MessageOps by unused {
            override suspend fun importContacts(
                contacts: List<ContactImportSpec>,
            ): Outcome<ContactImportResult> = import(contacts)

            override suspend fun deleteSyncedContacts(): Outcome<Unit> = delete()
        }
    }

    private fun specs(count: Int): List<ContactImportSpec> = (1..count).map {
        ContactImportSpec(it.toLong(), "+1555000%04d".format(it), "Name$it")
    }

    @Test
    fun syncImportsInBatchesAndAggregatesCounts() = runTest {
        val batches = mutableListOf<Int>()
        val store = ContactSyncStoreFactory(
            DefaultStoreFactory(),
            client { contacts ->
                batches += contacts.size
                Outcome.Ok(
                    ContactImportResult(
                        imported = contacts.take(1).map {
                            ContactImportMatch(it.clientId, PeerId(it.clientId))
                        },
                        retryClientIds = contacts.drop(1).take(1).map { it.clientId },
                        popular = emptyList(),
                    ),
                )
            },
        ).create()
        try {
            store.accept(ContactSyncStore.Intent.Sync(specs(250), accountId = 42L))
            advanceUntilIdle()
            assertEquals(listOf(100, 100, 50), batches)
            assertFalse(store.state.syncing)
            assertEquals(250, store.state.sent)
            assertEquals(3, store.state.matched)
            assertEquals(3, store.state.retry)
            assertTrue(store.state.completedAtMillis > 0L)
        } finally {
            store.dispose()
        }
    }

    @Test
    fun failedBatchStopsSyncAndKeepsPartialCountsWithoutCompleting() = runTest {
        var calls = 0
        val store = ContactSyncStoreFactory(
            DefaultStoreFactory(),
            client { contacts ->
                calls++
                if (calls == 1) {
                    Outcome.Ok(
                        ContactImportResult(
                            imported = contacts.map {
                                ContactImportMatch(it.clientId, PeerId(it.clientId))
                            },
                            retryClientIds = emptyList(),
                            popular = emptyList(),
                        ),
                    )
                } else {
                    Outcome.Err("RPC 500: INTERNAL")
                }
            },
        ).create()
        try {
            store.accept(ContactSyncStore.Intent.Sync(specs(150), accountId = 42L))
            advanceUntilIdle()
            assertEquals(2, calls)
            assertFalse(store.state.syncing)
            assertEquals(100, store.state.sent)
            assertEquals(100, store.state.matched)
            assertNotNull(store.state.error)
            assertEquals(0L, store.state.completedAtMillis)
        } finally {
            store.dispose()
        }
    }

    @Test
    fun emptySyncCompletesWithoutCallingTelegram() = runTest {
        val store = ContactSyncStoreFactory(
            DefaultStoreFactory(),
            client { error("must not be called") },
        ).create()
        try {
            store.accept(ContactSyncStore.Intent.Sync(emptyList(), accountId = 42L))
            advanceUntilIdle()
            assertFalse(store.state.syncing)
            assertEquals(0, store.state.sent)
            assertTrue(store.state.completedAtMillis > 0L)
        } finally {
            store.dispose()
        }
    }

    @Test
    fun stopDuringSyncSendsNoFurtherBatchesAndDoesNotComplete() = runTest {
        var calls = 0
        lateinit var store: ContactSyncStore
        store = ContactSyncStoreFactory(
            DefaultStoreFactory(),
            client { contacts ->
                calls++
                // The user turns sync off while the first batch is in flight.
                if (calls == 1) store.accept(ContactSyncStore.Intent.Stop)
                Outcome.Ok(
                    ContactImportResult(
                        imported = contacts.map {
                            ContactImportMatch(it.clientId, PeerId(it.clientId))
                        },
                        retryClientIds = emptyList(),
                        popular = emptyList(),
                    ),
                )
            },
        ).create()
        try {
            store.accept(ContactSyncStore.Intent.Sync(specs(250), accountId = 42L))
            advanceUntilIdle()
            assertEquals(1, calls)
            assertFalse(store.state.syncing)
            assertEquals(0L, store.state.completedAtMillis)
            assertEquals(null, store.state.error)

            // Turning sync back on runs a fresh sync to completion.
            store.accept(ContactSyncStore.Intent.Sync(specs(10), accountId = 42L))
            advanceUntilIdle()
            assertEquals(2, calls)
            assertEquals(10, store.state.sent)
            assertTrue(store.state.completedAtMillis > 0L)
        } finally {
            store.dispose()
        }
    }

    @Test
    fun syncWithoutAccountNeverCallsTelegram() = runTest {
        val store = ContactSyncStoreFactory(
            DefaultStoreFactory(),
            client { error("must not be called") },
        ).create()
        try {
            store.accept(ContactSyncStore.Intent.Sync(specs(10), accountId = 0L))
            advanceUntilIdle()
            assertFalse(store.state.syncing)
            assertEquals(0L, store.state.completedAtMillis)
        } finally {
            store.dispose()
        }
    }

    @Test
    fun deleteSyncedCompletesAndRecordsAccount() = runTest {
        var calls = 0
        val store = ContactSyncStoreFactory(
            DefaultStoreFactory(),
            client(delete = {
                calls++
                Outcome.Ok(Unit)
            }),
        ).create()
        try {
            store.accept(ContactSyncStore.Intent.DeleteSynced(accountId = 42L))
            advanceUntilIdle()
            assertEquals(1, calls)
            assertFalse(store.state.deleting)
            assertEquals(42L, store.state.deleteAccountId)
            assertEquals(null, store.state.deleteError)
            assertTrue(store.state.deletedAtMillis > 0L)
        } finally {
            store.dispose()
        }
    }

    @Test
    fun failedDeleteReportsErrorWithoutCompleting() = runTest {
        val store = ContactSyncStoreFactory(
            DefaultStoreFactory(),
            client(delete = { Outcome.Err("RPC 500: INTERNAL") }),
        ).create()
        try {
            store.accept(ContactSyncStore.Intent.DeleteSynced(accountId = 42L))
            advanceUntilIdle()
            assertFalse(store.state.deleting)
            assertNotNull(store.state.deleteError)
            assertEquals(0L, store.state.deletedAtMillis)

            // No account never reaches Telegram.
            store.accept(ContactSyncStore.Intent.DeleteSynced(accountId = 0L))
            advanceUntilIdle()
            assertEquals(42L, store.state.deleteAccountId)
        } finally {
            store.dispose()
        }
    }

    @Test
    fun preferenceKeysAreScopedPerAccount() {
        assertEquals("enabled_42", ContactSyncPreferences.key(42L, "enabled"))
        assertTrue(
            ContactSyncPreferences.key(42L, "enabled") !=
                ContactSyncPreferences.key(43L, "enabled"),
        )
        assertTrue(
            ContactSyncPreferences.key(42L, "last_at") !=
                ContactSyncPreferences.key(43L, "last_at"),
        )
    }

    @Test
    fun specsDedupeByNormalizedNumberAndSplitNames() {
        val specs = contactImportSpecs(
            listOf(
                DeviceContact("Ada Lovelace Byron", "0812-345"),
                DeviceContact("Ada Duplicate", "+62 812 345"),
                DeviceContact("", "+1 555 010 2030"),
                DeviceContact("No Number", "not a number"),
            ),
        ) { raw ->
            when (raw.filter { it.isDigit() }) {
                "0812345", "62812345" -> "+62812345"
                "15550102030" -> "+15550102030"
                else -> null
            }
        }
        assertEquals(2, specs.size)
        assertEquals(ContactImportSpec(62812345L, "+62812345", "Ada", "Lovelace Byron"), specs[0])
        assertEquals(ContactImportSpec(15550102030L, "+15550102030", "+15550102030"), specs[1])
    }
}
