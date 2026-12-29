package id.vern.zetagram.network.bridge.media

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import id.vern.zetagram.core.common.AppLog
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.CreatedStickerSet
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.MessageEffect
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.UploadItem
import id.vern.zetagram.core.models.UploadProgressEvent
import id.vern.zetagram.core.models.VoiceTranscription
import id.vern.zetagram.network.bridge.message.toDto
import id.vern.zetagram.network.bridge.message.toModel
import id.vern.zetagram.network.bridge.session.SessionCore

internal class MediaCreationApi(
    private val core: SessionCore,
) : MediaCreationOps {
    private val progress = MutableSharedFlow<UploadProgressEvent>(extraBufferCapacity = 128)

    init {
        runCatching {
            core.registerUploadProgressListener { randomId, uploaded, total, index, count ->
                progress.tryEmit(
                    UploadProgressEvent(
                        randomId = randomId,
                        uploadedParts = uploaded,
                        totalParts = total,
                        itemIndex = index,
                        itemCount = count,
                    ),
                )
            }
        }.onFailure { error ->
            AppLog.warn(
                "media",
                "FAILED: upload progress listener registration: " +
                    (error.message ?: error.javaClass.simpleName),
            )
        }
    }

    override fun uploadProgress(): Flow<UploadProgressEvent> = progress

    override suspend fun transcribeAudio(
        chatId: PeerId,
        messageId: Int,
    ): Outcome<VoiceTranscription> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("transcribeAudio failed") { handle ->
            val dto = core.native.transcribeAudio(handle, chatId.value, messageId)
            VoiceTranscription(
                messageId = messageId,
                text = dto.text,
                pending = dto.pending,
                trialRemains = dto.trialRemains,
            )
        }
    }

    override suspend fun getAvailableEffects(): Outcome<List<MessageEffect>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getAvailableEffects failed") { handle ->
            core.native.getAvailableEffects(handle).map { dto ->
                MessageEffect(
                    id = dto.id,
                    emoticon = dto.emoticon,
                    premiumRequired = dto.premiumRequired,
                    effectStickerId = dto.effectStickerId,
                )
            }
        }
    }

    override suspend fun sendTextWithEffect(
        chatId: PeerId,
        text: String,
        replyToMsgId: Int,
        topMsgId: Int,
        entitiesJson: String?,
        randomId: Long,
        effectId: Long,
        webpageUrl: String?,
    ): Outcome<Message> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("sendTextWithEffect failed") { handle ->
            core.native.sendTextWithEffect(
                handle,
                chatId.value,
                text,
                replyToMsgId,
                topMsgId,
                entitiesJson,
                randomId,
                effectId,
                webpageUrl,
            ).toModel()
        }
    }

    override suspend fun sendMediaItems(
        chatId: PeerId,
        items: List<UploadItem>,
        replyToMsgId: Int,
        topMsgId: Int,
        effectId: Long?,
        waveform: ByteArray?,
    ): Outcome<List<Message>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("sendMediaItems failed") { handle ->
            core.native.sendMediaItems(
                handle,
                chatId.value,
                items.map { it.toDto() },
                replyToMsgId,
                topMsgId,
                effectId,
                waveform,
            ).map { it.toModel() }
        }
    }

    override suspend fun createStickerSet(
        title: String,
        shortName: String,
        path: String,
        mimeType: String,
        emoji: String,
        emojis: Boolean,
        randomId: Long,
    ): Outcome<CreatedStickerSet> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("createStickerSet failed") { handle ->
            core.native.createStickerSet(
                handle,
                title,
                shortName,
                path,
                mimeType,
                emoji,
                emojis,
                randomId,
            ).toModel()
        }
    }

    override suspend fun addStickerToSet(
        setId: Long,
        setAccessHash: Long,
        shortName: String,
        path: String,
        mimeType: String,
        emoji: String,
        emojis: Boolean,
        randomId: Long,
    ): Outcome<CreatedStickerSet> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("addStickerToSet failed") { handle ->
            core.native.addStickerToSet(
                handle,
                setId,
                setAccessHash,
                shortName,
                path,
                mimeType,
                emoji,
                emojis,
                randomId,
            ).toModel()
        }
    }

    private fun uniffi.monogram_mtproto.CreatedStickerSetDto.toModel() = CreatedStickerSet(
        id = id,
        accessHash = accessHash,
        title = title,
        shortName = shortName,
        count = count,
        emojis = emojis,
    )
}
