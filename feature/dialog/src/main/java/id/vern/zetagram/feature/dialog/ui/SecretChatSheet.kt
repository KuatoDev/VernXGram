package id.vern.zetagram.feature.dialog.ui

import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.vern.zetagram.core.ui.components.verticalScrollWithFadingEdges
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import id.vern.zetagram.core.ui.components.AppAlertDialog
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.common.SecretChatGateway
import id.vern.zetagram.core.models.SecretChatThread
import id.vern.zetagram.core.models.SecretMedia
import id.vern.zetagram.core.models.SecretThreadMessage
import id.vern.zetagram.core.models.StickerPack
import id.vern.zetagram.core.ui.components.AppModalSheet
import id.vern.zetagram.core.ui.components.PeerPickerRow
import id.vern.zetagram.feature.dialog.R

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
    knownPremium: Boolean? = null,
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
    var showStickers by remember { mutableStateOf(false) }
    var stickerPacks by remember { mutableStateOf<List<StickerPack>>(emptyList()) }
    var stickerPack by remember { mutableStateOf<StickerPack?>(null) }
    var stickerDocuments by remember { mutableStateOf<List<Long>>(emptyList()) }
    var recording by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordingFile by remember { mutableStateOf<File?>(null) }
    var recordingStartedAt by remember { mutableStateOf(0L) }
    val context = LocalContext.current
    val openChatId = thread?.chatId
    val latestIncomingId = thread?.messages?.lastOrNull { !it.outgoing }?.randomId
    LaunchedEffect(openChatId, latestIncomingId) {
        // Opening the chatroom is seeing it: a pending request clears its
        // chat-list unread here too, not only after Accept.
        if (openChatId != null) {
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

    val attachLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val chatId = thread?.chatId ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        run({
            val prepared = withContext(Dispatchers.IO) { prepareSecretMedia(context, uri) }
                ?: return@run Outcome.Err("SECRET_CHAT_FAILED:media_file_unreadable")
            val (media, file) = prepared
            val result = gateway.sendMedia(chatId, media, file.absolutePath, draft.trim())
            file.delete()
            result
        }, clearDraft = true)
    }
    val voicePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            error = "SECRET_CHAT_FAILED:voice_permission_denied"
            return@rememberLauncherForActivityResult
        }
        val dir = File(context.cacheDir, "secret_pick").apply { mkdirs() }
        val file = File(dir, "voice_${System.currentTimeMillis()}.m4a")
        val recorder = if (android.os.Build.VERSION.SDK_INT >= 31) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION") MediaRecorder()
        }
        runCatching {
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setOutputFile(file.absolutePath)
            recorder.prepare()
            recorder.start()
            recording = recorder
            recordingFile = file
            recordingStartedAt = System.currentTimeMillis()
        }.onFailure {
            recorder.release()
            file.delete()
            error = "SECRET_CHAT_FAILED:voice_record_failed"
        }
    }

    AppModalSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxHeight(0.92f),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight()) {
            CreationSheetHeader(
                title = stringResource(R.string.dialog_secret_chat),
            )
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Column(
                Modifier
                    .weight(1f)
                    .verticalScrollWithFadingEdges()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val shownError = error ?: thread?.lastError
                if (shownError != null) {
                    Text(
                        text = secretErrorText(shownError),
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
                        onAttach = { attachLauncher.launch(arrayOf("*/*")) },
                        recording = recording != null,
                        onVoice = {
                            val recorder = recording
                            if (recorder == null) {
                                voicePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                val file = recordingFile
                                val duration =
                                    ((System.currentTimeMillis() - recordingStartedAt) / 1000)
                                        .toInt().coerceAtLeast(1)
                                recording = null
                                recordingFile = null
                                runCatching { recorder.stop() }
                                recorder.release()
                                if (file != null) {
                                    run({
                                        val result = gateway.sendMedia(
                                            thread.chatId,
                                            SecretMedia(
                                                kind = "audio",
                                                mimeType = "audio/mp4",
                                                fileName = file.name,
                                                size = file.length(),
                                                duration = duration,
                                                voice = true,
                                            ),
                                            file.absolutePath,
                                            "",
                                        )
                                        file.delete()
                                        result
                                    })
                                }
                            }
                        },
                        showStickers = showStickers,
                        stickerPacks = stickerPacks,
                        stickerPack = stickerPack,
                        stickerDocuments = stickerPack
                            ?.sendableDocumentIds(knownPremium)
                            ?: stickerDocuments,
                        onToggleStickers = {
                            showStickers = !showStickers
                            if (showStickers && stickerPacks.isEmpty()) {
                                scope.launch {
                                    when (val result = gateway.stickerPacks()) {
                                        is Outcome.Ok -> stickerPacks = result.value
                                        is Outcome.Err -> error = result.message
                                    }
                                }
                            }
                        },
                        onStickerPack = { pack ->
                            stickerPack = pack
                            stickerDocuments = emptyList()
                            scope.launch {
                                when (val result = gateway.stickerPackDetail(pack)) {
                                    is Outcome.Ok -> {
                                        stickerPack = result.value
                                        stickerDocuments = result.value.previewDocumentIds
                                    }
                                    is Outcome.Err -> error = result.message
                                }
                            }
                        },
                        onSticker = { pack, documentId ->
                            if (knownPremium != false || !pack.isPremiumDocument(documentId)) {
                                run({
                                    gateway.sendSticker(
                                        thread.chatId, pack.id, pack.accessHash, documentId,
                                    )
                                })
                            }
                        },
                        onDownloadMedia = { message ->
                            run({ gateway.downloadMedia(thread.chatId, message.randomId) })
                        },
                    )
                }
                val otherRequested = requested.filter { it.chatId != thread?.chatId }
                if (otherRequested.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.dialog_secret_chat_requests),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    otherRequested.forEach { request ->
                        Column(Modifier.fillMaxWidth()) {
                            PeerPickerRow(
                                title = request.peerTitle,
                                enabled = !busy,
                            )
                            Row(
                                modifier = Modifier.padding(start = 76.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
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
    }
    if (showFingerprint && thread != null) {
        AppAlertDialog(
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
    onAttach: () -> Unit,
    recording: Boolean,
    onVoice: () -> Unit,
    showStickers: Boolean,
    stickerPacks: List<StickerPack>,
    stickerPack: StickerPack?,
    stickerDocuments: List<Long>,
    onToggleStickers: () -> Unit,
    onStickerPack: (StickerPack) -> Unit,
    onSticker: (StickerPack, Long) -> Unit,
    onDownloadMedia: (SecretThreadMessage) -> Unit,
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
            if (message.media != null) {
                SecretMediaContent(
                    message = message,
                    busy = busy,
                    onDownload = { onDownloadMedia(message) },
                )
            }
            if (message.text.isNotEmpty()) Text(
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
        val ttlLabels = SECRET_TTL_OPTIONS.map { ttl ->
            when (ttl) {
                0 -> stringResource(R.string.dialog_auto_delete_off)
                3_600 -> stringResource(R.string.dialog_topic_mute_1h)
                86_400 -> stringResource(R.string.dialog_auto_delete_1_day)
                else -> stringResource(R.string.dialog_media_ttl_seconds, ttl)
            }
        }
        val customTtlLabel = if (thread.ttlSeconds !in SECRET_TTL_OPTIONS) {
            val (labelRes, amount) = autoDeletePeriodLabel(thread.ttlSeconds)
            stringResource(labelRes, amount)
        } else {
            null
        }
        val ttlOptionLabels = ttlLabels + listOfNotNull(customTtlLabel)
        val ttlIndex = if (customTtlLabel != null) {
            ttlOptionLabels.lastIndex
        } else {
            SECRET_TTL_OPTIONS.indexOf(thread.ttlSeconds)
        }
        ChoiceDropdown(
            selectedLabel = ttlOptionLabels[ttlIndex],
            options = ttlOptionLabels,
            selectedIndex = ttlIndex,
            enabled = !busy,
            onSelect = { index ->
                if (index < SECRET_TTL_OPTIONS.size) {
                    onSetTtl(SECRET_TTL_OPTIONS[index])
                }
            },
        )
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
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(onClick = onAttach, enabled = !busy, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.dialog_secret_chat_attach))
            }
            OutlinedButton(onClick = onVoice, enabled = !busy, modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(
                        if (recording) {
                            R.string.dialog_secret_chat_voice_stop
                        } else {
                            R.string.dialog_secret_chat_voice
                        },
                    ),
                )
            }
            OutlinedButton(
                onClick = onToggleStickers,
                enabled = !busy,
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.dialog_secret_chat_sticker))
            }
        }
        if (showStickers) {
            if (stickerPack == null) {
                stickerPacks.forEach { pack ->
                    OutlinedButton(
                        onClick = { onStickerPack(pack) },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(pack.title)
                    }
                }
            } else {
                val pack = stickerPack
                stickerDocuments.chunked(4).forEach { row ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        row.forEach { documentId ->
                            Box(
                                Modifier
                                    .weight(1f)
                                    .clickable(enabled = !busy) {
                                        onSticker(pack, documentId)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                CustomEmojiGlyph(documentId = documentId, size = 56.dp)
                            }
                        }
                        repeat(4 - row.size) { Box(Modifier.weight(1f)) }
                    }
                }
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

@Composable
private fun SecretMediaContent(
    message: SecretThreadMessage,
    busy: Boolean,
    onDownload: () -> Unit,
) {
    val media = message.media ?: return
    val context = LocalContext.current
    val label = when (media.kind) {
        "photo" -> stringResource(R.string.dialog_secret_chat_media_photo)
        "video" -> stringResource(R.string.dialog_secret_chat_media_video)
        "audio" -> stringResource(R.string.dialog_secret_chat_media_voice)
        "external_document" -> stringResource(R.string.dialog_secret_chat_sticker)
        "geo", "venue" -> stringResource(R.string.dialog_secret_chat_media_location)
        "contact" -> stringResource(R.string.dialog_secret_chat_media_contact)
        else -> media.fileName.ifEmpty {
            stringResource(R.string.dialog_secret_chat_media_file)
        }
    }
    val bitmap = remember(message.localPath, media.thumb) {
        val local = message.localPath.takeIf { it.isNotEmpty() }
            ?.let { BitmapFactory.decodeFile(it) }
        local ?: media.thumb.takeIf { it.isNotEmpty() }
            ?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (bitmap != null && media.kind in listOf("photo", "video", "external_document")) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = label,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 240.dp),
            )
        }
        Text(
            text = buildString {
                append(label)
                if (media.alt.isNotEmpty()) append(" ").append(media.alt)
                if (media.duration > 0) append(" · ").append(media.duration).append("s")
                if (media.kind == "geo" || media.kind == "venue") {
                    append(" ").append(media.lat).append(", ").append(media.long)
                }
                if (media.kind == "contact") {
                    append(" ").append(media.firstName).append(" ")
                        .append(media.lastName).append(" ").append(media.phoneNumber)
                }
                if (media.kind == "venue" && media.venueTitle.isNotEmpty()) {
                    append(" ").append(media.venueTitle)
                }
                if (media.kind == "webpage") append(" ").append(media.url)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (message.outgoing) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
        val downloadable = media.kind in
            listOf("photo", "video", "document", "audio", "external_document")
        if (downloadable) {
            if (message.localPath.isEmpty()) {
                OutlinedButton(onClick = onDownload, enabled = !busy) {
                    Text(stringResource(R.string.dialog_secret_chat_download))
                }
            } else {
                OutlinedButton(
                    onClick = {
                        val file = File(message.localPath)
                        if (media.kind == "audio") {
                            runCatching {
                                MediaPlayer().apply {
                                    setDataSource(file.absolutePath)
                                    setOnCompletionListener { it.release() }
                                    prepare()
                                    start()
                                }
                            }
                        } else {
                            runCatching {
                                startViewFile(
                                    context,
                                    file,
                                    media.mimeType.ifEmpty { mimeFromName(file.name) },
                                )
                            }
                        }
                    },
                    enabled = !busy,
                ) {
                    Text(stringResource(R.string.dialog_secret_chat_open))
                }
            }
        }
    }
}

/**
 * Every failure that can reach this sheet as human text. Raw native or
 * server codes never reach the user; anything unmapped falls back to a
 * generic sentence.
 */
@Composable
private fun secretErrorText(error: String): String = when {
    error.contains("voice_permission_denied") ->
        stringResource(R.string.dialog_secret_chat_error_voice_permission)
    error.contains("voice_record_failed") ->
        stringResource(R.string.dialog_secret_chat_error_voice_record)
    error.contains("media_file_unreadable") || error.contains("media_file_empty") ->
        stringResource(R.string.dialog_secret_chat_error_media_unreadable)
    error.contains("media_storage_missing") ||
        error.contains("media_download_write_failed") ||
        error.contains("storage_commit_failed") ->
        stringResource(R.string.dialog_secret_chat_error_storage)
    error.contains("media_upload_part_rejected") ->
        stringResource(R.string.dialog_secret_chat_error_media_upload)
    error.contains("media_cdn_redirect_unsupported") ->
        stringResource(R.string.dialog_secret_chat_error_media_cdn)
    error.contains("media_too_large_for_peer_layer") ->
        stringResource(R.string.dialog_secret_chat_error_media_too_large)
    error.contains("media_sticker_unsupported_at_peer_layer") ->
        stringResource(R.string.dialog_secret_chat_sticker_too_old)
    error.contains("media_venue_unsupported_at_peer_layer") ||
        error.contains("media_webpage_unsupported_at_peer_layer") ||
        error.contains("service_action_unsupported") ->
        stringResource(R.string.dialog_secret_chat_error_unsupported_peer)
    error.contains("media_file_missing") ||
        error.contains("media_missing_for_file") ||
        error.contains("media_file_fingerprint_mismatch") ||
        error.contains("media_file_key_invalid") ||
        error.contains("media_file_size_invalid") ||
        error.contains("media_kind_unknown") ||
        error.contains("sticker_document_not_found") ||
        error.contains("sticker_set_not_modified") ||
        error.contains("FILE_MIGRATE") ->
        stringResource(R.string.dialog_secret_chat_media_failed)
    error.contains("peer_layer_below_minimum") ->
        stringResource(R.string.dialog_secret_chat_peer_too_old)
    error.contains("peer_layer_newer_than_supported") ->
        stringResource(R.string.dialog_secret_chat_error_peer_newer)
    error.contains("unavailable") ->
        stringResource(R.string.dialog_secret_chat_error_unavailable)
    error.contains("unknown_chat") || error.contains("unknown_message") ->
        stringResource(R.string.dialog_secret_chat_error_unknown_chat)
    error.contains("flush_failed") ->
        stringResource(R.string.dialog_secret_chat_error_not_sent)
    error.contains("send_not_active") ||
        error.contains("process_not_active") ||
        error.contains("set_ttl_not_active") ||
        error.contains("message_before_accept") ||
        error.contains("not_requested") ||
        error.contains("accept_not_requested") ||
        error.contains("request_no_state") ||
        error.contains("accept_no_state") ||
        error.contains("handshake_state_missing") ->
        stringResource(R.string.dialog_secret_chat_error_not_active)
    error.contains("rekey_") ->
        stringResource(R.string.dialog_secret_chat_error_rekey)
    error.contains("request_in_progress") ||
        error.contains("request_not_preparing") ||
        error.contains("request_unexpected_state") ||
        error.contains("accept_not_accepting") ||
        error.contains("accept_unexpected_state") ||
        error.contains("update_unknown_state") ||
        error.contains("duplicate_seq_no") ||
        error.contains("seq_gap") ||
        error.contains("seq_parity_invalid") ||
        error.contains("in_seq_") ||
        error.contains("resend_history_unavailable") ->
        stringResource(R.string.dialog_secret_chat_error_out_of_sync)
    error.contains("FLOOD_WAIT") ->
        stringResource(R.string.dialog_secret_chat_error_flood)
    error.contains("AUTH_KEY") ||
        error.contains("session invalidated") ||
        error.contains("SESSION_REVOKED") ||
        error.contains("SESSION_EXPIRED") ->
        stringResource(R.string.dialog_secret_chat_error_session)
    error.contains("connection", ignoreCase = true) ||
        error.contains("network", ignoreCase = true) ||
        error.contains("timeout", ignoreCase = true) ||
        error.contains("transport", ignoreCase = true) ->
        stringResource(R.string.dialog_secret_chat_error_network)
    error.contains("dh_") ||
        error.contains("handshake_") ||
        error.contains("accept_fingerprint_mismatch") ||
        error.contains("key_missing") ||
        error.contains("key_fingerprint_unknown") ||
        error.contains("msg_key") ||
        error.contains("payload_") ||
        error.contains("aes_") ||
        error.contains("random_unavailable") ||
        error.contains("state_corrupt") ||
        error.contains("state_serialize") ||
        error.contains("state_version_unsupported") ||
        error.contains("process_chat_mismatch") ||
        error.contains("update_chat_mismatch") ||
        error.contains("discard_chat_id_invalid") ||
        error.contains("peer_not_user") ||
        error.contains("set_ttl_invalid") ||
        error.contains("send_empty_text") ||
        error.contains("abort_key_queue_failed") ->
        stringResource(R.string.dialog_secret_chat_error_security)
    else -> stringResource(R.string.dialog_secret_chat_error_generic)
}

private class SecretThumb(val bytes: ByteArray, val width: Int, val height: Int)

/** JPEG thumb capped at 90px on the long side, with its real dimensions. */
private fun scaledThumb(bitmap: Bitmap): SecretThumb {
    val maxSide = 90
    val scale = maxSide.toFloat() / maxOf(bitmap.width, bitmap.height).coerceAtLeast(1)
    val scaled = if (scale < 1f) {
        Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1),
            true,
        )
    } else {
        bitmap
    }
    val out = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, 70, out)
    return SecretThumb(out.toByteArray(), scaled.width, scaled.height)
}

/** Copy a picked document into cache and describe it as secret media. */
private fun prepareSecretMedia(context: Context, uri: Uri): Pair<SecretMedia, File>? {
    val resolver = context.contentResolver
    var name = "file"
    resolver.query(uri, null, null, null, null)?.use { cursor ->
        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (index >= 0 && cursor.moveToFirst()) {
            name = cursor.getString(index) ?: name
        }
    }
    val mime = resolver.getType(uri) ?: mimeFromName(name)
    val dir = File(context.cacheDir, "secret_pick").apply { mkdirs() }
    val safeName = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
    val file = File(dir, "${System.currentTimeMillis()}_$safeName")
    val copied = runCatching {
        resolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        } ?: return null
    }.isSuccess
    if (!copied || file.length() == 0L) {
        file.delete()
        return null
    }
    val media = when {
        mime.startsWith("image/") -> {
            val bitmap = BitmapFactory.decodeFile(file.absolutePath)
            val thumb = bitmap?.let { scaledThumb(it) }
            // decryptedMessageMediaPhoto is a plain still image; gif,
            // webp, heic and friends keep their real format (and any
            // animation) only as a document.
            val photo = bitmap != null && mime in listOf("image/jpeg", "image/png")
            SecretMedia(
                kind = if (photo) "photo" else "document",
                mimeType = mime,
                fileName = name,
                size = file.length(),
                width = bitmap?.width ?: 0,
                height = bitmap?.height ?: 0,
                thumb = thumb?.bytes ?: ByteArray(0),
                thumbW = thumb?.width ?: 0,
                thumbH = thumb?.height ?: 0,
                animated = mime == "image/gif",
            )
        }
        mime.startsWith("video/") -> {
            val retriever = MediaMetadataRetriever()
            val (duration, width, height, thumb) = runCatching {
                retriever.setDataSource(file.absolutePath)
                val durationMs = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                val w = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull() ?: 0
                val h = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull() ?: 0
                val frame = retriever.getFrameAtTime(0)
                Quad((durationMs / 1000).toInt(), w, h, frame?.let { scaledThumb(it) })
            }.getOrElse { Quad(0, 0, 0, null) }
            retriever.release()
            SecretMedia(
                kind = "video",
                mimeType = mime,
                fileName = name,
                size = file.length(),
                width = width,
                height = height,
                duration = duration,
                thumb = thumb?.bytes ?: ByteArray(0),
                thumbW = thumb?.width ?: 0,
                thumbH = thumb?.height ?: 0,
            )
        }
        mime.startsWith("audio/") -> SecretMedia(
            kind = "audio",
            mimeType = mime,
            fileName = name,
            size = file.length(),
            voice = true,
        )
        else -> SecretMedia(
            kind = "document",
            mimeType = mime,
            fileName = name,
            size = file.length(),
        )
    }
    return media to file
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
