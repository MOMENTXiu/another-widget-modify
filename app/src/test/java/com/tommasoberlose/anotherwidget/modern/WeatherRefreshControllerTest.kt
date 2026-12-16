package com.tommasoberlose.anotherwidget.modern

import com.tommasoberlose.anotherwidget.core.state.SettingsRepository
import com.tommasoberlose.anotherwidget.core.state.SettingsSnapshot
import com.tommasoberlose.anotherwidget.core.state.SettingsStore
import com.tommasoberlose.anotherwidget.core.weather.WeatherRefreshController
import com.tommasoberlose.anotherwidget.global.Constants
import com.tommasoberlose.anotherwidget.helpers.CachedWeatherForecast
import com.tommasoberlose.anotherwidget.helpers.CachedWeatherHour
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class WeatherRefreshControllerTest {

    private val baseNow = 1_700_000_000_000L

    private class FakeSettingsStore : SettingsStore {
        private var snapshot = SettingsSnapshot()
        override fun readSnapshot(): SettingsSnapshot = snapshot
        override fun runTransaction(block: () -> Unit) = block()
        override fun setQWeatherCredentials(
            host: String,
            apiKey: String?,
            clearApiKey: Boolean,
            androidRestriction: Boolean
        ) {
            snapshot = snapshot.copy(
                weatherProviderQWeatherHost = host,
                hasQWeatherApiKey = when {
                    clearApiKey -> false
                    apiKey != null -> apiKey.isNotBlank()
                    else -> snapshot.hasQWeatherApiKey
                },
                weatherProviderQWeatherAndroidRestriction = androidRestriction
            )
        }
        override fun setManualLocation(address: String, lat: String, lon: String) {
            snapshot = snapshot.copy(customLocationAdd = address, customLocationLat = lat, customLocationLon = lon)
        }
        override fun clearManualLocation() {
            snapshot = snapshot.copy(customLocationAdd = "", customLocationLat = "", customLocationLon = "")
        }
        override fun setGlanceProviderOrder(orderCsv: String) {
            snapshot = snapshot.copy(enabledGlanceProviderOrder = orderCsv)
        }
        override fun setDebugMode(enabled: Boolean) {
            snapshot = snapshot.copy(debugMode = enabled)
        }
    }

    @After
    fun tearDown() {
        SettingsRepository.resetGenerationForTest(0L)
    }

    private fun freshForecast(fetchedAt: Long = baseNow - 30 * 60_000L): CachedWeatherForecast =
        CachedWeatherForecast(
            fetchedAt = fetchedAt,
            latitude = 39.92,
            longitude = 116.41,
            hours = listOf(
                CachedWeatherHour(baseNow - 15 * 60_000L, "100", 22.0),
                CachedWeatherHour(baseNow + 45 * 60_000L, "101", 21.0)
            )
        )

    @Test
    fun `same-region manual refresh bypasses fresh cache and forces network fetch`() {
        val shouldFetch = WeatherRefreshController.shouldFetchFromNetwork(
            forecast = freshForecast(),
            latitude = 39.92,
            longitude = 116.41,
            nowMs = baseNow,
            isManualRefresh = true,
            distanceMeters = { _, _, _ -> 0f }
        )

        assertTrue(shouldFetch)
    }

    @Test
    fun `scheduled refresh reuses fresh same-region cache`() {
        val shouldFetch = WeatherRefreshController.shouldFetchFromNetwork(
            forecast = freshForecast(),
            latitude = 39.92,
            longitude = 116.41,
            nowMs = baseNow,
            isManualRefresh = false,
            distanceMeters = { _, _, _ -> 500f }
        )

        assertFalse(shouldFetch)
    }

    @Test
    fun `scheduled refresh fetches when TTL expired or moved beyond 10km`() {
        val expired = freshForecast(fetchedAt = baseNow - Constants.WEATHER_CACHE_TTL - 1_000L)
        assertTrue(
            WeatherRefreshController.shouldFetchFromNetwork(
                forecast = expired,
                latitude = 39.92,
                longitude = 116.41,
                nowMs = baseNow,
                isManualRefresh = false,
                distanceMeters = { _, _, _ -> 0f }
            )
        )

        assertTrue(
            WeatherRefreshController.shouldFetchFromNetwork(
                forecast = freshForecast(),
                latitude = 40.10,
                longitude = 116.41,
                nowMs = baseNow,
                isManualRefresh = false,
                distanceMeters = { _, _, _ -> Constants.WEATHER_LOCATION_CHANGE_THRESHOLD + 1f }
            )
        )
    }

    @Test
    fun `stale in-flight response is discarded via SettingsRepository single generation counter`() = runTest {
        SettingsRepository.resetGenerationForTest(0L)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val settingsRepository = SettingsRepository(FakeSettingsStore(), dispatcher)

        val mutex = Mutex()
        var committed: String? = null

        val result = WeatherRefreshController.executeSerialized(
            mutex = mutex,
            block = {
                // Production mutation on SettingsRepository increments the single authoritative counter.
                settingsRepository.setManualLocation("Shanghai", "31.23", "121.47")
                "stale_payload"
            },
            onCommit = { committed = it }
        )

        assertEquals(1L, WeatherRefreshController.currentGeneration())
        assertEquals(settingsRepository.currentWeatherConfigGeneration(), WeatherRefreshController.currentGeneration())
        assertEquals(WeatherRefreshController.ExecutionResult.StaleDiscarded, result)
        assertEquals(null, committed)
    }

    @Test
    fun `concurrent refreshes serialize via shared mutex without overlapping`() = runTest {
        SettingsRepository.resetGenerationForTest(0L)
        val mutex = Mutex()
        val inFlight = AtomicInteger(0)
        val maxConcurrent = AtomicInteger(0)
        val gate = CompletableDeferred<Unit>()
        val firstEntered = CompletableDeferred<Unit>()

        val first = async {
            WeatherRefreshController.executeSerialized(
                mutex = mutex,
                block = {
                    val current = inFlight.incrementAndGet()
                    maxConcurrent.updateAndGet { maxOf(it, current) }
                    firstEntered.complete(Unit)
                    gate.await()
                    inFlight.decrementAndGet()
                    "first"
                },
                onCommit = {}
            )
        }

        firstEntered.await()

        val second = async {
            WeatherRefreshController.executeSerialized(
                mutex = mutex,
                block = {
                    val current = inFlight.incrementAndGet()
                    maxConcurrent.updateAndGet { maxOf(it, current) }
                    inFlight.decrementAndGet()
                    "second"
                },
                onCommit = {}
            )
        }

        gate.complete(Unit)
        assertEquals(WeatherRefreshController.ExecutionResult.Committed("first"), first.await())
        assertEquals(WeatherRefreshController.ExecutionResult.Committed("second"), second.await())
        assertEquals(1, maxConcurrent.get())
    }

    @Test(expected = CancellationException::class)
    fun `cancellation exception is propagated rather than swallowed`() = runTest {
        val mutex = Mutex()
        WeatherRefreshController.executeSerialized<String>(
            mutex = mutex,
            generationProvider = { 1L },
            block = { throw CancellationException("cancelled") },
            onCommit = {}
        )
    }
}
