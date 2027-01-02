package id.vern.zetagram.push

import android.content.Context

/**
 * FOSS flavor: no Google Play services and no Firebase are linked, so FCM is
 * unavailable by construction. Push falls back to UnifiedPush, or to no push
 * when no distributor is installed; see planPushProvider.
 */
internal object FcmTransport {
    fun playServicesAvailable(context: Context): Boolean = false

    fun firebaseConfigured(context: Context): Boolean = false

    /** Firebase is not linked in this flavor, so starting it always fails named. */
    fun tryInitializeFirebase(context: Context): String? =
        "IllegalStateException: FCM is not included in the foss flavor"

    /** No FCM token exists in this flavor, so none is ever accepted. */
    fun captureExternalToken(context: Context, token: String): Boolean = false

    fun isTokenCurrent(token: String): Boolean = false

    fun installationsCooldownRemainingMs(context: Context): Long = 0L

    suspend fun fetchToken(
        context: Context,
        manualRetry: Boolean = false,
        onStatus: (String) -> Unit = {},
    ): String =
        throw IllegalStateException("FCM is not included in the foss flavor")
}
