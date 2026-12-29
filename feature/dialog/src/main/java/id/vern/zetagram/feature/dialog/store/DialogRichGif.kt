package id.vern.zetagram.feature.dialog.store

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import id.vern.zetagram.core.common.AppLog
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.ChatActionKind
import id.vern.zetagram.core.models.ForumIo
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.MessageId
import id.vern.zetagram.core.models.MessageSendOptions
import id.vern.zetagram.core.models.OutgoingMessageResult
import id.vern.zetagram.core.models.ReactionChoice
import id.vern.zetagram.core.models.RichMessagePolicy
import id.vern.zetagram.core.models.RichPostingMode
import id.vern.zetagram.feature.dialog.DialogStore
import id.vern.zetagram.feature.dialog.ViewerPageState

internal fun filteredReactionKey(
    messageId: Int,
    emoticon: String,
    documentId: Long,
): String = "$messageId|$emoticon|$documentId"

internal fun DialogExecutor.loadFilteredReactionUsers(
    messageId: Int,
    emoticon: String,
    documentId: Long,
) {
    val current = snapshot()
    if (!current.canView || messageId <= 0) return
    val key = filteredReactionKey(messageId, emoticon, documentId)
    val page = current.filteredReactionPages[key] ?: ViewerPageState()
    if (page.loading || page.loaded && page.nextOffset == null && !page.failed) return
    val offset = if (page.loaded) page.nextOffset else null
    val epoch = warmup?.outgoingAccountEpoch()
    emit(Msg.FilteredReactionPage(key, page.copy(loading = true, failed = false)))
    work.launch {
        try {
            val result = client.getFilteredReactionUsersPage(
                chatId,
                messageId,
                offset,
                ReactionChoice(emoticon, documentId),
            )
            if (epoch != null && !warmup.outgoingAccountIsCurrent(epoch)) return@launch
            if (!snapshot().canView) return@launch
            when (result) {
                is Outcome.Err -> {
                    emit(Msg.FilteredReactionPage(key, page.copy(failed = true)))
                    handleError(result.telegramError, false)
                }

                is Outcome.Ok -> {
                    val consumed = page.consumedOffsets + (offset ?: "")
                    if (result.value.nextOffset != null && result.value.nextOffset in consumed) {
                        emit(Msg.FilteredReactionPage(key, page.copy(failed = true)))
                        return@launch
                    }
                    val old = snapshot().filteredReactionUsers[key].orEmpty()
                    val rows =
                        (if (page.loaded) old + result.value.viewers else result.value.viewers)
                            .distinctBy {
                                listOf(
                                    it.peerId.value,
                                    it.date,
                                    it.emoticon,
                                    it.documentId,
                                    it.pollOptionHex,
                                )
                            }
                    emit(Msg.FilteredReactionUsers(key, rows))
                    emit(
                        Msg.FilteredReactionPage(
                            key,
                            page.copy(
                                loaded = true,
                                loading = false,
                                failed = false,
                                nextOffset = result.value.nextOffset,
                                consumedOffsets = consumed,
                            ),
                        ),
                    )
                }
            }
        } finally {
            val latest = snapshot().filteredReactionPages[key]
            if (latest?.loading == true) {
                emit(Msg.FilteredReactionPage(key, latest.copy(loading = false)))
            }
        }
    }
}

internal fun DialogExecutor.searchGifs(query: String) {
    gifSearchJob?.cancel()
    val trimmed = query.trim()
    if (trimmed.isEmpty()) {
        emit(Msg.GifSearch("", null))
        return
    }
    emit(Msg.GifSearch(trimmed, snapshot().gifSearchResults, loading = true))
    gifSearchJob = work.launch {
        delay(350)
        if (snapshot().gifSearchQuery != trimmed) return@launch
        when (val result = client.searchGifs(chatId, trimmed)) {
            is Outcome.Ok -> {
                if (snapshot().gifSearchQuery != trimmed) return@launch
                emit(Msg.GifSearch(trimmed, result.value))
            }

            is Outcome.Err -> {
                if (snapshot().gifSearchQuery != trimmed) return@launch
                AppLog.warn("dialog", result.telegramError.logLine())
                emit(Msg.GifSearch(trimmed, null, error = true))
            }
        }
    }
}

internal fun DialogExecutor.loadMoreGifSearch() {
    val current = snapshot()
    val page = current.gifSearchResults ?: return
    val offset = page.nextOffset ?: return
    if (current.gifSearchLoading || current.gifSearchQuery.isBlank()) return
    val query = current.gifSearchQuery
    emit(Msg.GifSearch(query, page, loading = true))
    gifSearchJob = work.launch {
        when (val result = client.searchGifs(chatId, query, offset)) {
            is Outcome.Ok -> {
                if (snapshot().gifSearchQuery != query) return@launch
                val merged = result.value.copy(
                    results = (page.results + result.value.results).distinctBy { it.id },
                )
                emit(Msg.GifSearch(query, merged))
            }

            is Outcome.Err -> {
                if (snapshot().gifSearchQuery != query) return@launch
                AppLog.warn("dialog", result.telegramError.logLine())
                emit(Msg.GifSearch(query, page, error = true))
            }
        }
    }
}

internal fun DialogExecutor.sendGifSearchResult(resultId: String) {
    if (!snapshot().canSendComposerContent) return
    val page = snapshot().gifSearchResults ?: return
    if (snapshot().sending || resultId.isBlank()) return
    emit(Msg.Sending(true))
    emit(Msg.ComposerPanel(null))
    val (replyId, topId) = ForumIo.sendReplyIds(threadTopMsgId, snapshot().composerReplyId)
    work.launch {
        when (val result = client.sendInlineBotResult(
            chatId,
            page.queryId,
            resultId,
            replyId,
            topId,
        )) {
            is Outcome.Ok -> {
                emit(Msg.Append(result.value))
                warmup?.upsertMessages(listOf(result.value))
                setComposerReply(null)
                emit(Msg.GifSearch("", null))
            }

            is Outcome.Err -> handleError(result.telegramError, false)
        }
        emit(Msg.Sending(false))
    }
}

internal fun richPolicyError(
    policy: RichMessagePolicy,
    isPremium: Boolean,
    markdownLength: Int? = null,
): String? = when {
    policy.posting == RichPostingMode.Disabled -> "disabled"
    !policy.allowsPosting(isPremium) -> "premium"
    markdownLength != null && markdownLength > policy.maxTextLength -> "too_long"
    else -> null
}

internal fun DialogExecutor.setRichComposer(enabled: Boolean) {
    if (!enabled) {
        emit(Msg.RichComposer(false, snapshot().richPolicy))
        persistComposerDraft()
        return
    }
    work.launch {
        when (val result = client.getRichMessagePolicy()) {
            is Outcome.Ok -> {
                val policy = result.value
                val error = richPolicyError(policy, isPremium())
                emit(Msg.RichComposer(error == null, policy, error))
                if (error == null) persistComposerDraft()
            }

            is Outcome.Err -> {
                AppLog.warn("dialog", result.telegramError.logLine())
                emit(Msg.RichComposer(false, snapshot().richPolicy, "policy_failed"))
                handleError(result.telegramError, false)
            }
        }
    }
}

internal fun DialogExecutor.startRichEdit(message: Message) {
    emit(Msg.ReplyTo(null))
    emit(Msg.PendingAttach(emptyList()))
    work.launch {
        val revision = message.editDate ?: message.date
        when (val result = client.fetchEditableRichDocument(chatId, message.id.id, revision)) {
            is Outcome.Ok -> {
                val markdown = result.value
                if (markdown == null) {
                    emit(Msg.RichComposer(snapshot().richComposer, snapshot().richPolicy, "revision_changed"))
                    return@launch
                }
                emit(Msg.Editing(message))
                emit(Msg.RichComposer(true, snapshot().richPolicy))
                applyDraft(markdown)
                emit(Msg.DraftFormatting(false))
                emit(Msg.DraftEntities(emptyList()))
            }

            is Outcome.Err -> handleError(result.telegramError, false)
        }
    }
}

internal fun DialogExecutor.sendRich(markdown: String, current: DialogStore.State) {
    val text = markdown.trim()
    if (text.isEmpty() || current.sending || !current.canSendPlain) return
    val policy = current.richPolicy
    if (policy == null) {
        // A restored rich draft turns the rich composer on without ever
        // loading the policy, so eligibility is checked here, before
        // anything is sent, instead of leaving the rejection to the server.
        emit(Msg.Sending(true))
        work.launch {
            try {
                when (val result = client.getRichMessagePolicy()) {
                    is Outcome.Ok -> {
                        val error = richPolicyError(result.value, isPremium(), markdown.length)
                        if (error != null) {
                            emit(Msg.RichComposer(true, result.value, error))
                        } else {
                            emit(Msg.RichComposer(true, result.value))
                            val latest = snapshot()
                            if (latest.draft == current.draft && latest.richComposer &&
                                latest.canSendPlain && latest.pendingAttach.isEmpty() &&
                                latest.editing == null &&
                                latest.composerReplyId == current.composerReplyId
                            ) {
                                emit(Msg.Sending(false))
                                sendRich(
                                    markdown,
                                    latest.copy(sending = false, richPolicy = result.value),
                                )
                            }
                        }
                    }

                    is Outcome.Err -> {
                        AppLog.warn("dialog", result.telegramError.logLine())
                        emit(Msg.RichComposer(true, null, "policy_failed"))
                    }
                }
            } finally {
                if (snapshot().sending) emit(Msg.Sending(false))
            }
        }
        return
    }
    val error = richPolicyError(policy, isPremium(), markdown.length)
    if (error != null) {
        emit(Msg.RichComposer(true, policy, error))
        return
    }
    val (replyId, topId) = ForumIo.sendReplyIds(threadTopMsgId, current.composerReplyId)
    val pendingId = pendingMessageId()
    val randomId = pendingRandomId()
    inFlightSends += 1
    if (snapshot().draft == current.draft) applyDraft("")
    emit(Msg.PendingAttach(emptyList()))
    setComposerReply(null)
    val pending = Message(
        id = MessageId(chatId, pendingId),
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
        isRich = true,
    )
    emit(Msg.Append(pending))
    work.launch {
        try {
            warmup?.upsertMessages(listOf(pending))
            when (val result = client.sendRichMessage(
                chatId,
                markdown,
                MessageSendOptions(),
                randomId,
                replyId,
                topId,
            )) {
                is Outcome.Ok -> {
                    val sent = when (val value = result.value) {
                        is OutgoingMessageResult.Sent -> value.message
                        is OutgoingMessageResult.Scheduled -> value.message.message
                    }
                    replaceOutgoing(pendingId, sent.copy(isRich = true), randomId)
                }

                is Outcome.Err -> failOrKeepOutgoing(pendingId, result.telegramError)
            }
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (_: Throwable) {
            AppLog.warn("dialog", "rich send failed")
            if (inFlightSends == 1 && snapshot().draft.isEmpty()) {
                applyDraft(markdown)
            }
        } finally {
            inFlightSends -= 1
        }
    }
}

internal fun DialogExecutor.editRich(markdown: String, current: DialogStore.State) {
    val editing = current.editing ?: return
    if (markdown.isBlank() || current.sending || !current.canSendPlain) return
    val policy = current.richPolicy
    if (policy != null && markdown.length > policy.maxTextLength) {
        emit(Msg.RichComposer(true, policy, "too_long"))
        return
    }
    emit(Msg.Sending(true))
    work.launch {
        try {
            when (val result = client.editRichMessage(chatId, editing.id.id, markdown)) {
                is Outcome.Ok -> {
                    val updated = editing.copy(
                        text = markdown,
                        isRich = true,
                        editDate = System.currentTimeMillis() / 1000,
                    )
                    emit(Msg.ReplacePending(editing.id.id, updated))
                    warmup?.upsertMessages(listOf(updated))
                    if (snapshot().draft == current.draft && snapshot().editing?.id == editing.id) {
                        finishComposerEdit()
                    }
                }

                is Outcome.Err -> handleError(result.telegramError, false)
            }
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (_: Throwable) {
            AppLog.warn("dialog", "rich edit failed")
        } finally {
            emit(Msg.Sending(false))
        }
    }
}

internal suspend fun <T> DialogExecutor.withUploadActivity(
    kind: String,
    album: Boolean = false,
    block: suspend () -> T,
): T {
    val current = snapshot()
    if (!current.accessKnown || !current.canView || current.left || current.blockedByMe) {
        return block()
    }
    val action = when (kind) {
        "photo" -> ChatActionKind.UploadPhoto
        "video" -> ChatActionKind.UploadVideo
        "voice", "audio" -> ChatActionKind.UploadAudio
        "video_note" -> ChatActionKind.UploadRound
        else -> ChatActionKind.UploadDocument
    }
    val vendorAnnounces = !album && kind in setOf("photo", "video", "document")
    return coroutineScope {
        val repeater = launch {
            while (isActive && !vendorAnnounces && !album) {
                client.setChatActivity(chatId, threadTopMsgId, action, 0)
                delay(4_000)
            }
        }
        try {
            block()
        } finally {
            repeater.cancel()
            if (!album) {
                client.setChatActivity(chatId, threadTopMsgId, ChatActionKind.Cancel)
            }
        }
    }
}
