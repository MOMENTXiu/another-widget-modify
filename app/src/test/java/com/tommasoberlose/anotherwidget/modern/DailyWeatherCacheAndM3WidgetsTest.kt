package com.tommasoberlose.anotherwidget.modern

import com.google.gson.internal.LinkedTreeMap
import com.tommasoberlose.anotherwidget.R
import com.tommasoberlose.anotherwidget.core.location.LocationDisplayPrecision
import com.tommasoberlose.anotherwidget.core.weather.CachedDailyForecast
import com.tommasoberlose.anotherwidget.core.weather.CachedWeatherDay
import com.tommasoberlose.anotherwidget.core.weather.DailyWeatherCache
import com.tommasoberlose.anotherwidget.helpers.CachedWeatherForecast
import com.tommasoberlose.anotherwidget.helpers.CachedWeatherHour
import com.tommasoberlose.anotherwidget.helpers.WeatherCache
import com.tommasoberlose.anotherwidget.ui.widgets.weather.ExpressiveShape
import com.tommasoberlose.anotherwidget.ui.widgets.weather.M3ColorRole
import com.tommasoberlose.anotherwidget.ui.widgets.weather.M3ExpressiveShapeRenderer
import com.tommasoberlose.anotherwidget.ui.widgets.weather.M3WeatherSnapshotBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class DailyWeatherCacheAndM3WidgetsTest {

    private fun utc(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long =
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month - 1, day, hour, minute, 0)
        }.timeInMillis

    @Test
    fun `parses QWeather v1 daily response with local timezone offset and Celsius normalization`() {
        val day1 = LinkedTreeMap<String, Any>().apply {
            put("forecastStartTime", "2026-10-04T00:00:00+08:00")
            put("forecastEndTime", "2026-10-05T00:00:00+08:00")
            put("temperatureMax", LinkedTreeMap<String, Any>().apply { put("value", 28.4); put("unit", "°C") })
            put("temperatureMin", LinkedTreeMap<String, Any>().apply { put("value", 19.2); put("unit", "°C") })
            put("textDay", "Sunny")
        }
        val day2 = LinkedTreeMap<String, Any>().apply {
            put("forecastStartTime", "2026-10-05T00:00:00+08:00")
            put("forecastEndTime", "2026-10-06T00:00:00+08:00")
            put("temperatureMax", LinkedTreeMap<String, Any>().apply { put("value", 77.0); put("unit", "°F") })
            put("temperatureMin", LinkedTreeMap<String, Any>().apply { put("value", 59.0); put("unit", "°F") })
        }
        val body = hashMapOf<String, Any>("days" to listOf(day1, day2))

        val parsed = DailyWeatherCache.parseResponse(
            body = body,
            regionCacheKey = "private:hex:private:f0:q1:r2",
            fetchedAt = utc(2026, 10, 4, 2, 0)
        )
        assertNotNull(parsed)
        assertEquals(2, parsed!!.days.size)
        assertEquals(8L * 3600_000L, parsed.timezoneOffsetMillis)
        assertEquals("2026-10-04", parsed.days[0].localDate)
        assertEquals(28.4, parsed.days[0].tempMaxC, 0.01)
        assertEquals(19.2, parsed.days[0].tempMinC, 0.01)
        // 77F = 25C, 59F = 15C
        assertEquals(25.0, parsed.days[1].tempMaxC, 0.01)
        assertEquals(15.0, parsed.days[1].tempMinC, 0.01)
    }

    @Test
    fun `daily cache enforces 6h TTL, region key isolation, and queried-location midnight rollover`() {
        val offset = 8L * 3600_000L // UTC+8
        val fetchedAt = utc(2026, 10, 4, 14, 0) // 22:00 local Oct 4
        val cache = CachedDailyForecast(
            fetchedAt = fetchedAt,
            regionCacheKey = "private:cellA",
            timezoneOffsetMillis = offset,
            days = listOf(
                CachedWeatherDay(
                    localDate = "2026-10-04",
                    forecastStartTime = utc(2026, 10, 3, 16, 0),
                    forecastEndTime = utc(2026, 10, 4, 16, 0),
                    tempMaxC = 27.0,
                    tempMinC = 18.0
                )
            )
        )

        // 1 hour later (23:00 local Oct 4): fresh for same region.
        assertTrue(DailyWeatherCache.isFresh(cache, "private:cellA", utc(2026, 10, 4, 15, 0)))

        // Different region / privacy level: not fresh.
        assertFalse(DailyWeatherCache.isFresh(cache, "strict:cellB", utc(2026, 10, 4, 15, 0)))

        // 3 hours later (01:00 local Oct 5): crossed local midnight and Oct 5 is absent -> invalid & selectToday null!
        assertFalse(DailyWeatherCache.isFresh(cache, "private:cellA", utc(2026, 10, 4, 17, 0)))
        assertNull(DailyWeatherCache.selectToday(cache, utc(2026, 10, 4, 17, 0)))

        // After 6h TTL on same local day: not fresh, but selectToday still returns today's entry for failure degradation!
        val morningCache = cache.copy(fetchedAt = utc(2026, 10, 4, 0, 0)) // 08:00 local Oct 4
        val sevenHoursLater = utc(2026, 10, 4, 7, 0) // 15:00 local Oct 4
        assertFalse(DailyWeatherCache.isFresh(morningCache, "private:cellA", sevenHoursLater))
        assertEquals(27.0, DailyWeatherCache.selectToday(morningCache, sevenHoursLater)!!.tempMaxC, 0.01)
    }

    @Test
    fun `selectUpcomingHours returns next 4 to 5 hourly slots strictly after current hour`() {
        val base = utc(2026, 10, 4, 4, 0)
        val hours = (0..7).map { i ->
            CachedWeatherHour(base + i * 3600_000L, "100", 20.0 + i)
        }
        val forecast = CachedWeatherForecast(base, 39.9, 116.4, hours, "private:c1")

        val upcoming = WeatherCache.selectUpcomingHours(forecast, base + 20 * 60_000L, count = 5)
        assertEquals(5, upcoming.size)
        assertEquals(base + 1 * 3600_000L, upcoming.first().forecastTime)
        assertEquals(base + 5 * 3600_000L, upcoming.last().forecastTime)
    }

    @Test
    fun `independent display precision resolves city approximate and detailed labels cleanly`() {
        assertEquals(
            "Guangzhou",
            M3WeatherSnapshotBuilder.resolveDisplayLocationLabel(
                displayPrecision = LocationDisplayPrecision.CITY,
                manualAddress = "",
                cityLabel = "Guangzhou",
                approximateLabel = "Guangzhou Tianhe",
                legacyRegionName = "Guangzhou Tianhe",
                inMemoryPreciseLabel = "Zhujiang New Town"
            )
        )
        assertEquals(
            "Guangzhou Tianhe",
            M3WeatherSnapshotBuilder.resolveDisplayLocationLabel(
                displayPrecision = LocationDisplayPrecision.APPROXIMATE,
                manualAddress = "",
                cityLabel = "Guangzhou",
                approximateLabel = "Guangzhou Tianhe",
                legacyRegionName = "Guangzhou Tianhe",
                inMemoryPreciseLabel = "Zhujiang New Town"
            )
        )
        assertEquals(
            "San Francisco",
            M3WeatherSnapshotBuilder.resolveDisplayLocationLabel(
                displayPrecision = LocationDisplayPrecision.CITY,
                manualAddress = "San Francisco, CA, USA",
                cityLabel = "",
                approximateLabel = "",
                legacyRegionName = "",
                inMemoryPreciseLabel = ""
            )
        )
    }

    @Test
    fun `M3 condition mapping, temperature formatting, color roles, and expressive polygons are valid`() {
        assertEquals("25°", M3WeatherSnapshotBuilder.formatTemperature(25.2, "C"))
        assertEquals("77°", M3WeatherSnapshotBuilder.formatTemperature(25.0, "F"))
        assertEquals(R.string.m3_weather_cond_clear, M3WeatherSnapshotBuilder.conditionLabelResFor("01d"))
        assertEquals(R.string.m3_weather_cond_clear_night, M3WeatherSnapshotBuilder.conditionLabelResFor("01n"))
        assertEquals(R.string.m3_weather_cond_thunderstorm, M3WeatherSnapshotBuilder.conditionLabelResFor("11d"))

        M3ColorRole.entries.forEach { role ->
            val palette = M3WeatherSnapshotBuilder.paletteFor(role)
            assertTrue(palette.containerBg != 0)
            assertTrue(palette.primaryText != 0)
        }

        ExpressiveShape.entries.forEach { shape ->
            val polygon = M3ExpressiveShapeRenderer.buildPolygon(shape)
            assertTrue("Polygon for $shape must have cubics", polygon.cubics.isNotEmpty())
        }
    }
}
