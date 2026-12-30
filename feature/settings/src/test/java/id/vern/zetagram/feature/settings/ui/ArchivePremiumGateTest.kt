package id.vern.zetagram.feature.settings.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchivePremiumGateTest {
    @Test
    fun autoArchiveHidesOnlyForKnownFreeAccount() {
        assertFalse(showAutoArchive(isPremium = false, autoArchive = false))
        assertTrue(showAutoArchive(isPremium = true, autoArchive = false))
        // Unknown status must not hide the door from a Premium user.
        assertTrue(showAutoArchive(isPremium = null, autoArchive = false))
        // An already-enabled value stays visible so it can be turned off.
        assertTrue(showAutoArchive(isPremium = false, autoArchive = true))
    }
}
