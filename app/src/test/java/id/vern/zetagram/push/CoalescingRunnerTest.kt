package id.vern.zetagram.push

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class CoalescingRunnerTest {
    @Test
    fun concurrentRequestsJoinOneRun() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val runs = AtomicInteger(0)
        val gate = CompletableDeferred<Unit>()
        val runner = CoalescingRunner(scope) {
            runs.incrementAndGet()
            gate.await()
        }
        val first = runner.request()
        val second = runner.request()
        val third = runner.request()
        assertTrue(first === second && second === third)
        gate.complete(Unit)
        withTimeout(5_000) { first.await() }
        assertEquals(1, runs.get())
        scope.cancel()
    }

    @Test
    fun requestAgainSchedulesExactlyOneFollowUp() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val runs = AtomicInteger(0)
        val gate = CompletableDeferred<Unit>()
        val runner = CoalescingRunner(scope) {
            if (runs.incrementAndGet() == 1) gate.await()
        }
        val job = runner.request()
        runner.requestAgain()
        runner.requestAgain()
        runner.requestAgain()
        gate.complete(Unit)
        withTimeout(5_000) { job.await() }
        assertEquals(2, runs.get())
        scope.cancel()
    }

    @Test
    fun cancellingTheCallerDoesNotCancelTheRun() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val finished = CompletableDeferred<Unit>()
        val runner = CoalescingRunner(scope) {
            delay(200)
            finished.complete(Unit)
        }
        val waiting = async { runner.request().await() }
        delay(50)
        waiting.cancel()
        withTimeout(5_000) { finished.await() }
        scope.cancel()
    }
}
