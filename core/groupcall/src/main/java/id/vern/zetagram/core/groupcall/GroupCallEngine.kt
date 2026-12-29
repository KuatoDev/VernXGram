package id.vern.zetagram.core.groupcall

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import java.util.Collections
import java.util.WeakHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoCapturer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule

enum class GroupCallMediaState { Idle, Connecting, Connected, Failed }

data class GroupCallEngineState(
    val mediaState: GroupCallMediaState = GroupCallMediaState.Idle,
    val muted: Boolean = false,
    val videoEnabled: Boolean = false,
    val frontCamera: Boolean = true,
    val failure: String? = null,
)

/**
 * WebRTC media engine for one Telegram group call (video chat, live
 * stream, live story, conference call) against the Telegram SFU.
 *
 * Joining is two steps because the server speaks JSON, not SDP:
 * [prepareJoin] creates the PeerConnection and returns the join payload
 * for `phone.joinGroupCall`; the caller sends it and hands the server's
 * transport parameters to [applyTransport] together with the current
 * participants' SSRCs. Media then flows over ICE/DTLS/SRTP to the SFU.
 */
class GroupCallEngine(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val mutableState = MutableStateFlow(GroupCallEngineState())
    val state: StateFlow<GroupCallEngineState> = mutableState.asStateFlow()

    private val mutableLocalVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = mutableLocalVideoTrack.asStateFlow()

    private val mutableRemoteVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrack: StateFlow<VideoTrack?> = mutableRemoteVideoTrack.asStateFlow()

    private var eglBase: EglBase? = null
    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var audioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var videoTrack: VideoTrack? = null
    private var videoCapturer: VideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var localRenderer: SurfaceViewRenderer? = null
    private var remoteRenderer: SurfaceViewRenderer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    // Renderers already initialized against [eglBase]; weak so a disposed
    // view's renderer is not retained. Guarded by this engine's monitor,
    // like every other field here. A renderer is initialized at most once
    // per EGL context: re-initializing a live SurfaceViewRenderer throws.
    private val initializedRenderers: MutableSet<SurfaceViewRenderer> =
        Collections.newSetFromMap(WeakHashMap())
    private var offerSdp: String? = null
    private var transportJson: String? = null
    private var closed = false
    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    @Suppress("DEPRECATION")
    private var previousSpeakerphone: Boolean = false

    /**
     * Creates the PeerConnection with local audio (and video when
     * [video]) and returns the SFU join payload. Throws
     * [IllegalStateException] naming the failing step; the caller shows
     * it instead of joining.
     */
    @Synchronized
    fun prepareJoin(video: Boolean, muted: Boolean): GroupCallJoinPayload {
        check(peerConnection == null) { "group call join already prepared" }
        closed = false
        mutableState.update {
            it.copy(
                mediaState = GroupCallMediaState.Connecting,
                muted = muted,
                videoEnabled = video,
                failure = null,
            )
        }
        try {
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(appContext)
                    .createInitializationOptions(),
            )
            // Reuse the context retained for still-attached renderers
            // after a close (live retry); a fresh one would not share
            // textures with renderers initialized against the old one.
            val egl = eglBase ?: EglBase.create().also { eglBase = it }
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

            // No ICE servers: the SFU candidates arrive in the transport
            // parameters, and local host candidates reach them directly.
            val rtcConfig = PeerConnection.RTCConfiguration(emptyList()).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
                rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            }
            val pc = pcFactory.createPeerConnection(rtcConfig, observer)
                ?: throw IllegalStateException("PeerConnection creation failed")
            peerConnection = pc

            val aSource = pcFactory.createAudioSource(MediaConstraints())
            audioSource = aSource
            val aTrack = pcFactory.createAudioTrack(AUDIO_TRACK_ID, aSource)
            aTrack.setEnabled(!muted)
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
            mutableLocalVideoTrack.value = vTrack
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
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = true

            if (video) startCapturer(front = true)

            val offer = createOffer(pc)
            offerSdp = offer
            setLocalDescription(pc, offer)
            // Views compose before the join (live watch/host), so their
            // renderers attached while no EGL context existed; initialize
            // them now that it does.
            localRenderer?.let { ensureRendererInitialized(it, local = true) }
            remoteRenderer?.let { ensureRendererInitialized(it, local = false) }
            return SfuSdp.joinPayload(offer)
        } catch (error: Exception) {
            mutableState.update {
                it.copy(
                    mediaState = GroupCallMediaState.Failed,
                    failure = error.message ?: "group call engine failed to start",
                )
            }
            throw error
        }
    }

    /**
     * Applies the server transport parameters. [participants] excludes
     * the local participant. May be called again with a fresher
     * participant list to pick up SSRCs of people who joined later.
     */
    @Synchronized
    fun applyTransport(
        transportJson: String,
        participants: List<GroupCallParticipantSource>,
    ) {
        val pc = peerConnection
            ?: throw IllegalStateException("group call join was not prepared")
        val offer = offerSdp
            ?: throw IllegalStateException("group call offer is missing")
        this.transportJson = transportJson
        val answer = SfuSdp.remoteAnswerSdp(offer, transportJson, participants)
        try {
            applyRemoteAnswer(pc, answer)
        } catch (error: Exception) {
            mutableState.update {
                state -> state.copy(
                    mediaState = GroupCallMediaState.Failed,
                    failure = error.message ?: "SFU answer rejected",
                )
            }
            throw error
        }
    }

    private fun applyRemoteAnswer(pc: PeerConnection, answerSdp: String) {
        val latch = java.util.concurrent.CountDownLatch(1)
        var failure: String? = null
        pc.setRemoteDescription(
            object : SdpObserver {
                override fun onCreateSuccess(description: SessionDescription?) = Unit
                override fun onSetSuccess() = latch.countDown()
                override fun onCreateFailure(error: String?) = Unit
                override fun onSetFailure(error: String?) {
                    failure = error
                    latch.countDown()
                }
            },
            SessionDescription(SessionDescription.Type.ANSWER, answerSdp),
        )
        if (!latch.await(10, java.util.concurrent.TimeUnit.SECONDS)) {
            throw IllegalStateException("SFU answer was not applied in time")
        }
        failure?.let { throw IllegalStateException("SFU answer rejected: $it") }
    }

    /**
     * Picks up SSRCs of participants who joined or left after the join.
     * A remote ANSWER cannot be applied in the stable state, so this
     * renegotiates locally first: createOffer, setLocalDescription,
     * then the synthetic answer built from the same SFU transport and
     * the fresher participant list. Renegotiation keeps the ICE
     * credentials, fingerprint and local SSRCs, so the transport the
     * server issued stays valid. A failed refresh never kills the
     * call: the media state is left untouched and the next refresh
     * retries.
     */
    @Synchronized
    fun updateParticipants(participants: List<GroupCallParticipantSource>) {
        val transport = transportJson ?: return
        val pc = peerConnection ?: return
        if (pc.signalingState() != PeerConnection.SignalingState.STABLE) return
        var localOfferApplied = false
        try {
            val offer = createOffer(pc)
            // Set before applying: a timeout may still have applied it.
            localOfferApplied = true
            setLocalDescription(pc, offer)
            val answer = SfuSdp.remoteAnswerSdp(offer, transport, participants)
            applyRemoteAnswer(pc, answer)
            // Only a fully applied renegotiation replaces the offer the
            // stored transport was negotiated against.
            offerSdp = offer
            mutableState.update { it.copy(failure = null) }
        } catch (error: Exception) {
            if (localOfferApplied) {
                // Back to STABLE, or every later refresh would bail out
                // on the signaling-state guard and never retry.
                runCatching { rollbackLocalDescription(pc) }
            }
            mutableState.update {
                it.copy(failure = error.message ?: "participant update failed")
            }
        }
    }

    @Synchronized
    fun setMuted(muted: Boolean) {
        audioTrack?.setEnabled(!muted)
        mutableState.update { it.copy(muted = muted) }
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
    }

    @Synchronized
    fun switchCamera(): Boolean {
        val capturer = videoCapturer as? CameraVideoCapturer ?: return false
        capturer.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFrontCamera: Boolean) {
                synchronized(this@GroupCallEngine) {
                    mutableState.update { it.copy(frontCamera = isFrontCamera) }
                    localRenderer?.setMirror(isFrontCamera)
                }
            }

            override fun onCameraSwitchError(errorDescription: String?) {
                mutableState.update {
                    it.copy(
                        failure = "Camera switch failed: " +
                            (errorDescription ?: "unknown error"),
                    )
                }
            }
        })
        return true
    }

    @Synchronized
    fun attachLocalRenderer(renderer: SurfaceViewRenderer?) {
        if (localRenderer !== renderer) {
            localRenderer?.let { old -> mutableLocalVideoTrack.value?.removeSink(old) }
            localRenderer = renderer
        }
        if (renderer != null) {
            renderer.setMirror(mutableState.value.frontCamera)
            ensureRendererInitialized(renderer, local = true)
        } else {
            releaseEglIfUnused()
        }
    }

    @Synchronized
    fun attachRemoteRenderer(renderer: SurfaceViewRenderer?) {
        if (remoteRenderer !== renderer) {
            remoteRenderer?.let { old -> mutableRemoteVideoTrack.value?.removeSink(old) }
            remoteRenderer = renderer
        }
        if (renderer != null) {
            ensureRendererInitialized(renderer, local = false)
        } else {
            releaseEglIfUnused()
        }
    }

    @Synchronized
    fun close() {
        if (closed) return
        closed = true
        stopCapturer()
        // Attached renderers stay attached: their view may still be
        // composed (live retry rejoins on the same engine and view, and
        // the view never re-attaches). Only the sinks go; the next
        // prepareJoin re-adds them. Detach releases the EGL context once
        // no renderer remains.
        localRenderer?.let { mutableLocalVideoTrack.value?.removeSink(it) }
        remoteRenderer?.let { mutableRemoteVideoTrack.value?.removeSink(it) }
        mutableLocalVideoTrack.value = null
        mutableRemoteVideoTrack.value = null
        peerConnection?.close()
        peerConnection = null
        audioTrack?.dispose()
        videoTrack?.dispose()
        audioSource?.dispose()
        videoSource?.dispose()
        factory?.dispose()
        factory = null
        releaseEglIfUnused()
        audioManager.mode = previousAudioMode
        @Suppress("DEPRECATION")
        audioManager.isSpeakerphoneOn = previousSpeakerphone
        mutableState.update { it.copy(mediaState = GroupCallMediaState.Idle) }
    }

    /**
     * Initializes [renderer] against the current EGL context and sinks
     * the current track into it. Before the join there is no EGL context
     * yet: the renderer stays stored and [prepareJoin] retries. Renderer
     * init must run on the main thread, while [prepareJoin] runs on a
     * background dispatcher, so a pending init is posted and re-checked
     * against the still-attached renderer when it runs. A track is only
     * ever sunk into an initialized renderer.
     */
    private fun ensureRendererInitialized(
        renderer: SurfaceViewRenderer,
        local: Boolean,
    ) {
        if (renderer in initializedRenderers) {
            sinkCurrentTrack(renderer, local)
            return
        }
        if (eglBase == null) return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            if (initRenderer(renderer)) sinkCurrentTrack(renderer, local)
        } else {
            mainHandler.post {
                synchronized(this@GroupCallEngine) {
                    val current = if (local) localRenderer else remoteRenderer
                    if (current === renderer && initRenderer(renderer)) {
                        sinkCurrentTrack(renderer, local)
                    }
                }
            }
        }
    }

    private fun sinkCurrentTrack(renderer: SurfaceViewRenderer, local: Boolean) {
        val track = if (local) mutableLocalVideoTrack.value else mutableRemoteVideoTrack.value
        // Remove first so re-attach/rejoin can never double-sink.
        track?.removeSink(renderer)
        track?.addSink(renderer)
    }

    private fun initRenderer(renderer: SurfaceViewRenderer): Boolean {
        if (renderer in initializedRenderers) return true
        val egl = eglBase ?: return false
        return try {
            renderer.init(egl.eglBaseContext, null)
            renderer.setEnableHardwareScaler(true)
            initializedRenderers.add(renderer)
            true
        } catch (error: IllegalStateException) {
            // Reattached after a detach that did not release it: already
            // initialized, reuse as-is instead of crashing or re-init.
            if (error.message?.contains("Already initialized") == true) {
                initializedRenderers.add(renderer)
                true
            } else {
                false
            }
        } catch (error: Exception) {
            false
        }
    }

    private fun releaseEglIfUnused() {
        if (localRenderer != null || remoteRenderer != null ||
            peerConnection != null
        ) {
            return
        }
        eglBase?.release()
        eglBase = null
        // The context those renderers were initialized against is gone;
        // a reattached renderer must initialize against the next one.
        initializedRenderers.clear()
    }

    private fun createOffer(pc: PeerConnection): String {
        val latch = java.util.concurrent.CountDownLatch(1)
        var sdp: String? = null
        var failure: String? = null
        pc.createOffer(
            object : SdpObserver {
                override fun onCreateSuccess(description: SessionDescription?) {
                    sdp = description?.description
                    latch.countDown()
                }

                override fun onSetSuccess() = Unit
                override fun onCreateFailure(error: String?) {
                    failure = error
                    latch.countDown()
                }

                override fun onSetFailure(error: String?) = Unit
            },
            MediaConstraints(),
        )
        if (!latch.await(10, java.util.concurrent.TimeUnit.SECONDS)) {
            throw IllegalStateException("group call offer was not created in time")
        }
        return sdp ?: throw IllegalStateException(
            "group call offer failed: ${failure ?: "unknown error"}",
        )
    }

    private fun setLocalDescription(pc: PeerConnection, offerSdp: String) {
        val latch = java.util.concurrent.CountDownLatch(1)
        var failure: String? = null
        pc.setLocalDescription(
            object : SdpObserver {
                override fun onCreateSuccess(description: SessionDescription?) = Unit
                override fun onSetSuccess() = latch.countDown()
                override fun onCreateFailure(error: String?) = Unit
                override fun onSetFailure(error: String?) {
                    failure = error
                    latch.countDown()
                }
            },
            SessionDescription(SessionDescription.Type.OFFER, offerSdp),
        )
        if (!latch.await(10, java.util.concurrent.TimeUnit.SECONDS)) {
            throw IllegalStateException("group call offer was not applied in time")
        }
        failure?.let { throw IllegalStateException("group call offer rejected: $it") }
    }

    private fun rollbackLocalDescription(pc: PeerConnection) {
        val latch = java.util.concurrent.CountDownLatch(1)
        var failure: String? = null
        pc.setLocalDescription(
            object : SdpObserver {
                override fun onCreateSuccess(description: SessionDescription?) = Unit
                override fun onSetSuccess() = latch.countDown()
                override fun onCreateFailure(error: String?) = Unit
                override fun onSetFailure(error: String?) {
                    failure = error
                    latch.countDown()
                }
            },
            SessionDescription(SessionDescription.Type.ROLLBACK, ""),
        )
        if (!latch.await(10, java.util.concurrent.TimeUnit.SECONDS)) {
            throw IllegalStateException("group call rollback was not applied in time")
        }
        failure?.let { throw IllegalStateException("group call rollback rejected: $it") }
    }

    private fun startCapturer(front: Boolean) {
        val source = videoSource ?: return
        val egl = eglBase ?: return
        val enumerator = Camera2Enumerator(appContext)
        val deviceName = enumerator.deviceNames.firstOrNull {
            if (front) enumerator.isFrontFacing(it) else enumerator.isBackFacing(it)
        } ?: enumerator.deviceNames.firstOrNull()
            ?: throw IllegalStateException("No camera available")
        val capturer = enumerator.createCapturer(deviceName, null)
            ?: throw IllegalStateException("Camera capturer creation failed")
        val helper = SurfaceTextureHelper.create("GroupCallCapture", egl.eglBaseContext)
        surfaceTextureHelper = helper
        capturer.initialize(helper, appContext, source.capturerObserver)
        capturer.startCapture(1280, 720, 30)
        videoCapturer = capturer
        mutableState.update { it.copy(frontCamera = front) }
    }

    private fun stopCapturer() {
        videoCapturer?.let { capturer ->
            runCatching { capturer.stopCapture() }
            capturer.dispose()
        }
        videoCapturer = null
        surfaceTextureHelper?.dispose()
        surfaceTextureHelper = null
    }

    private val observer = object : PeerConnection.Observer {
        override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
            when (state) {
                PeerConnection.IceConnectionState.CONNECTED,
                PeerConnection.IceConnectionState.COMPLETED ->
                    mutableState.update {
                        it.copy(
                            mediaState = GroupCallMediaState.Connected,
                            failure = null,
                        )
                    }
                PeerConnection.IceConnectionState.FAILED ->
                    mutableState.update {
                        it.copy(
                            mediaState = GroupCallMediaState.Failed,
                            failure = "SFU media connection failed (ICE)",
                        )
                    }
                PeerConnection.IceConnectionState.DISCONNECTED ->
                    mutableState.update {
                        if (it.mediaState == GroupCallMediaState.Connected) {
                            it.copy(mediaState = GroupCallMediaState.Connecting)
                        } else {
                            it
                        }
                    }
                else -> Unit
            }
        }

        override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit
        override fun onIceCandidate(candidate: IceCandidate?) = Unit
        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
        override fun onAddStream(stream: MediaStream?) = Unit
        override fun onRemoveStream(stream: MediaStream?) = Unit
        override fun onDataChannel(channel: DataChannel?) = Unit
        override fun onRenegotiationNeeded() = Unit
        override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
            val track = receiver?.track() as? VideoTrack ?: return
            synchronized(this@GroupCallEngine) {
                val previous = mutableRemoteVideoTrack.value
                if (previous !== track) {
                    remoteRenderer?.let { renderer ->
                        previous?.removeSink(renderer)
                        // Only an initialized renderer may receive frames;
                        // a pending init sinks the current track itself.
                        if (renderer in initializedRenderers) {
                            track.addSink(renderer)
                        }
                    }
                    mutableRemoteVideoTrack.value = track
                }
            }
        }
    }

    private companion object {
        const val STREAM_ID = "zetagram-groupcall"
        const val AUDIO_TRACK_ID = "audio0"
        const val VIDEO_TRACK_ID = "video0"
    }
}
