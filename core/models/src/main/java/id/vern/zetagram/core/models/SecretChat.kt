package id.vern.zetagram.core.models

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
    val fileAccessHash: Long = 0,
    val fileSize: Long = 0,
    val fileDcId: Int = 0,
    val fileKeyFingerprint: Int = 0,
)

/**
 * One `decryptedMessageMedia*` payload. [kind] is photo, video,
 * document, audio, external_document, geo, contact, venue or webpage.
 * [key]/[iv] are the one-time encrypted-file key from inside the
 * secret message; they stay in the encrypted local store.
 */
data class SecretMedia(
    val kind: String,
    val caption: String = "",
    val mimeType: String = "",
    val fileName: String = "",
    val size: Long = 0,
    val width: Int = 0,
    val height: Int = 0,
    val duration: Int = 0,
    val thumb: ByteArray = ByteArray(0),
    val thumbW: Int = 0,
    val thumbH: Int = 0,
    val key: ByteArray = ByteArray(0),
    val iv: ByteArray = ByteArray(0),
    val voice: Boolean = false,
    val waveform: ByteArray = ByteArray(0),
    val title: String = "",
    val performer: String = "",
    val alt: String = "",
    val animated: Boolean = false,
    val roundMessage: Boolean = false,
    val stickerSetShortName: String = "",
    val externalId: Long = 0,
    val externalAccessHash: Long = 0,
    val externalDcId: Int = 0,
    val externalDate: Int = 0,
    val lat: Double = 0.0,
    val long: Double = 0.0,
    val phoneNumber: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val userId: Long = 0,
    val venueTitle: String = "",
    val venueAddress: String = "",
    val venueProvider: String = "",
    val venueId: String = "",
    val url: String = "",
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
    val media: SecretMedia? = null,
    val fileId: Long = 0,
    val fileAccessHash: Long = 0,
    val fileSize: Long = 0,
    val fileDcId: Int = 0,
    val fileKeyFingerprint: Int = 0,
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
    /** Media as transmitted, for local display. */
    val media: SecretMedia? = null,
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
    /** Incoming messages/request not yet seen in the secret chatroom. */
    val unreadCount: Int = 0,
    /** Epoch seconds of the last request/message, for the chat-list row. */
    val lastActivityDate: Long = 0,
)

data class SecretThreadMessage(
    val randomId: Long,
    val text: String,
    val outgoing: Boolean,
    val date: Long,
    val ttlSeconds: Int,
    /** Epoch seconds when a self-destruct message disappears; 0 is never. */
    val expiresAt: Long,
    val media: SecretMedia? = null,
    /** Attached `encryptedFile` identity for download; 0 is none. */
    val fileId: Long = 0,
    val fileAccessHash: Long = 0,
    val fileSize: Long = 0,
    val fileDcId: Int = 0,
    val fileKeyFingerprint: Int = 0,
    /** Decrypted local file path once downloaded; empty until then. */
    val localPath: String = "",
)
