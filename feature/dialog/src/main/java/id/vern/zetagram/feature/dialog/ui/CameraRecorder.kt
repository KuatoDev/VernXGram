package id.vern.zetagram.feature.dialog.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import id.vern.zetagram.core.models.UploadItem
import id.vern.zetagram.feature.dialog.R
import java.io.File
import id.vern.zetagram.core.ui.components.AppDialog

internal enum class CameraMode { Photo, Video, VideoNote }

private fun hasPermission(context: android.content.Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

@Composable
internal fun CameraSheet(
    onCaptured: (UploadItem) -> Unit,
    onDismiss: () -> Unit,
) {
    var mode by remember { mutableStateOf(CameraMode.Photo) }
    var recordingActive by remember { mutableStateOf(false) }
    AppDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.dialog_mc_close),
                            tint = Color.White,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = mode == CameraMode.Photo,
                            onClick = { mode = CameraMode.Photo },
                            enabled = !recordingActive,
                            label = { Text(stringResource(R.string.dialog_attach_photo)) },
                        )
                        FilterChip(
                            selected = mode == CameraMode.Video,
                            onClick = { mode = CameraMode.Video },
                            enabled = !recordingActive,
                            label = { Text(stringResource(R.string.dialog_attach_video)) },
                        )
                    }
                    Box(modifier = Modifier.size(48.dp))
                }
                CameraCapture(
                    mode = mode,
                    onResult = onCaptured,
                    onRecordingChanged = { recordingActive = it },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
internal fun RecorderSheet(
    onRecorded: (UploadItem, ByteArray?) -> Unit,
    onDismiss: () -> Unit,
) {
    var videoNote by remember { mutableStateOf(false) }
    var recordingActive by remember { mutableStateOf(false) }
    AppDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.dialog_mc_close),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !videoNote,
                            onClick = { videoNote = false },
                            enabled = !recordingActive,
                            label = { Text(stringResource(R.string.dialog_media_voice)) },
                        )
                        FilterChip(
                            selected = videoNote,
                            onClick = { videoNote = true },
                            enabled = !recordingActive,
                            label = { Text(stringResource(R.string.dialog_media_video_note)) },
                        )
                    }
                    Box(modifier = Modifier.size(48.dp))
                }
                if (videoNote) {
                    CameraCapture(
                        mode = CameraMode.VideoNote,
                        onResult = { item -> onRecorded(item, null) },
                        onRecordingChanged = { recordingActive = it },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                } else {
                    VoiceRecorder(
                        onRecorded = onRecorded,
                        onRecordingChanged = { recordingActive = it },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun CameraCapture(
    mode: CameraMode,
    onResult: (UploadItem) -> Unit,
    onRecordingChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var permissionsGranted by remember {
        mutableStateOf(
            hasPermission(context, Manifest.permission.CAMERA) &&
                (mode == CameraMode.Photo ||
                    hasPermission(context, Manifest.permission.RECORD_AUDIO)),
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        permissionsGranted = grants.values.all { it }
    }
    LaunchedEffect(mode) {
        val needed = buildList {
            add(Manifest.permission.CAMERA)
            if (mode != CameraMode.Photo) add(Manifest.permission.RECORD_AUDIO)
        }.filterNot { hasPermission(context, it) }
        if (needed.isEmpty()) {
            permissionsGranted = true
        } else {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }
    if (!permissionsGranted) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.dialog_mc_record_permission_needed),
                color = if (mode == CameraMode.VideoNote) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    Color.White
                },
                modifier = Modifier.padding(24.dp),
            )
        }
        return
    }

    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var error by remember { mutableStateOf<String?>(null) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var recordingCancelled by remember { mutableStateOf(false) }
    var startedAt by remember { mutableStateOf(0L) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    val imageCapture = remember { ImageCapture.Builder().build() }
    val scope = rememberCoroutineScope()
    val videoCapture = remember(mode) {
        val recorder = Recorder.Builder()
            .setQualitySelector(
                QualitySelector.from(
                    if (mode == CameraMode.VideoNote) Quality.SD else Quality.HD,
                ),
            )
            .build()
        VideoCapture.withOutput(recorder)
    }
    val previewView = remember(context) {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    DisposableEffect(lensFacing, mode, owner) {
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var disposed = false
        val preview = Preview.Builder().build().apply {
            surfaceProvider = previewView.surfaceProvider
        }
        future.addListener(
            {
                if (!disposed) {
                    runCatching {
                        provider = future.get()
                        provider?.unbindAll()
                        if (mode == CameraMode.Photo) {
                            provider?.bindToLifecycle(
                                owner,
                                CameraSelector.Builder().requireLensFacing(lensFacing).build(),
                                preview,
                                imageCapture,
                            )
                        } else {
                            provider?.bindToLifecycle(
                                owner,
                                CameraSelector.Builder().requireLensFacing(lensFacing).build(),
                                preview,
                                videoCapture,
                            )
                        }
                    }.onFailure { error = it.message }
                }
            },
            ContextCompat.getMainExecutor(context),
        )
        onDispose {
            disposed = true
            recordingCancelled = true
            recording?.stop()
            recording = null
            onRecordingChanged(false)
            if (mode == CameraMode.Photo) {
                provider?.unbind(preview, imageCapture)
            } else {
                provider?.unbind(preview, videoCapture)
            }
        }
    }
    LaunchedEffect(recording) {
        if (recording == null) {
            elapsedSeconds = 0
            return@LaunchedEffect
        }
        while (recording != null) {
            elapsedSeconds = ((System.currentTimeMillis() - startedAt) / 1000).toInt()
            if (mode == CameraMode.VideoNote && elapsedSeconds >= 60) {
                recording?.stop()
                break
            }
            delay(250)
        }
    }

    fun takePhoto() {
        val file = File(context.cacheDir, "attach-camera-${System.nanoTime()}.jpg")
        val options = ImageCapture.OutputFileOptions.Builder(file).build()
        imageCapture.takePicture(
            options,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.absolutePath, bounds)
                    onResult(
                        UploadItem(
                            path = file.absolutePath,
                            kind = "photo",
                            mimeType = "image/jpeg",
                            fileName = file.name,
                            width = bounds.outWidth.coerceAtLeast(0),
                            height = bounds.outHeight.coerceAtLeast(0),
                        ),
                    )
                }

                override fun onError(exception: ImageCaptureException) {
                    error = exception.message
                    file.delete()
                }
            },
        )
    }

    fun toggleRecording() {
        val active = recording
        if (active != null) {
            active.stop()
            return
        }
        val file = File(
            context.cacheDir,
            if (mode == CameraMode.VideoNote) {
                "attach-videonote-${System.nanoTime()}.mp4"
            } else {
                "attach-camera-${System.nanoTime()}.mp4"
            },
        )
        val pending = videoCapture.output.prepareRecording(
            context,
            FileOutputOptions.Builder(file).build(),
        )
        if (hasPermission(context, Manifest.permission.RECORD_AUDIO)) {
            pending.withAudioEnabled()
        }
        startedAt = System.currentTimeMillis()
        recordingCancelled = false
        onRecordingChanged(true)
        recording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            if (event is VideoRecordEvent.Finalize) {
                recording = null
                onRecordingChanged(false)
                if (recordingCancelled) {
                    file.delete()
                } else if (event.hasError()) {
                    error = context.getString(
                        R.string.dialog_mc_record_failed_detail,
                        event.error.toString(),
                    )
                    file.delete()
                } else if (!file.isFile) {
                    error = context.getString(R.string.dialog_mc_recorded_missing_failed)
                    file.delete()
                } else if (file.length() <= 0L) {
                    error = context.getString(R.string.dialog_mc_recorded_empty_failed)
                    file.delete()
                } else {
                    val (width, height, duration) = videoBounds(file)
                    val item = UploadItem(
                        path = file.absolutePath,
                        kind = if (mode == CameraMode.VideoNote) "video_note" else "video",
                        mimeType = "video/mp4",
                        fileName = file.name,
                        duration = duration,
                        width = width,
                        height = height,
                    )
                    if (mode == CameraMode.VideoNote && width > 0 && height > 0 && width != height) {
                        // Round messages are square; center-crop the real
                        // recording instead of sending a rectangular file
                        // with only the round attribute set.
                        scope.launch {
                            val edit = ItemEditState()
                            if (width > height) {
                                val inset = (1f - height.toFloat() / width) / 2f
                                edit.cropLeft = inset
                                edit.cropRight = inset
                            } else {
                                val inset = (1f - width.toFloat() / height) / 2f
                                edit.cropTop = inset
                                edit.cropBottom = inset
                            }
                            val squared = renderEditedItem(context, item, edit) {}
                            if (squared == null) {
                                error = context.getString(R.string.dialog_mc_editor_failed)
                                file.delete()
                            } else {
                                file.delete()
                                onResult(squared.copy(kind = "video_note"))
                            }
                        }
                    } else {
                        onResult(item)
                    }
                }
            }
        }
    }

    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .then(
                    if (mode == CameraMode.VideoNote) {
                        Modifier.padding(24.dp).clip(CircleShape)
                    } else {
                        Modifier
                    },
                ),
        ) {
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
            error?.let { message ->
                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                        .padding(12.dp),
                )
            }
            if (recording != null) {
                Text(
                    text = mediaDurationLabel(elapsedSeconds),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(16.dp),
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                        CameraSelector.LENS_FACING_FRONT
                    } else {
                        CameraSelector.LENS_FACING_BACK
                    }
                },
                enabled = recording == null,
            ) {
                Icon(
                    Icons.Outlined.Cameraswitch,
                    contentDescription = stringResource(R.string.dialog_mc_camera_switch),
                    tint = if (mode == CameraMode.VideoNote) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        Color.White
                    },
                )
            }
            Button(
                onClick = {
                    if (mode == CameraMode.Photo) takePhoto() else toggleRecording()
                },
                modifier = Modifier.size(72.dp),
                shape = CircleShape,
            ) {
                Icon(
                    imageVector = when {
                        recording != null -> Icons.Outlined.Stop
                        mode == CameraMode.Photo -> Icons.Outlined.PhotoCamera
                        else -> Icons.Outlined.Videocam
                    },
                    contentDescription = stringResource(
                        when {
                            recording != null -> R.string.dialog_mc_record_stop_send
                            mode == CameraMode.Photo -> R.string.dialog_attach_photo
                            mode == CameraMode.VideoNote -> R.string.dialog_media_video_note
                            else -> R.string.dialog_attach_video
                        },
                    ),
                )
            }
            Box(modifier = Modifier.size(48.dp))
        }
    }
}

@Composable
private fun VoiceRecorder(
    onRecorded: (UploadItem, ByteArray?) -> Unit,
    onRecordingChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var permissionGranted by remember {
        mutableStateOf(hasPermission(context, Manifest.permission.RECORD_AUDIO))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> permissionGranted = granted }
    LaunchedEffect(Unit) {
        if (!permissionGranted) {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var file by remember { mutableStateOf<File?>(null) }
    var startedAt by remember { mutableStateOf(0L) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var amplitude by remember { mutableIntStateOf(0) }
    val amplitudeSamples = remember { mutableListOf<Int>() }
    var error by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
            recorder = null
            onRecordingChanged(false)
        }
    }
    LaunchedEffect(recorder) {
        if (recorder == null) {
            elapsedSeconds = 0
            amplitude = 0
            return@LaunchedEffect
        }
        while (recorder != null) {
            elapsedSeconds = ((System.currentTimeMillis() - startedAt) / 1000).toInt()
            amplitude = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
            amplitudeSamples += amplitude
            delay(120)
        }
    }
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.dialog_media_voice),
            style = MaterialTheme.typography.titleLarge,
        )
        Box(
            modifier = Modifier
                .padding(vertical = 24.dp)
                .size(96.dp)
                .clip(CircleShape)
                .background(
                    if (recorder != null) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.Mic,
                contentDescription = stringResource(R.string.dialog_mc_record_voice),
                modifier = Modifier.size(40.dp),
            )
        }
        if (recorder != null) {
            Text(
                text = mediaDurationLabel(elapsedSeconds),
                style = MaterialTheme.typography.headlineMedium,
            )
            LinearAmplitude(amplitude)
        }
        error?.let { message ->
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        if (!permissionGranted) {
            Text(
                text = stringResource(R.string.dialog_mc_record_permission_needed),
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (recorder == null) {
                Button(
                    onClick = {
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                            error = context.getString(
                                R.string.dialog_mc_record_unsupported_codec,
                            )
                            return@Button
                        }
                        val out = File(
                            context.cacheDir,
                            "attach-voice-${System.nanoTime()}.ogg",
                        )
                        runCatching {
                            val created = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                MediaRecorder(context)
                            } else {
                                @Suppress("DEPRECATION")
                                MediaRecorder()
                            }
                            created.apply {
                                setAudioSource(MediaRecorder.AudioSource.MIC)
                                setOutputFormat(MediaRecorder.OutputFormat.OGG)
                                setAudioEncoder(MediaRecorder.AudioEncoder.OPUS)
                                setAudioSamplingRate(48000)
                                setAudioEncodingBitRate(32000)
                                setOutputFile(out.absolutePath)
                                prepare()
                                start()
                            }
                            file = out
                            amplitudeSamples.clear()
                            startedAt = System.currentTimeMillis()
                            recorder = created
                            onRecordingChanged(true)
                            error = null
                        }.onFailure {
                            error = it.message
                            out.delete()
                        }
                    },
                    enabled = permissionGranted,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.dialog_mc_record_start))
                }
            } else {
                Button(
                    onClick = {
                        val active = recorder
                        val out = file
                        recorder = null
                        onRecordingChanged(false)
                        val duration = elapsedSeconds.coerceAtLeast(1)
                        runCatching { active?.stop() }
                        runCatching { active?.release() }
                        if (out != null && out.isFile && out.length() > 0L) {
                            onRecorded(
                                UploadItem(
                                    path = out.absolutePath,
                                    kind = "voice",
                                    mimeType = "audio/ogg",
                                    fileName = out.name,
                                    duration = duration,
                                ),
                                packVoiceWaveform(amplitudeSamples),
                            )
                        } else if (out == null || !out.isFile) {
                            error = context.getString(
                                R.string.dialog_mc_recorded_missing_failed,
                            )
                            out?.delete()
                        } else {
                            error = context.getString(
                                R.string.dialog_mc_recorded_empty_failed,
                            )
                            out.delete()
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.dialog_mc_record_stop_send))
                }
                Button(
                    onClick = {
                        val active = recorder
                        recorder = null
                        onRecordingChanged(false)
                        runCatching { active?.stop() }
                        runCatching { active?.release() }
                        file?.delete()
                        file = null
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.dialog_mc_record_cancel))
                }
            }
        }
    }
}

@Composable
private fun LinearAmplitude(amplitude: Int) {
    val fraction = (amplitude / 32767f).coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .height(8.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(8.dp)
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

private fun videoBounds(file: File): Triple<Int, Int, Int> {
    val retriever = MediaMetadataRetriever()
    val result = runCatching {
        retriever.setDataSource(file.absolutePath)
        val width = retriever
            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            ?.toIntOrNull() ?: 0
        val height = retriever
            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            ?.toIntOrNull() ?: 0
        val durationMs = retriever
            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull() ?: 0L
        Triple(width, height, ((durationMs + 500) / 1000).toInt())
    }.getOrDefault(Triple(0, 0, 0))
    runCatching { retriever.release() }
    return result
}

/**
 * Pack real microphone amplitude samples into Telegram's 100-sample, 5-bit
 * little-endian voice waveform. Samples are resampled by nearest bucket and
 * normalized to the loudest sample; silence stays a flat waveform.
 */
internal fun packVoiceWaveform(samples: List<Int>): ByteArray {
    val count = 100
    val peak = samples.maxOrNull()?.coerceAtLeast(1) ?: 1
    val levels = IntArray(count) { index ->
        val sample = if (samples.isEmpty()) {
            0
        } else {
            val start = index * samples.size / count
            val end = ((index + 1) * samples.size / count).coerceAtLeast(start + 1)
            samples.subList(start, end.coerceAtMost(samples.size)).maxOrNull() ?: 0
        }
        ((sample.toFloat() / peak) * 31f).toInt().coerceIn(0, 31)
    }
    val out = ByteArray((count * 5 + 7) / 8)
    levels.forEachIndexed { index, level ->
        val bitOffset = index * 5
        val byteIndex = bitOffset / 8
        val shift = bitOffset % 8
        out[byteIndex] = (out[byteIndex].toInt() or (level shl shift)).toByte()
        if (shift > 3 && byteIndex + 1 < out.size) {
            out[byteIndex + 1] =
                (out[byteIndex + 1].toInt() or (level shr (8 - shift))).toByte()
        }
    }
    return out
}
