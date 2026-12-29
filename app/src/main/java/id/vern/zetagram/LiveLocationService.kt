package id.vern.zetagram

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Keeps live-location updates running while the app is not visible. The
 * actual sampling and editing stay in `LiveLocationSync`; this service only
 * holds the process in the foreground-service state Android requires for
 * background location work.
 */
class LiveLocationService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            val notification = notification()
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (error: Exception) {
            // e.g. SecurityException when the location permission was
            // revoked: a named FAILED, never a silent crash or a
            // background flag claiming the service runs.
            mutableRunning.value = false
            mutableStartFailure.value =
                "FAILED: live location foreground service could not start: " +
                (error.message ?: error.javaClass.simpleName)
            stopSelf()
            return START_NOT_STICKY
        }
        mutableStartFailure.value = null
        mutableRunning.value = true
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        mutableRunning.value = false
        super.onDestroy()
    }

    private fun notification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26 && manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL,
                    getString(R.string.live_location_channel),
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
        }
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.live_location_title))
            .setContentText(getString(R.string.live_location_text))
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL = "live_location"
        private const val NOTIFICATION_ID = 4711

        private val mutableRunning = MutableStateFlow(false)

        /** True only after startForeground actually succeeded. */
        val running: StateFlow<Boolean> = mutableRunning.asStateFlow()

        private val mutableStartFailure = MutableStateFlow<String?>(null)
        val startFailure: StateFlow<String?> = mutableStartFailure.asStateFlow()

        fun start(context: Context) {
            mutableRunning.value = false
            mutableStartFailure.value = null
            ContextCompat.startForegroundService(
                context,
                Intent(context, LiveLocationService::class.java),
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, LiveLocationService::class.java))
        }
    }
}
