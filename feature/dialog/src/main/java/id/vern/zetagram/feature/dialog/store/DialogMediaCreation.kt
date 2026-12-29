package id.vern.zetagram.feature.dialog.store

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import id.vern.zetagram.core.common.AppLog
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.ForumIo
import id.vern.zetagram.core.models.TextEntities
import id.vern.zetagram.feature.dialog.MediaCreationAction
import id.vern.zetagram.feature.dialog.MediaCreationState
import id.vern.zetagram.feature.dialog.MediaCreationSurface
import id.vern.zetagram.feature.dialog.localMediaPath
import id.vern.zetagram.feature.dialog.R
import id.vern.zetagram.feature.dialog.releaseAttachCopy

internal fun DialogExecutor.mediaCreationState(): MediaCreationState = snapshot().mediaCreation

internal fun DialogExecutor.updateMediaCreation(
    transform: (MediaCreationState) -> MediaCreationState,
) {
    emit(Msg.MediaCreation(transform(mediaCreationState())))
}

/** Collect real native upload progress into state for the percent display. */
internal fun DialogExecutor.observeUploadProgress() {
    client.uploadProgress()
        .onEach { event ->
            val messages = snapshot().messages
            val pending = messages.any { it.pending && it.randomId == event.randomId }
            val creation = mediaCreationState()
            val known = creation.uploadProgress.containsKey(event.randomId) ||
                creation.stickerUploadRandomId == event.randomId
            if (pending || known) {
                updateMediaCreation { state ->
                    // Percent dies with its message: only the sticker upload
                    // and still-pending messages keep an entry. A message
                    // that vanished (deleted, failed, or sent) never leaves
                    // a stuck bar behind.
                    val alive = state.uploadProgress.filterKeys { randomId ->
                        randomId == state.stickerUploadRandomId ||
                            messages.any { it.pending && it.randomId == randomId }
                    }
                    state.copy(
                        uploadProgress = if (event.percent >= 100) {
                            alive - event.randomId
                        } else {
                            alive + (event.randomId to event)
                        },
                    )
                }
            }
        }
        .launchIn(work)
}

/**
 * Drop percent entries whose message is gone or no longer pending, so a
 * deleted/failed/sent message never leaves a stuck bar. Called on dialog
 * state changes, not only on the next progress event.
 */
internal fun DialogExecutor.pruneUploadProgress() {
    val creation = mediaCreationState()
    if (creation.uploadProgress.isEmpty()) return
    val messages = snapshot().messages
    val alive = creation.uploadProgress.filterKeys { randomId ->
        randomId == creation.stickerUploadRandomId ||
            messages.any { it.pending && it.randomId == randomId }
    }
    if (alive.size != creation.uploadProgress.size) {
        updateMediaCreation { it.copy(uploadProgress = alive) }
    }
}

internal fun DialogExecutor.clearUploadProgress(randomIds: Collection<Long>) {
    if (randomIds.isEmpty()) return
    updateMediaCreation { state ->
        state.copy(uploadProgress = state.uploadProgress - randomIds.toSet())
    }
}

private fun DialogExecutor.failMediaCreation(errorRes: Int, vararg args: Any) {
    updateMediaCreation {
        it.copy(
            surface = MediaCreationSurface.None,
            error = null,
            errorRes = errorRes,
            errorArgs = args.toList(),
        )
    }
}

internal fun DialogExecutor.acceptMediaCreation(action: MediaCreationAction) {
    when (action) {
        is MediaCreationAction.Open -> {
            updateMediaCreation {
                it.copy(
                    surface = action.surface,
                    error = null,
                    editorItems = action.editorItems,
                )
            }
            if (action.surface == MediaCreationSurface.Effects) loadEffects()
        }

        MediaCreationAction.Close -> updateMediaCreation {
            it.copy(surface = MediaCreationSurface.None)
        }

        MediaCreationAction.LoadEffects -> loadEffects()

        is MediaCreationAction.SendWithEffect -> sendWithEffect(action)

        is MediaCreationAction.Transcribe -> transcribe(action.messageId)

        is MediaCreationAction.CreateStickerSet -> createStickerSet(action)

        is MediaCreationAction.AddStickerToSet -> addStickerToSet(action)

        is MediaCreationAction.SendRecorded -> sendRecorded(action)

        MediaCreationAction.ClearError -> updateMediaCreation {
            it.copy(
                error = null,
                errorRes = null,
                errorArgs = emptyList(),
                transcriptionErrorRes = null,
                transcriptionErrorDetail = null,
                effectsError = null,
                stickerError = null,
                createdStickerSet = null,
            )
        }
    }
}

private fun DialogExecutor.loadEffects() {
    if (mediaCreationState().effectsLoading) return
    updateMediaCreation { it.copy(effectsLoading = true, effectsError = null) }
    work.launch {
        when (val result = client.getAvailableEffects()) {
            is Outcome.Ok -> updateMediaCreation {
                it.copy(effects = result.value, effectsLoading = false)
            }

            is Outcome.Err -> updateMediaCreation {
                it.copy(effectsLoading = false, effectsError = result.telegramError)
            }
        }
    }
}

private fun DialogExecutor.transcribe(messageId: Int) {
    if (messageId <= 0) return
    updateMediaCreation {
        it.copy(
            surface = MediaCreationSurface.Transcription,
            transcription = null,
            transcriptionLoading = true,
            transcriptionError = null,
            transcriptionMessageId = messageId,
            transcriptionErrorRes = null,
            transcriptionErrorDetail = null,
        )
    }
    work.launch {
        fun current(): Boolean {
            val state = mediaCreationState()
            return state.surface == MediaCreationSurface.Transcription &&
                state.transcriptionMessageId == messageId
        }
        try {
            // The server may answer pending; poll the same method until the
            // text lands or the surface closes. No invented progress. Every
            // update is guarded by messageId so a stale poll for a previous
            // voice message can never overwrite the current one.
            repeat(30) {
                if (!current()) return@launch
                when (val result = client.transcribeAudio(chatId, messageId)) {
                    is Outcome.Ok -> {
                        if (!current()) return@launch
                        updateMediaCreation {
                            it.copy(
                                transcription = result.value,
                                transcriptionLoading = result.value.pending,
                            )
                        }
                        if (!result.value.pending) return@launch
                    }

                    is Outcome.Err -> {
                        if (!current()) return@launch
                        updateMediaCreation {
                            it.copy(
                                transcriptionLoading = false,
                                transcriptionError = result.telegramError,
                            )
                        }
                        return@launch
                    }
                }
                delay(2_000)
            }
            if (current()) {
                updateMediaCreation {
                    it.copy(
                        transcriptionLoading = false,
                        transcriptionErrorRes =
                            R.string.dialog_mc_transcription_timeout_failed,
                    )
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            AppLog.warn("dialog", "transcription failed")
            if (current()) {
                updateMediaCreation {
                    it.copy(
                        transcriptionLoading = false,
                        transcriptionErrorRes =
                            R.string.dialog_mc_transcription_failed_detail,
                        transcriptionErrorDetail = error.message ?: error.javaClass.simpleName,
                    )
                }
            }
        }
    }
}

private fun DialogExecutor.sendWithEffect(action: MediaCreationAction.SendWithEffect) {
    val current = snapshot()
    if (!current.canSendComposerContent || current.sending) {
        failMediaCreation(R.string.dialog_mc_send_unavailable_failed)
        return
    }
    val attach = current.pendingAttach
    if (attach.isNotEmpty()) {
        if (attach.size > 10 || attach.any { it.kind !in setOf("photo", "video", "document") }) {
            failMediaCreation(R.string.dialog_mc_effect_media_invalid_failed)
            return
        }
        if (attach.size > 1 &&
            attach.any { it.kind == "document" } &&
            attach.any { it.kind != "document" }
        ) {
            // Telegram albums cannot mix photo/video with documents
            // (MEDIA_GROUPED_INVALID); fail by name and keep the staged
            // attachments instead of clearing them into a doomed send.
            failMediaCreation(R.string.dialog_mc_effect_album_mixed_failed)
            return
        }
        updateMediaCreation { it.copy(surface = MediaCreationSurface.None) }
        emit(Msg.PendingAttach(emptyList()))
        if (snapshot().draft == current.draft) applyDraft("")
        sendMediaWithEffect(attach, action.text, action.effectId, current)
        return
    }
    val text = action.text.trim()
    if (text.isEmpty()) {
        failMediaCreation(R.string.dialog_mc_effect_empty_failed)
        return
    }
    if (!current.canSendPlain) {
        failMediaCreation(R.string.dialog_mc_send_unavailable_failed)
        return
    }
    updateMediaCreation { it.copy(surface = MediaCreationSurface.None) }
    val (replyId, topId) = ForumIo.sendReplyIds(threadTopMsgId, current.composerReplyId)
    val pendingId = pendingMessageId()
    val randomId = pendingRandomId()
    if (snapshot().draft == current.draft || snapshot().draft == action.text) applyDraft("")
    setComposerReply(null)
    val pending = id.vern.zetagram.core.models.Message(
        id = id.vern.zetagram.core.models.MessageId(chatId, pendingId),
        senderId = null,
        text = text,
        date = System.currentTimeMillis() / 1000,
        outgoing = true,
        pending = true,
        randomId = randomId,
        replyQuote = current.replyTo?.text,
        replyToMsgId = replyId.takeIf { it > 0 },
        replyToTopId = topId.takeIf { it > 0 },
        forumTopic = ForumIo.historyThreadId(threadTopMsgId) > 0,
        entities = current.draftEntities,
    )
    emit(Msg.Append(pending))
    work.launch {
        warmup?.upsertMessages(listOf(pending))
        val wire = prepareDraftPayload(text, current)
        when (
            val result = client.sendTextWithEffect(
                chatId,
                wire.text,
                replyId,
                topId,
                TextEntities.serialize(wire.entities),
                randomId,
                action.effectId,
                webpageUrlForSend(wire.text, current),
            )
        ) {
            is Outcome.Ok -> replaceOutgoing(
                pendingId,
                result.value.copy(
                    entities = result.value.entities.ifEmpty { wire.entities },
                ),
                randomId,
            )

            is Outcome.Err -> failOrKeepOutgoing(pendingId, result.telegramError)
        }
    }
}

private fun DialogExecutor.sendMediaWithEffect(
    items: List<id.vern.zetagram.core.models.UploadItem>,
    caption: String,
    effectId: Long,
    current: id.vern.zetagram.feature.dialog.DialogStore.State,
) {
    val (replyId, topId) = ForumIo.sendReplyIds(threadTopMsgId, current.composerReplyId)
    setComposerReply(null)
    val groupedId = if (items.size > 1) pendingRandomId() else null
    val uploads = items.mapIndexed { index, item ->
        val randomId = pendingRandomId()
        val itemCaption = if (index == 0) {
            caption.ifBlank { item.caption }
        } else {
            item.caption
        }
        val entities = if (index == 0 && caption.isNotBlank()) {
            current.draftEntities
        } else {
            item.captionEntities
        }
        item.copy(
            caption = itemCaption,
            captionEntities = entities,
            randomId = randomId,
        )
    }
    val pendings = uploads.mapIndexed { index, item ->
        val file = java.io.File(item.path)
        pendingOutgoing(
            path = item.path,
            kind = item.kind,
            caption = item.caption.ifBlank { null },
            fileName = item.fileName.ifBlank { file.name },
            fileSize = file.length().takeIf { it > 0L },
            duration = item.duration,
            width = item.width,
            height = item.height,
            randomId = item.randomId,
            groupedId = groupedId,
            reply = current.replyTo.takeIf { index == 0 },
            replyMessageId = current.composerReplyId,
            entities = item.captionEntities,
        )
    }
    pendings.forEach { emit(Msg.Append(it)) }
    work.launch {
        warmup?.upsertMessages(pendings)
        when (
            val result = withUploadActivity(uploads.first().kind, album = uploads.size > 1) {
                client.sendMediaItems(
                    chatId,
                    uploads,
                    replyId,
                    topId,
                    effectId,
                )
            }
        ) {
            is Outcome.Ok -> {
                clearUploadProgress(uploads.map { it.randomId })
                if (result.value.size != pendings.size) {
                    failMediaCreation(
                        R.string.dialog_mc_effect_result_count_failed,
                        result.value.size,
                        pendings.size,
                    )
                    pendings.forEach {
                        failOrKeepOutgoing(
                            it.id.id,
                            id.vern.zetagram.core.common.telegram.TelegramError.parse(
                                "FAILED_MEDIA_EFFECT_RESULT_COUNT",
                            ),
                        )
                    }
                } else {
                    pendings.zip(result.value).forEach { (pending, sent) ->
                        replaceOutgoing(pending.id.id, sent, pending.randomId)
                    }
                }
            }

            is Outcome.Err -> {
                clearUploadProgress(uploads.map { it.randomId })
                pendings.forEach {
                    failOrKeepOutgoing(it.id.id, result.telegramError)
                }
            }
        }
    }
}

private fun DialogExecutor.sendRecorded(action: MediaCreationAction.SendRecorded) {
    val current = snapshot()
    val item = action.item
    if (!current.canSendComposerContent || current.sending) {
        failMediaCreation(R.string.dialog_mc_send_unavailable_failed)
        return
    }
    if (item.kind !in setOf("voice", "video_note")) {
        failMediaCreation(R.string.dialog_mc_recorded_invalid_failed)
        return
    }
    val file = java.io.File(item.path)
    if (!file.isFile) {
        failMediaCreation(R.string.dialog_mc_recorded_missing_failed)
        return
    }
    if (file.length() <= 0L) {
        failMediaCreation(R.string.dialog_mc_recorded_empty_failed)
        return
    }
    updateMediaCreation { it.copy(surface = MediaCreationSurface.None) }
    val (replyId, topId) = ForumIo.sendReplyIds(threadTopMsgId, current.composerReplyId)
    setComposerReply(null)
    val randomId = pendingRandomId()
    val pending = pendingOutgoing(
        path = item.path,
        kind = item.kind,
        caption = null,
        fileName = item.fileName.ifBlank { file.name },
        fileSize = file.length(),
        duration = item.duration,
        width = item.width,
        height = item.height,
        randomId = randomId,
        groupedId = null,
        reply = current.replyTo,
        replyMessageId = current.composerReplyId,
        entities = emptyList(),
    )
    emit(Msg.Append(pending))
    work.launch {
        warmup?.upsertMessages(listOf(pending))
        when (
            val result = withUploadActivity(item.kind) {
                client.sendMediaItems(
                    chatId,
                    listOf(item.copy(randomId = randomId)),
                    replyId,
                    topId,
                    null,
                    action.waveform,
                )
            }
        ) {
            is Outcome.Ok -> {
                clearUploadProgress(listOf(randomId))
                val sent = result.value.firstOrNull()
                if (sent != null) {
                    replaceOutgoing(pending.id.id, sent, randomId)
                } else {
                    failMediaCreation(R.string.dialog_mc_recorded_result_missing_failed)
                    failOrKeepOutgoing(
                        pending.id.id,
                        id.vern.zetagram.core.common.telegram.TelegramError.parse(
                            "FAILED_RECORDED_RESULT_MISSING",
                        ),
                    )
                }
            }

            is Outcome.Err -> {
                clearUploadProgress(listOf(randomId))
                failOrKeepOutgoing(pending.id.id, result.telegramError)
            }
        }
        if (snapshot().messages.none { localMediaPath(it.mediaCacheKey) == item.path }) {
            releaseAttachCopy(item.path)
        }
    }
}

private fun DialogExecutor.createStickerSet(action: MediaCreationAction.CreateStickerSet) {
    if (mediaCreationState().stickerBusy) return
    val randomId = pendingRandomId()
    updateMediaCreation {
        it.copy(stickerBusy = true, stickerError = null, stickerUploadRandomId = randomId)
    }
    work.launch {
        when (
            val result = client.createStickerSet(
                title = action.title,
                shortName = action.shortName,
                path = action.path,
                mimeType = action.mimeType,
                emoji = action.emoji,
                emojis = action.emojis,
                randomId = randomId,
            )
        ) {
            is Outcome.Ok -> updateMediaCreation {
                it.copy(
                    stickerBusy = false,
                    stickerUploadRandomId = null,
                    uploadProgress = it.uploadProgress - randomId,
                    createdStickerSet = result.value,
                    surface = MediaCreationSurface.None,
                )
            }

            is Outcome.Err -> updateMediaCreation {
                it.copy(
                    stickerBusy = false,
                    stickerError = result.telegramError,
                    stickerUploadRandomId = null,
                    uploadProgress = it.uploadProgress - randomId,
                )
            }
        }
    }
}

private fun DialogExecutor.addStickerToSet(action: MediaCreationAction.AddStickerToSet) {
    if (mediaCreationState().stickerBusy) return
    val randomId = pendingRandomId()
    updateMediaCreation {
        it.copy(stickerBusy = true, stickerError = null, stickerUploadRandomId = randomId)
    }
    work.launch {
        when (
            val result = client.addStickerToSet(
                setId = action.setId,
                setAccessHash = action.setAccessHash,
                shortName = action.shortName,
                path = action.path,
                mimeType = action.mimeType,
                emoji = action.emoji,
                emojis = action.emojis,
                randomId = randomId,
            )
        ) {
            is Outcome.Ok -> updateMediaCreation {
                it.copy(
                    stickerBusy = false,
                    stickerUploadRandomId = null,
                    uploadProgress = it.uploadProgress - randomId,
                    createdStickerSet = result.value,
                    surface = MediaCreationSurface.None,
                )
            }

            is Outcome.Err -> updateMediaCreation {
                it.copy(
                    stickerBusy = false,
                    stickerError = result.telegramError,
                    stickerUploadRandomId = null,
                    uploadProgress = it.uploadProgress - randomId,
                )
            }
        }
    }
}
