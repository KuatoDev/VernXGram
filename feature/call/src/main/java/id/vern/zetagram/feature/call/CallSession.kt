package id.vern.zetagram.feature.call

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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import id.vern.zetagram.core.common.ChatLock
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.database.SessionMetadataStore
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.peerAvatarCacheKey
import id.vern.zetagram.network.bridge.MtprotoClient
import id.vern.zetagram.network.http.MediaPriority
import id.vern.zetagram.network.http.MediaRepository

/** Notification policy verdict for an incoming call alert. */
data class CallAlertPolicy(
    val show: Boolean = true,
    val sound: Boolean = true,
    val vibrate: Boolean = true,
)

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
 * One session per account client, obtained through [obtain]: the root
 * component and the push coordinator (incoming call while the app process
 * was dead) must share the same controller or the call that rang from the
 * push would not be the call the screen answers. [detach] ends any live
 * call, so account switch/logout never leaves a call running against the
 * previous account's client.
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

    private val mutablePeerInfo = MutableStateFlow(CallPeerInfo())
    val peerInfo: StateFlow<CallPeerInfo> = mutablePeerInfo.asStateFlow()

    /** Conference (group) call created by adding a participant. */
    val conference = ConferenceController(
        context = appContext,
        client = client,
        scope = scope,
        currentPeer = { controller.state.value.peerIdOrNull() },
        videoEnabled = { controller.engine.state.value.videoEnabled },
        muted = { controller.engine.state.value.muted },
        onMigrated = { slug -> controller.endForConferenceMigration(slug) },
    )

    private var peerJob: Job? = null
    private var resolvedPeerId: PeerId? = null
    private var rawPeerInfo = CallPeerInfo()
    private var ringtone: Ringtone? = null
    private var ringingCallId: Long? = null
    private var serviceStarted = false
    private var fallbackPosted = false

    /**
     * Mute/policy gate for the incoming alert, installed by the push
     * coordinator (the owner of notify settings). Null rings as before;
     * a show=false verdict keeps the call answerable in-app but posts no
     * ringtone, vibration or full-screen notification.
     */
    @Volatile
    var alertPolicyProvider: ((PeerId) -> CallAlertPolicy)? = null

    init {
        active = this
        scope.launch {
            combine(controller.state, ChatLock.state) { state, _ -> state }
                .collect { state -> onState(state) }
        }
    }

    /** Ends any live call but keeps the session usable (logout, expiry). */
    fun endCall() {
        if (conference.state.value.active) conference.leave()
        when (controller.state.value) {
            is CallState.Incoming -> controller.decline()
            is CallState.Outgoing, is CallState.Connecting, is CallState.Active ->
                controller.end()

            else -> Unit
        }
    }

    fun detach() {
        synchronized(sessions) {
            if (sessions[client] === this) sessions.remove(client)
        }
        if (active === this) active = null
        stopRinging()
        stopService()
        CallNotifications.cancel(appContext)
        endCall()
        scope.cancel()
    }

    /**
     * Upgrades the foreground service to the mediaProjection type before
     * screen capture starts. True only once the service proves it is
     * foreground with that type claimed (CallService
     * .mediaProjectionForeground); a dispatched start intent alone is
     * not proof, and capture must not start on false.
     */
    suspend fun ensureScreenShareService(): Boolean {
        if (!hasPermission(Manifest.permission.RECORD_AUDIO)) return false
        if (CallService.mediaProjectionForeground.value) {
            serviceStarted = true
            return true
        }
        val started = runCatching {
            ContextCompat.startForegroundService(
                appContext,
                Intent(appContext, CallService::class.java)
                    .setAction(CallService.ACTION_SCREEN_SHARE),
            )
        }.isSuccess
        if (!started) return false
        serviceStarted = true
        return withTimeoutOrNull(SCREEN_SHARE_SERVICE_TIMEOUT_MS) {
            CallService.mediaProjectionForeground.first { it }
            true
        } ?: CallService.mediaProjectionForeground.value
    }

    /** Re-evaluates the incoming alert after policy settings load. */
    fun refreshIncomingAlert() {
        onState(controller.state.value)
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
        val alert = (state as? CallState.Incoming)?.let { incoming ->
            alertPolicyProvider?.invoke(incoming.peerId) ?: CallAlertPolicy()
        }
        if (state is CallState.Incoming && alert?.show == true) {
            startRinging(state.callId, alert.sound, alert.vibrate)
        } else {
            stopRinging()
        }
        if (state.isLive() && alert?.show != false) {
            startServiceOrFallback(state)
        } else if (state.isLive()) {
            // Policy/mute suppresses the alert: no full-screen
            // notification for this incoming call.
            stopService()
            CallNotifications.cancel(appContext)
            fallbackPosted = false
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
        val notification = CallNotifications.build(appContext, state, mutablePeerInfo.value)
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
        val before = mutablePeerInfo.value
        publishVisiblePeer()
        if (mutablePeerInfo.value != before) refreshNotification()
    }

    /** A locked peer stays unnamed until the vault is unlocked. */
    private fun publishVisiblePeer() {
        val raw = rawPeerInfo
        mutablePeerInfo.value = if (raw.peerId != null && ChatLock.blocksOpen(raw.peerId.value)) {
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

    private fun startRinging(callId: Long, sound: Boolean, vibrate: Boolean) {
        if (ringingCallId == callId && ringtone?.isPlaying == true) return
        ringingCallId = callId
        val uri = if (sound) {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        } else {
            null
        }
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
        if (vibrate) {
            vibrator?.vibrate(
                VibrationEffect.createWaveform(longArrayOf(0, 600, 400, 600, 800), 0),
            )
        }
    }

    private fun stopRinging() {
        ringtone?.stop()
        ringtone = null
        ringingCallId = null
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
        private const val SCREEN_SHARE_SERVICE_TIMEOUT_MS = 3_000L
        const val ACTION_OPEN_CALL = "id.vern.zetagram.action.OPEN_CALL"

        /** The session [CallService] and notification actions talk to. */
        @Volatile
        var active: CallSession? = null
            private set

        private val sessions = java.util.WeakHashMap<MtprotoClient, CallSession>()

        /** The live session for [client], or null when none was obtained. */
        fun existing(client: MtprotoClient): CallSession? =
            synchronized(sessions) { sessions[client] }

        /**
         * The one session for [client], created on first use. The
         * controller runs on its own scope: a push-woken call must survive
         * the root component that later opens its screen being destroyed.
         */
        fun obtain(
            context: Context,
            client: MtprotoClient,
            sessionStore: SessionMetadataStore?,
            mediaRepository: MediaRepository?,
        ): CallSession = synchronized(sessions) {
            sessions[client]?.let { return@synchronized it }
            val session = CallSession(
                context = context,
                controller = CallController(
                    context,
                    client,
                    CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
                ),
                client = client,
                sessionStore = sessionStore,
                mediaRepository = mediaRepository,
            )
            sessions[client] = session
            session
        }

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
