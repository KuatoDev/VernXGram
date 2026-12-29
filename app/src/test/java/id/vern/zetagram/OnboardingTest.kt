package id.vern.zetagram

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingTest {
    @Test
    fun showsOnFirstRunBeforeSignIn() {
        assertTrue(onboardingShouldShow(completedVersion = 0, startOnHome = false))
    }

    @Test
    fun neverBlocksAnExistingSession() {
        assertFalse(onboardingShouldShow(completedVersion = 0, startOnHome = true))
    }

    @Test
    fun staysHiddenAfterCompletion() {
        assertFalse(
            onboardingShouldShow(
                completedVersion = ONBOARDING_VERSION,
                startOnHome = false,
            ),
        )
    }
}
