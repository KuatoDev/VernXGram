package org.monogram.network.bridge.media

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.monogram.core.common.Outcome
import org.monogram.core.models.CreatedStickerSet
import org.monogram.core.models.Message
import org.monogram.core.models.MessageEffect
import org.monogram.core.models.PeerId
import org.monogram.core.models.UploadItem
import org.monogram.core.models.UploadProgressEvent
import org.monogram.core.models.VoiceTranscription

interface MediaCreationOps {
    /** Real per-part upload progress for sends routed through the native media path. */
    fun uploadProgress(): Flow<UploadProgressEvent> = emptyFlow()

    suspend fun transcribeAudio(
        chatId: PeerId,
        messageId: Int,
    ): Outcome<VoiceTranscription> = Outcome.Err("Transcription unavailable")

    suspend fun getAvailableEffects(): Outcome<List<MessageEffect>> =
        Outcome.Err("Message effects unavailable")

    suspend fun sendTextWithEffect(
        chatId: PeerId,
        text: String,
        replyToMsgId: Int,
        topMsgId: Int,
        entitiesJson: String?,
        randomId: Long,
        effectId: Long,
        webpageUrl: String? = null,
    ): Outcome<Message> = Outcome.Err("Message effects unavailable")

    /** Single media or album send with real upload progress; optional Premium effect (single only). */
    suspend fun sendMediaItems(
        chatId: PeerId,
        items: List<UploadItem>,
        replyToMsgId: Int,
        topMsgId: Int,
        effectId: Long? = null,
        waveform: ByteArray? = null,
    ): Outcome<List<Message>> = Outcome.Err("Media send unavailable")

    suspend fun createStickerSet(
        title: String,
        shortName: String,
        path: String,
        mimeType: String,
        emoji: String,
        emojis: Boolean,
        randomId: Long,
    ): Outcome<CreatedStickerSet> = Outcome.Err("Sticker creation unavailable")

    suspend fun addStickerToSet(
        setId: Long,
        setAccessHash: Long,
        shortName: String,
        path: String,
        mimeType: String,
        emoji: String,
        emojis: Boolean,
        randomId: Long,
    ): Outcome<CreatedStickerSet> = Outcome.Err("Sticker creation unavailable")
}
