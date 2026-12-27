package org.monogram.feature.call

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
            ACTION_ACCEPT -> session.acceptFromNotification()
            ACTION_DECLINE -> session.controller.decline()
            ACTION_END -> session.controller.end()
            else -> updateNotification(session.controller.state.value, session.peerInfo.value)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun updateNotification(state: CallState, peer: CallPeerInfo) {
        val notification = CallNotifications.build(this, state, peer)
        if (notification == null) {
            if (foreground) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                foreground = false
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
        val types = if (video) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
        } else {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(CallNotifications.NOTIFICATION_ID, notification, types)
            } else {
                startForeground(CallNotifications.NOTIFICATION_ID, notification)
            }
            foreground = true
        }.onFailure {
            // Permission revoked mid-call or a platform refusal: keep the
            // notification visible without the foreground claim instead of
            // crashing the call.
            val manager = getSystemService(android.app.NotificationManager::class.java)
            runCatching { manager.notify(CallNotifications.NOTIFICATION_ID, notification) }
        }
    }

    companion object {
        const val ACTION_ACCEPT = "org.monogram.action.CALL_ACCEPT"
        const val ACTION_DECLINE = "org.monogram.action.CALL_DECLINE"
        const val ACTION_END = "org.monogram.action.CALL_END"
    }
}
