package id.vern.zetagram.feature.dialog.store

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.common.telegram.TelegramError

internal suspend fun <T> retryDialogRead(
    onRetrying: (Boolean) -> Unit,
    embeddedError: (T) -> TelegramError? = { null },
    request: suspend () -> Outcome<T>,
): Outcome<T> {
    var retrying = false
    try {
        for (delayMillis in dialogReadRetryDelays) {
            val result = request()
            currentCoroutineContext().ensureActive()
            val error = when (result) {
                is Outcome.Err -> result.telegramError
                is Outcome.Ok -> embeddedError(result.value)
            }
            if (error == null || !error.isTransientDialogReadFailure()) return result
            if (!retrying) {
                retrying = true
                onRetrying(true)
            }
            delay(delayMillis)
        }
        return request().also { currentCoroutineContext().ensureActive() }
    } finally {
        if (retrying) onRetrying(false)
    }
}

private val dialogReadRetryDelays = listOf(2_000L, 5_000L)

private fun TelegramError.isTransientDialogReadFailure(): Boolean = when (kind) {
    TelegramError.Kind.Network -> true
    TelegramError.Kind.Internal, TelegramError.Kind.Generic ->
        isRetryableServerError || (isRpcError && httpCode == 408)
    else -> false
}
