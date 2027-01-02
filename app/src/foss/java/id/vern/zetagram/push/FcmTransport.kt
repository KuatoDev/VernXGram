package id.vern.zetagram.push

import android.content.Context
import id.vern.zetagram.core.common.push.FcmTokenResult

/**
 * FOSS flavor: no Google Play services and no Firebase are linked, so FCM is
 * unavailable by construction. Push falls back to UnifiedPush, or to no push
 * when no distributor is installed; see planPushProvider.
 */
internal object FcmTransport {
    fun playServicesAvailable(context: Context): Boolean = false

    fun firebaseConfigured(context: Context): Boolean = false

    /** No FCM token exists in this flavor, so none is ever accepted. */
    fun captureExternalToken(context: Context, token: String): Long? = null

    fun isTokenCurrent(token: String, generation: Long): Boolean = false

    suspend fun fetchToken(context: Context, onStatus: (String) -> Unit = {}): FcmTokenResult =
        throw IllegalStateException("FCM is not included in the foss flavor")
}
