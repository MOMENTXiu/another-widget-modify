package com.tommasoberlose.anotherwidget.core.weather

import android.content.Context
import com.tommasoberlose.anotherwidget.core.state.SettingsRepository
import com.tommasoberlose.anotherwidget.global.Constants
import com.tommasoberlose.anotherwidget.helpers.CachedWeatherForecast
import com.tommasoberlose.anotherwidget.helpers.WeatherCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Coordinates serialized QWeather refreshes across all callers using a single shared [Mutex]
 * and delegates generation tracking directly to [SettingsRepository]'s single authoritative
 * `weatherConfigGeneration` counter (zero duplicate counters).
 */
object WeatherRefreshController {

    val sharedMutex: Mutex = Mutex()

    fun currentGeneration(@Suppress("UNUSED_PARAMETER") context: Context? = null): Long =
        SettingsRepository.currentGeneration()

    /** Call whenever QWeather credentials, location mode/coordinates, or backup restore changes. */
    fun invalidateConfig(@Suppress("UNUSED_PARAMETER") context: Context? = null): Long =
        SettingsRepository.bumpGeneration()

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
        distanceMeters: (CachedWeatherForecast, Double, Double) -> Float = WeatherCache::distanceTo,
        expectedRegionCacheKey: String = ""
    ): Boolean {
        if (isManualRefresh) return true
        if (forecast == null) return true
        if (expectedRegionCacheKey.isNotBlank() &&
            forecast.regionCacheKey.isNotBlank() &&
            forecast.regionCacheKey != expectedRegionCacheKey
        ) {
            return true
        }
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
     * Serializes [block] on [mutex], capturing `weatherConfigGeneration` from [SettingsRepository]
     * before work begins and dropping the result if config changed while the request was in flight.
     */
    suspend fun <T> executeSerialized(
        context: Context? = null,
        mutex: Mutex = sharedMutex,
        generationProvider: () -> Long = { currentGeneration(context) },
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
