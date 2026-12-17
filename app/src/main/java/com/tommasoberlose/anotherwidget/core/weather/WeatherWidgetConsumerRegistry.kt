package com.tommasoberlose.anotherwidget.core.weather

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.tommasoberlose.anotherwidget.global.Preferences
import com.tommasoberlose.anotherwidget.helpers.DebugLog
import com.tommasoberlose.anotherwidget.helpers.DebugLogger
import com.tommasoberlose.anotherwidget.helpers.IntentHelper

/**
 * Coordinates weather widget consumers across the legacy widgets (`MainWidget` / `WideWidget`)
 * and the standalone Material 3 Expressive weather widgets without violating layer boundaries
 * or mutating `Preferences.showWeather`.
 */
object WeatherWidgetConsumerRegistry {

    const val CLASS_EXPRESSIVE =
        "com.tommasoberlose.anotherwidget.ui.widgets.weather.WeatherExpressiveWidget"
    const val CLASS_COMPACT =
        "com.tommasoberlose.anotherwidget.ui.widgets.weather.WeatherCompactWidget"
    const val CLASS_EXTENDED =
        "com.tommasoberlose.anotherwidget.ui.widgets.weather.WeatherExtendedWidget"

    private val M3_WEATHER_PROVIDERS = listOf(
        CLASS_EXPRESSIVE,
        CLASS_COMPACT,
        CLASS_EXTENDED
    )

    private val DAILY_CONSUMER_PROVIDERS = listOf(
        CLASS_COMPACT,
        CLASS_EXTENDED
    )

    fun getM3WeatherWidgetIds(context: Context): Map<String, IntArray> {
        val manager = AppWidgetManager.getInstance(context.applicationContext)
        return M3_WEATHER_PROVIDERS.associateWith { className ->
            runCatching {
                manager.getAppWidgetIds(ComponentName(context.applicationContext, className))
            }.getOrDefault(IntArray(0))
        }
    }

    fun hasActiveM3WeatherWidgets(context: Context): Boolean =
        getM3WeatherWidgetIds(context).values.any { it.isNotEmpty() }

    /**
     * Weather pipeline is active when either the legacy `showWeather` preference is enabled OR
     * at least one standalone Material 3 weather widget is placed on the home screen.
     */
    fun isWeatherActive(context: Context): Boolean =
        Preferences.showWeather || hasActiveM3WeatherWidgets(context)

    /**
     * True when at least one placed widget actually consumes weather data (either a legacy
     * Main/Wide widget with `Preferences.showWeather == true`, or any M3 weather widget) (R2-I10).
     */
    fun hasAnyWeatherConsumer(context: Context): Boolean {
        if (hasActiveM3WeatherWidgets(context)) return true
        if (!Preferences.showWeather) return false
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val hasMain = runCatching {
            manager.getAppWidgetIds(ComponentName(appContext, "com.tommasoberlose.anotherwidget.ui.widgets.MainWidget")).isNotEmpty()
        }.getOrDefault(false)
        val hasWide = runCatching {
            manager.getAppWidgetIds(ComponentName(appContext, "com.tommasoberlose.anotherwidget.ui.widgets.WideWidget")).isNotEmpty()
        }.getOrDefault(false)
        return hasMain || hasWide
    }

    /**
     * Daily API (`weather/v1/daily`) is only requested when an active widget actually consumes
     * daily H/L data (`WeatherCompactWidget` or `WeatherExtendedWidget`).
     */
    fun needsDailyForecast(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context.applicationContext)
        return DAILY_CONSUMER_PROVIDERS.any { className ->
            runCatching {
                manager.getAppWidgetIds(ComponentName(context.applicationContext, className)).isNotEmpty()
            }.getOrDefault(false)
        }
    }

    /**
     * Broadcasts `ACTION_APPWIDGET_UPDATE` to every active standalone M3 weather widget provider.
     */
    fun updateAllM3WeatherWidgets(
        context: Context,
        reason: String = "unspecified",
        flowId: String = DebugLog.newFlowId()
    ) {
        val appContext = context.applicationContext
        val byProvider = getM3WeatherWidgetIds(appContext)
        var total = 0
        byProvider.forEach { (className, ids) ->
            if (ids.isNotEmpty()) {
                total += ids.size
                val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).apply {
                    component = ComponentName(appContext, className)
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    putExtra(IntentHelper.FLOW_ID_EXTRA, flowId)
                }
                appContext.sendBroadcast(intent)
            }
        }
        if (total > 0) {
            DebugLogger.d("M3WeatherWidgets", "update broadcast sent reason=$reason widgets=$total flow=$flowId")
        }
    }
}
