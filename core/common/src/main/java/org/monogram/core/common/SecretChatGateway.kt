package org.monogram.core.common

import kotlinx.coroutines.flow.StateFlow
import org.monogram.core.models.SecretChatThread

/**
 * App-owned secret chat storage and update processing. Implementations keep
 * key material encrypted at rest and surface named failures, never dummies.
 */
interface SecretChatGateway {
    val threads: StateFlow<List<SecretChatThread>>

    suspend fun create(peerUserId: Long, peerTitle: String): Outcome<Unit>
    suspend fun accept(chatId: Int): Outcome<Unit>
    suspend fun discard(chatId: Int): Outcome<Unit>
    suspend fun sendText(chatId: Int, text: String): Outcome<Unit>
    suspend fun setTtl(chatId: Int, ttlSeconds: Int): Outcome<Unit>

    /** The thread was opened: start self-destruct timers and report read. */
    suspend fun markRead(chatId: Int): Outcome<Unit>
}
