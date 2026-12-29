package id.vern.zetagram.network.bridge.media

import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.Wallpaper
import id.vern.zetagram.core.models.WallpaperCatalog
import id.vern.zetagram.network.http.MediaFetchKind

interface MediaOps {
    suspend fun getWallpapers(hash: Long = 0): Outcome<WallpaperCatalog> =
        Outcome.Err("Wallpaper catalog unavailable")

    suspend fun downloadWallpaper(
        wallpaper: Wallpaper,
        destPath: String,
    ): Outcome<String> = Outcome.Err("Wallpaper download unavailable")

    suspend fun downloadMessageMediaChecked(
        chatId: PeerId,
        messageId: Int,
        destPath: String,
        expectedCacheKey: String,
        kind: MediaFetchKind,
        priority: Int,
        offset: Long? = null,
    ): Outcome<String> = Outcome.Err("Checked media download unavailable")

    suspend fun downloadMessageMedia(
        chatId: PeerId,
        messageId: Int,
        destPath: String,
    ): Outcome<String>

    suspend fun downloadMessageMedia(
        chatId: PeerId,
        messageId: Int,
        destPath: String,
        priority: Int,
    ): Outcome<String> = downloadMessageMedia(chatId, messageId, destPath)

    suspend fun downloadMessageMediaChunk(
        chatId: PeerId,
        messageId: Int,
        destPath: String,
        offset: Long,
    ): Outcome<String> = Outcome.Err("Media streaming unavailable")

    suspend fun downloadMessageThumb(
        chatId: PeerId,
        messageId: Int,
        destPath: String,
    ): Outcome<String>

    suspend fun downloadMessageThumb(
        chatId: PeerId,
        messageId: Int,
        destPath: String,
        priority: Int,
    ): Outcome<String> = downloadMessageThumb(chatId, messageId, destPath)

    suspend fun downloadMessageDisplay(
        chatId: PeerId,
        messageId: Int,
        destPath: String,
    ): Outcome<String> = downloadMessageMedia(chatId, messageId, destPath)

    suspend fun downloadMessageDisplay(
        chatId: PeerId,
        messageId: Int,
        destPath: String,
        priority: Int,
    ): Outcome<String> = downloadMessageDisplay(chatId, messageId, destPath)

    fun promoteDownload(
        destPath: String,
        priority: Int,
    ) = Unit

    suspend fun downloadCustomEmoji(
        documentId: Long,
        destPath: String,
    ): Outcome<String> = Outcome.Err("unsupported")

    suspend fun downloadCustomEmoji(
        documentId: Long,
        destPath: String,
        priority: Int,
    ): Outcome<String> = downloadCustomEmoji(documentId, destPath)

    fun peekMessageInlineThumb(
        chatId: PeerId,
        messageId: Int,
    ): ByteArray? = null

    fun peekPeerInlineThumb(peerId: PeerId): ByteArray? = null
}
