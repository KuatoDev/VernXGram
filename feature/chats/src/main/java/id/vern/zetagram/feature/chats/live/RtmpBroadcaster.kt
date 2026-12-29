package id.vern.zetagram.feature.chats.live

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaRecorder
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.Matrix
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class RtmpBroadcastPhase { Idle, Connecting, Live, Failed, Stopped }

data class RtmpBroadcastState(
    val phase: RtmpBroadcastPhase = RtmpBroadcastPhase.Idle,
    val message: String? = null,
    val startedAtMillis: Long = 0,
    val bytesSent: Long = 0,
    val frontCamera: Boolean = true,
    val muted: Boolean = false,
)

/**
 * Camera + microphone live broadcast to an RTMP ingest (Telegram live
 * story / live stream). Camera2 frames go through OpenGL (rotation and
 * front-camera mirroring) into a MediaCodec H.264 encoder surface and
 * the preview surface; the microphone feeds an AAC encoder. Encoded
 * frames are sent as FLV tags by [RtmpClient]. Every failure lands in
 * [state] with its cause named; nothing reports Live before the server
 * accepted the publish.
 */
class RtmpBroadcaster(context: Context) {

    private val appContext = context.applicationContext
    private val mutableState = MutableStateFlow(RtmpBroadcastState())
    val state: StateFlow<RtmpBroadcastState> = mutableState.asStateFlow()

    private val running = AtomicBoolean(false)
    private val published = AtomicBoolean(false)
    @Volatile
    private var muted = false
    @Volatile
    private var frontCamera = true
    @Volatile
    private var previewSurface: Surface? = null

    private var rtmp: RtmpClient? = null
    private var glThread: HandlerThread? = null
    private var glHandler: Handler? = null
    private var egl: EglCore? = null
    private var encoderWindow: EglWindowSurface? = null
    private var previewWindow: EglWindowSurface? = null
    private var program: TextureProgram? = null
    private var textureId = 0
    private var surfaceTexture: SurfaceTexture? = null
    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var sensorOrientation = 90
    private var videoEncoder: MediaCodec? = null
    private var audioEncoder: MediaCodec? = null
    private var audioRecord: AudioRecord? = null
    private var videoBaselineUs = -1L
    private var audioBaselineUs = -1L
    private var lastStatsAt = 0L

    fun setPreviewSurface(surface: Surface?) {
        previewSurface = surface
        val handler = glHandler ?: return
        handler.post {
            previewWindow?.release()
            previewWindow = null
            val core = egl ?: return@post
            if (surface != null && running.get()) {
                previewWindow = runCatching { EglWindowSurface(core, surface) }
                    .getOrNull()
            }
        }
    }

    fun start(url: String, key: String) {
        if (!running.compareAndSet(false, true)) return
        published.set(false)
        videoBaselineUs = -1L
        audioBaselineUs = -1L
        mutableState.update {
            it.copy(
                phase = RtmpBroadcastPhase.Connecting,
                message = null,
                bytesSent = 0,
                startedAtMillis = 0,
            )
        }
        val thread = HandlerThread("live-gl").apply { start() }
        glThread = thread
        glHandler = Handler(thread.looper)
        glHandler?.post {
            try {
                startCapture()
            } catch (error: Exception) {
                fail("Camera failed to start: ${error.message ?: "unknown error"}")
                return@post
            }
            thread(name = "live-rtmp-connect", isDaemon = true) {
                try {
                    val client = RtmpClient(url, key) { message -> fail(message) }
                    rtmp = client
                    client.connectAndPublish()
                    if (!running.get()) {
                        client.close()
                        return@thread
                    }
                    published.set(true)
                    videoEncoder?.setParameters(
                        Bundle().apply {
                            putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0)
                        },
                    )
                    mutableState.update {
                        it.copy(
                            phase = RtmpBroadcastPhase.Live,
                            startedAtMillis = System.currentTimeMillis(),
                        )
                    }
                } catch (error: Exception) {
                    fail("RTMP ingest failed: ${error.message ?: "unknown error"}")
                }
            }
        }
    }

    fun setMuted(value: Boolean) {
        muted = value
        mutableState.update { it.copy(muted = value) }
    }

    fun switchCamera() {
        frontCamera = !frontCamera
        mutableState.update { it.copy(frontCamera = frontCamera) }
        glHandler?.post {
            if (!running.get()) return@post
            closeCamera()
            runCatching { openCamera() }
                .onFailure { error ->
                    fail(
                        "Camera switch failed: " +
                            (error.message ?: "unknown error"),
                    )
                }
        }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) {
            mutableState.update {
                if (it.phase == RtmpBroadcastPhase.Failed) {
                    it
                } else {
                    it.copy(phase = RtmpBroadcastPhase.Stopped)
                }
            }
            return
        }
        published.set(false)
        thread(name = "live-stop", isDaemon = true) {
            runCatching { rtmp?.close() }
            rtmp = null
            val latch = CountDownLatch(1)
            glHandler?.post {
                releaseCapture()
                latch.countDown()
            }
            latch.await(3, TimeUnit.SECONDS)
            glThread?.quitSafely()
            glThread = null
            glHandler = null
            mutableState.update {
                if (it.phase == RtmpBroadcastPhase.Failed) {
                    it
                } else {
                    it.copy(phase = RtmpBroadcastPhase.Stopped)
                }
            }
        }
    }

    private fun fail(message: String) {
        if (!running.get() && mutableState.value.phase == RtmpBroadcastPhase.Stopped) return
        mutableState.update {
            it.copy(phase = RtmpBroadcastPhase.Failed, message = message)
        }
        stop()
    }

    // ------------------------------------------------------------ capture

    private fun startCapture() {
        val core = EglCore()
        egl = core
        core.makeCurrent(null)
        program = TextureProgram()
        textureId = createExternalTexture()
        val texture = SurfaceTexture(textureId)
        texture.setDefaultBufferSize(CAMERA_WIDTH, CAMERA_HEIGHT)
        surfaceTexture = texture
        texture.setOnFrameAvailableListener({ drawFrame() }, glHandler)

        val format = MediaFormat.createVideoFormat(
            MediaFormat.MIMETYPE_VIDEO_AVC,
            VIDEO_WIDTH,
            VIDEO_HEIGHT,
        ).apply {
            setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface,
            )
            setInteger(MediaFormat.KEY_BIT_RATE, VIDEO_BITRATE)
            setInteger(MediaFormat.KEY_FRAME_RATE, VIDEO_FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
        }
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val encoderSurface = encoder.createInputSurface()
        encoder.start()
        videoEncoder = encoder
        encoderWindow = EglWindowSurface(core, encoderSurface)
        previewSurface?.let { surface ->
            previewWindow = runCatching { EglWindowSurface(core, surface) }.getOrNull()
        }
        thread(name = "live-video-drain", isDaemon = true) { drainVideo(encoder) }

        startAudio()
        openCamera()
    }

    @SuppressLint("MissingPermission")
    private fun startAudio() {
        val minBuffer = AudioRecord.getMinBufferSize(
            AUDIO_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val record = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            AUDIO_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBuffer, AUDIO_SAMPLE_RATE / 2),
        )
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            throw IllegalStateException("microphone could not be opened")
        }
        audioRecord = record
        val format = MediaFormat.createAudioFormat(
            MediaFormat.MIMETYPE_AUDIO_AAC,
            AUDIO_SAMPLE_RATE,
            1,
        ).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, AUDIO_BITRATE)
            setInteger(
                MediaFormat.KEY_AAC_PROFILE,
                MediaCodecInfo.CodecProfileLevel.AACObjectLC,
            )
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16 * 1024)
        }
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        encoder.start()
        audioEncoder = encoder
        record.startRecording()
        thread(name = "live-audio", isDaemon = true) { pumpAudio(record, encoder) }
        thread(name = "live-audio-drain", isDaemon = true) { drainAudio(encoder) }
    }

    /**
     * Opens the camera fully asynchronously: callbacks land on the GL
     * looper, so nothing here may block it waiting for them. Capture
     * starts from [CameraCaptureSession.StateCallback.onConfigured];
     * every failure is reported through [fail] by name.
     */
    @SuppressLint("MissingPermission")
    private fun openCamera() {
        val manager: CameraManager
        val cameraId: String?
        try {
            manager = appContext.getSystemService(Context.CAMERA_SERVICE)
                as CameraManager
            val wanted = if (frontCamera) {
                CameraCharacteristics.LENS_FACING_FRONT
            } else {
                CameraCharacteristics.LENS_FACING_BACK
            }
            cameraId = manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.LENS_FACING) == wanted
            } ?: manager.cameraIdList.firstOrNull()
            if (cameraId != null) {
                sensorOrientation = manager.getCameraCharacteristics(cameraId)
                    .get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
            }
        } catch (error: Exception) {
            fail("Camera failed to start: ${error.message ?: "unknown error"}")
            return
        }
        if (cameraId == null) {
            fail("Camera failed to start: no camera available")
            return
        }
        val texture = surfaceTexture
        if (texture == null) {
            fail("Camera failed to start: camera texture missing")
            return
        }
        val target = Surface(texture)
        try {
            manager.openCamera(
                cameraId,
                object : CameraDevice.StateCallback() {
                    override fun onOpened(device: CameraDevice) {
                        if (!running.get()) {
                            device.close()
                            return
                        }
                        cameraDevice = device
                        device.createCaptureSession(
                            listOf(target),
                            object : CameraCaptureSession.StateCallback() {
                                override fun onConfigured(
                                    session: CameraCaptureSession,
                                ) {
                                    if (!running.get()) {
                                        session.close()
                                        return
                                    }
                                    captureSession = session
                                    val request = device.createCaptureRequest(
                                        CameraDevice.TEMPLATE_RECORD,
                                    ).apply {
                                        addTarget(target)
                                        set(
                                            CaptureRequest.CONTROL_AF_MODE,
                                            CaptureRequest
                                                .CONTROL_AF_MODE_CONTINUOUS_VIDEO,
                                        )
                                    }
                                    runCatching {
                                        session.setRepeatingRequest(
                                            request.build(),
                                            null,
                                            glHandler,
                                        )
                                    }.onFailure { error ->
                                        fail(
                                            "Camera failed to start: " +
                                                (error.message ?: "capture request rejected"),
                                        )
                                    }
                                }

                                override fun onConfigureFailed(
                                    session: CameraCaptureSession,
                                ) {
                                    session.close()
                                    fail(
                                        "Camera failed to start: " +
                                            "session configuration failed",
                                    )
                                }
                            },
                            glHandler,
                        )
                    }

                    override fun onDisconnected(device: CameraDevice) {
                        device.close()
                        if (cameraDevice === device) cameraDevice = null
                        if (running.get()) fail("Camera disconnected")
                    }

                    override fun onError(device: CameraDevice, error: Int) {
                        device.close()
                        if (cameraDevice === device) cameraDevice = null
                        if (running.get()) {
                            fail("Camera failed to start: camera error $error")
                        }
                    }
                },
                glHandler,
            )
        } catch (error: Exception) {
            fail("Camera failed to start: ${error.message ?: "unknown error"}")
        }
    }

    private fun closeCamera() {
        runCatching { captureSession?.close() }
        captureSession = null
        runCatching { cameraDevice?.close() }
        cameraDevice = null
    }

    private fun releaseCapture() {
        closeCamera()
        runCatching { audioRecord?.stop() }
        audioRecord?.release()
        audioRecord = null
        runCatching { videoEncoder?.stop() }
        videoEncoder?.release()
        videoEncoder = null
        runCatching { audioEncoder?.stop() }
        audioEncoder?.release()
        audioEncoder = null
        previewWindow?.release()
        previewWindow = null
        encoderWindow?.release()
        encoderWindow = null
        surfaceTexture?.release()
        surfaceTexture = null
        program?.release()
        program = null
        egl?.release()
        egl = null
    }

    // ------------------------------------------------------------ GL draw

    private fun drawFrame() {
        val core = egl ?: return
        val texture = surfaceTexture ?: return
        val shader = program ?: return
        if (!running.get()) return
        try {
            core.makeCurrent(encoderWindow?.surface)
            texture.updateTexImage()
            val texMatrix = FloatArray(16)
            texture.getTransformMatrix(texMatrix)
            val rotation = if (frontCamera) {
                (sensorOrientation + 360) % 360
            } else {
                (sensorOrientation - 0 + 360) % 360
            }
            // Encoder output is portrait; the camera buffer is landscape.
            drawTo(
                core,
                encoderWindow,
                shader,
                texMatrix,
                rotationDegrees = rotation,
                mirror = false,
                width = VIDEO_WIDTH,
                height = VIDEO_HEIGHT,
            )
            encoderWindow?.let { window ->
                EGLExt.eglPresentationTimeANDROID(
                    core.display,
                    window.surface,
                    texture.timestamp,
                )
                window.swapBuffers()
            }
            previewWindow?.let { window ->
                drawTo(
                    core,
                    window,
                    shader,
                    texMatrix,
                    rotationDegrees = rotation,
                    mirror = frontCamera,
                    width = window.width,
                    height = window.height,
                )
                window.swapBuffers()
            }
        } catch (error: Exception) {
            fail("Camera rendering failed: ${error.message ?: "unknown error"}")
        }
    }

    private fun drawTo(
        core: EglCore,
        window: EglWindowSurface?,
        shader: TextureProgram,
        texMatrix: FloatArray,
        rotationDegrees: Int,
        mirror: Boolean,
        width: Int,
        height: Int,
    ) {
        if (window == null || width <= 0 || height <= 0) return
        core.makeCurrent(window.surface)
        GLES20.glViewport(0, 0, width, height)
        val mvp = FloatArray(16)
        Matrix.setIdentityM(mvp, 0)
        if (mirror) Matrix.scaleM(mvp, 0, -1f, 1f, 1f)
        // Rotating the landscape buffer into the portrait output: the
        // sign flips for the front camera because its sensor reads out
        // mirrored relative to the back camera.
        val angle = if (frontCamera) rotationDegrees else -rotationDegrees
        Matrix.rotateM(mvp, 0, angle.toFloat(), 0f, 0f, 1f)
        shader.draw(textureId, texMatrix, mvp)
    }

    private fun createExternalTexture(): Int {
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textures[0])
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_MIN_FILTER,
            GLES20.GL_LINEAR,
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_MAG_FILTER,
            GLES20.GL_LINEAR,
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_WRAP_S,
            GLES20.GL_CLAMP_TO_EDGE,
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_WRAP_T,
            GLES20.GL_CLAMP_TO_EDGE,
        )
        return textures[0]
    }

    // ------------------------------------------------------------ encoders

    private fun drainVideo(encoder: MediaCodec) {
        val info = MediaCodec.BufferInfo()
        var sequenceHeaderSent = false
        var sps: ByteArray? = null
        var pps: ByteArray? = null
        try {
            while (running.get()) {
                val index = encoder.dequeueOutputBuffer(info, 10_000)
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val format = encoder.outputFormat
                    sps = format.getByteBuffer("csd-0")?.let { buffer ->
                        ByteArray(buffer.remaining()).also { buffer.get(it) }
                    }
                    pps = format.getByteBuffer("csd-1")?.let { buffer ->
                        ByteArray(buffer.remaining()).also { buffer.get(it) }
                    }
                    continue
                }
                if (index < 0) continue
                val buffer = encoder.getOutputBuffer(index)
                if (buffer != null && info.size > 0 && published.get()) {
                    buffer.position(info.offset)
                    buffer.limit(info.offset + info.size)
                    val data = ByteArray(info.size)
                    buffer.get(data)
                    if (!sequenceHeaderSent) {
                        val header = avcSequenceHeader(sps, pps, data)
                        if (header != null) {
                            rtmp?.sendVideoTag(0, header)
                            sequenceHeaderSent = true
                        }
                    }
                    if (sequenceHeaderSent &&
                        info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                    ) {
                        if (videoBaselineUs < 0) videoBaselineUs = info.presentationTimeUs
                        val timestampMs =
                            (info.presentationTimeUs - videoBaselineUs) / 1000
                        val keyFrame =
                            info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0
                        avcFrameTag(data, keyFrame)?.let { tag ->
                            rtmp?.sendVideoTag(timestampMs.coerceAtLeast(0), tag)
                            reportStats()
                        }
                    }
                }
                encoder.releaseOutputBuffer(index, false)
            }
        } catch (error: Exception) {
            if (running.get()) {
                fail("Video encoder failed: ${error.message ?: "unknown error"}")
            }
        }
    }

    private fun pumpAudio(record: AudioRecord, encoder: MediaCodec) {
        val buffer = ByteArray(4096)
        var samplesSent = 0L
        try {
            while (running.get()) {
                val read = record.read(buffer, 0, buffer.size)
                if (read <= 0) continue
                if (muted) buffer.fill(0, 0, read)
                var offset = 0
                while (offset < read && running.get()) {
                    val index = encoder.dequeueInputBuffer(10_000)
                    if (index < 0) continue
                    val input = encoder.getInputBuffer(index) ?: continue
                    input.clear()
                    val length = minOf(input.remaining(), read - offset)
                    input.put(buffer, offset, length)
                    val ptsUs = samplesSent * 1_000_000L / AUDIO_SAMPLE_RATE
                    encoder.queueInputBuffer(index, 0, length, ptsUs, 0)
                    samplesSent += length / 2
                    offset += length
                }
            }
        } catch (error: Exception) {
            if (running.get()) {
                fail("Microphone failed: ${error.message ?: "unknown error"}")
            }
        }
    }

    private fun drainAudio(encoder: MediaCodec) {
        val info = MediaCodec.BufferInfo()
        var sequenceHeaderSent = false
        try {
            while (running.get()) {
                val index = encoder.dequeueOutputBuffer(info, 10_000)
                if (index < 0) continue
                val buffer = encoder.getOutputBuffer(index)
                if (buffer != null && info.size > 0 && published.get()) {
                    if (!sequenceHeaderSent) {
                        // AAC LC, 44.1 kHz, mono AudioSpecificConfig.
                        rtmp?.sendAudioTag(
                            0,
                            byteArrayOf(0xAF.toByte(), 0x00, 0x12, 0x08),
                        )
                        sequenceHeaderSent = true
                    }
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        val tag = ByteArray(2 + info.size)
                        tag[0] = 0xAF.toByte()
                        tag[1] = 0x01
                        buffer.get(tag, 2, info.size)
                        if (audioBaselineUs < 0) audioBaselineUs = info.presentationTimeUs
                        val timestampMs =
                            (info.presentationTimeUs - audioBaselineUs) / 1000
                        rtmp?.sendAudioTag(timestampMs.coerceAtLeast(0), tag)
                        reportStats()
                    }
                }
                encoder.releaseOutputBuffer(index, false)
            }
        } catch (error: Exception) {
            if (running.get()) {
                fail("Audio encoder failed: ${error.message ?: "unknown error"}")
            }
        }
    }

    private fun reportStats() {
        val now = System.currentTimeMillis()
        if (now - lastStatsAt < 500) return
        lastStatsAt = now
        val sent = rtmp?.bytesSent ?: return
        mutableState.update { it.copy(bytesSent = sent) }
    }

    private fun avcSequenceHeader(
        csdSps: ByteArray?,
        csdPps: ByteArray?,
        frame: ByteArray,
    ): ByteArray? {
        val nals = splitNalUnits(frame)
        val sps = stripStartCode(csdSps) ?: nals.firstOrNull { nalType(it) == 7 }
            ?: return null
        val pps = stripStartCode(csdPps) ?: nals.firstOrNull { nalType(it) == 8 }
            ?: return null
        if (sps.size < 4) return null
        val body = java.io.ByteArrayOutputStream()
        body.write(0x17)
        body.write(0x00)
        body.write(0); body.write(0); body.write(0) // composition time
        body.write(1) // configurationVersion
        body.write(sps[1].toInt())
        body.write(sps[2].toInt())
        body.write(sps[3].toInt())
        body.write(0xff) // 6 bits reserved + lengthSizeMinusOne=3
        body.write(0xe1) // 3 bits reserved + numOfSPS=1
        body.write((sps.size shr 8) and 0xff)
        body.write(sps.size and 0xff)
        body.write(sps)
        body.write(1) // numOfPPS
        body.write((pps.size shr 8) and 0xff)
        body.write(pps.size and 0xff)
        body.write(pps)
        return body.toByteArray()
    }

    private fun avcFrameTag(frame: ByteArray, keyFrame: Boolean): ByteArray? {
        val nals = splitNalUnits(frame)
            .filter { nalType(it) !in intArrayOf(6, 7, 8, 9) }
        if (nals.isEmpty()) return null
        val body = java.io.ByteArrayOutputStream()
        body.write(if (keyFrame) 0x17 else 0x27)
        body.write(0x01) // AVC NALU
        body.write(0); body.write(0); body.write(0) // composition time
        nals.forEach { nal ->
            body.write((nal.size shr 24) and 0xff)
            body.write((nal.size shr 16) and 0xff)
            body.write((nal.size shr 8) and 0xff)
            body.write(nal.size and 0xff)
            body.write(nal)
        }
        return body.toByteArray()
    }

    private fun nalType(nal: ByteArray): Int =
        if (nal.isEmpty()) -1 else nal[0].toInt() and 0x1f

    private fun stripStartCode(data: ByteArray?): ByteArray? {
        if (data == null) return null
        return splitNalUnits(data).firstOrNull() ?: data
    }

    /** Splits Annex B data into NAL units without start codes. */
    private fun splitNalUnits(data: ByteArray): List<ByteArray> {
        val starts = mutableListOf<Pair<Int, Int>>() // offset, start code length
        var i = 0
        while (i + 3 <= data.size) {
            if (data[i] == 0.toByte() && data[i + 1] == 0.toByte()) {
                if (data[i + 2] == 1.toByte()) {
                    starts += i to 3
                    i += 3
                    continue
                }
                if (i + 4 <= data.size && data[i + 2] == 0.toByte() &&
                    data[i + 3] == 1.toByte()
                ) {
                    starts += i to 4
                    i += 4
                    continue
                }
            }
            i++
        }
        if (starts.isEmpty()) {
            return if (data.isEmpty()) emptyList() else listOf(data)
        }
        return starts.mapIndexed { index, (offset, codeLength) ->
            val start = offset + codeLength
            val end = if (index + 1 < starts.size) starts[index + 1].first else data.size
            data.copyOfRange(start, end)
        }.filter { it.isNotEmpty() }
    }

    private companion object {
        const val CAMERA_WIDTH = 1280
        const val CAMERA_HEIGHT = 720
        const val VIDEO_WIDTH = 720
        const val VIDEO_HEIGHT = 1280
        const val VIDEO_BITRATE = 2_500_000
        const val VIDEO_FPS = 30
        const val AUDIO_SAMPLE_RATE = 44_100
        const val AUDIO_BITRATE = 128_000
    }
}

// ---------------------------------------------------------------- EGL/GL

private class EglCore {
    val display: EGLDisplay
    private val context: EGLContext
    private val config: EGLConfig

    init {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        check(display != EGL14.EGL_NO_DISPLAY) { "no EGL display" }
        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1)) {
            "EGL initialize failed"
        }
        val attribList = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL_RECORDABLE_ANDROID, 1,
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        check(
            EGL14.eglChooseConfig(
                display,
                attribList,
                0,
                configs,
                0,
                configs.size,
                numConfigs,
                0,
            ),
        ) { "EGL config not found" }
        config = configs[0]!!
        val contextAttribs = intArrayOf(
            EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
            EGL14.EGL_NONE,
        )
        context = EGL14.eglCreateContext(
            display,
            config,
            EGL14.EGL_NO_CONTEXT,
            contextAttribs,
            0,
        )
        check(context != EGL14.EGL_NO_CONTEXT) { "EGL context creation failed" }
    }

    fun createWindowSurface(surface: Surface): EGLSurface {
        val attribs = intArrayOf(EGL14.EGL_NONE)
        val eglSurface = EGL14.eglCreateWindowSurface(display, config, surface, attribs, 0)
        check(eglSurface != EGL14.EGL_NO_SURFACE) { "EGL window surface failed" }
        return eglSurface
    }

    fun makeCurrent(surface: EGLSurface?) {
        val target = surface ?: EGL14.EGL_NO_SURFACE
        if (!EGL14.eglMakeCurrent(display, target, target, context)) {
            throw IllegalStateException("eglMakeCurrent failed")
        }
    }

    fun swapBuffers(surface: EGLSurface): Boolean =
        EGL14.eglSwapBuffers(display, surface)

    fun querySurface(surface: EGLSurface, what: Int): Int {
        val value = IntArray(1)
        EGL14.eglQuerySurface(display, surface, what, value, 0)
        return value[0]
    }

    fun destroySurface(surface: EGLSurface) {
        EGL14.eglDestroySurface(display, surface)
    }

    fun release() {
        EGL14.eglMakeCurrent(
            display,
            EGL14.EGL_NO_SURFACE,
            EGL14.EGL_NO_SURFACE,
            EGL14.EGL_NO_CONTEXT,
        )
        EGL14.eglDestroyContext(display, context)
        EGL14.eglTerminate(display)
    }

    private companion object {
        const val EGL_RECORDABLE_ANDROID = 0x3142
    }
}

private class EglWindowSurface(
    private val core: EglCore,
    surface: Surface,
) {
    val surface: EGLSurface = core.createWindowSurface(surface)
    val width: Int get() = core.querySurface(surface, EGL14.EGL_WIDTH)
    val height: Int get() = core.querySurface(surface, EGL14.EGL_HEIGHT)

    fun swapBuffers(): Boolean = core.swapBuffers(surface)

    fun release() {
        core.destroySurface(surface)
    }
}

private class TextureProgram {
    private val program: Int
    private val positionLocation: Int
    private val texCoordLocation: Int
    private val mvpLocation: Int
    private val texMatrixLocation: Int

    init {
        val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vertexShader)
        GLES20.glAttachShader(program, fragmentShader)
        GLES20.glLinkProgram(program)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        check(status[0] != 0) { "shader program link failed" }
        positionLocation = GLES20.glGetAttribLocation(program, "aPosition")
        texCoordLocation = GLES20.glGetAttribLocation(program, "aTextureCoord")
        mvpLocation = GLES20.glGetUniformLocation(program, "uMVPMatrix")
        texMatrixLocation = GLES20.glGetUniformLocation(program, "uTexMatrix")
    }

    fun draw(textureId: Int, texMatrix: FloatArray, mvpMatrix: FloatArray) {
        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        val positions = floatBufferOf(
            -1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f,
        )
        val texCoords = floatBufferOf(
            0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f,
        )
        GLES20.glEnableVertexAttribArray(positionLocation)
        GLES20.glVertexAttribPointer(
            positionLocation,
            2,
            GLES20.GL_FLOAT,
            false,
            0,
            positions,
        )
        GLES20.glEnableVertexAttribArray(texCoordLocation)
        GLES20.glVertexAttribPointer(
            texCoordLocation,
            2,
            GLES20.GL_FLOAT,
            false,
            0,
            texCoords,
        )
        GLES20.glUniformMatrix4fv(mvpLocation, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(texMatrixLocation, 1, false, texMatrix, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(positionLocation)
        GLES20.glDisableVertexAttribArray(texCoordLocation)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, 0)
    }

    fun release() {
        GLES20.glDeleteProgram(program)
    }

    private fun floatBufferOf(vararg values: Float): ByteBuffer =
        ByteBuffer.allocateDirect(values.size * 4)
            .order(ByteOrder.nativeOrder())
            .apply { asFloatBuffer().put(values) }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        check(status[0] != 0) { "shader compile failed" }
        return shader
    }

    private companion object {
        const val VERTEX_SHADER = """
            uniform mat4 uMVPMatrix;
            uniform mat4 uTexMatrix;
            attribute vec4 aPosition;
            attribute vec4 aTextureCoord;
            varying vec2 vTextureCoord;
            void main() {
                gl_Position = uMVPMatrix * aPosition;
                vTextureCoord = (uTexMatrix * aTextureCoord).xy;
            }
        """
        const val FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 vTextureCoord;
            uniform samplerExternalOES sTexture;
            void main() {
                gl_FragColor = texture2D(sTexture, vTextureCoord);
            }
        """
    }
}
