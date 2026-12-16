package com.tommasoberlose.anotherwidget.core.weather

import com.tommasoberlose.anotherwidget.global.Constants
import com.tommasoberlose.anotherwidget.helpers.CachedWeatherForecast
import com.tommasoberlose.anotherwidget.helpers.WeatherCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong

/**
 * Coordinates serialized QWeather refreshes across all callers using a single shared [Mutex]
 * and a monotonic [weatherConfigGeneration] counter so stale in-flight responses after location
 * or credential changes are discarded instead of overwriting fresh state.
 */
object WeatherRefreshController {

    val sharedMutex: Mutex = Mutex()

    private val configGeneration = AtomicLong(0L)

    fun currentGeneration(): Long = configGeneration.get()

    /** Call whenever QWeather credentials, location mode/coordinates, or backup restore changes. */
    fun invalidateConfig(): Long = configGeneration.incrementAndGet()

    /**
     * Pure refresh decision (injectable [nowMs] and [distanceMeters] for deterministic JVM tests).
     *
     * K07 fix: manual refreshes always bypass the 3-hour TTL and same-region cache hit so the user
     * gets a fresh forecast on explicit refresh.
     */
    fun shouldFetchFromNetwork(
        forecast: CachedWeatherForecast?,
        latitude: Double,
        longitude: Double,
        nowMs: Long,
        isManualRefresh: Boolean,
        distanceMeters: (CachedWeatherForecast, Double, Double) -> Float = WeatherCache::distanceTo
    ): Boolean {
        if (isManualRefresh) return true
        if (forecast == null) return true
        if (distanceMeters(forecast, latitude, longitude) > Constants.WEATHER_LOCATION_CHANGE_THRESHOLD) return true
        if (!WeatherCache.isFresh(forecast, nowMs)) return true
        if (WeatherCache.selectHour(forecast, nowMs) == null) return true
        return false
    }

    sealed class ExecutionResult<out T> {
        data class Committed<T>(val value: T) : ExecutionResult<T>()
        object StaleDiscarded : ExecutionResult<Nothing>()
    }

    /**
     * Serializes [block] on [mutex], capturing [configGeneration] before work begins and dropping
     * the result if [invalidateConfig] was called while the network request was in flight.
     */
    suspend fun <T> executeSerialized(
        mutex: Mutex = sharedMutex,
        generationProvider: () -> Long = ::currentGeneration,
        block: suspend () -> T,
        onCommit: suspend (T) -> Unit
    ): ExecutionResult<T> {
        return mutex.withLock {
            val capturedGeneration = generationProvider()
            val result = try {
                block()
            } catch (ce: CancellationException) {
                throw ce
            }
            if (generationProvider() != capturedGeneration) {
                ExecutionResult.StaleDiscarded
            } else {
                onCommit(result)
                ExecutionResult.Committed(result)
            }
        }
    }
}
