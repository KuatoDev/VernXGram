package id.vern.zetagram.feature.chats

import id.vern.zetagram.core.models.Chat

internal fun recipientPaneIds(
    paneIds: List<Long>,
    chat: (Long) -> Chat?,
    selectingRecipient: Boolean,
    canSelectRecipient: (Chat) -> Boolean,
): List<Long> {
    if (!selectingRecipient) return paneIds
    return paneIds.filter { id ->
        val row = chat(id) ?: return@filter false
        canSelectRecipient(row)
    }
}
