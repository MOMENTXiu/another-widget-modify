package com.tommasoberlose.anotherwidget.ui.widgets.weather

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.chibatching.kotpref.Kotpref
import com.tommasoberlose.anotherwidget.R
import com.tommasoberlose.anotherwidget.core.scheduling.LocationCheckWorker
import com.tommasoberlose.anotherwidget.core.scheduling.WeatherRefreshWorker
import com.tommasoberlose.anotherwidget.core.weather.DailyWeatherCache
import com.tommasoberlose.anotherwidget.core.weather.WeatherWidgetConsumerRegistry
import com.tommasoberlose.anotherwidget.global.Actions
import com.tommasoberlose.anotherwidget.global.Preferences
import com.tommasoberlose.anotherwidget.helpers.DebugLog
import com.tommasoberlose.anotherwidget.helpers.DebugLogger
import com.tommasoberlose.anotherwidget.helpers.LocationHelper
import com.tommasoberlose.anotherwidget.helpers.WeatherCache
import com.tommasoberlose.anotherwidget.helpers.WeatherHelper
import com.tommasoberlose.anotherwidget.receivers.LocationChangeReceiver
import com.tommasoberlose.anotherwidget.receivers.UpdatesReceiver
import com.tommasoberlose.anotherwidget.receivers.WeatherReceiver
import com.tommasoberlose.anotherwidget.receivers.WidgetClickListenerReceiver
import com.tommasoberlose.anotherwidget.ui.activities.MainActivity
import com.tommasoberlose.anotherwidget.ui.widgets.MainWidget
import com.tommasoberlose.anotherwidget.ui.widgets.RemoteViewsBitmapBudget
import com.tommasoberlose.anotherwidget.ui.widgets.WideWidget
import java.util.concurrent.ConcurrentHashMap

class WeatherExpressiveWidget : BaseM3WeatherWidgetProvider(M3WeatherWidgetKind.EXPRESSIVE)

class WeatherCompactWidget : BaseM3WeatherWidgetProvider(M3WeatherWidgetKind.COMPACT)

class WeatherExtendedWidget : BaseM3WeatherWidgetProvider(M3WeatherWidgetKind.EXTENDED)

abstract class BaseM3WeatherWidgetProvider(
    val kind: M3WeatherWidgetKind
) : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        Kotpref.init(context)
        DebugLogger.d("M3WeatherWidgets", "onEnabled kind=${kind.storageKey}")
        WeatherReceiver.setUpdates(context)
        LocationChangeReceiver.setUpdates(context)

        val activeQuery = LocationHelper.resolveStoredQueryLocation(context)
        val cachedHourly = WeatherCache.load()
        val needsHourly = cachedHourly == null ||
            !WeatherCache.isFresh(cachedHourly) ||
            (activeQuery != null && cachedHourly.normalizedRegionCacheKey != activeQuery.cacheKey)
        val needsDaily = (kind == M3WeatherWidgetKind.COMPACT || kind == M3WeatherWidgetKind.EXTENDED) &&
            !DailyWeatherCache.isFresh(DailyWeatherCache.load(context), activeQuery?.cacheKey.orEmpty())

        if (needsHourly || needsDaily) {
            if (Preferences.customLocationAdd.isNotBlank()) {
                WeatherRefreshWorker.enqueueOneTime(context, trigger = "widget_enabled")
            } else {
                WeatherHelper.requestLocationChangeCheck(context, trigger = "widget_enabled")
            }
        }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        Kotpref.init(context)
        DebugLogger.d("M3WeatherWidgets", "onDisabled kind=${kind.storageKey}")
        if (!WeatherWidgetConsumerRegistry.hasAnyWeatherConsumer(context)) {
            WeatherReceiver.removeUpdates(context)
            LocationChangeReceiver.removeUpdates(context)
            LocationCheckWorker.cancel(context)
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        M3WeatherWidgetPrefs.delete(context, appWidgetIds)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        Kotpref.init(context)
        val flowId = DebugLog.newFlowId()
        DebugLogger.d("M3WeatherWidgets", "onUpdate kind=${kind.storageKey} ids=${appWidgetIds.toList()} flow=$flowId")
        for (appWidgetId in appWidgetIds) {
            renderInstance(context, appWidgetManager, appWidgetId, kind, flowId)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle?
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        Kotpref.init(context)
        renderInstance(context, appWidgetManager, appWidgetId, kind, DebugLog.newFlowId())
    }

    companion object {
        private const val MIN_PREVIEW_PUSH_INTERVAL_MS = 60L * 60 * 1000L
        private val lastPreviewPushByKind = ConcurrentHashMap<M3WeatherWidgetKind, Long>()

        fun providerClassFor(kind: M3WeatherWidgetKind): Class<out BaseM3WeatherWidgetProvider> = when (kind) {
            M3WeatherWidgetKind.EXPRESSIVE -> WeatherExpressiveWidget::class.java
            M3WeatherWidgetKind.COMPACT -> WeatherCompactWidget::class.java
            M3WeatherWidgetKind.EXTENDED -> WeatherExtendedWidget::class.java
        }

        fun kindForProviderClassName(className: String?): M3WeatherWidgetKind? = when (className) {
            WeatherExpressiveWidget::class.java.name -> M3WeatherWidgetKind.EXPRESSIVE
            WeatherCompactWidget::class.java.name -> M3WeatherWidgetKind.COMPACT
            WeatherExtendedWidget::class.java.name -> M3WeatherWidgetKind.EXTENDED
            else -> null
        }

        fun renderInstance(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            kind: M3WeatherWidgetKind,
            flowId: String = DebugLog.newFlowId()
        ): Boolean {
            val config = M3WeatherWidgetPrefs.load(context, appWidgetId, kind)
            val model = M3WeatherSnapshotBuilder.build(
                context = context,
                displayPrecisionOverride = config.displayPrecisionOverride
            )
            val palette = M3WeatherSnapshotBuilder.paletteFor(config.colorRole)
            val budget = RemoteViewsBitmapBudget.forContext(context)

            val responsiveViews = try {
                when (kind) {
                    M3WeatherWidgetKind.EXPRESSIVE -> buildExpressiveResponsive(context, appWidgetId, config, model, palette, budget)
                    M3WeatherWidgetKind.COMPACT -> buildCompactResponsive(context, appWidgetId, model, palette)
                    M3WeatherWidgetKind.EXTENDED -> buildExtendedResponsive(context, appWidgetId, model, palette)
                }
            } catch (ex: Exception) {
                DebugLogger.e("M3WeatherWidgets", "build failed kind=${kind.storageKey} id=$appWidgetId flow=$flowId", ex)
                return false
            }

            return try {
                appWidgetManager.updateAppWidget(appWidgetId, responsiveViews)
                DebugLogger.d(
                    "M3WeatherWidgets",
                    "updated kind=${kind.storageKey} id=$appWidgetId available=${model.isAvailable} " +
                        "bitmapBytes=${budget.totalBytes()}/${budget.maxBytes} flow=$flowId"
                )
                if (model.isAvailable) {
                    maybePushGeneratedPreview(context, appWidgetManager, kind, config, model, palette)
                }
                true
            } catch (ex: Exception) {
                DebugLogger.e("M3WeatherWidgets", "updateAppWidget failed kind=${kind.storageKey} id=$appWidgetId", ex)
                false
            }
        }

        private fun buildExpressiveResponsive(
            context: Context,
            appWidgetId: Int,
            config: M3WidgetInstanceConfig,
            model: M3WeatherRenderModel,
            palette: M3DynamicPalette,
            budget: RemoteViewsBitmapBudget
        ): RemoteViews {
            val iconRes = WeatherHelper.getWeatherIconResource(context, model.iconCode)
            val clickIntent = buildMainClickIntent(context, appWidgetId, model.isAvailable)

            val squareViews = RemoteViews(context.packageName, R.layout.widget_m3_weather_expressive).apply {
                val maskBitmap = M3ExpressiveShapeRenderer.renderMaskBitmap(
                    context = context,
                    shape = config.shape,
                    widthPx = 300,
                    heightPx = 300,
                    budget = budget
                )
                if (maskBitmap != null) {
                    setImageViewBitmap(R.id.m3_expressive_shape_bg, maskBitmap)
                } else {
                    setImageViewResource(R.id.m3_expressive_shape_bg, R.drawable.bg_m3_expressive_scallop_preview)
                }
                setColorStateList(R.id.m3_expressive_shape_bg, "setImageTintList", palette.containerBg)
                setColor(R.id.m3_weather_temp, "setTextColor", palette.primaryText)
                setColor(R.id.m3_weather_status_hint, "setTextColor", palette.secondaryText)

                if (model.isAvailable) {
                    setViewVisibility(R.id.m3_weather_temp, View.VISIBLE)
                    setViewVisibility(R.id.m3_weather_icon, View.VISIBLE)
                    setViewVisibility(R.id.m3_weather_status_hint, View.GONE)
                    setTextViewText(R.id.m3_weather_temp, model.currentTempText)
                    setImageViewResource(R.id.m3_weather_icon, iconRes)
                } else {
                    setViewVisibility(R.id.m3_weather_temp, View.GONE)
                    setViewVisibility(R.id.m3_weather_icon, View.GONE)
                    setViewVisibility(R.id.m3_weather_status_hint, View.VISIBLE)
                    setTextViewText(R.id.m3_weather_status_hint, model.statusHint.orEmpty())
                }
                setOnClickPendingIntent(R.id.m3_widget_root, clickIntent)
            }

            val wideViews = RemoteViews(context.packageName, R.layout.widget_m3_weather_expressive_wide).apply {
                setColorStateList(R.id.m3_container_bg, "setImageTintList", palette.containerBg)
                setColor(R.id.m3_weather_temp, "setTextColor", palette.primaryText)
                setColor(R.id.m3_weather_condition, "setTextColor", palette.primaryText)
                setColor(R.id.m3_weather_status_hint, "setTextColor", palette.secondaryText)

                setTextViewText(R.id.m3_weather_temp, model.currentTempText)
                setTextViewText(R.id.m3_weather_condition, model.conditionLabel)
                setImageViewResource(R.id.m3_weather_icon, iconRes)
                if (!model.isAvailable && !model.statusHint.isNullOrBlank()) {
                    setViewVisibility(R.id.m3_weather_status_hint, View.VISIBLE)
                    setTextViewText(R.id.m3_weather_status_hint, model.statusHint)
                } else {
                    setViewVisibility(R.id.m3_weather_status_hint, View.GONE)
                }
                setOnClickPendingIntent(R.id.m3_widget_root, clickIntent)
            }

            return RemoteViews(
                mapOf(
                    SizeF(110f, 110f) to squareViews,
                    SizeF(220f, 90f) to wideViews
                )
            )
        }

        private fun buildCompactResponsive(
            context: Context,
            appWidgetId: Int,
            model: M3WeatherRenderModel,
            palette: M3DynamicPalette
        ): RemoteViews {
            val iconRes = WeatherHelper.getWeatherIconResource(context, model.iconCode)
            val clickIntent = buildMainClickIntent(context, appWidgetId, model.isAvailable)
            val highLowText = formatHighLow(context, model)

            fun populate(layoutRes: Int): RemoteViews = RemoteViews(context.packageName, layoutRes).apply {
                setColorStateList(R.id.m3_container_bg, "setImageTintList", palette.containerBg)
                setColor(R.id.m3_weather_temp, "setTextColor", palette.primaryText)
                setColor(R.id.m3_weather_condition, "setTextColor", palette.primaryText)
                setColor(R.id.m3_weather_high_low, "setTextColor", palette.secondaryText)

                setTextViewText(R.id.m3_weather_temp, model.currentTempText)
                setImageViewResource(R.id.m3_weather_icon, iconRes)
                setTextViewText(R.id.m3_weather_condition, model.conditionLabel)

                if (model.isAvailable && highLowText != null) {
                    setViewVisibility(R.id.m3_weather_high_low, View.VISIBLE)
                    setTextViewText(R.id.m3_weather_high_low, highLowText)
                } else {
                    setViewVisibility(R.id.m3_weather_high_low, View.GONE)
                }
                setOnClickPendingIntent(R.id.m3_widget_root, clickIntent)
            }

            return RemoteViews(
                mapOf(
                    SizeF(110f, 48f) to populate(R.layout.widget_m3_weather_compact_2x1),
                    SizeF(110f, 110f) to populate(R.layout.widget_m3_weather_compact_2x2)
                )
            )
        }

        private fun buildExtendedResponsive(
            context: Context,
            appWidgetId: Int,
            model: M3WeatherRenderModel,
            palette: M3DynamicPalette
        ): RemoteViews {
            val iconRes = WeatherHelper.getWeatherIconResource(context, model.iconCode)
            val clickIntent = buildMainClickIntent(context, appWidgetId, model.isAvailable)
            val refreshIntent = buildRefreshIntent(context, appWidgetId)
            val highLowText = formatHighLow(context, model)

            val compactRow = RemoteViews(context.packageName, R.layout.widget_m3_weather_extended_4x1).apply {
                setColorStateList(R.id.m3_container_bg, "setImageTintList", palette.containerBg)
                setColor(R.id.m3_weather_temp, "setTextColor", palette.primaryText)
                setColor(R.id.m3_weather_location, "setTextColor", palette.primaryText)
                setColor(R.id.m3_weather_condition, "setTextColor", palette.secondaryText)
                setColorStateList(R.id.m3_weather_refresh_btn, "setImageTintList", palette.secondaryText)

                setTextViewText(R.id.m3_weather_temp, model.currentTempText)
                setImageViewResource(R.id.m3_weather_icon, iconRes)
                setTextViewText(R.id.m3_weather_condition, model.conditionLabel)
                if (!model.locationLabel.isNullOrBlank()) {
                    setViewVisibility(R.id.m3_weather_location, View.VISIBLE)
                    setTextViewText(R.id.m3_weather_location, model.locationLabel)
                } else {
                    setViewVisibility(R.id.m3_weather_location, View.GONE)
                }
                setOnClickPendingIntent(R.id.m3_widget_root, clickIntent)
                setOnClickPendingIntent(R.id.m3_weather_refresh_btn, refreshIntent)
            }

            fun populateFull(maxSlots: Int): RemoteViews =
                RemoteViews(context.packageName, R.layout.widget_m3_weather_extended_4x2).apply {
                    setColorStateList(R.id.m3_container_bg, "setImageTintList", palette.containerBg)
                    setColorStateList(R.id.m3_inner_card_bg, "setImageTintList", palette.innerCardBg)
                    setColor(R.id.m3_weather_temp, "setTextColor", palette.primaryText)
                    setColor(R.id.m3_weather_location, "setTextColor", palette.primaryText)
                    setColor(R.id.m3_weather_condition, "setTextColor", palette.secondaryText)
                    setColor(R.id.m3_weather_high_low, "setTextColor", palette.secondaryText)
                    setColorStateList(R.id.m3_weather_refresh_btn, "setImageTintList", palette.secondaryText)

                    setTextViewText(R.id.m3_weather_temp, model.currentTempText)
                    setImageViewResource(R.id.m3_weather_icon, iconRes)
                    setTextViewText(R.id.m3_weather_condition, model.conditionLabel)
                    if (!model.locationLabel.isNullOrBlank()) {
                        setViewVisibility(R.id.m3_weather_location, View.VISIBLE)
                        setTextViewText(R.id.m3_weather_location, model.locationLabel)
                    } else {
                        setViewVisibility(R.id.m3_weather_location, View.GONE)
                    }
                    if (model.isAvailable && highLowText != null) {
                        setViewVisibility(R.id.m3_weather_high_low, View.VISIBLE)
                        setTextViewText(R.id.m3_weather_high_low, highLowText)
                    } else {
                        setViewVisibility(R.id.m3_weather_high_low, View.GONE)
                    }

                    val slots = model.upcomingHours.take(maxSlots)
                    if (model.isAvailable && slots.isNotEmpty()) {
                        setViewVisibility(R.id.m3_forecast_strip_container, View.VISIBLE)
                        val slotIds = listOf(
                            Triple(R.id.m3_slot_0, R.id.m3_slot_0_temp, Pair(R.id.m3_slot_0_icon, R.id.m3_slot_0_time)),
                            Triple(R.id.m3_slot_1, R.id.m3_slot_1_temp, Pair(R.id.m3_slot_1_icon, R.id.m3_slot_1_time)),
                            Triple(R.id.m3_slot_2, R.id.m3_slot_2_temp, Pair(R.id.m3_slot_2_icon, R.id.m3_slot_2_time)),
                            Triple(R.id.m3_slot_3, R.id.m3_slot_3_temp, Pair(R.id.m3_slot_3_icon, R.id.m3_slot_3_time)),
                            Triple(R.id.m3_slot_4, R.id.m3_slot_4_temp, Pair(R.id.m3_slot_4_icon, R.id.m3_slot_4_time))
                        )
                        slotIds.forEachIndexed { idx, (containerId, tempId, iconTime) ->
                            if (idx < slots.size) {
                                val slot = slots[idx]
                                setViewVisibility(containerId, View.VISIBLE)
                                setTextViewText(tempId, slot.tempText)
                                setImageViewResource(iconTime.first, WeatherHelper.getWeatherIconResource(context, slot.iconCode))
                                setTextViewText(iconTime.second, slot.timeLabel)
                                setColor(tempId, "setTextColor", palette.primaryText)
                                setColor(iconTime.second, "setTextColor", palette.secondaryText)
                            } else {
                                setViewVisibility(containerId, View.GONE)
                            }
                        }
                    } else {
                        setViewVisibility(R.id.m3_forecast_strip_container, View.GONE)
                    }

                    setOnClickPendingIntent(R.id.m3_widget_root, clickIntent)
                    setOnClickPendingIntent(R.id.m3_weather_refresh_btn, refreshIntent)
                }

            return RemoteViews(
                mapOf(
                    SizeF(220f, 48f) to compactRow,
                    SizeF(250f, 130f) to populateFull(maxSlots = 4),
                    SizeF(320f, 130f) to populateFull(maxSlots = 5)
                )
            )
        }

        private fun formatHighLow(context: Context, model: M3WeatherRenderModel): String? {
            val high = model.highTempText ?: return null
            val low = model.lowTempText ?: return null
            return context.getString(R.string.m3_weather_high_low_format, high, low)
        }

        private fun buildMainClickIntent(context: Context, appWidgetId: Int, dataAvailable: Boolean): PendingIntent {
            return if (dataAvailable) {
                val weatherIntent = Intent(context, WidgetClickListenerReceiver::class.java).apply {
                    action = Actions.ACTION_OPEN_WEATHER_INTENT
                }
                PendingIntent.getBroadcast(
                    context,
                    appWidgetId * 10 + 1,
                    weatherIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            } else {
                val setupIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                PendingIntent.getActivity(
                    context,
                    appWidgetId * 10 + 1,
                    setupIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            }
        }

        private fun buildRefreshIntent(context: Context, appWidgetId: Int): PendingIntent {
            // I05 + R2-I08: Dedicated weather-only manual refresh forcing fresh hourly & daily fetch without calendar/media side effects.
            val refreshIntent = Intent(context, WeatherReceiver::class.java).apply {
                action = Actions.ACTION_WEATHER_MANUAL_REFRESH
            }
            return PendingIntent.getBroadcast(
                context,
                appWidgetId * 10 + 2,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        /**
         * I02: Pushes strictly sanitized static sample widget previews via API 35+
         * `AppWidgetManager.setWidgetPreview` so live user location/city names are never leaked.
         */
        private fun maybePushGeneratedPreview(
            context: Context,
            appWidgetManager: AppWidgetManager,
            kind: M3WeatherWidgetKind,
            config: M3WidgetInstanceConfig,
            @Suppress("UNUSED_PARAMETER") model: M3WeatherRenderModel,
            palette: M3DynamicPalette
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
            val now = SystemClock.elapsedRealtime()
            val last = lastPreviewPushByKind[kind] ?: 0L
            if (last > 0L && now - last < MIN_PREVIEW_PUSH_INTERVAL_MS) return

            val sampleModel = M3WeatherRenderModel(
                isAvailable = true,
                isSetupRequired = false,
                currentTempText = "22°",
                iconCode = "01d",
                conditionLabel = context.getString(M3WeatherSnapshotBuilder.conditionLabelResFor("01d")),
                highTempText = "25°",
                lowTempText = "16°",
                locationLabel = null,
                upcomingHours = emptyList(),
                statusHint = null
            )

            runCatching {
                val previewBudget = RemoteViewsBitmapBudget.forContext(context)
                val previewViews = when (kind) {
                    M3WeatherWidgetKind.EXPRESSIVE -> buildExpressiveResponsive(context, 0, config, sampleModel, palette, previewBudget)
                    M3WeatherWidgetKind.COMPACT -> buildCompactResponsive(context, 0, sampleModel, palette)
                    M3WeatherWidgetKind.EXTENDED -> buildExtendedResponsive(context, 0, sampleModel, palette)
                }
                val accepted = appWidgetManager.setWidgetPreview(
                    ComponentName(context, providerClassFor(kind)),
                    AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,
                    previewViews
                )
                if (accepted) {
                    lastPreviewPushByKind[kind] = now
                }
            }
        }
    }
}
