package id.vern.zetagram.feature.call

import android.Manifest
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Foreground service (microphone|camera) keeping a live call alive while
 * the app is backgrounded, with the incoming/ongoing call notification.
 * Started and stopped by [CallSession]; notification actions land here
 * and delegate to the active session's controller.
 */
class CallService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var foreground = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val session = CallSession.active ?: run {
            stopSelf()
            return
        }
        scope.launch {
            combine(
                session.controller.state,
                session.peerInfo,
            ) { state, peer -> state to peer }
                .collect { (state, peer) -> updateNotification(state, peer) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val session = CallSession.active
        if (session == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_SCREEN_SHARE -> updateNotification(
                session.controller.state.value,
                session.peerInfo.value,
                screenShare = true,
            )

            ACTION_ACCEPT -> session.acceptFromNotification()
            ACTION_DECLINE -> session.controller.decline()
            ACTION_END -> session.controller.end()
            else -> updateNotification(session.controller.state.value, session.peerInfo.value)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        mediaProjectionForegroundState.value = false
        scope.cancel()
        super.onDestroy()
    }

    private fun updateNotification(
        state: CallState,
        peer: CallPeerInfo,
        screenShare: Boolean = false,
    ) {
        val notification = CallNotifications.build(this, state, peer)
        if (notification == null) {
            if (foreground) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                foreground = false
                mediaProjectionForegroundState.value = false
            }
            stopSelf()
            return
        }
        // The camera type may only be claimed with the CAMERA permission
        // granted; a voice call (or video before its grant) runs as
        // microphone-only even though the manifest declares both.
        val video = state.isVideo() &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        var types = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        if (video) types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
        // MediaProjection capture on Android 14+ requires the service to
        // already run with this type before the projection is created;
        // once claimed it stays for the rest of the call.
        if (screenShare || sessionScreenSharing()) {
            types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(CallNotifications.NOTIFICATION_ID, notification, types)
            } else {
                startForeground(CallNotifications.NOTIFICATION_ID, notification)
            }
            foreground = true
            // Proof for the screen-share path: true only after the
            // platform accepted startForeground with the mediaProjection
            // type claimed, never on intent dispatch alone.
            if (types and ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION != 0) {
                mediaProjectionForegroundState.value = true
            }
        }.onFailure {
            if (screenShare) mediaProjectionForegroundState.value = false
            // Permission revoked mid-call or a platform refusal: keep the
            // notification visible without the foreground claim instead of
            // crashing the call.
            val manager = getSystemService(android.app.NotificationManager::class.java)
            runCatching { manager.notify(CallNotifications.NOTIFICATION_ID, notification) }
        }
    }

    private fun sessionScreenSharing(): Boolean =
        CallSession.active?.controller?.engine?.state?.value?.screenSharing == true

    companion object {
        private val mediaProjectionForegroundState = MutableStateFlow(false)

        /**
         * True only while this service is foreground with the
         * mediaProjection type actually claimed. Screen capture must wait
         * for this instead of trusting that the start intent was sent.
         */
        val mediaProjectionForeground: StateFlow<Boolean> =
            mediaProjectionForegroundState.asStateFlow()

        const val ACTION_SCREEN_SHARE = "id.vern.zetagram.action.CALL_SCREEN_SHARE"
        const val ACTION_ACCEPT = "id.vern.zetagram.action.CALL_ACCEPT"
        const val ACTION_DECLINE = "id.vern.zetagram.action.CALL_DECLINE"
        const val ACTION_END = "id.vern.zetagram.action.CALL_END"
    }
}
