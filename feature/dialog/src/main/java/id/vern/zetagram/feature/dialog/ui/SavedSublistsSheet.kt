package id.vern.zetagram.feature.dialog.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.ui.components.verticalFadingEdges
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.SavedDialog
import id.vern.zetagram.core.ui.components.AppAlertDialog
import id.vern.zetagram.core.ui.components.AppModalSheet
import coil.compose.AsyncImage
import id.vern.zetagram.core.ui.components.LoopingVideo
import id.vern.zetagram.core.ui.components.PeerAvatar
import id.vern.zetagram.network.http.MediaPriority
import id.vern.zetagram.feature.dialog.DialogComponent
import id.vern.zetagram.feature.dialog.R
import id.vern.zetagram.core.ui.menu.AppDropdownMenu

/**
 * Saved Messages sublists (`messages.getSavedDialogs`): saved messages
 * grouped by the peer they were forwarded from. Tapping a sublist opens
 * its history; the row menu pins, reorders pinned sublists, and deletes
 * a sublist history.
 */
@Composable
internal fun SavedSublistsSheet(
    component: DialogComponent,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var dialogs by remember { mutableStateOf<List<SavedDialog>?>(null) }
    var hasNext by remember { mutableStateOf(false) }
    var cursor by remember { mutableStateOf(Triple(0, 0, 0L)) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var openDialog by remember { mutableStateOf<SavedDialog?>(null) }
    var confirmingDelete by remember { mutableStateOf<SavedDialog?>(null) }

    fun load(reset: Boolean) {
        if (loading && !reset) return
        loading = true
        scope.launch {
            val (offsetDate, offsetId, offsetPeerId) =
                if (reset) Triple(0, 0, 0L) else cursor
            when (
                val result = component.client.getSavedDialogs(
                    offsetDate = offsetDate,
                    offsetId = offsetId,
                    offsetPeerId = offsetPeerId,
                    limit = 50,
                )
            ) {
                is Outcome.Ok -> {
                    dialogs = if (reset) {
                        result.value.dialogs
                    } else {
                        (dialogs.orEmpty() + result.value.dialogs)
                            .distinctBy { it.peerId }
                    }
                    hasNext = result.value.hasNext
                    cursor = Triple(
                        result.value.nextOffsetDate,
                        result.value.nextOffsetId,
                        result.value.nextOffsetPeerId,
                    )
                    error = null
                }
                is Outcome.Err -> error = result.message
            }
            loading = false
        }
    }

    fun mutate(block: suspend () -> Outcome<*>) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            when (val result = block()) {
                is Outcome.Ok -> load(reset = true)
                is Outcome.Err -> error = result.message
            }
            busy = false
        }
    }

    LaunchedEffect(Unit) { load(reset = true) }

    AppModalSheet(onDismissRequest = { if (!busy) onDismiss() }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.dialog_saved_sublists_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = stringResource(R.string.dialog_saved_sublists_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 4.dp),
            )
            error?.let { message ->
                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            val loaded = dialogs
            when {
                loaded == null && loading -> Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }
                loaded.isNullOrEmpty() -> Column {
                    Text(
                        text = stringResource(R.string.dialog_saved_sublists_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                    if (error != null) {
                        TextButton(onClick = { load(reset = true) }) {
                            Text(stringResource(R.string.dialog_saved_sublists_retry))
                        }
                    }
                }
                else -> {
                    val listState = rememberLazyListState()
                    LazyColumn(modifier = Modifier.weight(1f).verticalFadingEdges(listState), state = listState) {
                        items(loaded, key = { it.peerId.value }) { dialog ->
                            SavedDialogRow(
                                component = component,
                                dialog = dialog,
                                enabled = !busy,
                                onOpen = { openDialog = dialog },
                                onTogglePin = {
                                    mutate {
                                        component.client.toggleSavedDialogPin(
                                            dialog.peerId,
                                            !dialog.pinned,
                                        )
                                    }
                                },
                                onMove = { up ->
                                    val pinned = loaded.filter { it.pinned }
                                    val index = pinned.indexOfFirst {
                                        it.peerId == dialog.peerId
                                    }
                                    val target = if (up) index - 1 else index + 1
                                    if (index >= 0 && target in pinned.indices) {
                                        val order = pinned.map { it.peerId }.toMutableList()
                                        val moved = order.removeAt(index)
                                        order.add(target, moved)
                                        mutate {
                                            component.client.reorderPinnedSavedDialogs(order)
                                        }
                                    }
                                },
                                onDelete = { confirmingDelete = dialog },
                            )
                        }
                        if (hasNext) {
                            item(key = "saved-more") {
                                TextButton(
                                    onClick = { load(reset = false) },
                                    enabled = !loading && !busy,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(stringResource(R.string.dialog_saved_sublists_more))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    openDialog?.let { dialog ->
        SavedHistorySheet(
            component = component,
            dialog = dialog,
            onDismiss = { openDialog = null },
        )
    }
    confirmingDelete?.let { dialog ->
        AppAlertDialog(
            onDismissRequest = { confirmingDelete = null },
            title = { Text(stringResource(R.string.dialog_saved_sublists_delete_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.dialog_saved_sublists_delete_body,
                        dialog.title,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingDelete = null
                        mutate { component.client.deleteSavedHistory(dialog.peerId) }
                    },
                    enabled = !busy,
                ) {
                    Text(stringResource(R.string.dialog_saved_sublists_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = null }) {
                    Text(stringResource(R.string.dialog_action_close))
                }
            },
        )
    }
}

@Composable
private fun SavedDialogRow(
    component: DialogComponent,
    dialog: SavedDialog,
    enabled: Boolean,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit,
    onMove: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var avatarFile by remember(dialog.peerId, dialog.avatarCacheKey) {
        mutableStateOf<File?>(null)
    }
    LaunchedEffect(dialog.peerId, dialog.avatarCacheKey) {
        val repo = component.mediaRepository ?: return@LaunchedEffect
        val key = dialog.avatarCacheKey ?: return@LaunchedEffect
        avatarFile = withContext(Dispatchers.IO) { repo.cachedSmallAvatar(key) }
            ?: (repo.ensureLocalAvatar(dialog.peerId, key) as? Outcome.Ok)?.value
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onOpen)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PeerAvatar(title = dialog.title, size = 48.dp, imageFile = avatarFile)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = dialog.title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (dialog.pinned) {
                    Icon(
                        imageVector = Icons.Outlined.PushPin,
                        contentDescription = stringResource(
                            R.string.dialog_saved_sublists_pinned,
                        ),
                        modifier = Modifier.size(16.dp).padding(start = 4.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            dialog.lastMessagePreview?.takeIf { it.isNotBlank() }?.let { preview ->
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (dialog.unreadCount > 0) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Text(
                    text = dialog.unreadCount.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }
        Box {
            IconButton(onClick = { menuOpen = true }, enabled = enabled) {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = stringResource(
                        R.string.dialog_saved_sublists_actions,
                    ),
                )
            }
            AppDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(
                                if (dialog.pinned) {
                                    R.string.dialog_saved_sublists_unpin
                                } else {
                                    R.string.dialog_saved_sublists_pin
                                },
                            ),
                        )
                    },
                    onClick = {
                        menuOpen = false
                        onTogglePin()
                    },
                )
                if (dialog.pinned) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.dialog_saved_sublists_move_up)) },
                        onClick = {
                            menuOpen = false
                            onMove(true)
                        },
                    )
                    DropdownMenuItem(
                        text = {
                            Text(stringResource(R.string.dialog_saved_sublists_move_down))
                        },
                        onClick = {
                            menuOpen = false
                            onMove(false)
                        },
                    )
                }
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.dialog_saved_sublists_delete),
                            color = MaterialTheme.colorScheme.error,
                        )
                    },
                    onClick = {
                        menuOpen = false
                        onDelete()
                    },
                )
            }
        }
    }
}

@Composable
private fun SavedHistorySheet(
    component: DialogComponent,
    dialog: SavedDialog,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var messages by remember { mutableStateOf<List<Message>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var hasMore by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<Pair<Message, File>?>(null) }
    var downloadingId by remember { mutableStateOf<Int?>(null) }
    val context = LocalContext.current

    fun load(reset: Boolean) {
        if (loading && !reset) return
        loading = true
        scope.launch {
            val offsetId = if (reset) {
                0
            } else {
                messages?.lastOrNull()?.id?.id ?: 0
            }
            when (
                val result = component.client.getSavedHistory(
                    peerId = dialog.peerId,
                    limit = 50,
                    offsetId = offsetId,
                )
            ) {
                is Outcome.Ok -> {
                    messages = if (reset) {
                        result.value
                    } else {
                        (messages.orEmpty() + result.value)
                            .distinctBy { it.id.id }
                    }
                    hasMore = result.value.size >= 50
                    error = null
                }
                is Outcome.Err -> error = result.message
            }
            loading = false
        }
    }

    LaunchedEffect(dialog.peerId) { load(reset = true) }

    AppModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = dialog.title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            error?.let { message ->
                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            val loaded = messages
            when {
                loaded == null && loading -> Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }
                loaded.isNullOrEmpty() -> Column {
                    Text(
                        text = stringResource(R.string.dialog_saved_sublists_history_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                    if (error != null) {
                        TextButton(onClick = { load(reset = true) }) {
                            Text(stringResource(R.string.dialog_saved_sublists_retry))
                        }
                    }
                }
                else -> {
                    val listState2 = rememberLazyListState()
                    LazyColumn(
                        modifier = Modifier.weight(1f).verticalFadingEdges(listState2, reverseLayout = true),
                        state = listState2,
                        reverseLayout = true,
                    ) {
                        items(loaded, key = { it.id.id }) { message ->
                            val hasMedia = message.mediaKind != null &&
                                message.mediaCacheKey != null
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(
                                        enabled = hasMedia && downloadingId == null,
                                    ) {
                                        downloadingId = message.id.id
                                        scope.launch {
                                            val repo = component.mediaRepository
                                            val result = if (repo != null) {
                                                repo.ensureLocalMessageMedia(
                                                    message,
                                                    MediaPriority.USER,
                                                    explicitDownload =
                                                        message.mediaKind == "document",
                                                )
                                            } else {
                                                val dest = File(
                                                    File(context.cacheDir, "saved"),
                                                    "saved_${message.id.chatId.value}" +
                                                        "_${message.id.id}",
                                                )
                                                withContext(Dispatchers.IO) {
                                                    dest.parentFile?.mkdirs()
                                                }
                                                when (
                                                    val downloaded =
                                                        component.client
                                                            .downloadMessageMedia(
                                                                message.id.chatId,
                                                                message.id.id,
                                                                dest.absolutePath,
                                                            )
                                                ) {
                                                    is Outcome.Ok ->
                                                        Outcome.Ok(File(downloaded.value))
                                                    is Outcome.Err -> downloaded
                                                }
                                            }
                                            when (result) {
                                                is Outcome.Ok -> {
                                                    val file = result.value
                                                    if (message.mediaKind == "photo" ||
                                                        message.mediaKind == "gif" ||
                                                        message.mediaKind == "sticker" ||
                                                        message.mediaKind ==
                                                        "sticker_animated" ||
                                                        message.mediaKind == "video"
                                                    ) {
                                                        preview = message to file
                                                    } else if (
                                                        !openDownloadedFile(
                                                            context,
                                                            file,
                                                            message.fileName
                                                                ?: file.name,
                                                        )
                                                    ) {
                                                        error = context.getString(
                                                            R.string
                                                                .dialog_media_open_failed,
                                                        )
                                                    }
                                                }
                                                is Outcome.Err -> error = result.message
                                            }
                                            downloadingId = null
                                        }
                                    }
                                    .padding(vertical = 6.dp),
                            ) {
                                Text(
                                    text = message.text?.takeIf { it.isNotBlank() }
                                        ?: message.fileName?.takeIf { it.isNotBlank() }
                                        ?: stringResource(
                                            R.string.dialog_saved_sublists_media,
                                        ),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    text = DateFormat.getDateTimeInstance()
                                        .format(Date(message.date * 1000L)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (downloadingId == message.id.id) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp)
                                            .padding(top = 4.dp),
                                    )
                                }
                                preview?.takeIf { it.first.id.id == message.id.id }
                                    ?.let { (_, file) ->
                                        if (message.mediaKind == "video") {
                                            LoopingVideo(
                                                file = file,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(320.dp)
                                                    .padding(top = 8.dp),
                                                loop = true,
                                                muted = false,
                                            )
                                        } else {
                                            AsyncImage(
                                                model = file,
                                                contentDescription = message.text,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(320.dp)
                                                    .padding(top = 8.dp),
                                                contentScale = ContentScale.Fit,
                                            )
                                        }
                                    }
                            }
                        }
                        if (hasMore) {
                            item(key = "saved-history-more") {
                                TextButton(
                                    onClick = { load(reset = false) },
                                    enabled = !loading,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(stringResource(R.string.dialog_saved_sublists_more))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
