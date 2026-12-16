package com.tommasoberlose.anotherwidget

import com.tommasoberlose.anotherwidget.global.Constants
import com.tommasoberlose.anotherwidget.helpers.*
import com.tommasoberlose.anotherwidget.helpers.CalendarHelper.sortEvents
import com.tommasoberlose.anotherwidget.models.Event
import java.io.File
import java.util.TimeZone
import org.junit.Assert.*
import org.junit.Test

class LegacyContractTest {
    private val epoch = 1735689600000L // 2025-01-01 UTC

    @Test fun sameDayTimedBeforeAllDayAcrossYearBoundary() {
        val previous = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            val items = listOf(Event(id = 3, allDay = true, startDate = epoch),
                Event(id = 2, startDate = epoch + 3600000),
                Event(id = 4, startDate = epoch + 86400000),
                Event(id = 1, allDay = true, startDate = epoch - 1))
            assertEquals(listOf(1L, 2L, 3L, 4L), items.sortEvents().map { it.id })
        } finally {
            TimeZone.setDefault(previous)
        }
    }

    @Test fun forecastDriftBoundaryAndUnsortedHours() {
        val a = CachedWeatherHour(epoch, "100", -5.25)
        val b = CachedWeatherHour(epoch + 3600000, "305", 2.0)
        val data = CachedWeatherForecast(epoch, 0.0, 0.0, listOf(b, a))
        assertEquals(a, WeatherCache.selectHour(data, epoch + 3599999))
        assertEquals(b, WeatherCache.selectHour(data, epoch + 3600000))
        assertEquals(b, WeatherCache.selectHour(data, b.forecastTime + 10800000))
        assertNull(WeatherCache.selectHour(data, b.forecastTime + 10800001))
    }

    @Test fun legacyEncodingIsIndependentOfEnumOrder() {
        assertEquals(listOf(0, 1, 2), listOf(Constants.WidgetAlign.LEFT,
            Constants.WidgetAlign.RIGHT, Constants.WidgetAlign.CENTER).map { it.rawValue })
        assertEquals(3600000L, Constants.LOCATION_CHECK_INTERVAL_MS)
        assertEquals(10800000L, Constants.WEATHER_CACHE_TTL)
        assertEquals(21600000L, Constants.LOCATION_CACHE_TTL)
        assertEquals(listOf("PLAYING_SONG", "NEXT_CLOCK_ALARM", "BATTERY_LEVEL_LOW",
            "CUSTOM_INFO", "GOOGLE_FIT_STEPS", "NOTIFICATIONS", "GREETINGS", "EVENTS"),
            Constants.GlanceProviderId.values().map { it.id })
    }

    @Test fun versionOneFixtureIsPartiallyAcceptedWithoutWriting() {
        val doc = (BackupManager.parse(File("../spec/fixtures/v1.json").readText())
            as BackupManager.ParseResult.Ok).document
        val plan = BackupManager.validate(doc)
        assertEquals(setOf("customLocationAdd", "customLocationLat", "customLocationLon",
            "widgetAlign", "showClock", "calendarFilter"), plan.restoredNames.toSet())
        assertTrue(plan.skippedNames.containsAll(listOf("clockTextSize", "customFont", "showWeather")))
        assertEquals(83, plan.skippedNames.size + plan.restoredNames.size)
    }

    @Test fun schemaAcceptsOnlyTheAuditedSetAndBounds() {
        val rows = File("../spec/settings.tsv").readLines().drop(1).map { it.split('\t') }
        val entries = BackupSchema.entries.associateBy { it.name }
        assertEquals(117, rows.size)
        assertEquals(83, BackupSchema.entries.size)
        assertEquals(rows.filter { it[6] != "excluded" }.map { it[1] }.toSet(), entries.keys)
        assertEquals(rows.filter { it[6] == "manual" }.map { it[1] }.toSet(), BackupSchema.MANUAL_COORDINATES)
        rows.forEach { row ->
            val entry = entries[row[1]] ?: return@forEach
            val rule = row[7]
            val valid: List<Any>
            val invalid: List<Any>
            when {
                rule.startsWith("text:") -> {
                    val max = rule.substringAfter(":").toInt()
                    valid = listOf("", "a".repeat(max))
                    invalid = listOf("a".repeat(max + 1), 2)
                }
                rule.startsWith("range:") -> {
                    val (a, b) = rule.substringAfter(":").split("..").map { it.toDouble() }
                    valid = listOf(a, b)
                    invalid = listOf(a - 1, b + 1, "1") + if (row[3] == "int") listOf(0.5) else emptyList()
                }
                rule.startsWith("coord:") -> {
                    val limit = rule.substringAfter(":").toInt()
                    valid = listOf("-$limit", "$limit", "0.01")
                    invalid = listOf("${limit + 1}", "NaN", 1)
                }
                rule == "boolean" -> { valid = listOf(true, false); invalid = listOf("true", 0) }
                rule == "theme" -> { valid = listOf(-1, 0, 1, 2); invalid = listOf(-2, 3, 0.5) }
                rule == "unit" -> { valid = listOf("C", "F"); invalid = listOf("c", "K") }
                rule == "alpha" -> { valid = listOf("00", "af"); invalid = listOf("G0", "0") }
                rule == "color" -> { valid = listOf("#123", "#ABCdef", "#00112233"); invalid = listOf("#1234", "FFFFFF") }
                else -> error(rule)
            }
            valid.forEach { assertNotNull(row[0], entry.accept(it)) }
            invalid.forEach { assertNull(row[0], entry.accept(it)) }
        }
    }
}
