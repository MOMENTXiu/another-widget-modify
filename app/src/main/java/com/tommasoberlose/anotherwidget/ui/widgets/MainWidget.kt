package com.tommasoberlose.anotherwidget.ui.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.Typeface
import android.os.Bundle
import android.os.SystemClock
import androidx.viewbinding.ViewBinding
import com.tommasoberlose.anotherwidget.R
import com.tommasoberlose.anotherwidget.core.scheduling.LocationCheckWorker
import com.tommasoberlose.anotherwidget.global.Constants
import com.tommasoberlose.anotherwidget.global.Preferences
import com.tommasoberlose.anotherwidget.helpers.*
import com.tommasoberlose.anotherwidget.receivers.*
import com.tommasoberlose.anotherwidget.helpers.DebugLog
import com.tommasoberlose.anotherwidget.utils.toPixel
import java.lang.Exception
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

        if (Preferences.showEvents) {
            CalendarHelper.setEventUpdatesAndroidN(context)
        } else {
            CalendarHelper.removeEventUpdatesAndroidN(context)
        }
    }

    override fun onDisabled(context: Context) {
        if (getWidgetIds(context).isEmpty()) {
            UpdatesReceiver.removeUpdates(context)
            WeatherReceiver.removeUpdates(context)
            LocationChangeReceiver.removeUpdates(context)
            CalendarHelper.removeEventUpdatesAndroidN(context)
            LocationCheckWorker.cancel(context)
        }
    }

    companion object {

        fun updateWidget(context: Context, reason: String = "unspecified", flowId: String = DebugLog.newFlowId()) {
            val ids = getWidgetIds(context)
            DebugLogger.d("WidgetProvider", "update requested reason=$reason widgets=${ids.size} flow=$flowId")
            if (ids.isEmpty()) {
                DebugLogger.w("WidgetProvider", "no widget is bound, the update will render nothing reason=$reason")
                return
            }
            context.sendBroadcast(IntentHelper.getWidgetUpdateIntent(context, ids, flowId))
        }

        private fun getWidgetIds(context: Context): IntArray {
            val widgetManager = AppWidgetManager.getInstance(context)
            return widgetManager.getAppWidgetIds(ComponentName(context, MainWidget::class.java)) +
                widgetManager.getAppWidgetIds(ComponentName(context, WideWidget::class.java))
        }

        internal fun updateAppWidget(context: Context, appWidgetManager: AppWidgetManager,
                                     appWidgetId: Int, flowId: String) {
            val renderStartedAt = SystemClock.elapsedRealtime()

            DebugLogger.d("WidgetUpdater", "update start appWidgetId=$appWidgetId flow=$flowId")
            DebugLogger.d("WidgetUpdater",
                "weather appWidgetId=$appWidgetId available=${Preferences.showWeather && Preferences.weatherIcon != ""} " +
                    "condition=${Preferences.weatherIcon} temperature=${Preferences.weatherTemp} " +
                    "unit=${Preferences.weatherRealTempUnit} " +
                    "forecastTime=${Preferences.weatherForecastTime.takeIf { it > 0 }?.let { DebugLog.timestamp(it) }}")

            val displayMetrics = Resources.getSystem().displayMetrics
            val width = displayMetrics.widthPixels
            val height = displayMetrics.heightPixels

            val dimensions = WidgetHelper.WidgetSizeProvider(context, appWidgetManager).getWidgetsSize(appWidgetId)
            val targetWidth = min(dimensions.first - 8.toPixel(context), min(width, height) - 16.toPixel(context)).coerceAtLeast(1)

            WidgetHelper.runWithCustomTypeface(context) {
                val budget = RemoteViewsBitmapBudget(width, height)
                val views = when (Preferences.widgetAlign) {
                    Constants.WidgetAlign.LEFT.rawValue -> AlignedWidget(context).generateWidget(appWidgetId, targetWidth, it, budget)
                    Constants.WidgetAlign.RIGHT.rawValue -> AlignedWidget(context, rightAligned = true).generateWidget(appWidgetId, targetWidth, it, budget)
                    else -> StandardWidget(context).generateWidget(appWidgetId, targetWidth, it, budget)
                }
                try {
                    if (views != null) {
                        DebugLogger.d(
                            "WidgetUpdater",
                            "apply RemoteViews appWidgetId=$appWidgetId bitmapBytes=${budget.totalBytes()}/${budget.maxBytes}"
                        )
                        appWidgetManager.updateAppWidget(appWidgetId, views)
                    }
                    DebugLogger.d(
                        "WidgetUpdater",
                        "update complete appWidgetId=$appWidgetId durationMs=${SystemClock.elapsedRealtime() - renderStartedAt}"
                    )
                } catch (ex: IllegalArgumentException) {
                    DebugLogger.e(
                        "WidgetUpdater",
                        "oversize RemoteViews rejected appWidgetId=$appWidgetId bitmapBytes=${budget.totalBytes()}/${budget.maxBytes}",
                        ex
                    )
                    try {
                        appWidgetManager.updateAppWidget(appWidgetId, android.widget.RemoteViews(context.packageName, R.layout.the_widget))
                    } catch (fallbackEx: Exception) {
                        DebugLogger.e("WidgetUpdater", "fallback RemoteViews failed appWidgetId=$appWidgetId", fallbackEx)
                    }
                } catch (ex: Exception) {
                    DebugLogger.e("WidgetUpdater", "update failed appWidgetId=$appWidgetId", ex)
                }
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

