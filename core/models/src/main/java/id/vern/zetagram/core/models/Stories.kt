package id.vern.zetagram.core.models

enum class StoryMediaKind {
    Photo,
    Video,
    Live,
    Unsupported,
}

enum class StoryPrivacy {
    Everyone,
    Contacts,
    CloseFriends,
    Selected,
}

data class Story(
    val peerId: PeerId,
    val storyId: Int,
    val date: Int,
    val expireDate: Int,
    val caption: String? = null,
    val mediaKind: StoryMediaKind = StoryMediaKind.Unsupported,
    val width: Int = 0,
    val height: Int = 0,
    val duration: Int = 0,
    val viewsCount: Int = 0,
    val reactionsCount: Int = 0,
    val sentReaction: String? = null,
    val pinned: Boolean = false,
    val public: Boolean = false,
    val closeFriends: Boolean = false,
    val out: Boolean = false,
    val privacy: StoryPrivacy? = null,
    val liveCallId: Long = 0,
    val liveCallAccessHash: Long = 0,
)

data class PeerStories(
    val peerId: PeerId,
    val title: String,
    val username: String? = null,
    val maxReadId: Int = 0,
    val stories: List<Story> = emptyList(),
) {
    val hasUnread: Boolean
        get() = stories.any { it.storyId > maxReadId }
}

data class StoriesFeed(
    val state: String = "",
    val hasMore: Boolean = false,
    val peers: List<PeerStories> = emptyList(),
)

data class LiveRtmpUrl(
    val url: String,
    val key: String,
)

data class StoryArchive(
    val count: Int = 0,
    val stories: List<Story> = emptyList(),
)

/** One viewer of an own story; [title] is the display name, never a raw id. */
data class StoryViewer(
    val userId: PeerId,
    val date: Int,
    val reactionEmoticon: String? = null,
    val reactionDocumentId: Long = 0,
    val blocked: Boolean = false,
    val title: String? = null,
    val username: String? = null,
    val avatarCacheKey: String? = null,
)

data class StoryViewsList(
    val count: Int = 0,
    val viewsCount: Int = 0,
    val forwardsCount: Int = 0,
    val reactionsCount: Int = 0,
    val viewers: List<StoryViewer> = emptyList(),
    val nextOffset: String? = null,
)

/** One story album on a peer profile. */
data class StoryAlbum(
    val id: Int,
    val title: String,
    val iconPhotoId: Long? = null,
)
