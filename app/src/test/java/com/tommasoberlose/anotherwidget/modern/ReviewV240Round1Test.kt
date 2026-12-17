package com.tommasoberlose.anotherwidget.modern

import com.tommasoberlose.anotherwidget.core.battery.BatteryChargingJobService
import com.tommasoberlose.anotherwidget.core.state.SettingsRepository
import com.tommasoberlose.anotherwidget.core.weather.CachedDailyForecast
import com.tommasoberlose.anotherwidget.core.weather.CachedWeatherDay
import com.tommasoberlose.anotherwidget.core.weather.DailyWeatherCache
import com.tommasoberlose.anotherwidget.core.weather.WeatherRefreshController
import com.tommasoberlose.anotherwidget.helpers.WeatherCache
import com.tommasoberlose.anotherwidget.network.repository.QWeatherRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class ReviewV240Round1Test {

    @Test
    fun legacyV140WeatherCacheJsonWithoutRegionCacheKeyDeserializesWithoutNpe() {
        // B01: Gson skips Kotlin default values when deserializing v140 JSON lacking regionCacheKey.
        val v140Json = """
            {
              "fetchedAt": 1700000000000,
              "latitude": 39.90,
              "longitude": 116.41,
              "hours": [
                {"forecastTime": 1700000000000, "code": "100", "temperatureC": 21.5}
              ]
            }
        """.trimIndent()

        val parsed = WeatherCache.parseJson(v140Json)
        assertNotNull(parsed)
        assertEquals("", parsed!!.normalizedRegionCacheKey)

        // WeatherRefreshController must treat legacy blank key as mismatch against a keyed query (no NPE).
        val shouldFetch = WeatherRefreshController.shouldFetchFromNetwork(
            forecast = parsed,
            latitude = 39.90,
            longitude = 116.41,
            nowMs = 1700000000000L + 60_000L,
            isManualRefresh = false,
            distanceMeters = { _, _, _ -> 0f },
            expectedRegionCacheKey = "city:101010100"
        )
        assertTrue(shouldFetch)
    }

    @Test
    fun qWeatherGeoLookupUsesLonCommaLatOrderAndCoordinateFormat() {
        // B03: GeoAPI requires lon,lat with 2 US decimals; v1 hourly/daily use lat & lon separately.
        assertEquals("116.41,39.90", QWeatherRepository.formatGeoLookupLocation(39.9042, 116.4074))
        assertEquals("39.90", QWeatherRepository.coordinate(39.9042))
        assertEquals("116.41", QWeatherRepository.coordinate(116.4074))
    }

    @Test
    fun batteryChargingJobNeverSchedulesWhileAlreadyCharging() {
        // B04: Job 1107 with setRequiresCharging(false) self-rearms while charging; only schedule when unplugged.
        assertFalse(BatteryChargingJobService.shouldScheduleChargingJob(isCurrentlyCharging = true))
        assertTrue(BatteryChargingJobService.shouldScheduleChargingJob(isCurrentlyCharging = false))
    }

    @Test
    fun dailyCacheFreshnessRejectsMismatchedLocationIdentity() {
        // I07/I08: City A daily forecast must never match City B's regionCacheKey.
        val now = 1700000000000L
        val localDate = DailyWeatherCache.localDateAt(now, 0L)
        val cityADaily = CachedDailyForecast(
            fetchedAt = now - 60_000L,
            regionCacheKey = "city:101010100",
            timezoneOffsetMillis = 0L,
            days = listOf(
                CachedWeatherDay(
                    localDate = localDate,
                    forecastStartTime = now - 3_600_000L,
                    forecastEndTime = now + 20 * 3_600_000L,
                    tempMaxC = 24.0,
                    tempMinC = 14.0
                )
            )
        )
        assertTrue(DailyWeatherCache.isFresh(cityADaily, "city:101010100", now))
        assertFalse(DailyWeatherCache.isFresh(cityADaily, "city:101020100", now))
    }

    @Test
    fun settingsRepositoryWithPreferencesLockSerializesConcurrentWriters() {
        // I06: Process-wide lock prevents overlapping Kotpref bulk writes.
        val activeWriters = AtomicInteger(0)
        val overlapDetected = AtomicInteger(0)
        val threads = 4
        val latch = CountDownLatch(threads)
        val pool = Executors.newFixedThreadPool(threads)
        try {
            repeat(threads) {
                pool.submit {
                    try {
                        repeat(50) {
                            SettingsRepository.withPreferencesLock {
                                if (activeWriters.incrementAndGet() > 1) {
                                    overlapDetected.incrementAndGet()
                                }
                                Thread.yield()
                                activeWriters.decrementAndGet()
                            }
                        }
                    } finally {
                        latch.countDown()
                    }
                }
            }
            latch.await()
        } finally {
            pool.shutdownNow()
        }
        assertEquals(0, overlapDetected.get())
    }
}
