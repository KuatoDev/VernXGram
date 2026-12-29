package id.vern.zetagram.network.bridge.stories

import id.vern.zetagram.core.models.LiveRtmpUrl
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.PeerStories
import id.vern.zetagram.core.models.StoriesFeed
import id.vern.zetagram.core.models.Story
import id.vern.zetagram.core.models.StoryAlbum
import id.vern.zetagram.core.models.StoryArchive
import id.vern.zetagram.core.models.StoryMediaKind
import id.vern.zetagram.core.models.StoryPrivacy
import id.vern.zetagram.core.models.StoryViewer
import id.vern.zetagram.core.models.StoryViewsList

internal fun uniffi.monogram_mtproto.StoryDto.toModel(): Story = Story(
    peerId = PeerId(peerId),
    storyId = storyId,
    date = date,
    expireDate = expireDate,
    caption = caption,
    mediaKind = when (mediaKind) {
        "photo" -> StoryMediaKind.Photo
        "video" -> StoryMediaKind.Video
        "live" -> StoryMediaKind.Live
        else -> StoryMediaKind.Unsupported
    },
    width = width,
    height = height,
    duration = duration,
    viewsCount = viewsCount,
    reactionsCount = reactionsCount,
    sentReaction = sentReaction,
    pinned = pinned,
    public = public,
    closeFriends = closeFriends,
    out = out,
    privacy = when (privacy) {
        "everyone" -> StoryPrivacy.Everyone
        "contacts" -> StoryPrivacy.Contacts
        "close_friends" -> StoryPrivacy.CloseFriends
        "selected" -> StoryPrivacy.Selected
        else -> null
    },
    liveCallId = liveCallId,
    liveCallAccessHash = liveCallAccessHash,
)

internal fun uniffi.monogram_mtproto.PeerStoriesDto.toModel(): PeerStories = PeerStories(
    peerId = PeerId(peerId),
    title = title,
    username = username,
    maxReadId = maxReadId,
    stories = stories.map { it.toModel() },
)

internal fun uniffi.monogram_mtproto.StoriesFeedDto.toModel(): StoriesFeed = StoriesFeed(
    state = state,
    hasMore = hasMore,
    peers = peers.map { it.toModel() },
)

internal fun uniffi.monogram_mtproto.StoryArchiveDto.toModel(): StoryArchive = StoryArchive(
    count = count,
    stories = stories.map { it.toModel() },
)

internal fun uniffi.monogram_mtproto.LiveRtmpUrlDto.toModel(): LiveRtmpUrl = LiveRtmpUrl(
    url = url,
    key = key,
)

internal fun StoryPrivacy.toNative(): String = when (this) {
    StoryPrivacy.Everyone -> "everyone"
    StoryPrivacy.Contacts -> "contacts"
    StoryPrivacy.CloseFriends -> "close_friends"
    StoryPrivacy.Selected -> "selected"
}

internal fun uniffi.monogram_mtproto.StoryViewsListDto.toModel(): StoryViewsList =
    StoryViewsList(
        count = count,
        viewsCount = viewsCount,
        forwardsCount = forwardsCount,
        reactionsCount = reactionsCount,
        viewers = viewers.map { viewer ->
            StoryViewer(
                userId = PeerId(viewer.userId),
                date = viewer.date,
                reactionEmoticon = viewer.reactionEmoticon,
                reactionDocumentId = viewer.reactionDocumentId,
                blocked = viewer.blocked,
                title = viewer.title,
                username = viewer.username,
                avatarCacheKey = viewer.avatarCacheKey,
            )
        },
        nextOffset = nextOffset,
    )

internal fun uniffi.monogram_mtproto.StoryAlbumDto.toModel(): StoryAlbum =
    StoryAlbum(id = id, title = title, iconPhotoId = iconPhotoId)
