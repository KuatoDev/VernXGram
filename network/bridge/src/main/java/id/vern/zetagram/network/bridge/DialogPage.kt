package id.vern.zetagram.network.bridge

import id.vern.zetagram.core.models.Chat

/** A non-null [nextOffset] allows another request even when [chats] is empty. */
data class DialogPage(
    val chats: List<Chat>,
    val nextOffset: DialogOffset?,
    val terminal: Boolean? = null,
    /** Unread archived chats reported by the server; null = not reported, never a fake zero. */
    val archiveUnreadChats: Int? = null,
)

data class DialogOffset(
    val date: Int,
    val id: Int,
    val peerId: Long,
)
