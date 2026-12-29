package id.vern.zetagram.feature.dialog.store

import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import id.vern.zetagram.core.common.AppLog
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.common.PerfLog
import id.vern.zetagram.core.common.telegram.TelegramError
import id.vern.zetagram.core.markup.forSend
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.ChatActionKind
import id.vern.zetagram.core.models.ForumIo
import id.vern.zetagram.core.models.ForumTopic
import id.vern.zetagram.core.models.InlineBotResult
import id.vern.zetagram.core.models.InlineBotResults
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.MessageId
import id.vern.zetagram.core.models.MessageViewers
import id.vern.zetagram.core.models.OutboxReadState
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.Profile
import id.vern.zetagram.core.models.ReactionChoice
import id.vern.zetagram.core.models.ReadReceiptConfig
import id.vern.zetagram.core.models.ReplyButton
import id.vern.zetagram.core.models.ReplyButtonType
import id.vern.zetagram.core.models.ReplyMarkups
import id.vern.zetagram.core.models.SavedGif
import id.vern.zetagram.core.models.StickerPack
import id.vern.zetagram.core.models.StyledText
import id.vern.zetagram.core.models.TextEntities
import id.vern.zetagram.core.models.TextEntity
import id.vern.zetagram.core.models.TypingPresence
import id.vern.zetagram.core.models.UploadItem
import id.vern.zetagram.core.models.canForwardFrom
import id.vern.zetagram.core.models.canSelectAsForwardRecipient
import id.vern.zetagram.core.models.canShowMessageViewers
import id.vern.zetagram.core.models.canShowOutboxReadDate
import id.vern.zetagram.core.models.geoPlace
import id.vern.zetagram.core.models.requiresForwardPhotoRight
import id.vern.zetagram.core.models.isPlaceholderPeerTitle
import id.vern.zetagram.core.models.peerAvatarCacheKey
import id.vern.zetagram.core.models.playedMediaKind
import id.vern.zetagram.core.models.preferredPeerTitle
import id.vern.zetagram.feature.dialog.ComposerAt
import id.vern.zetagram.feature.dialog.ComposerAtToken
import id.vern.zetagram.feature.dialog.ComposerPanels
import id.vern.zetagram.feature.dialog.DialogStore
import id.vern.zetagram.feature.dialog.DraftMention
import id.vern.zetagram.feature.dialog.InlineBotQuery
import id.vern.zetagram.feature.dialog.MentionCandidate
import id.vern.zetagram.feature.dialog.PinnedBarMemory
import id.vern.zetagram.feature.dialog.SEARCH_DEBOUNCE_MS
import id.vern.zetagram.feature.dialog.SavedGifMemory
import id.vern.zetagram.feature.dialog.SenderTagMemory
import id.vern.zetagram.feature.dialog.StickerCatalogMemory
import id.vern.zetagram.feature.dialog.StickerPackMemory
import id.vern.zetagram.feature.dialog.applyMessageEdit
import id.vern.zetagram.feature.dialog.historyPagingAllowed
import id.vern.zetagram.feature.dialog.isTransientSendFailure
import id.vern.zetagram.feature.dialog.jumpNeedsFetch
import id.vern.zetagram.feature.dialog.localMediaCacheKey
import id.vern.zetagram.feature.dialog.localMediaPath
import id.vern.zetagram.feature.dialog.mergeSenderTags
import id.vern.zetagram.feature.dialog.nextRetryText
import id.vern.zetagram.feature.dialog.parseUpdateMessageId
import id.vern.zetagram.network.bridge.MtprotoClient
import id.vern.zetagram.network.bridge.MtprotoUpdate
import kotlin.time.Duration.Companion.milliseconds

internal fun eligibleForwardTargets(
    chats: List<Chat>,
    requiresPhotos: Boolean,
    selfPeerId: PeerId?,
): List<Chat> = chats.filter {
    it.canSelectAsForwardRecipient(requiresPhotos, selfPeerId)
}

internal fun DialogExecutor.openForward(message: Message) {
    emit(Msg.ForwardHint(null))
    emit(Msg.ForwardMessage(message))
    emit(Msg.ForwardQuery(""))
    val needsPhotos = message.requiresForwardPhotoRight()
    work.launch {
        val selfId = sessionStore?.readAuthorizedUserId()
        var targets = eligibleForwardTargets(warmup?.chats().orEmpty(), needsPhotos, selfId)
        if (targets.isEmpty()) {
            when (val result = client.getChats()) {
                is Outcome.Ok -> {
                    warmup?.upsertChats(result.value)
                    targets = eligibleForwardTargets(result.value, needsPhotos, selfId)
                }
                is Outcome.Err -> handleError(result.telegramError, false)
            }
        }
        emit(Msg.ForwardTargets(targets))
    }
}

internal fun DialogExecutor.forwardTo(
    toChatId: PeerId,
    dropAuthor: Boolean = false,
    dropMediaCaptions: Boolean = false,
) {
    val current = snapshot()
    val message = current.forwardMessage ?: return
    if (current.forwarding || !message.canForwardFrom(current.canForward)) return
    val dest = current.forwardTargets.firstOrNull { it.id == toChatId } ?: return
    emit(Msg.Forwarding(true))
    work.launch {
        when (
            val result = client.forwardMessages(
                fromChatId = chatId,
                messageIds = listOf(message.id.id),
                toChatId = dest.id,
                dropAuthor = dropAuthor,
                dropMediaCaptions = dropMediaCaptions,
            )
        ) {
            is Outcome.Ok -> {
                if (toChatId == chatId) {
                    result.value.forEach { emit(Msg.Append(it)) }
                    warmup?.upsertMessages(result.value)
                }
                val title = snapshot().forwardTargets.firstOrNull { it.id == toChatId }?.title
                    ?: toChatId.value.toString()
                emit(Msg.ForwardHint(title))
                emit(Msg.ForwardMessage(null))
                emit(Msg.ForwardQuery(""))
            }
            is Outcome.Err -> handleError(result.telegramError, false)
        }
        emit(Msg.Forwarding(false))
    }
}
