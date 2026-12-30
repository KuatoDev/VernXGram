package id.vern.zetagram.core.models

import org.junit.Assert.assertNull
import org.junit.Test

class AccountStateTest {
    @Test
    fun premiumStatusStartsUnknownNotFree() {
        assertNull(AccountState().isPremium)
    }
}
