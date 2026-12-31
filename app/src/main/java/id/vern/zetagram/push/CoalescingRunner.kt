package id.vern.zetagram.push

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext

/**
 * Runs [task] in [scope] at most once at a time. Requests that arrive while
 * a run is active join that run instead of queueing another one, so repeated
 * Retry taps share one token fetch. [requestAgain] is for a run that found
 * its inputs stale: exactly one follow-up run is scheduled, however many
 * times it is asked. Cancelling a caller awaiting the returned deferred
 * does not cancel the run, which belongs to [scope], not to the caller.
 */
internal class CoalescingRunner(
    private val scope: CoroutineScope,
    private val task: suspend () -> Unit,
) {
    private var job: Deferred<Unit>? = null
    private var again = false

    fun request(): Deferred<Unit> =
        synchronized(this) {
            job?.takeIf { it.isActive } ?: scope.async { loop() }.also { job = it }
        }

    fun requestAgain() {
        synchronized(this) {
            if (job?.isActive == true) {
                again = true
            } else {
                request()
            }
        }
    }

    private suspend fun loop() {
        val me = currentCoroutineContext()[Job]
        try {
            do {
                synchronized(this) { again = false }
                task()
            } while (synchronized(this) { again })
        } catch (cancelled: CancellationException) {
            synchronized(this) { again = false }
            throw cancelled
        } finally {
            val restart =
                synchronized(this) {
                    if (job === me) job = null
                    val pending = again
                    again = false
                    pending
                }
            if (restart) request()
        }
    }
}
