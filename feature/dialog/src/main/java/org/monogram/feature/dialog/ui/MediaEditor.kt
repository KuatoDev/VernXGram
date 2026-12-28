package org.monogram.feature.dialog.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Crop
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.RgbMatrix
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.monogram.core.models.UploadItem
import org.monogram.feature.dialog.R
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.roundToInt

internal enum class EditorTool { Crop, Draw, Text, Sticker, Filter, Trim, Quality }

internal enum class EditorFilter { None, Mono, Sepia, Vivid, Cool, Warm, Invert }

internal data class DrawStroke(
    val points: List<Offset>,
    val color: Color,
    val widthFraction: Float,
)

internal data class TextOverlay(
    val text: String,
    val x: Float,
    val y: Float,
    val color: Color,
    val sizeFraction: Float,
)

internal data class StickerOverlay(
    val emoji: String,
    val x: Float,
    val y: Float,
    val sizeFraction: Float,
)

internal class ItemEditState {
    var cropLeft by mutableFloatStateOf(0f)
    var cropTop by mutableFloatStateOf(0f)
    var cropRight by mutableFloatStateOf(0f)
    var cropBottom by mutableFloatStateOf(0f)
    var filter by mutableStateOf(EditorFilter.None)
    var quality by mutableIntStateOf(0)
    val strokes = mutableStateListOf<DrawStroke>()
    val texts = mutableStateListOf<TextOverlay>()
    val stickers = mutableStateListOf<StickerOverlay>()
    var trimStart by mutableFloatStateOf(0f)
    var trimEnd by mutableFloatStateOf(1f)
}

private val drawColors = listOf(
    Color.White, Color.Black, Color.Red, Color(0xFFFF9800),
    Color.Yellow, Color.Green, Color(0xFF2196F3), Color(0xFF9C27B0),
)

private val stickerChoices = listOf(
    "😀", "😂", "❤️", "🔥", "👍", "🎉", "😎", "🤔", "👏", "🙏", "💯", "⭐",
)

@Composable
internal fun MediaEditorDialog(
    items: List<UploadItem>,
    onApply: (List<UploadItem>) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var index by remember { mutableIntStateOf(0) }
    val states = remember(items) { items.map { ItemEditState() } }
    var tool by remember { mutableStateOf(EditorTool.Crop) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(-1) }
    var error by remember { mutableStateOf<String?>(null) }
    val item = items[index]
    val state = states[index]
    val isVideo = item.kind == "video"

    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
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
                    IconButton(onClick = onDismiss, enabled = !busy) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.dialog_mc_close),
                        )
                    }
                    Text(
                        text = stringResource(R.string.dialog_mc_media_editor),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Button(
                        onClick = {
                            busy = true
                            error = null
                            scope.launch {
                                val edited = mutableListOf<UploadItem>()
                                var failed: String? = null
                                for ((i, original) in items.withIndex()) {
                                    val result = renderEditedItem(
                                        context,
                                        original,
                                        states[i],
                                    ) { percent -> progress = percent }
                                    if (result == null) {
                                        failed = context.getString(
                                            R.string.dialog_mc_editor_failed,
                                        )
                                        break
                                    }
                                    edited += result
                                }
                                busy = false
                                progress = -1
                                if (failed != null) {
                                    error = failed
                                } else {
                                    onApply(edited)
                                }
                            }
                        },
                        enabled = !busy,
                    ) {
                        Text(stringResource(R.string.dialog_mc_editor_apply))
                    }
                }
                if (items.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items.forEachIndexed { i, candidate ->
                            FilterChip(
                                selected = i == index,
                                onClick = { index = i },
                                label = {
                                    Text(
                                        stringResource(
                                            if (candidate.kind == "video") {
                                                R.string.dialog_media_video
                                            } else {
                                                R.string.dialog_media_photo
                                            },
                                        ) + " ${i + 1}",
                                    )
                                },
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isVideo) {
                        VideoPreview(item = item, state = state, tool = tool)
                    } else {
                        PhotoPreview(item = item, state = state, tool = tool)
                    }
                    if (busy) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CircularProgressIndicator()
                            if (progress in 0..100) {
                                Text(
                                    text = stringResource(
                                        R.string.dialog_mc_upload_progress,
                                        progress,
                                    ),
                                    color = Color.White,
                                )
                                LinearProgressIndicator(
                                    progress = { progress / 100f },
                                    modifier = Modifier.fillMaxWidth(0.6f),
                                )
                            }
                        }
                    }
                }
                error?.let { message ->
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val tools = buildList {
                        add(EditorTool.Crop to R.string.dialog_mc_editor_crop)
                        add(EditorTool.Draw to R.string.dialog_mc_editor_draw)
                        add(EditorTool.Text to R.string.dialog_mc_editor_text)
                        add(EditorTool.Sticker to R.string.dialog_mc_editor_sticker)
                        add(EditorTool.Filter to R.string.dialog_mc_editor_filter)
                        if (isVideo) add(EditorTool.Trim to R.string.dialog_mc_editor_trim)
                        add(EditorTool.Quality to R.string.dialog_mc_editor_quality)
                    }
                    tools.forEach { (candidate, label) ->
                        FilterChip(
                            selected = tool == candidate,
                            onClick = { tool = candidate },
                            label = { Text(stringResource(label)) },
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 240.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    EditorToolPanel(item = item, state = state, tool = tool)
                }
            }
        }
    }
}

@Composable
private fun PhotoPreview(item: UploadItem, state: ItemEditState, tool: EditorTool) {
    val bitmap = remember(item.path) { decodePhotoBitmap(item.path, 1600) }
    if (bitmap == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.dialog_mc_editor_decode_failed),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(24.dp),
            )
        }
        return
    }
    var drawColor by remember { mutableStateOf(Color.Red) }
    var currentStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val boxWidth = maxWidth
        val boxHeight = maxHeight
        val imageAspect = bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1)
        val boxAspect = boxWidth.value / boxHeight.value.coerceAtLeast(1f)
        val fittedWidth = if (imageAspect > boxAspect) boxWidth else boxHeight * imageAspect
        val fittedHeight = if (imageAspect > boxAspect) boxWidth / imageAspect else boxHeight
        val fittedLeft = (boxWidth - fittedWidth) / 2
        val fittedTop = (boxHeight - fittedHeight) / 2
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = stringResource(R.string.dialog_media_photo),
            contentScale = ContentScale.Fit,
            colorFilter = filterColorFilter(state.filter),
            modifier = Modifier.fillMaxSize(),
        )
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(tool, drawColor) {
                    if (tool != EditorTool.Draw) return@pointerInput
                    detectDragGestures(
                        onDragStart = { offset ->
                            currentStroke = listOf(
                                Offset(
                                    ((offset.x - fittedLeft.toPx()) / fittedWidth.toPx())
                                        .coerceIn(0f, 1f),
                                    ((offset.y - fittedTop.toPx()) / fittedHeight.toPx())
                                        .coerceIn(0f, 1f),
                                ),
                            )
                        },
                        onDrag = { change, _ ->
                            currentStroke = currentStroke + Offset(
                                ((change.position.x - fittedLeft.toPx()) / fittedWidth.toPx())
                                    .coerceIn(0f, 1f),
                                ((change.position.y - fittedTop.toPx()) / fittedHeight.toPx())
                                    .coerceIn(0f, 1f),
                            )
                        },
                        onDragEnd = {
                            if (currentStroke.size > 1) {
                                state.strokes += DrawStroke(currentStroke, drawColor, 0.008f)
                            }
                            currentStroke = emptyList()
                        },
                    )
                },
        ) {
            // Crop frame
            val fittedLeftPx = fittedLeft.toPx()
            val fittedTopPx = fittedTop.toPx()
            val fittedWidthPx = fittedWidth.toPx()
            val fittedHeightPx = fittedHeight.toPx()
            val left = fittedLeftPx + state.cropLeft * fittedWidthPx
            val top = fittedTopPx + state.cropTop * fittedHeightPx
            val right = fittedLeftPx + fittedWidthPx * (1f - state.cropRight)
            val bottom = fittedTopPx + fittedHeightPx * (1f - state.cropBottom)
            drawRect(
                color = Color.White,
                topLeft = Offset(left, top),
                size = androidx.compose.ui.geometry.Size(right - left, bottom - top),
                style = Stroke(width = 2.dp.toPx()),
            )
            (state.strokes + listOfNotNull(
                currentStroke.takeIf { it.size > 1 }
                    ?.let { DrawStroke(it, drawColor, 0.008f) },
            )).forEach { stroke ->
                val path = Path()
                stroke.points.forEachIndexed { i, point ->
                    val x = fittedLeftPx + point.x * fittedWidthPx
                    val y = fittedTopPx + point.y * fittedHeightPx
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = stroke.color,
                    style = Stroke(
                        width = stroke.widthFraction * fittedWidthPx,
                        cap = StrokeCap.Round,
                    ),
                )
            }
        }
        state.texts.forEachIndexed { i, overlay ->
            Text(
                text = overlay.text,
                color = overlay.color,
                fontSize = (overlay.sizeFraction * fittedWidth.value).sp,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (fittedLeft.toPx() + overlay.x * fittedWidth.toPx()).roundToInt(),
                            (fittedTop.toPx() + overlay.y * fittedHeight.toPx()).roundToInt(),
                        )
                    }
                    .pointerInput(tool, i) {
                        if (tool != EditorTool.Text) return@pointerInput
                        detectDragGestures { change, drag ->
                            change.consume()
                            val current = state.texts[i]
                            state.texts[i] = current.copy(
                                x = (current.x + drag.x / fittedWidth.toPx()).coerceIn(0f, 1f),
                                y = (current.y + drag.y / fittedHeight.toPx()).coerceIn(0f, 1f),
                            )
                        }
                    },
            )
        }
        state.stickers.forEachIndexed { i, overlay ->
            Text(
                text = overlay.emoji,
                fontSize = (overlay.sizeFraction * fittedWidth.value).sp,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (fittedLeft.toPx() + overlay.x * fittedWidth.toPx()).roundToInt(),
                            (fittedTop.toPx() + overlay.y * fittedHeight.toPx()).roundToInt(),
                        )
                    }
                    .pointerInput(tool, i) {
                        if (tool != EditorTool.Sticker) return@pointerInput
                        detectDragGestures { change, drag ->
                            change.consume()
                            val current = state.stickers[i]
                            state.stickers[i] = current.copy(
                                x = (current.x + drag.x / fittedWidth.toPx()).coerceIn(0f, 1f),
                                y = (current.y + drag.y / fittedHeight.toPx()).coerceIn(0f, 1f),
                            )
                        }
                    },
            )
        }
        if (tool == EditorTool.Draw) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                drawColors.forEach { color ->
                    Box(
                        modifier = Modifier
                            .size(if (color == drawColor) 36.dp else 28.dp)
                            .background(color, androidx.compose.foundation.shape.CircleShape)
                            .clickable { drawColor = color },
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoPreview(item: UploadItem, state: ItemEditState, tool: EditorTool) {
    val context = LocalContext.current
    var playing by remember { mutableStateOf(false) }
    val view = remember(item.path) {
        VideoView(context).apply {
            setVideoURI(Uri.fromFile(File(item.path)))
            setOnCompletionListener { playing = false }
        }
    }
    DisposableEffect(view) {
        onDispose { view.stopPlayback() }
    }
    var drawColor by remember { mutableStateOf(Color.Red) }
    var currentStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val boxWidth = maxWidth
        val boxHeight = maxHeight
        val videoAspect = if (item.width > 0 && item.height > 0) {
            item.width.toFloat() / item.height
        } else {
            boxWidth.value / boxHeight.value.coerceAtLeast(1f)
        }
        val boxAspect = boxWidth.value / boxHeight.value.coerceAtLeast(1f)
        val fittedWidth = if (videoAspect > boxAspect) boxWidth else boxHeight * videoAspect
        val fittedHeight = if (videoAspect > boxAspect) boxWidth / videoAspect else boxHeight
        val fittedLeft = (boxWidth - fittedWidth) / 2
        val fittedTop = (boxHeight - fittedHeight) / 2
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(tool, drawColor) {
                    if (tool != EditorTool.Draw) return@pointerInput
                    detectDragGestures(
                        onDragStart = { offset ->
                            currentStroke = listOf(
                                Offset(
                                    ((offset.x - fittedLeft.toPx()) / fittedWidth.toPx())
                                        .coerceIn(0f, 1f),
                                    ((offset.y - fittedTop.toPx()) / fittedHeight.toPx())
                                        .coerceIn(0f, 1f),
                                ),
                            )
                        },
                        onDrag = { change, _ ->
                            currentStroke = currentStroke + Offset(
                                ((change.position.x - fittedLeft.toPx()) / fittedWidth.toPx())
                                    .coerceIn(0f, 1f),
                                ((change.position.y - fittedTop.toPx()) / fittedHeight.toPx())
                                    .coerceIn(0f, 1f),
                            )
                        },
                        onDragEnd = {
                            if (currentStroke.size > 1) {
                                state.strokes += DrawStroke(currentStroke, drawColor, 0.008f)
                            }
                            currentStroke = emptyList()
                        },
                    )
                },
        ) {
            val fittedLeftPx = fittedLeft.toPx()
            val fittedTopPx = fittedTop.toPx()
            val fittedWidthPx = fittedWidth.toPx()
            val fittedHeightPx = fittedHeight.toPx()
            drawRect(
                color = Color.White,
                topLeft = Offset(
                    fittedLeftPx + state.cropLeft * fittedWidthPx,
                    fittedTopPx + state.cropTop * fittedHeightPx,
                ),
                size = androidx.compose.ui.geometry.Size(
                    fittedWidthPx * (1f - state.cropLeft - state.cropRight),
                    fittedHeightPx * (1f - state.cropTop - state.cropBottom),
                ),
                style = Stroke(width = 2.dp.toPx()),
            )
            (state.strokes + listOfNotNull(
                currentStroke.takeIf { it.size > 1 }
                    ?.let { DrawStroke(it, drawColor, 0.008f) },
            )).forEach { stroke ->
                val path = Path()
                stroke.points.forEachIndexed { i, point ->
                    val x = fittedLeftPx + point.x * fittedWidthPx
                    val y = fittedTopPx + point.y * fittedHeightPx
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = stroke.color,
                    style = Stroke(
                        width = stroke.widthFraction * fittedWidthPx,
                        cap = StrokeCap.Round,
                    ),
                )
            }
        }
        state.texts.forEachIndexed { i, overlay ->
            Text(
                text = overlay.text,
                color = overlay.color,
                fontSize = (overlay.sizeFraction * fittedWidth.value).sp,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (fittedLeft.toPx() + overlay.x * fittedWidth.toPx()).roundToInt(),
                            (fittedTop.toPx() + overlay.y * fittedHeight.toPx()).roundToInt(),
                        )
                    }
                    .pointerInput(tool, i) {
                        if (tool != EditorTool.Text) return@pointerInput
                        detectDragGestures { change, drag ->
                            change.consume()
                            val current = state.texts[i]
                            state.texts[i] = current.copy(
                                x = (current.x + drag.x / fittedWidth.toPx()).coerceIn(0f, 1f),
                                y = (current.y + drag.y / fittedHeight.toPx()).coerceIn(0f, 1f),
                            )
                        }
                    },
            )
        }
        state.stickers.forEachIndexed { i, overlay ->
            Text(
                text = overlay.emoji,
                fontSize = (overlay.sizeFraction * fittedWidth.value).sp,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (fittedLeft.toPx() + overlay.x * fittedWidth.toPx()).roundToInt(),
                            (fittedTop.toPx() + overlay.y * fittedHeight.toPx()).roundToInt(),
                        )
                    }
                    .pointerInput(tool, i) {
                        if (tool != EditorTool.Sticker) return@pointerInput
                        detectDragGestures { change, drag ->
                            change.consume()
                            val current = state.stickers[i]
                            state.stickers[i] = current.copy(
                                x = (current.x + drag.x / fittedWidth.toPx()).coerceIn(0f, 1f),
                                y = (current.y + drag.y / fittedHeight.toPx()).coerceIn(0f, 1f),
                            )
                        }
                    },
            )
        }
        if (tool == EditorTool.Draw) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 64.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                drawColors.forEach { color ->
                    Box(
                        modifier = Modifier
                            .size(if (color == drawColor) 36.dp else 28.dp)
                            .background(color, androidx.compose.foundation.shape.CircleShape)
                            .clickable { drawColor = color },
                    )
                }
            }
        }
        OutlinedButton(
            onClick = {
                if (playing) {
                    view.pause()
                    playing = false
                } else {
                    val duration = view.duration.coerceAtLeast(0)
                    view.seekTo((state.trimStart * duration).toInt())
                    view.start()
                    playing = true
                }
            },
            modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
        ) {
            Text(
                stringResource(
                    if (playing) {
                        R.string.dialog_mc_editor_pause
                    } else {
                        R.string.dialog_mc_editor_play
                    },
                ),
            )
        }
    }
}

@Composable
private fun EditorToolPanel(item: UploadItem, state: ItemEditState, tool: EditorTool) {
    val isVideo = item.kind == "video"
    when (tool) {
        EditorTool.Crop -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val aspects = listOf(
                    R.string.dialog_mc_editor_crop_free to null,
                    R.string.dialog_mc_editor_crop_square to 1f,
                    R.string.dialog_mc_editor_crop_4_3 to 4f / 3f,
                    R.string.dialog_mc_editor_crop_3_4 to 3f / 4f,
                    R.string.dialog_mc_editor_crop_16_9 to 16f / 9f,
                )
                aspects.forEach { (label, aspect) ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            if (aspect == null) {
                                state.cropLeft = 0f
                                state.cropTop = 0f
                                state.cropRight = 0f
                                state.cropBottom = 0f
                            } else {
                                val sourceAspect = if (item.height > 0) {
                                    item.width.toFloat() / item.height
                                } else {
                                    1f
                                }
                                if (sourceAspect > aspect) {
                                    val inset = (1f - aspect / sourceAspect) / 2f
                                    state.cropLeft = inset
                                    state.cropRight = inset
                                    state.cropTop = 0f
                                    state.cropBottom = 0f
                                } else {
                                    val inset = (1f - sourceAspect / aspect) / 2f
                                    state.cropTop = inset
                                    state.cropBottom = inset
                                    state.cropLeft = 0f
                                    state.cropRight = 0f
                                }
                            }
                        },
                        label = { Text(stringResource(label)) },
                    )
                }
            }
            CropSlider(R.string.dialog_mc_editor_crop_left, state.cropLeft) {
                state.cropLeft = it.coerceAtMost(0.45f)
            }
            CropSlider(R.string.dialog_mc_editor_crop_top, state.cropTop) {
                state.cropTop = it.coerceAtMost(0.45f)
            }
            CropSlider(R.string.dialog_mc_editor_crop_right, state.cropRight) {
                state.cropRight = it.coerceAtMost(0.45f)
            }
            CropSlider(R.string.dialog_mc_editor_crop_bottom, state.cropBottom) {
                state.cropBottom = it.coerceAtMost(0.45f)
            }
        }

        EditorTool.Draw -> Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.dialog_mc_editor_draw_hint),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = { if (state.strokes.isNotEmpty()) state.strokes.removeAt(state.strokes.lastIndex) },
                enabled = state.strokes.isNotEmpty(),
            ) {
                Text(stringResource(R.string.dialog_mc_editor_undo))
            }
            OutlinedButton(
                onClick = { state.strokes.clear() },
                enabled = state.strokes.isNotEmpty(),
            ) {
                Text(stringResource(R.string.dialog_mc_editor_clear))
            }
        }

        EditorTool.Text -> {
            var draft by remember { mutableStateOf("") }
            var colorIndex by remember { mutableIntStateOf(0) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text(stringResource(R.string.dialog_mc_editor_text_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    drawColors.forEachIndexed { i, color ->
                        Box(
                            modifier = Modifier
                                .size(if (i == colorIndex) 36.dp else 28.dp)
                                .background(color, androidx.compose.foundation.shape.CircleShape)
                                .clickable { colorIndex = i },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = {
                            if (draft.isNotBlank()) {
                                state.texts += TextOverlay(
                                    draft, 0.3f, 0.45f, drawColors[colorIndex], 0.09f,
                                )
                                draft = ""
                            }
                        },
                        enabled = draft.isNotBlank(),
                    ) {
                        Text(stringResource(R.string.dialog_mc_editor_add_text))
                    }
                    OutlinedButton(
                        onClick = {
                            if (state.texts.isNotEmpty()) {
                                state.texts.removeAt(state.texts.lastIndex)
                            }
                        },
                        enabled = state.texts.isNotEmpty(),
                    ) {
                        Text(stringResource(R.string.dialog_mc_editor_undo))
                    }
                }
            }
        }

        EditorTool.Sticker -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.dialog_mc_editor_sticker_pack_failed),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                stickerChoices.forEach { emoji ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            state.stickers += StickerOverlay(emoji, 0.4f, 0.4f, 0.14f)
                        },
                        label = { Text(emoji, fontSize = 22.sp) },
                    )
                }
            }
            OutlinedButton(
                onClick = {
                    if (state.stickers.isNotEmpty()) {
                        state.stickers.removeAt(state.stickers.lastIndex)
                    }
                },
                enabled = state.stickers.isNotEmpty(),
            ) {
                Text(stringResource(R.string.dialog_mc_editor_undo))
            }
        }

        EditorTool.Filter -> Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val filters = listOf(
                EditorFilter.None to R.string.dialog_mc_editor_filter_none,
                EditorFilter.Mono to R.string.dialog_mc_editor_filter_mono,
                EditorFilter.Sepia to R.string.dialog_mc_editor_filter_sepia,
                EditorFilter.Vivid to R.string.dialog_mc_editor_filter_vivid,
                EditorFilter.Cool to R.string.dialog_mc_editor_filter_cool,
                EditorFilter.Warm to R.string.dialog_mc_editor_filter_warm,
                EditorFilter.Invert to R.string.dialog_mc_editor_filter_invert,
            )
            filters.forEach { (filter, label) ->
                FilterChip(
                    selected = state.filter == filter,
                    onClick = { state.filter = filter },
                    label = { Text(stringResource(label)) },
                )
            }
        }

        EditorTool.Trim -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val duration = item.duration.coerceAtLeast(1)
            Text(
                text = stringResource(
                    R.string.dialog_mc_editor_trim_range,
                    mediaDurationLabel((state.trimStart * duration).roundToInt()),
                    mediaDurationLabel((state.trimEnd * duration).roundToInt()),
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            RangeSlider(
                value = state.trimStart..state.trimEnd,
                onValueChange = { range ->
                    state.trimStart = range.start
                    state.trimEnd = max(range.endInclusive, range.start + 0.01f)
                },
                valueRange = 0f..1f,
            )
        }

        EditorTool.Quality -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val labels = listOf(
                    R.string.dialog_mc_editor_quality_original,
                    R.string.dialog_mc_editor_quality_high,
                    R.string.dialog_mc_editor_quality_medium,
                    R.string.dialog_mc_editor_quality_low,
                )
                labels.forEachIndexed { i, label ->
                    FilterChip(
                        selected = state.quality == i,
                        onClick = { state.quality = i },
                        label = { Text(stringResource(label)) },
                    )
                }
            }
            if (!isVideo) {
                Text(
                    text = stringResource(R.string.dialog_mc_editor_quality_photo_limit),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CropSlider(labelRes: Int, value: Float, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.size(width = 72.dp, height = 24.dp),
        )
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = 0f..0.45f,
            modifier = Modifier.weight(1f),
        )
    }
}


/** Decode a photo honoring EXIF orientation (rotation and flips). */
internal fun decodePhotoBitmap(path: String, maxSide: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val sample = max(1, max(bounds.outWidth, bounds.outHeight) / maxSide)
    val decoded = BitmapFactory.decodeFile(
        path,
        BitmapFactory.Options().apply { inSampleSize = sample },
    ) ?: return null
    val orientation = runCatching {
        ExifInterface(path).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
        )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(270f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        else -> return decoded
    }
    Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
}.getOrNull()

internal fun filterMatrix(filter: EditorFilter): ColorMatrix = when (filter) {
    EditorFilter.None -> ColorMatrix()
    EditorFilter.Mono -> ColorMatrix().apply { setSaturation(0f) }
    EditorFilter.Sepia -> ColorMatrix(
        floatArrayOf(
            0.393f, 0.769f, 0.189f, 0f, 0f,
            0.349f, 0.686f, 0.168f, 0f, 0f,
            0.272f, 0.534f, 0.131f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )

    EditorFilter.Vivid -> ColorMatrix().apply { setSaturation(1.6f) }
    EditorFilter.Cool -> ColorMatrix(
        floatArrayOf(
            0.9f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1.2f, 0f, 10f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )

    EditorFilter.Warm -> ColorMatrix(
        floatArrayOf(
            1.2f, 0f, 0f, 0f, 10f,
            0f, 1.05f, 0f, 0f, 0f,
            0f, 0f, 0.85f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )

    EditorFilter.Invert -> ColorMatrix(
        floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
}

private fun filterColorFilter(filter: EditorFilter): ColorFilter? =
    if (filter == EditorFilter.None) {
        null
    } else {
        ColorFilter.colorMatrix(
            androidx.compose.ui.graphics.ColorMatrix(filterMatrix(filter).array),
        )
    }


/** Same color matrix as the photo editor, as a Media3 RgbMatrix (column-major). */
internal fun videoFilterMatrix(filter: EditorFilter): RgbMatrix {
    val source = filterMatrix(filter).array
    val matrix = FloatArray(16)
    for (row in 0..2) {
        for (col in 0..2) {
            matrix[col * 4 + row] = source[row * 5 + col]
        }
        matrix[12 + row] = source[row * 5 + 4] / 255f
    }
    matrix[15] = 1f
    return object : RgbMatrix {
        override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray =
            matrix.copyOf()
    }
}

internal suspend fun renderEditedItem(
    context: android.content.Context,
    item: UploadItem,
    state: ItemEditState,
    onProgress: (Int) -> Unit,
): UploadItem? = if (
    state.quality == 0 && state.filter == EditorFilter.None &&
    state.cropLeft == 0f && state.cropTop == 0f &&
    state.cropRight == 0f && state.cropBottom == 0f &&
    state.strokes.isEmpty() && state.texts.isEmpty() && state.stickers.isEmpty() &&
    state.trimStart == 0f && state.trimEnd == 1f
) {
    // Original quality with no edits: keep the source file untouched.
    item
} else if (item.kind == "video") {
    renderEditedVideo(context, item, state, onProgress)
} else {
    withContext(Dispatchers.IO) { renderEditedPhoto(context, item, state) }
}

private fun renderEditedPhoto(
    context: android.content.Context,
    item: UploadItem,
    state: ItemEditState,
): UploadItem? = runCatching {
    val source = decodePhotoBitmap(item.path, 4096) ?: return null
    val left = (state.cropLeft * source.width).roundToInt()
    val top = (state.cropTop * source.height).roundToInt()
    val width = (source.width * (1f - state.cropLeft - state.cropRight)).roundToInt()
        .coerceAtLeast(1)
    val height = (source.height * (1f - state.cropTop - state.cropBottom)).roundToInt()
        .coerceAtLeast(1)
    val cropped = Bitmap.createBitmap(source, left, top, width, height)
    val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        if (state.filter != EditorFilter.None) {
            colorFilter = ColorMatrixColorFilter(filterMatrix(state.filter))
        }
    }
    canvas.drawBitmap(cropped, 0f, 0f, paint)
    drawOverlays(canvas, width, height, state, left.toFloat(), top.toFloat(), source.width, source.height)
    val (maxSide, jpegQuality) = when (state.quality) {
        0 -> 4096 to 95
        1 -> 2560 to 92
        2 -> 1600 to 82
        else -> 960 to 70
    }
    val scaled = scaleBitmapToMaxSide(output, maxSide)
    val file = File(context.cacheDir, "attach-edited-${System.nanoTime()}.jpg")
    file.outputStream().use { stream ->
        check(scaled.compress(Bitmap.CompressFormat.JPEG, jpegQuality, stream))
    }
    if (!file.isFile || file.length() <= 0L) {
        file.delete()
        return null
    }
    item.copy(
        path = file.absolutePath,
        mimeType = "image/jpeg",
        width = scaled.width,
        height = scaled.height,
    )
}.getOrNull()

private fun drawOverlays(
    canvas: Canvas,
    width: Int,
    height: Int,
    state: ItemEditState,
    cropLeftPx: Float = 0f,
    cropTopPx: Float = 0f,
    sourceWidth: Int = width,
    sourceHeight: Int = height,
) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    state.strokes.forEach { stroke ->
        paint.color = android.graphics.Color.argb(
            (stroke.color.alpha * 255).toInt(),
            (stroke.color.red * 255).toInt(),
            (stroke.color.green * 255).toInt(),
            (stroke.color.blue * 255).toInt(),
        )
        paint.strokeWidth = stroke.widthFraction * sourceWidth
        val path = android.graphics.Path()
        stroke.points.forEachIndexed { i, point ->
            val x = point.x * sourceWidth - cropLeftPx
            val y = point.y * sourceHeight - cropTopPx
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        canvas.drawPath(path, paint)
    }
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
    }
    state.texts.forEach { overlay ->
        textPaint.color = android.graphics.Color.argb(
            (overlay.color.alpha * 255).toInt(),
            (overlay.color.red * 255).toInt(),
            (overlay.color.green * 255).toInt(),
            (overlay.color.blue * 255).toInt(),
        )
        textPaint.textSize = overlay.sizeFraction * sourceWidth
        canvas.drawText(
            overlay.text,
            overlay.x * sourceWidth - cropLeftPx,
            overlay.y * sourceHeight - cropTopPx + textPaint.textSize,
            textPaint,
        )
    }
    state.stickers.forEach { overlay ->
        textPaint.color = android.graphics.Color.BLACK
        textPaint.textSize = overlay.sizeFraction * sourceWidth
        canvas.drawText(
            overlay.emoji,
            overlay.x * sourceWidth - cropLeftPx,
            overlay.y * sourceHeight - cropTopPx + textPaint.textSize,
            textPaint,
        )
    }
}

private suspend fun renderEditedVideo(
    context: android.content.Context,
    item: UploadItem,
    state: ItemEditState,
    onProgress: (Int) -> Unit,
): UploadItem? {
    val info = withContext(Dispatchers.IO) { readVideoInfo(File(item.path)) } ?: return null
    val durationMs = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        val value = runCatching {
            retriever.setDataSource(item.path)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
        }.getOrDefault(0L)
        runCatching { retriever.release() }
        value
    }
    if (durationMs <= 0L) return null
    val cropWidth = (info.width * (1f - state.cropLeft - state.cropRight)).roundToInt()
        .coerceAtLeast(16)
    val cropHeight = (info.height * (1f - state.cropTop - state.cropBottom)).roundToInt()
        .coerceAtLeast(16)
    val (maxHeight, bitrate) = when (state.quality) {
        0 -> Int.MAX_VALUE to max(info.bitrate, 8_000_000)
        1 -> 1080 to 6_000_000
        2 -> 720 to 3_000_000
        else -> 480 to 1_500_000
    }
    val scale = if (cropHeight > maxHeight) maxHeight.toFloat() / cropHeight else 1f
    val outWidth = ((cropWidth * scale).roundToInt() / 2 * 2).coerceAtLeast(16)
    val outHeight = ((cropHeight * scale).roundToInt() / 2 * 2).coerceAtLeast(16)
    val destination = File(context.cacheDir, "attach-edited-${System.nanoTime()}.mp4")
    val overlayBitmap = if (
        state.strokes.isNotEmpty() || state.texts.isNotEmpty() || state.stickers.isNotEmpty()
    ) {
        Bitmap.createBitmap(info.width, info.height, Bitmap.Config.ARGB_8888).also { bitmap ->
            drawOverlays(Canvas(bitmap), info.width, info.height, state)
        }
    } else {
        null
    }
    return withContext(Dispatchers.Main.immediate) {
        runCatching {
            val videoEffects = buildList {
                overlayBitmap?.let { bitmap ->
                    add(
                        OverlayEffect(
                            listOf(BitmapOverlay.createStaticBitmapOverlay(bitmap)),
                        ),
                    )
                }
                when (state.filter) {
                    EditorFilter.None -> Unit
                    EditorFilter.Mono -> add(RgbFilter.createGrayscaleFilter())
                    EditorFilter.Invert -> add(RgbFilter.createInvertedFilter())
                    else -> add(videoFilterMatrix(state.filter))
                }
                if (
                    state.cropLeft > 0f || state.cropRight > 0f ||
                    state.cropTop > 0f || state.cropBottom > 0f
                ) {
                    add(
                        Crop(
                            -1f + 2f * state.cropLeft,
                            1f - 2f * state.cropRight,
                            -1f + 2f * state.cropBottom,
                            1f - 2f * state.cropTop,
                        ),
                    )
                }
                add(
                    Presentation.createForWidthAndHeight(
                        outWidth,
                        outHeight,
                        Presentation.LAYOUT_SCALE_TO_FIT,
                    ),
                )
            }
            val mediaItem = MediaItem.Builder()
                .setUri(Uri.fromFile(File(item.path)))
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs((state.trimStart * durationMs).toLong())
                        .setEndPositionMs(
                            max(
                                (state.trimEnd * durationMs).toLong(),
                                (state.trimStart * durationMs).toLong() + 100,
                            ),
                        )
                        .build(),
                )
                .build()
            val edited = EditedMediaItem.Builder(mediaItem)
                .setEffects(Effects(emptyList(), videoEffects))
                .build()
            val encoderFactory = DefaultEncoderFactory.Builder(context.applicationContext)
                .setRequestedVideoEncoderSettings(
                    VideoEncoderSettings.Builder()
                        .setBitrate(bitrate)
                        .setiFrameIntervalSeconds(1f)
                        .build(),
                )
                .build()
            val transformer = Transformer.Builder(context.applicationContext)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setEncoderFactory(encoderFactory)
                .build()
            val progressJob = launch {
                val holder = ProgressHolder()
                while (true) {
                    val progressState = transformer.getProgress(holder)
                    if (progressState == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress(holder.progress)
                    }
                    delay(200)
                }
            }
            val failure = try {
                suspendCancellableCoroutine<Exception?> { continuation ->
                    transformer.addListener(object : Transformer.Listener {
                        override fun onCompleted(
                            composition: Composition,
                            result: ExportResult,
                        ) {
                            if (continuation.isActive) continuation.resume(null)
                        }

                        override fun onError(
                            composition: Composition,
                            result: ExportResult,
                            exception: ExportException,
                        ) {
                            if (continuation.isActive) continuation.resume(exception)
                        }
                    })
                    continuation.invokeOnCancellation { runCatching { transformer.cancel() } }
                    transformer.start(edited, destination.absolutePath)
                }
            } finally {
                progressJob.cancel()
            }
            if (failure != null || !destination.isFile || destination.length() <= 0L) {
                destination.delete()
                null
            } else {
                val trimmedDuration = (
                    (state.trimEnd - state.trimStart) * durationMs / 1000
                    ).roundToInt().coerceAtLeast(1)
                item.copy(
                    path = destination.absolutePath,
                    mimeType = "video/mp4",
                    duration = trimmedDuration,
                    width = outWidth,
                    height = outHeight,
                )
            }
        }.getOrElse {
            destination.delete()
            null
        }
    }
}
