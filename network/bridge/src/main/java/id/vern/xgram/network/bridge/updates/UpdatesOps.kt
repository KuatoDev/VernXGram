package id.vern.xgram.network.bridge.updates

import kotlinx.coroutines.flow.Flow
import id.vern.xgram.core.common.Outcome
import id.vern.xgram.network.bridge.DurableUpdateSink
import id.vern.xgram.network.bridge.MtprotoUpdate
import id.vern.xgram.network.bridge.UpdatesCursor

interface UpdatesOps {
    suspend fun getUpdatesState(): Outcome<UpdatesCursor>
    fun updates(): Flow<MtprotoUpdate>
    fun sessionLost(): Flow<Unit>

    /**
     * Registers the single consumer that commits durable batches. Until one is
     * installed, saved batches stay queued and are replayed on installation.
     */
    fun installDurableUpdateSink(sink: DurableUpdateSink) = Unit
}
