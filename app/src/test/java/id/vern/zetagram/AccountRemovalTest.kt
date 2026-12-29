package id.vern.zetagram

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class AccountRemovalTest {
    @Test
    fun authorizationRouteKeepsCurrentAndSeparatesOtherAccounts() {
        assertEquals(
            AccountAuthorizationRoute.Current,
            accountAuthorizationRoute(emptyList(), null, 22),
        )
        assertEquals(
            AccountAuthorizationRoute.Current,
            accountAuthorizationRoute(listOf(11L, 22L), 22, 22),
        )
        assertEquals(
            AccountAuthorizationRoute.Registered,
            accountAuthorizationRoute(listOf(11L, 22L), 11, 22),
        )
        assertEquals(
            AccountAuthorizationRoute.Additional,
            accountAuthorizationRoute(listOf(11L), 11, 22),
        )
    }

    @Test
    fun signedOutRegisteredReloginRecreatesToBindNewPushCoordinator() {
        // Active and registered accounts do not change when a signed-out
        // registered account signs in again, but its push coordinator is new.
        assertTrue(
            shouldRecreateAfterAuthorization(
                adopted = true,
                registeredChanged = false,
                activeChanged = false,
                clientChanged = false,
                pushBoundBefore = false,
                pushBoundAfter = true,
            ),
        )
        assertFalse(
            shouldRecreateAfterAuthorization(
                adopted = true,
                registeredChanged = false,
                activeChanged = false,
                clientChanged = false,
                pushBoundBefore = true,
                pushBoundAfter = true,
            ),
        )
        assertFalse(
            shouldRecreateAfterAuthorization(
                adopted = false,
                registeredChanged = false,
                activeChanged = false,
                clientChanged = false,
                pushBoundBefore = false,
                pushBoundAfter = false,
            ),
        )
        assertTrue(
            shouldRecreateAfterAuthorization(
                adopted = false,
                registeredChanged = false,
                activeChanged = false,
                clientChanged = true,
                pushBoundBefore = false,
                pushBoundAfter = false,
            ),
        )
    }

    @Test
    fun accountPushIsCurrentOnlyWhenTheSameCoordinatorIsRouted() {
        val coordinator = Any()
        assertTrue(accountPushCurrent(coordinator, coordinator, usesRuntimeClient = true))
        // A coordinator left unrouted by a cancelled teardown is stopped,
        // so it must not count as current even on the same client.
        assertFalse(accountPushCurrent(coordinator, null, usesRuntimeClient = true))
        assertFalse(accountPushCurrent(coordinator, Any(), usesRuntimeClient = true))
        assertFalse(accountPushCurrent(coordinator, coordinator, usesRuntimeClient = false))
        assertFalse(accountPushCurrent(null, null, usesRuntimeClient = true))
    }

    @Test
    fun sessionFileCleanupRemovesOnlyThatAccountSession() {
        val root = Files.createTempDirectory("monogram-session-cleanup").toFile()
        try {
            val account = root.resolve("accounts/11").apply { mkdirs() }
            val session = account.resolve("mtproto.session.json").apply { writeText("session") }
            val sidecars = listOf(".tmp", ".key", ".key.bak", ".key.new").map { suffix ->
                root.resolve("accounts/11/mtproto.session.json$suffix").apply { writeText("sidecar") }
            }
            val other = root.resolve("accounts/22/mtproto.session.json").apply {
                parentFile.mkdirs()
                writeText("other")
            }

            deleteAccountSessionFiles(session)

            assertFalse(session.exists())
            assertTrue(sidecars.none { it.exists() })
            assertTrue(other.exists())
            deleteAccountSessionFiles(session)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun adoptionRejectsExistingAccountStorageWithoutDeletingIt() {
        val root = Files.createTempDirectory("monogram-adoption-storage").toFile()
        try {
            val files = root.resolve("files")
            val noBackup = root.resolve("no-backup")
            val database = root.resolve("databases/monogram-account-22.db")
            val paths = listOf(
                files.resolve("accounts/22"),
                files.resolve("session-identity-22.json"),
                noBackup.resolve("outgoing-media/22"),
                database,
                root.resolve("databases/monogram-account-22.db-journal"),
                root.resolve("databases/monogram-account-22.db-wal"),
                root.resolve("databases/monogram-account-22.db-shm"),
            )
            requireVacantAccountStorage(files, noBackup, database, 22)
            paths.forEach { path ->
                path.parentFile.mkdirs()
                path.writeText("existing")
                assertTrue(runCatching {
                    requireVacantAccountStorage(
                        files,
                        noBackup,
                        database,
                        22
                    )
                }.isFailure)
                assertTrue(path.readText() == "existing")
                path.delete()
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun legacyOutgoingCleanupDoesNotEnterOtherAccountDirectories() {
        val root = Files.createTempDirectory("monogram-legacy-outgoing").toFile().canonicalFile
        try {
            val id = "123e4567-e89b-12d3-a456-426614174000"
            val legacy = root.resolve("$id.bin").apply { writeText("legacy") }
            val partial = root.resolve("$id.bin.part").apply { writeText("partial") }
            val unrelated = root.resolve("notes.bin").apply { writeText("shared") }
            val other = root.resolve("22/$id.bin").apply {
                parentFile.mkdirs()
                writeText("other")
            }

            deleteLegacyOutgoingMedia(root)

            assertFalse(legacy.exists())
            assertFalse(partial.exists())
            assertTrue(unrelated.exists())
            assertTrue(other.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun legacyFileCleanupPreservesOtherAccountAndSharedFiles() {
        val root = Files.createTempDirectory("monogram-legacy-removal").toFile()
        try {
            val session = root.resolve("mtproto.session.json").apply { writeText("session") }
            val sidecars = listOf(
                "mtproto.session.json.tmp", "mtproto.session.tmp", "mtproto.session.json.key",
                "mtproto.session.json.key.bak", "mtproto.session.json.key.new",
            ).map { root.resolve(it).apply { writeText("sidecar") } }
            val identity = root.resolve("session-identity.json").apply { writeText("identity") }
            val shared = root.resolve("shared.txt").apply { writeText("shared") }
            val other = root.resolve("accounts/22/mtproto.session.json").apply {
                parentFile.mkdirs()
                writeText("other")
            }

            deleteLegacyAccountFiles(root)

            assertFalse(session.exists())
            assertTrue(sidecars.none { it.exists() })
            assertFalse(identity.exists())
            assertTrue(shared.exists())
            assertTrue(other.exists())
            deleteLegacyAccountFiles(root)
        } finally {
            root.deleteRecursively()
        }
    }
}
