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
import id.vern.zetagram.network.bridge.session.SessionCore

internal class StoriesApi(
    private val core: SessionCore,
) : StoriesOps {
    override suspend fun getAllStories(
        stateToken: String?,
        hidden: Boolean,
    ): Outcome<StoriesFeed> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("stories.getAllStories failed") { handle ->
            core.native.getAllStories(handle, stateToken, hidden).toModel()
        }
    }

    override suspend fun getPeerStories(peerId: PeerId): Outcome<PeerStories> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("stories.getPeerStories failed") { handle ->
            core.native.getPeerStories(handle, peerId.value).toModel()
        }
    }

    override suspend fun readStories(peerId: PeerId, maxId: Int): Outcome<List<Int>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("stories.readStories failed") { handle ->
            core.native.readStories(handle, peerId.value, maxId)
        }
    }

    override suspend fun downloadStoryMedia(
        peerId: PeerId,
        storyId: Int,
        destPath: String,
    ): Outcome<String> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("story media download failed") { handle ->
            core.native.downloadStoryMedia(handle, peerId.value, storyId, destPath)
        }
    }

    override suspend fun sendStory(
        peerId: PeerId,
        item: UploadItem,
        privacy: StoryPrivacy,
        selectedPeerIds: List<PeerId>,
        periodSeconds: Int,
        pinned: Boolean,
        noforwards: Boolean,
    ): Outcome<Story> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("stories.sendStory failed") { handle ->
            core.native.sendStory(
                handle,
                peerId.value,
                item.path,
                item.kind,
                item.mimeType,
                item.fileName,
                item.caption,
                privacy.toNative(),
                selectedPeerIds.map { it.value },
                periodSeconds,
                pinned,
                noforwards,
                item.width,
                item.height,
                item.duration,
            ).toModel()
        }
    }

    override suspend fun sendStoryReaction(
        peerId: PeerId,
        storyId: Int,
        emoticon: String,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("stories.sendReaction failed") { handle ->
            core.native.sendStoryReaction(handle, peerId.value, storyId, emoticon)
        }
    }

    override suspend fun replyToStory(
        peerId: PeerId,
        storyId: Int,
        text: String,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("story reply failed") { handle ->
            core.native.replyToStory(handle, peerId.value, storyId, text)
        }
    }

    override suspend fun getStoriesArchive(
        peerId: PeerId,
        offsetId: Int,
        limit: Int,
    ): Outcome<StoryArchive> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("stories.getStoriesArchive failed") { handle ->
            core.native.getStoriesArchive(handle, peerId.value, offsetId, limit).toModel()
        }
    }

    override suspend fun deleteStories(peerId: PeerId, ids: List<Int>): Outcome<List<Int>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("stories.deleteStories failed") { handle ->
            core.native.deleteStories(handle, peerId.value, ids)
        }
    }

    override suspend fun toggleStoryPinned(
        peerId: PeerId,
        ids: List<Int>,
        pinned: Boolean,
    ): Outcome<List<Int>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("stories.togglePinned failed") { handle ->
            core.native.toggleStoryPinned(handle, peerId.value, ids, pinned)
        }
    }

    override suspend fun getLiveStoryRtmpUrl(peerId: PeerId): Outcome<LiveRtmpUrl> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("phone.getGroupCallStreamRtmpUrl failed") { handle ->
            core.native.getLiveStoryRtmpUrl(handle, peerId.value).toModel()
        }
    }

    override suspend fun startLiveStory(
        peerId: PeerId,
        caption: String,
        privacy: StoryPrivacy,
        selectedPeerIds: List<PeerId>,
        rtmpStream: Boolean,
        messagesEnabled: Boolean,
    ): Outcome<Story> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("stories.startLive failed") { handle ->
            core.native.startLiveStory(
                handle,
                peerId.value,
                caption,
                privacy.toNative(),
                selectedPeerIds.map { it.value },
                rtmpStream,
                messagesEnabled,
            ).toModel()
        }
    }

    override suspend fun getStoryViewsList(
        peerId: PeerId,
        storyId: Int,
        offset: String,
        limit: Int,
        justContacts: Boolean,
        reactionsFirst: Boolean,
        forwardsFirst: Boolean,
    ): Outcome<StoryViewsList> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("stories.getStoryViewsList failed") { handle ->
            core.native.getStoryViewsList(
                handle, peerId.value, storyId, offset, limit,
                justContacts, reactionsFirst, forwardsFirst,
            ).toModel()
        }
    }

    override suspend fun getAlbumStories(
        peerId: PeerId,
        albumId: Int,
    ): Outcome<List<Story>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("stories.getPinnedStories failed") { handle ->
            core.native.getAlbumStories(handle, peerId.value, albumId)
                .map { it.toModel() }
        }
    }

    override suspend fun getStoryAlbums(peerId: PeerId): Outcome<List<StoryAlbum>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("stories.getAlbums failed") { handle ->
            core.native.getStoryAlbums(handle, peerId.value).map { it.toModel() }
        }
    }
}
