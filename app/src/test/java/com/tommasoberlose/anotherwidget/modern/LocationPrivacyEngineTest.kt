package com.tommasoberlose.anotherwidget.modern

import com.tommasoberlose.anotherwidget.core.location.LocationPrivacyEngine
import com.tommasoberlose.anotherwidget.core.location.LocationPrivacyLevel
import com.tommasoberlose.anotherwidget.core.weather.WeatherRefreshController
import com.tommasoberlose.anotherwidget.helpers.CachedWeatherForecast
import com.tommasoberlose.anotherwidget.helpers.CachedWeatherHour
import com.tommasoberlose.anotherwidget.helpers.DebugLog
import com.tommasoberlose.anotherwidget.helpers.LocationCandidate
import com.tommasoberlose.anotherwidget.helpers.LocationCandidates
import com.tommasoberlose.anotherwidget.helpers.LocationChangePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationPrivacyEngineTest {

    @Test
    fun `quantization never emits raw mock GPS coordinates for automatic privacy levels`() {
        val mockLat = 37.4219983
        val mockLon = -122.0840575

        val autoLevels = listOf(
            LocationPrivacyLevel.ACCURATE,
            LocationPrivacyLevel.BALANCED,
            LocationPrivacyLevel.PRIVATE,
            LocationPrivacyLevel.STRICT,
            LocationPrivacyLevel.CITY_ONLY
        )

        autoLevels.forEach { level ->
            val q = LocationPrivacyEngine.quantize(mockLat, mockLon, level)
            assertFalse("Raw GPS must not be emitted directly for $level", q.latitude == mockLat && q.longitude == mockLon)
            assertFalse(q.isManual)
            assertEquals(level, q.privacyLevel)
            assertFalse("Safe log summary must not contain raw coords", q.safeLogSummary().contains("37.42"))
            assertFalse("Safe log summary must not contain raw coords", q.safeLogSummary().contains("-122.08"))
        }
    }

    @Test
    fun `repeated refreshes in same region emit identical deterministic coordinates`() {
        val first = LocationPrivacyEngine.quantize(39.9042, 116.4074, LocationPrivacyLevel.PRIVATE)
        repeat(20) {
            val again = LocationPrivacyEngine.quantize(39.9042, 116.4074, LocationPrivacyLevel.PRIVATE)
            assertEquals(first.cellId, again.cellId)
            assertEquals(first.latitude, again.latitude, 0.0)
            assertEquals(first.longitude, again.longitude, 0.0)
        }
    }

    @Test
    fun `global geographic correctness across poles antimeridian high latitudes and cube seams`() {
        val samplePoints = listOf(
            0.0 to 0.0,
            0.0 to 179.999,
            0.0 to -179.999,
            0.0 to 180.0,
            0.0 to -180.0,
            39.9042 to 116.4074,
            37.7749 to -122.4194,
            -33.8688 to 151.2093,
            51.5074 to -0.1278,
            64.1466 to -21.9426,
            78.2232 to 15.6267,
            88.5 to 45.0,
            -88.5 to -135.0,
            90.0 to 0.0,
            -90.0 to 0.0,
            35.2644 to 45.0,
            -35.2644 to -135.0
        )

        val levels = listOf(
            LocationPrivacyLevel.ACCURATE,
            LocationPrivacyLevel.BALANCED,
            LocationPrivacyLevel.PRIVATE,
            LocationPrivacyLevel.STRICT
        )

        for (level in levels) {
            val metrics = LocationPrivacyEngine.metricsFor(level)
            assertTrue(metrics.nominalInradiusMeters >= metrics.targetProtectionRadiusMeters)
            assertTrue(metrics.hysteresisExitMeters > metrics.maxCenterOffsetMeters)
            for ((lat, lon) in samplePoints) {
                val q = LocationPrivacyEngine.quantize(lat, lon, level)
                assertTrue("lat out of range: ${q.latitude}", q.latitude in -90.0..90.0)
                assertTrue("lon out of range: ${q.longitude}", q.longitude in -180.0..180.0)
                val offsetMeters = LocationPrivacyEngine.haversineMeters(lat, lon, q.latitude, q.longitude)
                assertTrue(
                    "Offset $offsetMeters m exceeded bound ${metrics.maxCenterOffsetMeters} m at ($lat,$lon) level=$level",
                    offsetMeters <= metrics.maxCenterOffsetMeters * 1.05
                )
            }
        }
    }

    @Test
    fun `antimeridian adjacent points map to nearby or identical cells without wrap discontinuity`() {
        val east = LocationPrivacyEngine.quantize(10.0, 179.995, LocationPrivacyLevel.PRIVATE)
        val west = LocationPrivacyEngine.quantize(10.0, -179.995, LocationPrivacyLevel.PRIVATE)
        val sepMeters = LocationPrivacyEngine.haversineMeters(
            east.latitude, east.longitude,
            west.latitude, west.longitude
        )
        assertTrue(
            "Antimeridian discontinuity detected: $sepMeters m",
            sepMeters <= LocationPrivacyEngine.metricsFor(LocationPrivacyLevel.PRIVATE).hysteresisExitMeters * 2.0
        )
    }

    @Test
    fun `bounded hysteresis retains cell near boundary and switches beyond finite exit threshold`() {
        val level = LocationPrivacyLevel.PRIVATE
        val metrics = LocationPrivacyEngine.metricsFor(level)
        val start = LocationPrivacyEngine.quantize(31.2304, 121.4737, level)
        val locked = LocationPrivacyEngine.toLockedCell(start)

        // Move ~2 km from locked center (well within hysteresis exit radius): must retain locked cell.
        val nearby = LocationPrivacyEngine.quantize(
            rawLatitude = start.latitude + 0.018,
            rawLongitude = start.longitude,
            level = level,
            previousCell = locked
        )
        assertEquals(locked.cellId, nearby.cellId)

        // Move ~20 km from locked center (strictly beyond bounded hysteresis exit): must switch cell.
        val far = LocationPrivacyEngine.quantize(
            rawLatitude = start.latitude + 0.18,
            rawLongitude = start.longitude,
            level = level,
            previousCell = locked
        )
        assertNotEquals(locked.cellId, far.cellId)
        val actualDrift = LocationPrivacyEngine.haversineMeters(
            start.latitude + 0.18, start.longitude,
            far.latitude, far.longitude
        )
        assertTrue("Switched cell must be bounded: $actualDrift m", actualDrift <= metrics.maxCenterOffsetMeters * 1.05)
    }

    @Test
    fun `switching privacy level isolates cache keys and triggers refresh`() {
        val privateLoc = LocationPrivacyEngine.quantize(23.1291, 113.2644, LocationPrivacyLevel.PRIVATE)
        val strictLoc = LocationPrivacyEngine.quantize(23.1291, 113.2644, LocationPrivacyLevel.STRICT)
        assertNotEquals(privateLoc.cacheKey, strictLoc.cacheKey)

        val now = 1_760_000_000_000L
        val cachedForPrivate = CachedWeatherForecast(
            fetchedAt = now - 5 * 60_000L,
            latitude = privateLoc.latitude,
            longitude = privateLoc.longitude,
            hours = listOf(CachedWeatherHour(now, "100", 25.0)),
            regionCacheKey = privateLoc.cacheKey
        )

        assertFalse(
            WeatherRefreshController.shouldFetchFromNetwork(
                forecast = cachedForPrivate,
                latitude = privateLoc.latitude,
                longitude = privateLoc.longitude,
                nowMs = now,
                isManualRefresh = false,
                distanceMeters = { _, _, _ -> 0f },
                expectedRegionCacheKey = privateLoc.cacheKey
            )
        )
        assertTrue(
            "Changing privacy level must invalidate cache via regionCacheKey",
            WeatherRefreshController.shouldFetchFromNetwork(
                forecast = cachedForPrivate,
                latitude = strictLoc.latitude,
                longitude = strictLoc.longitude,
                nowMs = now,
                isManualRefresh = false,
                distanceMeters = { _, _, _ -> 0f },
                expectedRegionCacheKey = strictLoc.cacheKey
            )
        )
    }

    @Test
    fun `approximate location permission accepts 2-3 km coarse fixes`() {
        val coarseFix = LocationCandidate("fused", 39.9, 116.4, accuracy = 2_800f, ageMs = 60_000L)

        // Fine permission strict contract remains unchanged.
        assertFalse(LocationCandidates.usable(coarseFix, approximatePermissionOnly = false))
        assertFalse(LocationCandidates.freshFixUsable(2_800f, approximatePermissionOnly = false))

        // Approximate-only permission accepts coarse Android fixes cleanly.
        assertTrue(LocationCandidates.usable(coarseFix, approximatePermissionOnly = true))
        assertTrue(LocationCandidates.freshFixUsable(2_800f, approximatePermissionOnly = true))

        val decision = LocationChangePolicy.decide(
            manualLocationEnabled = false,
            manualRefresh = false,
            candidates = listOf(coarseFix),
            approximatePermissionOnly = true
        )
        assertTrue(decision is LocationChangePolicy.Decision.UseLastKnown)
    }

    @Test
    fun `debug log redacts any accidental coordinate key-value pairs`() {
        val line = DebugLog.redact(
            "fix lat=37.4219983 lon=-122.0840575 cachedLat=39.9042 cachedLon=116.4074 cell=hex:private:f0:q1:r2",
            emptyList()
        )
        assertFalse(line.contains("37.4219983"))
        assertFalse(line.contains("-122.0840575"))
        assertFalse(line.contains("39.9042"))
        assertFalse(line.contains("116.4074"))
        assertTrue(line.contains("cell=hex:private:f0:q1:r2"))
    }
}
