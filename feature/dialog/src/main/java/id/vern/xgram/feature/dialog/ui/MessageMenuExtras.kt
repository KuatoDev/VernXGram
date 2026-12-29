package id.vern.xgram.feature.dialog.ui

import android.content.ClipData
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.vern.xgram.core.ui.components.verticalFadingEdges
import kotlinx.coroutines.launch
import id.vern.xgram.core.common.Outcome
import id.vern.xgram.core.models.Chat
import id.vern.xgram.core.models.Message
import id.vern.xgram.core.models.PeerId
import id.vern.xgram.core.models.ReportFlow
import id.vern.xgram.core.ui.components.AppAlertDialog
import id.vern.xgram.feature.dialog.DialogComponent
import id.vern.xgram.feature.dialog.DialogStore
import id.vern.xgram.feature.dialog.R

enum class MessageExtraAction {
    Report, CopyLink, SaveToSaved, ReplyElsewhere
}

@Composable
internal fun MessageExtraActionHost(
    action: MessageExtraAction?,
    message: Message?,
    state: DialogStore.State,
    component: DialogComponent,
    clipboard: androidx.compose.ui.platform.Clipboard,
    onDismiss: () -> Unit,
) {
    if (action == null || message == null) return
    when (action) {
        MessageExtraAction.Report -> ReportMessageDialog(
            message = message,
            state = state,
            component = component,
            onDismiss = onDismiss,
        )
        MessageExtraAction.CopyLink -> CopyMessageLinkAction(
            message = message,
            state = state,
            component = component,
            clipboard = clipboard,
            onDismiss = onDismiss,
        )
        MessageExtraAction.SaveToSaved -> SaveToSavedAction(
            message = message,
            state = state,
            component = component,
            onDismiss = onDismiss,
        )
        MessageExtraAction.ReplyElsewhere -> ReplyElsewhereDialog(
            message = message,
            state = state,
            component = component,
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun CopyMessageLinkAction(
    message: Message,
    state: DialogStore.State,
    component: DialogComponent,
    clipboard: androidx.compose.ui.platform.Clipboard,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val copiedText = stringResource(R.string.dialog_copy_link_done)
    LaunchedEffect(Unit) {
        val profile = (component.client.getProfile(state.chatId) as? Outcome.Ok)?.value
        val username = profile?.username?.takeIf { it.isNotBlank() }
        val topic = if (state.inForumTopic) "${state.threadTopId}/" else ""
        val link = if (username != null) {
            "https://t.me/$username/$topic${message.id.id}"
        } else {
            val channelId = -state.chatId.value - 1_000_000_000_000L
            "https://t.me/c/$channelId/$topic${message.id.id}"
        }
        clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("text", link)))
        android.widget.Toast.makeText(context, copiedText, android.widget.Toast.LENGTH_SHORT)
            .show()
        onDismiss()
    }
}

@Composable
private fun SaveToSavedAction(
    message: Message,
    state: DialogStore.State,
    component: DialogComponent,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val doneText = stringResource(R.string.dialog_save_to_saved_done)
    val failedText = stringResource(R.string.dialog_save_to_saved_failed)
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        val self = (component.client.getProfile(PeerId(0)) as? Outcome.Ok)?.value
        val result = if (self == null) {
            null
        } else {
            component.client.forwardMessage(state.chatId, message.id.id, self.id)
        }
        when (result) {
            is Outcome.Ok -> {
                android.widget.Toast.makeText(
                    context,
                    doneText,
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
                onDismiss()
            }
            is Outcome.Err -> error = result.message
            null -> error = ""
        }
    }
    error?.let { message ->
        AppAlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.dialog_save_to_saved)) },
            text = {
                Text(
                    if (message.isBlank()) {
                        failedText
                    } else {
                        "$failedText: $message"
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.dialog_action_close))
                }
            },
        )
    }
}

@Composable
private fun ReplyElsewhereDialog(
    message: Message,
    state: DialogStore.State,
    component: DialogComponent,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var chats by remember { mutableStateOf<List<Chat>?>(null) }
    var query by remember { mutableStateOf("") }
    var target by remember { mutableStateOf<Chat?>(null) }
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        when (val result = component.client.getChats()) {
            is Outcome.Ok -> chats = result.value.filter {
                it.id != state.chatId && !it.left && it.canSendPlain
            }
            is Outcome.Err -> error = result.message
        }
    }
    AppAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.dialog_reply_elsewhere_title)) },
        text = {
            Column {
                message.text?.takeIf { it.isNotBlank() }?.let { quote ->
                    Text(
                        text = quote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.size(12.dp))
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.dialog_reply_elsewhere_search)) },
                    singleLine = true,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.size(8.dp))
                val loaded = chats?.filter {
                    query.isBlank() || it.title.contains(query.trim(), ignoreCase = true)
                }
                when {
                    loaded == null && error == null ->
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    loaded != null && loaded.isEmpty() ->
                        Text(stringResource(R.string.dialog_reply_elsewhere_no_chats))
                    loaded != null -> {
                        val listState = rememberLazyListState()
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp).verticalFadingEdges(listState),
                            state = listState,
                        ) {
                            items(loaded, key = { it.id.value }) { chat ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !busy) { target = chat }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = chat.title,
                                        style = if (target?.id == chat.id) {
                                            MaterialTheme.typography.titleMedium
                                        } else {
                                            MaterialTheme.typography.bodyLarge
                                        },
                                        color = if (target?.id == chat.id) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.size(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(R.string.dialog_reply_elsewhere_text)) },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let { messageText ->
                    Spacer(Modifier.size(12.dp))
                    Text(
                        text = messageText,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && target != null && text.isNotBlank(),
                onClick = {
                    val destination = target ?: return@TextButton
                    busy = true
                    error = null
                    scope.launch {
                        val result = component.client.sendQuotedReply(
                            targetChatId = destination.id,
                            sourceChatId = state.chatId,
                            sourceMessageId = message.id.id,
                            quoteText = message.text.orEmpty(),
                            text = text.trim(),
                        )
                        busy = false
                        when (result) {
                            is Outcome.Ok -> onDismiss()
                            is Outcome.Err -> error = result.message
                        }
                    }
                },
            ) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                }
                Text(stringResource(R.string.dialog_reply_elsewhere_send))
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
private fun ReportMessageDialog(
    message: Message,
    state: DialogStore.State,
    component: DialogComponent,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sentText = stringResource(R.string.dialog_report_sent)
    val scope = rememberCoroutineScope()
    var flow by remember { mutableStateOf<ReportFlow?>(null) }
    var comment by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun step(option: ByteArray, text: String) {
        busy = true
        error = null
        scope.launch {
            when (
                val result = component.client.reportMessage(
                    state.chatId,
                    message.id.id,
                    option,
                    text,
                )
            ) {
                is Outcome.Ok -> when (val next = result.value) {
                    is ReportFlow.Reported -> {
                        android.widget.Toast.makeText(
                            context,
                            sentText,
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                        onDismiss()
                    }
                    else -> flow = next
                }
                is Outcome.Err -> error = result.message
            }
            busy = false
        }
    }

    LaunchedEffect(Unit) { step(ByteArray(0), "") }

    AppAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = {
            Text(
                (flow as? ReportFlow.ChooseOption)?.title?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.dialog_report_title),
            )
        },
        text = {
            Column(modifier = Modifier.heightIn(max = 420.dp)) {
                when (val current = flow) {
                    null -> if (error == null) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                    is ReportFlow.ChooseOption -> {
                        val listState = rememberLazyListState()
                        LazyColumn(
                            modifier = Modifier.verticalFadingEdges(listState),
                            state = listState,
                        ) {
                            items(current.options) { option ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !busy) {
                                            step(option.option, "")
                                        }
                                        .padding(vertical = 10.dp),
                                ) {
                                    Text(
                                        text = option.text,
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                }
                            }
                        }
                    }
                    is ReportFlow.AddComment -> {
                        Text(
                            text = stringResource(
                                if (current.optional) {
                                    R.string.dialog_report_comment_optional
                                } else {
                                    R.string.dialog_report_comment
                                },
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.size(8.dp))
                        OutlinedTextField(
                            value = comment,
                            onValueChange = { comment = it },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    is ReportFlow.Reported -> Unit
                }
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
                error?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            val current = flow
            if (current is ReportFlow.AddComment) {
                TextButton(
                    enabled = !busy && (current.optional || comment.isNotBlank()),
                    onClick = { step(current.option, comment.trim()) },
                ) {
                    Text(stringResource(R.string.dialog_report_action))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.dialog_action_cancel))
            }
        },
    )
}
