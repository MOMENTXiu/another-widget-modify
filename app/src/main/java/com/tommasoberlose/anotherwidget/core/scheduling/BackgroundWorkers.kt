package com.tommasoberlose.anotherwidget.core.scheduling

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tommasoberlose.anotherwidget.helpers.DebugLog
import com.tommasoberlose.anotherwidget.helpers.DebugLogger
import com.tommasoberlose.anotherwidget.helpers.WeatherHelper
import com.tommasoberlose.anotherwidget.services.LocationService
import com.tommasoberlose.anotherwidget.services.UpdateCalendarService
import java.util.concurrent.TimeUnit

/**
 * Target-37-safe WorkManager workers replacing unconditional background/boot FGS launches
 * (`UpdateCalendarService`, `LocationService`) and `GlobalScope` receiver coroutines.
 */
class CalendarSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (isStopped) return Result.success()
        DebugLogger.d("CalendarSyncWorker", "doWork start")
        UpdateCalendarService.performCalendarSync(applicationContext, isCancelled = { isStopped })
        return Result.success()
    }

    companion object {
        private const val UNIQUE_ONE_TIME = "another_widget_calendar_sync"

        fun enqueueOneTime(context: Context) {
            val request = OneTimeWorkRequestBuilder<CalendarSyncWorker>().build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(UNIQUE_ONE_TIME, ExistingWorkPolicy.REPLACE, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_ONE_TIME)
        }
    }
}

class WeatherRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val trigger = inputData.getString(KEY_TRIGGER) ?: "weather_ttl"
        val flowId = inputData.getString(KEY_FLOW_ID) ?: DebugLog.newFlowId()
        DebugLogger.d("WeatherRefreshWorker", "doWork trigger=$trigger flow=$flowId")
        WeatherHelper.refreshWeatherData(applicationContext, flowId = flowId, trigger = trigger)
        return Result.success()
    }

    companion object {
        private const val KEY_TRIGGER = "trigger"
        private const val KEY_FLOW_ID = "flow_id"
        private const val UNIQUE_PERIODIC = "another_widget_weather_periodic"
        private const val UNIQUE_ONE_TIME = "another_widget_weather_one_time"
        private const val UNIQUE_DELAYED_PREFIX = "another_widget_weather_delayed_"

        fun schedulePeriodic(context: Context, intervalMinutes: Long) {
            val safeMinutes = intervalMinutes.coerceAtLeast(15L)
            val request = PeriodicWorkRequestBuilder<WeatherRefreshWorker>(safeMinutes, TimeUnit.MINUTES)
                .setInputData(Data.Builder().putString(KEY_TRIGGER, "weather_ttl").build())
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(UNIQUE_PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, request)
        }

        fun enqueueOneTime(context: Context, trigger: String, flowId: String = DebugLog.newFlowId()) {
            val request = OneTimeWorkRequestBuilder<WeatherRefreshWorker>()
                .setInputData(
                    Data.Builder()
                        .putString(KEY_TRIGGER, trigger)
                        .putString(KEY_FLOW_ID, flowId)
                        .build()
                )
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(UNIQUE_ONE_TIME, ExistingWorkPolicy.REPLACE, request)
        }

        fun enqueueDelayed(context: Context, delayMinutes: Long, trigger: String = "weather_ttl") {
            val request = OneTimeWorkRequestBuilder<WeatherRefreshWorker>()
                .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
                .setInputData(Data.Builder().putString(KEY_TRIGGER, trigger).build())
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork("$UNIQUE_DELAYED_PREFIX$delayMinutes", ExistingWorkPolicy.REPLACE, request)
        }

        fun cancelAll(context: Context) {
            val wm = WorkManager.getInstance(context.applicationContext)
            wm.cancelUniqueWork(UNIQUE_PERIODIC)
            wm.cancelUniqueWork(UNIQUE_ONE_TIME)
            listOf(10L, 20L, 30L).forEach { wm.cancelUniqueWork("$UNIQUE_DELAYED_PREFIX$it") }
        }
    }
}

class LocationCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val trigger = inputData.getString(KEY_TRIGGER) ?: LocationService.TRIGGER_SCHEDULED
        val flowId = inputData.getString(KEY_FLOW_ID) ?: DebugLog.newFlowId()
        DebugLogger.d("LocationCheckWorker", "doWork trigger=$trigger flow=$flowId")
        LocationService.performLocationCheck(applicationContext, trigger = trigger, flowId = flowId)
        return Result.success()
    }

    companion object {
        private const val KEY_TRIGGER = "trigger"
        private const val KEY_FLOW_ID = "flow_id"
        private const val UNIQUE_ONE_TIME = "another_widget_location_check"

        fun enqueueOneTime(context: Context, trigger: String, flowId: String = DebugLog.newFlowId()) {
            val request = OneTimeWorkRequestBuilder<LocationCheckWorker>()
                .setInputData(
                    Data.Builder()
                        .putString(KEY_TRIGGER, trigger)
                        .putString(KEY_FLOW_ID, flowId)
                        .build()
                )
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(UNIQUE_ONE_TIME, ExistingWorkPolicy.REPLACE, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_ONE_TIME)
        }
    }
}
