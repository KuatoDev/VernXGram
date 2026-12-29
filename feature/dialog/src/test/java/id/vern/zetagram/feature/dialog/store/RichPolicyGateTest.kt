package id.vern.zetagram.feature.dialog.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import id.vern.zetagram.core.models.RichMessagePolicy
import id.vern.zetagram.core.models.RichPostingMode

class RichPolicyGateTest {
    private fun policy(posting: RichPostingMode, maxTextLength: Int = 100) = RichMessagePolicy(
        posting = posting,
        maxTextLength = maxTextLength,
        maxBlocks = 10,
        maxDepth = 3,
        maxMedia = 0,
        maxTableColumns = 0,
    )

    @Test
    fun disabledPostingIsRejectedByName() {
        assertEquals(
            "disabled",
            richPolicyError(policy(RichPostingMode.Disabled), isPremium = true, markdownLength = 1),
        )
    }

    @Test
    fun premiumPostingRejectsNonPremiumByName() {
        assertEquals(
            "premium",
            richPolicyError(policy(RichPostingMode.Premium), isPremium = false, markdownLength = 1),
        )
        assertNull(
            richPolicyError(policy(RichPostingMode.Premium), isPremium = true, markdownLength = 1),
        )
    }

    @Test
    fun enabledPostingAllowsAnyAccountWithinLength() {
        assertNull(
            richPolicyError(policy(RichPostingMode.Enabled), isPremium = false, markdownLength = 100),
        )
        assertEquals(
            "too_long",
            richPolicyError(policy(RichPostingMode.Enabled), isPremium = false, markdownLength = 101),
        )
    }
}
