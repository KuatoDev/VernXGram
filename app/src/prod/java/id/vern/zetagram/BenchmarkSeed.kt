package id.vern.zetagram

import android.content.Intent
import id.vern.zetagram.core.database.SessionMetadataStore

internal object BenchmarkSeed {
    suspend fun prepareForLaunch(
        app: MonogramApp,
        intent: Intent?,
    ) = Unit

    suspend fun isActive(sessionStore: SessionMetadataStore?): Boolean = false
}
