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
            firebaseInitError = "Firebase gagal dimulai: konfigurasi tidak valid",
        )
        assertEquals(PushTransport.Fcm, plan.register)
        assertTrue(plan.status!!.contains("Firebase gagal dimulai"))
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
    fun fisFinalStatusNamesMissingInstallationsStatus() {
        val status = fcmTokenFailureStatus(IOException("FIS_AUTH_ERROR"))
        assertTrue(status.contains("FIS_AUTH_ERROR"))
        assertTrue(status.contains("tidak memberikan status Installations"))
    }
}
