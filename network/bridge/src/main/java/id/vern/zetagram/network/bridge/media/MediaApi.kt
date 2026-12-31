package id.vern.zetagram.network.bridge.media

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import id.vern.zetagram.core.common.AppLog
import id.vern.zetagram.core.common.DebugStats
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.common.perfOp
import id.vern.zetagram.core.common.telegram.TelegramError
import id.vern.zetagram.core.common.telegram.retryShortFlood
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.Wallpaper
import id.vern.zetagram.core.models.WallpaperCatalog
import id.vern.zetagram.network.bridge.session.DispatchClass
import id.vern.zetagram.network.bridge.session.NativeRequestTag
import id.vern.zetagram.network.bridge.session.SessionCore
import id.vern.zetagram.network.bridge.session.isFileMigrateError
import id.vern.zetagram.network.bridge.session.isMissingThumbError
import id.vern.zetagram.network.bridge.session.nativeExceptionMessage
import id.vern.zetagram.network.bridge.session.promoteTaggedRequest
import id.vern.zetagram.network.http.MediaFetchKind
import id.vern.zetagram.network.http.MediaPriority

internal class MediaApi(
    private val core: SessionCore,
) : MediaOps {
    override suspend fun getWallpapers(hash: Long): Outcome<WallpaperCatalog> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        AppLog.api("wallpaper catalog", "start")
        return core.rpcBackground("wallpaper catalog failed") { handle ->
            core.native.getWallpapers(handle, hash).toModel()
                .also { AppLog.api("wallpaper catalog", "ok") }
        }
    }

    override suspend fun downloadWallpaper(
        wallpaper: Wallpaper,
        destPath: String,
    ): Outcome<String> {
        val first = downloadWallpaperOnce(wallpaper, destPath)
        // The native lease is tied to the session captured at download start.
        // If that session rotated mid-download, one fresh attempt captures
        // the new session instead of leaving the tile in error.
        return if (first is Outcome.Err && isWallpaperSessionChanged(first.message)) {
            AppLog.api("wallpaper download", "session changed; retrying")
            downloadWallpaperOnce(wallpaper, destPath)
        } else {
            first
        }
    }

    private suspend fun downloadWallpaperOnce(
        wallpaper: Wallpaper,
        destPath: String,
    ): Outcome<String> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        AppLog.api("wallpaper download", "start")
        // A wallpaper document is a media transfer, not a read RPC: it runs
        // on the visible-media lane like every other document download, and
        // one failed preview must not degrade the home session for the rest
        // of the grid.
        return core.rpc(
            "wallpaper download failed",
            DispatchClass.VISIBLE_MEDIA,
            degradeHome = false,
        ) { handle ->
            core.native.downloadWallpaper(handle, wallpaper.id, wallpaper.accessHash, destPath)
                .also { AppLog.api("wallpaper download", "ok") }
        }
    }

    override suspend fun downloadMessageMedia(
        chatId: PeerId,
        messageId: Int,
        destPath: String,
    ): Outcome<String> = downloadMessageMedia(chatId, messageId, destPath, MediaPriority.DEFAULT)

    override suspend fun downloadMessageMedia(
        chatId: PeerId,
        messageId: Int,
        destPath: String,
        priority: Int,
    ): Outcome<String> =
        downloadTelegramFile(chatId, messageId, destPath, TelegramFileKind.Full, priority)

    override suspend fun downloadMessageMediaChunk(
        chatId: PeerId,
        messageId: Int,
        destPath: String,
        offset: Long,
    ): Outcome<String> {
        require(offset >= 0 && offset % (512 * 1024) == 0L)
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        AppLog.api("stream media part", "start")
        return perfOp("stream_part") {
            try {
                val path = core.onNativeMedia { activeHandle ->
                    core.native.downloadMessageMediaChunk(
                        activeHandle,
                        chatId.value,
                        messageId,
                        destPath,
                        offset,
                    )
                }
                AppLog.api("stream media part", "ok")
                Outcome.Ok(path)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                core.fail(e, "stream media part failed", degradeHome = false)
            }
        }
    }

    override suspend fun downloadMessageThumb(
        chatId: PeerId,
        messageId: Int,
        destPath: String,
    ): Outcome<String> = downloadMessageThumb(chatId, messageId, destPath, MediaPriority.DEFAULT)

    override suspend fun downloadMessageThumb(
        chatId: PeerId,
        messageId: Int,
        destPath: String,
        priority: Int,
    ): Outcome<String> =
        downloadTelegramFile(chatId, messageId, destPath, TelegramFileKind.Thumb, priority)

    override suspend fun downloadMessageDisplay(
        chatId: PeerId,
        messageId: Int,
        destPath: String,
    ): Outcome<String> = downloadMessageDisplay(chatId, messageId, destPath, MediaPriority.DEFAULT)

    override suspend fun downloadMessageDisplay(
        chatId: PeerId,
        messageId: Int,
        destPath: String,
        priority: Int,
    ): Outcome<String> =
        downloadTelegramFile(chatId, messageId, destPath, TelegramFileKind.Display, priority)

    override suspend fun downloadCustomEmoji(
        documentId: Long,
        destPath: String,
    ): Outcome<String> = downloadCustomEmoji(documentId, destPath, MediaPriority.DEFAULT)

    override suspend fun downloadCustomEmoji(
        documentId: Long,
        destPath: String,
        priority: Int,
    ): Outcome<String> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> {
                AppLog.api("media", "downloadCustomEmoji fail id=$documentId")
                return connected
            }

            is Outcome.Ok -> {
                Unit
            }
        }
        return retryShortFlood {
            try {
                val downloaded = core.onNativeClass(mediaDispatchClass(priority)) { activeHandle ->
                    core.native.downloadCustomEmoji(activeHandle, documentId, destPath)
                }
                Outcome.Ok(downloaded)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.api("media", "downloadCustomEmoji fail id=$documentId")
                Outcome.Err(e.message ?: "custom emoji download failed")
            }
        }
    }

    override suspend fun downloadMessageMediaChecked(
        chatId: PeerId,
        messageId: Int,
        destPath: String,
        expectedCacheKey: String,
        kind: MediaFetchKind,
        priority: Int,
        offset: Long?,
    ): Outcome<String> {
        require(offset == null || (offset >= 0 && offset % (512 * 1024) == 0L))
        val fileKind = when (kind) {
            MediaFetchKind.Thumb -> TelegramFileKind.Thumb
            MediaFetchKind.Display -> TelegramFileKind.Display
            MediaFetchKind.Full -> TelegramFileKind.Full
        }
        return downloadTelegramFile(
            chatId, messageId, destPath, fileKind, priority, expectedCacheKey, offset
        )
    }

    private enum class TelegramFileKind { Full, Thumb, Display }

    private fun mediaDispatchClass(priority: Int): Int = when {
        MediaPriority.isBackground(priority) -> DispatchClass.BACKGROUND_MEDIA
        priority >= MediaPriority.USER -> DispatchClass.USER_MEDIA
        priority >= MediaPriority.VISIBLE -> DispatchClass.VISIBLE_MEDIA
        else -> DispatchClass.ORDINARY_MEDIA
    }

    private suspend fun downloadTelegramFile(
        chatId: PeerId,
        messageId: Int,
        destPath: String,
        kind: TelegramFileKind,
        priority: Int,
        expectedCacheKey: String? = null,
        offset: Long? = null,
    ): Outcome<String> {
        AppLog.api(
            "download media",
            "wait ${kind.name} chat=${chatId.value} id=$messageId pri=$priority",
        )
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> {
                AppLog.api(
                    "download media",
                    "ensureConnected err ${connected.message} ${kind.name} chat=${chatId.value} id=$messageId",
                )
                return connected
            }

            is Outcome.Ok -> {
                Unit
            }
        }
        val dispatchClass = mediaDispatchClass(priority)
        return withContext(NativeRequestTag(destPath)) {
            retryShortFlood {
                perfOp("download:${kind.name.lowercase()}") {
                    try {
                        AppLog.api(
                            "download media",
                            "start ${kind.name} chat=${chatId.value} id=$messageId pri=$priority",
                        )

                        suspend fun fetch(): String =
                            core.onNativeClass(dispatchClass) { activeHandle ->
                                if (expectedCacheKey != null) {
                                    core.native.downloadMessageMediaChecked(
                                        activeHandle,
                                        chatId.value,
                                        messageId,
                                        destPath,
                                        expectedCacheKey,
                                        kind.name.lowercase(),
                                        offset,
                                    )
                                } else {
                                    when (kind) {
                                        TelegramFileKind.Thumb -> {
                                            core.native.downloadMessageThumb(
                                                activeHandle,
                                                chatId.value,
                                                messageId,
                                                destPath,
                                            )
                                        }

                                        TelegramFileKind.Display -> {
                                            core.native.downloadMessageDisplay(
                                                activeHandle,
                                                chatId.value,
                                                messageId,
                                                destPath,
                                            )
                                        }

                                        TelegramFileKind.Full -> {
                                            core.native.downloadMessageMedia(
                                                activeHandle,
                                                chatId.value,
                                                messageId,
                                                destPath,
                                            )
                                        }
                                    }
                                }
                            }

                        val downloaded = try {
                            fetch()
                        } catch (e: Exception) {
                            val raw = nativeExceptionMessage(e)
                            if (messageId > 0 && raw.contains("no media for chat")) {
                                delay(400)
                                fetch()
                            } else {
                                throw e
                            }
                        }
                        AppLog.api("download media", "ok")
                        val size = java.io.File(downloaded).length()
                        DebugStats.attachBytes("download:${kind.name.lowercase()}", size)
                        Outcome.Ok(downloaded)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val raw = nativeExceptionMessage(e)
                        if (messageId == 0 && raw.contains("no media for chat")) {
                            return@retryShortFlood Outcome.Err("no avatar")
                        }
                        if (kind == TelegramFileKind.Thumb && (isMissingThumbError(raw) || raw.contains("no display size", ignoreCase = true))) {
                            return@retryShortFlood Outcome.Err("no downloadable thumb")
                        }
                        if (kind == TelegramFileKind.Display && raw.contains(
                                "no display size",
                                ignoreCase = true,
                            )
                        ) {
                            return@retryShortFlood Outcome.Err(
                                message = "no display size",
                                telegram =
                                    TelegramError(
                                        httpCode = 0,
                                        type = if (messageId == 0) "NO_AVATAR" else "NO_THUMB",
                                        pattern = null,
                                        argument = null,
                                        kind = TelegramError.Kind.Media,
                                        description = "no display size",
                                        recognized = false,
                                    ),
                            )
                        }
                        if (isFileMigrateError(raw)) {
                            return@retryShortFlood Outcome.Err("media deferred")
                        }
                        val outcome = core.fail(e, "download media failed", degradeHome = false)
                        val homeAlive = core.activeHandleOrZero().let { activeHandle ->
                            activeHandle == 0L || runCatching {
                                core.native.isAuthorized(
                                    activeHandle,
                                )
                            }.getOrDefault(
                                true,
                            )
                        }
                        if (!homeAlive) {
                            core.markSessionDegraded(outcome.telegramError)
                        }
                        outcome
                    }
                }
            }
        }
    }

    override fun promoteDownload(
        destPath: String,
        priority: Int,
    ) {
        promoteTaggedRequest(core.native, destPath, mediaDispatchClass(priority))
    }

    override fun peekMessageInlineThumb(
        chatId: PeerId,
        messageId: Int,
    ): ByteArray? {
        val handle = core.activeHandleOrZero()
        if (handle == 0L) return null
        return runCatching {
            core.native.peekMessageInlineThumb(handle, chatId.value, messageId)
        }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    override fun peekPeerInlineThumb(peerId: PeerId): ByteArray? {
        val handle = core.activeHandleOrZero()
        if (handle == 0L) return null
        return runCatching {
            core.native.peekPeerInlineThumb(handle, peerId.value)
        }.getOrNull()?.takeIf { it.isNotEmpty() }
    }
}

internal fun isWallpaperSessionChanged(message: String): Boolean =
    message.contains("session changed", ignoreCase = true)
