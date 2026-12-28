package org.monogram.network.bridge.stories

import org.monogram.core.common.Outcome
import org.monogram.core.models.LiveRtmpUrl
import org.monogram.core.models.PeerId
import org.monogram.core.models.PeerStories
import org.monogram.core.models.StoriesFeed
import org.monogram.core.models.Story
import org.monogram.core.models.StoryArchive
import org.monogram.core.models.StoryPrivacy
import org.monogram.core.models.UploadItem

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
}
