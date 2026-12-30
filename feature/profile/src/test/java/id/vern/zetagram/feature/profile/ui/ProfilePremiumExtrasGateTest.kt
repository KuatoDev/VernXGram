package id.vern.zetagram.feature.profile.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfilePremiumExtrasGateTest {
    @Test
    fun premiumProfileExtrasHideOnlyForKnownFreeAccount() {
        assertFalse(profilePremiumExtrasVisible(premium = false))
        assertTrue(profilePremiumExtrasVisible(premium = true))
        // Unknown status must not hide the doors from a Premium user.
        assertTrue(profilePremiumExtrasVisible(premium = null))
    }
}
