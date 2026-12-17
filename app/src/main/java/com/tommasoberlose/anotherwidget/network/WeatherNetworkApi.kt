package com.tommasoberlose.anotherwidget.network

import android.content.Context
import android.util.Log
import com.chibatching.kotpref.Kotpref
import com.google.gson.internal.LinkedTreeMap
import com.haroldadmin.cnradapter.NetworkResponse
import com.tommasoberlose.anotherwidget.R
import com.tommasoberlose.anotherwidget.core.location.LocationPrivacyEngine
import com.tommasoberlose.anotherwidget.core.location.WeatherQueryLocation
import com.tommasoberlose.anotherwidget.core.weather.DailyWeatherCache
import com.tommasoberlose.anotherwidget.core.weather.WeatherRefreshController
import com.tommasoberlose.anotherwidget.core.weather.WeatherWidgetConsumerRegistry
import com.tommasoberlose.anotherwidget.global.Constants
import com.tommasoberlose.anotherwidget.global.Preferences
import com.tommasoberlose.anotherwidget.helpers.CachedWeatherForecast
import com.tommasoberlose.anotherwidget.helpers.CachedWeatherHour
import com.tommasoberlose.anotherwidget.helpers.DebugLog
import com.tommasoberlose.anotherwidget.helpers.DebugLogger
import com.tommasoberlose.anotherwidget.helpers.LocationChangePolicy
import com.tommasoberlose.anotherwidget.helpers.LocationHelper
import com.tommasoberlose.anotherwidget.helpers.WeatherCache
import com.tommasoberlose.anotherwidget.helpers.WeatherHelper
import com.tommasoberlose.anotherwidget.network.repository.QWeatherAuth
import com.tommasoberlose.anotherwidget.network.repository.QWeatherRepository
import com.tommasoberlose.anotherwidget.ui.fragments.MainFragment
import com.tommasoberlose.anotherwidget.ui.widgets.MainWidget
import java.io.IOException
import org.greenrobot.eventbus.EventBus
import java.io.EOFException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLException
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.withLock

/** Outcome of the "test" button in the QWeather settings. */
data class QWeatherCheck(val success: Boolean, val message: String)

class WeatherNetworkApi(val context: Context) {

    // Uses the shared singleton Mutex in WeatherRefreshController so concurrent callers across
    // different WeatherNetworkApi instances serialize cleanly into a single QWeather request.
    private val refreshMutex get() = WeatherRefreshController.sharedMutex

    /**
     * Advances the widget by one step.
     *
     * The widget moves on every hour, but QWeather is only contacted when the cached hourly forecast
     * is missing, older than the network TTL, or was fetched for another place. A failed request
     * keeps the previous forecast, so a transient failure never blanks the widget.
     */
    suspend fun updateWeather(flowId: String = DebugLog.newFlowId(), reason: String = "weather_ttl") {
        Kotpref.init(context)
        var activeGeneration = WeatherRefreshController.currentGeneration(context)

        try {
            refreshMutex.withLock {
                val capturedGeneration = WeatherRefreshController.currentGeneration(context)
                activeGeneration = capturedGeneration
                val weatherActive = WeatherWidgetConsumerRegistry.isWeatherActive(context)
                val rawLat = Preferences.customLocationLat
                val rawLon = Preferences.customLocationLon

                if (!weatherActive || rawLat == "" || rawLon == "") {
                    DebugLogger.w(
                        "WeatherRepository",
                        "weather update skipped reason=${if (!weatherActive) "weather_disabled" else "missing_coordinates"} flow=$flowId"
                    )
                    Preferences.weatherProviderError = "-"
                    Preferences.weatherProviderLocationError = ""
                    WeatherHelper.removeWeather(context)
                    return
                }

                val queryLocation = LocationHelper.resolveStoredQueryLocation(context)
                if (queryLocation == null) {
                    DebugLogger.w(
                        "WeatherRepository",
                        "weather update skipped reason=bad_coordinates flow=$flowId"
                    )
                    Preferences.weatherProviderError = context.getString(R.string.weather_provider_error_missing_location)
                    return
                }

                if (!QWeatherAuth.isConfigured()) {
                    DebugLogger.w("WeatherRepository", "weather update skipped reason=credentials_missing flow=$flowId")
                    Preferences.weatherProviderError = context.getString(R.string.weather_provider_error_missing_key)
                    Preferences.weatherProviderLocationError = ""
                    WeatherHelper.removeWeather(context)
                    return
                }

                Preferences.weatherProviderError = "-"
                Preferences.weatherProviderLocationError = ""

                var forecast = WeatherCache.load()
                val isManualRefresh = reason == "manual_refresh"
                val effectiveReason = LocationChangePolicy.effectiveReason(reason, forecast == null)
                DebugLogger.d(
                    "WeatherRepository",
                    "weather update reason=$effectiveReason level=${queryLocation.privacyLevel.storageKey} ${describeCache(forecast)} flow=$flowId"
                )

                val refreshedOverNetwork: Boolean
                var networkErrorMessage: String? = null
                if (needsRefresh(forecast, queryLocation, flowId, isManualRefresh)) {
                    val fetchResult = requestForecast(queryLocation, flowId, effectiveReason)

                    if (fetchResult.forecast != null) {
                        val savedHourly = com.tommasoberlose.anotherwidget.core.state.SettingsRepository.withPreferencesLock {
                            if (WeatherRefreshController.currentGeneration(context) != capturedGeneration) {
                                false
                            } else {
                                WeatherCache.save(fetchResult.forecast)
                                true
                            }
                        }
                        if (!savedHourly) {
                            DebugLogger.d(
                                "WeatherRepository",
                                "weather response discarded reason=stale_generation flow=$flowId"
                            )
                            return
                        }
                        forecast = fetchResult.forecast
                        refreshedOverNetwork = true
                    } else {
                        if (WeatherRefreshController.currentGeneration(context) != capturedGeneration) {
                            DebugLogger.d(
                                "WeatherRepository",
                                "weather error discarded reason=stale_generation flow=$flowId"
                            )
                            return
                        }
                        networkErrorMessage = fetchResult.errorMessage
                        DebugLogger.w(
                            "WeatherCache",
                            "refresh failed, keeping the old forecast kept=${forecast != null} " +
                                "cacheAgeMs=${forecast?.let { WeatherCache.ageOf(it) } ?: 0L} flow=$flowId"
                        )
                        refreshedOverNetwork = false
                    }
                } else {
                    refreshedOverNetwork = false
                }

                // Independent Daily Forecast fetch (6h TTL + local-date rollover), requested ONLY
                // when an active widget consumes daily H/L data and sharing the exact same
                // privacy-processed WeatherQueryLocation.
                var dailyUpdated = false
                if (WeatherWidgetConsumerRegistry.needsDailyForecast(context)) {
                    if (WeatherRefreshController.currentGeneration(context) != capturedGeneration) {
                        DebugLogger.d(
                            "WeatherRepository",
                            "daily fetch skipped reason=stale_generation flow=$flowId"
                        )
                        return
                    }
                    val existingDaily = DailyWeatherCache.load(context)
                    val shouldFetchDaily = isManualRefresh ||
                        !DailyWeatherCache.isFresh(existingDaily, queryLocation.cacheKey)
                    if (shouldFetchDaily) {
                        val dailyResult = requestDailyForecast(queryLocation, flowId, effectiveReason)
                        val savedDaily = com.tommasoberlose.anotherwidget.core.state.SettingsRepository.withPreferencesLock {
                            if (WeatherRefreshController.currentGeneration(context) != capturedGeneration) {
                                false
                            } else {
                                if (dailyResult != null) {
                                    DailyWeatherCache.save(context, dailyResult)
                                }
                                true
                            }
                        }
                        if (!savedDaily) {
                            DebugLogger.d(
                                "WeatherRepository",
                                "daily response discarded reason=stale_generation flow=$flowId"
                            )
                            return
                        }
                        if (dailyResult != null) {
                            dailyUpdated = true
                        } else {
                            DebugLogger.w(
                                "DailyWeatherCache",
                                "daily refresh failed; retaining valid same-day cache if present flow=$flowId"
                            )
                        }
                    }
                }

                val usableForecast = forecast?.takeIf { cached ->
                    val regionMatches = cached.normalizedRegionCacheKey.isBlank() ||
                        cached.normalizedRegionCacheKey == queryLocation.cacheKey
                    regionMatches &&
                        WeatherCache.isSamePlace(cached, queryLocation.latitude, queryLocation.longitude) &&
                        (refreshedOverNetwork || WeatherCache.isFresh(cached))
                }
                val hour = usableForecast?.let { WeatherCache.selectHour(it) }

                val committedDisplay = com.tommasoberlose.anotherwidget.core.state.SettingsRepository.withPreferencesLock {
                    if (WeatherRefreshController.currentGeneration(context) != capturedGeneration) {
                        false
                    } else if (hour != null) {
                        display(hour, flowId, preserveError = networkErrorMessage)
                        true
                    } else {
                        if (!networkErrorMessage.isNullOrBlank()) {
                            Preferences.weatherProviderError = networkErrorMessage
                            Preferences.weatherProviderLocationError = ""
                        }
                        WeatherHelper.removeWeather(context)
                        true
                    }
                }
                if (!committedDisplay) {
                    DebugLogger.d(
                        "WeatherRepository",
                        "weather display skipped reason=stale_generation flow=$flowId"
                    )
                    return
                }
                if (hour != null) {
                    DebugLogger.d(
                        "WeatherRepository",
                        "hour selected index=${usableForecast.hours.indexOf(hour)} forecastTime=${DebugLog.timestamp(hour.forecastTime)} " +
                            "code=${hour.code} temperature=${hour.temperatureC} cacheAgeMs=${WeatherCache.ageOf(usableForecast)} " +
                            "dailyUpdated=$dailyUpdated flow=$flowId"
                    )
                } else {
                    DebugLogger.w(
                        "WeatherRepository",
                        "no usable cached hour for current location, clearing stale icon flow=$flowId"
                    )
                }

                when {
                    hour == null ->
                        DebugLogger.w("WeatherRepository", "weather flow failed reason=no_usable_forecast requested=$effectiveReason flow=$flowId")
                    else ->
                        DebugLogger.d(
                            "WeatherRepository",
                            "weather flow complete source=${if (refreshedOverNetwork) "network" else "cache"} reason=$effectiveReason flow=$flowId"
                        )
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (ex: Exception) {
            // A malformed response or an unreachable API host must never take the app down.
            DebugLogger.e("WeatherRepository", "weather flow failed reason=exception flow=$flowId", ex)
            if (WeatherRefreshController.currentGeneration(context) == activeGeneration) {
                Preferences.weatherProviderError = context.getString(R.string.weather_provider_error_generic)
                Preferences.weatherProviderLocationError = ""
            }
        } finally {
            EventBus.getDefault().post(MainFragment.UpdateUiMessageEvent())
        }
    }

    /**
     * Checks host/key by making the same request the widget makes. Nothing is stored: the caller
     * passes the values currently typed in the settings screen, which may not be saved yet.
     */
    suspend fun verifyCredentials(host: String, key: String, androidRestriction: Boolean): QWeatherCheck {
        if (key.isBlank()) {
            return QWeatherCheck(false, context.getString(R.string.weather_provider_error_missing_key))
        }

        // Falls back to a reference position so the credentials can be validated before location
        // access is granted; always routes through LocationPrivacyEngine.
        val queryLocation = LocationHelper.resolveStoredQueryLocation(context)
            ?: LocationPrivacyEngine.quantize(REFERENCE_LATITUDE, REFERENCE_LONGITUDE)
        val flowId = DebugLog.newFlowId()

        return try {
            DebugLogger.d("QWeatherApi", "credential check request host=${QWeatherAuth.baseUrl(host)} ${queryLocation.safeLogSummary()} flow=$flowId")
            val repository = QWeatherRepository(context, QWeatherAuth.baseUrl(host), key, androidRestriction)

            when (val response = repository.getWeather(queryLocation)) {
                is NetworkResponse.Success -> {
                    val hours = parseHours(response.body)

                    if (hours.isEmpty()) {
                        DebugLogger.w("QWeatherApi", "credential check failed reason=no_usable_hour flow=$flowId")
                        QWeatherCheck(false, context.getString(R.string.weather_provider_error_generic))
                    } else {
                        val celsius = hours.first().temperatureC.toFloat()
                        val temperature = if (Preferences.weatherTempUnit == "F") celsius * 9f / 5f + 32f else celsius
                        val condition = response.body.firstConditionText()

                        DebugLogger.d("QWeatherApi", "credential check succeeded entries=${hours.size} flow=$flowId")
                        QWeatherCheck(
                            true,
                            context.getString(
                                R.string.qweather_check_ok,
                                String.format(Locale.US, "%.1f°%s", temperature, Preferences.weatherTempUnit),
                                condition ?: hours.first().code,
                                hours.size
                            )
                        )
                    }
                }
                is NetworkResponse.ServerError -> {
                    DebugLogger.w("QWeatherApi", "credential check rejected status=${response.code} flow=$flowId")
                    QWeatherCheck(false, qWeatherErrorMessage(response.code, response.body))
                }
                is NetworkResponse.NetworkError -> {
                    DebugLogger.w("QWeatherApi",
                        "credential check failed type=${response.error.javaClass.simpleName} message=${response.error.message} flow=$flowId")
                    QWeatherCheck(false, connectionErrorMessage(response.error))
                }
                else -> {
                    val cause = (response as? NetworkResponse.UnknownError)?.error
                    DebugLogger.w("QWeatherApi",
                        "credential check failed unexpectedly type=${cause?.javaClass?.simpleName} message=${cause?.message} flow=$flowId")
                    QWeatherCheck(false, unexpectedErrorMessage(cause))
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (ex: Exception) {
            DebugLogger.e("QWeatherApi", "credential check failed reason=exception flow=$flowId", ex)
            QWeatherCheck(false, context.getString(R.string.weather_provider_error_generic))
        }
    }

    /** The human readable condition of the first returned hour, only used by the credentials check. */
    private fun HashMap<String, Any>.firstConditionText(): String? =
        ((this["hours"] as? List<*>)?.firstOrNull() as? LinkedTreeMap<*, *>)
            ?.let { it["condition"] as? LinkedTreeMap<*, *> }
            ?.get("text") as? String

    private fun needsRefresh(
        forecast: CachedWeatherForecast?,
        location: WeatherQueryLocation,
        flowId: String,
        isManualRefresh: Boolean = false
    ): Boolean {
        if (isManualRefresh) {
            DebugLogger.d("WeatherCache", "bypass reason=manual_refresh ${location.safeLogSummary()} flow=$flowId")
            return true
        }
        val shouldFetch = WeatherRefreshController.shouldFetchFromNetwork(
            forecast = forecast,
            latitude = location.latitude,
            longitude = location.longitude,
            nowMs = System.currentTimeMillis(),
            isManualRefresh = false,
            expectedRegionCacheKey = location.cacheKey
        )
        if (!shouldFetch) {
            DebugLogger.d(
                "WeatherCache",
                "hit ageMs=${forecast?.let { WeatherCache.ageOf(it) } ?: 0L} ttlMs=${Constants.WEATHER_CACHE_TTL} " +
                    "${location.safeLogSummary()} entries=${forecast?.hours?.size ?: 0} flow=$flowId"
            )
        } else {
            DebugLogger.d("WeatherCache", "miss_or_expired ${location.safeLogSummary()} flow=$flowId")
        }
        return shouldFetch
    }

    private data class ForecastFetchResult(
        val forecast: CachedWeatherForecast?,
        val errorMessage: String? = null
    )

    private suspend fun requestForecast(
        location: WeatherQueryLocation,
        flowId: String,
        reason: String
    ): ForecastFetchResult {
        val startedAt = System.currentTimeMillis()

        DebugLogger.d(
            "QWeatherApi",
            "request endpoint=hourly host=${QWeatherAuth.baseUrl()} ${location.safeLogSummary()} hours=24 localTime=true reason=$reason flow=$flowId"
        )

        return try {
            when (val response = QWeatherRepository(context).getWeather(location)) {
                is NetworkResponse.Success -> {
                    DebugLogger.d("QWeatherApi",
                        "response status=${response.code} durationMs=${System.currentTimeMillis() - startedAt} flow=$flowId")
                    DebugLogger.d("QWeatherApi", "parse start flow=$flowId")
                    val hours = parseHours(response.body)

                    if (hours.isEmpty()) {
                        DebugLogger.w("QWeatherApi", "parse failed reason=no_usable_entry flow=$flowId")
                        ForecastFetchResult(null, context.getString(R.string.weather_provider_error_generic))
                    } else {
                        DebugLogger.d("QWeatherApi",
                            "parse success entries=${hours.size} firstForecastTime=${DebugLog.timestamp(hours.first().forecastTime)} " +
                                "lastForecastTime=${DebugLog.timestamp(hours.last().forecastTime)} flow=$flowId")
                        ForecastFetchResult(
                            CachedWeatherForecast(
                                fetchedAt = System.currentTimeMillis(),
                                latitude = location.latitude,
                                longitude = location.longitude,
                                hours = hours,
                                regionCacheKey = location.cacheKey
                            )
                        )
                    }
                }
                is NetworkResponse.ServerError -> {
                    DebugLogger.w("QWeatherApi",
                        "request rejected status=${response.code} errorType=${errorTypeOf(response.body)} " +
                            "durationMs=${System.currentTimeMillis() - startedAt} flow=$flowId")
                    ForecastFetchResult(null, qWeatherErrorMessage(response.code, response.body))
                }
                is NetworkResponse.NetworkError -> {
                    DebugLogger.w("QWeatherApi",
                        "request failed type=${response.error.javaClass.simpleName} message=${response.error.message} " +
                            "durationMs=${System.currentTimeMillis() - startedAt} flow=$flowId",
                        response.error)
                    ForecastFetchResult(null, connectionErrorMessage(response.error))
                }
                else -> {
                    val cause = (response as? NetworkResponse.UnknownError)?.error
                    DebugLogger.w("QWeatherApi",
                        "request failed type=${cause?.javaClass?.simpleName} message=${cause?.message} " +
                            "durationMs=${System.currentTimeMillis() - startedAt} flow=$flowId",
                        cause)
                    ForecastFetchResult(null, unexpectedErrorMessage(cause))
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (ex: Exception) {
            DebugLogger.e("QWeatherApi", "request failed reason=exception flow=$flowId", ex)
            ForecastFetchResult(null, context.getString(R.string.weather_provider_error_generic))
        }
    }

    private suspend fun requestDailyForecast(
        location: WeatherQueryLocation,
        flowId: String,
        reason: String
    ) = try {
        val startedAt = System.currentTimeMillis()
        DebugLogger.d(
            "QWeatherApi",
            "request endpoint=daily host=${QWeatherAuth.baseUrl()} ${location.safeLogSummary()} days=3 localTime=true reason=$reason flow=$flowId"
        )
        when (val response = QWeatherRepository(context).getDailyWeather(location, days = 3)) {
            is NetworkResponse.Success -> {
                val parsed = DailyWeatherCache.parseResponse(
                    body = response.body,
                    regionCacheKey = location.cacheKey,
                    fetchedAt = System.currentTimeMillis()
                )
                DebugLogger.d(
                    "QWeatherApi",
                    "daily response status=${response.code} entries=${parsed?.days?.size ?: 0} " +
                        "durationMs=${System.currentTimeMillis() - startedAt} flow=$flowId"
                )
                parsed
            }
            is NetworkResponse.ServerError -> {
                DebugLogger.w("QWeatherApi", "daily request rejected status=${response.code} flow=$flowId")
                null
            }
            is NetworkResponse.NetworkError -> {
                DebugLogger.w("QWeatherApi", "daily request failed type=${response.error.javaClass.simpleName} flow=$flowId")
                null
            }
            else -> {
                DebugLogger.w("QWeatherApi", "daily request failed type=unknown flow=$flowId")
                null
            }
        }
    } catch (ce: CancellationException) {
        throw ce
    } catch (ex: Exception) {
        DebugLogger.e("QWeatherApi", "daily request failed reason=exception flow=$flowId", ex)
        null
    }

    /**
     * Reads the hourly payload, shaped like
     * {"hours":[{"forecastTime":"2026-10-04T12:00+08:00",
     *            "condition":{"code":"101","text":"Cloudy"},
     *            "temperature":{"value":29.7,"unit":"°C"},
     *            "feelsLike":{"value":31.0,"unit":"°C"},
     *            "humidity":0.65,
     *            "precipitation":{"probability":0.2}}]}.
     */
    private fun parseHours(body: HashMap<String, Any>): List<CachedWeatherHour> {
        val rawHours = body["hours"] as? List<*> ?: return emptyList()

        return rawHours.mapNotNull { entry ->
            val hour = entry as? LinkedTreeMap<*, *> ?: return@mapNotNull null
            val forecastTime = WeatherCache.parseForecastTime(hour["forecastTime"] as? String) ?: return@mapNotNull null
            val temperature = qWeatherCelsius(hour["temperature"] as? LinkedTreeMap<*, *>) ?: return@mapNotNull null
            val condition = hour["condition"] as? LinkedTreeMap<*, *>
            val code = (condition?.get("code") as? String).orEmpty()
            val conditionText = (condition?.get("text") as? String)?.trim()?.takeIf { it.isNotEmpty() }
            val feelsLike = qWeatherCelsius(hour["feelsLike"] as? LinkedTreeMap<*, *>)?.toDouble()
            val humidity = qWeatherTemperature(hour["humidity"])?.toDouble()
            val precipProb = ((hour["precipitation"] as? LinkedTreeMap<*, *>)?.get("probability"))
                ?.let { qWeatherTemperature(it)?.toDouble() }

            if (code.isBlank()) return@mapNotNull null

            CachedWeatherHour(
                forecastTime = forecastTime,
                code = code,
                temperatureC = temperature.toDouble(),
                conditionText = conditionText,
                feelsLikeC = feelsLike,
                humidity = humidity,
                precipitationProbability = precipProb
            )
        }.sortedBy { it.forecastTime }
    }

    private fun display(hour: CachedWeatherHour, flowId: String, preserveError: String? = null) {
        // The cache holds Celsius; the user preference decides what is displayed.
        val celsius = hour.temperatureC.toFloat()

        Preferences.weatherForecastTime = hour.forecastTime
        Preferences.weatherTemp = if (Preferences.weatherTempUnit == "F") celsius * 9f / 5f + 32f else celsius
        Preferences.weatherIcon = WeatherHelper.getQWeatherIcon(hour.code, isDaytimeNow())
        Preferences.weatherRealTempUnit = Preferences.weatherTempUnit
        Preferences.weatherProviderError = preserveError ?: ""
        Preferences.weatherProviderLocationError = ""

        DebugLogger.d("WeatherRepository",
            "display forecastTime=${SimpleDateFormat("MM-dd HH:mm", Locale.US).format(Date(hour.forecastTime))} " +
                "code=${hour.code} temp=${hour.temperatureC}C icon=${Preferences.weatherIcon} flow=$flowId")
        MainWidget.updateWidget(context, "weather_refresh", flowId)
    }

    private fun describeCache(forecast: CachedWeatherForecast?): String {
        if (forecast == null) return "no cached forecast"

        val age = TimeUnit.MINUTES.convert(WeatherCache.ageOf(forecast), TimeUnit.MILLISECONDS)
        return "cached forecast age=${age}m entries=${forecast.hours.size}"
    }

    /** The problem+json error type of a rejected response, safe for the log. */
    private fun errorTypeOf(body: HashMap<String, Any>?): String =
        (body?.get("error") as? LinkedTreeMap<*, *>)?.get("type") as? String ?: "unknown"

    /**
     * A host name that does not resolve used to be reported as a plain connection error, which sent
     * people looking in the wrong place: it is nearly always a typo in the configured API host.
     */
    private fun connectionErrorMessage(error: IOException): String = when (error) {
        is UnknownHostException -> context.getString(R.string.weather_provider_error_host_not_found)
        is SocketTimeoutException -> context.getString(R.string.weather_provider_error_timeout)
        else -> context.getString(R.string.weather_provider_error_connection)
    }

    private fun unexpectedErrorMessage(cause: Throwable?): String =
        if (isTurnedAway(cause)) {
            context.getString(R.string.weather_provider_error_empty_response)
        } else {
            context.getString(R.string.weather_provider_error_generic)
        }

    private fun isDaytimeNow(): Boolean = Calendar.getInstance().get(Calendar.HOUR_OF_DAY) in 6..18

    private fun qWeatherTemperature(value: Any?): Float? = when (value) {
        is Number -> value.toFloat()
        is String -> value.toFloatOrNull()
        else -> null
    }

    /** Reads the {"value": 31.71, "unit": "°C"} shape and normalizes it to Celsius. */
    private fun qWeatherCelsius(temperature: LinkedTreeMap<*, *>?): Float? {
        val value = qWeatherTemperature(temperature?.get("value")) ?: return null
        val unit = (temperature?.get("unit") as? String).orEmpty()

        return if (unit.contains("F", ignoreCase = true)) (value - 32f) * 5f / 9f else value
    }

    /**
     * Rejected requests come back as an HTTP error status with a problem+json body, for example
     * {"error":{"status":403,"type":"...#invalid-host","title":"Invalid Host"}}. The type is used to
     * tell a wrong API host from a wrong key, because both are easy to get wrong while configuring.
     */
    private fun qWeatherErrorMessage(httpCode: Int, body: HashMap<String, Any>?): String {
        val errorType = errorTypeOf(body)

        return when {
            errorType.contains("invalid-host") -> context.getString(R.string.weather_provider_error_invalid_host)
            errorType.contains("security-restriction") -> context.getString(R.string.weather_provider_error_security_restriction)
            errorType.contains("unauthorized") || httpCode == 401 -> context.getString(R.string.weather_provider_error_invalid_key)
            errorType.contains("too-many-requests") || errorType.contains("over-monthly-limit") || httpCode == 429 -> context.getString(R.string.weather_provider_error_rate_limit)
            errorType.contains("no-credit") || errorType.contains("overdue") -> context.getString(R.string.weather_provider_error_quota_exceeded)
            errorType.contains("no-such-location") || errorType.contains("data-not-available") -> context.getString(R.string.weather_provider_error_wrong_location)
            httpCode == 403 -> context.getString(R.string.weather_provider_error_forbidden)
            else -> context.getString(R.string.weather_provider_error_generic)
        }
    }

    companion object {
        // Only used by the credentials check when no position is known yet.
        private const val REFERENCE_LATITUDE = 39.92
        private const val REFERENCE_LONGITUDE = 116.41

        /**
         * An empty error body means the request was turned away before QWeather's JSON layer
         * answered, which in practice means the configured API host is not the one assigned to the
         * account. A malformed but non-empty body is a different problem and stays generic.
         */
        internal fun isTurnedAway(cause: Throwable?): Boolean = cause is EOFException
    }
}
