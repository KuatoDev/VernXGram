package id.vern.zetagram.push

import com.google.android.gms.tasks.TaskCompletionSource
import com.google.firebase.installations.FirebaseInstallationsException
import id.vern.zetagram.core.common.push.FcmInstallationsException
import id.vern.zetagram.core.common.push.fcmInstallationsStatus
import id.vern.zetagram.core.common.push.fcmTokenFailureStatus
import id.vern.zetagram.core.common.push.isFirebaseInstallationsAuthError
import id.vern.zetagram.core.common.push.isTransientFcmTokenError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException
import java.util.concurrent.TimeoutException

/**
 * Real FirebaseInstallationsException chains per Status, normalized at the
 * Firebase boundary: classification must follow the Status enum, and the
 * final status must name the wrapper and the status.
 */
class FcmTransportErrorTest {
    private fun installationsError(
        status: FirebaseInstallationsException.Status,
        message: String,
    ): Exception =
        FcmTransport.normalizeError(
            RuntimeException("task failed", FirebaseInstallationsException(message, status)),
        )

    @Test
    fun unavailableAndTooManyRequestsRetryBadConfigStops() {
        val unavailable =
            installationsError(
                FirebaseInstallationsException.Status.UNAVAILABLE,
                "Firebase Installations Service is unavailable. Please try again later.",
            )
        assertTrue(unavailable is FcmInstallationsException)
        assertEquals("UNAVAILABLE", fcmInstallationsStatus(unavailable))
        assertTrue(isTransientFcmTokenError(unavailable))

        val tooMany =
            installationsError(
                FirebaseInstallationsException.Status.TOO_MANY_REQUESTS,
                "too many requests",
            )
        assertEquals("TOO_MANY_REQUESTS", fcmInstallationsStatus(tooMany))
        assertTrue(isTransientFcmTokenError(tooMany))

        val badConfig =
            installationsError(
                FirebaseInstallationsException.Status.BAD_CONFIG,
                "Firebase Installations Service is unavailable. Please try again later.",
            )
        assertEquals("BAD_CONFIG", fcmInstallationsStatus(badConfig))
        assertFalse(isTransientFcmTokenError(badConfig))
    }

    @Test
    fun fisAuthMarkerSurvivesNormalizationWithInstallationsCause() {
        // IOException("FIS_AUTH_ERROR", FIE UNAVAILABLE): the marker must
        // not be dropped by normalization, while
        // classification still follows the Installations status.
        val normalized =
            FcmTransport.normalizeError(
                IOException(
                    "FIS_AUTH_ERROR",
                    FirebaseInstallationsException(
                        "Firebase Installations Service is unavailable. Please try again later.",
                        FirebaseInstallationsException.Status.UNAVAILABLE,
                    ),
                ),
            )
        assertTrue(isFirebaseInstallationsAuthError(normalized))
        assertEquals("UNAVAILABLE", fcmInstallationsStatus(normalized))
        assertTrue(isTransientFcmTokenError(normalized))
        val status = fcmTokenFailureStatus(normalized)
        assertTrue(status.contains("FIS_AUTH_ERROR"))
        assertTrue(status.contains("FirebaseInstallationsException(UNAVAILABLE)"))

        // Same marker around BAD_CONFIG: the Installations status is
        // checked first, so this stops named instead of retrying.
        val badConfig =
            FcmTransport.normalizeError(
                IOException(
                    "FIS_AUTH_ERROR",
                    FirebaseInstallationsException(
                        "bad config",
                        FirebaseInstallationsException.Status.BAD_CONFIG,
                    ),
                ),
            )
        assertTrue(isFirebaseInstallationsAuthError(badConfig))
        assertEquals("BAD_CONFIG", fcmInstallationsStatus(badConfig))
        assertFalse(isTransientFcmTokenError(badConfig))
    }

    @Test
    fun fisStatusNeverStandsAlone() {
        // No Installations status behind the marker: the final status
        // says so in plain words instead of stopping at FIS_AUTH_ERROR.
        val bare = fcmTokenFailureStatus(IOException("FIS_AUTH_ERROR"))
        assertTrue(bare.contains("FIS_AUTH_ERROR"))
        assertTrue(bare.contains("tidak memberikan status Installations"))

        // The Installations failure parked as suppressed is still found
        // and named behind the marker.
        val parked = IOException("FIS_AUTH_ERROR").apply {
            addSuppressed(
                FirebaseInstallationsException(
                    "Firebase Installations Service is unavailable. Please try again later.",
                    FirebaseInstallationsException.Status.UNAVAILABLE,
                ),
            )
        }
        val normalized = FcmTransport.normalizeError(parked)
        assertEquals("UNAVAILABLE", fcmInstallationsStatus(normalized))
        val status = fcmTokenFailureStatus(normalized)
        assertTrue(status.contains("FIS_AUTH_ERROR"))
        assertTrue(status.contains("FirebaseInstallationsException(UNAVAILABLE)"))
    }

    @Test
    fun settleWaitsForPendingTaskAndTimesOutNamed() {
        val pending = TaskCompletionSource<Void>()
        val error = assertThrows(TimeoutException::class.java) {
            runBlocking { FcmTransport.settleTasks(listOf(pending.task), 50) }
        }
        assertTrue(error.message!!.contains("belum selesai"))
        // The task itself was not cancelled: completing it settles at once.
        pending.setResult(null)
        runBlocking { FcmTransport.settleTasks(listOf(pending.task), 50) }
    }

}
