package org.monogram.core.models

/** Wire state of one secret chat; [state] is empty/waiting/requested/active/discarded. */
data class SecretChatInfo(
    val id: Int,
    val accessHash: Long,
    val state: String,
    val adminId: Long,
    val participantId: Long,
    val date: Int,
    val gAOrB: ByteArray,
    val keyFingerprint: Long,
    val historyDeleted: Boolean,
)

/** Raw encrypted payload from `updateNewEncryptedMessage`. */
class SecretIncomingMessage(
    val randomId: Long,
    val chatId: Int,
    val date: Int,
    val bytes: ByteArray,
    val fileId: Long,
)

/** Server date of one transmitted secret text payload, by random id. */
data class SecretSentDate(
    val randomId: Long,
    val date: Int,
)

/** Result of a secret chat state transition; [stateJson] is opaque key material. */
data class SecretChatTransition(
    val stateJson: String,
    val chat: SecretChatInfo,
    val fingerprintHex: String,
    /** Named failure; empty means success. State must still be saved. */
    val error: String = "",
    /** Server dates of transmitted text payloads retained in state. */
    val sentDates: List<SecretSentDate> = emptyList(),
)

data class SecretPlainMessage(
    val randomId: Long,
    val text: String,
    val ttlSeconds: Int,
    val date: Int,
    val serviceAction: String,
    val serviceTtlSeconds: Int,
)

data class SecretProcessOutcome(
    val stateJson: String,
    val message: SecretPlainMessage?,
    /** All messages delivered, in seq order, including drained waiting ones. */
    val messages: List<SecretPlainMessage> = listOfNotNull(message),
    val fingerprintHex: String = "",
    /** Named failure (`SECRET_CHAT_FAILED:...`); empty means success. */
    val error: String,
)

data class SecretSendOutcome(
    val stateJson: String,
    val randomId: Long,
    val date: Int,
    /** Named failure; empty means success. State must still be saved. */
    val error: String = "",
)

/** One stored secret chat thread as the UI renders it. */
data class SecretChatThread(
    val chatId: Int,
    val peerUserId: Long,
    val peerTitle: String,
    /** waiting, requested, active, or discarded. */
    val status: String,
    val fingerprintHex: String,
    val ttlSeconds: Int,
    val messages: List<SecretThreadMessage>,
    val lastError: String?,
)

data class SecretThreadMessage(
    val randomId: Long,
    val text: String,
    val outgoing: Boolean,
    val date: Long,
    val ttlSeconds: Int,
    /** Epoch seconds when a self-destruct message disappears; 0 is never. */
    val expiresAt: Long,
)
