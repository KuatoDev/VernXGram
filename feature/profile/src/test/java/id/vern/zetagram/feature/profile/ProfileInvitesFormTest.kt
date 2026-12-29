package id.vern.zetagram.feature.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import id.vern.zetagram.feature.profile.ui.parseInviteForm

class ProfileInvitesFormTest {
    @Test
    fun blankFieldsMeanNoLimitsOnCreate() {
        val values = parseInviteForm(
            title = "  ",
            expireDays = "",
            usageLimit = "",
            requestNeeded = true,
            nowSeconds = 1_000L,
            editing = false,
        )
        assertEquals(null, values?.title)
        assertEquals(null, values?.expireDate)
        assertEquals(null, values?.usageLimit)
        assertEquals(true, values?.requestNeeded)
    }

    @Test
    fun blankFieldsRemoveLimitsOnEdit() {
        val values = parseInviteForm(
            title = "Team",
            expireDays = "",
            usageLimit = "",
            requestNeeded = false,
            nowSeconds = 1_000L,
            editing = true,
        )
        assertEquals("Team", values?.title)
        assertEquals(0, values?.expireDate)
        assertEquals(0, values?.usageLimit)
    }

    @Test
    fun daysAndLimitParse() {
        val values = parseInviteForm(
            title = "",
            expireDays = "7",
            usageLimit = "10",
            requestNeeded = false,
            nowSeconds = 1_000L,
            editing = false,
        )
        assertEquals(1_000 + 7 * 86_400, values?.expireDate)
        assertEquals(10, values?.usageLimit)
    }

    @Test
    fun invalidInputRejected() {
        assertNull(
            parseInviteForm("", "0", "", false, nowSeconds = 0L, editing = false),
        )
        assertNull(
            parseInviteForm("", "", "-3", false, nowSeconds = 0L, editing = false),
        )
        assertNull(
            parseInviteForm("", "soon", "", false, nowSeconds = 0L, editing = false),
        )
    }
}
