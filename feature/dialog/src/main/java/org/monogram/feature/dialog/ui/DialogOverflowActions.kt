package org.monogram.feature.dialog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.monogram.core.common.Outcome
import org.monogram.core.common.home.ChatHomeShortcut
import org.monogram.core.common.home.HomeShortcutChat
import org.monogram.core.models.Folder
import org.monogram.core.models.ForumIo
import org.monogram.core.models.PeerId
import org.monogram.core.models.ReportReasonKind
import org.monogram.core.models.SavedTag
import org.monogram.core.models.SavedTagMessage
import org.monogram.core.models.peerAvatarCacheKey
import org.monogram.core.models.Wallpaper
import org.monogram.core.models.contains
import org.monogram.core.ui.components.AppAlertDialog
import org.monogram.feature.dialog.DialogComponent
import org.monogram.feature.dialog.DialogStore
import org.monogram.feature.dialog.R

internal enum class DialogOverflowAction {
    Block, Report, AutoDelete, Wallpaper, AddToFolder, Shortcut, LeaveDelete, SavedTags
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
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (sent) {
                    Text(stringResource(R.string.dialog_report_sent))
                } else {
                    reasons.forEach { (reason, labelRes) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !busy) {
                                    busy = true
                                    error = null
                                    scope.launch {
                                        when (val result = onPick(reason)) {
                                            is Outcome.Ok -> sent = true
                                            is Outcome.Err -> error = result.message
                                        }
                                        busy = false
                                    }
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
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
                options.forEach { (period, labelRes) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !busy) {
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
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.RadioButton(
                            selected = current == period,
                            onClick = null,
                            enabled = !busy,
                        )
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.bodyLarge,
                        )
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
    AppAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.dialog_wallpaper_title)) },
        text = {
            Column {
                if (!state.isGroup && !state.isChannel && !state.isSelf) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !busy) { forBoth = !forBoth }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = forBoth,
                            onCheckedChange = { forBoth = it },
                            enabled = !busy,
                        )
                        Text(
                            text = stringResource(R.string.dialog_wallpaper_for_both),
                            style = MaterialTheme.typography.bodyLarge,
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
                        Checkbox(
                            checked = blur,
                            onCheckedChange = { blur = it },
                            enabled = !busy,
                        )
                        Text(
                            text = stringResource(R.string.dialog_wallpaper_blur),
                            style = MaterialTheme.typography.bodyLarge,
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !busy) {
                            selected = null
                            selectedDefault = true
                        }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.dialog_wallpaper_default),
                        style = if (selectedDefault) {
                            MaterialTheme.typography.titleMedium
                        } else {
                            MaterialTheme.typography.bodyLarge
                        },
                        color = if (selectedDefault) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
                val loaded = wallpapers
                when {
                    loaded == null && error == null ->
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    loaded != null -> LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp),
                    ) {
                        items(loaded, key = { it.id }) { wallpaper ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !busy) {
                                        selected = wallpaper
                                        selectedDefault = false
                                        blur = wallpaper.blur
                                        intensity = (wallpaper.intensity ?: 0).toFloat()
                                        intensityTouched = false
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                wallpaper.colors.firstOrNull()?.let { argb ->
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .background(Color(argb), CircleShape),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                }
                                Text(
                                    text = wallpaper.slug.ifBlank { wallpaper.id.toString() },
                                    style = if (selected?.id == wallpaper.id) {
                                        MaterialTheme.typography.titleMedium
                                    } else {
                                        MaterialTheme.typography.bodyLarge
                                    },
                                    color = if (selected?.id == wallpaper.id) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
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
            TextButton(
                onClick = { apply() },
                enabled = !busy && (selected != null || selectedDefault),
            ) {
                Text(stringResource(R.string.dialog_action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.dialog_action_close))
            }
        },
    )
}

@Composable
private fun AddToFolderDialog(
    state: DialogStore.State,
    component: DialogComponent,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var folders by remember { mutableStateOf<List<Folder>?>(null) }
    var chatRow by remember { mutableStateOf<org.monogram.core.models.Chat?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        when (val result = component.client.getFolders()) {
            is Outcome.Ok -> folders = result.value.filter { it.id > 1 }
            is Outcome.Err -> error = result.message
        }
        chatRow = (component.client.getChats() as? Outcome.Ok)?.value
            ?.firstOrNull { it.id == state.chatId }
    }
    AppAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.dialog_add_to_folder_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                val loaded = folders
                when {
                    loaded == null && error == null ->
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    loaded != null && loaded.isEmpty() ->
                        Text(stringResource(R.string.dialog_add_to_folder_empty))
                    loaded != null -> loaded.forEach { folder ->
                        val excluded = folder.excludesChatId(state.chatId)
                        val explicit = folder.includesChatId(state.chatId) ||
                            folder.isPinnedChatId(state.chatId)
                        val included = chatRow?.let { folder.contains(it) }
                            ?: (explicit && !excluded)
                        val ruleBased = folder.includeContacts || folder.includeNonContacts ||
                            folder.includeGroups || folder.includeChannels || folder.includeBots
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !busy) {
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
                                                        chatIds = (it.chatIds + state.chatId)
                                                            .distinct(),
                                                        excludeChatIds =
                                                            it.excludeChatIds - state.chatId,
                                                    )
                                                } else {
                                                    it.copy(
                                                        chatIds = it.chatIds - state.chatId,
                                                        pinnedChatIds =
                                                            it.pinnedChatIds - state.chatId,
                                                        excludeChatIds = if (ruleBased) {
                                                            (it.excludeChatIds + state.chatId)
                                                                .distinct()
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
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = included,
                                onCheckedChange = null,
                                enabled = !busy,
                            )
                            Column {
                                Text(
                                    text = folder.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                val noteRes = when {
                                    excluded -> R.string.dialog_add_to_folder_excluded
                                    included && !explicit ->
                                        R.string.dialog_add_to_folder_by_rules
                                    else -> null
                                }
                                if (noteRes != null) {
                                    Text(
                                        text = stringResource(noteRes),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
            confirmButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.dialog_action_close))
                }
            },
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
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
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
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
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
