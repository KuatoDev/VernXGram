package id.vern.zetagram.core.common

import kotlinx.coroutines.flow.StateFlow
import id.vern.zetagram.core.models.SecretChatThread
import id.vern.zetagram.core.models.SecretMedia
import id.vern.zetagram.core.models.StickerPack

/**
 * App-owned secret chat storage and update processing. Implementations keep
 * key material encrypted at rest and surface named failures, never dummies.
 */
interface SecretChatGateway {
    val threads: StateFlow<List<SecretChatThread>>

    suspend fun create(peerUserId: Long, peerTitle: String): Outcome<Unit>
    suspend fun accept(chatId: Int): Outcome<Unit>
    suspend fun discard(chatId: Int): Outcome<Unit>
    suspend fun sendText(chatId: Int, text: String): Outcome<Unit>

    /** Encrypt, upload and send one media file from [filePath]. */
    suspend fun sendMedia(
        chatId: Int,
        media: SecretMedia,
        filePath: String,
        caption: String,
    ): Outcome<Unit>

    /** Send one sticker from an installed set as external document. */
    suspend fun sendSticker(
        chatId: Int,
        setId: Long,
        setAccessHash: Long,
        documentId: Long,
    ): Outcome<Unit>

    /** Download and decrypt the media of one thread message. */
    suspend fun downloadMedia(chatId: Int, randomId: Long): Outcome<Unit>

    /** Installed sticker sets, for the secret-chat sticker picker. */
    suspend fun stickerPacks(): Outcome<List<StickerPack>>

    /** One sticker set with its documents, Premium documents named. */
    suspend fun stickerPackDetail(pack: StickerPack): Outcome<StickerPack>
    suspend fun setTtl(chatId: Int, ttlSeconds: Int): Outcome<Unit>

    /** The thread was opened: start self-destruct timers and report read. */
    suspend fun markRead(chatId: Int): Outcome<Unit>
}
