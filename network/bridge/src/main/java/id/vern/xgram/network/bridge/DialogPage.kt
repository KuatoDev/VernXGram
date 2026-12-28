package id.vern.xgram.network.bridge

import id.vern.xgram.core.models.Chat

/** A non-null [nextOffset] allows another request even when [chats] is empty. */
data class DialogPage(
    val chats: List<Chat>,
    val nextOffset: DialogOffset?,
    val terminal: Boolean? = null,
)

data class DialogOffset(
    val date: Int,
    val id: Int,
    val peerId: Long,
)
