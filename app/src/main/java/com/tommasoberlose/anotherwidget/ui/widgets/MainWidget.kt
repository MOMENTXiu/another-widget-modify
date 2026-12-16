package com.tommasoberlose.anotherwidget.ui.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.viewbinding.ViewBinding
import com.tommasoberlose.anotherwidget.R
import com.tommasoberlose.anotherwidget.core.scheduling.LocationCheckWorker
import com.tommasoberlose.anotherwidget.core.scheduling.SchedulingPolicy
import com.tommasoberlose.anotherwidget.core.weather.WeatherWidgetConsumerRegistry
import com.tommasoberlose.anotherwidget.global.Actions
import com.tommasoberlose.anotherwidget.global.Constants
import com.tommasoberlose.anotherwidget.global.Preferences
import com.tommasoberlose.anotherwidget.helpers.*
import com.tommasoberlose.anotherwidget.receivers.*
import com.tommasoberlose.anotherwidget.utils.isDarkTheme
import com.tommasoberlose.anotherwidget.utils.toPixel
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.min


class WideWidget : MainWidget()

open class MainWidget : AppWidgetProvider() {

    /** Flow id carried by the update broadcast, read in [onReceive] and consumed in [onUpdate]. */
    private var broadcastFlowId: String? = null

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE) {
            broadcastFlowId = intent.getStringExtra(IntentHelper.FLOW_ID_EXTRA)
            val ids = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)?.toList()
            DebugLogger.d("WidgetProvider", "onReceive action=${intent.action} appWidgetIds=$ids")
        }
        super.onReceive(context, intent)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val flow = broadcastFlowId ?: DebugLog.newFlowId()
        broadcastFlowId = null
        DebugLogger.d("WidgetProvider", "onUpdate appWidgetIds=${appWidgetIds.toList()} flow=$flow")
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId, flow)
        }
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle?) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        updateAppWidget(context, appWidgetManager, appWidgetId, DebugLog.newFlowId())
    }

    override fun onEnabled(context: Context) {
        CalendarHelper.updateEventList(context)
        WeatherReceiver.setUpdates(context)
        LocationChangeReceiver.setUpdates(context)
        MediaPlayerHelper.updatePlayingMediaInfo(context)
        if (Preferences.showGreetings) {
            GreetingsHelper.toggleGreetings(context)
        }

        if (Preferences.showEvents) {
            CalendarHelper.setEventUpdatesAndroidN(context)
        } else {
            CalendarHelper.removeEventUpdatesAndroidN(context)
        }
    }

    override fun onDisabled(context: Context) {
        if (getWidgetIds(context).isEmpty()) {
            UpdatesReceiver.removeUpdates(context)
            CalendarHelper.removeEventUpdatesAndroidN(context)
            cancelAuxiliaryAlarms(context)
            if (!WeatherWidgetConsumerRegistry.hasActiveM3WeatherWidgets(context)) {
                WeatherReceiver.removeUpdates(context)
                LocationChangeReceiver.removeUpdates(context)
                LocationCheckWorker.cancel(context)
            }
        }
    }

    companion object {

        private const val ALARM_CLOCK_REFRESH_REQUEST_CODE = 24953

        private fun cancelAuxiliaryAlarms(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

            // Cancel alarm-clock refresh (requestCode 24953)
            PendingIntent.getBroadcast(
                context,
                ALARM_CLOCK_REFRESH_REQUEST_CODE,
                Intent(context, UpdatesReceiver::class.java).apply { action = Actions.ACTION_ALARM_UPDATE },
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )?.let { existing ->
                alarmManager.cancel(existing)
                existing.cancel()
            }

            // Cancel notification timeout (requestCode 28943)
            SchedulingPolicy.notificationTimeoutPendingIntent(context, forCancel = true)?.let { existing ->
                alarmManager.cancel(existing)
                existing.cancel()
            }

            // Cancel greeting alarms (requestCodes 36..39)
            for (reqCode in 36..39) {
                PendingIntent.getBroadcast(
                    context,
                    reqCode,
                    Intent(context, UpdatesReceiver::class.java).apply { action = Actions.ACTION_UPDATE_GREETINGS },
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )?.let { existing ->
                    alarmManager.cancel(existing)
                    existing.cancel()
                }
            }
        }

        fun updateWidget(context: Context, reason: String = "unspecified", flowId: String = DebugLog.newFlowId()) {
            // Always fan out to any standalone Material 3 weather widgets as well.
            WeatherWidgetConsumerRegistry.updateAllM3WeatherWidgets(context, reason, flowId)

            val ids = getWidgetIds(context)
            DebugLogger.d("WidgetProvider", "update requested reason=$reason widgets=${ids.size} flow=$flowId")
            if (ids.isEmpty()) {
                DebugLogger.w("WidgetProvider", "no widget is bound, the update will render nothing reason=$reason")
                return
            }
            context.sendBroadcast(IntentHelper.getWidgetUpdateIntent(context, ids, flowId))
        }

        /**
         * Renders and applies a single widget instance synchronously-on-callback, returning `true`
         * only when `AppWidgetManager.updateAppWidget` completes successfully (B01 hook).
         */
        suspend fun renderWidgetNow(context: Context, appWidgetId: Int): Boolean {
            if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return false
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            return suspendCancellableCoroutine { continuation ->
                updateAppWidget(
                    context = appContext,
                    appWidgetManager = manager,
                    appWidgetId = appWidgetId,
                    flowId = DebugLog.newFlowId()
                ) { succeeded ->
                    if (continuation.isActive) {
                        continuation.resume(succeeded)
                    }
                }
            }
        }

        private fun getWidgetIds(context: Context): IntArray {
            val widgetManager = AppWidgetManager.getInstance(context)
            return widgetManager.getAppWidgetIds(ComponentName(context, MainWidget::class.java)) +
                widgetManager.getAppWidgetIds(ComponentName(context, WideWidget::class.java))
        }

        internal fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            flowId: String,
            onComplete: ((Boolean) -> Unit)? = null
        ) {
            val renderStartedAt = SystemClock.elapsedRealtime()

            DebugLogger.d("WidgetUpdater", "update start appWidgetId=$appWidgetId flow=$flowId")
            DebugLogger.d(
                "WidgetUpdater",
                "weather appWidgetId=$appWidgetId available=${Preferences.showWeather && Preferences.weatherIcon != ""} " +
                    "condition=${Preferences.weatherIcon} temperature=${Preferences.weatherTemp} " +
                    "unit=${Preferences.weatherRealTempUnit} " +
                    "forecastTime=${Preferences.weatherForecastTime.takeIf { it > 0 }?.let { DebugLog.timestamp(it) }}"
            )

            val (width, height) = RemoteViewsBitmapBudget.resolveWindowBounds(context)
            val dimensions = WidgetHelper.WidgetSizeProvider(context, appWidgetManager).getWidgetsSize(appWidgetId)
            val targetWidth = min(dimensions.first - 8.toPixel(context), min(width, height) - 16.toPixel(context)).coerceAtLeast(1)

            WidgetHelper.runWithCustomTypeface(context) { typeface ->
                val budget = RemoteViewsBitmapBudget.forContext(context)
                val views = generateForAlign(context, appWidgetId, targetWidth, typeface, budget)
                val succeeded = applyWithDegradedFallback(
                    context = context,
                    appWidgetManager = appWidgetManager,
                    appWidgetId = appWidgetId,
                    targetWidth = targetWidth,
                    typeface = typeface,
                    initialViews = views,
                    initialBudget = budget,
                    renderStartedAt = renderStartedAt
                )
                onComplete?.invoke(succeeded)
            }
        }

        private fun generateForAlign(
            context: Context,
            appWidgetId: Int,
            targetWidth: Int,
            typeface: Typeface?,
            budget: RemoteViewsBitmapBudget
        ): RemoteViews? = when (Preferences.widgetAlign) {
            Constants.WidgetAlign.LEFT.rawValue -> AlignedWidget(context).generateWidget(appWidgetId, targetWidth, typeface, budget)
            Constants.WidgetAlign.RIGHT.rawValue -> AlignedWidget(context, rightAligned = true).generateWidget(appWidgetId, targetWidth, typeface, budget)
            else -> StandardWidget(context).generateWidget(appWidgetId, targetWidth, typeface, budget)
        }

        private fun applyWithDegradedFallback(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            targetWidth: Int,
            typeface: Typeface?,
            initialViews: RemoteViews?,
            initialBudget: RemoteViewsBitmapBudget,
            renderStartedAt: Long
        ): Boolean {
            if (initialViews == null) return false
            return try {
                DebugLogger.d(
                    "WidgetUpdater",
                    "apply RemoteViews appWidgetId=$appWidgetId bitmapBytes=${initialBudget.totalBytes()}/${initialBudget.maxBytes}"
                )
                appWidgetManager.updateAppWidget(appWidgetId, initialViews)
                DebugLogger.d(
                    "WidgetUpdater",
                    "update complete appWidgetId=$appWidgetId durationMs=${SystemClock.elapsedRealtime() - renderStartedAt}"
                )
                true
            } catch (ex: IllegalArgumentException) {
                DebugLogger.e(
                    "WidgetUpdater",
                    "oversize RemoteViews rejected appWidgetId=$appWidgetId bitmapBytes=${initialBudget.totalBytes()}/${initialBudget.maxBytes}; retrying at half budget",
                    ex
                )
                // B09: retry at half budget preserving all click intents; if still rejected, apply functional clock+refresh fallback (no loader spinner).
                try {
                    val halfBudget = RemoteViewsBitmapBudget.forContext(context, scaleBudgetFraction = 0.5)
                    val degradedViews = generateForAlign(context, appWidgetId, (targetWidth / 2).coerceAtLeast(1), typeface, halfBudget)
                    if (degradedViews != null) {
                        appWidgetManager.updateAppWidget(appWidgetId, degradedViews)
                        return true
                    }
                } catch (retryEx: Exception) {
                    DebugLogger.e("WidgetUpdater", "half-budget retry failed appWidgetId=$appWidgetId", retryEx)
                }
                try {
                    val safeClockViews = ClockWidget(context).updateClockView(
                        RemoteViews(context.packageName, R.layout.the_widget_sans),
                        appWidgetId
                    )
                    // B09: guarantee visible readable content even when showClock == false.
                    if (!Preferences.showClock) {
                        safeClockViews.setViewVisibility(R.id.time, View.VISIBLE)
                        safeClockViews.setTextColor(R.id.time, ColorHelper.getFontColorRgb(context.isDarkTheme()))
                        safeClockViews.setTextViewTextSize(
                            R.id.time,
                            TypedValue.COMPLEX_UNIT_SP,
                            Preferences.textMainSize.coerceIn(14f, 36f)
                        )
                        val clockPIntent = PendingIntent.getActivity(
                            context,
                            appWidgetId,
                            IntentHelper.getCalendarIntent(context),
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        safeClockViews.setOnClickPendingIntent(R.id.time, clockPIntent)
                    }
                    val refreshIntent = PendingIntent.getBroadcast(
                        context,
                        appWidgetId,
                        IntentHelper.getWidgetUpdateIntent(context, intArrayOf(appWidgetId)),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    safeClockViews.setOnClickPendingIntent(R.id.widget_shape_background, refreshIntent)
                    appWidgetManager.updateAppWidget(appWidgetId, safeClockViews)
                    true
                } catch (fallbackEx: Exception) {
                    DebugLogger.e("WidgetUpdater", "clock-only fallback failed appWidgetId=$appWidgetId", fallbackEx)
                    false
                }
            } catch (ex: Exception) {
                DebugLogger.e("WidgetUpdater", "update failed appWidgetId=$appWidgetId", ex)
                false
            }
        }

        fun getWidgetView(context: Context, typeface: Typeface?): ViewBinding? {
            return when (Preferences.widgetAlign) {
                Constants.WidgetAlign.LEFT.rawValue -> AlignedWidget(context).generateWidgetView(typeface)
                Constants.WidgetAlign.RIGHT.rawValue -> AlignedWidget(context, rightAligned = true).generateWidgetView(typeface)
                else -> StandardWidget(context).generateWidgetView(typeface)
            }
        }
    }
}
