package com.tommasoberlose.anotherwidget.ui.widgets.battery

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import com.tommasoberlose.anotherwidget.R
import com.tommasoberlose.anotherwidget.core.battery.BatteryAvailability
import com.tommasoberlose.anotherwidget.core.battery.BatteryDataSource
import com.tommasoberlose.anotherwidget.core.battery.BatteryDeviceSnapshot
import com.tommasoberlose.anotherwidget.core.battery.BatteryDeviceType
import com.tommasoberlose.anotherwidget.core.battery.BatteryReconcileWorker
import com.tommasoberlose.anotherwidget.core.battery.BatteryRepository
import com.tommasoberlose.anotherwidget.core.battery.BatteryWidgetCoordinator
import com.tommasoberlose.anotherwidget.core.battery.UnifiedBatterySnapshot
import com.tommasoberlose.anotherwidget.helpers.DebugLogger

/**
 * Pixel-style Responsive Battery Widget (`RemoteViews` + Zero-Bitmap `ProgressBar` containers).
 *
 * - Supports 2x1, 2x2, 4x1, 4x2, and 5x2 responsive layouts via Android 12+ `RemoteViews(Map<SizeF, RemoteViews>)`.
 * - Zero Bitmap allocation (`0 B`), automatic Dynamic Color + Day/Night switching via `@color/m3_bat_*`.
 * - GMS-independent, local-only, event-driven updates (no foreground service).
 */
class BatteryWidget : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        BatteryWidgetCoordinator.ensureActive(context)
        BatteryReconcileWorker.enqueueImmediate(context, allowBle = true, reason = "widget_enabled")
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        BatteryWidgetCoordinator.stopAll(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach { BatteryWidgetPrefs.delete(context, it) }
        if (!BatteryWidgetCoordinator.hasActiveBatteryWidgets(context)) {
            BatteryWidgetCoordinator.stopAll(context)
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        BatteryWidgetCoordinator.ensureActive(context)
        val needsInitialBleSync = BatteryRepository.latestSnapshotOrNull() == null
        val snapshot = BatteryRepository.latestSnapshotOrNull() ?: BatteryRepository.readFast(context)
        updateWidgets(context, appWidgetManager, appWidgetIds, snapshot)
        if (needsInitialBleSync) {
            BatteryReconcileWorker.enqueueImmediate(context, allowBle = true, reason = "initial_sync")
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        val snapshot = BatteryRepository.latestSnapshotOrNull() ?: BatteryRepository.readFast(context)
        updateWidgets(context, appWidgetManager, intArrayOf(appWidgetId), snapshot)
    }

    companion object {
        private const val TAG = "BatteryWidget"
        private const val PREVIEW_THROTTLE_MS = 6 * 60 * 60 * 1000L
        private const val TILE_CORNER_RADIUS_DP = 18f

        @Volatile
        private var lastPreviewPublishMs: Long = 0L

        private data class SlotViews(
            val containerId: Int,
            val progressId: Int,
            val iconId: Int,
            val nameId: Int,
            val statusId: Int?,
            val boltId: Int,
            val pctId: Int
        )

        private val SLOTS = listOf(
            SlotViews(
                R.id.bat_slot_0, R.id.bat_progress_0, R.id.bat_icon_0,
                R.id.bat_name_0, R.id.bat_status_0, R.id.bat_bolt_0, R.id.bat_pct_0
            ),
            SlotViews(
                R.id.bat_slot_1, R.id.bat_progress_1, R.id.bat_icon_1,
                R.id.bat_name_1, null, R.id.bat_bolt_1, R.id.bat_pct_1
            ),
            SlotViews(
                R.id.bat_slot_2, R.id.bat_progress_2, R.id.bat_icon_2,
                R.id.bat_name_2, null, R.id.bat_bolt_2, R.id.bat_pct_2
            ),
            SlotViews(
                R.id.bat_slot_3, R.id.bat_progress_3, R.id.bat_icon_3,
                R.id.bat_name_3, null, R.id.bat_bolt_3, R.id.bat_pct_3
            ),
            SlotViews(
                R.id.bat_slot_4, R.id.bat_progress_4, R.id.bat_icon_4,
                R.id.bat_name_4, null, R.id.bat_bolt_4, R.id.bat_pct_4
            ),
            SlotViews(
                R.id.bat_slot_5, R.id.bat_progress_5, R.id.bat_icon_5,
                R.id.bat_name_5, null, R.id.bat_bolt_5, R.id.bat_pct_5
            )
        )

        fun updateSingleWidget(context: Context, appWidgetId: Int): Boolean {
            val manager = AppWidgetManager.getInstance(context)
            val snapshot = BatteryRepository.latestSnapshotOrNull() ?: BatteryRepository.readFast(context)
            return updateWidgets(context, manager, intArrayOf(appWidgetId), snapshot)
        }

        fun updateAllWidgets(context: Context, snapshot: UnifiedBatterySnapshot? = null) {
            val ids = BatteryWidgetCoordinator.getBatteryWidgetIds(context)
            if (ids.isEmpty()) return
            val manager = AppWidgetManager.getInstance(context)
            val resolved = snapshot ?: BatteryRepository.latestSnapshotOrNull() ?: BatteryRepository.readFast(context)
            updateWidgets(context, manager, ids, resolved)
        }

        private fun updateWidgets(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray,
            snapshot: UnifiedBatterySnapshot
        ): Boolean {
            val clickIntent = buildBatterySettingsPendingIntent(context)
            var allSucceeded = appWidgetIds.isNotEmpty()
            appWidgetIds.forEach { appWidgetId ->
                val config = BatteryWidgetPrefs.load(context, appWidgetId)
                val devices = snapshot.displayDevices(
                    includeBluetooth = config.showBluetoothDevices,
                    includeUnknownBattery = config.showUnknownBatteryDevices
                )
                val responsiveViews = buildResponsiveRemoteViews(context, devices, config, clickIntent)
                runCatching {
                    manager.updateAppWidget(appWidgetId, responsiveViews)
                }.onFailure { err ->
                    allSucceeded = false
                    DebugLogger.w(TAG, "updateAppWidget failed id=$appWidgetId err=${err.javaClass.simpleName}")
                }
            }
            if (allSucceeded) {
                BatteryRepository.markRendered(
                    snapshot,
                    includeBluetooth = BatteryWidgetCoordinator.hasBluetoothDemand(context)
                )
            }
            maybePublishDynamicPreview(context, manager)
            return allSucceeded
        }

        internal fun buildResponsiveRemoteViews(
            context: Context,
            devices: List<BatteryDeviceSnapshot>,
            config: BatteryWidgetConfig,
            clickIntent: PendingIntent
        ): RemoteViews {
            // I16: Build DISTINCT RemoteViews instances for every size entry (never share a mutable instance).
            val rv2x1 = build2x1(context, devices, config, clickIntent)
            val rv4x1 = build4x1(context, devices, config, clickIntent)
            val view2x2 = when (config.layoutStyle) {
                BatteryLayoutStyle.TYPE_B_LIST -> build4x2(context, devices, config, clickIntent, compactNoNames = true)
                BatteryLayoutStyle.TYPE_A_GRID, BatteryLayoutStyle.AUTO -> build2x2(context, devices, config, clickIntent)
            }
            val view4x2 = when (config.layoutStyle) {
                BatteryLayoutStyle.TYPE_A_GRID -> build2x2(context, devices, config, clickIntent)
                BatteryLayoutStyle.TYPE_B_LIST, BatteryLayoutStyle.AUTO -> build4x2(context, devices, config, clickIntent, compactNoNames = false)
            }
            val rv5x2 = build5x2(context, devices, config, clickIntent)

            // I17: Use >=110dp height threshold for 2-row/4-row layouts so Type B list is never crushed.
            return RemoteViews(
                mapOf(
                    SizeF(48f, 48f) to rv2x1,
                    SizeF(48f, 110f) to view2x2,
                    SizeF(220f, 48f) to rv4x1,
                    SizeF(220f, 110f) to view4x2,
                    SizeF(320f, 110f) to rv5x2
                )
            )
        }

        private fun build2x1(
            context: Context,
            devices: List<BatteryDeviceSnapshot>,
            config: BatteryWidgetConfig,
            clickIntent: PendingIntent
        ): RemoteViews {
            val rv = RemoteViews(context.packageName, R.layout.widget_m3_battery_2x1)
            rv.setOnClickPendingIntent(R.id.bat_root, clickIntent)
            val visible = devices.take(2)
            val single = visible.size == 1

            bindSlot(context, rv, SLOTS[0], visible[0], config, showName = single, showStatus = false)
            if (visible.size >= 2) {
                bindSlot(context, rv, SLOTS[1], visible[1], config, showName = false, showStatus = false)
            } else {
                rv.setViewVisibility(SLOTS[1].containerId, View.GONE)
            }
            return rv
        }

        private fun build2x2(
            context: Context,
            devices: List<BatteryDeviceSnapshot>,
            config: BatteryWidgetConfig,
            clickIntent: PendingIntent
        ): RemoteViews {
            val rv = RemoteViews(context.packageName, R.layout.widget_m3_battery_2x2)
            rv.setOnClickPendingIntent(R.id.bat_root, clickIntent)
            val visible = devices.take(4)

            when (visible.size) {
                1 -> {
                    bindSlot(context, rv, SLOTS[0], visible[0], config, showName = true, showStatus = true)
                    rv.setViewVisibility(SLOTS[1].containerId, View.GONE)
                    rv.setViewVisibility(R.id.bat_row_1, View.GONE)
                }
                2 -> {
                    bindSlot(context, rv, SLOTS[0], visible[0], config, showName = true, showStatus = false)
                    rv.setViewVisibility(SLOTS[1].containerId, View.GONE)
                    rv.setViewVisibility(R.id.bat_row_1, View.VISIBLE)
                    bindSlot(context, rv, SLOTS[2], visible[1], config, showName = true, showStatus = false)
                    rv.setViewVisibility(SLOTS[3].containerId, View.GONE)
                }
                3 -> {
                    bindSlot(context, rv, SLOTS[0], visible[0], config, showName = true, showStatus = false)
                    rv.setViewVisibility(SLOTS[1].containerId, View.GONE)
                    rv.setViewVisibility(R.id.bat_row_1, View.VISIBLE)
                    bindSlot(context, rv, SLOTS[2], visible[1], config, showName = false, showStatus = false)
                    bindSlot(context, rv, SLOTS[3], visible[2], config, showName = false, showStatus = false)
                }
                else -> {
                    rv.setViewVisibility(R.id.bat_row_1, View.VISIBLE)
                    bindSlot(context, rv, SLOTS[0], visible[0], config, showName = false, showStatus = false)
                    bindSlot(context, rv, SLOTS[1], visible[1], config, showName = false, showStatus = false)
                    bindSlot(context, rv, SLOTS[2], visible[2], config, showName = false, showStatus = false)
                    bindSlot(context, rv, SLOTS[3], visible[3], config, showName = false, showStatus = false)
                }
            }
            return rv
        }

        private fun build4x1(
            context: Context,
            devices: List<BatteryDeviceSnapshot>,
            config: BatteryWidgetConfig,
            clickIntent: PendingIntent
        ): RemoteViews {
            val rv = RemoteViews(context.packageName, R.layout.widget_m3_battery_4x1)
            rv.setOnClickPendingIntent(R.id.bat_root, clickIntent)
            val visible = devices.take(4)
            val showNames = visible.size <= 2

            for (i in 0 until 4) {
                val slot = SLOTS[i]
                if (i < visible.size) {
                    bindSlot(context, rv, slot, visible[i], config, showName = showNames, showStatus = false)
                } else {
                    rv.setViewVisibility(slot.containerId, View.GONE)
                }
            }
            return rv
        }

        private fun build4x2(
            context: Context,
            devices: List<BatteryDeviceSnapshot>,
            config: BatteryWidgetConfig,
            clickIntent: PendingIntent,
            compactNoNames: Boolean = false
        ): RemoteViews {
            val rv = RemoteViews(context.packageName, R.layout.widget_m3_battery_4x2)
            rv.setOnClickPendingIntent(R.id.bat_root, clickIntent)
            val visible = devices.take(4)
            val single = visible.size == 1

            for (i in 0 until 4) {
                val slot = SLOTS[i]
                if (i < visible.size) {
                    bindSlot(
                        context = context,
                        rv = rv,
                        slot = slot,
                        device = visible[i],
                        config = config,
                        showName = !compactNoNames,
                        keepNameSpacerWhenHidden = compactNoNames,
                        showStatus = single && i == 0 && !compactNoNames
                    )
                } else {
                    rv.setViewVisibility(slot.containerId, View.GONE)
                }
            }
            return rv
        }

        private fun build5x2(
            context: Context,
            devices: List<BatteryDeviceSnapshot>,
            config: BatteryWidgetConfig,
            clickIntent: PendingIntent
        ): RemoteViews {
            val rv = RemoteViews(context.packageName, R.layout.widget_m3_battery_5x2)
            rv.setOnClickPendingIntent(R.id.bat_root, clickIntent)
            val visible = devices.take(6)

            when (visible.size) {
                1 -> {
                    bindSlot(context, rv, SLOTS[0], visible[0], config, showName = true, showStatus = true)
                    rv.setViewVisibility(SLOTS[1].containerId, View.GONE)
                    rv.setViewVisibility(R.id.bat_row_1, View.GONE)
                    rv.setViewVisibility(R.id.bat_row_2, View.GONE)
                }
                2 -> {
                    bindSlot(context, rv, SLOTS[0], visible[0], config, showName = true, showStatus = false)
                    rv.setViewVisibility(SLOTS[1].containerId, View.GONE)
                    rv.setViewVisibility(R.id.bat_row_1, View.VISIBLE)
                    bindSlot(context, rv, SLOTS[2], visible[1], config, showName = true, showStatus = false)
                    rv.setViewVisibility(SLOTS[3].containerId, View.GONE)
                    rv.setViewVisibility(R.id.bat_row_2, View.GONE)
                }
                3 -> {
                    bindSlot(context, rv, SLOTS[0], visible[0], config, showName = true, showStatus = false)
                    rv.setViewVisibility(SLOTS[1].containerId, View.GONE)
                    rv.setViewVisibility(R.id.bat_row_1, View.VISIBLE)
                    bindSlot(context, rv, SLOTS[2], visible[1], config, showName = true, showStatus = false)
                    rv.setViewVisibility(SLOTS[3].containerId, View.GONE)
                    rv.setViewVisibility(R.id.bat_row_2, View.VISIBLE)
                    bindSlot(context, rv, SLOTS[4], visible[2], config, showName = true, showStatus = false)
                    rv.setViewVisibility(SLOTS[5].containerId, View.GONE)
                }
                4 -> {
                    rv.setViewVisibility(R.id.bat_row_1, View.VISIBLE)
                    rv.setViewVisibility(R.id.bat_row_2, View.GONE)
                    bindSlot(context, rv, SLOTS[0], visible[0], config, showName = true, showStatus = false)
                    bindSlot(context, rv, SLOTS[1], visible[1], config, showName = true, showStatus = false)
                    bindSlot(context, rv, SLOTS[2], visible[2], config, showName = true, showStatus = false)
                    bindSlot(context, rv, SLOTS[3], visible[3], config, showName = true, showStatus = false)
                }
                else -> {
                    rv.setViewVisibility(R.id.bat_row_1, View.VISIBLE)
                    rv.setViewVisibility(R.id.bat_row_2, View.VISIBLE)
                    for (i in 0 until 6) {
                        if (i < visible.size) {
                            bindSlot(context, rv, SLOTS[i], visible[i], config, showName = true, showStatus = false)
                        } else {
                            rv.setViewVisibility(SLOTS[i].containerId, View.GONE)
                        }
                    }
                }
            }
            return rv
        }

        private fun bindSlot(
            context: Context,
            rv: RemoteViews,
            slot: SlotViews,
            device: BatteryDeviceSnapshot,
            config: BatteryWidgetConfig,
            showName: Boolean,
            showStatus: Boolean,
            keepNameSpacerWhenHidden: Boolean = false
        ) {
            rv.setViewVisibility(slot.containerId, View.VISIBLE)
            rv.setViewOutlinePreferredRadius(slot.containerId, TILE_CORNER_RADIUS_DP, TypedValue.COMPLEX_UNIT_DIP)

            val (fillColorRes, onFillColorRes) = resolveSlotColors(device, config.accentStyle)
            val progress = device.batteryLevel?.coerceIn(0, 100) ?: 0

            rv.setProgressBar(slot.progressId, 100, progress, false)
            rv.setColorStateList(slot.progressId, "setProgressTintList", fillColorRes)
            rv.setColorStateList(slot.progressId, "setProgressBackgroundTintList", R.color.m3_bat_track_bg)

            rv.setImageViewResource(slot.iconId, iconForDeviceType(device.deviceType))
            rv.setColorStateList(slot.iconId, "setImageTintList", onFillColorRes)

            val pctText = device.batteryLevel?.let { "$it%" }
                ?: context.getString(R.string.m3_battery_unknown_short)
            rv.setTextViewText(slot.pctId, pctText)
            rv.setColorStateList(slot.pctId, "setTextColor", onFillColorRes)

            if (showName) {
                rv.setViewVisibility(slot.nameId, View.VISIBLE)
                val label = if (device.isLocalPhone && device.displayName.isBlank()) {
                    context.getString(R.string.m3_battery_this_device)
                } else {
                    device.displayName
                }
                rv.setTextViewText(slot.nameId, label)
                rv.setColorStateList(slot.nameId, "setTextColor", onFillColorRes)
            } else if (keepNameSpacerWhenHidden) {
                rv.setViewVisibility(slot.nameId, View.VISIBLE)
                rv.setTextViewText(slot.nameId, "")
            } else {
                rv.setViewVisibility(slot.nameId, View.GONE)
            }

            if (slot.statusId != null) {
                val statusText = when {
                    !showStatus -> null
                    device.isCharging == true -> context.getString(R.string.m3_battery_status_charging)
                    device.isPowerSaveMode -> context.getString(R.string.m3_battery_status_power_saver)
                    device.isLowBattery -> context.getString(R.string.m3_battery_status_low)
                    else -> null
                }
                if (statusText != null) {
                    rv.setViewVisibility(slot.statusId, View.VISIBLE)
                    rv.setTextViewText(slot.statusId, statusText)
                    rv.setColorStateList(slot.statusId, "setTextColor", onFillColorRes)
                } else {
                    rv.setViewVisibility(slot.statusId, View.GONE)
                }
            }

            when {
                device.isCharging == true -> {
                    rv.setViewVisibility(slot.boltId, View.VISIBLE)
                    rv.setImageViewResource(slot.boltId, R.drawable.ic_m3_bat_bolt)
                    rv.setColorStateList(slot.boltId, "setImageTintList", onFillColorRes)
                }
                device.isPowerSaveMode -> {
                    rv.setViewVisibility(slot.boltId, View.VISIBLE)
                    rv.setImageViewResource(slot.boltId, R.drawable.ic_m3_bat_saver)
                    rv.setColorStateList(slot.boltId, "setImageTintList", onFillColorRes)
                }
                else -> {
                    rv.setViewVisibility(slot.boltId, View.GONE)
                }
            }
        }

        private fun resolveSlotColors(
            device: BatteryDeviceSnapshot,
            style: BatteryAccentStyle
        ): Pair<Int, Int> {
            if (device.batteryLevel == null) {
                return R.color.m3_bat_track_bg to R.color.m3_bat_on_surface
            }
            if (device.isLowBattery) {
                return R.color.m3_bat_low_fill to R.color.m3_bat_low_on_fill
            }
            if (device.isLocalPhone || style == BatteryAccentStyle.UNIFORM_PRIMARY) {
                return R.color.m3_bat_phone_fill to R.color.m3_bat_phone_on_fill
            }
            return when (style) {
                BatteryAccentStyle.TERTIARY_ACCESSORIES ->
                    R.color.m3_bat_tertiary_fill to R.color.m3_bat_tertiary_on_fill
                else ->
                    R.color.m3_bat_accessory_fill to R.color.m3_bat_accessory_on_fill
            }
        }

        @DrawableRes
        fun iconForDeviceType(type: BatteryDeviceType): Int = when (type) {
            BatteryDeviceType.PHONE -> R.drawable.ic_m3_bat_phone
            BatteryDeviceType.HEADPHONES,
            BatteryDeviceType.EARBUDS -> R.drawable.ic_m3_bat_headphones
            BatteryDeviceType.WATCH -> R.drawable.ic_m3_bat_watch
            BatteryDeviceType.SPEAKER -> R.drawable.ic_m3_bat_speaker
            BatteryDeviceType.KEYBOARD -> R.drawable.ic_m3_bat_keyboard
            BatteryDeviceType.MOUSE -> R.drawable.ic_m3_bat_mouse
            BatteryDeviceType.GAMEPAD -> R.drawable.ic_m3_bat_gamepad
            BatteryDeviceType.OTHER -> R.drawable.ic_m3_bat_bluetooth
        }

        private fun buildBatterySettingsPendingIntent(context: Context): PendingIntent {
            val pm = context.packageManager
            val batteryIntent = Intent(Intent.ACTION_POWER_USAGE_SUMMARY).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val resolved = if (batteryIntent.resolveActivity(pm) != null) {
                batteryIntent
            } else {
                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return PendingIntent.getActivity(
                context,
                3101,
                resolved,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        /**
         * I02: Publish a strictly static/sanitized sample preview via `setWidgetPreview`
         * so live user battery levels and Bluetooth device names are never leaked to the launcher picker.
         */
        private fun maybePublishDynamicPreview(
            context: Context,
            manager: AppWidgetManager
        ) {
            val now = System.currentTimeMillis()
            if (now - lastPreviewPublishMs < PREVIEW_THROTTLE_MS) return
            lastPreviewPublishMs = now
            val defaultConfig = BatteryWidgetConfig()
            val sampleDevices = listOf(
                BatteryDeviceSnapshot(
                    ephemeralDeviceKey = "sample_phone",
                    isLocalPhone = true,
                    deviceType = BatteryDeviceType.PHONE,
                    displayName = context.getString(R.string.m3_battery_this_device),
                    batteryLevel = 86,
                    isCharging = false,
                    isConnected = true,
                    source = BatteryDataSource.LOCAL_SYSTEM,
                    availability = BatteryAvailability.AVAILABLE,
                    lastUpdatedEpochMs = now
                ),
                BatteryDeviceSnapshot(
                    ephemeralDeviceKey = "sample_audio",
                    isLocalPhone = false,
                    deviceType = BatteryDeviceType.HEADPHONES,
                    displayName = context.getString(R.string.m3_battery_unknown_device),
                    batteryLevel = 74,
                    isCharging = null,
                    isConnected = true,
                    source = BatteryDataSource.BT_SYSTEM_CACHE,
                    availability = BatteryAvailability.AVAILABLE,
                    lastUpdatedEpochMs = now
                )
            )
            val previewRv = build4x2(
                context = context,
                devices = sampleDevices,
                config = defaultConfig,
                clickIntent = buildBatterySettingsPendingIntent(context)
            )
            runCatching {
                manager.setWidgetPreview(
                    ComponentName(context, BatteryWidget::class.java),
                    AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,
                    previewRv
                )
            }
        }
    }
}
