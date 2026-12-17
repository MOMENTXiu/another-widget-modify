package com.tommasoberlose.anotherwidget.core.weather

import android.content.Context
import com.google.gson.Gson
import com.google.gson.internal.LinkedTreeMap
import com.tommasoberlose.anotherwidget.helpers.DebugLogger
import com.tommasoberlose.anotherwidget.helpers.WeatherCache
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** One calendar day of QWeather v1 daily forecast. Temperatures are normalized to Celsius. */
data class CachedWeatherDay(
    val localDate: String,
    val forecastStartTime: Long,
    val forecastEndTime: Long,
    val tempMaxC: Double,
    val tempMinC: Double,
    val dayCode: String = "",
    val dayText: String? = null,
    val nightCode: String = "",
    val nightText: String? = null
)

/**
 * Independent 6-hour region-keyed cache for QWeather `weather/v1/daily`.
 *
 * Stored in dedicated `m3_weather_daily_cache.xml` (excluded from Auto Backup) so legacy
 * `Preferences.kt` keeps its exact 117-key contract untouched.
 */
data class CachedDailyForecast(
    val fetchedAt: Long,
    val regionCacheKey: String,
    val timezoneOffsetMillis: Long,
    val days: List<CachedWeatherDay>
)

object DailyWeatherCache {

    const val PREFS_NAME = "m3_weather_daily_cache"
    const val DAILY_CACHE_TTL_MS = 6L * 60 * 60 * 1000L

    private const val KEY_DAILY_JSON = "daily_forecast_json"
    private val OFFSET_PATTERN = Regex("""(?:Z|([+-])(\d{2}):?(\d{2}))$""")
    private val DATE_PREFIX_PATTERN = Regex("""^(\d{4}-\d{2}-\d{2})""")
    private val gson = Gson()
    private val lock = Any()

    fun load(context: Context): CachedDailyForecast? = synchronized(lock) {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_DAILY_JSON, "")
            .orEmpty()
        if (raw.isBlank()) return null
        return try {
            val parsed = gson.fromJson(raw, CachedDailyForecast::class.java)
            if (parsed == null || parsed.days.isEmpty()) null else parsed
        } catch (ex: Exception) {
            DebugLogger.w("DailyWeatherCache", "read failed type=${ex.javaClass.simpleName}")
            null
        }
    }

    fun save(context: Context, forecast: CachedDailyForecast) = synchronized(lock) {
        DebugLogger.d(
            "DailyWeatherCache",
            "write entries=${forecast.days.size} hasRegionKey=${forecast.regionCacheKey.isNotBlank()}"
        )
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DAILY_JSON, gson.toJson(forecast))
            .commit()
    }

    fun clear(context: Context) = synchronized(lock) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_DAILY_JSON)
            .commit()
    }

    /** Formats [nowMs] into `YYYY-MM-DD` using the queried location's fixed UTC offset. */
    fun localDateAt(nowMs: Long, timezoneOffsetMillis: Long): String {
        val shifted = nowMs + timezoneOffsetMillis
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(shifted))
    }

    /**
     * Fresh iff region key matches, age < 6h, AND a forecast entry matching today's local date at
     * the queried location still exists (handles midnight rollover).
     */
    fun isFresh(
        forecast: CachedDailyForecast?,
        expectedRegionCacheKey: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (forecast == null) return false
        if (expectedRegionCacheKey.isNotBlank() && forecast.regionCacheKey != expectedRegionCacheKey) {
            return false
        }
        if (nowMs - forecast.fetchedAt >= DAILY_CACHE_TTL_MS) return false
        return selectToday(forecast, nowMs) != null
    }

    /**
     * Returns today's daily forecast entry matching the queried location's local calendar date
     * (used both on fresh hit and on network-failure graceful degradation).
     * Returns `null` if today's date is not present — callers must NEVER substitute 24h hourly extremes.
     */
    fun selectToday(
        forecast: CachedDailyForecast?,
        nowMs: Long = System.currentTimeMillis()
    ): CachedWeatherDay? {
        if (forecast == null || forecast.days.isEmpty()) return null
        // R2-M01: Prefer exact [start, end) interval match first so spring DST transitions select the right day.
        forecast.days.firstOrNull { day ->
            day.forecastStartTime > 0L &&
                day.forecastEndTime > day.forecastStartTime &&
                nowMs in day.forecastStartTime until day.forecastEndTime
        }?.let { return it }
        val todayLocalDate = localDateAt(nowMs, forecast.timezoneOffsetMillis)
        return forecast.days.firstOrNull { it.localDate == todayLocalDate }
    }

    /**
     * Parses QWeather `weather/v1/daily` response body into [CachedDailyForecast].
     */
    fun parseResponse(
        body: HashMap<String, Any>,
        regionCacheKey: String,
        fetchedAt: Long = System.currentTimeMillis()
    ): CachedDailyForecast? {
        val rawDays = body["days"] as? List<*> ?: return null
        var detectedOffsetMillis: Long? = null

        val parsedDays = rawDays.mapNotNull { entry ->
            val day = entry as? LinkedTreeMap<*, *> ?: return@mapNotNull null
            val rawStart = day["forecastStartTime"] as? String ?: return@mapNotNull null
            val rawEnd = day["forecastEndTime"] as? String
            val startMs = WeatherCache.parseForecastTime(rawStart) ?: return@mapNotNull null
            val endMs = WeatherCache.parseForecastTime(rawEnd) ?: (startMs + 24L * 60 * 60 * 1000L)

            if (detectedOffsetMillis == null) {
                detectedOffsetMillis = parseOffsetMillis(rawStart)
            }

            val localDate = DATE_PREFIX_PATTERN.find(rawStart.trim())?.groupValues?.get(1)
                ?: localDateAt(startMs, detectedOffsetMillis ?: 0L)

            val tempMaxC = parseTemperatureCelsius(day["temperatureMax"]) ?: return@mapNotNull null
            val tempMinC = parseTemperatureCelsius(day["temperatureMin"]) ?: return@mapNotNull null

            val daytime = day["daytime"] as? LinkedTreeMap<*, *>
            val daytimeCond = daytime?.get("condition") as? LinkedTreeMap<*, *>
            val nighttime = day["nighttime"] as? LinkedTreeMap<*, *>
            val nighttimeCond = nighttime?.get("condition") as? LinkedTreeMap<*, *>

            val dayCode = (daytimeCond?.get("code") as? String)
                ?: (day["iconDay"] as? String)
                ?: ""
            val dayText = (daytimeCond?.get("text") as? String)
                ?: (day["textDay"] as? String)
            val nightCode = (nighttimeCond?.get("code") as? String)
                ?: (day["iconNight"] as? String)
                ?: ""
            val nightText = (nighttimeCond?.get("text") as? String)
                ?: (day["textNight"] as? String)

            CachedWeatherDay(
                localDate = localDate,
                forecastStartTime = startMs,
                forecastEndTime = endMs,
                tempMaxC = tempMaxC,
                tempMinC = tempMinC,
                dayCode = dayCode,
                dayText = dayText,
                nightCode = nightCode,
                nightText = nightText
            )
        }.sortedBy { it.forecastStartTime }

        if (parsedDays.isEmpty()) return null
        return CachedDailyForecast(
            fetchedAt = fetchedAt,
            regionCacheKey = regionCacheKey,
            timezoneOffsetMillis = detectedOffsetMillis ?: TimeZone.getDefault().getOffset(fetchedAt).toLong(),
            days = parsedDays
        )
    }

    internal fun parseOffsetMillis(rawIso: String?): Long? {
        val trimmed = rawIso?.trim().orEmpty()
        val match = OFFSET_PATTERN.find(trimmed) ?: return null
        if (match.value == "Z") return 0L
        val sign = if (match.groupValues[1] == "-") -1L else 1L
        val hours = match.groupValues[2].toLongOrNull() ?: 0L
        val minutes = match.groupValues[3].toLongOrNull() ?: 0L
        return sign * (hours * 60L + minutes) * 60_000L
    }

    private fun parseTemperatureCelsius(raw: Any?): Double? {
        return when (raw) {
            is LinkedTreeMap<*, *> -> {
                val value = when (val v = raw["value"]) {
                    is Number -> v.toDouble()
                    is String -> v.toDoubleOrNull()
                    else -> null
                } ?: return null
                val unit = (raw["unit"] as? String).orEmpty()
                if (unit.contains("F", ignoreCase = true)) (value - 32.0) * 5.0 / 9.0 else value
            }
            is Number -> raw.toDouble()
            is String -> raw.toDoubleOrNull()
            else -> null
        }
    }
}
