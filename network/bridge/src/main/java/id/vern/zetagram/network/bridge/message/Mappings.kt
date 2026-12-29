package id.vern.zetagram.network.bridge.message

import id.vern.zetagram.core.models.Checklists
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.MessageId
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.ReplyMarkups
import id.vern.zetagram.core.models.TextEntities
import id.vern.zetagram.core.models.UploadItem
import uniffi.monogram_mtproto.MessageDto
import uniffi.monogram_mtproto.MessagesPageDto

internal fun MessagesPageDto.toModel(): MessagePage = MessagePage(
    messages = messages.map { it.toModel() },
    totalCount = totalCount,
)

internal fun MessageDto.toModel(): Message = Message(
    id = MessageId(chatId = PeerId(chatId), id = id),
    senderId = senderId?.let(::PeerId),
    text = text,
    date = date,
    editDate = editDate,
    outgoing = outgoing,
    mediaPreviewRestricted = mediaPreviewRestricted != false,
    mediaSpoiler = mediaSpoiler == true,
    mediaTtlSeconds = mediaTtlSeconds,
    summaryFromLanguage = summaryFromLanguage,
    isRich = isRich == true,
    mediaCacheKey = mediaCacheKey,
    mediaKind = mediaKind,
    thumbCacheKey = thumbCacheKey,
    mediaDuration = mediaDuration,
    mediaWidth = mediaWidth,
    mediaHeight = mediaHeight,
    groupedId = groupedId,
    fileName = if (mediaKind == "todo") null else fileName,
    fileSize = fileSize,
    supportsStreaming = supportsStreaming,
    reactionsJson = reactionsJson,
    repliesCount = repliesCount,
    discussionPeerId = discussionPeerId,
    replyQuote = replyQuote,
    replyQuoteEntities = TextEntities.parse(replyQuoteEntitiesJson),
    entities = TextEntities.parse(entitiesJson),
    noforwards = noforwards,
    replyToMsgId = replyToMsgId,
    replyToTopId = replyToTopId,
    forumTopic = forumTopic,
    fwdFrom = fwdFrom,
    fwdFromId = fwdFromId,
    fwdDate = fwdDate,
    viaBot = viaBot,
    senderName = senderName,
    senderEmojiStatusDocumentId = senderEmojiStatusDocumentId,
    senderPhotoCacheKey = senderPhotoCacheKey,
    replyMarkup = ReplyMarkups.parse(replyMarkupJson),
    checklist = if (mediaKind == "todo") Checklists.parse(fileName) else null,
)

internal fun UploadItem.toDto() = uniffi.monogram_mtproto.UploadItemDto(
    path = path,
    kind = kind,
    mimeType = mimeType,
    fileName = fileName,
    caption = caption,
    entitiesJson = TextEntities.serialize(captionEntities),
    duration = duration,
    width = width,
    height = height,
    randomId = randomId,
)
