package org.monogram.feature.dialog.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.monogram.core.common.Outcome
import org.monogram.core.common.SecretChatGateway
import org.monogram.core.models.SecretChatThread
import org.monogram.core.ui.components.AppModalSheet
import org.monogram.feature.dialog.R

private val SECRET_TTL_OPTIONS = listOf(0, 5, 30, 60, 3_600, 86_400)

/**
 * Secret chat with this peer: create/accept/discard the DH handshake, send
 * encrypted text, set the self-destruct timer, and verify the key
 * fingerprint. Every failure shows its named error; nothing is faked.
 */
@Composable
internal fun SecretChatSheet(
    gateway: SecretChatGateway,
    peerUserId: Long,
    peerTitle: String,
    onDismiss: () -> Unit,
) {
    val threads by gateway.threads.collectAsStateWithLifecycle()
    val thread = threads.lastOrNull {
        it.peerUserId == peerUserId && it.status != "discarded"
    }
    val requested = threads.filter { it.status == "requested" }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf("") }
    var showFingerprint by remember { mutableStateOf(false) }
    val openChatId = thread?.chatId
    val latestIncomingId = thread?.messages?.lastOrNull { !it.outgoing }?.randomId
    LaunchedEffect(openChatId, latestIncomingId) {
        if (openChatId != null && thread?.status == "active") {
            gateway.markRead(openChatId)
        }
    }

    fun run(action: suspend () -> Outcome<Unit>, clearDraft: Boolean = false) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            when (val result = action()) {
                is Outcome.Ok -> if (clearDraft) draft = ""
                is Outcome.Err -> error = result.message
            }
            busy = false
        }
    }

    AppModalSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.fillMaxWidth()) {
            CreationSheetHeader(
                title = stringResource(R.string.dialog_secret_chat),
                onDismiss = onDismiss,
            )
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Column(
                Modifier
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val shownError = error ?: thread?.lastError
                if (shownError != null) {
                    Text(
                        text = stringResource(R.string.dialog_secret_chat_failed, shownError),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (thread == null) {
                    Text(
                        text = stringResource(R.string.dialog_secret_chat_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = { run({ gateway.create(peerUserId, peerTitle) }) },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.dialog_secret_chat_create))
                    }
                } else {
                    SecretThreadContent(
                        thread = thread,
                        busy = busy,
                        draft = draft,
                        onDraftChange = { draft = it },
                        onAccept = { run({ gateway.accept(thread.chatId) }) },
                        onDiscard = { run({ gateway.discard(thread.chatId) }) },
                        onSend = {
                            run({ gateway.sendText(thread.chatId, draft.trim()) }, clearDraft = true)
                        },
                        onSetTtl = { ttl -> run({ gateway.setTtl(thread.chatId, ttl) }) },
                        onShowFingerprint = { showFingerprint = true },
                    )
                }
                val otherRequested = requested.filter { it.chatId != thread?.chatId }
                if (otherRequested.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.dialog_secret_chat_requests),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    otherRequested.forEach { request ->
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(request.peerTitle, Modifier.weight(1f))
                            Button(
                                onClick = { run({ gateway.accept(request.chatId) }) },
                                enabled = !busy,
                            ) {
                                Text(stringResource(R.string.dialog_secret_chat_accept))
                            }
                            OutlinedButton(
                                onClick = { run({ gateway.discard(request.chatId) }) },
                                enabled = !busy,
                            ) {
                                Text(stringResource(R.string.dialog_secret_chat_discard))
                            }
                        }
                    }
                }
            }
        }
    }
    if (showFingerprint && thread != null) {
        AlertDialog(
            onDismissRequest = { showFingerprint = false },
            title = { Text(stringResource(R.string.dialog_secret_chat_fingerprint)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        thread.fingerprintHex.ifEmpty {
                            stringResource(R.string.dialog_secret_chat_fingerprint_pending)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        stringResource(R.string.dialog_secret_chat_fingerprint_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showFingerprint = false }) {
                    Text(stringResource(R.string.dialog_secret_chat_close))
                }
            },
        )
    }
}

@Composable
private fun SecretThreadContent(
    thread: SecretChatThread,
    busy: Boolean,
    draft: String,
    onDraftChange: (String) -> Unit,
    onAccept: () -> Unit,
    onDiscard: () -> Unit,
    onSend: () -> Unit,
    onSetTtl: (Int) -> Unit,
    onShowFingerprint: () -> Unit,
) {
    Text(
        text = stringResource(
            when (thread.status) {
                "waiting", "accepting" -> R.string.dialog_secret_chat_waiting
                "requested" -> R.string.dialog_secret_chat_requested
                "active" -> R.string.dialog_secret_chat_active
                else -> R.string.dialog_secret_chat_discarded
            },
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (thread.status == "waiting" || thread.status == "accepting") {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
        }
    }
    if (thread.status == "requested" || thread.status == "accepting") {
        Button(onClick = onAccept, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.dialog_secret_chat_accept))
        }
    }
    if (thread.status == "active") {
        thread.messages.forEach { message ->
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyLarge,
                color = if (message.outgoing) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.fillMaxWidth(),
            )
            if (message.ttlSeconds > 0) {
                Text(
                    text = stringResource(
                        R.string.dialog_secret_chat_message_ttl,
                        message.ttlSeconds,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = stringResource(R.string.dialog_secret_chat_ttl),
            style = MaterialTheme.typography.titleSmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SECRET_TTL_OPTIONS.forEach { ttl ->
                FilterChip(
                    selected = thread.ttlSeconds == ttl,
                    onClick = { onSetTtl(ttl) },
                    enabled = !busy,
                    label = {
                        Text(
                            if (ttl == 0) {
                                stringResource(R.string.dialog_auto_delete_off)
                            } else {
                                stringResource(R.string.dialog_media_ttl_seconds, ttl)
                            },
                        )
                    },
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = onDraftChange,
                label = { Text(stringResource(R.string.dialog_secret_chat_message)) },
                enabled = !busy,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = onSend, enabled = !busy && draft.isNotBlank()) {
                Text(stringResource(R.string.dialog_secret_chat_send))
            }
        }
        OutlinedButton(
            onClick = onShowFingerprint,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.dialog_secret_chat_fingerprint))
        }
    }
    if (thread.status != "discarded") {
        OutlinedButton(onClick = onDiscard, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.dialog_secret_chat_discard))
        }
    }
}
