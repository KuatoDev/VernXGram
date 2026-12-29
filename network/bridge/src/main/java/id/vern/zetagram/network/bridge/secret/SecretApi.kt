package id.vern.zetagram.network.bridge.secret

import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.MessageSendOptions
import id.vern.zetagram.core.models.OutgoingMessageResult
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.TextEntities
import id.vern.zetagram.core.models.SecretChatInfo
import id.vern.zetagram.core.models.SecretChatTransition
import id.vern.zetagram.core.models.SecretIncomingMessage
import id.vern.zetagram.core.models.SecretMedia
import id.vern.zetagram.core.models.SecretPlainMessage
import id.vern.zetagram.core.models.SecretProcessOutcome
import id.vern.zetagram.core.models.SecretSendOutcome
import id.vern.zetagram.core.models.SecretSentDate
import id.vern.zetagram.core.models.UploadItem
import id.vern.zetagram.network.bridge.message.toDto
import id.vern.zetagram.network.bridge.message.toModel
import id.vern.zetagram.network.bridge.message.toNative
import id.vern.zetagram.network.bridge.session.SessionCore

internal class SecretApi(
    private val core: SessionCore,
) : SecretOps {
    override suspend fun getChatHistoryTtl(chatId: PeerId): Outcome<Int> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getChatHistoryTtl failed") { handle ->
            core.native.getChatHistoryTtl(handle, chatId.value)
        }
    }

    override suspend fun setChatHistoryTtl(
        chatId: PeerId,
        periodSeconds: Int,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("setChatHistoryTtl failed") { handle ->
            core.native.setChatHistoryTtl(handle, chatId.value, periodSeconds)
        }
    }

    override suspend fun sendUploadedMediaSecret(
        chatId: PeerId,
        item: UploadItem,
        options: MessageSendOptions,
        replyToMsgId: Int,
        topMsgId: Int,
        entitiesJson: String?,
    ): Outcome<OutgoingMessageResult> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("sendUploadedMediaSecret failed") { handle ->
            core.native.sendUploadedMediaSecret(
                handle,
                chatId.value,
                item.toDto(),
                replyToMsgId,
                topMsgId,
                entitiesJson ?: TextEntities.serialize(item.captionEntities),
                options.toNative(),
                options.mediaSpoiler,
                options.mediaTtlSeconds,
            ).toModel()
        }
    }

    override suspend fun sendUploadedAlbumSpoiler(
        chatId: PeerId,
        items: List<UploadItem>,
        options: MessageSendOptions,
        replyToMsgId: Int,
        topMsgId: Int,
    ): Outcome<List<OutgoingMessageResult>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("sendUploadedAlbumSpoiler failed") { handle ->
            core.native.sendUploadedAlbumSpoiler(
                handle,
                chatId.value,
                items.map { it.toDto() },
                replyToMsgId,
                topMsgId,
                options.toNative(),
            ).map { it.toModel() }
        }
    }

    override suspend fun prepareSecretChatRequest(peerUserId: Long): Outcome<SecretChatTransition> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("prepareSecretChatRequest failed") { handle ->
            core.native.prepareSecretChatRequest(handle, peerUserId).toModel()
        }
    }

    override suspend fun transmitSecretChatRequest(stateJson: String): Outcome<SecretChatTransition> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("transmitSecretChatRequest failed") { handle ->
            core.native.transmitSecretChatRequest(handle, stateJson).toModel()
        }
    }

    override suspend fun prepareSecretChatAccept(chat: SecretChatInfo): Outcome<SecretChatTransition> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("prepareSecretChatAccept failed") { handle ->
            core.native.prepareSecretChatAccept(handle, chat.toDto()).toModel()
        }
    }

    override suspend fun transmitSecretChatAccept(stateJson: String): Outcome<SecretChatTransition> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("transmitSecretChatAccept failed") { handle ->
            core.native.transmitSecretChatAccept(handle, stateJson).toModel()
        }
    }

    override suspend fun applySecretChatUpdate(
        stateJson: String,
        chat: SecretChatInfo,
    ): Outcome<SecretChatTransition> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("applySecretChatUpdate failed") { handle ->
            core.native.applySecretChatUpdate(handle, stateJson, chat.toDto()).toModel()
        }
    }

    override suspend fun discardSecretChat(
        stateJson: String,
        deleteHistory: Boolean,
    ): Outcome<SecretChatTransition> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("discardSecretChat failed") { handle ->
            core.native.discardSecretChat(handle, stateJson, deleteHistory).toModel()
        }
    }

    override suspend fun discardSecretChatById(
        chatId: Int,
        deleteHistory: Boolean,
    ): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("discardSecretChatById failed") { handle ->
            core.native.discardSecretChatById(handle, chatId, deleteHistory)
        }
    }

    override suspend fun flushSecretPending(
        stateJson: String,
    ): Outcome<SecretChatTransition> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("flushSecretPending failed") { handle ->
            core.native.flushSecretPending(handle, stateJson).toModel()
        }
    }

    override suspend fun sendSecretText(
        stateJson: String,
        text: String,
        ttlSeconds: Int,
    ): Outcome<SecretSendOutcome> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("sendSecretText failed") { handle ->
            val result = core.native.sendSecretText(handle, stateJson, text, ttlSeconds)
            SecretSendOutcome(result.stateJson, result.randomId, result.date, result.error)
        }
    }

    override suspend fun setSecretTtl(
        stateJson: String,
        ttlSeconds: Int,
    ): Outcome<SecretChatTransition> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("setSecretTtl failed") { handle ->
            core.native.setSecretTtl(handle, stateJson, ttlSeconds).toModel()
        }
    }

    override suspend fun readSecretHistory(
        stateJson: String,
        maxDate: Int,
    ): Outcome<SecretChatTransition> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("readSecretHistory failed") { handle ->
            core.native.readSecretHistory(handle, stateJson, maxDate).toModel()
        }
    }

    override suspend fun processSecretMessage(
        stateJson: String,
        message: SecretIncomingMessage,
    ): Outcome<SecretProcessOutcome> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("processSecretMessage failed") { handle ->
            val result = core.native.processSecretMessage(
                handle,
                stateJson,
                uniffi.monogram_mtproto.SecretEncryptedMessageDto(
                    randomId = message.randomId,
                    chatId = message.chatId,
                    date = message.date,
                    bytes = message.bytes,
                    fileId = message.fileId,
                    fileAccessHash = message.fileAccessHash,
                    fileSize = message.fileSize,
                    fileDcId = message.fileDcId,
                    fileKeyFingerprint = message.fileKeyFingerprint,
                ),
            )
            val messages = result.messages.map {
                SecretPlainMessage(
                    randomId = it.randomId,
                    text = it.text,
                    ttlSeconds = it.ttlSeconds,
                    date = it.date,
                    serviceAction = it.serviceAction,
                    serviceTtlSeconds = it.serviceTtlSeconds,
                    media = it.media?.toModel(),
                    fileId = it.fileId,
                    fileAccessHash = it.fileAccessHash,
                    fileSize = it.fileSize,
                    fileDcId = it.fileDcId,
                    fileKeyFingerprint = it.fileKeyFingerprint,
                )
            }
            SecretProcessOutcome(
                stateJson = result.stateJson,
                message = messages.firstOrNull(),
                messages = messages,
                fingerprintHex = result.fingerprintHex,
                error = result.error,
            )
        }
    }

    override suspend fun sendSecretMedia(
        stateJson: String,
        media: SecretMedia,
        filePath: String,
        caption: String,
        ttlSeconds: Int,
    ): Outcome<SecretSendOutcome> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("sendSecretMedia failed") { handle ->
            val result = core.native.sendSecretMedia(
                handle, stateJson, media.toDto(), filePath, caption, ttlSeconds,
            )
            SecretSendOutcome(
                result.stateJson, result.randomId, result.date, result.error,
                result.media?.toModel(),
            )
        }
    }

    override suspend fun sendSecretSticker(
        stateJson: String,
        setId: Long,
        setAccessHash: Long,
        documentId: Long,
        ttlSeconds: Int,
    ): Outcome<SecretSendOutcome> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("sendSecretSticker failed") { handle ->
            val result = core.native.sendSecretSticker(
                handle, stateJson, setId, setAccessHash, documentId, ttlSeconds,
            )
            SecretSendOutcome(
                result.stateJson, result.randomId, result.date, result.error,
                result.media?.toModel(),
            )
        }
    }

    override suspend fun downloadSecretMedia(
        fileId: Long,
        fileAccessHash: Long,
        fileSize: Long,
        fileDcId: Int,
        fileKeyFingerprint: Int,
        key: ByteArray,
        iv: ByteArray,
        size: Long,
        destPath: String,
    ): Outcome<Long> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("downloadSecretMedia failed") { handle ->
            core.native.downloadSecretMedia(
                handle, fileId, fileAccessHash, fileSize, fileDcId,
                fileKeyFingerprint, key, iv, size, destPath,
            )
        }
    }

    override suspend fun downloadSecretExternal(
        documentId: Long,
        accessHash: Long,
        dcId: Int,
        size: Long,
        destPath: String,
    ): Outcome<Long> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite("downloadSecretExternal failed") { handle ->
            core.native.downloadSecretExternal(handle, documentId, accessHash, dcId, size, destPath)
        }
    }
}

internal fun uniffi.monogram_mtproto.SecretMediaDto.toModel(): SecretMedia = SecretMedia(
    kind = kind,
    caption = caption,
    mimeType = mimeType,
    fileName = fileName,
    size = size,
    width = width,
    height = height,
    duration = duration,
    thumb = thumb,
    thumbW = thumbW,
    thumbH = thumbH,
    key = key,
    iv = iv,
    voice = voice,
    waveform = waveform,
    title = title,
    performer = performer,
    alt = alt,
    animated = animated,
    roundMessage = roundMessage,
    stickerSetShortName = stickerSetShortName,
    externalId = externalId,
    externalAccessHash = externalAccessHash,
    externalDcId = externalDcId,
    externalDate = externalDate,
    lat = lat,
    long = long,
    phoneNumber = phoneNumber,
    firstName = firstName,
    lastName = lastName,
    userId = userId,
    venueTitle = venueTitle,
    venueAddress = venueAddress,
    venueProvider = venueProvider,
    venueId = venueId,
    url = url,
)

internal fun SecretMedia.toDto(): uniffi.monogram_mtproto.SecretMediaDto =
    uniffi.monogram_mtproto.SecretMediaDto(
        kind = kind,
        caption = caption,
        mimeType = mimeType,
        fileName = fileName,
        size = size,
        width = width,
        height = height,
        duration = duration,
        thumb = thumb,
        thumbW = thumbW,
        thumbH = thumbH,
        key = key,
        iv = iv,
        voice = voice,
        waveform = waveform,
        title = title,
        performer = performer,
        alt = alt,
        animated = animated,
        roundMessage = roundMessage,
        stickerSetShortName = stickerSetShortName,
        externalId = externalId,
        externalAccessHash = externalAccessHash,
        externalDcId = externalDcId,
        externalDate = externalDate,
        lat = lat,
        long = long,
        phoneNumber = phoneNumber,
        firstName = firstName,
        lastName = lastName,
        userId = userId,
        venueTitle = venueTitle,
        venueAddress = venueAddress,
        venueProvider = venueProvider,
        venueId = venueId,
        url = url,
    )

internal fun uniffi.monogram_mtproto.SecretChatDto.toModel(): SecretChatInfo = SecretChatInfo(
    id = id,
    accessHash = accessHash,
    state = state,
    adminId = adminId,
    participantId = participantId,
    date = date,
    gAOrB = gAOrB,
    keyFingerprint = keyFingerprint,
    historyDeleted = historyDeleted,
)

internal fun SecretChatInfo.toDto(): uniffi.monogram_mtproto.SecretChatDto =
    uniffi.monogram_mtproto.SecretChatDto(
        id = id,
        accessHash = accessHash,
        state = state,
        adminId = adminId,
        participantId = participantId,
        date = date,
        gAOrB = gAOrB,
        keyFingerprint = keyFingerprint,
        historyDeleted = historyDeleted,
    )

internal fun uniffi.monogram_mtproto.SecretChatResultDto.toModel(): SecretChatTransition =
    SecretChatTransition(
        stateJson,
        chat.toModel(),
        fingerprintHex,
        error,
        sentDates.map { SecretSentDate(it.randomId, it.date) },
    )
