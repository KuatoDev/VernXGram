package id.vern.zetagram.feature.dialog.store

import kotlinx.coroutines.launch
import id.vern.zetagram.core.common.Outcome

/** Load the server-side auto-delete period (`dialog.ttl_period`) for the selector. */
internal fun DialogExecutor.loadAutoDelete() {
    if (snapshot().autoDeleteBusy) return
    emit(Msg.AutoDeleteError(null))
    emit(Msg.AutoDeleteFailedPeriod(null))
    emit(Msg.AutoDeleteBusy(true))
    work.launch {
        when (val result = client.getChatHistoryTtl(chatId)) {
            is Outcome.Ok -> emit(Msg.AutoDeletePeriod(result.value))
            is Outcome.Err -> emit(Msg.AutoDeleteError(result.namedAutoDeleteError()))
        }
        finishAutoDelete()
    }
}

/**
 * `messages.setHistoryTTL`; period 0 turns the timer off. Selecting the
 * period the server already holds is a no-op success, and a server
 * CHAT_NOT_MODIFIED answer is the same success, never an error. A selection
 * made while a load or set is in flight is queued (latest wins) and applied
 * when the in-flight operation finishes, never dropped.
 */
internal fun DialogExecutor.setAutoDelete(periodSeconds: Int) {
    if (periodSeconds < 0) return
    if (snapshot().autoDeleteBusy) {
        emit(Msg.AutoDeleteQueued(periodSeconds))
        return
    }
    if (snapshot().autoDeletePeriod == periodSeconds) {
        emit(Msg.AutoDeleteError(null))
        emit(Msg.AutoDeleteFailedPeriod(null))
        emit(Msg.AutoDeletePeriod(periodSeconds))
        return
    }
    emit(Msg.AutoDeleteError(null))
    emit(Msg.AutoDeleteFailedPeriod(null))
    emit(Msg.AutoDeleteBusy(true))
    work.launch {
        when (val result = client.setChatHistoryTtl(chatId, periodSeconds)) {
            is Outcome.Ok -> emit(Msg.AutoDeletePeriod(periodSeconds))
            is Outcome.Err -> {
                if (result.isChatNotModified()) {
                    emit(Msg.AutoDeletePeriod(periodSeconds))
                } else {
                    emit(Msg.AutoDeleteFailedPeriod(periodSeconds))
                    emit(Msg.AutoDeleteError(result.namedAutoDeleteError()))
                }
            }
        }
        finishAutoDelete()
    }
}

/** Clear busy, then apply the queued selection if it still differs. */
private fun DialogExecutor.finishAutoDelete() {
    emit(Msg.AutoDeleteBusy(false))
    val queued = snapshot().autoDeleteQueuedPeriod ?: return
    emit(Msg.AutoDeleteQueued(null))
    if (queued != snapshot().autoDeletePeriod) {
        setAutoDelete(queued)
    } else {
        emit(Msg.AutoDeleteError(null))
        emit(Msg.AutoDeleteFailedPeriod(null))
    }
}

internal fun Outcome.Err.isChatNotModified(): Boolean =
    telegramError.type.contains("CHAT_NOT_MODIFIED") || message.contains("CHAT_NOT_MODIFIED")

internal fun Outcome.Err.namedAutoDeleteError(): String =
    telegramError.type.ifBlank { message }
