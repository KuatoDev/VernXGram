package id.vern.zetagram.feature.dialog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import coil.request.ImageRequest
import id.vern.zetagram.core.ui.components.AppModalSheet
import id.vern.zetagram.core.ui.components.verticalFadingEdges
import id.vern.zetagram.core.ui.components.verticalScrollWithFadingEdges
import id.vern.zetagram.core.ui.renderWallpaper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.common.home.ChatHomeShortcut
import id.vern.zetagram.core.common.home.HomeShortcutChat
import id.vern.zetagram.core.models.Folder
import id.vern.zetagram.core.models.ForumIo
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.ReportReasonKind
import id.vern.zetagram.core.models.SavedTag
import id.vern.zetagram.core.models.SavedTagMessage
import id.vern.zetagram.core.models.peerAvatarCacheKey
import id.vern.zetagram.core.models.Wallpaper
import id.vern.zetagram.core.models.contains
import id.vern.zetagram.core.ui.R as CoreR
import id.vern.zetagram.core.ui.components.AppAlertDialog
import id.vern.zetagram.core.ui.components.PeerPickerRow
import id.vern.zetagram.core.ui.components.PeerPickerSheet
import id.vern.zetagram.feature.dialog.DialogComponent
import id.vern.zetagram.feature.dialog.DialogStore
import id.vern.zetagram.feature.dialog.R

internal enum class DialogOverflowAction {
    Block, Report, AutoDelete, Wallpaper, AddToFolder, Shortcut, LeaveDelete, SavedTags, SavedSublists
}

@Composable
internal fun DialogOverflowActionHost(
    action: DialogOverflowAction?,
    state: DialogStore.State,
    component: DialogComponent,
    onDismiss: () -> Unit,
) {
    when (action) {
        null -> Unit
        DialogOverflowAction.Block -> BlockActionDialog(state, component, onDismiss)
        DialogOverflowAction.Report -> ReportActionDialog(
            title = stringResource(R.string.dialog_report_title),
            onDismiss = onDismiss,
            onPick = { reason ->
                component.client.reportChat(state.chatId, reason)
            },
        )
        DialogOverflowAction.AutoDelete -> AutoDeleteDialog(state, component, onDismiss)
        DialogOverflowAction.Wallpaper -> ChatWallpaperDialog(state, component, onDismiss)
        DialogOverflowAction.AddToFolder -> AddToFolderDialog(state, component, onDismiss)
        DialogOverflowAction.Shortcut -> ShortcutAction(state, component, onDismiss)
        DialogOverflowAction.LeaveDelete -> LeaveDeleteDialog(state, component, onDismiss)
        DialogOverflowAction.SavedTags -> SavedTagsDialog(component, onDismiss)
        DialogOverflowAction.SavedSublists -> SavedSublistsSheet(component, onDismiss)
    }
}

@Composable
private fun ActionErrorText(error: String?) {
    if (error != null) {
        Spacer(Modifier.size(12.dp))
        Text(
            text = error,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun BlockActionDialog(
    state: DialogStore.State,
    component: DialogComponent,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val blocked = state.blockedByMe
    AppAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = {
            Text(
                stringResource(
                    if (blocked) R.string.dialog_unblock_title else R.string.dialog_block_title,
                    state.title,
                ),
            )
        },
        text = {
            Column {
                Text(
                    stringResource(
                        if (blocked) R.string.dialog_unblock_body else R.string.dialog_block_body,
                    ),
                )
                ActionErrorText(error)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        val result = if (blocked) {
                            component.client.unblockUser(state.chatId)
                        } else {
                            component.client.blockUser(state.chatId)
                        }
                        busy = false
                        when (result) {
                            is Outcome.Ok -> {
                                component.onBlockStateChanged(!blocked)
                                onDismiss()
                            }
                            is Outcome.Err -> error = result.message
                        }
                    }
                },
            ) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                }
                Text(
                    stringResource(
                        if (blocked) R.string.dialog_unblock_action else R.string.dialog_block_action,
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.dialog_action_cancel))
            }
        },
    )
}

@Composable
internal fun ReportActionDialog(
    title: String,
    onDismiss: () -> Unit,
    onPick: suspend (ReportReasonKind) -> Outcome<Unit>,
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var sent by remember { mutableStateOf(false) }
    val reasons = listOf(
        ReportReasonKind.Spam to R.string.dialog_report_spam,
        ReportReasonKind.Violence to R.string.dialog_report_violence,
        ReportReasonKind.Pornography to R.string.dialog_report_pornography,
        ReportReasonKind.ChildAbuse to R.string.dialog_report_child_abuse,
        ReportReasonKind.Copyright to R.string.dialog_report_copyright,
        ReportReasonKind.Fake to R.string.dialog_report_fake,
        ReportReasonKind.IllegalDrugs to R.string.dialog_report_illegal_drugs,
        ReportReasonKind.PersonalDetails to R.string.dialog_report_personal_details,
        ReportReasonKind.GeoIrrelevant to R.string.dialog_report_geo_irrelevant,
        ReportReasonKind.Other to R.string.dialog_report_other,
    )
    AppAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalScrollWithFadingEdges()) {
                if (sent) {
                    Text(stringResource(R.string.dialog_report_sent))
                } else {
                    var pickedIndex by remember { mutableStateOf(-1) }
                    val reasonLabels = reasons.map { stringResource(it.second) }
                    val notSelectedLabel = stringResource(R.string.dialog_choice_not_selected)
                    ChoiceDropdown(
                        selectedLabel = reasonLabels.getOrElse(pickedIndex) {
                            notSelectedLabel
                        },
                        options = reasonLabels,
                        selectedIndex = pickedIndex,
                        enabled = !busy,
                        onSelect = { index ->
                            pickedIndex = index
                            busy = true
                            error = null
                            scope.launch {
                                when (val result = onPick(reasons[index].first)) {
                                    is Outcome.Ok -> sent = true
                                    is Outcome.Err -> error = result.message
                                }
                                busy = false
                            }
                        },
                    )
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                }
                ActionErrorText(error)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.dialog_action_close))
            }
        },
    )
}

@Composable
private fun AutoDeleteDialog(
    state: DialogStore.State,
    component: DialogComponent,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var current by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit) {
        when (val result = component.client.getHistoryTtl(state.chatId)) {
            is Outcome.Ok -> current = result.value
            is Outcome.Err -> error = result.message
        }
    }
    val options = listOf(
        0 to R.string.dialog_auto_delete_off,
        86_400 to R.string.dialog_auto_delete_1day,
        604_800 to R.string.dialog_auto_delete_1week,
        2_592_000 to R.string.dialog_auto_delete_1month,
    )
    AppAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.dialog_auto_delete_title)) },
        text = {
            Column {
                Text(stringResource(R.string.dialog_auto_delete_body))
                Spacer(Modifier.size(8.dp))
                val loadedCurrent = current
                val customCurrentLabel = if (
                    loadedCurrent != null && options.none { it.first == loadedCurrent }
                ) {
                    val (labelRes, amount) = autoDeletePeriodLabel(loadedCurrent)
                    stringResource(labelRes, amount)
                } else {
                    null
                }
                val optionLabels = options.map { stringResource(it.second) } +
                    listOfNotNull(customCurrentLabel)
                val selectedIndex = when {
                    loadedCurrent == null -> -1
                    customCurrentLabel != null -> optionLabels.lastIndex
                    else -> options.indexOfFirst { it.first == loadedCurrent }
                }
                val placeholderLabel = stringResource(
                    if (error == null) {
                        R.string.dialog_choice_loading
                    } else {
                        R.string.dialog_choice_load_failed
                    },
                )
                ChoiceDropdown(
                    selectedLabel = optionLabels.getOrElse(selectedIndex) {
                        placeholderLabel
                    },
                    options = optionLabels,
                    selectedIndex = selectedIndex,
                    enabled = !busy && current != null,
                    onSelect = { index ->
                        if (index >= options.size) return@ChoiceDropdown
                        val period = options[index].first
                        busy = true
                        error = null
                        scope.launch {
                            when (
                                val result =
                                    component.client.setHistoryTtl(state.chatId, period)
                            ) {
                                is Outcome.Ok -> {
                                    current = period
                                    onDismiss()
                                }
                                is Outcome.Err -> error = result.message
                            }
                            busy = false
                        }
                    },
                )
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
                ActionErrorText(error)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.dialog_action_close))
            }
        },
    )
}

@Composable
private fun ChatWallpaperDialog(
    state: DialogStore.State,
    component: DialogComponent,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var wallpapers by remember { mutableStateOf<List<Wallpaper>?>(null) }
    var selected by remember { mutableStateOf<Wallpaper?>(null) }
    var selectedDefault by remember { mutableStateOf(false) }
    var forBoth by remember { mutableStateOf(false) }
    var blur by remember { mutableStateOf(false) }
    var intensity by remember { mutableStateOf(0f) }
    var intensityTouched by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        when (val result = component.client.getWallpapers()) {
            is Outcome.Ok -> wallpapers = result.value.wallpapers
            is Outcome.Err -> error = result.message
        }
    }
    fun apply() {
        val wallpaper = selected
        if (wallpaper == null && !selectedDefault) return
        busy = true
        error = null
        scope.launch {
            val result = component.client.setChatWallpaper(
                chatId = state.chatId,
                wallpaperId = wallpaper?.id ?: 0L,
                accessHash = wallpaper?.accessHash ?: 0L,
                forBoth = forBoth,
                blur = wallpaper != null && blur,
                intensity = if (wallpaper?.pattern == true && intensityTouched) {
                    intensity.toInt()
                } else {
                    null
                },
            )
            busy = false
            when (result) {
                is Outcome.Ok -> onDismiss()
                is Outcome.Err -> error = result.message
            }
        }
    }
    // Wallpaper picker as a thumbnail grid with real rendered previews,
    // like Telegram; tapping a tile selects it, Save applies it.
    AppModalSheet(
        onDismissRequest = { if (!busy) onDismiss() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.dialog_wallpaper_title),
                style = MaterialTheme.typography.titleLarge,
            )
            // Setting a wallpaper for both sides is Premium; own wallpaper stays.
            if (component.premiumAvailable != false && !state.isGroup && !state.isChannel && !state.isSelf) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !busy) { forBoth = !forBoth }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.dialog_wallpaper_for_both),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = forBoth,
                        onCheckedChange = { forBoth = it },
                        enabled = !busy,
                    )
                }
            }
            if (selected != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !busy) { blur = !blur }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.dialog_wallpaper_blur),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = blur,
                        onCheckedChange = { blur = it },
                        enabled = !busy,
                    )
                }
                if (selected?.pattern == true) {
                    Text(
                        text = stringResource(
                            R.string.dialog_wallpaper_intensity,
                            intensity.toInt(),
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Slider(
                        value = intensity,
                        onValueChange = {
                            intensity = it
                            intensityTouched = true
                        },
                        valueRange = -100f..100f,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            val loaded = wallpapers
            when {
                loaded == null && error == null -> Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
                loaded != null -> {
                    val gridState = rememberLazyGridState()
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(104.dp),
                        state = gridState,
                        modifier = Modifier.weight(1f).verticalFadingEdges(gridState),
                        horizontalArrangement =
                            Arrangement.spacedBy(8.dp),
                        verticalArrangement =
                            Arrangement.spacedBy(8.dp),
                        contentPadding =
                            PaddingValues(vertical = 12.dp),
                    ) {
                        item(key = "wallpaper-default") {
                            val label = stringResource(R.string.dialog_wallpaper_default)
                            WallpaperGridTile(
                                label = label,
                                selected = selectedDefault,
                                enabled = !busy,
                                onClick = {
                                    selected = null
                                    selectedDefault = true
                                },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight()
                                        .background(
                                            MaterialTheme.colorScheme.surfaceContainerHighest,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        gridItems(
                            loaded,
                            key = { it.id },
                        ) { wallpaper ->
                            val label = wallpaperDisplayName(
                                wallpaper.slug,
                                stringResource(R.string.dialog_wallpaper_title),
                            )
                            WallpaperGridTile(
                                label = label,
                                selected = selected?.id == wallpaper.id,
                                enabled = !busy,
                                onClick = {
                                    selected = wallpaper
                                    selectedDefault = false
                                    blur = wallpaper.blur
                                    intensity = (wallpaper.intensity ?: 0).toFloat()
                                    intensityTouched = false
                                },
                            ) {
                                WallpaperPreviewImage(
                                    component = component,
                                    wallpaper = wallpaper,
                                    label = label,
                                )
                            }
                        }
                    }
                }
            }
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
            }
            ActionErrorText(error)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalArrangement =
                    Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    onClick = onDismiss,
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.dialog_action_close))
                }
                TextButton(
                    onClick = { apply() },
                    enabled = !busy && (selected != null || selectedDefault),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.dialog_action_save))
                }
            }
        }
    }
}

@Composable
private fun WallpaperGridTile(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.58f)
            .clip(MaterialTheme.shapes.large)
            .then(
                if (selected) {
                    Modifier.background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(3.dp)
                } else {
                    Modifier
                },
            )
            .clickable(enabled = enabled, onClickLabel = label, onClick = onClick),
    ) {
        content()
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(24.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "✓",
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

// Every visible tile used to launch its own full document download and
// 1080x1920 render at once; the grid flooded the media lanes and memory
// and every preview failed. The Settings wallpaper grid already bounds
// the same work to two at a time.
private val WallpaperPreviewPermits = Semaphore(2)

/** Real rendered preview of one server wallpaper, cached on disk. */
@Composable
private fun WallpaperPreviewImage(
    component: DialogComponent,
    wallpaper: Wallpaper,
    label: String,
) {
    val context = LocalContext.current
    var preview by remember(wallpaper.id) { mutableStateOf<java.io.File?>(null) }
    var failure by remember(wallpaper.id) { mutableStateOf<String?>(null) }
    var retryKey by remember(wallpaper.id) { mutableStateOf(0) }
    LaunchedEffect(wallpaper.id, retryKey) {
        failure = null
        val directory = java.io.File(context.cacheDir, "wallpapers/chat")
        val digest = withContext(Dispatchers.IO) {
            directory.mkdirs()
            java.security.MessageDigest.getInstance("SHA-256")
                .digest(
                    (
                        "${wallpaper.id}:${wallpaper.accessHash}:${wallpaper.slug}:" +
                            "${wallpaper.colors}:${wallpaper.intensity}:${wallpaper.rotation}:" +
                            "${wallpaper.blur}:${wallpaper.pattern}:${wallpaper.dark}:" +
                            "${wallpaper.mimeType}:${wallpaper.documentId}:${wallpaper.motion}"
                        ).toByteArray(),
                )
                .joinToString("") { "%02x".format(it) }
        }
        val image = java.io.File(directory, "$digest.jpg")
        if (withContext(Dispatchers.IO) { image.isFile && image.length() > 0 }) {
            preview = image
            return@LaunchedEffect
        }
        val document = if (wallpaper.documentId != null) {
            java.io.File(directory, "$digest.document")
        } else {
            null
        }
        try {
            WallpaperPreviewPermits.withPermit {
                if (document != null) {
                    // The document is transient and deleted below; a leftover
                    // is a partial from a cancelled download and must never
                    // skip the download or be rendered on retry.
                    withContext(Dispatchers.IO) { document.delete() }
                    when (
                        val result = component.client.downloadWallpaper(
                            wallpaper,
                            document.absolutePath,
                        )
                    ) {
                        is Outcome.Err -> {
                            failure = result.message
                            return@withPermit
                        }
                        is Outcome.Ok -> Unit
                    }
                    if (!withContext(Dispatchers.IO) {
                            document.isFile && document.length() > 0
                        }
                    ) {
                        failure = "Wallpaper download returned an empty file"
                        return@withPermit
                    }
                }
                withContext(Dispatchers.IO) {
                    renderWallpaper(wallpaper, document, image)
                }
                if (withContext(Dispatchers.IO) { image.isFile && image.length() > 0 }) {
                    preview = image
                } else {
                    failure = "Wallpaper preview render produced no image"
                }
            }
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (error: Exception) {
            failure = error.message ?: error.javaClass.simpleName
        } finally {
            withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) {
                document?.delete()
            }
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
        contentAlignment = Alignment.Center,
    ) {
        val file = preview
        val error = failure
        when {
            file != null -> AsyncImage(
                model = remember(context, file) {
                    ImageRequest.Builder(context)
                        .data(file)
                        .size(360, 640)
                        .build()
                },
                contentDescription = label,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(),
                contentScale = ContentScale.Crop,
            )
            error != null -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 8.dp),
            ) {
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                )
                TextButton(onClick = { retryKey++ }) {
                    Text(stringResource(R.string.dialog_wallpaper_preview_retry))
                }
            }
            else -> CircularProgressIndicator(modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun AddToFolderDialog(
    state: DialogStore.State,
    component: DialogComponent,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var folders by remember { mutableStateOf<List<Folder>?>(null) }
    var chatRow by remember { mutableStateOf<id.vern.zetagram.core.models.Chat?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        when (val result = component.client.getFolders()) {
            is Outcome.Ok -> folders = result.value.filter { it.id > 1 }
            is Outcome.Err -> error = result.message
        }
        chatRow = (component.client.getChats() as? Outcome.Ok)?.value
            ?.firstOrNull { it.id == state.chatId }
    }
    val loaded = folders
    PeerPickerSheet(
        title = stringResource(R.string.dialog_add_to_folder_title),
        onDismiss = { if (!busy) onDismiss() },
        query = query,
        onQueryChange = { query = it },
        searchPlaceholder = stringResource(CoreR.string.search_open),
        searchCloseLabel = stringResource(CoreR.string.search_close),
        header = {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
                ActionErrorText(error)
            }
        },
        footer = {
            TextButton(
                onClick = onDismiss,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(stringResource(R.string.dialog_action_close))
            }
        },
    ) {
        when {
            loaded == null && error == null -> item(key = "folders-loading") {
                CircularProgressIndicator(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 24.dp).size(24.dp),
                )
            }
            loaded != null && loaded.isEmpty() -> item(key = "folders-empty") {
                Text(
                    text = stringResource(R.string.dialog_add_to_folder_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 24.dp),
                )
            }
            loaded != null -> items(
                loaded.filter { folder ->
                    query.isBlank() || folder.title.contains(query, ignoreCase = true)
                },
                key = { it.id },
                contentType = { "folder" },
            ) { folder ->
                val excluded = folder.excludesChatId(state.chatId)
                val explicit = folder.includesChatId(state.chatId) ||
                    folder.isPinnedChatId(state.chatId)
                val included = chatRow?.let { folder.contains(it) }
                    ?: (explicit && !excluded)
                val ruleBased = folder.includeContacts || folder.includeNonContacts ||
                    folder.includeGroups || folder.includeChannels || folder.includeBots
                PeerPickerRow(
                    title = folder.title,
                    subtitle = when {
                        excluded -> stringResource(R.string.dialog_add_to_folder_excluded)
                        included && !explicit ->
                            stringResource(R.string.dialog_add_to_folder_by_rules)
                        else -> null
                    },
                    selected = included,
                    enabled = !busy,
                    onClick = {
                        busy = true
                        error = null
                        scope.launch {
                            val target = !included
                            when (
                                val result = component.client.setFolderMembership(
                                    folder.id,
                                    state.chatId,
                                    included = target,
                                )
                            ) {
                                is Outcome.Ok -> folders = loaded.map {
                                    if (it.id != folder.id) {
                                        it
                                    } else if (target) {
                                        it.copy(
                                            chatIds = (it.chatIds + state.chatId).distinct(),
                                            excludeChatIds = it.excludeChatIds - state.chatId,
                                        )
                                    } else {
                                        it.copy(
                                            chatIds = it.chatIds - state.chatId,
                                            pinnedChatIds = it.pinnedChatIds - state.chatId,
                                            excludeChatIds = if (ruleBased) {
                                                (it.excludeChatIds + state.chatId).distinct()
                                            } else {
                                                it.excludeChatIds
                                            },
                                        )
                                    }
                                }
                                is Outcome.Err -> error = result.message
                            }
                            busy = false
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun ShortcutAction(
    state: DialogStore.State,
    component: DialogComponent,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var unsupported by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val self = (component.client.getProfile(PeerId(0)) as? Outcome.Ok)?.value
        val pinned = if (self == null) {
            false
        } else {
            withContext(Dispatchers.IO) {
                ChatHomeShortcut.requestPin(
                    context.applicationContext,
                    HomeShortcutChat(
                        accountUserId = self.id.value,
                        chatId = state.chatId.value,
                        title = state.title,
                        unreadCount = state.unreadCount,
                        avatarFile = component.mediaRepository?.cachedFile(
                            peerAvatarCacheKey(state.chatId, state.photoCacheKey),
                        ),
                    ),
                )
            }
        }
        if (!pinned) {
            unsupported = true
        } else {
            onDismiss()
        }
    }
    if (unsupported) {
        AppAlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.dialog_shortcut_action)) },
            text = { Text(stringResource(R.string.dialog_shortcut_unsupported)) },
            confirmButton = {},
        )
    }
}

@Composable
private fun LeaveDeleteDialog(
    state: DialogStore.State,
    component: DialogComponent,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var revoke by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var historyError by remember { mutableStateOf<String?>(null) }
    val leaveOnly = !state.isSelf &&
        (state.isChannel || ForumIo.isChannelPeer(state.chatId))
    val basicGroup = !state.isSelf && !leaveOnly && state.chatId.value < 0
    historyError?.let { message ->
        AppAlertDialog(
            onDismissRequest = {
                onDismiss()
                component.onBack()
            },
            title = { Text(stringResource(R.string.dialog_delete_history_failed)) },
            text = { Text(message) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDismiss()
                        component.onBack()
                    },
                ) {
                    Text(stringResource(R.string.dialog_action_close))
                }
            },
        )
        return
    }
    AppAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = {
            Text(
                stringResource(
                    if (leaveOnly) {
                        R.string.dialog_leave_title
                    } else {
                        R.string.dialog_delete_chat_title
                    },
                    state.title,
                ),
            )
        },
        text = {
            Column {
                Text(
                    stringResource(
                        if (leaveOnly) {
                            R.string.dialog_leave_body
                        } else {
                            R.string.dialog_delete_chat_body
                        },
                    ),
                )
                if (!leaveOnly && !basicGroup && !state.isSelf && !state.isBot) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !busy) { revoke = !revoke }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = revoke,
                            onCheckedChange = { revoke = it },
                            enabled = !busy,
                        )
                        Text(
                            text = stringResource(R.string.dialog_delete_for_everyone),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
                ActionErrorText(error)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        suspend fun historyBoundary(): Outcome<Int> =
                            when (val latest = component.client.getHistory(state.chatId, 50)) {
                                is Outcome.Ok -> Outcome.Ok(
                                    latest.value.maxOfOrNull { it.id.id }
                                        ?.takeIf { it > 0 }
                                        ?: Int.MAX_VALUE,
                                )
                                is Outcome.Err -> latest
                            }
                        var leftAlready = false
                        val result: Outcome<Unit> = when {
                            leaveOnly -> component.client.leaveChat(state.chatId)
                            basicGroup -> {
                                when (val boundary = historyBoundary()) {
                                    is Outcome.Err -> boundary
                                    is Outcome.Ok -> when (
                                        val left = component.client.leaveChat(state.chatId)
                                    ) {
                                        is Outcome.Err -> left
                                        is Outcome.Ok -> {
                                            leftAlready = true
                                            component.client.deleteChat(
                                                state.chatId,
                                                maxId = boundary.value,
                                                revoke = false,
                                            )
                                        }
                                    }
                                }
                            }
                            else -> when (val boundary = historyBoundary()) {
                                is Outcome.Err -> boundary
                                is Outcome.Ok -> component.client.deleteChat(
                                    state.chatId,
                                    maxId = boundary.value,
                                    revoke = revoke && !state.isSelf && !state.isBot,
                                )
                            }
                        }
                        busy = false
                        when (result) {
                            is Outcome.Ok -> {
                                onDismiss()
                                component.onBack()
                            }
                            is Outcome.Err -> {
                                if (leftAlready) {
                                    historyError = result.message
                                } else {
                                    error = result.message
                                }
                            }
                        }
                    }
                },
            ) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                }
                Text(
                    stringResource(
                        if (leaveOnly) {
                            R.string.dialog_leave_action
                        } else {
                            R.string.dialog_delete_chat_action
                        },
                    ),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.dialog_action_cancel))
            }
        },
    )
}

@Composable
private fun SavedTagsDialog(
    component: DialogComponent,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var tags by remember { mutableStateOf<List<SavedTag>?>(null) }
    var renaming by remember { mutableStateOf<SavedTag?>(null) }
    var openTag by remember { mutableStateOf<SavedTag?>(null) }
    var openMessages by remember { mutableStateOf<List<SavedTagMessage>?>(null) }
    var openHasMore by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun reload() {
        scope.launch {
            when (val result = component.client.getSavedTags()) {
                is Outcome.Ok -> tags = result.value
                is Outcome.Err -> error = result.message
            }
        }
    }

    LaunchedEffect(Unit) { reload() }

    AppAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.dialog_saved_tags_title)) },
        text = {
            Column(modifier = Modifier.verticalScrollWithFadingEdges()) {
                Text(stringResource(R.string.dialog_saved_tags_body))
                Spacer(Modifier.size(8.dp))
                val loaded = tags
                when {
                    loaded == null && error == null ->
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    loaded != null && loaded.isEmpty() ->
                        Text(stringResource(R.string.dialog_saved_tags_empty))
                    loaded != null -> loaded.forEach { tag ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !busy) {
                                    busy = true
                                    error = null
                                    openTag = tag
                                    openMessages = null
                                    openHasMore = false
                                    scope.launch {
                                        when (
                                            val result =
                                                component.client.searchSavedTagMessages(tag)
                                        ) {
                                            is Outcome.Ok -> {
                                                openMessages = result.value
                                                openHasMore = result.value.size >= 100
                                            }
                                            is Outcome.Err -> error = result.message
                                        }
                                        busy = false
                                    }
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (tag.documentId != 0L) {
                                CustomEmojiGlyph(
                                    documentId = tag.documentId,
                                    fallback = tag.emoticon,
                                    size = 24.dp,
                                )
                            } else {
                                Text(
                                    text = tag.emoticon,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tag.title.ifBlank {
                                        tag.emoticon.ifBlank {
                                            stringResource(R.string.dialog_saved_tag_custom)
                                        }
                                    },
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    text = stringResource(
                                        R.string.dialog_saved_tag_count,
                                        tag.count,
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(
                                enabled = !busy,
                                onClick = { renaming = tag },
                            ) {
                                Text(stringResource(R.string.dialog_saved_tag_rename))
                            }
                        }
                    }
                }
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
                ActionErrorText(error)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.dialog_action_close))
            }
        },
    )

    openTag?.let { tag ->
        AppAlertDialog(
            onDismissRequest = { if (!busy) openTag = null },
            title = {
                Text(
                    tag.title.ifBlank {
                        tag.emoticon.ifBlank {
                            stringResource(R.string.dialog_saved_tag_custom)
                        }
                    },
                )
            },
            text = {
                Column(modifier = Modifier.verticalScrollWithFadingEdges()) {
                    val messages = openMessages
                    when {
                        messages == null && error == null ->
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        messages != null && messages.isEmpty() ->
                            Text(stringResource(R.string.dialog_saved_tag_no_messages))
                        messages != null -> {
                            messages.forEach { message ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        component.onJumpToMessage(message.id)
                                        openTag = null
                                        onDismiss()
                                    }
                                    .padding(vertical = 8.dp),
                            ) {
                                Text(
                                    text = message.text.ifBlank {
                                        stringResource(R.string.dialog_saved_tag_media)
                                    },
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 2,
                                )
                            }
                            }
                            if (openHasMore) {
                                TextButton(
                                    enabled = !busy,
                                    onClick = {
                                        val offsetId = messages.lastOrNull()?.id ?: 0
                                        if (offsetId <= 0) {
                                            openHasMore = false
                                        } else {
                                            busy = true
                                            error = null
                                            scope.launch {
                                                when (
                                                    val result = component.client
                                                        .searchSavedTagMessages(tag, offsetId)
                                                ) {
                                                    is Outcome.Ok -> {
                                                        val known = messages.map { it.id }.toSet()
                                                        openMessages = messages +
                                                            result.value.filter {
                                                                it.id !in known
                                                            }
                                                        openHasMore =
                                                            result.value.size >= 100
                                                    }
                                                    is Outcome.Err -> error = result.message
                                                }
                                                busy = false
                                            }
                                        }
                                    },
                                ) {
                                    Text(stringResource(R.string.dialog_saved_tag_load_more))
                                }
                            }
                        }
                    }
                    ActionErrorText(error)
                }
            },
            confirmButton = {
                TextButton(onClick = { openTag = null }, enabled = !busy) {
                    Text(stringResource(R.string.dialog_action_close))
                }
            },
        )
    }

    renaming?.let { tag ->
        var title by remember(tag) { mutableStateOf(tag.title) }
        AppAlertDialog(
            onDismissRequest = { if (!busy) renaming = null },
            title = { Text(stringResource(R.string.dialog_saved_tag_rename_title)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(stringResource(R.string.dialog_saved_tag_name)) },
                        singleLine = true,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ActionErrorText(error)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        error = null
                        scope.launch {
                            val result = component.client.updateSavedTag(
                                tag,
                                title.trim().ifBlank { null },
                            )
                            busy = false
                            when (result) {
                                is Outcome.Ok -> {
                                    renaming = null
                                    reload()
                                }
                                is Outcome.Err -> error = result.message
                            }
                        }
                    },
                ) {
                    Text(stringResource(R.string.dialog_action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { renaming = null }, enabled = !busy) {
                    Text(stringResource(R.string.dialog_action_cancel))
                }
            },
        )
    }
}

/** Human name for a wallpaper slug; never the raw slug or numeric id. */
internal fun wallpaperDisplayName(slug: String, fallback: String): String {
    val words = slug.replace('-', ' ').replace('_', ' ').trim()
        .split(Regex("\\s+")).filter { it.isNotBlank() && it.any(Char::isLetter) }
    if (words.isEmpty()) return fallback
    return words.map { word -> word.filter(Char::isLetter) }
        .filter { it.isNotBlank() }
        .joinToString(" ") { word ->
            word.lowercase().replaceFirstChar { it.titlecase() }
        }.ifBlank { fallback }
}
