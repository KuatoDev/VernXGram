package id.vern.zetagram.root

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.database.OfflineWarmup
import id.vern.zetagram.core.models.GeoPlace
import id.vern.zetagram.LiveLocationService
import id.vern.zetagram.core.models.LiveLocationPhase
import id.vern.zetagram.core.models.MessageId
import java.util.concurrent.ConcurrentHashMap

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class LiveLocationRuntime internal constructor(
    private val scope: CoroutineScope,
    private val cache: OfflineWarmup,
    private val context: android.content.Context? = null,
    private val sample: suspend () -> GeoPlace?,
    private val permitted: () -> Boolean,
    private val edit: suspend (MessageId, GeoPlace?) -> Outcome<Unit>,
) {
    private val roots = ConcurrentHashMap.newKeySet<Any>()
    private val mutex = Mutex()
    private val controllers = MutableStateFlow<LiveLocationSync?>(null)
    private var owner: LiveLocationSync?
        get() = controllers.value
        set(value) {
            controllers.value = value
        }
    val errors = controllers.flatMapLatest {
        it?.errors
            ?: flowOf(emptyMap())
    }
    private val serviceFailure =
        MutableStateFlow<id.vern.zetagram.core.common.telegram.TelegramError?>(null)
    val failure = combine(
        controllers.flatMapLatest { it?.failure ?: flowOf(null) },
        serviceFailure,
    ) { syncFailure, fgsFailure -> fgsFailure ?: syncFailure }
    private var watcherJob: Job? = null
    private var epoch: Long? = null

    internal fun setForeground(root: Any, visible: Boolean) {
        if (visible) roots.add(root) else roots.remove(root)
        scope.launch {
            mutex.withLock {
                val sync = owner
                if (roots.isNotEmpty()) {
                    watcherJob?.cancel()
                    watcherJob = null
                    serviceFailure.value = null
                    sync?.backgroundService = false
                    context?.let { LiveLocationService.stop(it) }
                    sync?.setForeground(true)
                    sync?.start(scope)
                } else if (sync != null && context != null && hasActiveSessions()) {
                    // App not visible but a live location is running: keep
                    // updating from a foreground service instead of pausing.
                    if (startBackgroundService(sync)) {
                        sync.setForeground(false)
                        sync.start(scope)
                        watchBackgroundSessions(sync)
                    } else {
                        sync.setForeground(false)
                        sync.stop()
                    }
                } else {
                    sync?.setForeground(false)
                    sync?.stop()
                }
            }
        }
    }

    private suspend fun hasActiveSessions(): Boolean =
        runCatching {
            cache.observeLiveLocations().first().any {
                it.phase == LiveLocationPhase.ACTIVE
            }
        }.getOrDefault(false)

    /**
     * Starts the FGS. Location permission is checked first; the background
     * flag is set only after the service reports startForeground actually
     * succeeded, and any failure is a named FAILED.
     */
    private suspend fun startBackgroundService(sync: LiveLocationSync): Boolean {
        val ctx = context ?: return false
        if (!permitted()) {
            sync.backgroundService = false
            serviceFailure.value = id.vern.zetagram.core.common.telegram.TelegramError.parse(
                "FAILED: live location foreground service not started: " +
                    "location permission not granted",
            )
            return false
        }
        val started = runCatching { LiveLocationService.start(ctx) }
        if (started.isFailure) {
            sync.backgroundService = false
            serviceFailure.value = id.vern.zetagram.core.common.telegram.TelegramError.parse(
                "FAILED: live location foreground service could not start: " +
                    (started.exceptionOrNull()?.message ?: "unknown error"),
            )
            return false
        }
        var waitedMs = 0L
        while (waitedMs < 5_000L) {
            if (LiveLocationService.running.value) {
                sync.backgroundService = true
                serviceFailure.value = null
                return true
            }
            LiveLocationService.startFailure.value?.let { failure ->
                sync.backgroundService = false
                serviceFailure.value =
                    id.vern.zetagram.core.common.telegram.TelegramError.parse(failure)
                return false
            }
            delay(50)
            waitedMs += 50
        }
        sync.backgroundService = false
        LiveLocationService.stop(ctx)
        serviceFailure.value = id.vern.zetagram.core.common.telegram.TelegramError.parse(
            "FAILED: live location foreground service did not enter foreground state",
        )
        return false
    }

    private fun watchBackgroundSessions(sync: LiveLocationSync) {
        watcherJob?.cancel()
        watcherJob = scope.launch {
            cache.observeLiveLocations().collect { sessions ->
                if (roots.isNotEmpty()) return@collect
                if (sessions.none { it.phase == LiveLocationPhase.ACTIVE }) {
                    mutex.withLock {
                        if (roots.isEmpty() && owner === sync) {
                            sync.backgroundService = false
                            context?.let { LiveLocationService.stop(it) }
                            sync.stop()
                            watcherJob?.cancel()
                            watcherJob = null
                        }
                    }
                }
            }
        }
    }

    internal suspend fun startAuthorized() = mutex.withLock {
        val current = cache.outgoingAccountEpoch()
        if (!cache.outgoingAccountIsCurrent(current)) return@withLock
        if (epoch != current) {
            owner?.stop()
            owner = LiveLocationSync(cache, sample, permitted, edit)
            epoch = current
        }
        owner?.setForeground(roots.isNotEmpty())
        if (roots.isNotEmpty()) {
            owner?.start(scope)
        } else if (context != null && hasActiveSessions()) {
            val sync = owner
            if (sync != null && startBackgroundService(sync)) {
                sync.start(scope)
                watchBackgroundSessions(sync)
            }
        }
    }

    private suspend fun authorizedOwner(expectedEpoch: Long?): LiveLocationSync? = mutex.withLock {
        val current = cache.outgoingAccountEpoch()
        owner?.takeIf {
            epoch == current && (expectedEpoch == null || expectedEpoch == current) && cache.outgoingAccountIsCurrent(
                current
            )
        }
    }

    internal suspend fun resume(id: MessageId, expectedEpoch: Long? = null): Boolean {
        val current = authorizedOwner(expectedEpoch) ?: return false
        return mutex.withLock {
            if (owner !== current || roots.isEmpty() || !current.start(scope)) false else current.resume(
                id
            )
        }
    }

    internal suspend fun requestStop(id: MessageId, expectedEpoch: Long? = null): Boolean =
        authorizedOwner(expectedEpoch)?.requestStop(id) == true

    internal suspend fun stopAuthorized() = mutex.withLock {
        watcherJob?.cancel()
        watcherJob = null
        context?.let { LiveLocationService.stop(it) }
        owner?.backgroundService = false
        owner?.stop()
        owner = null
        epoch = null
    }
}
