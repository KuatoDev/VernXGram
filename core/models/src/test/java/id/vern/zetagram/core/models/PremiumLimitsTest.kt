package id.vern.zetagram.core.models

import org.junit.Assert.assertEquals
import org.junit.Test

class PremiumLimitsTest {
    @Test
    fun tierSelectsPublishedLimit() {
        assertEquals(2L * 1024 * 1024 * 1024, PremiumLimits.uploadFileBytes.forTier(false))
        assertEquals(4L * 1024 * 1024 * 1024, PremiumLimits.uploadFileBytes.forTier(true))
        assertEquals(4_096L, PremiumLimits.messageLength.forTier(false))
        assertEquals(8_192L, PremiumLimits.messageLength.forTier(true))
        assertEquals(1_024L, PremiumLimits.captionLength.forTier(false))
        assertEquals(4_096L, PremiumLimits.captionLength.forTier(true))
    }
}
