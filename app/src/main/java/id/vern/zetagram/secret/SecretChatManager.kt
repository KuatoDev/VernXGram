package id.vern.zetagram.secret

import android.content.Context
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import id.vern.zetagram.core.common.AppLog
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.common.SecretChatGateway
import id.vern.zetagram.core.models.SecretChatInfo
import id.vern.zetagram.core.models.SecretChatThread
import id.vern.zetagram.core.models.SecretIncomingMessage
import id.vern.zetagram.core.models.SecretMedia
import id.vern.zetagram.core.models.StickerPack
import id.vern.zetagram.core.models.SecretProcessOutcome
import id.vern.zetagram.core.models.SecretSentDate
import id.vern.zetagram.core.models.SecretThreadMessage
import id.vern.zetagram.network.bridge.MtprotoClient
import id.vern.zetagram.network.bridge.MtprotoUpdate
import id.vern.zetagram.push.NotificationPresenter

/** Durable blob behind [SecretChatManager]; plaintext never leaves it unencrypted. */
internal interface SecretChatStorage {
    /** Decrypted blob, null when absent; throws when unreadable. */
    fun load(): String?

    /** Synchronous commit; false leaves the previous blob untouched. */
    fun save(plaintext: String): Boolean
}

/**
 * Secret chat threads for one account. Key material (the native state JSON)
 * and message history live in one Android Keystore AES-GCM encrypted blob;
 * nothing secret is logged. Failures keep their native named error.
 */
class SecretChatManager internal constructor(
    client: MtprotoClient,
    private val storage: SecretChatStorage,
    private val mediaDir: File? = null,
    private val onIncoming: ((peerUserId: Long, requested: Boolean) -> Unit)? = null,
) : SecretChatGateway {
    constructor(context: Context, client: MtprotoClient, accountKey: String) : this(
        client,
        AndroidSecretChatStorage(context, accountKey),
        File(context.filesDir, "secret_media_$accountKey"),
        onIncoming = { peerUserId, requested ->
            NotificationPresenter.showSecretChat(
                context = context.applicationContext,
                peerUserId = peerUserId,
                accountUserId = accountKey.toLongOrNull(),
                requested = requested,
            )
        },
    )

    /** Refreshed by [obtain] when the account client is recreated. */
    @Volatile
    private var client: MtprotoClient = client
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var expiryJob: Job? = null
    private var loadFailed = false
    private val records = mutableMapOf<Int, Record>()
    private val mutableThreads = MutableStateFlow<List<SecretChatThread>>(emptyList())
    override val threads: StateFlow<List<SecretChatThread>> = mutableThreads.asStateFlow()

    private class Record(
        var chatId: Int,
        var peerUserId: Long,
        var peerTitle: String,
        var status: String,
        var stateJson: String,
        var fingerprintHex: String,
        var ttlSeconds: Int,
        var pendingChat: SecretChatInfo?,
        var lastError: String?,
        var unreadCount: Int = 0,
        var lastActivityDate: Long = 0,
        val messages: MutableList<SecretThreadMessage> = mutableListOf(),
        val pendingMessages: MutableList<SecretIncomingMessage> = mutableListOf(),
    )

    /** A prepared request whose secret is durable before the RPC. */
    private class Preparing(
        val peerUserId: Long,
        val peerTitle: String,
        var stateJson: String,
        var lastError: String?,
    )

    private var preparing: Preparing? = null

    /** Deep copy of everything [save] writes, for rollback. */
    private class Snapshot(
        val records: Map<Int, Record>,
        val preparing: Preparing?,
    )

    /**
     * Last state known durable. A failed [persist] rolls memory back to
     * it, so no caller can transmit a payload whose seq_no only exists
     * in memory or retry a create/accept against a state the durable
     * blob does not hold.
     */
    private var durable: Snapshot? = null

    private fun copyRecords(source: Map<Int, Record>): Map<Int, Record> =
        source.mapValues { (_, record) ->
            Record(
                chatId = record.chatId,
                peerUserId = record.peerUserId,
                peerTitle = record.peerTitle,
                status = record.status,
                stateJson = record.stateJson,
                fingerprintHex = record.fingerprintHex,
                ttlSeconds = record.ttlSeconds,
                pendingChat = record.pendingChat,
                lastError = record.lastError,
                unreadCount = record.unreadCount,
                lastActivityDate = record.lastActivityDate,
                messages = record.messages.toMutableList(),
                pendingMessages = record.pendingMessages.toMutableList(),
            )
        }

    private fun copyPreparing(source: Preparing?): Preparing? = source?.let { current ->
        Preparing(
            peerUserId = current.peerUserId,
            peerTitle = current.peerTitle,
            stateJson = current.stateJson,
            lastError = current.lastError,
        )
    }

    private fun snapshot(): Snapshot = Snapshot(copyRecords(records), copyPreparing(preparing))

    private fun restore(snapshot: Snapshot) {
        // Copy again so live mutations never reach the durable snapshot.
        records.clear()
        records.putAll(copyRecords(snapshot.records))
        preparing = copyPreparing(snapshot.preparing)
    }

    init {
        load()
        durable = snapshot()
        publish()
        scheduleExpiry()
        // Complete anything reserved before a crash: transmit pending
        // payloads and replay messages queued before accept.
        scope.launch {
            mutex.withLock {
                for (record in records.values.toList()) {
                    if (record.stateJson.isNotEmpty()) flushPending(record)
                    if (record.status == "active") drainPendingMessages(record)
                }
            }
        }
    }

    /**
     * Save synchronously; publish and arm the scheduler only when the
     * save succeeded, so the UI never shows state that is not durable.
     * On failure memory rolls back to the last durable snapshot: the
     * caller reports `storage_commit_failed` and a retry starts from
     * exactly what a crash would reload.
     */
    private fun persist(): Boolean {
        val saved = save()
        if (saved) {
            durable = snapshot()
            publish()
            scheduleExpiry()
        } else {
            durable?.let { restore(it) }
        }
        return saved
    }

    private fun storageError(): Outcome.Err =
        Outcome.Err("SECRET_CHAT_FAILED:storage_commit_failed")

    /**
     * Date pending outgoing messages from the server transmit response.
     * A message already dated keeps its date and expiry; replaying a
     * flush can never shift them.
     */
    private fun applySentDates(record: Record, sentDates: List<SecretSentDate>) {
        for (sent in sentDates) {
            if (sent.date <= 0) continue
            val index = record.messages.indexOfFirst {
                it.outgoing && it.randomId == sent.randomId && it.date == 0L
            }
            if (index >= 0) {
                val message = record.messages[index]
                record.messages[index] = message.copy(
                    date = sent.date.toLong(),
                    expiresAt = expiry(message.ttlSeconds, sent.date.toLong()),
                )
            }
        }
    }

    /**
     * Transmit reserved payloads and pending service actions. Callers
     * invoke this only after [persist] succeeded, so a sent payload's
     * seq_no is already durable. Returns false on any named failure;
     * the pending state stays for the next attempt.
     */
    private suspend fun flushPending(record: Record): Boolean {
        if (record.stateJson.isEmpty()) return true
        if (record.status != "active" && record.status != "discarded") return true
        repeat(4) {
            val before = record.stateJson
            when (val result = client.flushSecretPending(record.stateJson)) {
                is Outcome.Err -> {
                    record.lastError = result.message
                    persist()
                    return false
                }
                is Outcome.Ok -> {
                    record.stateJson = result.value.stateJson
                    if (result.value.fingerprintHex.isNotEmpty()) {
                        record.fingerprintHex = result.value.fingerprintHex
                    }
                    applySentDates(record, result.value.sentDates)
                    if (result.value.error.isNotEmpty()) {
                        record.lastError = result.value.error
                        persist()
                        return false
                    }
                    if (!persist()) return false
                    if (record.stateJson == before) return true
                }
            }
        }
        record.lastError = "SECRET_CHAT_FAILED:flush_failed"
        persist()
        return false
    }

    private fun scheduleExpiry() {
        expiryJob?.cancel()
        val now = System.currentTimeMillis() / 1000
        val next = records.values
            .flatMap { it.messages }
            .map { it.expiresAt }
            .filter { it > 0 }
            .minOrNull() ?: return
        expiryJob = scope.launch {
            delay(((next - now).coerceAtLeast(0)) * 1_000)
            mutex.withLock {
                val expiredAt = System.currentTimeMillis() / 1000
                var removed = false
                for (record in records.values) {
                    val expired = record.messages.filter { it.expiresAt in 1..expiredAt }
                    expired.forEach { deleteLocalFile(it.localPath) }
                    removed = record.messages.removeAll(expired.toSet()) || removed
                }
                if (!removed || save()) {
                    if (removed) durable = snapshot()
                    publish()
                }
                scheduleExpiry()
            }
        }
    }

    override suspend fun create(peerUserId: Long, peerTitle: String): Outcome<Unit> =
        mutex.withLock {
            val existing = preparing
            if (existing != null && existing.peerUserId != peerUserId) {
                return Outcome.Err("SECRET_CHAT_FAILED:request_in_progress")
            }
            if (existing == null) {
                when (val result = client.prepareSecretChatRequest(peerUserId)) {
                    is Outcome.Err -> return result
                    is Outcome.Ok -> {
                        preparing = Preparing(
                            peerUserId = peerUserId,
                            peerTitle = peerTitle,
                            stateJson = result.value.stateJson,
                            lastError = result.value.error.ifEmpty { null },
                        )
                        if (!persist()) return storageError()
                        if (result.value.error.isNotEmpty()) {
                            return Outcome.Err(result.value.error)
                        }
                    }
                }
            }
            val current = preparing ?: return Outcome.Err("SECRET_CHAT_FAILED:request_no_state")
            when (val result = client.transmitSecretChatRequest(current.stateJson)) {
                is Outcome.Err -> {
                    current.lastError = result.message
                    persist()
                    result
                }
                is Outcome.Ok -> {
                    val transition = result.value
                    if (transition.error.isNotEmpty()) {
                        current.stateJson = transition.stateJson
                        current.lastError = transition.error
                        persist()
                        return Outcome.Err(transition.error)
                    }
                    val record = Record(
                        chatId = transition.chat.id,
                        peerUserId = peerUserId,
                        peerTitle = current.peerTitle,
                        status = transition.chat.state,
                        stateJson = transition.stateJson,
                        fingerprintHex = transition.fingerprintHex,
                        ttlSeconds = 0,
                        pendingChat = null,
                        lastError = null,
                        lastActivityDate = transition.chat.date.toLong()
                            .takeIf { it > 0 } ?: System.currentTimeMillis() / 1000,
                    )
                    records[record.chatId]?.pendingMessages?.let { queued ->
                        record.pendingMessages.addAll(queued)
                    }
                    records[record.chatId] = record
                    preparing = null
                    if (!persist()) {
                        storageError()
                    } else if (record.status == "active" && !flushPending(record)) {
                        Outcome.Err(
                            record.lastError ?: "SECRET_CHAT_FAILED:flush_failed"
                        )
                    } else {
                        Outcome.Ok(Unit)
                    }
                }
            }
        }

    override suspend fun accept(chatId: Int): Outcome<Unit> = mutex.withLock {
        val record = records[chatId]
            ?: return Outcome.Err("SECRET_CHAT_FAILED:unknown_chat")
        if (record.status != "accepting" || record.stateJson.isEmpty()) {
            val pending = record.pendingChat
                ?: return Outcome.Err("SECRET_CHAT_FAILED:not_requested")
            when (val result = client.prepareSecretChatAccept(pending)) {
                is Outcome.Err -> {
                    record.lastError = result.message
                    persist()
                    return result
                }
                is Outcome.Ok -> {
                    record.stateJson = result.value.stateJson
                    record.status = result.value.chat.state
                    record.fingerprintHex = result.value.fingerprintHex
                    record.lastError = result.value.error.ifEmpty { null }
                    if (!persist()) return storageError()
                    if (result.value.error.isNotEmpty()) {
                        return Outcome.Err(result.value.error)
                    }
                }
            }
        }
        when (val result = client.transmitSecretChatAccept(record.stateJson)) {
            is Outcome.Err -> {
                record.lastError = result.message
                persist()
                result
            }
            is Outcome.Ok -> {
                record.stateJson = result.value.stateJson
                record.status = result.value.chat.state
                record.fingerprintHex = result.value.fingerprintHex
                if (result.value.error.isEmpty()) {
                    record.pendingChat = null
                    record.unreadCount = 0
                }
                record.lastError = result.value.error.ifEmpty { null }
                if (!persist()) {
                    storageError()
                } else if (result.value.error.isNotEmpty()) {
                    Outcome.Err(result.value.error)
                } else if (!flushPending(record)) {
                    Outcome.Err(record.lastError ?: "SECRET_CHAT_FAILED:flush_failed")
                } else if (!drainPendingMessages(record)) {
                    Outcome.Err(record.lastError ?: "SECRET_CHAT_FAILED:flush_failed")
                } else {
                    Outcome.Ok(Unit)
                }
            }
        }
    }

    override suspend fun discard(chatId: Int): Outcome<Unit> = mutex.withLock {
        val record = records[chatId]
            ?: return Outcome.Err("SECRET_CHAT_FAILED:unknown_chat")
        if (record.stateJson.isEmpty()) {
            // Requested-only chat: discard through the RPC, not locally.
            return when (val result = client.discardSecretChatById(chatId, deleteHistory = true)) {
                is Outcome.Err -> {
                    record.lastError = result.message
                    persist()
                    result
                }
                is Outcome.Ok -> {
                    record.status = "discarded"
                    record.unreadCount = 0
                    record.pendingChat = null
                    record.messages.forEach { deleteLocalFile(it.localPath) }
                    record.messages.clear()
                    record.pendingMessages.clear()
                    record.lastError = null
                    if (persist()) Outcome.Ok(Unit) else storageError()
                }
            }
        }
        when (val result = client.discardSecretChat(record.stateJson, deleteHistory = true)) {
            is Outcome.Err -> result
            is Outcome.Ok -> {
                record.stateJson = result.value.stateJson
                record.status = "discarded"
                record.unreadCount = 0
                record.messages.forEach { deleteLocalFile(it.localPath) }
                record.messages.clear()
                record.pendingMessages.clear()
                record.lastError = result.value.error.ifEmpty { null }
                if (!persist()) {
                    storageError()
                } else if (result.value.error.isNotEmpty()) {
                    Outcome.Err(result.value.error)
                } else if (!flushPending(record)) {
                    Outcome.Err(record.lastError ?: "SECRET_CHAT_FAILED:flush_failed")
                } else {
                    Outcome.Ok(Unit)
                }
            }
        }
    }

    override suspend fun sendText(chatId: Int, text: String): Outcome<Unit> = mutex.withLock {
        val record = records[chatId]
            ?: return Outcome.Err("SECRET_CHAT_FAILED:unknown_chat")
        if (!flushPending(record)) {
            return Outcome.Err(record.lastError ?: "SECRET_CHAT_FAILED:flush_failed")
        }
        when (val result = client.sendSecretText(record.stateJson, text, record.ttlSeconds)) {
            is Outcome.Err -> {
                record.lastError = result.message
                persist()
                result
            }
            is Outcome.Ok -> {
                record.stateJson = result.value.stateJson
                if (result.value.error.isNotEmpty()) {
                    record.lastError = result.value.error
                    persist()
                    return Outcome.Err(result.value.error)
                }
                // Pending until flush transmits: date 0, no expiry yet.
                // The server date from the transmit response dates the
                // message and starts its TTL; the local clock never does.
                val message = SecretThreadMessage(
                    randomId = result.value.randomId,
                    text = text,
                    outgoing = true,
                    date = 0L,
                    ttlSeconds = record.ttlSeconds,
                    expiresAt = 0L,
                )
                record.messages += message
                record.lastActivityDate = System.currentTimeMillis() / 1000
                record.lastError = null
                if (!persist()) {
                    // Nothing was transmitted yet; the rollback cannot
                    // reuse a seq_no the peer has seen.
                    storageError()
                } else if (!flushPending(record)) {
                    Outcome.Err(record.lastError ?: "SECRET_CHAT_FAILED:flush_failed")
                } else {
                    Outcome.Ok(Unit)
                }
            }
        }
    }

    override suspend fun sendMedia(
        chatId: Int,
        media: SecretMedia,
        filePath: String,
        caption: String,
    ): Outcome<Unit> = mutex.withLock {
        val record = records[chatId]
            ?: return Outcome.Err("SECRET_CHAT_FAILED:unknown_chat")
        if (!flushPending(record)) {
            return Outcome.Err(record.lastError ?: "SECRET_CHAT_FAILED:flush_failed")
        }
        // Keep our own copy so self-destruct deletes it, never the
        // user's original picker file.
        val localCopy = copyIntoMediaDir(filePath, media.fileName)
            ?: return Outcome.Err("SECRET_CHAT_FAILED:media_file_unreadable")
        when (
            val result = client.sendSecretMedia(
                record.stateJson, media, localCopy.absolutePath, caption, record.ttlSeconds,
            )
        ) {
            is Outcome.Err -> {
                localCopy.delete()
                record.lastError = result.message
                persist()
                result
            }
            is Outcome.Ok -> {
                record.stateJson = result.value.stateJson
                if (result.value.error.isNotEmpty()) {
                    localCopy.delete()
                    record.lastError = result.value.error
                    persist()
                    return Outcome.Err(result.value.error)
                }
                record.messages += SecretThreadMessage(
                    randomId = result.value.randomId,
                    text = caption,
                    outgoing = true,
                    date = 0L,
                    ttlSeconds = record.ttlSeconds,
                    expiresAt = 0L,
                    media = result.value.media ?: media,
                    localPath = localCopy.absolutePath,
                )
                record.lastActivityDate = System.currentTimeMillis() / 1000
                record.lastError = null
                if (!persist()) {
                    storageError()
                } else if (!flushPending(record)) {
                    Outcome.Err(record.lastError ?: "SECRET_CHAT_FAILED:flush_failed")
                } else {
                    Outcome.Ok(Unit)
                }
            }
        }
    }

    override suspend fun sendSticker(
        chatId: Int,
        setId: Long,
        setAccessHash: Long,
        documentId: Long,
    ): Outcome<Unit> = mutex.withLock {
        val record = records[chatId]
            ?: return Outcome.Err("SECRET_CHAT_FAILED:unknown_chat")
        if (!flushPending(record)) {
            return Outcome.Err(record.lastError ?: "SECRET_CHAT_FAILED:flush_failed")
        }
        when (
            val result = client.sendSecretSticker(
                record.stateJson, setId, setAccessHash, documentId, record.ttlSeconds,
            )
        ) {
            is Outcome.Err -> {
                record.lastError = result.message
                persist()
                result
            }
            is Outcome.Ok -> {
                record.stateJson = result.value.stateJson
                if (result.value.error.isNotEmpty()) {
                    record.lastError = result.value.error
                    persist()
                    return Outcome.Err(result.value.error)
                }
                record.messages += SecretThreadMessage(
                    randomId = result.value.randomId,
                    text = "",
                    outgoing = true,
                    date = 0L,
                    ttlSeconds = record.ttlSeconds,
                    expiresAt = 0L,
                    media = result.value.media,
                )
                record.lastActivityDate = System.currentTimeMillis() / 1000
                record.lastError = null
                if (!persist()) {
                    storageError()
                } else if (!flushPending(record)) {
                    Outcome.Err(record.lastError ?: "SECRET_CHAT_FAILED:flush_failed")
                } else {
                    Outcome.Ok(Unit)
                }
            }
        }
    }

    override suspend fun downloadMedia(chatId: Int, randomId: Long): Outcome<Unit> =
        mutex.withLock {
            val record = records[chatId]
                ?: return Outcome.Err("SECRET_CHAT_FAILED:unknown_chat")
            val index = record.messages.indexOfFirst { it.randomId == randomId }
            if (index < 0) return Outcome.Err("SECRET_CHAT_FAILED:unknown_message")
            val message = record.messages[index]
            val media = message.media
                ?: return Outcome.Err("SECRET_CHAT_FAILED:media_missing_for_file")
            if (message.localPath.isNotEmpty() && File(message.localPath).exists()) {
                return Outcome.Ok(Unit)
            }
            val dir = mediaDir ?: return Outcome.Err("SECRET_CHAT_FAILED:media_storage_missing")
            dir.mkdirs()
            val extension = media.fileName.substringAfterLast('.', "")
                .takeIf { it.isNotEmpty() && it.length <= 8 }
                ?: when {
                    media.mimeType.contains("tgsticker") -> "tgs"
                    media.mimeType.contains("webp") -> "webp"
                    media.mimeType.contains("webm") -> "webm"
                    media.mimeType.contains("jpeg") -> "jpg"
                    media.mimeType.contains("ogg") -> "ogg"
                    media.mimeType.contains("mp4") -> "mp4"
                    else -> media.mimeType.substringAfterLast('/').substringBefore(';')
                        .takeIf { it.isNotEmpty() && it.length <= 8 }
                        ?: "bin"
                }
            val dest = File(dir, "${chatId}_$randomId.$extension")
            val result = if (media.kind == "external_document") {
                client.downloadSecretExternal(
                    media.externalId,
                    media.externalAccessHash,
                    media.externalDcId,
                    media.size,
                    dest.absolutePath,
                )
            } else {
                if (message.fileId == 0L) {
                    return Outcome.Err("SECRET_CHAT_FAILED:media_file_missing")
                }
                client.downloadSecretMedia(
                    message.fileId,
                    message.fileAccessHash,
                    message.fileSize,
                    message.fileDcId,
                    message.fileKeyFingerprint,
                    media.key,
                    media.iv,
                    media.size,
                    dest.absolutePath,
                )
            }
            when (result) {
                is Outcome.Err -> {
                    dest.delete()
                    record.lastError = result.message
                    persist()
                    result
                }
                is Outcome.Ok -> {
                    record.messages[index] = message.copy(localPath = dest.absolutePath)
                    record.lastError = null
                    if (persist()) Outcome.Ok(Unit) else storageError()
                }
            }
        }

    override suspend fun stickerPacks(): Outcome<List<StickerPack>> =
        when (val result = client.getAllStickers()) {
            is Outcome.Err -> result
            is Outcome.Ok -> Outcome.Ok(result.value.sets.filter { !it.isEmoji })
        }

    override suspend fun stickerDocuments(pack: StickerPack): Outcome<List<Long>> =
        when (val result = client.getStickerSet(pack.id, pack.accessHash)) {
            is Outcome.Err -> result
            is Outcome.Ok -> Outcome.Ok(result.value.previewDocumentIds)
        }

    private fun copyIntoMediaDir(filePath: String, fileName: String): File? {
        val dir = mediaDir ?: return null
        return try {
            dir.mkdirs()
            val safeName = fileName.ifEmpty { File(filePath).name }
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
            val dest = File(dir, "out_${System.currentTimeMillis()}_$safeName")
            File(filePath).copyTo(dest, overwrite = false)
            dest
        } catch (_: Exception) {
            null
        }
    }

    private fun deleteLocalFile(path: String) {
        if (path.isEmpty()) return
        val dir = mediaDir ?: return
        val file = File(path)
        // Only ever delete inside our own secret media directory.
        if (file.parentFile?.canonicalPath == dir.canonicalPath) {
            file.delete()
        }
    }

    override suspend fun setTtl(chatId: Int, ttlSeconds: Int): Outcome<Unit> = mutex.withLock {
        val record = records[chatId]
            ?: return Outcome.Err("SECRET_CHAT_FAILED:unknown_chat")
        if (!flushPending(record)) {
            return Outcome.Err(record.lastError ?: "SECRET_CHAT_FAILED:flush_failed")
        }
        when (val result = client.setSecretTtl(record.stateJson, ttlSeconds)) {
            is Outcome.Err -> {
                record.lastError = result.message
                persist()
                result
            }
            is Outcome.Ok -> {
                record.stateJson = result.value.stateJson
                if (result.value.error.isNotEmpty()) {
                    record.lastError = result.value.error
                    persist()
                    return Outcome.Err(result.value.error)
                }
                record.ttlSeconds = ttlSeconds
                record.lastError = null
                if (!persist()) {
                    storageError()
                } else if (!flushPending(record)) {
                    Outcome.Err(record.lastError ?: "SECRET_CHAT_FAILED:flush_failed")
                } else {
                    Outcome.Ok(Unit)
                }
            }
        }
    }

    override suspend fun markRead(chatId: Int): Outcome<Unit> = mutex.withLock {
        val record = records[chatId]
            ?: return Outcome.Err("SECRET_CHAT_FAILED:unknown_chat")
        if (record.status != "active" || record.stateJson.isEmpty()) {
            if (record.unreadCount == 0) return Outcome.Ok(Unit)
            record.unreadCount = 0
            return if (persist()) Outcome.Ok(Unit) else storageError()
        }
        record.unreadCount = 0
        if (!flushPending(record)) {
            return Outcome.Err(record.lastError ?: "SECRET_CHAT_FAILED:flush_failed")
        }
        val now = System.currentTimeMillis() / 1000
        var changed = false
        for (index in record.messages.indices) {
            val message = record.messages[index]
            if (!message.outgoing && message.ttlSeconds > 0 && message.expiresAt == 0L) {
                record.messages[index] = message.copy(expiresAt = now + message.ttlSeconds)
                changed = true
            }
        }
        if (changed && !persist()) return storageError()
        val maxDate = record.messages
            .filter { !it.outgoing }
            .maxOfOrNull { it.date }
            ?.toInt() ?: 0
        when (val result = client.readSecretHistory(record.stateJson, maxDate)) {
            is Outcome.Err -> {
                record.lastError = result.message
                persist()
                result
            }
            is Outcome.Ok -> {
                record.stateJson = result.value.stateJson
                if (result.value.error.isNotEmpty()) {
                    record.lastError = result.value.error
                    persist()
                    Outcome.Err(result.value.error)
                } else if (!persist()) {
                    storageError()
                } else if (!flushPending(record)) {
                    Outcome.Err(record.lastError ?: "SECRET_CHAT_FAILED:flush_failed")
                } else {
                    Outcome.Ok(Unit)
                }
            }
        }
    }

    /**
     * Apply one durable secret update; safe to replay. Returns false when
     * the result could not be persisted, so the batch stays queued.
     */
    suspend fun onUpdate(update: MtprotoUpdate): Boolean = mutex.withLock {
        when (update) {
            is MtprotoUpdate.SecretChatChanged -> onChatChanged(update.chat)
            is MtprotoUpdate.SecretMessageReceived -> onMessage(update)
            is MtprotoUpdate.SecretMessagesRead -> true
            is MtprotoUpdate.SecretChatTyping -> true
            else -> true
        }
    }

    private suspend fun onChatChanged(chat: SecretChatInfo): Boolean {
        val currentPreparing = preparing
        if (currentPreparing != null &&
            chat.participantId == currentPreparing.peerUserId &&
            chat.state != "requested" &&
            records[chat.id]?.stateJson.isNullOrEmpty()
        ) {
            // Our prepared request reached the server before a crash;
            // complete it from the durable secret instead of acking
            // the event away.
            return when (
                val result = client.applySecretChatUpdate(currentPreparing.stateJson, chat)
            ) {
                is Outcome.Err -> {
                    currentPreparing.lastError = result.message
                    persist()
                    false
                }
                is Outcome.Ok -> {
                    val record = Record(
                        chatId = chat.id,
                        peerUserId = currentPreparing.peerUserId,
                        peerTitle = currentPreparing.peerTitle,
                        status = result.value.chat.state,
                        stateJson = result.value.stateJson,
                        fingerprintHex = result.value.fingerprintHex,
                        ttlSeconds = 0,
                        pendingChat = null,
                        lastError = result.value.error.ifEmpty { null },
                        lastActivityDate = chat.date.toLong(),
                    )
                    records[record.chatId]?.pendingMessages?.let { queued ->
                        record.pendingMessages.addAll(queued)
                    }
                    records[record.chatId] = record
                    preparing = null
                    if (!persist()) {
                        false
                    } else if (result.value.error.isNotEmpty()) {
                        false
                    } else {
                        flushPending(record) && drainPendingMessages(record)
                    }
                }
            }
        }
        val existing = records[chat.id]
        if (existing == null) {
            if (chat.state == "requested") {
                records[chat.id] = Record(
                    chatId = chat.id,
                    peerUserId = chat.adminId,
                    peerTitle = chat.adminId.toString(),
                    status = "requested",
                    stateJson = "",
                    fingerprintHex = "",
                    ttlSeconds = 0,
                    pendingChat = chat,
                    lastError = null,
                    unreadCount = 1,
                    lastActivityDate = chat.date.toLong()
                        .takeIf { it > 0 } ?: System.currentTimeMillis() / 1000,
                )
                val saved = persist()
                if (saved) onIncoming?.invoke(chat.adminId, true)
                return saved
            }
            if (chat.state == "discarded") return true
            // Unknown waiting/active chat: keep a named record so the
            // event is not silently lost.
            records[chat.id] = Record(
                chatId = chat.id,
                peerUserId = chat.participantId,
                peerTitle = chat.participantId.toString(),
                status = chat.state,
                stateJson = "",
                fingerprintHex = "",
                ttlSeconds = 0,
                pendingChat = chat,
                lastError = "SECRET_CHAT_FAILED:handshake_state_missing",
                lastActivityDate = chat.date.toLong(),
            )
            return persist()
        }
        if (existing.stateJson.isEmpty()) {
            val newlyRequested = chat.state == "requested" && existing.status != "requested"
            when (chat.state) {
                "requested" -> {
                    existing.pendingChat = chat
                    existing.status = "requested"
                    if (existing.peerUserId == 0L) existing.peerUserId = chat.adminId
                    if (newlyRequested) existing.unreadCount += 1
                    if (chat.date > 0) existing.lastActivityDate = chat.date.toLong()
                }
                "discarded" -> {
                    existing.status = "discarded"
                    existing.unreadCount = 0
                    existing.pendingChat = null
                    existing.pendingMessages.clear()
                }
                else -> {
                    existing.status = chat.state
                    existing.pendingChat = chat
                    existing.lastError = "SECRET_CHAT_FAILED:handshake_state_missing"
                    if (chat.date > 0) existing.lastActivityDate = chat.date.toLong()
                }
            }
            val saved = persist()
            if (saved && newlyRequested && existing.peerUserId > 0) {
                onIncoming?.invoke(existing.peerUserId, true)
            }
            return saved
        }
        when (val result = client.applySecretChatUpdate(existing.stateJson, chat)) {
            is Outcome.Err -> {
                existing.lastError = result.message
                AppLog.warn("secret-chat", "update failed")
                persist()
                return false
            }
            is Outcome.Ok -> {
                existing.stateJson = result.value.stateJson
                existing.status = result.value.chat.state
                if (result.value.fingerprintHex.isNotEmpty()) {
                    existing.fingerprintHex = result.value.fingerprintHex
                }
                if (existing.status == "discarded") {
                    existing.unreadCount = 0
                    existing.messages.forEach { deleteLocalFile(it.localPath) }
                    existing.messages.clear()
                    existing.pendingMessages.clear()
                }
                existing.lastError = result.value.error.ifEmpty { null }
                if (result.value.error.isNotEmpty()) {
                    persist()
                    return false
                }
            }
        }
        if (!persist()) return false
        if (!flushPending(existing)) return false
        return drainPendingMessages(existing)
    }

    private fun applyProcessResult(record: Record, outcome: SecretProcessOutcome): Int {
        var added = 0
        record.stateJson = outcome.stateJson
        if (outcome.fingerprintHex.isNotEmpty()) {
            record.fingerprintHex = outcome.fingerprintHex
        }
        record.lastError = outcome.error.ifEmpty { null }
        for (plain in outcome.messages) {
            if (plain.serviceAction == "set_ttl") {
                record.ttlSeconds = plain.serviceTtlSeconds
            }
            if (plain.serviceAction.isEmpty() &&
                (plain.text.isNotEmpty() || plain.media != null) &&
                record.messages.none { it.randomId == plain.randomId }
            ) {
                added += 1
                record.unreadCount += 1
                if (plain.date.toLong() > record.lastActivityDate) {
                    record.lastActivityDate = plain.date.toLong()
                }
                record.messages += SecretThreadMessage(
                    randomId = plain.randomId,
                    text = plain.text.ifEmpty { plain.media?.caption ?: "" },
                    outgoing = false,
                    date = plain.date.toLong(),
                    ttlSeconds = plain.ttlSeconds,
                    // Self-destruct starts when the thread is opened.
                    expiresAt = 0L,
                    media = plain.media,
                    fileId = plain.fileId,
                    fileAccessHash = plain.fileAccessHash,
                    fileSize = plain.fileSize,
                    fileDcId = plain.fileDcId,
                    fileKeyFingerprint = plain.fileKeyFingerprint,
                )
            }
        }
        return added
    }

    /** Replay messages queued before the chat became active. */
    private suspend fun drainPendingMessages(record: Record): Boolean {
        while (record.status == "active" && record.pendingMessages.isNotEmpty()) {
            val queued = record.pendingMessages.first()
            when (val result = client.processSecretMessage(record.stateJson, queued)) {
                is Outcome.Err -> {
                    record.lastError = result.message
                    persist()
                    return false
                }
                is Outcome.Ok -> {
                    record.pendingMessages.removeAt(0)
                    applyProcessResult(record, result.value)
                    if (!persist()) return false
                    if (!flushPending(record)) return false
                }
            }
        }
        return true
    }

    private suspend fun onMessage(update: MtprotoUpdate.SecretMessageReceived): Boolean {
        val record = records[update.message.chatId]
        if (record == null) {
            // Keep the raw message durable until its chat is known.
            records[update.message.chatId] = Record(
                chatId = update.message.chatId,
                peerUserId = 0,
                peerTitle = "",
                status = "unknown",
                stateJson = "",
                fingerprintHex = "",
                ttlSeconds = 0,
                pendingChat = null,
                lastError = "SECRET_CHAT_FAILED:message_before_accept",
                lastActivityDate = update.message.date.toLong(),
                pendingMessages = mutableListOf(update.message),
            )
            return persist()
        }
        if (record.status == "discarded") return true
        if (record.stateJson.isEmpty() || record.status != "active") {
            if (record.pendingMessages.none { it.randomId == update.message.randomId }) {
                record.pendingMessages += update.message
            }
            record.lastError = "SECRET_CHAT_FAILED:message_before_accept"
            if (update.message.date.toLong() > record.lastActivityDate) {
                record.lastActivityDate = update.message.date.toLong()
            }
            return persist()
        }
        var added = 0
        when (val result = client.processSecretMessage(record.stateJson, update.message)) {
            is Outcome.Err -> {
                record.lastError = result.message
                AppLog.warn("secret-chat", "process failed")
                persist()
                return false
            }
            is Outcome.Ok -> added = applyProcessResult(record, result.value)
        }
        if (!persist()) return false
        if (added > 0 && record.peerUserId > 0) {
            onIncoming?.invoke(record.peerUserId, false)
        }
        return flushPending(record)
    }

    private fun expiry(ttlSeconds: Int, fromEpochSeconds: Long): Long =
        if (ttlSeconds > 0) fromEpochSeconds + ttlSeconds else 0L

    private fun publish() {
        val now = System.currentTimeMillis() / 1000
        mutableThreads.value = records.values
            .sortedBy { it.chatId }
            .map { record ->
                SecretChatThread(
                    chatId = record.chatId,
                    peerUserId = record.peerUserId,
                    peerTitle = record.peerTitle,
                    status = record.status,
                    fingerprintHex = record.fingerprintHex,
                    ttlSeconds = record.ttlSeconds,
                    messages = record.messages.filter { it.expiresAt !in 1..now },
                    lastError = record.lastError,
                    unreadCount = record.unreadCount,
                    lastActivityDate = maxOf(
                        record.lastActivityDate,
                        record.messages.maxOfOrNull { it.date } ?: 0L,
                    ),
                )
            }
    }

    /**
     * Synchronous commit of the encrypted blob. A serialization, encryption,
     * or commit failure leaves the previous blob untouched and returns
     * false; a blob that failed to load is never overwritten.
     */
    private fun save(): Boolean {
        if (loadFailed) return false
        val array = JSONArray()
        for (record in records.values) {
            val messages = JSONArray()
            for (message in record.messages) {
                messages.put(
                    JSONObject()
                        .put("randomId", message.randomId)
                        .put("text", message.text)
                        .put("outgoing", message.outgoing)
                        .put("date", message.date)
                        .put("ttlSeconds", message.ttlSeconds)
                        .put("expiresAt", message.expiresAt)
                        .put("media", message.media?.let { mediaToJson(it) } ?: JSONObject.NULL)
                        .put("fileId", message.fileId)
                        .put("fileAccessHash", message.fileAccessHash)
                        .put("fileSize", message.fileSize)
                        .put("fileDcId", message.fileDcId)
                        .put("fileKeyFingerprint", message.fileKeyFingerprint)
                        .put("localPath", message.localPath),
                )
            }
            val pending = record.pendingChat?.let { chat ->
                JSONObject()
                    .put("id", chat.id)
                    .put("accessHash", chat.accessHash)
                    .put("state", chat.state)
                    .put("adminId", chat.adminId)
                    .put("participantId", chat.participantId)
                    .put("date", chat.date)
                    .put("gAOrB", Base64.getEncoder().encodeToString(chat.gAOrB))
                    .put("keyFingerprint", chat.keyFingerprint)
                    .put("historyDeleted", chat.historyDeleted)
            }
            val pendingMessages = JSONArray()
            for (queued in record.pendingMessages) {
                pendingMessages.put(
                    JSONObject()
                        .put("randomId", queued.randomId)
                        .put("chatId", queued.chatId)
                        .put("date", queued.date)
                        .put("bytes", Base64.getEncoder().encodeToString(queued.bytes))
                        .put("fileId", queued.fileId)
                        .put("fileAccessHash", queued.fileAccessHash)
                        .put("fileSize", queued.fileSize)
                        .put("fileDcId", queued.fileDcId)
                        .put("fileKeyFingerprint", queued.fileKeyFingerprint),
                )
            }
            array.put(
                JSONObject()
                    .put("chatId", record.chatId)
                    .put("peerUserId", record.peerUserId)
                    .put("peerTitle", record.peerTitle)
                    .put("status", record.status)
                    .put("stateJson", record.stateJson)
                    .put("fingerprintHex", record.fingerprintHex)
                    .put("ttlSeconds", record.ttlSeconds)
                    .put("pendingChat", pending ?: JSONObject.NULL)
                    .put("lastError", record.lastError ?: JSONObject.NULL)
                    .put("unreadCount", record.unreadCount)
                    .put("lastActivityDate", record.lastActivityDate)
                    .put("messages", messages)
                    .put("pendingMessages", pendingMessages),
            )
        }
        val root = JSONObject()
            .put("records", array)
            .put(
                "preparing",
                preparing?.let { current ->
                    JSONObject()
                        .put("peerUserId", current.peerUserId)
                        .put("peerTitle", current.peerTitle)
                        .put("stateJson", current.stateJson)
                        .put("lastError", current.lastError ?: JSONObject.NULL)
                } ?: JSONObject.NULL,
            )
        return try {
            storage.save(root.toString())
        } catch (_: Exception) {
            AppLog.warn("secret-chat", "stored threads encryption failed")
            false
        }
    }

    private fun load() {
        val decrypted = try {
            storage.load()
        } catch (_: Exception) {
            loadFailed = true
            AppLog.warn("secret-chat", "stored threads unreadable")
            return
        } ?: return
        runCatching {
            val array = if (decrypted.trimStart().startsWith("{")) {
                val root = JSONObject(decrypted)
                preparing = root.optJSONObject("preparing")?.let { current ->
                    Preparing(
                        peerUserId = current.optLong("peerUserId"),
                        peerTitle = current.optString("peerTitle"),
                        stateJson = current.optString("stateJson"),
                        lastError = current.optString("lastError").ifEmpty { null },
                    )
                }
                root.optJSONArray("records") ?: JSONArray()
            } else {
                JSONArray(decrypted)
            }
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)
                val messages = mutableListOf<SecretThreadMessage>()
                val storedMessages = item.optJSONArray("messages") ?: JSONArray()
                for (messageIndex in 0 until storedMessages.length()) {
                    val message = storedMessages.getJSONObject(messageIndex)
                    messages += SecretThreadMessage(
                        randomId = message.optLong("randomId"),
                        text = message.optString("text"),
                        outgoing = message.optBoolean("outgoing"),
                        date = message.optLong("date"),
                        ttlSeconds = message.optInt("ttlSeconds"),
                        expiresAt = message.optLong("expiresAt"),
                        media = message.optJSONObject("media")?.let { mediaFromJson(it) },
                        fileId = message.optLong("fileId"),
                        fileAccessHash = message.optLong("fileAccessHash"),
                        fileSize = message.optLong("fileSize"),
                        fileDcId = message.optInt("fileDcId"),
                        fileKeyFingerprint = message.optInt("fileKeyFingerprint"),
                        localPath = message.optString("localPath"),
                    )
                }
                val pending = item.optJSONObject("pendingChat")?.let { chat ->
                    SecretChatInfo(
                        id = chat.optInt("id"),
                        accessHash = chat.optLong("accessHash"),
                        state = chat.optString("state"),
                        adminId = chat.optLong("adminId"),
                        participantId = chat.optLong("participantId"),
                        date = chat.optInt("date"),
                        gAOrB = Base64.getDecoder().decode(chat.optString("gAOrB")),
                        keyFingerprint = chat.optLong("keyFingerprint"),
                        historyDeleted = chat.optBoolean("historyDeleted"),
                    )
                }
                val pendingMessages = mutableListOf<SecretIncomingMessage>()
                val storedPending = item.optJSONArray("pendingMessages") ?: JSONArray()
                for (pendingIndex in 0 until storedPending.length()) {
                    val queued = storedPending.getJSONObject(pendingIndex)
                    pendingMessages += SecretIncomingMessage(
                        randomId = queued.optLong("randomId"),
                        chatId = queued.optInt("chatId"),
                        date = queued.optInt("date"),
                        bytes = Base64.getDecoder().decode(queued.optString("bytes")),
                        fileId = queued.optLong("fileId"),
                        fileAccessHash = queued.optLong("fileAccessHash"),
                        fileSize = queued.optLong("fileSize"),
                        fileDcId = queued.optInt("fileDcId"),
                        fileKeyFingerprint = queued.optInt("fileKeyFingerprint"),
                    )
                }
                val record = Record(
                    chatId = item.optInt("chatId"),
                    peerUserId = item.optLong("peerUserId"),
                    peerTitle = item.optString("peerTitle"),
                    status = item.optString("status"),
                    stateJson = item.optString("stateJson"),
                    fingerprintHex = item.optString("fingerprintHex"),
                    ttlSeconds = item.optInt("ttlSeconds"),
                    pendingChat = pending,
                    lastError = item.optString("lastError").ifEmpty { null },
                    unreadCount = if (item.has("unreadCount")) {
                        item.optInt("unreadCount")
                    } else if (item.optString("status") == "requested") {
                        1
                    } else {
                        0
                    },
                    lastActivityDate = item.optLong("lastActivityDate").takeIf { it > 0 }
                        ?: messages.maxOfOrNull { it.date }
                        ?: pending?.date?.toLong()
                        ?: 0L,
                    messages = messages,
                    pendingMessages = pendingMessages,
                )
                records[record.chatId] = record
            }
        }.onFailure {
            loadFailed = true
            records.clear()
            preparing = null
            AppLog.warn("secret-chat", "stored threads unreadable")
        }
    }


    private fun mediaToJson(media: SecretMedia): JSONObject = JSONObject()
        .put("kind", media.kind)
        .put("caption", media.caption)
        .put("mimeType", media.mimeType)
        .put("fileName", media.fileName)
        .put("size", media.size)
        .put("width", media.width)
        .put("height", media.height)
        .put("duration", media.duration)
        .put("thumb", Base64.getEncoder().encodeToString(media.thumb))
        .put("thumbW", media.thumbW)
        .put("thumbH", media.thumbH)
        .put("key", Base64.getEncoder().encodeToString(media.key))
        .put("iv", Base64.getEncoder().encodeToString(media.iv))
        .put("voice", media.voice)
        .put("waveform", Base64.getEncoder().encodeToString(media.waveform))
        .put("title", media.title)
        .put("performer", media.performer)
        .put("alt", media.alt)
        .put("animated", media.animated)
        .put("roundMessage", media.roundMessage)
        .put("stickerSetShortName", media.stickerSetShortName)
        .put("externalId", media.externalId)
        .put("externalAccessHash", media.externalAccessHash)
        .put("externalDcId", media.externalDcId)
        .put("externalDate", media.externalDate)
        .put("lat", media.lat)
        .put("long", media.long)
        .put("phoneNumber", media.phoneNumber)
        .put("firstName", media.firstName)
        .put("lastName", media.lastName)
        .put("userId", media.userId)
        .put("venueTitle", media.venueTitle)
        .put("venueAddress", media.venueAddress)
        .put("venueProvider", media.venueProvider)
        .put("venueId", media.venueId)
        .put("url", media.url)

    private fun mediaFromJson(json: JSONObject): SecretMedia = SecretMedia(
        kind = json.optString("kind"),
        caption = json.optString("caption"),
        mimeType = json.optString("mimeType"),
        fileName = json.optString("fileName"),
        size = json.optLong("size"),
        width = json.optInt("width"),
        height = json.optInt("height"),
        duration = json.optInt("duration"),
        thumb = Base64.getDecoder().decode(json.optString("thumb")),
        thumbW = json.optInt("thumbW"),
        thumbH = json.optInt("thumbH"),
        key = Base64.getDecoder().decode(json.optString("key")),
        iv = Base64.getDecoder().decode(json.optString("iv")),
        voice = json.optBoolean("voice"),
        waveform = Base64.getDecoder().decode(json.optString("waveform")),
        title = json.optString("title"),
        performer = json.optString("performer"),
        alt = json.optString("alt"),
        animated = json.optBoolean("animated"),
        roundMessage = json.optBoolean("roundMessage"),
        stickerSetShortName = json.optString("stickerSetShortName"),
        externalId = json.optLong("externalId"),
        externalAccessHash = json.optLong("externalAccessHash"),
        externalDcId = json.optInt("externalDcId"),
        externalDate = json.optInt("externalDate"),
        lat = json.optDouble("lat"),
        long = json.optDouble("long"),
        phoneNumber = json.optString("phoneNumber"),
        firstName = json.optString("firstName"),
        lastName = json.optString("lastName"),
        userId = json.optLong("userId"),
        venueTitle = json.optString("venueTitle"),
        venueAddress = json.optString("venueAddress"),
        venueProvider = json.optString("venueProvider"),
        venueId = json.optString("venueId"),
        url = json.optString("url"),
    )

    companion object {
        private val instances = mutableMapOf<String, SecretChatManager>()

        /** One manager per account so background and UI never diverge. */
        @Synchronized
        fun obtain(
            context: Context,
            client: MtprotoClient,
            accountKey: String,
        ): SecretChatManager {
            val existing = instances[accountKey]
            if (existing != null) {
                existing.client = client
                return existing
            }
            val created = SecretChatManager(context.applicationContext, client, accountKey)
            instances[accountKey] = created
            return created
        }
    }
}

/** Keystore AES-GCM encrypted blob in per-account preferences. */
private class AndroidSecretChatStorage(
    context: Context,
    accountKey: String,
) : SecretChatStorage {
    private val preferences =
        context.getSharedPreferences("secret_chats_$accountKey", Context.MODE_PRIVATE)

    override fun load(): String? =
        preferences.getString(VALUE_KEY, null)?.let { decrypt(it) }

    override fun save(plaintext: String): Boolean =
        preferences.edit().putString(VALUE_KEY, encrypt(plaintext)).commit()

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance("AES", "AndroidKeyStore").apply {
            init(
                android.security.keystore.KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or
                        android.security.keystore.KeyProperties.PURPOSE_DECRYPT,
                ).setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(
                        android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE,
                    )
                    .build(),
            )
        }.generateKey()
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val payload = cipher.iv + cipher.doFinal(value.toByteArray(StandardCharsets.UTF_8))
        return Base64.getEncoder().encodeToString(payload)
    }

    private fun decrypt(value: String): String {
        val payload = Base64.getDecoder().decode(value)
        require(payload.size > 12)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            key(),
            GCMParameterSpec(128, payload.copyOfRange(0, 12)),
        )
        return String(
            cipher.doFinal(payload.copyOfRange(12, payload.size)),
            StandardCharsets.UTF_8,
        )
    }

    private companion object {
        const val VALUE_KEY = "encrypted_threads"
        const val KEY_ALIAS = "monogram_secret_chats"
    }
}
