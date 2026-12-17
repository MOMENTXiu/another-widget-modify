package com.tommasoberlose.anotherwidget.receivers

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tommasoberlose.anotherwidget.core.scheduling.WeatherRefreshWorker
import com.tommasoberlose.anotherwidget.core.weather.WeatherWidgetConsumerRegistry
import com.tommasoberlose.anotherwidget.global.Actions
import com.tommasoberlose.anotherwidget.global.Preferences
import com.tommasoberlose.anotherwidget.helpers.DebugLog
import com.tommasoberlose.anotherwidget.helpers.DebugLogger
import java.util.*


class WeatherReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        DebugLogger.d("WeatherReceiver", "onReceive action=${intent.action}")

        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_LOCALE_CHANGED,
            Intent.ACTION_TIME_CHANGED -> {
                DebugLogger.d("WeatherReceiver", "rescheduling weather updates after ${intent.action}")
                setUpdates(context)
            }

            Actions.ACTION_WEATHER_UPDATE -> {
                val flowId = DebugLog.newFlowId()
                DebugLogger.d("WeatherReceiver", "scheduled weather refresh enqueuing worker flow=$flowId")
                WeatherRefreshWorker.enqueueOneTime(context, trigger = "weather_ttl", flowId = flowId)
            }

            Actions.ACTION_WEATHER_MANUAL_REFRESH -> {
                val flowId = DebugLog.newFlowId()
                DebugLogger.d("WeatherReceiver", "manual weather-only refresh enqueuing worker flow=$flowId")
                WeatherRefreshWorker.enqueueOneTime(context, trigger = "manual_refresh", flowId = flowId)
            }
        }
    }

    companion object {
        private const val MINUTE = 60 * 1000L

        fun setUpdates(context: Context) {
            val active = if (Preferences.showWeather) {
                true
            } else {
                WeatherWidgetConsumerRegistry.hasActiveM3WeatherWidgets(context)
            }
            if (active) {
                val intervalMinutes = when (Preferences.weatherRefreshPeriod) {
                    0 -> 30
                    1 -> 60
                    2 -> 60L * 3
                    3 -> 60L * 6
                    4 -> 60L * 12
                    5 -> 60L * 24
                    else -> 60
                }
                val interval = MINUTE * intervalMinutes
                // B07: update WorkManager periodic work in-place via ExistingPeriodicWorkPolicy.UPDATE
                // without calling removeUpdates() (which would cancel periodic & in-flight manual work).
                WeatherRefreshWorker.schedulePeriodic(context, intervalMinutes)
                with(context.getSystemService(Context.ALARM_SERVICE) as AlarmManager) {
                    DebugLogger.d("WeatherReceiver", "schedule inexact repeating weather updates intervalMs=$interval")
                    setRepeating(
                        AlarmManager.RTC,
                        Calendar.getInstance().timeInMillis + interval,
                        interval,
                        PendingIntent.getBroadcast(
                            context,
                            0,
                            Intent(context, WeatherReceiver::class.java).apply { action = Actions.ACTION_WEATHER_UPDATE },
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                    )
                }
            } else {
                removeUpdates(context)
                DebugLogger.d("WeatherReceiver", "weather disabled, no weather updates scheduled")
            }
        }

        fun setOneTimeUpdate(context: Context) {
            if (WeatherWidgetConsumerRegistry.isWeatherActive(context)) {
                DebugLogger.d("WeatherReceiver", "schedule delayed WorkManager weather updates in 10/20/30 minutes")
                listOf(10L, 20L, 30L).forEach { delayMinutes ->
                    WeatherRefreshWorker.enqueueDelayed(context, delayMinutes)
                }
            }
        }

        fun removeUpdates(context: Context) {
            DebugLogger.d("WeatherReceiver", "cancel weather updates")
            WeatherRefreshWorker.cancelAll(context)
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            listOf(0, 10, 20, 30).forEach { requestCode ->
                val existing = PendingIntent.getBroadcast(
                    context,
                    requestCode,
                    Intent(context, WeatherReceiver::class.java).apply { action = Actions.ACTION_WEATHER_UPDATE },
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )
                if (existing != null) {
                    alarmManager.cancel(existing)
                    existing.cancel()
                }
            }
        }
    }
}
