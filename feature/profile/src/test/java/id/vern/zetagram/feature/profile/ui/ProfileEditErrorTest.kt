package id.vern.zetagram.feature.profile.ui

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileEditErrorTest {
    @Test
    fun premiumRequiredMessagesAreRecognizedRawAndCatalog() {
        assertTrue(isPremiumRequiredMessage("PREMIUM_ACCOUNT_REQUIRED"))
        assertTrue(isPremiumRequiredMessage("RPC 403: PRIVACY_PREMIUM_REQUIRED"))
        assertTrue(
            isPremiumRequiredMessage(
                "A premium account is required to execute this action.",
            ),
        )
        assertTrue(
            isPremiumRequiredMessage(
                "You need a [Telegram Premium subscription]" +
                    "(https://core.telegram.org/api/premium) to send a message to this user.",
            ),
        )
    }

    @Test
    fun otherServerMessagesStayVerbatim() {
        assertFalse(isPremiumRequiredMessage("USERNAME_OCCUPIED"))
        assertFalse(isPremiumRequiredMessage("BIO_TOO_LONG"))
        // A flood wait that offers Premium as a way out keeps its wait time.
        assertFalse(
            isPremiumRequiredMessage(
                "Please wait 120 seconds before repeating the action, or purchase a " +
                    "[Telegram Premium subscription](https://core.telegram.org/api/premium) " +
                    "to remove this rate limit.",
            ),
        )
        assertFalse(isPremiumRequiredMessage("FLOOD_PREMIUM_WAIT_120"))
    }

    @Test
    fun feb29BirthdayWithoutYearOpensOnFeb29InNonLeapYear() {
        val today = LocalDate.of(2026, 12, 29)
        assertEquals(
            LocalDate.of(2024, 2, 29),
            birthdayPickerInitialDate(day = 29, month = 2, year = null, today = today),
        )
        assertEquals(
            LocalDate.of(2028, 2, 29),
            birthdayPickerInitialDate(
                day = 29,
                month = 2,
                year = null,
                today = LocalDate.of(2028, 6, 1),
            ),
        )
    }

    @Test
    fun birthdayPickerInitialDateKeepsOrdinaryDates() {
        val today = LocalDate.of(2026, 12, 29)
        assertEquals(
            LocalDate.of(2026, 3, 2),
            birthdayPickerInitialDate(day = 2, month = 3, year = null, today = today),
        )
        assertEquals(
            LocalDate.of(1992, 2, 28),
            birthdayPickerInitialDate(day = 28, month = 2, year = 1992, today = today),
        )
        assertEquals(
            today,
            birthdayPickerInitialDate(day = null, month = null, year = null, today = today),
        )
    }
}
