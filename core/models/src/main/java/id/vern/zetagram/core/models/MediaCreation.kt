package id.vern.zetagram.core.models

/** Server transcription of one voice message (`messages.transcribeAudio`). */
data class VoiceTranscription(
    val messageId: Int,
    val text: String,
    val pending: Boolean,
    val trialRemains: Int? = null,
)

/** One entry of `messages.getAvailableEffects`; [premiumRequired] mirrors the server flag. */
data class MessageEffect(
    val id: Long,
    val emoticon: String,
    val premiumRequired: Boolean,
    val effectStickerId: Long,
)

/** Result of `stickers.createStickerSet` / `stickers.addStickerToSet`. */
data class CreatedStickerSet(
    val id: Long,
    val accessHash: Long,
    val title: String,
    val shortName: String,
    val count: Int,
    val emojis: Boolean,
)

/**
 * Real upload progress for one outgoing item, reported by the native layer after
 * each acknowledged file part batch. [uploadedParts] of [totalParts] for file
 * [itemIndex] (1-based) of [itemCount] in the same send.
 */
data class UploadProgressEvent(
    val randomId: Long,
    val uploadedParts: Int,
    val totalParts: Int,
    val itemIndex: Int,
    val itemCount: Int,
) {
    val percent: Int
        get() = if (totalParts <= 0) 0 else (uploadedParts.toLong() * 100 / totalParts).toInt()
            .coerceIn(0, 100)
}
