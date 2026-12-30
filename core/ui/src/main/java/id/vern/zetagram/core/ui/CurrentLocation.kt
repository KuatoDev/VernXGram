package id.vern.zetagram.core.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

private fun locationPermitted(context: Context) =
    context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED || context.checkSelfPermission(
        Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED

private fun locationManager(context: Context) =
    context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

private fun locationProviders(manager: LocationManager): List<String> =
    linkedSetOf<String>().apply {
        addAll(manager.getProviders(true))
        add(LocationManager.GPS_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
        add(
            LocationManager.PASSIVE_PROVIDER,
        )
        if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
    }.filter {
        it == LocationManager.PASSIVE_PROVIDER || (Build.VERSION.SDK_INT >= 31 && it == LocationManager.FUSED_PROVIDER) || manager.isProviderEnabled(
            it,
        )
    }

@Suppress("MissingPermission")
fun lastKnownLocation(context: Context): Pair<Double, Double>? {
    if (!locationPermitted(context)) return null
    val manager = locationManager(context) ?: return null
    val providers = try {
        locationProviders(manager)
    } catch (_: SecurityException) {
        return null
    }
    return providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }?.let { it.latitude to it.longitude }
}

/** A device location fix with its reported accuracy radius, when present. */
data class CurrentLocationFix(
    val latitude: Double,
    val longitude: Double,
    /** Horizontal accuracy radius in metres, when the provider reported one. */
    val accuracyRadiusMeters: Int?,
)

@Suppress("MissingPermission")
suspend fun currentLocation(
    context: Context,
    timeoutMs: Long = 8_000,
    allowCached: Boolean = true,
): Pair<Double, Double>? =
    currentLocationFix(context, timeoutMs, allowCached)?.let { it.latitude to it.longitude }

@Suppress("MissingPermission")
suspend fun currentLocationFix(
    context: Context,
    timeoutMs: Long = 8_000,
    allowCached: Boolean = true,
): CurrentLocationFix? = withContext(Dispatchers.IO) {
    if (!locationPermitted(context)) return@withContext null
    val manager = locationManager(context) ?: return@withContext null
    val providers = try {
        locationProviders(manager)
    } catch (_: SecurityException) {
        return@withContext null
    }
    val cached = if (allowCached) {
        providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
    } else {
        null
    }
    val fresh = coroutineScope {
        // First fresh fix wins: a slow or silent provider (passive
        // routinely never answers) must not hold the result until the
        // full timeout once another provider already delivered a fix
        // inside the age bound. Only when no provider delivers a
        // fresh fix do all answers count, as before.
        fun isFresh(location: Location) =
            SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos in 0..30_000_000_000L
        val arrivals = Channel<Location?>(Channel.UNLIMITED)
        val jobs = providers.map { provider ->
            launch {
                arrivals.send(
                    withTimeoutOrNull(timeoutMs) {
                        awaitSingleFix(
                            manager,
                            provider,
                        )
                    },
                )
            }
        }
        var bestFresh: Location? = null
        var bestAny: Location? = null
        var remaining = providers.size
        while (remaining > 0) {
            val location = arrivals.receive()
            remaining--
            if (location != null) {
                if (location.time > (bestAny?.time ?: Long.MIN_VALUE)) bestAny = location
                if (isFresh(location)) {
                    if (location.time > (bestFresh?.time ?: Long.MIN_VALUE)) bestFresh = location
                    break
                }
            }
        }
        jobs.forEach { it.cancel() }
        if (allowCached) bestFresh ?: bestAny else bestFresh
    }
    listOfNotNull(fresh, cached).maxByOrNull { it.time }?.let { location ->
        CurrentLocationFix(
            latitude = location.latitude,
            longitude = location.longitude,
            // Rounded up, never truncated: the radius must cover the
            // reported accuracy, not understate it.
            accuracyRadiusMeters = if (location.hasAccuracy()) {
                kotlin.math.ceil(location.accuracy.toDouble()).toInt()
                    .takeIf { it > 0 }
            } else {
                null
            },
        )
    }
}

@Suppress("MissingPermission")
private suspend fun awaitSingleFix(
    manager: LocationManager,
    provider: String,
): Location? = suspendCancellableCoroutine { continuation ->
    val settled = AtomicBoolean()
    val signal = if (Build.VERSION.SDK_INT >= 30) CancellationSignal() else null
    lateinit var listener: android.location.LocationListener

    fun release() {
        runCatching { manager.removeUpdates(listener) }
        signal?.cancel()
    }

    fun finish(location: Location?) {
        if (settled.compareAndSet(false, true)) {
            release()
            continuation.resumeWith(Result.success(location))
        }
    }
    listener = object : android.location.LocationListener {
        override fun onLocationChanged(location: Location) {
            finish(location)
        }

        override fun onProviderDisabled(provider: String) = Unit

        override fun onProviderEnabled(provider: String) = Unit

        @Suppress("OVERRIDE_DEPRECATION")
        override fun onStatusChanged(
            provider: String?,
            status: Int,
            extras: android.os.Bundle?,
        ) = Unit
    }
    continuation.invokeOnCancellation {
        settled.set(true)
        release()
    }
    try {
        if (continuation.isActive) {
            manager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
            if (Build.VERSION.SDK_INT >= 30 && continuation.isActive && !settled.get()) {
                manager.getCurrentLocation(
                    provider,
                    signal,
                    { it.run() },
                ) { location ->
                    // A null callback only means this provider has no
                    // ready fix yet; settling on it would remove the
                    // updates listener before a real fix can arrive.
                    // The listener or the caller's timeout decides.
                    if (location != null) finish(location)
                }
            }
            if (!continuation.isActive || settled.get()) release()
        }
    } catch (_: Exception) {
        finish(null)
    }
}
