package org.monogram.secret

import android.content.Context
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
import org.monogram.core.common.AppLog
import org.monogram.core.common.Outcome
import org.monogram.core.common.SecretChatGateway
import org.monogram.core.models.SecretChatInfo
import org.monogram.core.models.SecretChatThread
import org.monogram.core.models.SecretIncomingMessage
import org.monogram.core.models.SecretProcessOutcome
import org.monogram.core.models.SecretSentDate
import org.monogram.core.models.SecretThreadMessage
import org.monogram.network.bridge.MtprotoClient
import org.monogram.network.bridge.MtprotoUpdate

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
) : SecretChatGateway {
    constructor(context: Context, client: MtprotoClient, accountKey: String) : this(
        client,
        AndroidSecretChatStorage(context, accountKey),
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
                    removed = record.messages.removeAll {
                        it.expiresAt in 1..expiredAt
                    } || removed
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
                if (result.value.error.isEmpty()) record.pendingChat = null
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
                    record.pendingChat = null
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
            return Outcome.Ok(Unit)
        }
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
                )
                return persist()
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
            )
            return persist()
        }
        if (existing.stateJson.isEmpty()) {
            when (chat.state) {
                "requested" -> {
                    existing.pendingChat = chat
                    existing.status = "requested"
                    if (existing.peerUserId == 0L) existing.peerUserId = chat.adminId
                }
                "discarded" -> {
                    existing.status = "discarded"
                    existing.pendingChat = null
                    existing.pendingMessages.clear()
                }
                else -> {
                    existing.status = chat.state
                    existing.pendingChat = chat
                    existing.lastError = "SECRET_CHAT_FAILED:handshake_state_missing"
                }
            }
            return persist()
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

    private fun applyProcessResult(record: Record, outcome: SecretProcessOutcome) {
        record.stateJson = outcome.stateJson
        if (outcome.fingerprintHex.isNotEmpty()) {
            record.fingerprintHex = outcome.fingerprintHex
        }
        record.lastError = outcome.error.ifEmpty { null }
        for (plain in outcome.messages) {
            if (plain.serviceAction == "set_ttl") {
                record.ttlSeconds = plain.serviceTtlSeconds
            }
            if (plain.serviceAction.isEmpty() && plain.text.isNotEmpty() &&
                record.messages.none { it.randomId == plain.randomId }
            ) {
                record.messages += SecretThreadMessage(
                    randomId = plain.randomId,
                    text = plain.text,
                    outgoing = false,
                    date = plain.date.toLong(),
                    ttlSeconds = plain.ttlSeconds,
                    // Self-destruct starts when the thread is opened.
                    expiresAt = 0L,
                )
            }
        }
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
            return persist()
        }
        when (val result = client.processSecretMessage(record.stateJson, update.message)) {
            is Outcome.Err -> {
                record.lastError = result.message
                AppLog.warn("secret-chat", "process failed")
                persist()
                return false
            }
            is Outcome.Ok -> applyProcessResult(record, result.value)
        }
        if (!persist()) return false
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
                        .put("expiresAt", message.expiresAt),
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
                        .put("fileId", queued.fileId),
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
