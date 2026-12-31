package id.vern.zetagram.push

import id.vern.zetagram.core.common.Outcome

interface AccountPushHandler {
    fun setForeground(value: Boolean)
    suspend fun unregisterPush()
    fun stop()
    fun onFcmToken(token: String, tokenGeneration: Long?, onComplete: (() -> Unit)? = null)
    fun handleFcm(payload: String?, onComplete: (() -> Unit)? = null)
    fun decryptFcmPayload(cipher: String): Outcome<String>
    fun handleDecryptedFcmPayload(json: String, ingress: FcmIngressTiming? = null, onComplete: (() -> Unit)? = null)
    fun handleNotificationAction(intent: android.content.Intent, done: () -> Unit)
}
