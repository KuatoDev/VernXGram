package id.vern.xgram.feature.dialog.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import id.vern.xgram.core.ui.components.AppAlertDialog
import id.vern.xgram.core.ui.components.verticalFadingEdges
import id.vern.xgram.core.ui.components.verticalScrollWithFadingEdges
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import id.vern.xgram.core.models.UploadItem
import id.vern.xgram.core.ui.components.AppModalSheet
import id.vern.xgram.feature.dialog.DialogComponent
import id.vern.xgram.feature.dialog.DialogStore
import id.vern.xgram.feature.dialog.MediaCreationAction
import id.vern.xgram.feature.dialog.MediaCreationSurface
import id.vern.xgram.feature.dialog.R
import java.io.File
import kotlin.math.max

/**
 * Hosts every media-creation surface over the dialog: upload percent, Premium
 * effect picker, voice transcription, camera, recorder, sticker creation, and
 * the pre-send media editor. Surface selection lives in store state so attach
 * dock, send options, and the message menu can all open it.
 */
@Composable
internal fun MediaCreationHost(
    component: DialogComponent,
    state: DialogStore.State,
    composer: androidx.compose.runtime.MutableState<TextFieldValue>,
) {
    val creation = state.mediaCreation
    val close = { component.onMediaCreation(MediaCreationAction.Close) }
    var cameraAttachFull by remember { mutableStateOf(false) }
    var editorAttachFull by remember { mutableStateOf(false) }
    var editorResultMismatch by remember { mutableStateOf(false) }

    if (creation.uploadProgress.isNotEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            creation.uploadProgress.values
                .filter { it.randomId != creation.stickerUploadRandomId }
                .sortedBy { it.itemIndex }.forEach { event ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (event.itemCount > 1) {
                            stringResource(
                                R.string.dialog_mc_upload_progress_item,
                                event.itemIndex,
                                event.itemCount,
                                event.percent,
                            )
                        } else {
                            stringResource(R.string.dialog_mc_upload_progress, event.percent)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LinearProgressIndicator(
                    progress = { event.percent / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    when (creation.surface) {
        MediaCreationSurface.None -> Unit
        MediaCreationSurface.Effects -> EffectPickerSheet(
            state = state,
            premium = component.premiumAvailable,
            onPick = { effectId ->
                component.onMediaCreation(
                    MediaCreationAction.SendWithEffect(composer.value.text, effectId),
                )
            },
            onRetry = { component.onMediaCreation(MediaCreationAction.LoadEffects) },
            onDismiss = close,
        )

        MediaCreationSurface.Transcription -> TranscriptionSheet(
            state = state,
            onDismiss = close,
        )

        MediaCreationSurface.Camera -> CameraSheet(
            onCaptured = { item ->
                close()
                if (state.pendingAttach.size >= 10) {
                    // Never overwrite staged attachments with a camera capture.
                    cameraAttachFull = true
                } else {
                    component.onAppendMedia(listOf(item))
                    component.onMediaCreation(
                        MediaCreationAction.Open(
                            MediaCreationSurface.MediaEditor,
                            editorItems = listOf(item),
                        ),
                    )
                }
            },
            onDismiss = close,
        )

        MediaCreationSurface.Recorder -> RecorderSheet(
            onRecorded = { item, waveform ->
                component.onMediaCreation(MediaCreationAction.SendRecorded(item, waveform))
            },
            onDismiss = close,
        )

        MediaCreationSurface.StickerCreate -> StickerCreateSheet(
            state = state,
            onCreate = { title, shortName, path, mime, emoji, emojis ->
                component.onMediaCreation(
                    MediaCreationAction.CreateStickerSet(
                        title, shortName, path, mime, emoji, emojis,
                    ),
                )
            },
            onAdd = { shortName, path, mime, emoji, emojis ->
                component.onMediaCreation(
                    MediaCreationAction.AddStickerToSet(
                        0L, 0L, shortName, path, mime, emoji, emojis,
                    ),
                )
            },
            onDismiss = close,
        )

        MediaCreationSurface.MediaEditor -> {
            val items = creation.editorItems.ifEmpty {
                state.pendingAttach.filter { it.kind == "photo" || it.kind == "video" }
            }
            if (items.isEmpty()) {
                AppAlertDialog(
                    onDismissRequest = close,
                    title = { Text(stringResource(R.string.dialog_mc_failed)) },
                    text = { Text(stringResource(R.string.dialog_mc_editor_empty_failed)) },
                    confirmButton = {
                        TextButton(onClick = close) {
                            Text(stringResource(android.R.string.ok))
                        }
                    },
                )
            } else {
                MediaEditorDialog(
                    items = items,
                    onApply = { edited ->
                        if (edited.size != items.size) {
                            editorResultMismatch = true
                            return@MediaEditorDialog
                        }
                        // Replace by source path only: editing a camera item
                        // must not shift or overwrite other staged media.
                        // A queue per path keeps duplicate staged paths in
                        // order instead of collapsing them into one edit.
                        val editedBySourcePath = mutableMapOf<String, ArrayDeque<UploadItem>>()
                        items.zip(edited).forEach { (original, result) ->
                            editedBySourcePath.getOrPut(original.path) { ArrayDeque() }
                                .addLast(result)
                        }
                        val replaced = state.pendingAttach.map { original ->
                            editedBySourcePath[original.path]?.removeFirstOrNull() ?: original
                        }
                        val missing = editedBySourcePath.values.flatMap { it }
                        val combined = replaced + missing
                        if (combined.size > 10) {
                            // Never silently drop edited media past the
                            // 10-attachment album limit.
                            editorAttachFull = true
                            return@MediaEditorDialog
                        }
                        component.onAttachMedia(combined)
                        close()
                    },
                    onDismiss = close,
                )
            }
        }
    }

    if (cameraAttachFull) {
        AppAlertDialog(
            onDismissRequest = { cameraAttachFull = false },
            title = { Text(stringResource(R.string.dialog_mc_failed)) },
            text = { Text(stringResource(R.string.dialog_mc_camera_attach_full_failed)) },
            confirmButton = {
                TextButton(onClick = { cameraAttachFull = false }) {
                    Text(stringResource(android.R.string.ok))
                }
            },
        )
    }
    if (editorAttachFull) {
        AppAlertDialog(
            onDismissRequest = { editorAttachFull = false },
            title = { Text(stringResource(R.string.dialog_mc_failed)) },
            text = { Text(stringResource(R.string.dialog_mc_editor_attach_full_failed)) },
            confirmButton = {
                TextButton(onClick = { editorAttachFull = false }) {
                    Text(stringResource(android.R.string.ok))
                }
            },
        )
    }
    if (editorResultMismatch) {
        AppAlertDialog(
            onDismissRequest = { editorResultMismatch = false },
            title = { Text(stringResource(R.string.dialog_mc_failed)) },
            text = { Text(stringResource(R.string.dialog_mc_editor_result_mismatch_failed)) },
            confirmButton = {
                TextButton(onClick = { editorResultMismatch = false }) {
                    Text(stringResource(android.R.string.ok))
                }
            },
        )
    }
    creation.errorRes?.let { errorRes ->
        AppAlertDialog(
            onDismissRequest = { component.onMediaCreation(MediaCreationAction.ClearError) },
            title = { Text(stringResource(R.string.dialog_mc_failed)) },
            text = {
                Text(
                    stringResource(
                        errorRes,
                        *creation.errorArgs.toTypedArray(),
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { component.onMediaCreation(MediaCreationAction.ClearError) },
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            },
        )
    }
    creation.createdStickerSet?.let { created ->
        AppAlertDialog(
            onDismissRequest = { component.onMediaCreation(MediaCreationAction.ClearError) },
            title = { Text(stringResource(R.string.dialog_mc_sticker_create)) },
            text = {
                Text(
                    stringResource(
                        R.string.dialog_mc_sticker_created,
                        created.title,
                        created.shortName,
                        created.count,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { component.onMediaCreation(MediaCreationAction.ClearError) },
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            },
        )
    }
    creation.error?.let { error ->
        AppAlertDialog(
            onDismissRequest = { component.onMediaCreation(MediaCreationAction.ClearError) },
            title = { Text(stringResource(R.string.dialog_mc_failed)) },
            text = { Text(error.message) },
            confirmButton = {
                TextButton(
                    onClick = { component.onMediaCreation(MediaCreationAction.ClearError) },
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EffectPickerSheet(
    state: DialogStore.State,
    premium: Boolean,
    onPick: (Long) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val creation = state.mediaCreation
    AppModalSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.dialog_mc_effects_title),
                style = MaterialTheme.typography.titleLarge,
            )
            when {
                creation.effectsLoading -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }

                creation.effectsError != null -> {
                    Text(
                        text = creation.effectsError.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.dialog_mc_retry))
                    }
                }

                creation.effects.isEmpty() -> Text(
                    text = stringResource(R.string.dialog_mc_effects_empty),
                    style = MaterialTheme.typography.bodyMedium,
                )

                else -> {
                    val gridState = rememberLazyGridState()
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        state = gridState,
                        modifier = Modifier.heightIn(max = 360.dp).verticalFadingEdges(gridState),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(creation.effects, key = { it.id }) { effect ->
                            val locked = effect.premiumRequired && !premium
                            Column(
                                modifier = Modifier
                                    .clickable(enabled = !locked) { onPick(effect.id) }
                                    .padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = effect.emoticon,
                                    style = MaterialTheme.typography.headlineMedium,
                                )
                                if (locked) {
                                    Text(
                                        text = stringResource(
                                            R.string.dialog_mc_effects_premium_required,
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TranscriptionSheet(
    state: DialogStore.State,
    onDismiss: () -> Unit,
) {
    val creation = state.mediaCreation
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    AppModalSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScrollWithFadingEdges()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.dialog_mc_transcription_title),
                style = MaterialTheme.typography.titleLarge,
            )
            when {
                creation.transcriptionErrorRes != null -> Text(
                    text = if (creation.transcriptionErrorDetail != null) {
                        stringResource(
                            creation.transcriptionErrorRes!!,
                            creation.transcriptionErrorDetail,
                        )
                    } else {
                        stringResource(creation.transcriptionErrorRes!!)
                    },
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )

                creation.transcriptionError != null -> Text(
                    text = creation.transcriptionError.message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )

                creation.transcriptionLoading && creation.transcription?.text.isNullOrBlank() ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        Text(stringResource(R.string.dialog_mc_transcription_pending))
                    }

                else -> {
                    val text = creation.transcription?.text.orEmpty()
                    if (text.isBlank()) {
                        Text(
                            text = stringResource(
                                R.string.dialog_mc_transcription_empty_failed,
                            ),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        Text(text = text, style = MaterialTheme.typography.bodyLarge)
                    }
                    creation.transcription?.trialRemains?.let { remains ->
                        Text(
                            text = stringResource(
                                R.string.dialog_mc_transcription_trial,
                                remains,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (text.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    clipboard.setClipEntry(
                                        androidx.compose.ui.platform.ClipEntry(
                                            android.content.ClipData.newPlainText(
                                                "transcription",
                                                text,
                                            ),
                                        ),
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.dialog_copy))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StickerCreateSheet(
    state: DialogStore.State,
    onCreate: (String, String, String, String, String, Boolean) -> Unit,
    onAdd: (String, String, String, String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val creation = state.mediaCreation
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var shortName by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("🙂") }
    var emojis by remember { mutableStateOf(false) }
    var addExisting by remember { mutableStateOf(false) }
    var sourceUri by remember { mutableStateOf<Uri?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var localError by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        sourceUri = uri
        preview = null
        localError = null
        if (uri != null) {
            scope.launch {
                val decoded = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            BitmapFactory.decodeStream(input)
                        }
                    }.getOrNull()
                }
                preview = decoded
                if (decoded == null) {
                    localError = context.getString(R.string.dialog_mc_editor_decode_failed)
                }
            }
        }
    }
    val shortNameValid = shortName.matches(Regex("[A-Za-z][A-Za-z0-9_]{4,63}"))
    AppModalSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScrollWithFadingEdges()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.dialog_mc_sticker_create),
                style = MaterialTheme.typography.titleLarge,
            )
            preview?.let { bitmap ->
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = stringResource(R.string.dialog_mc_sticker_pick_photo),
                    modifier = Modifier
                        .size(160.dp)
                        .align(Alignment.CenterHorizontally),
                )
            }
            OutlinedButton(
                onClick = {
                    picker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.dialog_mc_sticker_pick_photo))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = !addExisting,
                    onClick = { addExisting = false },
                    label = { Text(stringResource(R.string.dialog_mc_sticker_create)) },
                )
                FilterChip(
                    selected = addExisting,
                    onClick = { addExisting = true },
                    label = { Text(stringResource(R.string.dialog_mc_sticker_add_existing)) },
                )
            }
            if (!addExisting) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.dialog_mc_sticker_title_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(
                        if (addExisting) {
                            R.string.dialog_mc_sticker_existing_custom_emoji
                        } else {
                            R.string.dialog_mc_sticker_custom_emoji_pack
                        },
                    ),
                )
                Switch(checked = emojis, onCheckedChange = { emojis = it })
            }
            OutlinedTextField(
                value = shortName,
                onValueChange = { shortName = it.trim() },
                label = { Text(stringResource(R.string.dialog_mc_sticker_short_name_hint)) },
                singleLine = true,
                isError = shortName.isNotEmpty() && !shortNameValid,
                supportingText = {
                    if (shortName.isNotEmpty() && !shortNameValid) {
                        Text(stringResource(R.string.dialog_mc_sticker_short_name_invalid))
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = emoji,
                onValueChange = { emoji = it },
                label = { Text(stringResource(R.string.dialog_mc_sticker_emoji_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            (localError ?: creation.stickerError?.message)?.let { error ->
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            creation.stickerUploadRandomId
                ?.let { creation.uploadProgress[it] }
                ?.let { event ->
                    Text(
                        text = stringResource(
                            R.string.dialog_mc_upload_progress,
                            event.percent,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LinearProgressIndicator(
                        progress = { event.percent / 100f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            Button(
                onClick = {
                    val uri = sourceUri ?: return@Button
                    scope.launch {
                        val rendered = withContext(Dispatchers.IO) {
                            renderStickerImage(context, uri, if (emojis) 100 else 512)
                        }
                        if (rendered == null) {
                            localError = context.getString(R.string.dialog_mc_editor_failed)
                            return@launch
                        }
                        localError = null
                        if (addExisting) {
                            onAdd(shortName, rendered.absolutePath, "image/png", emoji, emojis)
                        } else {
                            onCreate(
                                title,
                                shortName,
                                rendered.absolutePath,
                                "image/png",
                                emoji,
                                emojis,
                            )
                        }
                    }
                },
                enabled = !creation.stickerBusy && sourceUri != null && shortNameValid &&
                    emoji.isNotBlank() && (addExisting || title.isNotBlank()),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (creation.stickerBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp))
                } else {
                    Text(
                        stringResource(
                            if (addExisting) {
                                R.string.dialog_mc_sticker_add_existing
                            } else {
                                R.string.dialog_mc_sticker_create
                            },
                        ),
                    )
                }
            }
        }
    }
}

/** Center-crop to a square and scale to the sticker side (512, or 100 for custom emoji). */
internal fun renderStickerImage(
    context: android.content.Context,
    uri: Uri,
    side: Int,
): File? = runCatching {
    val source = context.contentResolver.openInputStream(uri)?.use { input ->
        BitmapFactory.decodeStream(input)
    } ?: return null
    val cropSide = minOf(source.width, source.height)
    val cropped = Bitmap.createBitmap(
        source,
        (source.width - cropSide) / 2,
        (source.height - cropSide) / 2,
        cropSide,
        cropSide,
    )
    val scaled = Bitmap.createScaledBitmap(cropped, side, side, true)
    val out = File(context.cacheDir, "attach-sticker-${System.nanoTime()}.png")
    out.outputStream().use { stream ->
        check(scaled.compress(Bitmap.CompressFormat.PNG, 100, stream))
    }
    out.takeIf { it.isFile && it.length() > 0L }
}.getOrNull()

internal fun scaleBitmapToMaxSide(source: Bitmap, maxSide: Int): Bitmap {
    val longest = max(source.width, source.height)
    if (longest <= maxSide) return source
    val scale = maxSide.toFloat() / longest
    return Bitmap.createScaledBitmap(
        source,
        (source.width * scale).toInt().coerceAtLeast(1),
        (source.height * scale).toInt().coerceAtLeast(1),
        true,
    )
}
