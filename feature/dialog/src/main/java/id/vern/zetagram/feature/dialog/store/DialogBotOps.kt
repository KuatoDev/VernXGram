package id.vern.zetagram.feature.dialog.store

import kotlinx.coroutines.launch
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.ReplyButton
import id.vern.zetagram.core.models.RequestPeerSpec
import id.vern.zetagram.feature.dialog.BotPaymentConfirmation
import id.vern.zetagram.feature.dialog.BotRequestPeerState
import id.vern.zetagram.feature.dialog.BotShareState
import id.vern.zetagram.feature.dialog.BotWebAppSession

internal fun DialogExecutor.loadSendAsPeers() {
    if (snapshot().sendAsLoading) return
    emit(Msg.SendAsPeers(emptyList(), loading = true))
    work.launch {
        when (val result = client.getSendAsPeers(chatId)) {
            is Outcome.Ok -> emit(Msg.SendAsPeers(result.value))
            is Outcome.Err -> {
                emit(Msg.SendAsPeers(null))
                handleError(result.telegramError, false)
            }
        }
    }
}

internal suspend fun DialogExecutor.withBotButtonBusy(
    messageId: Int,
    buttonIndex: Int,
    block: suspend () -> Unit,
) {
    emit(Msg.BotButtonBusy(messageId, buttonIndex))
    try {
        block()
    } finally {
        if (snapshot().botBusyMessageId == messageId &&
            snapshot().botBusyButtonIndex == buttonIndex
        ) {
            emit(Msg.BotButtonBusy(null))
        }
    }
}

internal fun DialogExecutor.openRequestPeer(
    messageId: Int,
    button: ReplyButton,
    buttonIndex: Int,
) {
    work.launch {
        withBotButtonBusy(messageId, buttonIndex) {
            val spec = when (
                val result = client.getRequestPeerButton(chatId, messageId, buttonIndex, button.text)
            ) {
                is Outcome.Ok -> result.value
                is Outcome.Err -> {
                    handleError(result.telegramError, false)
                    return@withBotButtonBusy
                }
            }
            emit(Msg.BotRequestPeer(BotRequestPeerState(messageId, spec)))
            val botPeerId = snapshot().messages.firstOrNull { it.id.id == messageId }?.senderId
                ?: chatId
            val targets = requestPeerTargets(spec, botPeerId)
            val current = snapshot().botRequestPeer
            if (current?.messageId == messageId && current.spec == spec) {
                emit(Msg.BotRequestPeer(current.copy(targets = targets, loading = false)))
            }
        }
    }
}

private suspend fun DialogExecutor.requestPeerTargets(
    spec: RequestPeerSpec,
    botPeerId: PeerId,
): List<Chat> {
    if (spec.kind == "create_bot") return emptyList()
    var chats = warmup?.chats().orEmpty()
    if (chats.isEmpty()) {
        when (val result = client.getChats()) {
            is Outcome.Ok -> {
                warmup?.upsertChats(result.value)
                chats = result.value
            }

            is Outcome.Err -> handleError(result.telegramError, false)
        }
    }
    val byId = chats.associateBy { it.id }.toMutableMap()
    if (spec.kind == "user") {
        when (val contacts = client.getContacts()) {
            is Outcome.Ok -> contacts.value.forEach { contact ->
                byId.putIfAbsent(
                    contact.id,
                    Chat(
                        id = contact.id,
                        title = contact.title,
                        isBot = contact.isBot,
                        isContact = true,
                    ),
                )
            }

            is Outcome.Err -> Unit
        }
    }
    val selfId = sessionStore?.readAuthorizedUserId()
    val basic = byId.values.filter { chat ->
        !chat.left && chat.id != selfId && when (spec.kind) {
            "user" -> chat.id.value > 0 &&
                (spec.bot == null || chat.isBot == spec.bot)
            "chat" -> chat.isGroup &&
                (spec.forum == null || chat.isForum == spec.forum)
            "broadcast" -> chat.isChannel && !chat.isGroup
            else -> false
        }
    }.sortedBy { it.title.lowercase() }
    // premium/creator/has_username/bot_participant are not in the dialog
    // list; prove them from the server and keep only proven matches.
    val needsFlags = spec.premium != null || spec.creator ||
        spec.botParticipant || spec.hasUsername != null
    if (!needsFlags || basic.isEmpty()) return basic
    val flags = when (
        val result = client.getRequestPeerTargetFlags(
            botPeerId = botPeerId,
            peerIds = basic.map { it.id },
            needPremium = spec.premium != null,
            needCreator = spec.creator,
            needHasUsername = spec.hasUsername != null,
            needBotParticipant = spec.botParticipant,
        )
    ) {
        is Outcome.Ok -> result.value.associateBy { it.peerId }
        is Outcome.Err -> {
            handleError(result.telegramError, false)
            return emptyList()
        }
    }
    return basic.filter { chat ->
        val row = flags[chat.id]
        (spec.premium == null || row?.premium == spec.premium) &&
            (!spec.creator || row?.creator == true) &&
            (!spec.botParticipant || row?.botParticipant == true) &&
            (spec.hasUsername == null || row?.hasUsername == spec.hasUsername)
    }
}

internal fun DialogExecutor.confirmRequestPeer(peerIds: List<PeerId>) {
    val pending = snapshot().botRequestPeer ?: return
    if (pending.sending || peerIds.isEmpty() || peerIds.size > pending.spec.maxQuantity) return
    emit(Msg.BotRequestPeer(pending.copy(sending = true)))
    work.launch {
        when (
            val result = client.sendBotRequestedPeer(
                chatId, pending.messageId, pending.spec.buttonId, peerIds,
            )
        ) {
            is Outcome.Ok -> emit(Msg.BotRequestPeer(null))
            is Outcome.Err -> {
                emit(Msg.BotRequestPeer(pending.copy(sending = false)))
                handleError(result.telegramError, false)
            }
        }
    }
}

internal fun DialogExecutor.loadBotMenuButton(profileRequestAtStart: Int) {
    work.launch {
        when (val result = client.getBotMenuButton(chatId.value)) {
            is Outcome.Ok -> {
                if (profileRequestAtStart != profileRequest) return@launch
                val text = result.value.title.takeIf {
                    result.value.id == "webapp" && it.isNotBlank()
                }
                emit(Msg.BotMenuButton(text))
            }

            is Outcome.Err -> Unit
        }
    }
}

internal fun DialogExecutor.openBotMenuWebApp() {
    val current = snapshot()
    if (current.botWebApp != null || current.botBusyMessageId == -2) return
    val buttonText = current.botMenuButtonText
    if (!current.isBot || buttonText.isNullOrBlank()) {
        emit(
            Msg.BotNotice(
                "FAILED bot-menu-webapp: this bot has no WebApp menu button",
            ),
        )
        return
    }
    work.launch {
        withBotButtonBusy(-2, -2) {
            when (
                val result = client.requestBotWebView(
                    chatId.value, chatId.value, "main", "", "", "", "android",
                )
            ) {
                // Same named failure as the inline WebApp button path: an
                // empty URL must not open a blank WebView dialog.
                is Outcome.Ok -> if (result.value.url.isBlank()) {
                    emit(
                        Msg.BotNotice(
                            "FAILED webview-url: server returned an empty " +
                                "WebView URL",
                        ),
                    )
                } else {
                    emit(
                        Msg.BotWebApp(
                            BotWebAppSession(
                                url = result.value.url,
                                botId = chatId,
                                buttonText = buttonText,
                                queryId = result.value.queryId,
                                fullsize = result.value.fullsize,
                            ),
                        ),
                    )
                }

                is Outcome.Err -> handleError(result.telegramError, false)
            }
        }
    }
}

internal fun DialogExecutor.emitBotWebAppEvent(type: String, dataJson: String) {
    if (snapshot().botWebApp != null) emit(Msg.BotWebAppEvent(type, dataJson))
}

internal fun DialogExecutor.botWebAppSendData(data: String) {
    val session = snapshot().botWebApp ?: return
    work.launch {
        when (val result = client.sendWebViewData(session.botId.value, session.buttonText, data)) {
            is Outcome.Ok -> emit(Msg.BotWebApp(null))
            is Outcome.Err -> handleError(result.telegramError, false)
        }
    }
}

internal fun DialogExecutor.botWebAppInvoice(slug: String) {
    if (snapshot().botWebApp == null || slug.isBlank()) return
    work.launch {
        when (val form = client.getPaymentForm(0, 0, slug)) {
            is Outcome.Ok -> {
                val value = form.value
                when (value.kind) {
                    "stars" -> emit(
                        Msg.BotPayment(
                            BotPaymentConfirmation(
                                formId = value.formId,
                                messageId = 0,
                                title = value.title,
                                total = value.total,
                                currency = value.currency,
                                slug = slug,
                            ),
                        ),
                    )

                    "star_gift" -> {
                        emitBotWebAppEvent(
                            "invoice_closed",
                            """{"slug":${jsonString(slug)},"status":"failed"}""",
                        )
                        emit(
                            Msg.BotNotice(
                                "FAILED pay-star-gift: a star gift form must not be " +
                                    "paid as an invoice",
                            ),
                        )
                    }

                    else -> {
                        emitBotWebAppEvent(
                            "invoice_closed",
                            """{"slug":${jsonString(slug)},"status":"failed"}""",
                        )
                        emit(
                            Msg.BotNotice(
                                "FAILED provider-checkout: payment provider checkout " +
                                    "is not integrated in this build",
                            ),
                        )
                    }
                }
            }

            is Outcome.Err -> {
                emitBotWebAppEvent(
                    "invoice_closed",
                    """{"slug":${jsonString(slug)},"status":"failed"}""",
                )
                handleError(form.telegramError, false)
            }
        }
    }
}

internal fun DialogExecutor.botWebAppWriteAccess() {
    val session = snapshot().botWebApp ?: return
    work.launch {
        val status = when (val result = client.allowBotSendMessage(session.botId)) {
            is Outcome.Ok -> if (result.value) "allowed" else "cancelled"
            is Outcome.Err -> {
                handleError(result.telegramError, false)
                "cancelled"
            }
        }
        emitBotWebAppEvent("write_access_requested", """{"status":"$status"}""")
    }
}

internal fun DialogExecutor.botWebAppRequestContact() {
    if (snapshot().botWebApp == null) return
    // Same own-contact share confirmation as the bot keyboard button; the
    // confirmation result reports `phone_requested` to the WebApp.
    webAppContactPending = true
    requestOwnContact()
}

internal fun DialogExecutor.botWebAppCustomMethod(
    requestId: String,
    method: String,
    paramsJson: String,
) {
    val session = snapshot().botWebApp ?: return
    work.launch {
        when (val result = client.invokeWebViewCustomMethod(session.botId, method, paramsJson)) {
            is Outcome.Ok -> emitBotWebAppEvent(
                "custom_method_invoked",
                """{"req_id":${jsonString(requestId)},"result":${result.value.ifBlank { "null" }}}""",
            )

            is Outcome.Err -> emitBotWebAppEvent(
                "custom_method_invoked",
                """{"req_id":${jsonString(requestId)},"error":${jsonString(result.message)}}""",
            )
        }
    }
}

internal fun DialogExecutor.botWebAppEmojiStatus(documentId: Long, until: Int) {
    if (snapshot().botWebApp == null) return
    work.launch {
        when (val result = client.setOwnEmojiStatus(documentId, until)) {
            is Outcome.Ok -> emitBotWebAppEvent(
                if (result.value) "emoji_status_set" else "emoji_status_failed",
                if (result.value) "{}" else """{"error":"SERVER_ERROR"}""",
            )

            is Outcome.Err -> {
                emitBotWebAppEvent(
                    "emoji_status_failed",
                    """{"error":${jsonString(result.message)}}""",
                )
            }
        }
    }
}

internal fun DialogExecutor.botWebAppShareMessage(preparedId: String) {
    if (snapshot().botWebApp == null || preparedId.isBlank()) return
    emit(Msg.BotShare(BotShareState(preparedId)))
    work.launch {
        var chats = warmup?.chats().orEmpty()
        if (chats.isEmpty()) {
            when (val result = client.getChats()) {
                is Outcome.Ok -> {
                    warmup?.upsertChats(result.value)
                    chats = result.value
                }

                is Outcome.Err -> handleError(result.telegramError, false)
            }
        }
        val current = snapshot().botShare
        if (current?.preparedId == preparedId) {
            emit(
                Msg.BotShare(
                    current.copy(
                        targets = chats.filter { !it.left }.sortedBy { it.title.lowercase() },
                        loading = false,
                    ),
                ),
            )
        }
    }
}

internal fun DialogExecutor.confirmBotShare(peerId: PeerId) {
    val session = snapshot().botWebApp ?: return
    val pending = snapshot().botShare ?: return
    if (pending.sending) return
    emit(Msg.BotShare(pending.copy(sending = true)))
    work.launch {
        when (
            val result = client.sendPreparedInlineMessage(
                peerId, session.botId, pending.preparedId,
            )
        ) {
            is Outcome.Ok -> {
                emit(Msg.BotShare(null))
                emitBotWebAppEvent("prepared_message_sent", "{}")
            }

            is Outcome.Err -> {
                emit(Msg.BotShare(null))
                emitBotWebAppEvent(
                    "prepared_message_failed",
                    """{"error":${jsonString(result.message)}}""",
                )
                handleError(result.telegramError, false)
            }
        }
    }
}

internal fun DialogExecutor.botWebAppSwitchInline(query: String, chatTypes: List<String>) {
    val session = snapshot().botWebApp ?: return
    work.launch {
        val username = snapshot().senders[session.botId]?.username
            ?: when (val profile = client.getProfile(session.botId)) {
                is Outcome.Ok -> {
                    sessionStore?.upsertProfile(profile.value)
                    profile.value.username
                }

                is Outcome.Err -> null
            }
        if (username.isNullOrBlank()) {
            emit(Msg.BotNotice("inline-switch"))
            return@launch
        }
        emit(Msg.BotWebApp(null))
        // Chat-type restriction is honoured by staying in this dialog when
        // it matches; other types still need a chat switch the composer
        // cannot do, so the draft is prepared here either way.
        applyDraft("@$username${query.takeIf { it.isNotBlank() }?.let { " $it" } ?: " "}")
    }
}

internal fun DialogExecutor.botWebAppProlong() {
    val session = snapshot().botWebApp ?: return
    val queryId = session.queryId ?: return
    work.launch {
        client.prolongWebView(chatId, session.botId, queryId)
    }
}

internal fun jsonString(value: String): String = buildString(value.length + 2) {
    append('"')
    value.forEach { ch ->
        when (ch) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (ch.code < 0x20) append("\\u%04x".format(ch.code)) else append(ch)
        }
    }
    append('"')
}
