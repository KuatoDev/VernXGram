package org.monogram.network.bridge.secret

import org.monogram.core.common.Outcome
import org.monogram.core.models.MessageSendOptions
import org.monogram.core.models.OutgoingMessageResult
import org.monogram.core.models.PeerId
import org.monogram.core.models.TextEntities
import org.monogram.core.models.SecretChatInfo
import org.monogram.core.models.SecretChatTransition
import org.monogram.core.models.SecretIncomingMessage
import org.monogram.core.models.SecretPlainMessage
import org.monogram.core.models.SecretProcessOutcome
import org.monogram.core.models.SecretSendOutcome
import org.monogram.core.models.SecretSentDate
import org.monogram.core.models.UploadItem
import org.monogram.network.bridge.message.toDto
import org.monogram.network.bridge.message.toModel
import org.monogram.network.bridge.message.toNative
import org.monogram.network.bridge.session.SessionCore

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
                ),
            )
            val messages = result.messages.map {
                SecretPlainMessage(
                    it.randomId, it.text, it.ttlSeconds, it.date,
                    it.serviceAction, it.serviceTtlSeconds,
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
}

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
