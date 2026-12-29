package id.vern.zetagram.feature.chats

import id.vern.zetagram.core.common.telegram.TelegramError
import id.vern.zetagram.core.models.ARCHIVE_FOLDER_ID
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.ForumIo
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.SearchPeer
import id.vern.zetagram.core.models.displayPreview
import id.vern.zetagram.core.models.peerAvatarCacheKey

/** Telegram Android DialogsSearchAdapter uses 20 and 300ms. Limit stays ≤ 100. */
internal const val GLOBAL_SEARCH_LIMIT = 20
internal const val GLOBAL_SEARCH_DEBOUNCE_MS = 300L

internal fun searchFolderId(activeFolderId: Int?): Int =
    if (activeFolderId == ARCHIVE_FOLDER_ID) ARCHIVE_FOLDER_WIRE_ID else MAIN_FOLDER_WIRE_ID

internal fun Chat.matchesSearchQuery(query: String): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return false
    return title.contains(q, ignoreCase = true) ||
        displayPreview().contains(q, ignoreCase = true)
}

/** Only peers already shown in the local section, so username hits stay in people/chats. */
internal fun localSearchMatchIds(chats: List<Chat>, query: String): Set<Long> =
    chats.filter { it.matchesSearchQuery(query) }.map { it.id.value }.toSet()

internal fun excludeKnownPeers(peers: List<SearchPeer>, knownIds: Set<Long>): List<SearchPeer> =
    peers.filter { it.id.value !in knownIds }

internal fun SearchPeer.toChat(): Chat = Chat(
    id = id,
    title = title,
    isChannel = isChannel,
    isGroup = isGroup,
    isBot = isBot,
    lastMessagePreview = username?.takeIf { it.isNotBlank() }?.let { "@$it" },
    photoCacheKey = peerAvatarCacheKey(id),
)

internal fun Message.toSearchChat(title: String): Chat = Chat(
    id = id.chatId,
    title = title,
    lastMessagePreview = text,
    lastMessageDate = date,
    lastMessageId = id.id,
    lastMessageOutgoing = outgoing,
    lastMessageMediaKind = mediaKind,
    lastMediaThumbCacheKey = thumbCacheKey,
    lastMessageSenderName = senderName,
)

internal fun titleForSearchMessage(
    message: Message,
    chats: List<Chat>,
    people: List<SearchPeer>,
    foundChats: List<SearchPeer>,
    untitledLabel: String,
): String =
    chats.firstOrNull { it.id == message.id.chatId }?.title?.takeIf { it.isNotBlank() }
        ?: people.firstOrNull { it.id == message.id.chatId }?.title?.takeIf { it.isNotBlank() }
        ?: foundChats.firstOrNull { it.id == message.id.chatId }?.title?.takeIf { it.isNotBlank() }
        ?: message.senderName?.takeIf { it.isNotBlank() }
        ?: untitledLabel

internal fun isEmptySearchQuery(error: TelegramError): Boolean =
    error.type == "SEARCH_QUERY_EMPTY"

/**
 * Same jump as notification open: chat id + message id, plus the forum topic
 * the message belongs to so a topic hit opens its thread, not the topic list.
 * A message flagged [Message.forumTopic] proves the chat is a forum even when
 * the chat list does not carry it; otherwise the listed chat decides, so a
 * discussion-thread top id in a non-forum chat stays out of the topic field.
 */
internal fun searchMessageJump(
    message: Message,
    isForum: Boolean,
): Triple<PeerId, Int, Int> =
    Triple(
        message.id.chatId,
        message.id.id,
        ForumIo.topicId(message, isForum || message.forumTopic),
    )

internal fun globalSearchHasMore(pageSize: Int, nextRate: Int, nextPeerId: Long, nextOffsetId: Int): Boolean =
    pageSize >= GLOBAL_SEARCH_LIMIT && (nextRate != 0 || nextPeerId != 0L || nextOffsetId != 0)
