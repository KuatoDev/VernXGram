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
 * final status must name wrapper, step, and status.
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
        // IOException("FIS_AUTH_ERROR", FIE UNAVAILABLE): the marker is the
        // reset trigger and must not be dropped by normalization, while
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
    }

    @Test
    fun everyResetStepFailureIsCarriedIntoTheFinalStatus() {
        val failures =
            listOf(
                FcmResetStepFailure(
                    "delete Firebase installation",
                    installationsError(
                        FirebaseInstallationsException.Status.UNAVAILABLE,
                        "Firebase Installations Service is unavailable. Please try again later.",
                    ),
                ),
                FcmResetStepFailure(
                    "refresh Firebase installation auth token",
                    installationsError(
                        FirebaseInstallationsException.Status.TOO_MANY_REQUESTS,
                        "too many requests",
                    ),
                ),
                FcmResetStepFailure(
                    "delete FCM token",
                    TimeoutException("delete FCM token did not complete within 15000ms"),
                ),
            )
        assertTrue(FcmTransport.resetFailuresRetryable(failures))
        val combined = FcmTransport.combineResetFailures(failures)
        // Wrapper cause is the first step's normalized Installations error.
        assertTrue(combined.cause is FcmInstallationsException)
        assertEquals("UNAVAILABLE", (combined.cause as FcmInstallationsException).status)
        val status = fcmTokenFailureStatus(combined)
        assertTrue(status.contains("FIS_AUTH_ERROR installation reset failed"))
        assertTrue(status.contains("delete Firebase installation failed"))
        assertTrue(status.contains("refresh Firebase installation auth token failed"))
        assertTrue(status.contains("delete FCM token failed"))
        assertTrue(status.contains("FirebaseInstallationsException(UNAVAILABLE)"))
        assertTrue(status.contains("FirebaseInstallationsException(TOO_MANY_REQUESTS)"))
        assertTrue(
            status.contains(
                "TimeoutException: delete FCM token did not complete within 15000ms",
            ),
        )
    }

    @Test
    fun settleWaitsForPendingTaskAndTimesOutNamed() {
        val pending = TaskCompletionSource<Void>()
        val error = assertThrows(TimeoutException::class.java) {
            runBlocking { FcmTransport.settleTasks(listOf(pending.task), 50) }
        }
        assertTrue(error.message!!.contains("did not settle"))
        // The task itself was not cancelled: completing it settles at once.
        pending.setResult(null)
        runBlocking { FcmTransport.settleTasks(listOf(pending.task), 50) }
    }

    @Test
    fun oneBadConfigStepMakesTheResetTerminal() {
        val failures =
            listOf(
                FcmResetStepFailure(
                    "delete Firebase installation",
                    installationsError(
                        FirebaseInstallationsException.Status.UNAVAILABLE,
                        "Firebase Installations Service is unavailable. Please try again later.",
                    ),
                ),
                FcmResetStepFailure(
                    "refresh Firebase installation auth token",
                    installationsError(
                        FirebaseInstallationsException.Status.BAD_CONFIG,
                        "bad config",
                    ),
                ),
                FcmResetStepFailure(
                    "delete FCM token",
                    IOException("FIS_AUTH_ERROR"),
                ),
            )
        assertFalse(FcmTransport.resetFailuresRetryable(failures))
        val status = fcmTokenFailureStatus(FcmTransport.combineResetFailures(failures))
        assertTrue(status.contains("FirebaseInstallationsException(BAD_CONFIG)"))
    }
}
