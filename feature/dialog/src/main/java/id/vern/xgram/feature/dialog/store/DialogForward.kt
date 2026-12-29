package id.vern.xgram.feature.dialog.store

import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import id.vern.xgram.core.common.AppLog
import id.vern.xgram.core.common.Outcome
import id.vern.xgram.core.common.PerfLog
import id.vern.xgram.core.common.telegram.TelegramError
import id.vern.xgram.core.markup.forSend
import id.vern.xgram.core.models.Chat
import id.vern.xgram.core.models.ChatActionKind
import id.vern.xgram.core.models.ForumIo
import id.vern.xgram.core.models.ForumTopic
import id.vern.xgram.core.models.InlineBotResult
import id.vern.xgram.core.models.InlineBotResults
import id.vern.xgram.core.models.Message
import id.vern.xgram.core.models.MessageId
import id.vern.xgram.core.models.MessageViewers
import id.vern.xgram.core.models.OutboxReadState
import id.vern.xgram.core.models.PeerId
import id.vern.xgram.core.models.Profile
import id.vern.xgram.core.models.ReactionChoice
import id.vern.xgram.core.models.ReadReceiptConfig
import id.vern.xgram.core.models.ReplyButton
import id.vern.xgram.core.models.ReplyButtonType
import id.vern.xgram.core.models.ReplyMarkups
import id.vern.xgram.core.models.SavedGif
import id.vern.xgram.core.models.StickerPack
import id.vern.xgram.core.models.StyledText
import id.vern.xgram.core.models.TextEntities
import id.vern.xgram.core.models.TextEntity
import id.vern.xgram.core.models.TypingPresence
import id.vern.xgram.core.models.UploadItem
import id.vern.xgram.core.models.canForwardFrom
import id.vern.xgram.core.models.canSelectAsForwardRecipient
import id.vern.xgram.core.models.canShowMessageViewers
import id.vern.xgram.core.models.canShowOutboxReadDate
import id.vern.xgram.core.models.geoPlace
import id.vern.xgram.core.models.requiresForwardPhotoRight
import id.vern.xgram.core.models.isPlaceholderPeerTitle
import id.vern.xgram.core.models.peerAvatarCacheKey
import id.vern.xgram.core.models.playedMediaKind
import id.vern.xgram.core.models.preferredPeerTitle
import id.vern.xgram.feature.dialog.ComposerAt
import id.vern.xgram.feature.dialog.ComposerAtToken
import id.vern.xgram.feature.dialog.ComposerPanels
import id.vern.xgram.feature.dialog.DialogStore
import id.vern.xgram.feature.dialog.DraftMention
import id.vern.xgram.feature.dialog.InlineBotQuery
import id.vern.xgram.feature.dialog.MentionCandidate
import id.vern.xgram.feature.dialog.PinnedBarMemory
import id.vern.xgram.feature.dialog.SEARCH_DEBOUNCE_MS
import id.vern.xgram.feature.dialog.SavedGifMemory
import id.vern.xgram.feature.dialog.SenderTagMemory
import id.vern.xgram.feature.dialog.StickerCatalogMemory
import id.vern.xgram.feature.dialog.StickerPackMemory
import id.vern.xgram.feature.dialog.applyMessageEdit
import id.vern.xgram.feature.dialog.historyPagingAllowed
import id.vern.xgram.feature.dialog.isTransientSendFailure
import id.vern.xgram.feature.dialog.jumpNeedsFetch
import id.vern.xgram.feature.dialog.localMediaCacheKey
import id.vern.xgram.feature.dialog.localMediaPath
import id.vern.xgram.feature.dialog.mergeSenderTags
import id.vern.xgram.feature.dialog.nextRetryText
import id.vern.xgram.feature.dialog.parseUpdateMessageId
import id.vern.xgram.network.bridge.MtprotoClient
import id.vern.xgram.network.bridge.MtprotoUpdate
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
