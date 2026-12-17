package com.tommasoberlose.anotherwidget.modern

import com.tommasoberlose.anotherwidget.core.location.LocationDisplayPrecision
import com.tommasoberlose.anotherwidget.core.location.LocationPrivacyEngine
import com.tommasoberlose.anotherwidget.core.location.LocationPrivacyStore
import com.tommasoberlose.anotherwidget.core.weather.CachedDailyForecast
import com.tommasoberlose.anotherwidget.core.weather.CachedWeatherDay
import com.tommasoberlose.anotherwidget.core.weather.DailyWeatherCache
import com.tommasoberlose.anotherwidget.helpers.DebugLog
import com.tommasoberlose.anotherwidget.ui.widgets.battery.BatteryWidgetPrefs
import com.tommasoberlose.anotherwidget.ui.widgets.weather.M3WeatherSnapshotBuilder
import com.tommasoberlose.anotherwidget.ui.widgets.weather.M3WeatherWidgetPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReviewV240Round2Test {

    @Test
    fun cityDisplayPrecisionNeverExposesStreetAddress() {
        // R2-B01: Unstructured street address under CITY precision must be suppressed (null),
        // while structured locality is displayed cleanly.
        val unstructured = M3WeatherSnapshotBuilder.shortenManualAddress(
            raw = "123 Main Street, Example City, US",
            precision = LocationDisplayPrecision.CITY
        )
        assertNull(unstructured)

        val structured = M3WeatherSnapshotBuilder.shortenManualAddress(
            raw = "123 Main Street, Example City, US",
            precision = LocationDisplayPrecision.CITY,
            structuredLocality = "Example City",
            structuredAdminArea = "California"
        )
        assertEquals("Example City", structured)

        val singleCity = M3WeatherSnapshotBuilder.shortenManualAddress(
            raw = "Tokyo",
            precision = LocationDisplayPrecision.CITY
        )
        assertEquals("Tokyo", singleCity)
    }

    @Test
    fun safeLogSummaryAndRedactNeverLeakAddressOrCoordinates() {
        // R2-B02: safeLogSummary() must not include cellId or raw street address.
        val manual = LocationPrivacyEngine.manualLocation(39.9042, 116.4074, "123 Main Street, Example City")
        val summary = manual.safeLogSummary()
        assertFalse(summary.contains("Main Street", ignoreCase = true))
        assertFalse(summary.contains("cell="))
        assertFalse(summary.contains("39.9"))
        assertFalse(summary.contains("116.4"))

        // DebugLog.redact() must scrub coordinate URL paths & location= query values.
        val rawLine = "GET https://api.qweather.com/weather/v1/hourly/39.90/116.41?location=116.41,39.90&key=1234567890"
        val redacted = DebugLog.redact(rawLine, emptyList())
        assertFalse(redacted.contains("39.90"))
        assertFalse(redacted.contains("116.41"))
        assertFalse(redacted.contains("1234567890"))
    }

    @Test
    fun nonLatinManualLocationsHaveDistinctCoordinateBasedCacheKeys() {
        // R2-I07: Non-Latin city names at different coordinates must never collide.
        val athens = LocationPrivacyEngine.manualLocation(37.9838, 23.7275, "Αθήνα")
        val sochi = LocationPrivacyEngine.manualLocation(43.6028, 39.7342, "Сочиа")
        assertNotEquals(athens.cacheKey, sochi.cacheKey)
        assertFalse(athens.cacheKey.contains("Αθήνα"))
        assertFalse(sochi.cacheKey.contains("Сочиа"))
    }

    @Test
    fun backupXmlExcludesEverySensitivePrefsStoreFilename() {
        // R2-I11: Exact sharedpref store filenames must match backup_rules.xml & data_extraction_rules.xml.
        val expectedExclusions = listOf(
            "Preferences.xml",
            "${LocationPrivacyStore.PREFS_NAME}.xml",
            "${DailyWeatherCache.PREFS_NAME}.xml",
            "${M3WeatherWidgetPrefs.PREFS_NAME}.xml",
            "m3_battery_widget_prefs.xml",
            "another_widget_events.db",
            "debug-logs"
        )
        val projectRoot = File(System.getProperty("user.dir") ?: ".")
        val backupRules = File(projectRoot, "src/main/res/xml/backup_rules.xml").readText()
        val dataExtraction = File(projectRoot, "src/main/res/xml/data_extraction_rules.xml").readText()

        expectedExclusions.forEach { entry ->
            assertTrue("backup_rules.xml missing $entry", backupRules.contains("path=\"$entry\""))
            assertTrue("data_extraction_rules.xml missing $entry", dataExtraction.contains("path=\"$entry\""))
        }
    }

    @Test
    fun dailyCacheSelectTodayPrefersIntervalContainingNowOverDstDateDrift() {
        // R2-M01: On spring DST transition, interval [start, end) takes precedence over fixed-offset localDate string.
        val day1Start = 1_700_000_000_000L
        val day1End = day1Start + 23L * 3_600_000L // 23-hour spring-forward day
        val day2Start = day1End
        val day2End = day2Start + 24L * 3_600_000L

        val forecast = CachedDailyForecast(
            fetchedAt = day1Start,
            regionCacheKey = "city:test",
            timezoneOffsetMillis = 0L,
            days = listOf(
                CachedWeatherDay("2026-03-08", day1Start, day1End, 20.0, 10.0),
                CachedWeatherDay("2026-03-09", day2Start, day2End, 25.0, 15.0)
            )
        )
        // Timestamp 30 minutes into day 2's interval
        val selected = DailyWeatherCache.selectToday(forecast, nowMs = day2Start + 1_800_000L)
        assertEquals("2026-03-09", selected?.localDate)
    }
}
