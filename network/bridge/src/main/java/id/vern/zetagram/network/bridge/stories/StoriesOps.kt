package id.vern.zetagram.network.bridge.stories

import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.LiveRtmpUrl
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.PeerStories
import id.vern.zetagram.core.models.StoriesFeed
import id.vern.zetagram.core.models.Story
import id.vern.zetagram.core.models.StoryAlbum
import id.vern.zetagram.core.models.StoryArchive
import id.vern.zetagram.core.models.StoryViewsList
import id.vern.zetagram.core.models.StoryPrivacy
import id.vern.zetagram.core.models.UploadItem

interface StoriesOps {
    suspend fun getAllStories(
        stateToken: String? = null,
        hidden: Boolean = false,
    ): Outcome<StoriesFeed> = Outcome.Err("stories unavailable")

    suspend fun getPeerStories(peerId: PeerId): Outcome<PeerStories> =
        Outcome.Err("stories unavailable")

    suspend fun readStories(peerId: PeerId, maxId: Int): Outcome<List<Int>> =
        Outcome.Err("stories unavailable")

    suspend fun downloadStoryMedia(
        peerId: PeerId,
        storyId: Int,
        destPath: String,
    ): Outcome<String> = Outcome.Err("stories unavailable")

    /** [peerId] 0 posts as the signed-in account. */
    suspend fun sendStory(
        peerId: PeerId,
        item: UploadItem,
        privacy: StoryPrivacy,
        selectedPeerIds: List<PeerId> = emptyList(),
        periodSeconds: Int = 0,
        pinned: Boolean = false,
        noforwards: Boolean = false,
    ): Outcome<Story> = Outcome.Err("stories unavailable")

    suspend fun sendStoryReaction(
        peerId: PeerId,
        storyId: Int,
        emoticon: String,
    ): Outcome<Unit> = Outcome.Err("stories unavailable")

    suspend fun replyToStory(
        peerId: PeerId,
        storyId: Int,
        text: String,
    ): Outcome<Unit> = Outcome.Err("stories unavailable")

    /** [peerId] 0 reads the signed-in account's archive. */
    suspend fun getStoriesArchive(
        peerId: PeerId,
        offsetId: Int = 0,
        limit: Int = 50,
    ): Outcome<StoryArchive> = Outcome.Err("stories unavailable")

    suspend fun deleteStories(peerId: PeerId, ids: List<Int>): Outcome<List<Int>> =
        Outcome.Err("stories unavailable")

    suspend fun toggleStoryPinned(
        peerId: PeerId,
        ids: List<Int>,
        pinned: Boolean,
    ): Outcome<List<Int>> = Outcome.Err("stories unavailable")

    suspend fun getLiveStoryRtmpUrl(peerId: PeerId): Outcome<LiveRtmpUrl> =
        Outcome.Err("stories unavailable")

    suspend fun startLiveStory(
        peerId: PeerId,
        caption: String,
        privacy: StoryPrivacy,
        selectedPeerIds: List<PeerId> = emptyList(),
        rtmpStream: Boolean = false,
        messagesEnabled: Boolean = true,
    ): Outcome<Story> = Outcome.Err("stories unavailable")

    /** Viewers of one own story, paged by [offset] (empty first page). */
    suspend fun getStoryViewsList(
        peerId: PeerId,
        storyId: Int,
        offset: String = "",
        limit: Int = 50,
        justContacts: Boolean = false,
        reactionsFirst: Boolean = false,
        forwardsFirst: Boolean = false,
    ): Outcome<StoryViewsList> = Outcome.Err("story views unavailable")

    /** Stories inside one album of a peer profile. */
    suspend fun getAlbumStories(peerId: PeerId, albumId: Int): Outcome<List<Story>> =
        Outcome.Err("story albums unavailable")

    /** Story albums on a peer profile. */
    suspend fun getStoryAlbums(peerId: PeerId): Outcome<List<StoryAlbum>> =
        Outcome.Err("story albums unavailable")
}
