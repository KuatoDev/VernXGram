package id.vern.zetagram.feature.call

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.graphics.drawable.IconCompat

/** Builds the incoming/ongoing call notification shared by [CallService]
 *  and the no-foreground-service fallback in [CallSession]. */
internal object CallNotifications {
    const val CHANNEL_ID = "calls"
    const val NOTIFICATION_ID = 0xCA11

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        // Ringtone and vibration are driven by CallSession so they stop the
        // moment the call leaves the incoming state; the channel stays
        // silent to avoid a second, unstoppable alert.
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.call_notification_channel),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    fun build(context: Context, state: CallState, peer: CallPeerInfo): Notification? {
        val incoming = state as? CallState.Incoming
        val active = state as? CallState.Active
        val outgoing = state as? CallState.Outgoing
        val connecting = state as? CallState.Connecting
        if (incoming == null && active == null && outgoing == null && connecting == null) {
            return null
        }
        ensureChannel(context)
        val title = peer.title ?: context.getString(R.string.call_unknown_peer)
        val person = Person.Builder()
            .setName(title)
            .setImportant(true)
            .apply {
                peer.avatarFile?.let { file ->
                    runCatching { BitmapFactory.decodeFile(file.absolutePath) }
                        .getOrNull()
                        ?.let { setIcon(IconCompat.createWithBitmap(it)) }
                }
            }
            .build()
        val openUi = pendingIntent(context, CallSession.ACTION_OPEN_CALL, requestCode = 1)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.sym_call_outgoing)
            .setContentTitle(title)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(openUi)
            .addPerson(person)
        when {
            incoming != null -> {
                builder
                    .setContentText(
                        context.getString(
                            if (incoming.video) {
                                R.string.call_incoming_video
                            } else {
                                R.string.call_incoming_voice
                            },
                        ),
                    )
                    .setPriority(NotificationCompat.PRIORITY_MAX)
                    .setFullScreenIntent(openUi, true)
                    .setStyle(
                        NotificationCompat.CallStyle.forIncomingCall(
                            person,
                            pendingIntent(context, CallService.ACTION_DECLINE, requestCode = 2),
                            pendingIntent(context, CallService.ACTION_ACCEPT, requestCode = 3),
                        ),
                    )
            }

            active != null -> {
                builder
                    .setContentText(context.getString(R.string.call_ongoing))
                    .setWhen(active.startedAtMillis)
                    .setUsesChronometer(true)
                    .setStyle(
                        NotificationCompat.CallStyle.forOngoingCall(
                            person,
                            pendingIntent(context, CallService.ACTION_END, requestCode = 4),
                        ),
                    )
            }

            else -> {
                builder
                    .setContentText(
                        context.getString(
                            if (outgoing != null) {
                                R.string.call_outgoing
                            } else {
                                R.string.call_connecting
                            },
                        ),
                    )
                    .setStyle(
                        NotificationCompat.CallStyle.forOngoingCall(
                            person,
                            pendingIntent(context, CallService.ACTION_END, requestCode = 4),
                        ),
                    )
            }
        }
        return builder.build()
    }

    fun cancel(context: Context) {
        context.getSystemService(NotificationManager::class.java)
            .cancel(NOTIFICATION_ID)
    }

    private fun pendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = if (action == CallSession.ACTION_OPEN_CALL) {
            CallSession.openCallUiIntent(context)
        } else {
            Intent(context, CallService::class.java).setAction(action)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return if (action == CallSession.ACTION_OPEN_CALL) {
            PendingIntent.getActivity(context, requestCode, intent, flags)
        } else {
            // The service is not exported; a PendingIntent we create still
            // delivers to it with our identity.
            PendingIntent.getService(context, requestCode, intent, flags)
        }
    }
}
