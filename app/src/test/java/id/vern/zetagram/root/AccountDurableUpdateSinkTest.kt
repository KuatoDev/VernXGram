package id.vern.zetagram.root

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import id.vern.zetagram.core.database.OfflineWarmup
import id.vern.zetagram.core.database.entity.UpdateCursorEntity
import id.vern.zetagram.network.bridge.DurableUpdateBatch
import id.vern.zetagram.network.bridge.MtprotoUpdate
import id.vern.zetagram.network.bridge.UpdatesCursor

class AccountDurableUpdateSinkTest {
    @Test
    fun updateMessageIdMarkerBindsPendingRowInWarmup() = runBlocking {
        val recorded = mutableListOf<Pair<Long, Int>>()
        val warmup = object : OfflineWarmup(db = null) {
            override suspend fun applyDurableBatch(
                accountGeneration: Long,
                batchId: Long,
                cursor: UpdateCursorEntity?,
                channelCursors: Map<Long, Int>,
                apply: suspend () -> Unit,
            ): Boolean {
                apply()
                return true
            }

            override suspend fun bindPendingMessageId(randomId: Long, messageId: Int) {
                recorded += randomId to messageId
            }
        }
        val sink = AccountDurableUpdateSink(warmup)
        val committed = sink.commit(
            DurableUpdateBatch(
                accountGeneration = 1L,
                batchId = 10L,
                cursor = UpdatesCursor(1, 0, 1, 1),
                channelCursors = emptyMap(),
                updates = listOf(MtprotoUpdate.Ignored("UpdateMessageId:999:44")),
            ),
        )
        assertTrue(committed)
        assertEquals(listOf(999L to 44), recorded)
    }

    @Test
    fun secretUpdateRunsBeforeCursorCommitAndFailureBlocksIt() = runBlocking {
        val order = mutableListOf<String>()
        val warmup = object : OfflineWarmup(db = null) {
            override suspend fun applyDurableBatch(
                accountGeneration: Long,
                batchId: Long,
                cursor: UpdateCursorEntity?,
                channelCursors: Map<Long, Int>,
                apply: suspend () -> Unit,
            ): Boolean {
                order += "room"
                apply()
                return true
            }
        }
        val batch = DurableUpdateBatch(
            accountGeneration = 1L,
            batchId = 11L,
            cursor = UpdatesCursor(2, 0, 1, 1),
            channelCursors = emptyMap(),
            updates = listOf(MtprotoUpdate.SecretMessagesRead(7, 100)),
        )
        val failing = AccountDurableUpdateSink(warmup, onSecretUpdate = {
            order += "secret"
            false
        })
        assertFalse(failing.commit(batch))
        assertEquals(listOf("secret"), order)

        val succeeding = AccountDurableUpdateSink(warmup, onSecretUpdate = {
            order += "secret"
            true
        })
        assertTrue(succeeding.commit(batch))
        assertEquals(listOf("secret", "secret", "room"), order)
    }
}
