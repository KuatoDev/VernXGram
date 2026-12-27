package org.monogram.feature.call

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.monogram.core.models.CallConnection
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
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoCapturer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule

enum class AudioRoute { EARPIECE, SPEAKER, BLUETOOTH }

data class CallEngineState(
    val iceState: PeerConnection.IceConnectionState? = null,
    val connected: Boolean = false,
    val muted: Boolean = false,
    val videoEnabled: Boolean = false,
    val frontCamera: Boolean = true,
    val audioRoute: AudioRoute = AudioRoute.EARPIECE,
    val remoteMuted: Boolean = false,
    val remoteVideoState: SignalingMessage.VideoState = SignalingMessage.VideoState.INACTIVE,
    val reflectorCount: Int = 0,
    val failure: String? = null,
    /** Non-fatal control failure (audio route / camera switch) to surface. */
    val controlError: String? = null,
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

    private val _state = MutableStateFlow(CallEngineState())
    val state: StateFlow<CallEngineState> = _state.asStateFlow()

    private val _remoteVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrack: StateFlow<VideoTrack?> = _remoteVideoTrack.asStateFlow()

    private val _localVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = _localVideoTrack.asStateFlow()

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
            _state.update { it.copy(reflectorCount = reflectors.size) }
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
            pc.addTransceiver(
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
            _localVideoTrack.value = vTrack
            pc.addTransceiver(
                vTrack,
                RtpTransceiver.RtpTransceiverInit(
                    RtpTransceiver.RtpTransceiverDirection.SEND_RECV,
                    listOf(STREAM_ID),
                ),
            )

            previousAudioMode = audioManager.mode
            @Suppress("DEPRECATION")
            previousSpeakerphone = audioManager.isSpeakerphoneOn
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            setAudioRoute(if (video) AudioRoute.SPEAKER else AudioRoute.EARPIECE)

            _state.update { it.copy(videoEnabled = video) }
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
                _state.update {
                    it.copy(
                        remoteMuted = message.muted,
                        remoteVideoState = message.videoState,
                    )
                }
            }
        }
    }

    @Synchronized
    fun setMuted(muted: Boolean) {
        audioTrack?.setEnabled(!muted)
        _state.update { it.copy(muted = muted) }
        sendMediaState()
    }

    @Synchronized
    fun setVideoEnabled(enabled: Boolean) {
        videoTrack?.setEnabled(enabled)
        _state.update { it.copy(videoEnabled = enabled) }
        if (enabled) {
            if (videoCapturer == null) startCapturer(front = _state.value.frontCamera)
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
            _state.update { it.copy(controlError = "Camera switch failed: no camera running") }
            return false
        }
        capturer.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFrontCamera: Boolean) {
                synchronized(this@CallEngine) {
                    _state.update { it.copy(frontCamera = isFrontCamera, controlError = null) }
                    localRenderer?.setMirror(isFrontCamera)
                }
            }

            override fun onCameraSwitchError(errorDescription: String?) {
                synchronized(this@CallEngine) {
                    _state.update {
                        it.copy(
                            controlError = "Camera switch failed: " +
                                (errorDescription ?: "unknown error"),
                        )
                    }
                }
            }
        })
        return true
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
            _state.update { it.copy(audioRoute = route, controlError = null) }
        } else {
            _state.update {
                it.copy(controlError = "Audio route unavailable: ${route.name.lowercase()}")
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
        remoteRenderer?.let { old -> _remoteVideoTrack.value?.removeSink(old) }
        remoteRenderer = renderer
        if (renderer != null) {
            initRenderer(renderer)
            _remoteVideoTrack.value?.addSink(renderer)
        }
    }

    @Synchronized
    fun attachLocalRenderer(renderer: SurfaceViewRenderer?) {
        localRenderer?.let { old -> _localVideoTrack.value?.removeSink(old) }
        localRenderer = renderer
        if (renderer != null) {
            initRenderer(renderer)
            renderer.setMirror(_state.value.frontCamera)
            _localVideoTrack.value?.addSink(renderer)
        }
    }

    @Synchronized
    fun end() {
        if (!started) return
        started = false
        stopCapturer()
        remoteRenderer?.let { _remoteVideoTrack.value?.removeSink(it) }
        localRenderer?.let { _localVideoTrack.value?.removeSink(it) }
        remoteRenderer = null
        localRenderer = null
        _remoteVideoTrack.value = null
        _localVideoTrack.value = null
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
        _state.value = CallEngineState()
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
            capturer.startCapture(1280, 720, 30)
            videoCapturer = capturer
            _state.update { it.copy(frontCamera = front) }
        }.onFailure { error ->
            fail("Camera failed to start: ${error.message}")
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
                muted = _state.value.muted,
                videoState = if (_state.value.videoEnabled) {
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

    private fun createOffer() {
        val pc = peerConnection ?: return
        if (makingOffer || offeredOwnChannels) return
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
                                        offeredOwnChannels = false
                                        fail("Local offer rejected: $it")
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
                        fail("Offer creation failed: $it")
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
        _state.update { it.copy(failure = message) }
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
                _state.update {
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
                _remoteVideoTrack.value = track
                remoteRenderer?.let { track.addSink(it) }
            }
        }
    }

    private companion object {
        const val STREAM_ID = "vernxgram-call"
        const val AUDIO_TRACK_ID = "audio0"
        const val VIDEO_TRACK_ID = "video0"
    }
}
