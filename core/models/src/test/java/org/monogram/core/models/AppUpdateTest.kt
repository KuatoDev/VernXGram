package org.monogram.core.models

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateTest {
    @Test
    fun inAppUpdatesDisabledForDebugAndPlay() {
        assertFalse(AppUpdate.inAppUpdatesEnabled("debug"))
        assertFalse(AppUpdate.inAppUpdatesEnabled("play"))
        assertFalse(AppUpdate.inAppUpdatesEnabled("Play"))
    }

    @Test
    fun inAppUpdatesEnabledForDirectBuilds() {
        assertTrue(AppUpdate.inAppUpdatesEnabled("release"))
        assertTrue(AppUpdate.inAppUpdatesEnabled("beta"))
    }
}
