package id.vern.zetagram.core.models

/** One Saved Messages sublist: the saved messages forwarded from one peer. */
data class SavedDialog(
    val peerId: PeerId,
    val title: String,
    val pinned: Boolean = false,
    val topMessage: Int = 0,
    val topMessageDate: Int = 0,
    val unreadCount: Int = 0,
    val lastMessagePreview: String? = null,
    val avatarCacheKey: String? = null,
)

data class SavedDialogsPage(
    val count: Int = 0,
    val dialogs: List<SavedDialog> = emptyList(),
    val hasNext: Boolean = false,
    val nextOffsetDate: Int = 0,
    val nextOffsetId: Int = 0,
    val nextOffsetPeerId: Long = 0,
    val notModified: Boolean = false,
)
