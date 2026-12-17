package com.tommasoberlose.anotherwidget.ui.widgets.weather

import android.content.Context
import android.text.format.DateFormat
import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import com.tommasoberlose.anotherwidget.R
import com.tommasoberlose.anotherwidget.core.location.LocationDisplayPrecision
import com.tommasoberlose.anotherwidget.core.location.LocationPrivacyStore
import com.tommasoberlose.anotherwidget.core.weather.DailyWeatherCache
import com.tommasoberlose.anotherwidget.global.Preferences
import com.tommasoberlose.anotherwidget.helpers.CachedWeatherForecast
import com.tommasoberlose.anotherwidget.helpers.LocationHelper
import com.tommasoberlose.anotherwidget.helpers.WeatherCache
import com.tommasoberlose.anotherwidget.helpers.WeatherHelper
import com.tommasoberlose.anotherwidget.network.repository.QWeatherAuth
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class M3DynamicPalette(
    @param:ColorRes val containerBg: Int,
    @param:ColorRes val innerCardBg: Int,
    @param:ColorRes val primaryText: Int,
    @param:ColorRes val secondaryText: Int,
    @param:ColorRes val accentTint: Int
)

data class M3HourlySlot(
    val timeLabel: String,
    val iconCode: String,
    val tempText: String,
    val precipText: String? = null
)

data class M3WeatherRenderModel(
    val isAvailable: Boolean,
    val isSetupRequired: Boolean,
    val currentTempText: String,
    val iconCode: String,
    val conditionLabel: String,
    val highTempText: String?,
    val lowTempText: String?,
    val locationLabel: String?,
    val upcomingHours: List<M3HourlySlot>,
    val statusHint: String?
)

/**
 * Pure weather condition & formatting mapper + immutable snapshot builder for all three
 * Material 3 Expressive weather widgets.
 */
object M3WeatherSnapshotBuilder {
    private val STREET_SEGMENT_PATTERN = Regex(
        """(?i)(?:\b(?:street|st|road|rd|avenue|ave|boulevard|blvd|lane|ln|drive|dr|way|court|ct|plaza|alley|suite|apt)\b|[路街道巷弄号弄])"""
    )

    fun paletteFor(role: M3ColorRole): M3DynamicPalette = when (role) {
        M3ColorRole.PRIMARY -> M3DynamicPalette(
            containerBg = R.color.m3_weather_primary_container,
            innerCardBg = R.color.m3_weather_surface_container_lowest,
            primaryText = R.color.m3_weather_on_primary_container,
            secondaryText = R.color.m3_weather_on_primary_container,
            accentTint = R.color.m3_weather_primary
        )
        M3ColorRole.SECONDARY -> M3DynamicPalette(
            containerBg = R.color.m3_weather_secondary_container,
            innerCardBg = R.color.m3_weather_surface_container_lowest,
            primaryText = R.color.m3_weather_on_secondary_container,
            secondaryText = R.color.m3_weather_on_secondary_container,
            accentTint = R.color.m3_weather_secondary
        )
        M3ColorRole.SURFACE -> M3DynamicPalette(
            containerBg = R.color.m3_weather_surface_container_high,
            innerCardBg = R.color.m3_weather_surface_container_highest,
            primaryText = R.color.m3_weather_on_surface,
            secondaryText = R.color.m3_weather_on_surface_variant,
            accentTint = R.color.m3_weather_primary
        )
    }

    /** Maps internal icon codes (`01d`..`82n`) to localized string resources. */
    @StringRes
    fun conditionLabelResFor(internalIconCode: String): Int = when (internalIconCode.take(2)) {
        "01" -> if (internalIconCode.endsWith("n")) R.string.m3_weather_cond_clear_night else R.string.m3_weather_cond_clear
        "02" -> R.string.m3_weather_cond_partly_cloudy
        "03" -> R.string.m3_weather_cond_cloudy
        "04" -> R.string.m3_weather_cond_overcast
        "09" -> R.string.m3_weather_cond_showers
        "10" -> R.string.m3_weather_cond_rain
        "11" -> R.string.m3_weather_cond_thunderstorm
        "13" -> R.string.m3_weather_cond_snow
        "50" -> R.string.m3_weather_cond_haze
        "80" -> R.string.m3_weather_cond_windy
        "81" -> R.string.m3_weather_cond_sleet
        "82" -> R.string.m3_weather_cond_fog
        else -> R.string.m3_weather_cond_unknown
    }

    fun formatTemperature(celsius: Double, unit: String): String {
        val converted = if (unit.equals("F", ignoreCase = true)) {
            celsius * 9.0 / 5.0 + 32.0
        } else {
            celsius
        }
        return "${converted.roundToInt()}°"
    }

    fun formatStoredTemp(rawTemp: Float): String = "${rawTemp.roundToInt()}°"

    /**
     * Resolves the location display label according to the independent [displayPrecision] setting
     * (completely decoupled from the Weather API query precision).
     */
    fun resolveDisplayLocationLabel(
        displayPrecision: LocationDisplayPrecision,
        manualAddress: String,
        cityLabel: String,
        approximateLabel: String,
        legacyRegionName: String,
        inMemoryPreciseLabel: String,
        manualLocality: String = "",
        manualAdminArea: String = ""
    ): String? {
        if (manualAddress.isNotBlank()) {
            return shortenManualAddress(
                raw = manualAddress,
                precision = displayPrecision,
                structuredLocality = manualLocality,
                structuredAdminArea = manualAdminArea
            )
        }
        return when (displayPrecision) {
            LocationDisplayPrecision.CITY -> {
                cityLabel.ifBlank { legacyRegionName.substringBefore(" ").trim() }.takeIf { it.isNotBlank() }
            }
            LocationDisplayPrecision.APPROXIMATE -> {
                approximateLabel.ifBlank { legacyRegionName }.ifBlank { cityLabel }.takeIf { it.isNotBlank() }
            }
            LocationDisplayPrecision.PRECISE -> {
                inMemoryPreciseLabel.ifBlank { approximateLabel }.ifBlank { legacyRegionName }.ifBlank { cityLabel }
                    .takeIf { it.isNotBlank() }
            }
        }
    }

    internal fun shortenManualAddress(
        raw: String,
        precision: LocationDisplayPrecision,
        structuredLocality: String = "",
        structuredAdminArea: String = ""
    ): String? {
        val parts = raw.split(",", "，").map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return raw.trim().takeIf { it.isNotBlank() }
        return when (precision) {
            LocationDisplayPrecision.CITY -> {
                val structured = structuredLocality.trim().ifBlank { structuredAdminArea.trim() }
                if (structured.isNotEmpty()) {
                    structured
                } else {
                    // R2-B01: Never expose street-first segments under City precision when structured
                    // locality provenance is absent (e.g. "123 Main Street, Example City, US").
                    val first = parts.first()
                    val looksLikeStreet = first.any { it.isDigit() } ||
                        STREET_SEGMENT_PATTERN.containsMatchIn(first)
                    if (looksLikeStreet) null else first
                }
            }
            LocationDisplayPrecision.APPROXIMATE -> {
                val structured = listOf(structuredLocality.trim(), structuredAdminArea.trim())
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .joinToString(", ")
                if (structured.isNotEmpty()) structured else parts.takeLast(2).joinToString(", ")
            }
            LocationDisplayPrecision.PRECISE -> raw.trim()
        }
    }

    fun build(
        context: Context,
        displayPrecisionOverride: LocationDisplayPrecision? = null,
        nowMs: Long = System.currentTimeMillis()
    ): M3WeatherRenderModel {
        val unit = Preferences.weatherTempUnit.ifBlank { "C" }
        val configured = QWeatherAuth.isConfigured()
        val activeQuery = LocationHelper.resolveStoredQueryLocation(context)
        val rawForecast = WeatherCache.load()

        // R2-I03: Require forecast to match the active location identity before displaying it,
        // preventing City A's weather from ever rendering under City B's label.
        val forecastMatchesActive = rawForecast != null && (
            activeQuery == null ||
                rawForecast.normalizedRegionCacheKey == activeQuery.cacheKey ||
                (rawForecast.normalizedRegionCacheKey.isBlank() &&
                    WeatherCache.isSamePlace(rawForecast, activeQuery.latitude, activeQuery.longitude))
            )
        val forecast = if (forecastMatchesActive) rawForecast else null
        val currentHour = forecast?.let { WeatherCache.selectHour(it, nowMs) }
        val storedIcon = if (configured && (activeQuery == null || forecastMatchesActive)) {
            Preferences.weatherIcon
        } else {
            ""
        }

        val hasData = configured && (currentHour != null || storedIcon.isNotBlank())

        if (!hasData) {
            val hint = when {
                !configured -> context.getString(R.string.m3_weather_setup_required)
                Preferences.weatherProviderLocationError.isNotBlank() ->
                    context.getString(R.string.m3_weather_location_needed)
                else -> context.getString(R.string.m3_weather_tap_to_refresh)
            }
            return M3WeatherRenderModel(
                isAvailable = false,
                isSetupRequired = !configured,
                currentTempText = "--°",
                iconCode = WeatherHelper.UNKNOWN_ICON,
                conditionLabel = hint,
                highTempText = null,
                lowTempText = null,
                locationLabel = null,
                upcomingHours = emptyList(),
                statusHint = hint
            )
        }

        val isDay = Calendar.getInstance().apply { timeInMillis = nowMs }.get(Calendar.HOUR_OF_DAY) in 6..18
        val activeIconCode = currentHour?.let { WeatherHelper.getQWeatherIcon(it.code, isDay) }
            ?: storedIcon

        val currentTempText = if (currentHour != null) {
            formatTemperature(currentHour.temperatureC, unit)
        } else {
            formatStoredTemp(Preferences.weatherTemp)
        }

        val conditionLabel = context.getString(conditionLabelResFor(activeIconCode))

        // Authoritative Daily H/L ONLY from DailyWeatherCache matching today's local date AND
        // the same location identity as the active hourly forecast / stored query location (I07).
        // NEVER mix City A daily H/L with City B hourly temperature or fake H/L from hourly extremes.
        val expectedLocationKey = activeQuery?.cacheKey?.takeIf { it.isNotBlank() }
            ?: forecast?.normalizedRegionCacheKey.orEmpty()
        val dailyCache = DailyWeatherCache.load(context)
        val dailyMatchesLocation = dailyCache != null && (
            expectedLocationKey.isBlank() ||
                dailyCache.regionCacheKey == expectedLocationKey
            )
        val todayDaily = if (dailyMatchesLocation) DailyWeatherCache.selectToday(dailyCache, nowMs) else null
        val highTempText = todayDaily?.let { formatTemperature(it.tempMaxC, unit) }
        val lowTempText = todayDaily?.let { formatTemperature(it.tempMinC, unit) }

        val privacySnap = LocationPrivacyStore.readSnapshot(context)
        val effectivePrecision = displayPrecisionOverride ?: privacySnap.displayPrecision
        val locationLabel = resolveDisplayLocationLabel(
            displayPrecision = effectivePrecision,
            manualAddress = Preferences.customLocationAdd,
            cityLabel = privacySnap.cityLabel,
            approximateLabel = privacySnap.approximateLabel,
            legacyRegionName = Preferences.weatherRegionName,
            inMemoryPreciseLabel = LocationPrivacyStore.getInMemoryPreciseDisplayLabel(),
            manualLocality = privacySnap.manualLocality,
            manualAdminArea = privacySnap.manualAdminArea
        )

        val upcoming = buildUpcomingSlots(context, forecast, unit, nowMs, count = 5)

        return M3WeatherRenderModel(
            isAvailable = true,
            isSetupRequired = false,
            currentTempText = currentTempText,
            iconCode = activeIconCode,
            conditionLabel = conditionLabel,
            highTempText = highTempText,
            lowTempText = lowTempText,
            locationLabel = locationLabel,
            upcomingHours = upcoming,
            statusHint = null
        )
    }

    private fun buildUpcomingSlots(
        context: Context,
        forecast: CachedWeatherForecast?,
        unit: String,
        nowMs: Long,
        count: Int
    ): List<M3HourlySlot> {
        if (forecast == null) return emptyList()
        val hours = WeatherCache.selectUpcomingHours(forecast, nowMs, count)
        val is24h = runCatching { DateFormat.is24HourFormat(context) }.getOrDefault(true)
        val pattern = if (is24h) "HH:00" else "h a"
        val timeFmt = SimpleDateFormat(pattern, Locale.getDefault())
        return hours.map { hour ->
            val cal = Calendar.getInstance().apply { timeInMillis = hour.forecastTime }
            val hourDaytime = cal.get(Calendar.HOUR_OF_DAY) in 6..18
            val precip = hour.precipitationProbability
                ?.takeIf { it >= 0.15 }
                ?.let { "${(it * 100.0).roundToInt()}%" }
            M3HourlySlot(
                timeLabel = timeFmt.format(Date(hour.forecastTime)),
                iconCode = WeatherHelper.getQWeatherIcon(hour.code, hourDaytime),
                tempText = formatTemperature(hour.temperatureC, unit),
                precipText = precip
            )
        }
    }
}
