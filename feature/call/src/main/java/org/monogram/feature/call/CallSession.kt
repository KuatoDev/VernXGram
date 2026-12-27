package org.monogram.feature.call

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.ContextCompat
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.monogram.core.common.ChatLock
import org.monogram.core.common.Outcome
import org.monogram.core.database.SessionMetadataStore
import org.monogram.core.models.PeerId
import org.monogram.core.models.peerAvatarCacheKey
import org.monogram.network.bridge.MtprotoClient
import org.monogram.network.http.MediaPriority
import org.monogram.network.http.MediaRepository

data class CallPeerInfo(
    val peerId: PeerId? = null,
    val title: String? = null,
    val avatarFile: File? = null,
)

/**
 * Owns one account's [CallController] for the UI/service layer: resolves
 * the peer name/avatar, rings on incoming calls, and keeps [CallService]
 * (or a plain full-screen notification when a foreground service may not
 * start yet) in sync with the call state.
 *
 * Created by the root component for the active account; [detach] ends any
 * live call, so account switch/logout never leaves a call running against
 * the previous account's client.
 */
class CallSession(
    context: Context,
    val controller: CallController,
    private val client: MtprotoClient,
    private val sessionStore: SessionMetadataStore?,
    private val mediaRepository: MediaRepository?,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _peerInfo = MutableStateFlow(CallPeerInfo())
    val peerInfo: StateFlow<CallPeerInfo> = _peerInfo.asStateFlow()

    private var peerJob: Job? = null
    private var resolvedPeerId: PeerId? = null
    private var rawPeerInfo = CallPeerInfo()
    private var ringtone: Ringtone? = null
    private var serviceStarted = false
    private var fallbackPosted = false

    init {
        active = this
        scope.launch {
            combine(controller.state, ChatLock.state) { state, _ -> state }
                .collect { state -> onState(state) }
        }
    }

    /** Ends any live call but keeps the session usable (logout, expiry). */
    fun endCall() {
        when (controller.state.value) {
            is CallState.Incoming -> controller.decline()
            is CallState.Outgoing, is CallState.Connecting, is CallState.Active ->
                controller.end()

            else -> Unit
        }
    }

    fun detach() {
        if (active === this) active = null
        stopRinging()
        stopService()
        CallNotifications.cancel(appContext)
        endCall()
        scope.cancel()
    }

    /** Called from the call screen once it is in the foreground. */
    fun ensureService() {
        val state = controller.state.value
        if (state.isLive()) startServiceOrFallback(state)
    }

    fun acceptFromNotification() {
        val incoming = controller.state.value as? CallState.Incoming
        val micGranted = hasPermission(Manifest.permission.RECORD_AUDIO)
        val cameraGranted = incoming?.video != true ||
            hasPermission(Manifest.permission.CAMERA)
        if (incoming != null && micGranted && cameraGranted) {
            controller.accept()
        }
        // Without the microphone (or camera, for a video call) permission
        // the call screen must ask first; accepting blind would start
        // media that cannot capture.
        openCallUi()
    }

    fun openCallUi() {
        runCatching { appContext.startActivity(openCallUiIntent(appContext)) }
    }

    private fun onState(state: CallState) {
        val peerId = state.peerIdOrNull()
        if (peerId != null && peerId != resolvedPeerId) {
            resolvedPeerId = peerId
            resolvePeer(peerId)
        } else if (peerId != null) {
            // Vault lock state may have changed; re-apply name hiding.
            applyLockHiding(peerId)
        }
        if (state is CallState.Incoming) startRinging() else stopRinging()
        if (state.isLive()) {
            startServiceOrFallback(state)
        } else {
            stopService()
            CallNotifications.cancel(appContext)
            fallbackPosted = false
        }
    }

    private fun startServiceOrFallback(state: CallState) {
        // A microphone/camera foreground service may only start once the
        // matching runtime permission is granted (Android 14+ throws
        // otherwise), and background starts can be refused outright. In
        // both cases the full-screen notification still rings the user;
        // ensureService() upgrades to the service from the call screen.
        if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
            postFallback(state)
            return
        }
        val started = runCatching {
            ContextCompat.startForegroundService(
                appContext,
                Intent(appContext, CallService::class.java),
            )
        }.isSuccess
        if (started) {
            serviceStarted = true
            if (fallbackPosted) {
                CallNotifications.cancel(appContext)
                fallbackPosted = false
            }
        } else {
            postFallback(state)
        }
    }

    private fun postFallback(state: CallState) {
        if (serviceStarted) return
        val notification = CallNotifications.build(appContext, state, _peerInfo.value)
            ?: return
        val manager = appContext.getSystemService(NotificationManager::class.java)
        runCatching { manager.notify(CallNotifications.NOTIFICATION_ID, notification) }
        fallbackPosted = true
    }

    private fun stopService() {
        if (!serviceStarted) return
        serviceStarted = false
        runCatching { appContext.stopService(Intent(appContext, CallService::class.java)) }
    }

    private fun resolvePeer(peerId: PeerId) {
        peerJob?.cancel()
        rawPeerInfo = CallPeerInfo(peerId = peerId)
        publishVisiblePeer()
        peerJob = scope.launch {
            val cached = sessionStore?.readProfile(peerId.value)
            if (cached != null && resolvedPeerId == peerId) {
                publishPeer(peerId, cached.title, cached.avatarCacheKey)
            }
            val fresh = (client.getProfileInBackground(peerId) as? Outcome.Ok)?.value
            if (fresh != null && resolvedPeerId == peerId) {
                publishPeer(peerId, fresh.title, fresh.avatarCacheKey)
            }
        }
    }

    private suspend fun publishPeer(peerId: PeerId, title: String, avatarCacheKey: String?) {
        val avatar = avatarCacheKey?.let { key ->
            val cacheKey = peerAvatarCacheKey(peerId, key)
            mediaRepository?.cachedFile(cacheKey)
                ?: (mediaRepository?.ensureLocalAvatar(
                    peerId,
                    cacheKey,
                    MediaPriority.VISIBLE,
                ) as? Outcome.Ok)?.value
        }
        if (resolvedPeerId != peerId) return
        rawPeerInfo = CallPeerInfo(peerId, title, avatar)
        publishVisiblePeer()
        refreshNotification()
    }

    private fun applyLockHiding(peerId: PeerId) {
        if (rawPeerInfo.peerId != peerId) return
        val before = _peerInfo.value
        publishVisiblePeer()
        if (_peerInfo.value != before) refreshNotification()
    }

    /** A locked peer stays unnamed until the vault is unlocked. */
    private fun publishVisiblePeer() {
        val raw = rawPeerInfo
        _peerInfo.value = if (raw.peerId != null && ChatLock.blocksOpen(raw.peerId.value)) {
            raw.copy(title = null, avatarFile = null)
        } else {
            raw
        }
    }

    private fun refreshNotification() {
        val state = controller.state.value
        if (!state.isLive()) return
        if (serviceStarted) {
            runCatching {
                appContext.startService(Intent(appContext, CallService::class.java))
            }
        } else if (fallbackPosted) {
            postFallback(state)
        }
    }

    private fun startRinging() {
        if (ringtone?.isPlaying == true) return
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        if (uri != null) {
            ringtone = RingtoneManager.getRingtone(appContext, uri)?.apply {
                audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isLooping = true
                play()
            }
        }
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        vibrator?.vibrate(
            VibrationEffect.createWaveform(longArrayOf(0, 600, 400, 600, 800), 0),
        )
    }

    private fun stopRinging() {
        ringtone?.stop()
        ringtone = null
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        vibrator?.cancel()
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(appContext, permission) ==
            PackageManager.PERMISSION_GRANTED

    companion object {
        const val ACTION_OPEN_CALL = "org.monogram.action.OPEN_CALL"

        /** The session [CallService] and notification actions talk to. */
        @Volatile
        var active: CallSession? = null
            private set

        fun openCallUiIntent(context: Context): Intent {
            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?: Intent(Intent.ACTION_MAIN).setPackage(context.packageName)
            return launch.apply {
                action = ACTION_OPEN_CALL
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        }
    }
}

fun CallState.isLive(): Boolean = when (this) {
    is CallState.Incoming, is CallState.Outgoing,
    is CallState.Connecting, is CallState.Active,
    -> true

    else -> false
}

fun CallState.peerIdOrNull(): PeerId? = when (this) {
    is CallState.Incoming -> peerId
    is CallState.Outgoing -> peerId
    is CallState.Connecting -> peerId
    is CallState.Active -> peerId
    else -> null
}

fun CallState.isVideo(): Boolean = when (this) {
    is CallState.Incoming -> video
    is CallState.Outgoing -> video
    is CallState.Connecting -> video
    is CallState.Active -> video
    else -> false
}
