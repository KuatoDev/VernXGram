package id.vern.zetagram.core.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContactSendSpecTest {
    @Test
    fun normalizesDeviceAndTypedPhones() {
        assertEquals("+6281234567890", normalizeContactPhone("+62 812-3456-7890"))
        assertEquals("+15555550123", normalizeContactPhone("+1 (555) 555.0123"))
        assertEquals("+6281234567890", normalizeContactPhone("6281234567890"))
    }

    @Test
    fun rejectsUnusablePhones() {
        assertNull(normalizeContactPhone(""))
        assertNull(normalizeContactPhone("+12"))
        assertNull(normalizeContactPhone("call-me"))
        assertNull(normalizeContactPhone("62+812345"))
        assertNull(normalizeContactPhone("+1234567890123456"))
    }

    @Test
    fun buildsSpecSplittingDisplayName() {
        val spec = contactSendSpec("  Ada   Lovelace Byron ", "+44 20 7946 0958")
        assertEquals(ContactSendSpec("+442079460958", "Ada", "Lovelace Byron"), spec)
        assertEquals(ContactSendSpec("+442079460958", "Ada"), contactSendSpec("Ada", "+442079460958"))
        assertNull(contactSendSpec(" ", "+442079460958"))
        assertNull(contactSendSpec("Ada", "not a phone"))
    }
}
