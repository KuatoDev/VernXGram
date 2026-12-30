package id.vern.zetagram.core.database

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNull
import org.junit.Test

class SessionPremiumTest {
    @Test
    fun missingPremiumCacheIsUnknownNotFree() = runBlocking {
        // No cached value: unknown, so Premium doors must not hide.
        assertNull(SessionMetadataStore().readPremium())
    }
}
