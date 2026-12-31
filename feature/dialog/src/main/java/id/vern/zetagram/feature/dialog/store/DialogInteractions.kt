package id.vern.zetagram.feature.dialog.store

import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.common.telegram.TelegramError
import id.vern.zetagram.core.common.telegram.TelegramLink
import id.vern.zetagram.core.common.telegram.parseTelegramLink
import id.vern.zetagram.core.database.encodeLocationSend
import id.vern.zetagram.core.database.entity.OutgoingTextSendEntity
import id.vern.zetagram.core.database.toEntity
import id.vern.zetagram.core.models.ChecklistTextEdit
import id.vern.zetagram.core.models.contactSendSpec
import id.vern.zetagram.core.models.ForumIo
import id.vern.zetagram.core.models.GeoPlace
import id.vern.zetagram.core.models.LinkTrackingCleaner
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.MessageId
import id.vern.zetagram.core.models.ReplyButton
import id.vern.zetagram.core.models.ReplyButtonType
import id.vern.zetagram.core.models.ReplyMarkups
import id.vern.zetagram.core.models.StyledText
import id.vern.zetagram.core.models.poll
import id.vern.zetagram.core.ui.AppearanceSettings
import id.vern.zetagram.feature.dialog.BotLoginConfirmation
import id.vern.zetagram.feature.dialog.BotPaymentConfirmation
import id.vern.zetagram.feature.dialog.DialogStore

internal fun DialogExecutor.toggleChecklist(messageId: Int, itemId: Int) = mutateChecklist(
    messageId,
    allowed = { message ->
        val list = message.checklist
        list != null && (message.outgoing || list.othersCanComplete) && list.items.any { it.id == itemId }
    },
    request = { message ->
        val item = message.checklist!!.items.first { it.id == itemId }
        if (!item.done) client.toggleTodoCompleted(chatId, messageId, listOf(itemId), emptyList())
        else client.toggleTodoCompleted(chatId, messageId, emptyList(), listOf(itemId))
    },
)

internal fun DialogExecutor.removeChecklistItem(original: Message, itemId: Int) {
    val item = original.checklist?.items?.singleOrNull { it.id == itemId } ?: return
    mutateChecklist(original.id.id, allowed = { row ->
        snapshot().canCreateChecklist && row.id == original.id && row.outgoing && row.checklist?.let { list -> list.items.size > 1 && list.items.singleOrNull { it.id == itemId } == item } == true
    }, request = {
        client.removeChecklistItem(
            chatId, original.id.id, ChecklistTextEdit(
                itemId, "", emptyList(), item.text, item.entities
            )
        )
    }, reconciled = { row ->
        val current = snapshot()
        if (row?.checklist?.items?.none { it.id == itemId } == true && current.editing?.id == original.id && current.editingChecklistItemId == itemId) finishComposerEdit()
    })
}

internal fun DialogExecutor.editChecklistText(
    editing: Message, styled: StyledText, itemId: Int?, revision: Long
) {
    val current = snapshot()
    // The unformatted path reaches here with raw draft text; the formatted
    // path is already cleaned and cleaning again changes nothing.
    val linkCleaned = LinkTrackingCleaner.cleanIfEnabled(
        styled,
        AppearanceSettings.state.value.removeLinkTracking,
    )
    // A checklist title is stored trimmed and capped at 32 UTF-16 units;
    // enforce both before sending so reconcile compares the sent title.
    val cleaned = if (itemId == null) linkCleaned.trimmedTitle() else linkCleaned
    if (cleaned.text.isBlank() || (itemId == null && cleaned.text.length > 32) || current.sending || !current.canCreateChecklist || current.editing?.id != editing.id || current.editingChecklistItemId != itemId || current.composerRevision != revision) return
    val original = editing.checklist ?: return
    val originalItem = itemId?.let { id -> original.items.singleOrNull { it.id == id } }
    if (itemId != null && originalItem == null) return
    val expectedText = originalItem?.text ?: original.title
    val expectedEntities = originalItem?.entities ?: original.entities
    val spec = ChecklistTextEdit(
        itemId, cleaned.text, cleaned.entities, expectedText, expectedEntities
    )
    mutateChecklist(
        editing.id.id,
        allowed = { row ->
            val list = row.checklist
            val item = itemId?.let { id -> list?.items?.singleOrNull { it.id == id } }
            snapshot().canCreateChecklist && row.outgoing && list != null && (itemId == null || item != null) && (item?.text
                ?: list.title) == expectedText && (item?.entities
                ?: list.entities) == expectedEntities
        },
        request = {
            if (itemId == null && cleaned.entities.isEmpty()) {
                // The title bridge carries no expected title, so re-read the
                // server row first and refuse to overwrite a title that
                // changed since editing started, as the spec path does.
                when (val serverRead = client.getMessage(chatId, editing.id.id)) {
                    is Outcome.Err -> serverRead
                    is Outcome.Ok -> {
                        val server = serverRead.value
                        if (server == null || server.id != editing.id || server.checklist?.title != expectedText || server.checklist?.entities != expectedEntities) {
                            Outcome.Err("Checklist title changed on the server")
                        } else {
                            client.editChecklistTitle(chatId, editing.id.id, cleaned.text)
                        }
                    }
                }
            } else {
                client.editChecklistText(chatId, editing.id.id, spec)
            }
        },
        reconciled = { row ->
            val list = row?.checklist
            val item = itemId?.let { id -> list?.items?.singleOrNull { it.id == id } }
            val latest = snapshot()
            if (list != null && (itemId == null || item != null) && (item?.text
                    ?: list.title) == cleaned.text && (item?.entities
                    ?: list.entities) == cleaned.entities && latest.editing?.id == editing.id && latest.editingChecklistItemId == itemId
            ) {
                if (latest.composerRevision == revision) finishComposerEdit()
                else if (row != null) emit(Msg.Editing(row, itemId))
            }
        },
    )
}

private fun StyledText.trimmedTitle(): StyledText {
    val start = text.indexOfFirst { !it.isWhitespace() }
    if (start < 0) return StyledText("")
    val end = text.indexOfLast { !it.isWhitespace() } + 1
    if (start == 0 && end == text.length) return this
    val trimmedEntities = entities.mapNotNull { entity ->
        val from = maxOf(entity.offset, start)
        val until = minOf(entity.offset + entity.length, end)
        if (until <= from) null else entity.copy(offset = from - start, length = until - from)
    }
    return StyledText(text.substring(start, end), trimmedEntities)
}

private fun DialogExecutor.mutateChecklist(
    messageId: Int, allowed: (Message) -> Boolean, request: suspend (Message) -> Outcome<Unit>,
    reconciled: (Message?) -> Unit = {},
) {
    work.launch {
        val state = snapshot()
        if (!state.canView || messageId <= 0 || messageId in state.checklistMutations) return@launch
        val message = state.messages.firstOrNull { it.id.id == messageId && it.id.chatId == chatId }
            ?: return@launch
        if (message.pending || !allowed(message)) return@launch
        val epoch = warmup?.outgoingAccountEpoch()
        emit(Msg.ChecklistMutating(messageId, true))
        try {
            val result = request(message)
            if (epoch != null && warmup?.outgoingAccountIsCurrent(epoch) != true) return@launch
            if (result is Outcome.Err) handleError(result.telegramError, false)
            when (val refreshed = client.getMessage(chatId, messageId)) {
                is Outcome.Err -> if (result is Outcome.Ok) handleError(
                    refreshed.telegramError, false
                )

                is Outcome.Ok -> {
                    val row = refreshed.value
                    if (row != null && row.id != message.id) return@launch
                    if (epoch != null && warmup?.applyMessageRead(
                            epoch, chatId, messageId, row
                        ) != true
                    ) return@launch
                    if (row == null) emit(Msg.MessagesDeleted(setOf(messageId))) else emit(
                        Msg.MessageEdited(
                            row
                        )
                    )
                    reconciled(row)
                }
            }
        } finally {
            emit(Msg.ChecklistMutating(messageId, false))
        }
    }
}

internal fun pollVoteAllowed(message: Message, options: List<ByteArray>): Boolean {
    val poll = message.poll ?: return false
    if (message.id.id <= 0 || message.pending || poll.closed || poll.isAnswered && (poll.isQuiz || poll.revotingDisabled)) return false
    if (options.isEmpty()) return poll.isAnswered && !poll.isQuiz
    if (!poll.multipleChoice && options.size > 1) return false
    if (options.map { it.toList() }.distinct().size != options.size) return false
    return options.all { option -> poll.answers.any { it.option.contentEquals(option) } }
}

internal fun DialogExecutor.refreshPoll(pollId: Long) {
    val state = snapshot()
    if (!state.canView || (state.messages + state.pinnedMessages).none { it.poll?.id == pollId }) return
    pendingPollRefreshes += pollId
    if (pollRefreshJob?.isActive == true) return
    pollRefreshJob = work.launch {
        try {
            while (pendingPollRefreshes.isNotEmpty()) {
                val id = pendingPollRefreshes.first()
                pendingPollRefreshes.remove(id)
                val current = snapshot()
                if (!current.canView) continue
                val epoch = warmup?.outgoingAccountEpoch()
                val messages = (current.messages + current.pinnedMessages).distinctBy { it.id }
                    .filter { it.id.chatId == chatId && it.id.id > 0 && !it.pending && it.poll?.id == id }
                for (message in messages) {
                    val result = client.getMessage(chatId, message.id.id)
                    if (epoch != null && warmup?.outgoingAccountIsCurrent(epoch) != true) return@launch
                    val now = snapshot()
                    if (!now.canView) continue
                    val latest =
                        (now.messages + now.pinnedMessages).firstOrNull { it.id == message.id }
                            ?: continue
                    if (latest.fileName != message.fileName) continue
                    when (result) {
                        is Outcome.Err -> handleError(result.telegramError, false)
                        is Outcome.Ok -> {
                            val row = result.value
                            if (row != null && (row.id != message.id || row.poll?.id != id)) continue
                            if (epoch != null && warmup?.applyMessageRead(
                                    epoch, chatId, message.id.id, row
                                ) != true
                            ) return@launch
                            if (row == null) emit(Msg.MessagesDeleted(setOf(message.id.id))) else emit(
                                Msg.MessageEdited(row)
                            )
                        }
                    }
                }
            }
        } finally {
            pendingPollRefreshes.clear()
            pollRefreshJob = null
        }
    }
}

internal fun DialogExecutor.closePoll(messageId: Int) = mutatePoll(messageId, null)

internal fun DialogExecutor.votePoll(messageId: Int, options: List<ByteArray>) =
    mutatePoll(messageId, options)

private fun DialogExecutor.mutatePoll(messageId: Int, options: List<ByteArray>?) {
    val requested = options?.map { it.copyOf() }
    work.launch {
        val state = snapshot()
        if (!state.canView || messageId in state.pollVotesInFlight) return@launch
        val message = state.messages.firstOrNull { it.id.id == messageId && it.id.chatId == chatId }
            ?: return@launch
        if (requested == null) {
            val poll = message.poll ?: return@launch
            if (message.id.id <= 0 || message.pending || poll.closed || !poll.creator) return@launch
        } else if (!pollVoteAllowed(message, requested)) return@launch
        val epoch = warmup?.outgoingAccountEpoch()
        emit(Msg.PollVoting(messageId, true))
        try {
            val result =
                if (requested == null) client.closePoll(chatId, messageId) else client.sendPollVote(
                    chatId, messageId, requested
                )
            if (epoch != null && warmup?.outgoingAccountIsCurrent(epoch) != true) return@launch
            if (result is Outcome.Err) handleError(result.telegramError, false)
            when (val refreshed = client.getMessage(chatId, messageId)) {
                is Outcome.Err -> if (result is Outcome.Ok) handleError(
                    refreshed.telegramError, false
                )

                is Outcome.Ok -> {
                    val row = refreshed.value
                    if (row != null && row.id != message.id) return@launch
                    if (epoch != null && warmup?.applyMessageRead(
                            epoch, chatId, messageId, row
                        ) != true
                    ) return@launch
                    if (row == null) emit(Msg.MessagesDeleted(setOf(messageId))) else emit(
                        Msg.MessageEdited(
                            row
                        )
                    )
                }
            }
        } finally {
            emit(Msg.PollVoting(messageId, false))
        }
    }
}

internal fun DialogExecutor.appendChecklistItems(
    messageId: Int, firstId: Int, titles: List<String>
) {
    val removeLinkTracking = AppearanceSettings.state.value.removeLinkTracking
    val cleaned = titles
        .map { LinkTrackingCleaner.cleanTextIfEnabled(it.trim(), removeLinkTracking) }
        .filter { it.isNotEmpty() }
    if (cleaned.isEmpty() || firstId < 0 || firstId.toLong() + cleaned.lastIndex > Int.MAX_VALUE) return
    mutateChecklist(
        messageId,
        allowed = { message ->
            val list = message.checklist
            list != null && (message.outgoing || list.othersCanAppend) && firstId.toLong() == (list.items.maxOfOrNull { it.id }
                ?.toLong() ?: 0L) + 1
        },
        request = { client.appendChecklistItems(chatId, messageId, firstId, cleaned) },
    )
}

internal fun DialogExecutor.sendLocation(
    latitude: Double, longitude: Double, livePeriodSeconds: Int
) {
    val cache = warmup ?: return
    val current = snapshot()
    if (current.sending || !current.canView || !current.canSendPlain || current.blockedByMe || current.left || !current.canSendComposerContent || current.editing != null || current.forwardMessage != null || current.pendingAttach.isNotEmpty()) return
    val place = GeoPlace(
        latitude, longitude, livePeriodSeconds > 0, livePeriodSeconds
    )
    val payload = try {
        encodeLocationSend(place)
    } catch (_: IllegalArgumentException) {
        return
    }
    val epoch = cache.outgoingAccountEpoch()
    emit(Msg.Sending(true))
    work.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
        try {
            val (replyId, topId) = ForumIo.sendReplyIds(threadTopMsgId, current.composerReplyId)
            val randomId = pendingRandomId()
            val pending = Message(
                MessageId(chatId, pendingMessageId()),
                null,
                null,
                System.currentTimeMillis() / 1000,
                outgoing = true,
                pending = true,
                randomId = randomId,
                mediaKind = "geo",
                fileName = payload,
                replyToMsgId = replyId.takeIf { it > 0 },
                replyToTopId = topId.takeIf { it > 0 },
                forumTopic = ForumIo.historyThreadId(threadTopMsgId) > 0
            )
            withContext(kotlinx.coroutines.NonCancellable) {
                cache.enqueueOutgoingTextSend(
                    OutgoingTextSendEntity(
                        randomId,
                        pending.toEntity(),
                        silent = false,
                        noWebpage = false,
                        scheduleDate = null,
                        webpageUrl = null
                    ), epoch, consumeDraft = false
                )
            }
            if (cache.outgoingAccountIsCurrent(epoch) && snapshot().composerRevision == current.composerRevision) setComposerReply(
                null
            )
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            handleError(TelegramError.parse("RPC 500: INTERNAL"), false)
        } finally {
            emit(Msg.Sending(false))
        }
    }
}

internal fun DialogExecutor.pressBotButton(
    messageId: Int, button: ReplyButton, fromKeyboard: Boolean, buttonIndex: Int = -1
) {
    when (button.type) {
        ReplyButtonType.Text -> {
            val current = snapshot()
            // Gate before applyDraft: send() returns silently while another
            // send is in flight, which would lose the draft and still
            // dismiss a single-use keyboard as if the text had gone out.
            if (current.sending || button.text.isBlank()) {
                emit(
                    Msg.BotNotice(
                        if (current.sending) {
                            "FAILED bot-button-send: another message is still sending"
                        } else {
                            "FAILED bot-button-send: this button carries no text"
                        },
                    ),
                )
                return
            }
            if (!current.canSendPlain || !current.canSendComposerContent ||
                current.editing != null || current.pendingAttach.isNotEmpty() ||
                current.forwardMessage != null
            ) {
                emit(
                    Msg.BotNotice(
                        "FAILED bot-button-send: sending is not allowed in this chat",
                    ),
                )
                return
            }
            applyDraft(button.text)
            send()
            if (fromKeyboard) {
                val keyboard = ReplyMarkups.latestBotKeyboard(snapshot().messages)
                if (keyboard?.singleUse == true) {
                    emit(Msg.KeyboardDismissedKey(ReplyMarkups.serialize(keyboard)))
                }
            }
        }

        // Empty URL goes through BotUrl so the screen shows its named
        // empty-link failure instead of the click doing nothing. A bot
        // app/startapp/start link must not go through BotUrl: opening it
        // as a deep link just reopens this chatroom.
        ReplyButtonType.Url -> {
            val url = button.url.orEmpty()
            if (botButtonLink(url) == null) {
                emit(Msg.BotUrl(url))
            } else {
                work.launch {
                    withBotButtonBusy(messageId, buttonIndex) {
                        if (!openBotButtonLink(button.text, url)) {
                            emit(Msg.BotUrl(url))
                        }
                    }
                }
            }
        }
        ReplyButtonType.Copy -> {
            emit(Msg.CopyText(button.copyText ?: button.text))
            emit(Msg.BotNotice("copied"))
        }
        ReplyButtonType.SwitchInline -> {
            // same_peer only picks the chat in official clients; the
            // composer inline flow works here either way, so fill it
            // instead of dead-ending non-same-peer buttons.
            val senderId = snapshot().messages.firstOrNull { it.id.id == messageId }?.senderId
            val cachedUsername = senderId?.let { snapshot().senders[it]?.username }
            work.launch {
                withBotButtonBusy(messageId, buttonIndex) {
                    val username = cachedUsername ?: senderId?.let { id ->
                        when (val profile = client.getProfile(id)) {
                            is Outcome.Ok -> {
                                sessionStore?.upsertProfile(profile.value)
                                profile.value.username
                            }

                            is Outcome.Err -> null
                        }
                    }
                    if (username.isNullOrBlank()) {
                        emit(Msg.BotNotice("inline-switch"))
                        return@withBotButtonBusy
                    }
                    val query = button.query.orEmpty()
                    applyDraft("@$username${query.takeIf { it.isNotBlank() }?.let { " $it" } ?: " "}")
                }
            }
        }

        ReplyButtonType.User -> emit(
            Msg.BotUrl(button.url?.takeIf { it.isNotBlank() }?.let { "tg://user?id=$it" }.orEmpty()),
        )

        ReplyButtonType.Disabled -> Unit
        ReplyButtonType.RequestContact -> requestOwnContact(messageId, buttonIndex)
        ReplyButtonType.WebApp -> {
            // Inline web_app buttons use messages.requestWebView; keyboard
            // web_app buttons are the simple WebView (no sendData reply
            // target beyond the bot chat).
            val botId = snapshot().messages.firstOrNull { it.id.id == messageId }?.senderId?.value
                ?: chatId.value
            val mode = if (fromKeyboard) "simple" else "webview"
            work.launch {
                withBotButtonBusy(messageId, buttonIndex) {
                    when (val result = client.requestBotWebView(
                        chatId.value, botId, mode, button.url.orEmpty(), "", "", "android",
                    )) {
                        is Outcome.Ok -> {
                            if (result.value.url.isBlank()) {
                                emit(
                                    Msg.BotNotice(
                                        "FAILED webview-url: server returned an empty " +
                                            "WebView URL",
                                    ),
                                )
                            } else {
                                emit(
                                    Msg.BotWebApp(
                                        id.vern.zetagram.feature.dialog.BotWebAppSession(
                                            url = result.value.url,
                                            botId = id.vern.zetagram.core.models.PeerId(botId),
                                            buttonText = button.text,
                                            queryId = result.value.queryId,
                                            fullsize = result.value.fullsize,
                                        ),
                                    ),
                                )
                            }
                        }

                        is Outcome.Err -> handleError(result.telegramError, false)
                    }
                }
            }
        }

        ReplyButtonType.Login -> {
            val markup = snapshot().messages.firstOrNull { it.id.id == messageId }?.replyMarkup
            val flat = markup?.rows?.flatten().orEmpty()
            // Duplicate identical buttons: only the pressed position is the
            // real button id; equality lookup would pick the first twin.
            val buttonId = when {
                buttonIndex in flat.indices && flat[buttonIndex] == button -> buttonIndex
                buttonIndex >= 0 -> -2
                flat.count { it == button } == 1 -> flat.indexOf(button)
                else -> -2
            }
            if (buttonId == -2) {
                emit(
                    Msg.BotNotice(
                        "FAILED login-button: pressed button position does not match " +
                            "the message markup",
                    ),
                )
                return
            }
            work.launch {
                withBotButtonBusy(messageId, buttonIndex) {
                    when (val result = client.requestUrlAuth(
                        chatId.value, messageId, buttonId, button.url.orEmpty(),
                    )) {
                        is Outcome.Ok -> {
                            if (result.value.id == "accepted") {
                                if (result.value.subtitle.isEmpty()) {
                                    emit(
                                        Msg.BotNotice(
                                            "FAILED login-url: server accepted the login " +
                                                "but returned an empty URL",
                                        ),
                                    )
                                } else {
                                    emit(Msg.BotUrl(result.value.subtitle))
                                }
                            } else if (result.value.id == "default") {
                                // urlAuthResultDefault: no auth needed, just open the URL.
                                if (button.url.isNullOrEmpty()) {
                                    emit(
                                        Msg.BotNotice(
                                            "FAILED login-url: login button has an empty URL",
                                        ),
                                    )
                                } else {
                                    emit(Msg.BotUrl(button.url))
                                }
                            } else {
                                emit(
                                    Msg.BotLogin(
                                        BotLoginConfirmation(
                                            messageId = messageId,
                                            buttonId = buttonId,
                                            url = button.url.orEmpty(),
                                            domain = result.value.title,
                                            requestWriteAccess =
                                                result.value.extra.contains("write_access=true"),
                                            requestPhoneNumber =
                                                result.value.extra.contains("phone=true"),
                                            requestWallet =
                                                result.value.extra.contains("wallet=true"),
                                        ),
                                    ),
                                )
                            }
                        }

                        is Outcome.Err -> handleError(result.telegramError, false)
                    }
                }
            }
        }

        ReplyButtonType.Game -> {
            work.launch {
                withBotButtonBusy(messageId, buttonIndex) {
                    when (val result = client.getGameCallbackUrl(chatId.value, messageId)) {
                        is Outcome.Ok -> {
                            if (result.value.subtitle.isNotEmpty()) {
                                emit(Msg.BotUrl(result.value.subtitle))
                            } else if (result.value.title.isNotEmpty()) {
                                emit(Msg.BotNotice(result.value.title))
                            } else {
                                emit(
                                    Msg.BotNotice(
                                        "FAILED game-url: server returned an empty game URL",
                                    ),
                                )
                            }
                        }

                        is Outcome.Err -> handleError(result.telegramError, false)
                    }
                }
            }
        }

        ReplyButtonType.Pay -> {
            work.launch {
                withBotButtonBusy(messageId, buttonIndex) {
                    when (val form = client.getPaymentForm(chatId.value, messageId, "")) {
                        is Outcome.Ok -> {
                            val value = form.value
                            if (value.kind == "star_gift") {
                                emit(
                                    Msg.BotNotice(
                                        "FAILED pay-star-gift: a star gift form must not be " +
                                            "paid as an invoice",
                                    ),
                                )
                            } else {
                                // Stars and provider invoices share one checkout:
                                // Stars pay with Stars, provider invoices with a
                                // saved card (2FA SRP) or the provider page.
                                emit(
                                    Msg.BotPayment(
                                        BotPaymentConfirmation(
                                            formId = value.formId,
                                            messageId = messageId,
                                            title = value.title,
                                            total = value.total,
                                            currency = value.currency,
                                            kind = value.kind,
                                            description = value.description,
                                            prices = value.prices,
                                            savedCredentials = value.savedCredentials,
                                            passwordMissing = value.passwordMissing,
                                            providerUrl = value.url,
                                            needsName = value.needsName,
                                            needsPhone = value.needsPhone,
                                            needsEmail = value.needsEmail,
                                            needsShipping = value.needsShipping,
                                            flexible = value.flexible,
                                        ),
                                    ),
                                )
                            }
                        }

                        is Outcome.Err -> handleError(form.telegramError, false)
                    }
                }
            }
        }

        // Real flows: the screen opens the location picker (with its
        // permission flow) or the poll creator for these bot requests.
        ReplyButtonType.RequestLocation -> emit(Msg.BotKeyboardRequest("location"))

        ReplyButtonType.RequestPoll -> emit(Msg.BotKeyboardRequest("poll"))

        ReplyButtonType.RequestPeer -> openRequestPeer(messageId, button, buttonIndex)

        ReplyButtonType.Callback -> {
            if (button.requiresPassword) {
                emit(Msg.BotNotice("callback-password"))
                return
            }
            val data = button.dataHex.orEmpty()
            if (data.isEmpty() || messageId <= 0) {
                emit(
                    Msg.BotNotice(
                        "FAILED callback-data: this button carries no callback data",
                    ),
                )
                return
            }
            work.launch {
                withBotButtonBusy(messageId, buttonIndex) {
                    when (val result = client.getBotCallbackAnswer(chatId, messageId, data)) {
                        is Outcome.Ok -> {
                            // Same bot app/startapp/start handling as a Url
                            // button, inside this press's busy spinner.
                            result.value.url?.let { url ->
                                if (!openBotButtonLink(button.text, url)) {
                                    emit(Msg.BotUrl(url))
                                }
                            }
                            result.value.message?.let {
                                emit(Msg.BotNotice(it, alert = result.value.alert))
                            }
                        }

                        is Outcome.Err -> handleError(result.telegramError, false)
                    }
                }
            }
        }

        ReplyButtonType.Other -> emit(
            Msg.BotNotice(
                "FAILED unsupported-button: this bot button type is not supported",
            ),
        )
    }
}

/**
 * A bot-button URL that must not be opened as a deep link: a mini app link
 * (`t.me/<bot>/<app>`, `?startapp`) or a `?start=` payload. Null for every
 * ordinary URL, which keeps the old BotUrl path.
 */
private fun botButtonLink(url: String): TelegramLink.Username? {
    val link = parseTelegramLink(url) as? TelegramLink.Username ?: return null
    return link.takeIf {
        it.appShortName != null || it.startApp != null || !it.start.isNullOrBlank()
    }
}

/**
 * Handle a bot app/startapp/start button URL in this chatroom. Returns
 * false only when the old BotUrl path is still right (ordinary URL, a
 * `start=` link for a different peer, an app link whose username is not a
 * bot); every other outcome is handled here, with a named FAILED notice
 * instead of a silent dead end. Callers hold the button's busy spinner.
 */
private suspend fun DialogExecutor.openBotButtonLink(buttonText: String, url: String): Boolean {
    val link = botButtonLink(url) ?: return false
    if (link.appShortName == null && link.startApp == null) {
        // start= only: same bot as this chatroom sends /start here instead
        // of reopening the chatroom through the deep link.
        val peerId = when (val resolved = resolveLinkPeer(link.username)) {
            is Outcome.Ok -> resolved.value
            is Outcome.Err -> {
                emit(Msg.BotNotice("FAILED bot-start-link: ${resolved.message}"))
                return true
            }
        }
        if (peerId != chatId) return false
        val current = snapshot()
        if (current.sending) {
            emit(
                Msg.BotNotice(
                    "FAILED bot-start-send: another message is still sending",
                ),
            )
            return true
        }
        if (!current.canSendPlain || !current.canSendComposerContent ||
            current.editing != null || current.pendingAttach.isNotEmpty() ||
            current.forwardMessage != null
        ) {
            emit(
                Msg.BotNotice(
                    "FAILED bot-start-send: sending is not allowed in this chat",
                ),
            )
            return true
        }
        applyDraft("/start ${link.start}")
        send()
        return true
    }
    val botId = when (val resolved = resolveLinkBot(link.username)) {
        // Not a bot: not a bot app link at all, keep the old BotUrl path.
        is Outcome.Ok -> resolved.value ?: return false
        is Outcome.Err -> {
            emit(Msg.BotNotice("FAILED bot-app-link: ${resolved.message}"))
            return true
        }
    }
    // Named app: messages.requestAppWebView. startapp alone: the bot's
    // main mini app (messages.requestMainWebView). Peer is this chatroom.
    val mode = if (link.appShortName != null) "app" else "main"
    when (
        val result = client.requestBotWebView(
            chatId.value,
            botId.value,
            mode,
            "",
            link.startApp.orEmpty(),
            link.appShortName.orEmpty(),
            "android",
        )
    ) {
        is Outcome.Ok -> {
            if (result.value.url.isBlank()) {
                emit(
                    Msg.BotNotice(
                        "FAILED webview-url: server returned an empty " +
                            "WebView URL",
                    ),
                )
            } else {
                emit(
                    Msg.BotWebApp(
                        id.vern.zetagram.feature.dialog.BotWebAppSession(
                            url = result.value.url,
                            botId = botId,
                            buttonText = buttonText,
                            queryId = result.value.queryId,
                            fullsize = result.value.fullsize,
                        ),
                    ),
                )
            }
        }

        is Outcome.Err -> emit(
            Msg.BotNotice("FAILED bot-app-webview: ${result.message}"),
        )
    }
    return true
}

private suspend fun DialogExecutor.resolveLinkPeer(
    username: String,
): Outcome<id.vern.zetagram.core.models.PeerId> {
    cachedSenderByUsername(username)?.let { return Outcome.Ok(it.id) }
    return when (val resolved = client.resolveUsername(username)) {
        is Outcome.Ok -> Outcome.Ok(resolved.value.peerId)
        is Outcome.Err -> Outcome.Err(
            "could not resolve @$username: ${resolved.message}",
        )
    }
}

/** Ok(null) when the username exists but is not a bot. */
private suspend fun DialogExecutor.resolveLinkBot(
    username: String,
): Outcome<id.vern.zetagram.core.models.PeerId?> {
    cachedSenderByUsername(username)?.let { cached ->
        return Outcome.Ok(cached.id.takeIf { cached.isBot })
    }
    return when (val resolved = client.resolveUsername(username)) {
        is Outcome.Ok -> Outcome.Ok(
            resolved.value.peerId.takeIf { resolved.value.isBot },
        )

        is Outcome.Err -> Outcome.Err(
            "could not resolve @$username: ${resolved.message}",
        )
    }
}

/** Bot keyboard `request_contact`: resolve the account's own card for a share confirmation. */
internal fun DialogExecutor.requestOwnContact(
    messageId: Int = -1,
    buttonIndex: Int = -1,
) {
    if (!snapshot().canSendPlain) {
        emit(Msg.BotNotice("requestcontact"))
        return
    }
    work.launch {
        withBotButtonBusy(messageId, buttonIndex) {
            val selfId = sessionStore?.readAuthorizedUserId()
            val spec = if (selfId == null) null else when (val profile = client.getProfile(selfId)) {
                is Outcome.Ok -> profile.value.phone?.let { contactSendSpec(profile.value.title, it) }
                is Outcome.Err -> null
            }
            if (spec == null) emit(Msg.BotNotice("requestcontact"))
            else emit(Msg.ContactRequest(spec))
        }
    }
}

internal fun DialogExecutor.confirmBotPayment() {
    val pending = snapshot().botPayment ?: return
    emit(Msg.BotPayment(null))
    work.launch {
        val invoicePeer = if (pending.slug.isEmpty()) chatId.value else 0L
        when (val paid = client.sendStarsPaymentForm(
            pending.formId, invoicePeer, pending.messageId, pending.slug,
        )) {
            is Outcome.Ok -> {
                if (pending.slug.isNotEmpty()) {
                    emitBotWebAppEvent(
                        "invoice_closed",
                        "{\"slug\":${jsonString(pending.slug)},\"status\":\"paid\"}",
                    )
                }
                paid.value.url?.let { emit(Msg.BotUrl(it)) }
                emit(Msg.BotNotice(paid.value.kind))
            }

            is Outcome.Err -> {
                if (pending.slug.isNotEmpty()) {
                    emitBotWebAppEvent(
                        "invoice_closed",
                        "{\"slug\":${jsonString(pending.slug)},\"status\":\"failed\"}",
                    )
                }
                handleError(paid.telegramError, false)
            }
        }
    }
}

internal fun DialogExecutor.cancelBotPayment() {
    val pending = snapshot().botPayment ?: return
    emit(Msg.BotPayment(null))
    if (pending.slug.isNotEmpty()) {
        emitBotWebAppEvent(
            "invoice_closed",
            "{\"slug\":${jsonString(pending.slug)},\"status\":\"cancelled\"}",
        )
    }
}

/** Validate requested info and load shipping options for the open checkout. */
internal fun DialogExecutor.validateBotPayment(intent: DialogStore.Intent.ValidateBotPayment) {
    val pending = snapshot().botPayment ?: return
    emit(Msg.BotPayment(pending.copy(busy = true)))
    work.launch {
        when (val validated = client.validateRequestedInfo(
            chatId.value, pending.messageId, "", intent.save,
            intent.name, intent.phone, intent.email, intent.street, intent.streetLine2,
            intent.city, intent.region, intent.country, intent.postCode,
        )) {
            is Outcome.Ok -> if (snapshot().botPayment?.formId == pending.formId) {
                emit(
                    Msg.BotPayment(
                        pending.copy(busy = false, validatedInfo = validated.value),
                    ),
                )
            }
            is Outcome.Err -> {
                if (snapshot().botPayment?.formId == pending.formId) {
                    emit(Msg.BotPayment(pending.copy(busy = false)))
                }
                handleError(validated.telegramError, false)
            }
        }
    }
}

/**
 * Pay the open provider invoice with a saved card through
 * `payments.sendPaymentForm`; the Two-Step Verification password is
 * exchanged for a temporary password in the native layer (SRP).
 */
internal fun DialogExecutor.payBotCard(intent: DialogStore.Intent.PayBotCard) {
    val pending = snapshot().botPayment ?: return
    emit(Msg.BotPayment(pending.copy(busy = true)))
    work.launch {
        when (val paid = client.sendPaymentForm(
            pending.formId, chatId.value, pending.messageId, "",
            pending.validatedInfo?.id, intent.shippingOptionId,
            intent.savedCredentialsId, intent.password, 0L,
        )) {
            is Outcome.Ok -> {
                emit(Msg.BotPayment(null))
                paid.value.url?.let { emit(Msg.BotUrl(it)) }
                emit(Msg.BotNotice(paid.value.kind))
            }
            is Outcome.Err -> {
                if (snapshot().botPayment?.formId == pending.formId) {
                    emit(Msg.BotPayment(pending.copy(busy = false)))
                }
                handleError(paid.telegramError, false)
            }
        }
    }
}

/** No saved card: card entry happens on the payment provider's own page. */
internal fun DialogExecutor.openBotPaymentProvider() {
    val pending = snapshot().botPayment ?: return
    emit(Msg.BotPayment(null))
    if (pending.providerUrl.isBlank()) {
        emit(
            Msg.BotNotice(
                "FAILED provider-url: server returned an empty provider URL",
            ),
        )
    } else {
        emit(Msg.BotUrl(pending.providerUrl))
    }
}

internal fun DialogExecutor.confirmBotLogin(writeAllowed: Boolean, sharePhoneNumber: Boolean) {
    val pending = snapshot().botLogin ?: return
    emit(Msg.BotLogin(null))
    work.launch {
        when (val accepted = client.acceptUrlAuth(
            chatId.value, pending.messageId, pending.buttonId, pending.url,
            writeAllowed = writeAllowed, sharePhoneNumber = sharePhoneNumber,
        )) {
            is Outcome.Ok -> {
                if (accepted.value.subtitle.isEmpty()) {
                    emit(
                        Msg.BotNotice(
                            "FAILED login-url: server accepted the login but " +
                                "returned an empty URL",
                        ),
                    )
                } else {
                    emit(Msg.BotUrl(accepted.value.subtitle))
                }
            }
            is Outcome.Err -> handleError(accepted.telegramError, false)
        }
    }
}

internal fun DialogExecutor.cancelBotLogin() {
    val pending = snapshot().botLogin ?: return
    emit(Msg.BotLogin(null))
    work.launch {
        when (val declined = client.declineUrlAuth(pending.url)) {
            is Outcome.Ok -> {
                if (!declined.value) {
                    emit(
                        Msg.BotNotice(
                            "FAILED decline-url-auth: server returned false",
                        ),
                    )
                }
            }

            is Outcome.Err -> handleError(declined.telegramError, false)
        }
    }
}
