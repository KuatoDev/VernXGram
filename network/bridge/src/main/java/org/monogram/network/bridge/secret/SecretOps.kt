package org.monogram.network.bridge.secret

import org.monogram.core.common.Outcome
import org.monogram.core.models.MessageSendOptions
import org.monogram.core.models.OutgoingMessageResult
import org.monogram.core.models.PeerId
import org.monogram.core.models.SecretChatInfo
import org.monogram.core.models.SecretChatTransition
import org.monogram.core.models.SecretIncomingMessage
import org.monogram.core.models.SecretProcessOutcome
import org.monogram.core.models.SecretSendOutcome
import org.monogram.core.models.UploadItem

/**
 * Per-chat auto-delete timer and spoiler / self-destruct media sends.
 * Server errors surface unchanged through [Outcome.Err].
 */
interface SecretOps {
    /** Current auto-delete period in seconds from `dialog.ttl_period`; 0 is off. */
    suspend fun getChatHistoryTtl(chatId: PeerId): Outcome<Int> =
        Outcome.Err("auto-delete timer unavailable")

    /** `messages.setHistoryTTL`; period 0 turns the timer off. */
    suspend fun setChatHistoryTtl(chatId: PeerId, periodSeconds: Int): Outcome<Unit> =
        Outcome.Err("auto-delete timer unavailable")

    /**
     * Single photo/video with spoiler and/or self-destruct timer from
     * [MessageSendOptions.mediaSpoiler] / [MessageSendOptions.mediaTtlSeconds].
     */
    suspend fun sendUploadedMediaSecret(
        chatId: PeerId,
        item: UploadItem,
        options: MessageSendOptions,
        replyToMsgId: Int = 0,
        topMsgId: Int = 0,
        entitiesJson: String? = null,
    ): Outcome<OutgoingMessageResult> = Outcome.Err("secret media send unavailable")

    /** Album where every item carries the spoiler flag. */
    suspend fun sendUploadedAlbumSpoiler(
        chatId: PeerId,
        items: List<UploadItem>,
        options: MessageSendOptions,
        replyToMsgId: Int = 0,
        topMsgId: Int = 0,
    ): Outcome<List<OutgoingMessageResult>> = Outcome.Err("secret media send unavailable")

    /** Prepare a Secret Chat DH handshake request; no RPC is sent yet. */
    suspend fun prepareSecretChatRequest(peerUserId: Long): Outcome<SecretChatTransition> =
        Outcome.Err("SECRET_CHAT_FAILED:unavailable")

    /** Send the prepared request from durable state. */
    suspend fun transmitSecretChatRequest(stateJson: String): Outcome<SecretChatTransition> =
        Outcome.Err("SECRET_CHAT_FAILED:unavailable")

    suspend fun prepareSecretChatAccept(chat: SecretChatInfo): Outcome<SecretChatTransition> =
        Outcome.Err("SECRET_CHAT_FAILED:unavailable")

    suspend fun transmitSecretChatAccept(stateJson: String): Outcome<SecretChatTransition> =
        Outcome.Err("SECRET_CHAT_FAILED:unavailable")

    suspend fun applySecretChatUpdate(
        stateJson: String,
        chat: SecretChatInfo,
    ): Outcome<SecretChatTransition> = Outcome.Err("SECRET_CHAT_FAILED:unavailable")

    suspend fun discardSecretChat(
        stateJson: String,
        deleteHistory: Boolean,
    ): Outcome<SecretChatTransition> = Outcome.Err("SECRET_CHAT_FAILED:unavailable")

    suspend fun discardSecretChatById(
        chatId: Int,
        deleteHistory: Boolean,
    ): Outcome<Unit> = Outcome.Err("SECRET_CHAT_FAILED:unavailable")

    suspend fun flushSecretPending(stateJson: String): Outcome<SecretChatTransition> =
        Outcome.Err("SECRET_CHAT_FAILED:unavailable")

    suspend fun sendSecretText(
        stateJson: String,
        text: String,
        ttlSeconds: Int,
    ): Outcome<SecretSendOutcome> = Outcome.Err("SECRET_CHAT_FAILED:unavailable")

    suspend fun setSecretTtl(
        stateJson: String,
        ttlSeconds: Int,
    ): Outcome<SecretChatTransition> = Outcome.Err("SECRET_CHAT_FAILED:unavailable")

    suspend fun readSecretHistory(
        stateJson: String,
        maxDate: Int,
    ): Outcome<SecretChatTransition> = Outcome.Err("SECRET_CHAT_FAILED:unavailable")

    suspend fun processSecretMessage(
        stateJson: String,
        message: SecretIncomingMessage,
    ): Outcome<SecretProcessOutcome> = Outcome.Err("SECRET_CHAT_FAILED:unavailable")
}
