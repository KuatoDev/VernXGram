package id.vern.zetagram.core.common.push

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class PushTokensTest {
    @Test
    fun autoStaysOnFcmWhenFirebaseStartFailed() {
        // Play services is present and a UnifiedPush distributor exists,
        // but Firebase failed to start: the plan stays on FCM and names
        // the failure instead of quietly diverting to UnifiedPush.
        val plan = planPushProvider(
            requested = PushProviderMode.Auto,
            playServices = true,
            firebaseConfigured = false,
            unifiedPushAvailable = true,
            firebaseInitError = "IllegalStateException",
        )
        assertEquals(PushTransport.Fcm, plan.register)
        assertEquals("IllegalStateException", plan.status)
    }

    @Test
    fun autoUsesFcmAfterFirebaseStarted() {
        val plan = planPushProvider(
            requested = PushProviderMode.Auto,
            playServices = true,
            firebaseConfigured = true,
            unifiedPushAvailable = true,
        )
        assertEquals(PushTransport.Fcm, plan.register)
        assertNull(plan.status)
    }

    @Test
    fun autoWithoutPlayServicesStillUsesUnifiedPush() {
        val plan = planPushProvider(
            requested = PushProviderMode.Auto,
            playServices = false,
            firebaseConfigured = false,
            unifiedPushAvailable = true,
        )
        assertEquals(PushTransport.UnifiedPush, plan.register)
    }

    @Test
    fun fisFinalStatusNamesInstallationsStatusBehindIt() {
        val error = IOException(
            "FIS_AUTH_ERROR",
            FcmInstallationsException(status = "UNAVAILABLE", message = "service unavailable"),
        )
        val status = fcmTokenFailureStatus(error)
        assertTrue(status.contains("FIS_AUTH_ERROR"))
        assertTrue(status.contains("FirebaseInstallationsException(UNAVAILABLE)"))
        // Firebase's original message rides along; the pause status
        // stores this same detail, so it must not stop at the status name.
        assertTrue(status.contains("service unavailable"))
    }

    @Test
    fun fisFinalStatusIsPureErrorLog() {
        // No Installations status behind the marker: the log is the
        // throwable chain exactly, no sentence added about the absence.
        assertEquals(
            "IOException: FIS_AUTH_ERROR",
            fcmTokenFailureStatus(IOException("FIS_AUTH_ERROR")),
        )
    }
}
