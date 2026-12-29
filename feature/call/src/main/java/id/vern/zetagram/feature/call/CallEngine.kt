package id.vern.zetagram.feature.call

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import id.vern.zetagram.core.common.AccountLocalSettings
import id.vern.zetagram.core.models.CallConnection
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.ScreenCapturerAndroid
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoCapturer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import id.vern.zetagram.core.common.AppLog

enum class AudioRoute { EARPIECE, SPEAKER, BLUETOOTH }

/** Non-fatal control failure the call screen renders in the user's language. */
enum class CallControlError { CameraSwitch, ScreenShare, AudioRoute }

data class CallEngineState(
    val iceState: PeerConnection.IceConnectionState? = null,
    val connected: Boolean = false,
    val muted: Boolean = false,
    val videoEnabled: Boolean = false,
    val frontCamera: Boolean = true,
    val audioRoute: AudioRoute = AudioRoute.EARPIECE,
    val remoteMuted: Boolean = false,
    val remoteVideoState: SignalingMessage.VideoState = SignalingMessage.VideoState.INACTIVE,
    val screenSharing: Boolean = false,
    val remoteScreencastState: SignalingMessage.VideoState =
        SignalingMessage.VideoState.INACTIVE,
    val reflectorCount: Int = 0,
    val failure: String? = null,
    /** Non-fatal control failure (audio route / camera switch) to surface. */
    val controlError: CallControlError? = null,
)

/**
 * WebRTC media engine for one 1:1 call. Owns the PeerConnection, local
 * audio/video tracks, camera capturer and audio routing; signaling messages
 * go through [Listener] to the controller, which encrypts and relays them.
 * No call screen UI here (part 3); renderers are attached by the UI layer.
 */
class CallEngine(
    context: Context,
    private val listener: Listener,
) {
    interface Listener {
        fun onLocalSignaling(message: SignalingMessage)
        fun onEngineFailure(message: String)
        fun onIceConnected()
        fun onIceDisconnected()
    }

    private val appContext = context.applicationContext
    private val audioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val translator = SignalingTranslator()

    private val mutableState = MutableStateFlow(CallEngineState())
    val state: StateFlow<CallEngineState> = mutableState.asStateFlow()

    private val mutableRemoteVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrack: StateFlow<VideoTrack?> = mutableRemoteVideoTrack.asStateFlow()

    private val mutableLocalVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = mutableLocalVideoTrack.asStateFlow()

    private val mutableRemoteScreencastTrack = MutableStateFlow<VideoTrack?>(null)
    val remoteScreencastTrack: StateFlow<VideoTrack?> =
        mutableRemoteScreencastTrack.asStateFlow()

    private var eglBase: EglBase? = null
    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var audioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var videoTrack: VideoTrack? = null
    private var videoCapturer: VideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var remoteRenderer: SurfaceViewRenderer? = null
    private var localRenderer: SurfaceViewRenderer? = null
    private var screencastRenderer: SurfaceViewRenderer? = null
    private var screenSource: VideoSource? = null
    private var screenTrack: VideoTrack? = null
    private var screenCapturer: ScreenCapturerAndroid? = null
    private var screenHelper: SurfaceTextureHelper? = null
    private var audioTransceiver: RtpTransceiver? = null
    private var videoTransceiver: RtpTransceiver? = null
    private var screenTransceiver: RtpTransceiver? = null
    /** Less data for calls, resolved against the current network. */
    private var lessData = false
    private var screenTransceiverAdded = false

    private var started = false
    private var outgoing = false
    private var localSdp: String? = null
    private var initialSetupSentFor: String? = null
    private var pendingRemoteNegotiation = ArrayDeque<SignalingMessage.NegotiateChannels>()
    private var pendingCandidates = mutableListOf<IceCandidate>()
    private var makingOffer = false
    private var offeredOwnChannels = false
    private var p2pAllowed = true
    /** One remote-description transaction at a time; the rest queue. */
    private var negotiationBusy = false
    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var previousSpeakerphone: Boolean = false

    /**
     * Creates the PeerConnection and local tracks. The caller offers first
     * (tgcalls glare rule: the caller's offer wins); the callee offers its
     * own channels after answering the caller's offer.
     */
    @Synchronized
    fun start(
        connections: List<CallConnection>,
        video: Boolean,
        outgoing: Boolean,
        p2pAllowed: Boolean,
    ) {
        if (started) return
        started = true
        this.outgoing = outgoing
        this.p2pAllowed = p2pAllowed
        runCatching {
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(appContext)
                    .createInitializationOptions(),
            )
            val egl = EglBase.create()
            eglBase = egl
            val audioModule = JavaAudioDeviceModule.builder(appContext)
                .setUseHardwareAcousticEchoCanceler(true)
                .setUseHardwareNoiseSuppressor(true)
                .createAudioDeviceModule()
            val pcFactory = PeerConnectionFactory.builder()
                .setAudioDeviceModule(audioModule)
                .setVideoEncoderFactory(
                    DefaultVideoEncoderFactory(egl.eglBaseContext, true, true),
                )
                .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
                .createPeerConnectionFactory()
            factory = pcFactory

            val (iceServers, reflectors) = SignalingTranslator.iceServers(connections)
            mutableState.update { it.copy(reflectorCount = reflectors.size) }
            val rtcConfig = PeerConnection.RTCConfiguration(
                iceServers.map { spec ->
                    PeerConnection.IceServer.builder(spec.urls)
                        .setUsername(spec.username)
                        .setPassword(spec.password)
                        .createIceServer()
                },
            ).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
                rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
                continualGatheringPolicy =
                    PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
                // p2pAllowed=false is a privacy policy from the server:
                // relay candidates only, never host/srflx.
                iceTransportsType = if (p2pAllowed) {
                    PeerConnection.IceTransportsType.ALL
                } else {
                    PeerConnection.IceTransportsType.RELAY
                }
            }
            val pc = pcFactory.createPeerConnection(rtcConfig, peerConnectionObserver)
                ?: error("PeerConnection creation failed")
            peerConnection = pc

            val aSource = pcFactory.createAudioSource(MediaConstraints())
            audioSource = aSource
            val aTrack = pcFactory.createAudioTrack(AUDIO_TRACK_ID, aSource)
            audioTrack = aTrack
            audioTransceiver = pc.addTransceiver(
                aTrack,
                RtpTransceiver.RtpTransceiverInit(
                    RtpTransceiver.RtpTransceiverDirection.SEND_RECV,
                    listOf(STREAM_ID),
                ),
            )

            val vSource = pcFactory.createVideoSource(false)
            videoSource = vSource
            val vTrack = pcFactory.createVideoTrack(VIDEO_TRACK_ID, vSource)
            vTrack.setEnabled(video)
            videoTrack = vTrack
            mutableLocalVideoTrack.value = vTrack
            videoTransceiver = pc.addTransceiver(
                vTrack,
                RtpTransceiver.RtpTransceiverInit(
                    RtpTransceiver.RtpTransceiverDirection.SEND_RECV,
                    listOf(STREAM_ID),
                ),
            )
            lessData = resolveLessData()
            applySenderCaps()

            previousAudioMode = audioManager.mode
            @Suppress("DEPRECATION")
            previousSpeakerphone = audioManager.isSpeakerphoneOn
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            setAudioRoute(if (video) AudioRoute.SPEAKER else AudioRoute.EARPIECE)

            mutableState.update { it.copy(videoEnabled = video) }
            if (video) startCapturer(front = true)
            if (outgoing) createOffer()
        }.onFailure { error ->
            fail("Call engine failed to start: ${error.message}")
        }
    }

    @Synchronized
    fun onRemoteSignaling(message: SignalingMessage) {
        when (message) {
            is SignalingMessage.InitialSetup -> {
                translator.setRemoteSetup(message)
                drainPendingNegotiation()
            }

            is SignalingMessage.NegotiateChannels -> {
                when (translator.classify(message)) {
                    SignalingTranslator.MessageKind.STALE -> Unit
                    else -> {
                        pendingRemoteNegotiation.addLast(message)
                        drainPendingNegotiation()
                    }
                }
            }

            is SignalingMessage.Candidates -> {
                translator.parseCandidates(message).forEach { sdp ->
                    if (!p2pAllowed && !SignalingTranslator.isRelayCandidate(sdp)) {
                        return@forEach
                    }
                    val candidate = IceCandidate("", 0, sdp)
                    val pc = peerConnection
                    if (pc == null || pc.remoteDescription == null) {
                        pendingCandidates += candidate
                    } else {
                        pc.addIceCandidate(candidate)
                    }
                }
            }

            is SignalingMessage.MediaState -> {
                mutableState.update {
                    it.copy(
                        remoteMuted = message.muted,
                        remoteVideoState = message.videoState,
                        remoteScreencastState = message.screencastState,
                    )
                }
            }
        }
    }

    @Synchronized
    fun setMuted(muted: Boolean) {
        audioTrack?.setEnabled(!muted)
        mutableState.update { it.copy(muted = muted) }
        sendMediaState()
    }

    @Synchronized
    fun setVideoEnabled(enabled: Boolean) {
        videoTrack?.setEnabled(enabled)
        mutableState.update { it.copy(videoEnabled = enabled) }
        if (enabled) {
            if (videoCapturer == null) startCapturer(front = mutableState.value.frontCamera)
        } else {
            stopCapturer()
        }
        sendMediaState()
    }

    /** True when a switch was started; [CallEngineState.frontCamera] only
     * flips on the capturer's done callback, never optimistically. */
    @Synchronized
    fun switchCamera(): Boolean {
        val capturer = videoCapturer as? CameraVideoCapturer
        if (capturer == null) {
            mutableState.update { it.copy(controlError = CallControlError.CameraSwitch) }
            return false
        }
        capturer.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFrontCamera: Boolean) {
                synchronized(this@CallEngine) {
                    mutableState.update { it.copy(frontCamera = isFrontCamera, controlError = null) }
                    localRenderer?.setMirror(isFrontCamera)
                }
            }

            override fun onCameraSwitchError(errorDescription: String?) {
                synchronized(this@CallEngine) {
                    mutableState.update {
                        it.copy(
                            controlError = CallControlError.CameraSwitch,
                        )
                    }
                }
            }
        })
        return true
    }

    /**
     * Starts sharing the screen on the tgcalls `screencast` channel: a
     * second video transceiver plus a renegotiation offer carrying the
     * screencast content. [projectionData] is the MediaProjection grant
     * intent; the caller must already run the mediaProjection foreground
     * service (Android 14+ rejects capture otherwise). Returns false with
     * a named [CallEngineState.controlError] when capture cannot start;
     * the call itself keeps running.
     */
    @Synchronized
    fun startScreenShare(projectionData: Intent): Boolean {
        val pc = peerConnection
        val factory = this.factory
        val egl = eglBase
        if (!started || pc == null || factory == null || egl == null) {
            mutableState.update {
                it.copy(controlError = CallControlError.ScreenShare)
            }
            return false
        }
        if (mutableState.value.screenSharing) return true
        if (makingOffer || negotiationBusy || translator.hasPendingOffer) {
            mutableState.update {
                it.copy(
                    controlError = CallControlError.ScreenShare,
                )
            }
            return false
        }
        val startedCapture = runCatching {
            if (!screenTransceiverAdded) {
                val source = factory.createVideoSource(true)
                screenSource = source
                val track = factory.createVideoTrack(SCREEN_TRACK_ID, source)
                screenTrack = track
                screenTransceiver = pc.addTransceiver(
                    track,
                    RtpTransceiver.RtpTransceiverInit(
                        RtpTransceiver.RtpTransceiverDirection.SEND_RECV,
                        listOf(STREAM_ID),
                    ),
                )
                screenTransceiverAdded = true
                applySenderCaps()
            }
            val source = screenSource ?: error("screencast source missing")
            val capturer = ScreenCapturerAndroid(
                projectionData,
                object : android.media.projection.MediaProjection.Callback() {
                    override fun onStop() {
                        synchronized(this@CallEngine) { stopScreenShareLocked() }
                    }
                },
            )
            // Registered before initialize/startCapture so a failure there
            // still disposes the capturer and its projection.
            screenCapturer = capturer
            val helper = SurfaceTextureHelper.create("CallScreenCapture", egl.eglBaseContext)
            screenHelper = helper
            capturer.initialize(helper, appContext, source.capturerObserver)
            val metrics = appContext.resources.displayMetrics
            if (lessData) {
                val scale = minOf(1f, 1280f / metrics.widthPixels.coerceAtLeast(1))
                capturer.startCapture(
                    (metrics.widthPixels * scale).toInt().coerceAtLeast(2),
                    (metrics.heightPixels * scale).toInt().coerceAtLeast(2),
                    15,
                )
            } else {
                capturer.startCapture(metrics.widthPixels, metrics.heightPixels, 30)
            }
            screenTrack?.setEnabled(true)
        }
        if (startedCapture.isFailure) {
            // Capture never started: tear the whole screencast channel
            // down (capturer, track, source, transceiver) so no later
            // offer advertises a channel that sends nothing. When the
            // channel was already negotiated, renegotiate without it.
            val wasOffered = screenShareOffered
            disposeScreenChannel()
            mutableState.update {
                it.copy(
                    screenSharing = false,
                    controlError = CallControlError.ScreenShare,
                )
            }
            if (wasOffered && offeredOwnChannels) createOffer(force = true)
            return false
        }
        mutableState.update { it.copy(screenSharing = true, controlError = null) }
        // First share adds the screencast content to the offer; later
        // shares reuse the negotiated channel and only flip MediaState.
        if (!offeredOwnChannels || screenShareOffered) {
            sendMediaState()
        } else {
            createOffer(force = true)
        }
        return true
    }

    private var screenShareOffered = false

    /** Surfaces a non-fatal control failure from the UI layer. */
    @Synchronized
    fun reportControlError(error: CallControlError) {
        mutableState.update { it.copy(controlError = error) }
    }

    @Synchronized
    fun stopScreenShare() {
        stopScreenShareLocked()
    }

    private fun stopScreenShareLocked() {
        if (!mutableState.value.screenSharing && screenCapturer == null) return
        stopScreenCapture()
        screenTrack?.setEnabled(false)
        mutableState.update { it.copy(screenSharing = false) }
        sendMediaState()
    }

    /** Stops capture and releases the screencast track/source/transceiver. */
    private fun disposeScreenChannel() {
        stopScreenCapture()
        screenTrack?.setEnabled(false)
        runCatching { screenTransceiver?.stop() }
        screenTransceiver = null
        screenTrack?.dispose()
        screenSource?.dispose()
        screenTrack = null
        screenSource = null
        screenTransceiverAdded = false
        screenShareOffered = false
    }

    private fun stopScreenCapture() {
        runCatching { screenCapturer?.stopCapture() }
        screenCapturer?.dispose()
        screenCapturer = null
        screenHelper?.dispose()
        screenHelper = null
    }

    /** Attaches (or detaches, with null) the remote screencast renderer. */
    @Synchronized
    fun attachScreencastRenderer(renderer: SurfaceViewRenderer?) {
        screencastRenderer?.let { old -> mutableRemoteScreencastTrack.value?.removeSink(old) }
        screencastRenderer = renderer
        if (renderer != null) {
            initRenderer(renderer)
            mutableRemoteScreencastTrack.value?.addSink(renderer)
        }
    }

    /**
     * True only when the platform accepted the route. On failure the
     * previous route stays in state and [CallEngineState.controlError]
     * names the failure; the UI never shows a route that is not in effect.
     */
    @Synchronized
    fun setAudioRoute(route: AudioRoute): Boolean {
        val accepted = applyAudioRoute(route)
        if (accepted) {
            mutableState.update { it.copy(audioRoute = route, controlError = null) }
        } else {
            mutableState.update {
                it.copy(controlError = CallControlError.AudioRoute)
            }
        }
        return accepted
    }

    private fun applyAudioRoute(route: AudioRoute): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val type = when (route) {
                AudioRoute.EARPIECE -> AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                AudioRoute.SPEAKER -> AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                AudioRoute.BLUETOOTH -> AudioDeviceInfo.TYPE_BLUETOOTH_SCO
            }
            val device = audioManager.availableCommunicationDevices
                .firstOrNull { it.type == type }
                ?: return false
            return audioManager.setCommunicationDevice(device)
        }
        @Suppress("DEPRECATION")
        when (route) {
            AudioRoute.EARPIECE -> {
                audioManager.isSpeakerphoneOn = false
                audioManager.stopBluetoothSco()
                audioManager.isBluetoothScoOn = false
                return !audioManager.isSpeakerphoneOn && !audioManager.isBluetoothScoOn
            }

            AudioRoute.SPEAKER -> {
                audioManager.stopBluetoothSco()
                audioManager.isBluetoothScoOn = false
                audioManager.isSpeakerphoneOn = true
                return audioManager.isSpeakerphoneOn
            }

            AudioRoute.BLUETOOTH -> {
                audioManager.isSpeakerphoneOn = false
                audioManager.startBluetoothSco()
                audioManager.isBluetoothScoOn = true
                return audioManager.isBluetoothScoOn
            }
        }
    }

    /** Attaches (or detaches, with null) the remote video renderer. UI-owned. */
    @Synchronized
    fun attachRemoteRenderer(renderer: SurfaceViewRenderer?) {
        remoteRenderer?.let { old -> mutableRemoteVideoTrack.value?.removeSink(old) }
        remoteRenderer = renderer
        if (renderer != null) {
            initRenderer(renderer)
            mutableRemoteVideoTrack.value?.addSink(renderer)
        }
    }

    @Synchronized
    fun attachLocalRenderer(renderer: SurfaceViewRenderer?) {
        localRenderer?.let { old -> mutableLocalVideoTrack.value?.removeSink(old) }
        localRenderer = renderer
        if (renderer != null) {
            initRenderer(renderer)
            renderer.setMirror(mutableState.value.frontCamera)
            mutableLocalVideoTrack.value?.addSink(renderer)
        }
    }

    @Synchronized
    fun end() {
        if (!started) return
        started = false
        stopCapturer()
        stopScreenCapture()
        remoteRenderer?.let { mutableRemoteVideoTrack.value?.removeSink(it) }
        localRenderer?.let { mutableLocalVideoTrack.value?.removeSink(it) }
        screencastRenderer?.let { mutableRemoteScreencastTrack.value?.removeSink(it) }
        remoteRenderer = null
        localRenderer = null
        screencastRenderer = null
        mutableRemoteVideoTrack.value = null
        mutableLocalVideoTrack.value = null
        mutableRemoteScreencastTrack.value = null
        disposeScreenChannel()
        peerConnection?.close()
        peerConnection?.dispose()
        peerConnection = null
        audioTrack?.dispose()
        audioSource?.dispose()
        videoTrack?.dispose()
        videoSource?.dispose()
        audioTrack = null
        audioSource = null
        videoTrack = null
        videoSource = null
        audioTransceiver = null
        videoTransceiver = null
        lessData = false
        factory?.dispose()
        factory = null
        surfaceTextureHelper?.dispose()
        surfaceTextureHelper = null
        eglBase?.release()
        eglBase = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.clearCommunicationDevice()
        }
        @Suppress("DEPRECATION")
        run {
            audioManager.isSpeakerphoneOn = previousSpeakerphone
            audioManager.stopBluetoothSco()
            audioManager.isBluetoothScoOn = false
        }
        audioManager.mode = previousAudioMode
        translator.reset()
        pendingRemoteNegotiation.clear()
        pendingCandidates.clear()
        negotiationBusy = false
        makingOffer = false
        offeredOwnChannels = false
        initialSetupSentFor = null
        localSdp = null
        mutableState.value = CallEngineState()
    }

    private fun initRenderer(renderer: SurfaceViewRenderer) {
        val egl = eglBase ?: return
        runCatching {
            renderer.init(egl.eglBaseContext, null)
            renderer.setEnableHardwareScaler(true)
        }
    }

    private fun startCapturer(front: Boolean) {
        val source = videoSource ?: return
        val egl = eglBase ?: return
        runCatching {
            val enumerator = Camera2Enumerator(appContext)
            val deviceName = enumerator.deviceNames.firstOrNull {
                if (front) enumerator.isFrontFacing(it) else enumerator.isBackFacing(it)
            } ?: enumerator.deviceNames.firstOrNull()
                ?: error("No camera available")
            val capturer = enumerator.createCapturer(deviceName, null)
                ?: error("Camera capturer creation failed")
            val helper = SurfaceTextureHelper.create("CallCapture", egl.eglBaseContext)
            surfaceTextureHelper = helper
            capturer.initialize(helper, appContext, source.capturerObserver)
            // Re-resolve on every camera start: the network may have
            // changed since the call began.
            lessData = resolveLessData()
            applySenderCaps()
            if (lessData) {
                capturer.startCapture(640, 360, 15)
            } else {
                capturer.startCapture(1280, 720, 30)
            }
            videoCapturer = capturer
            mutableState.update { it.copy(frontCamera = front) }
        }.onFailure { error ->
            fail("Camera failed to start: ${error.message}")
        }
    }

    /**
     * Less data for calls: the setting picks the network it applies on
     * (Default behaves as On mobile data, like Telegram). Unknown network
     * counts as mobile, so data saving never silently turns itself off.
     */
    private fun resolveLessData(): Boolean {
        val mode = AccountLocalSettings.state.value.callDataUsage
        if (mode == "never") return false
        if (mode == "always") return true
        val connectivity =
            appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val capabilities = connectivity?.activeNetwork?.let {
            connectivity.getNetworkCapabilities(it)
        }
        val onWifi = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
            capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        return if (mode == "wifi") onWifi else !onWifi
    }

    /** Caps (or clears) sender bitrate/framerate for less-data calls. */
    private fun applySenderCaps() {
        capSender(audioTransceiver, if (lessData) LESS_DATA_AUDIO_BPS else null, null)
        capSender(
            videoTransceiver,
            if (lessData) LESS_DATA_VIDEO_BPS else null,
            if (lessData) LESS_DATA_FPS else null,
        )
        capSender(
            screenTransceiver,
            if (lessData) LESS_DATA_SCREEN_BPS else null,
            if (lessData) LESS_DATA_FPS else null,
        )
    }

    private fun capSender(
        transceiver: RtpTransceiver?,
        maxBitrateBps: Int?,
        maxFramerate: Int?,
    ) {
        val sender = transceiver?.sender ?: return
        runCatching {
            val parameters = sender.parameters
            parameters.encodings.forEach { encoding ->
                encoding.maxBitrateBps = maxBitrateBps
                encoding.maxFramerate = maxFramerate
            }
            if (!sender.setParameters(parameters)) {
                AppLog.warn(
                    "call",
                    "FAILED setParameters bitrate=$maxBitrateBps fps=$maxFramerate",
                )
            }
        }
    }

    private fun stopCapturer() {
        runCatching { videoCapturer?.stopCapture() }
        videoCapturer?.dispose()
        videoCapturer = null
    }

    private fun sendMediaState() {
        if (!started) return
        listener.onLocalSignaling(
            SignalingMessage.MediaState(
                muted = mutableState.value.muted,
                videoState = if (mutableState.value.videoEnabled) {
                    SignalingMessage.VideoState.ACTIVE
                } else {
                    SignalingMessage.VideoState.INACTIVE
                },
                screencastState = if (mutableState.value.screenSharing) {
                    SignalingMessage.VideoState.ACTIVE
                } else {
                    SignalingMessage.VideoState.INACTIVE
                },
            ),
        )
    }

    /**
     * Serialized negotiation: one remote-description transaction runs at a
     * time and every queued message is processed in arrival order when the
     * previous transaction finishes. Glare (peer offer while our own offer
     * is unanswered) is queued, never dropped: it is answered once the
     * answer to our offer lands and signaling is stable again.
     */
    private fun drainPendingNegotiation() {
        if (negotiationBusy || !started) return
        val pc = peerConnection ?: return
        while (pendingRemoteNegotiation.isNotEmpty()) {
            if (translator.remoteSetup == null) return
            // An answer to our pending offer must not wait behind a queued
            // glare offer: processing it is what unblocks that offer.
            val answerIndex = pendingRemoteNegotiation.indexOfFirst {
                translator.classify(it) == SignalingTranslator.MessageKind.ANSWER
            }
            val index = if (answerIndex > 0) answerIndex else 0
            val message = pendingRemoteNegotiation[index]
            val kind = translator.classify(message)
            if (kind == SignalingTranslator.MessageKind.STALE) {
                pendingRemoteNegotiation.removeAt(index)
                continue
            }
            if (kind == SignalingTranslator.MessageKind.OFFER &&
                (makingOffer || translator.hasPendingOffer)
            ) {
                // Glare: caller's offer wins, so wait for the answer to
                // ours; the peer offer stays queued and is answered after.
                return
            }
            if (kind == SignalingTranslator.MessageKind.ANSWER && makingOffer) {
                return
            }
            if (pc.signalingState() != PeerConnection.SignalingState.STABLE &&
                kind == SignalingTranslator.MessageKind.OFFER
            ) {
                return
            }
            val sdp = when (kind) {
                SignalingTranslator.MessageKind.OFFER ->
                    translator.buildRemoteOfferSdp(message, localSdp)

                SignalingTranslator.MessageKind.ANSWER ->
                    translator.buildRemoteAnswerSdp(message, localSdp)

                SignalingTranslator.MessageKind.STALE -> null
            }
            pendingRemoteNegotiation.removeAt(index)
            if (sdp == null) continue
            val type = if (kind == SignalingTranslator.MessageKind.OFFER) {
                SessionDescription.Type.OFFER
            } else {
                SessionDescription.Type.ANSWER
            }
            // An answer that omits the screencast content rejected our
            // screen share: sharing must stop with a named failure, never
            // keep capturing into a channel the peer never accepted.
            val screencastRejected = kind == SignalingTranslator.MessageKind.ANSWER &&
                mutableState.value.screenSharing &&
                message.contents.none { it.type == "screencast" }
            negotiationBusy = true
            pc.setRemoteDescription(
                sdpObserver(
                    onSuccess = {
                        synchronized(this@CallEngine) {
                            flushPendingCandidates()
                            if (type == SessionDescription.Type.OFFER) {
                                createAnswer(message)
                            } else {
                                negotiationBusy = false
                                if (screencastRejected) {
                                    screenShareOffered = false
                                    stopScreenShareLocked()
                                    mutableState.update { state ->
                                        state.copy(
                                            controlError = CallControlError.ScreenShare,
                                        )
                                    }
                                }
                                drainPendingNegotiation()
                            }
                        }
                    },
                    onFailure = {
                        synchronized(this@CallEngine) {
                            negotiationBusy = false
                            fail("Remote description rejected: $it")
                        }
                    },
                ),
                SessionDescription(type, sdp),
            )
            return
        }
    }

    private fun flushPendingCandidates() {
        val pc = peerConnection ?: return
        pendingCandidates.forEach { pc.addIceCandidate(it) }
        pendingCandidates.clear()
    }

    private fun createOffer(force: Boolean = false) {
        val pc = peerConnection ?: return
        if (makingOffer || (offeredOwnChannels && !force)) return
        makingOffer = true
        pc.createOffer(
            sdpObserver(
                onCreateSuccess = { description ->
                    synchronized(this@CallEngine) {
                        makingOffer = false
                        offeredOwnChannels = true
                        pc.setLocalDescription(
                            sdpObserver(
                                onSuccess = {
                                    synchronized(this@CallEngine) {
                                        onLocalDescription(description.description)
                                        if (mutableState.value.screenSharing) {
                                            screenShareOffered = true
                                        }
                                        listener.onLocalSignaling(
                                            translator.makeOffer(description.description),
                                        )
                                        // Caller sends its initial MediaState
                                        // right after the offer, like the
                                        // callee does after answering.
                                        sendMediaState()
                                        drainPendingNegotiation()
                                    }
                                },
                                onFailure = {
                                    synchronized(this@CallEngine) {
                                        if (force) {
                                            // Screencast renegotiation failed;
                                            // the call itself stays up.
                                            stopScreenShareLocked()
                                            mutableState.update { state ->
                                                state.copy(
                                                    controlError = CallControlError.ScreenShare,
                                                )
                                            }
                                        } else {
                                            offeredOwnChannels = false
                                            fail("Local offer rejected: $it")
                                        }
                                    }
                                },
                            ),
                            description,
                        )
                    }
                },
                onFailure = {
                    synchronized(this@CallEngine) {
                        makingOffer = false
                        if (force) {
                            stopScreenShareLocked()
                            mutableState.update { state ->
                                state.copy(
                                    controlError = CallControlError.ScreenShare,
                                )
                            }
                        } else {
                            fail("Offer creation failed: $it")
                        }
                    }
                },
            ),
            MediaConstraints(),
        )
    }

    private fun createAnswer(offer: SignalingMessage.NegotiateChannels) {
        val pc = peerConnection ?: return
        pc.createAnswer(
            sdpObserver(
                onCreateSuccess = { description ->
                    synchronized(this@CallEngine) {
                        pc.setLocalDescription(
                            sdpObserver(
                                onSuccess = {
                                    synchronized(this@CallEngine) {
                                        onLocalDescription(description.description)
                                        listener.onLocalSignaling(
                                            translator.makeAnswer(offer),
                                        )
                                        // Offer our own outgoing channels; the
                                        // peer answers with its accepted set.
                                        if (!translator.hasPendingOffer) createOffer()
                                        sendMediaState()
                                        negotiationBusy = false
                                        drainPendingNegotiation()
                                    }
                                },
                                onFailure = {
                                    synchronized(this@CallEngine) {
                                        negotiationBusy = false
                                        fail("Local answer rejected: $it")
                                    }
                                },
                            ),
                            description,
                        )
                    }
                },
                onFailure = {
                    synchronized(this@CallEngine) {
                        negotiationBusy = false
                        fail("Answer creation failed: $it")
                    }
                },
            ),
            MediaConstraints(),
        )
    }

    private fun onLocalDescription(sdp: String) {
        localSdp = sdp
        val setup = translator.makeInitialSetup(sdp) ?: return
        val fingerprint = setup.fingerprints.firstOrNull()?.fingerprint
        val marker = "${setup.ufrag}/${setup.pwd}/$fingerprint"
        if (marker != initialSetupSentFor) {
            initialSetupSentFor = marker
            listener.onLocalSignaling(setup)
        }
    }

    private fun fail(message: String) {
        mutableState.update { it.copy(failure = message) }
        listener.onEngineFailure(message)
    }

    private fun sdpObserver(
        onCreateSuccess: (SessionDescription) -> Unit = {},
        onSuccess: () -> Unit = {},
        onFailure: (String) -> Unit,
    ): org.webrtc.SdpObserver = object : org.webrtc.SdpObserver {
        override fun onCreateSuccess(description: SessionDescription?) {
            if (description != null) onCreateSuccess(description)
        }

        override fun onSetSuccess() = onSuccess()
        override fun onCreateFailure(error: String?) = onFailure(error.orEmpty())
        override fun onSetFailure(error: String?) = onFailure(error.orEmpty())
    }

    private val peerConnectionObserver = object : PeerConnection.Observer {
        override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit

        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
            synchronized(this@CallEngine) {
                mutableState.update {
                    it.copy(
                        iceState = state,
                        connected = state == PeerConnection.IceConnectionState.CONNECTED ||
                            state == PeerConnection.IceConnectionState.COMPLETED,
                    )
                }
                when (state) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED,
                    -> listener.onIceConnected()

                    PeerConnection.IceConnectionState.DISCONNECTED ->
                        listener.onIceDisconnected()

                    PeerConnection.IceConnectionState.FAILED ->
                        fail("ICE connection failed")

                    else -> Unit
                }
            }
        }

        override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit

        override fun onIceCandidate(candidate: IceCandidate?) {
            if (candidate == null) return
            synchronized(this@CallEngine) {
                if (!started) return
                // p2pAllowed=false: never send host/srflx candidates, even
                // if the stack gathered them despite RELAY transport type.
                if (!p2pAllowed && !SignalingTranslator.isRelayCandidate(candidate.sdp)) {
                    return
                }
                listener.onLocalSignaling(translator.extractCandidates(candidate.sdp))
            }
        }

        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
        override fun onAddStream(stream: MediaStream?) = Unit
        override fun onRemoveStream(stream: MediaStream?) = Unit
        override fun onDataChannel(channel: DataChannel?) = Unit
        override fun onRenegotiationNeeded() = Unit

        override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
            val track = receiver?.track() as? VideoTrack ?: return
            synchronized(this@CallEngine) {
                // The synthesized remote SDP names screencast tracks
                // `remote-screencast-track`; camera tracks keep the video slot.
                if (track.id().contains("screencast")) {
                    mutableRemoteScreencastTrack.value = track
                    screencastRenderer?.let { track.addSink(it) }
                } else {
                    mutableRemoteVideoTrack.value = track
                    remoteRenderer?.let { track.addSink(it) }
                }
            }
        }
    }

    private companion object {
        const val STREAM_ID = "zetagram-call"
        const val AUDIO_TRACK_ID = "audio0"
        const val VIDEO_TRACK_ID = "video0"
        const val SCREEN_TRACK_ID = "screencast0"
        const val LESS_DATA_AUDIO_BPS = 24_000
        const val LESS_DATA_VIDEO_BPS = 400_000
        const val LESS_DATA_SCREEN_BPS = 600_000
        const val LESS_DATA_FPS = 15
    }
}
