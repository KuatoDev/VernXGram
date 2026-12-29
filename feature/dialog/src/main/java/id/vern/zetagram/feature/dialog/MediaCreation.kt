package id.vern.zetagram.feature.dialog

import id.vern.zetagram.core.common.telegram.TelegramError
import id.vern.zetagram.core.models.CreatedStickerSet
import id.vern.zetagram.core.models.MessageEffect
import id.vern.zetagram.core.models.UploadItem
import id.vern.zetagram.core.models.UploadProgressEvent
import id.vern.zetagram.core.models.VoiceTranscription

/** Which media-creation surface is open over the dialog, if any. */
enum class MediaCreationSurface {
    None,
    Effects,
    Transcription,
    Camera,
    Recorder,
    StickerCreate,
    MediaEditor,
}

data class MediaCreationState(
    val surface: MediaCreationSurface = MediaCreationSurface.None,
    val effects: List<MessageEffect> = emptyList(),
    val effectsLoading: Boolean = false,
    val effectsError: TelegramError? = null,
    val transcription: VoiceTranscription? = null,
    val transcriptionLoading: Boolean = false,
    val transcriptionError: TelegramError? = null,
    val transcriptionMessageId: Int = 0,
    val transcriptionErrorRes: Int? = null,
    val transcriptionErrorDetail: String? = null,
    val stickerBusy: Boolean = false,
    val stickerError: TelegramError? = null,
    val stickerUploadRandomId: Long? = null,
    val createdStickerSet: CreatedStickerSet? = null,
    /** Latest real upload progress per outgoing random id. */
    val uploadProgress: Map<Long, UploadProgressEvent> = emptyMap(),
    /** Explicit editor input, so camera capture does not race pending-attach state. */
    val editorItems: List<UploadItem> = emptyList(),
    val error: TelegramError? = null,
    val errorRes: Int? = null,
    val errorArgs: List<Any> = emptyList(),
)

sealed interface MediaCreationAction {
    data class Open(
        val surface: MediaCreationSurface,
        val editorItems: List<UploadItem> = emptyList(),
    ) : MediaCreationAction

    data object Close : MediaCreationAction

    data object LoadEffects : MediaCreationAction

    /** Send the current composer text (or single staged media) with a Premium effect. */
    data class SendWithEffect(
        val text: String,
        val effectId: Long,
    ) : MediaCreationAction

    data class Transcribe(
        val messageId: Int,
    ) : MediaCreationAction

    data class CreateStickerSet(
        val title: String,
        val shortName: String,
        val path: String,
        val mimeType: String,
        val emoji: String,
        val emojis: Boolean,
    ) : MediaCreationAction

    data class AddStickerToSet(
        val setId: Long,
        val setAccessHash: Long,
        val shortName: String,
        val path: String,
        val mimeType: String,
        val emoji: String,
        val emojis: Boolean,
    ) : MediaCreationAction

    /** Send a recorded voice message (`voice`) or video note (`video_note`). */
    data class SendRecorded(
        val item: UploadItem,
        val waveform: ByteArray? = null,
    ) : MediaCreationAction

    data object ClearError : MediaCreationAction
}
