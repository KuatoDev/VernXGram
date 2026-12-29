package id.vern.zetagram.feature.dialog.store

import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import id.vern.zetagram.core.common.AppLog
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.common.telegram.TelegramError
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.ForumIo
import id.vern.zetagram.core.models.ForumTopic
import id.vern.zetagram.core.models.NotifySettings
import id.vern.zetagram.feature.dialog.encodeForumTopics
import id.vern.zetagram.feature.dialog.forgetEvictedDialogMeta
import id.vern.zetagram.feature.dialog.parseForumTopics
import id.vern.zetagram.feature.dialog.topicsMetaKey

internal fun DialogExecutor.probesTopics(cachedChat: Chat?): Boolean =
    cachedChat?.isForum == true || snapshot().isForum || (forumUnknown && cachedChat == null && threadTopMsgId <= 0 && ForumIo.isChannelPeer(
        chatId,
    ))

internal fun DialogExecutor.loadTopicHeader() {
    val topicId = threadTopMsgId
    if (topicId <= 0 || topicHeaderJob?.isActive == true) return
    topicHeaderJob = work.launch {
        unreadMutex.withLock {
            when (val result = client.getForumTopicsById(chatId, listOf(topicId))) {
                is Outcome.Ok -> {
                    val topic = result.value.topics.firstOrNull { it.id == topicId }
                    if (topic != null) {
                        emit(
                            Msg.TopicHeader(
                                title = topic.title,
                                iconColor = topic.iconColor,
                                iconEmojiId = topic.iconEmojiId,
                            ),
                        )
                        emit(Msg.TopicClosed(topic.closed))
                        emit(Msg.UnreadCount(topic.unreadCount))
                        applyUnreadCounters(
                            topic.unreadMentionsCount, topic.unreadReactionsCount
                        )
                        emit(
                            Msg.ReadInbox(
                                maxOf(
                                    snapshot().readInboxMaxId, topic.readInboxMaxId
                                )
                            )
                        )
                    }
                }

                is Outcome.Err -> {
                    if (!isNotForumError(result.telegramError)) {
                        handleError(result.telegramError, false)
                    }
                }
            }
        }
    }
}

internal fun DialogExecutor.isNotForumError(error: TelegramError): Boolean {
    val type = error.type.uppercase()
    return type.contains("CHANNEL_FORUM_MISSING") || type.contains("CHANNEL_MONOFORUM")
}

internal suspend fun DialogExecutor.persistForumFlag(isForum: Boolean) {
    val stored = warmup?.chats().orEmpty().firstOrNull { it.id == chatId } ?: return
    if (stored.isForum == isForum) return
    warmup?.upsertChats(listOf(stored.copy(isForum = isForum)))
}

private suspend fun DialogExecutor.hydrateTopics(gen: Int) {
    if (snapshot().topics.isNotEmpty()) return
    val ram = memory.topics.get(chatId.value)
    if (ram.isNotEmpty()) {
        emit(Msg.Topics(ram, ram.size, append = false))
        return
    }
    val parsed = parseForumTopics(
        sessionStore?.readMeta(topicsMetaKey(chatId.value)),
    )
    if (gen != historyGen || parsed.isEmpty() || snapshot().topics.isNotEmpty()) return
    memory.topics.put(chatId.value, parsed)
    AppLog.api("dialog", "topics cache chat=${chatId.value} count=${parsed.size}")
    emit(Msg.Topics(parsed, parsed.size, append = false))
}

internal fun DialogExecutor.loadTopics(
    reset: Boolean,
    gen: Int = historyGen,
    quiet: Boolean = false,
) {
    work.launch {
        if (gen != historyGen) return@launch
        if (reset) {
            if (topicsLoadingGen == gen) return@launch
            topicsLoadingGen = gen
        }
        try {
            if (!quiet) emit(Msg.Error(null))
            if (reset) {
                hydrateTopics(gen)
                if (gen != historyGen) return@launch
                if (!quiet && snapshot().topics.isNotEmpty()) emit(Msg.Loading(false))
            }
            if (!quiet && snapshot().topics.isEmpty()) emit(Msg.LoadingTopics(true))
            val last = if (reset) {
                null
            } else {
                snapshot().topics.let { topics ->
                    topics.lastOrNull { !it.pinned } ?: topics.lastOrNull()
                }
            }
            AppLog.api("dialog", "getForumTopics start chat=${chatId.value}")
            val result = client.getForumTopics(
                chatId,
                offsetDate = last?.topMessageDate?.takeIf { it != 0 } ?: last?.date ?: 0,
                offsetId = last?.topMessageId ?: 0,
                offsetTopic = last?.id ?: 0,
            )
            if (gen != historyGen) return@launch
            when (result) {
                is Outcome.Ok -> {
                    val page = result.value
                    forumUnknown = false
                    emit(Msg.IsForum(true))
                    persistForumFlag(true)
                    if (gen != historyGen) return@launch
                    emit(Msg.Topics(page.topics, page.count, append = !reset))
                    val loaded =
                        if (reset) page.topics.size else snapshot().topics.size + page.topics.size
                    emit(Msg.HasMoreTopics(loaded < page.count && page.topics.isNotEmpty()))
                    if (reset) {
                        memory.topics.put(chatId.value, page.topics)
                        sessionStore?.writeMeta(
                            topicsMetaKey(chatId.value),
                            encodeForumTopics(page.topics),
                        )
                    }
                }

                is Outcome.Err -> {
                    if (quiet) {
                        // The open topic's history stays authoritative; a failed
                        // tab list must not banner over it or flip the forum flag.
                        return@launch
                    }
                    if (isNotForumError(result.telegramError)) {
                        confirmedNonForum = true
                        forumUnknown = false
                        emit(Msg.IsForum(false))
                        emit(Msg.Topics(emptyList(), 0, append = false))
                        emit(Msg.HasMoreTopics(false))
                        emit(Msg.LoadingTopics(false))
                        persistForumFlag(false)
                        if (gen == historyGen) refresh()
                        return@launch
                    }
                    handleError(result.telegramError, reset && snapshot().topics.isEmpty())
                }
            }
        } finally {
            val ownsReset = reset && topicsLoadingGen == gen
            if (ownsReset) topicsLoadingGen = -1
            if (!quiet && gen == historyGen && (ownsReset || topicsLoadingGen != gen)) {
                emit(Msg.LoadingTopics(false))
                emit(Msg.Loading(false))
            }
        }
    }
}

internal fun DialogExecutor.loadMoreTopics() {
    if (snapshot().loadingTopics || !snapshot().hasMoreTopics) return
    loadTopics(reset = false, quiet = threadTopMsgId > 0)
}

internal fun DialogExecutor.toggleTopicHidden(
    topicId: Int,
    hidden: Boolean,
) {
    if (!snapshot().canManageTopics) return
    val previous = snapshot().topics
    val current = previous.firstOrNull { it.id == topicId } ?: return
    if (current.hidden == hidden) return
    val next = previous.map { topic ->
        if (topic.id != topicId) {
            topic
        } else {
            topic.copy(hidden = hidden, closed = if (hidden) true else topic.closed)
        }
    }
    emit(Msg.Topics(next, snapshot().topicsCount, append = false))
    work.launch {
        when (val result = client.editForumTopicHidden(chatId, topicId, hidden)) {
            is Outcome.Ok -> {
                persistForumTopics(next)
            }

            is Outcome.Err -> {
                persistForumTopics(previous)
                emit(Msg.Topics(previous, snapshot().topicsCount, append = false))
                handleError(result.telegramError, false)
            }
        }
    }
}

internal suspend fun DialogExecutor.persistForumTopics(topics: List<ForumTopic>) {
    val evicted = memory.topics.put(chatId.value, topics)
    forgetEvictedDialogMeta(sessionStore, evicted, ::topicsMetaKey)
    sessionStore?.writeMeta(
        topicsMetaKey(chatId.value),
        encodeForumTopics(topics),
    )
}

/**
 * Runs one topic write with progress in state. Manage-topics actions are
 * gated on canManageTopics here as well as in the menu;
 * notification and mute writes are the account's own and need no admin right.
 * A failure rolls the optimistic list back and surfaces the server error as-is.
 */
private fun DialogExecutor.runTopicAction(
    topicId: Int,
    optimistic: List<ForumTopic>? = null,
    call: suspend () -> Outcome<Unit>,
    onSuccess: () -> Unit = {},
    onFailure: () -> Unit = {},
) {
    if (topicId in snapshot().topicActionsInFlight) return
    val previous = snapshot().topics
    val previousCount = snapshot().topicsCount
    emit(Msg.TopicActionError(null))
    emit(Msg.TopicActionInFlight(topicId, true))
    if (optimistic != null) {
        val count = if (optimistic.size < previous.size) {
            (previousCount - (previous.size - optimistic.size)).coerceAtLeast(optimistic.size)
        } else {
            previousCount
        }
        emit(Msg.Topics(optimistic, count, append = false))
    }
    work.launch {
        try {
            when (val result = call()) {
                is Outcome.Ok -> {
                    if (optimistic != null) persistForumTopics(snapshot().topics)
                    onSuccess()
                }

                is Outcome.Err -> {
                    if (optimistic != null) {
                        emit(Msg.Topics(previous, previousCount, append = false))
                        persistForumTopics(previous)
                    }
                    onFailure()
                    AppLog.warn("dialog", result.telegramError.logLine())
                    emit(Msg.TopicActionError(result.telegramError))
                }
            }
        } finally {
            emit(Msg.TopicActionInFlight(topicId, false))
        }
    }
}

internal fun DialogExecutor.createTopic(
    title: String,
    randomId: Long,
    iconColor: Int?,
    iconEmojiId: Long?,
) {
    if (!snapshot().canManageTopics || title.isBlank() || randomId == 0L) return
    runTopicAction(
        topicId = 0,
        call = { client.createForumTopic(chatId, title.trim(), randomId, iconColor, iconEmojiId) },
        onSuccess = { loadTopics(reset = true) },
    )
}

internal fun DialogExecutor.editTopic(
    topicId: Int,
    title: String?,
    iconEmojiId: Long?,
) {
    if (!snapshot().canManageTopics) return
    if (title == null && iconEmojiId == null) return
    val next = snapshot().topics.map { topic ->
        if (topic.id != topicId) {
            topic
        } else {
            topic.copy(
                title = title?.trim()?.takeIf { it.isNotEmpty() } ?: topic.title,
                iconEmojiId = when {
                    iconEmojiId == null -> topic.iconEmojiId
                    iconEmojiId == 0L -> null
                    else -> iconEmojiId
                },
            )
        }
    }
    runTopicAction(
        topicId = topicId,
        optimistic = next,
        call = { client.editForumTopic(chatId, topicId, title?.trim(), iconEmojiId) },
    )
}

internal fun DialogExecutor.pinTopic(
    topicId: Int,
    pinned: Boolean,
) {
    if (!snapshot().canManageTopics) return
    val topics = snapshot().topics
    val current = topics.firstOrNull { it.id == topicId } ?: return
    if (current.pinned == pinned) return
    val nextOrder = (topics.filter { it.pinned }.maxOfOrNull { it.pinnedOrder }
        ?.takeIf { it != Int.MAX_VALUE } ?: -1) + 1
    val next = topics.map { topic ->
        if (topic.id != topicId) {
            topic
        } else {
            topic.copy(
                pinned = pinned,
                pinnedOrder = if (pinned) nextOrder else Int.MAX_VALUE,
            )
        }
    }
    runTopicAction(
        topicId = topicId,
        optimistic = next,
        call = { client.pinForumTopic(chatId, topicId, pinned) },
    )
}

internal fun DialogExecutor.reorderPinnedTopics(order: List<Int>) {
    if (!snapshot().canManageTopics || order.size < 2) return
    val positions = order.withIndex().associate { (index, id) -> id to index }
    val next = snapshot().topics.map { topic ->
        val position = positions[topic.id]
        if (position == null) topic else topic.copy(pinned = true, pinnedOrder = position)
    }
    runTopicAction(
        topicId = 0,
        optimistic = next,
        call = { client.reorderPinnedForumTopics(chatId, order) },
    )
}

internal fun DialogExecutor.deleteTopic(topicId: Int) {
    if (!snapshot().canManageTopics || topicId == 1) return
    val next = snapshot().topics.filterNot { it.id == topicId }
    if (next.size == snapshot().topics.size) return
    runTopicAction(
        topicId = topicId,
        optimistic = next,
        call = { client.deleteForumTopic(chatId, topicId) },
    )
}

internal fun DialogExecutor.loadTopicNotifications(topicId: Int) {
    if (topicId in snapshot().topicNotifyLoading) return
    emit(Msg.TopicActionError(null))
    emit(Msg.TopicNotifyLoading(topicId, true))
    work.launch {
        try {
            when (val result = client.getForumTopicNotifications(chatId, topicId)) {
                is Outcome.Ok -> emit(Msg.TopicNotifySettings(topicId, result.value))
                is Outcome.Err -> {
                    AppLog.warn("dialog", result.telegramError.logLine())
                    emit(Msg.TopicActionError(result.telegramError))
                }
            }
        } finally {
            emit(Msg.TopicNotifyLoading(topicId, false))
        }
    }
}

internal fun DialogExecutor.setTopicNotifications(
    topicId: Int,
    settings: NotifySettings,
) {
    val previous = snapshot().topicNotifySettings[topicId]
    emit(Msg.TopicNotifySettings(topicId, settings))
    runTopicAction(
        topicId = topicId,
        optimistic = snapshot().topics.map { topic ->
            if (topic.id != topicId) {
                topic
            } else {
                topic.copy(muteUntil = settings.muteUntil, hasNotifySettings = true)
            }
        },
        call = {
            val baselineResult = if (previous != null) {
                Outcome.Ok(previous)
            } else {
                client.getForumTopicNotifications(chatId, topicId)
            }
            when (baselineResult) {
                is Outcome.Err -> baselineResult
                is Outcome.Ok -> {
                    val baseline = baselineResult.value
                    client.setForumTopicNotifications(
                        chatId = chatId,
                        topicId = topicId,
                        showPreviews = settings.showPreviews.takeIf {
                            !settings.previewInherited &&
                                (baseline.previewInherited ||
                                    baseline.showPreviews != settings.showPreviews)
                        },
                        silent = settings.silent.takeIf { baseline.silent != it },
                        muteUntil = settings.muteUntil.takeIf { baseline.muteUntil != it },
                        storiesMuted = settings.storiesMuted.takeIf {
                            baseline.storiesMuted != it
                        },
                        storiesHideSender = settings.storiesHideSender.takeIf {
                            baseline.storiesHideSender != it
                        },
                        sound = "keep",
                    )
                }
            }
        },
        onFailure = {
            if (previous != null) emit(Msg.TopicNotifySettings(topicId, previous))
        },
    )
}

internal fun DialogExecutor.setTopicMute(
    topicId: Int,
    muteUntil: Int,
) {
    val previous = snapshot().topicNotifySettings[topicId]
    if (previous != null) {
        emit(Msg.TopicNotifySettings(topicId, previous.copy(muteUntil = muteUntil)))
    }
    runTopicAction(
        topicId = topicId,
        optimistic = snapshot().topics.map { topic ->
            if (topic.id != topicId) {
                topic
            } else {
                topic.copy(muteUntil = muteUntil, hasNotifySettings = true)
            }
        },
        call = { client.setForumTopicMute(chatId, topicId, muteUntil) },
        onFailure = {
            if (previous != null) emit(Msg.TopicNotifySettings(topicId, previous))
        },
    )
}
