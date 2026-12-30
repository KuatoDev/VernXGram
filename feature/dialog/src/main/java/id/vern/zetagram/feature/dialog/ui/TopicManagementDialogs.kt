package id.vern.zetagram.feature.dialog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.common.telegram.TelegramError
import id.vern.zetagram.core.models.ForumTopic
import id.vern.zetagram.core.models.NotifySettings
import id.vern.zetagram.core.models.StickerPack
import id.vern.zetagram.core.ui.DownloadSettings
import id.vern.zetagram.core.ui.components.AppAlertDialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.vern.zetagram.core.ui.components.horizontalFadingEdges
import id.vern.zetagram.core.ui.components.verticalScrollWithFadingEdges
import id.vern.zetagram.feature.dialog.R

/** Icon colors Telegram offers for forum topics. */
internal val ForumTopicIconColors = listOf(
    0x6FB9F0,
    0xFFD67E,
    0xCB86DB,
    0x8EEE98,
    0xFF93B2,
    0xFB6F5F,
)

internal fun topicActionErrorDetail(error: TelegramError): String =
    listOf(error.type, error.description)
        .filter { it.isNotBlank() }
        .distinct()
        .joinToString(": ")

@Composable
internal fun TopicActionErrorText(error: TelegramError?) {
    if (error == null) return
    val detail = topicActionErrorDetail(error)
    Text(
        text = stringResource(R.string.dialog_topic_action_failed, detail),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(top = 12.dp),
    )
}

@Composable
internal fun TopicEditorDialog(
    topic: ForumTopic?,
    emojiSets: List<StickerPack>,
    emojiLoaded: Boolean,
    saving: Boolean,
    error: TelegramError?,
    onDismiss: () -> Unit,
    onSubmit: (title: String, iconColor: Int?, iconEmojiId: Long?) -> Unit,
) {
    val creating = topic == null
    var title by remember(topic?.id) { mutableStateOf(topic?.title.orEmpty()) }
    var iconColor by remember(topic?.id) {
        mutableStateOf(topic?.iconColor?.takeIf { it != 0 } ?: ForumTopicIconColors.first())
    }
    var iconEmojiId by remember(topic?.id) {
        mutableStateOf(topic?.iconEmojiId?.takeIf { it != 0L })
    }
    // A custom-emoji topic icon is Premium; an existing one stays so it can be cleared.
    val download by DownloadSettings.state.collectAsStateWithLifecycle()
    val emojiIds = remember(emojiSets, download.premium, topic?.iconEmojiId) {
        val all = emojiSets.flatMap { it.previewDocumentIds }.distinct().take(48)
        if (download.premium != false) all
        else all.filter { it == topic?.iconEmojiId }
    }
    AppAlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = {
            Text(
                stringResource(
                    if (creating) R.string.dialog_topic_create else R.string.dialog_topic_edit_title,
                ),
            )
        },
        text = {
            Column(modifier = Modifier.verticalScrollWithFadingEdges()) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.dialog_topic_name)) },
                    singleLine = true,
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (creating) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.dialog_topic_icon_color),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ForumTopicIconColors.forEach { color ->
                            val selected = iconColor == color && iconEmojiId == null
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF000000L or color.toLong()))
                                    .clickable(enabled = !saving) {
                                        iconColor = color
                                        iconEmojiId = null
                                    }
                                    .semantics {
                                        this.selected = selected
                                        contentDescription = color.toString(16)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                        tint = Color.Black,
                                    )
                                }
                            }
                        }
                    }
                }
                if (topic?.isGeneral != true && (download.premium != false || topic?.iconEmojiId != null)) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.dialog_topic_icon_emoji),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    when {
                        emojiIds.isEmpty() && !emojiLoaded -> Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp))
                            Text(stringResource(R.string.dialog_topic_notifications_loading))
                        }

                        emojiIds.isEmpty() -> Text(
                            text = stringResource(R.string.dialog_topic_icon_unavailable),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        else -> {
                            val listState = rememberLazyListState()
                            LazyRow(modifier = Modifier.horizontalFadingEdges(listState), state = listState, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item(key = "none") {
                                    FilterChip(
                                        selected = iconEmojiId == null,
                                        onClick = { if (!saving) iconEmojiId = null },
                                        label = { Text(stringResource(R.string.dialog_topic_icon_none)) },
                                    )
                                }
                                items(emojiIds, key = { it }) { documentId ->
                                    val selected = iconEmojiId == documentId
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (selected) {
                                                    MaterialTheme.colorScheme.secondaryContainer
                                                } else {
                                                    Color.Transparent
                                                },
                                            )
                                            .clickable(enabled = !saving) { iconEmojiId = documentId }
                                            .semantics { this.selected = selected },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CustomEmojiGlyph(documentId = documentId, size = 28.dp)
                                    }
                                }
                            }
                        }
                    }
                }
                TopicActionErrorText(error)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSubmit(
                        title.trim(),
                        if (creating && iconEmojiId == null) iconColor else null,
                        iconEmojiId,
                    )
                },
                enabled = !saving && title.isNotBlank(),
            ) {
                if (saving) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                }
                Text(
                    stringResource(
                        if (creating) {
                            R.string.dialog_topic_create_action
                        } else {
                            R.string.dialog_topic_save
                        },
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) {
                Text(stringResource(R.string.dialog_cancel))
            }
        },
    )
}

@Composable
internal fun TopicDeleteDialog(
    topic: ForumTopic,
    deleting: Boolean,
    error: TelegramError?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = { if (!deleting) onDismiss() },
        title = { Text(stringResource(R.string.dialog_topic_delete_title)) },
        text = {
            Column {
                Text(stringResource(R.string.dialog_topic_delete_body, topic.title))
                TopicActionErrorText(error)
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !deleting) {
                if (deleting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                }
                Text(
                    text = stringResource(R.string.dialog_delete),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !deleting) {
                Text(stringResource(R.string.dialog_cancel))
            }
        },
    )
}

@Composable
internal fun TopicReorderDialog(
    pinnedTopics: List<ForumTopic>,
    saving: Boolean,
    error: TelegramError?,
    onDismiss: () -> Unit,
    onSave: (List<Int>) -> Unit,
) {
    var order by remember(pinnedTopics.map { it.id }) { mutableStateOf(pinnedTopics) }
    AppAlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(stringResource(R.string.dialog_topic_reorder)) },
        text = {
            Column(modifier = Modifier.verticalScrollWithFadingEdges()) {
                order.forEachIndexed { index, topic ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TopicIcon(topic)
                        Text(
                            text = topic.title,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                order = order.toMutableList().apply {
                                    val moved = removeAt(index)
                                    add(index - 1, moved)
                                }
                            },
                            enabled = !saving && index > 0,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.KeyboardArrowUp,
                                contentDescription = stringResource(R.string.dialog_topic_move_up),
                            )
                        }
                        IconButton(
                            onClick = {
                                order = order.toMutableList().apply {
                                    val moved = removeAt(index)
                                    add(index + 1, moved)
                                }
                            },
                            enabled = !saving && index < order.lastIndex,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.dialog_topic_move_down),
                            )
                        }
                    }
                }
                TopicActionErrorText(error)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(order.map { it.id }) },
                enabled = !saving && order.map { it.id } != pinnedTopics.map { it.id },
            ) {
                if (saving) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                }
                Text(stringResource(R.string.dialog_topic_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) {
                Text(stringResource(R.string.dialog_cancel))
            }
        },
    )
}

private data class TopicMuteChoice(val labelRes: Int, val seconds: Int) {
    fun until(now: Int): Int = when (seconds) {
        0 -> 0
        Int.MAX_VALUE -> Int.MAX_VALUE
        else -> (now.toLong() + seconds).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }
}

private val TopicMuteChoices = listOf(
    TopicMuteChoice(R.string.dialog_topic_mute_off, 0),
    TopicMuteChoice(R.string.dialog_topic_mute_1h, 3_600),
    TopicMuteChoice(R.string.dialog_topic_mute_8h, 8 * 3_600),
    TopicMuteChoice(R.string.dialog_topic_mute_1d, 24 * 3_600),
    TopicMuteChoice(R.string.dialog_topic_mute_1w, 7 * 24 * 3_600),
    TopicMuteChoice(R.string.dialog_topic_mute_forever, Int.MAX_VALUE),
)

private fun selectedTopicMuteChoice(muteUntil: Int, now: Int): Int = when {
    muteUntil == Int.MAX_VALUE -> TopicMuteChoices.lastIndex
    muteUntil <= now -> 0
    muteUntil <= now + 2 * 3_600 -> 1
    muteUntil <= now + 16 * 3_600 -> 2
    muteUntil <= now + 3 * 24 * 3_600 -> 3
    else -> 4
}

@Composable
internal fun TopicNotificationsDialog(
    topic: ForumTopic,
    settings: NotifySettings?,
    loading: Boolean,
    saving: Boolean,
    error: TelegramError?,
    onDismiss: () -> Unit,
    onLoad: () -> Unit,
    onSetNotifications: (NotifySettings) -> Unit,
    onSetMute: (Int) -> Unit,
) {
    LaunchedEffect(topic.id) {
        if (settings == null) onLoad()
    }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = topic.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column(modifier = Modifier.verticalScrollWithFadingEdges()) {
                Text(
                    text = stringResource(R.string.dialog_topic_notifications),
                    style = MaterialTheme.typography.labelLarge,
                )
                Spacer(modifier = Modifier.height(8.dp))
                when {
                    settings == null && loading -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        Text(stringResource(R.string.dialog_topic_notifications_loading))
                    }

                    settings == null -> TextButton(onClick = onLoad) {
                        Text(stringResource(R.string.dialog_retry_load))
                    }

                    else -> {
                        TopicNotifySwitch(
                            labelRes = R.string.dialog_topic_show_previews,
                            checked = settings.showPreviews,
                            enabled = !saving,
                        ) { value ->
                            onSetNotifications(
                                settings.copy(showPreviews = value, previewInherited = false),
                            )
                        }
                        TopicNotifySwitch(
                            labelRes = R.string.dialog_topic_silent,
                            checked = settings.silent,
                            enabled = !saving,
                        ) { value ->
                            onSetNotifications(settings.copy(silent = value))
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.dialog_topic_mute_for),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        val now = (System.currentTimeMillis() / 1000L).toInt()
                        val selected = selectedTopicMuteChoice(settings.muteUntil, now)
                        val muteLabels = TopicMuteChoices.map { stringResource(it.labelRes) }
                        ChoiceDropdown(
                            selectedLabel = muteLabels.getOrElse(selected) {
                                muteLabels.first()
                            },
                            options = muteLabels,
                            selectedIndex = selected,
                            enabled = !saving,
                            onSelect = { onSetMute(TopicMuteChoices[it].until(now)) },
                        )
                        if (saving) {
                            Spacer(modifier = Modifier.height(12.dp))
                            CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        }
                    }
                }
                TopicActionErrorText(error)
            }
        },
        confirmButton = {},
    )
}

@Composable
private fun TopicNotifySwitch(
    labelRes: Int,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(labelRes),
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}
