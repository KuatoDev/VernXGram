package id.vern.zetagram.feature.dialog.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PremiumGateTest {
    @Test
    fun premiumSendAsPeerHidesOnlyForKnownFreeAccount() {
        assertFalse(sendAsPeerVisible(premium = false, premiumRequired = true))
        assertTrue(sendAsPeerVisible(premium = true, premiumRequired = true))
        // Unknown status must not hide the door from a Premium user.
        assertTrue(sendAsPeerVisible(premium = null, premiumRequired = true))
        assertTrue(sendAsPeerVisible(premium = false, premiumRequired = false))
    }

    @Test
    fun premiumEffectHidesOnlyForKnownFreeAccount() {
        assertFalse(effectVisible(premium = false, premiumRequired = true))
        assertTrue(effectVisible(premium = true, premiumRequired = true))
        // Unknown status must not hide the door from a Premium user.
        assertTrue(effectVisible(premium = null, premiumRequired = true))
        assertTrue(effectVisible(premium = false, premiumRequired = false))
    }

    @Test
    fun botEmojiStatusHidesOnlyForKnownFreeAccount() {
        assertFalse(botEmojiStatusVisible(premium = false))
        assertTrue(botEmojiStatusVisible(premium = true))
        // Unknown status must not hide the door from a Premium user.
        assertTrue(botEmojiStatusVisible(premium = null))
    }
}
