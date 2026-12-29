package id.vern.zetagram.feature.chats.ui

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.ui.components.AppModalSheet
import id.vern.zetagram.core.ui.components.verticalFadingEdges
import id.vern.zetagram.feature.chats.ChatsStore
import id.vern.zetagram.feature.chats.R
import id.vern.zetagram.feature.chats.chatPreviewBody
import java.text.DateFormat
import java.util.Date

/**
 * Read-only peek at a chat's recent messages from the long-press menu. Opening the sheet
 * loads history without opening the dialog, so nothing is marked read.
 */
@Composable
internal fun ChatPreviewSheet(
    preview: ChatsStore.ChatPreview,
    texts: ChatListTexts,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onOpenChat: () -> Unit,
) {
    AppModalSheet(onDismissRequest = onDismiss) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 12.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = preview.chat.title.ifBlank { texts.untitled },
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onOpenChat) {
                Text(stringResource(R.string.chats_preview_open))
            }
        }
        when {
            preview.loading -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 32.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    Text(
                        text = stringResource(R.string.chats_preview_loading),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            preview.error != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                ) {
                    Text(
                        text = stringResource(R.string.chats_preview_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onRetry) {
                        Text(stringResource(R.string.chats_preview_retry))
                    }
                }
            }

            preview.messages.isEmpty() -> {
                Text(
                    text = stringResource(R.string.chats_preview_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 32.dp),
                )
            }

            else -> {
                val listState = rememberLazyListState()
                LaunchedEffect(preview.messages.size) {
                    if (preview.messages.isNotEmpty()) {
                        listState.scrollToItem(preview.messages.lastIndex)
                    }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 480.dp)
                        .padding(horizontal = 16.dp).verticalFadingEdges(listState),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(
                        items = preview.messages,
                        key = { it.id.id },
                    ) { message ->
                        PreviewBubble(message = message, texts = texts)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun PreviewBubble(
    message: Message,
    texts: ChatListTexts,
) {
    val timeFormat = remember { DateFormat.getTimeInstance(DateFormat.SHORT) }
    val fallback = stringResource(R.string.chats_preview_message)
    Box(modifier = Modifier.fillMaxWidth()) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (message.outgoing) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            modifier = Modifier
                .align(if (message.outgoing) Alignment.CenterEnd else Alignment.CenterStart)
                .widthIn(max = 320.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (!message.outgoing && !message.senderName.isNullOrBlank()) {
                    Text(
                        text = message.senderName.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = chatPreviewBody(message, texts::mediaLabel, fallback),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (message.date > 0) {
                    Text(
                        text = timeFormat.format(Date(message.date * 1000L)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.End),
                    )
                }
            }
        }
    }
}
