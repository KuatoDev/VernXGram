package id.vern.zetagram.feature.profile.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GmSendAsPremiumGateTest {
    @Test
    fun premiumSendAsPeerHidesOnlyForKnownFreeAccount() {
        assertFalse(gmSendAsPeerVisible(premium = false, premiumRequired = true, isDefault = false))
        assertTrue(gmSendAsPeerVisible(premium = true, premiumRequired = true, isDefault = false))
        // Unknown status must not hide the door from a Premium user.
        assertTrue(gmSendAsPeerVisible(premium = null, premiumRequired = true, isDefault = false))
        // Free peers and the current default stay visible for a free account.
        assertTrue(gmSendAsPeerVisible(premium = false, premiumRequired = false, isDefault = false))
        assertTrue(gmSendAsPeerVisible(premium = false, premiumRequired = true, isDefault = true))
    }
}
