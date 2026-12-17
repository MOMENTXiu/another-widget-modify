package com.tommasoberlose.anotherwidget.core.battery

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.appwidget.AppWidgetManager
import android.bluetooth.BluetoothAssignedNumbers
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tommasoberlose.anotherwidget.helpers.DebugLogger
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Coordinates zero-FGS, event-driven updates for all active `BatteryWidget` instances:
 * 1. Manifest-exempted `ACTION_ACL_CONNECTED` / `ACTION_ACL_DISCONNECTED` ([BatteryBluetoothReceiver]).
 * 2. `JobScheduler` charging-state jobs ([BatteryChargingJobService], IDs 1106/1107).
 * 3. Process-scoped dynamic receiver ([BatteryProcessMonitor]) while the app process is alive.
 * 4. Low-frequency 30-min WorkManager safety net ([BatteryReconcileWorker]), skipped during screen-off
 *    and cancelled immediately when zero Battery Widgets exist.
 */
object BatteryWidgetCoordinator {

    const val CLASS_BATTERY_WIDGET =
        "com.tommasoberlose.anotherwidget.ui.widgets.battery.BatteryWidget"
    const val ACTION_BATTERY_WIDGET_SYNC =
        "com.tommasoberlose.anotherwidget.action.BATTERY_WIDGET_SYNC"

    private const val TAG = "BatteryCoordinator"

    fun getBatteryWidgetIds(context: Context): IntArray {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        return runCatching {
            manager.getAppWidgetIds(ComponentName(appContext, CLASS_BATTERY_WIDGET))
        }.getOrDefault(IntArray(0))
    }

    fun hasActiveBatteryWidgets(context: Context): Boolean = getBatteryWidgetIds(context).isNotEmpty()

    /** True if at least one active Battery Widget has Bluetooth peripheral display enabled (I14). */
    fun hasBluetoothDemand(context: Context): Boolean {
        val appContext = context.applicationContext
        val ids = getBatteryWidgetIds(appContext)
        if (ids.isEmpty()) return false
        return ids.any { id ->
            com.tommasoberlose.anotherwidget.ui.widgets.battery.BatteryWidgetPrefs.load(appContext, id).showBluetoothDevices
        }
    }

    fun ensureActive(context: Context) {
        val appContext = context.applicationContext
        if (!hasActiveBatteryWidgets(appContext)) {
            stopAll(appContext)
            return
        }
        BatteryProcessMonitor.register(appContext)
        BatteryChargingJobService.schedule(appContext)
        BatteryReconcileWorker.schedulePeriodic(appContext)
    }

    fun stopAll(context: Context) {
        val appContext = context.applicationContext
        BatteryProcessMonitor.unregister(appContext)
        BatteryChargingJobService.cancel(appContext)
        BatteryReconcileWorker.cancel(appContext)
    }

    fun broadcastWidgetRedraw(context: Context, reason: String) {
        val appContext = context.applicationContext
        val ids = getBatteryWidgetIds(appContext)
        if (ids.isEmpty()) return
        DebugLogger.d(TAG, "redraw broadcast reason=$reason count=${ids.size}")
        val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).apply {
            component = ComponentName(appContext, CLASS_BATTERY_WIDGET)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
        }
        appContext.sendBroadcast(intent)
    }
}

/**
 * Process-scoped dynamic receiver active only while the app process is alive and at least one
 * Battery Widget is placed. Captures real-time local battery %, Battery Saver, passive BT battery
 * broadcasts, and public HFP vendor battery events with zero WakeLocks or foreground services.
 */
object BatteryProcessMonitor {

    private const val TAG = "BatteryProcessMonitor"
    private const val ACTION_BT_BATTERY_LEVEL_CHANGED =
        "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
    private const val EXTRA_BT_BATTERY_LEVEL =
        "android.bluetooth.device.extra.BATTERY_LEVEL"

    private val lock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var registered = false

    @Volatile
    private var lastLocalPercent = -1

    @Volatile
    private var lastLocalCharging: Boolean? = null

    @Volatile
    private var lastPowerSave: Boolean? = null

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!BatteryWidgetCoordinator.hasActiveBatteryWidgets(context)) {
                unregister(context)
                return
            }
            when (intent.action) {
                Intent.ACTION_BATTERY_CHANGED -> {
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                    val pct = if (level >= 0) ((level * 100) / scale).coerceIn(0, 100) else -1
                    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
                    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                        (plugged > 0 && status != BatteryManager.BATTERY_STATUS_DISCHARGING)

                    if (pct != lastLocalPercent || charging != lastLocalCharging) {
                        lastLocalPercent = pct
                        lastLocalCharging = charging
                        BatteryRepository.readFast(context)
                        BatteryWidgetCoordinator.broadcastWidgetRedraw(context, "battery_changed")
                    }
                }

                PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> {
                    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                    val powerSave = pm?.isPowerSaveMode == true
                    if (powerSave != lastPowerSave) {
                        lastPowerSave = powerSave
                        BatteryRepository.readFast(context)
                        BatteryWidgetCoordinator.broadcastWidgetRedraw(context, "power_save_changed")
                    }
                }

                ACTION_BT_BATTERY_LEVEL_CHANGED -> {
                    val device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    val level = intent.getIntExtra(EXTRA_BT_BATTERY_LEVEL, -1)
                    if (device != null && level in 0..100) {
                        BluetoothBatteryProvider.recordPassiveBatteryLevel(
                            rawAddress = device.address,
                            percent = level,
                            source = BatteryDataSource.BT_SYSTEM_BROADCAST
                        )
                        triggerAsyncRefresh(context, allowBle = false, reason = "bt_battery_broadcast")
                    }
                }

                BluetoothHeadset.ACTION_VENDOR_SPECIFIC_HEADSET_EVENT -> {
                    val device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    val cmd = intent.getStringExtra(BluetoothHeadset.EXTRA_VENDOR_SPECIFIC_HEADSET_EVENT_CMD)
                    @Suppress("DEPRECATION")
                    val args = intent.extras?.get(BluetoothHeadset.EXTRA_VENDOR_SPECIFIC_HEADSET_EVENT_ARGS) as? Array<*>
                    val pct = BatteryDomainRules.parseHfpVendorBatteryPercent(cmd, args)
                    if (device != null && pct != null) {
                        BluetoothBatteryProvider.recordPassiveBatteryLevel(
                            rawAddress = device.address,
                            percent = pct,
                            source = BatteryDataSource.BT_HFP_VENDOR_EVENT
                        )
                        triggerAsyncRefresh(context, allowBle = false, reason = "bt_hfp_vendor")
                    }
                }
            }
        }
    }

    fun register(context: Context) {
        synchronized(lock) {
            if (registered) return
            val appContext = context.applicationContext
            val localFilter = IntentFilter().apply {
                addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
                addAction(ACTION_BT_BATTERY_LEVEL_CHANGED)
            }
            val hfpFilter = IntentFilter(BluetoothHeadset.ACTION_VENDOR_SPECIFIC_HEADSET_EVENT).apply {
                addCategory("${BluetoothHeadset.VENDOR_SPECIFIC_HEADSET_EVENT_COMPANY_ID_CATEGORY}.${BluetoothAssignedNumbers.APPLE}")
                addCategory("${BluetoothHeadset.VENDOR_SPECIFIC_HEADSET_EVENT_COMPANY_ID_CATEGORY}.${BluetoothAssignedNumbers.PLANTRONICS}")
            }
            runCatching {
                appContext.registerReceiver(receiver, localFilter, Context.RECEIVER_EXPORTED)
                appContext.registerReceiver(receiver, hfpFilter, Context.RECEIVER_EXPORTED)
                registered = true
                DebugLogger.d(TAG, "registered dynamic battery monitors")
            }
        }
    }

    fun unregister(context: Context) {
        synchronized(lock) {
            if (!registered) return
            runCatching { context.applicationContext.unregisterReceiver(receiver) }
            registered = false
            DebugLogger.d(TAG, "unregistered dynamic battery monitors")
        }
    }

    private fun triggerAsyncRefresh(context: Context, allowBle: Boolean, reason: String) {
        val appContext = context.applicationContext
        scope.launch {
            try {
                val (_, changed) = BatteryRepository.refresh(appContext, allowBoundedBleFallback = allowBle)
                if (changed) {
                    BatteryWidgetCoordinator.broadcastWidgetRedraw(appContext, reason)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                // Best-effort dynamic update.
            }
        }
    }
}

/**
 * Manifest-exempted receiver for Bluetooth ACL connect/disconnect and boot/package-replace events.
 * Wakes cleanly after process death with zero foreground service.
 */
class BatteryBluetoothReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        if (!BatteryWidgetCoordinator.hasActiveBatteryWidgets(appContext)) return

        when (intent.action) {
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                val device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                BluetoothBatteryProvider.onDeviceDisconnected(device?.address)
                BatteryWidgetCoordinator.ensureActive(appContext)
                BatteryReconcileWorker.enqueueImmediate(appContext, allowBle = false, reason = "acl_disconnected")
            }

            BluetoothDevice.ACTION_ACL_CONNECTED,
            BluetoothDevice.ACTION_ALIAS_CHANGED,
            BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                BatteryWidgetCoordinator.ensureActive(appContext)
                if (BatteryWidgetCoordinator.hasBluetoothDemand(appContext)) {
                    BatteryReconcileWorker.enqueueImmediate(appContext, allowBle = true, reason = "bt_acl_event")
                }
            }

            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                BatteryWidgetCoordinator.ensureActive(appContext)
                BatteryReconcileWorker.enqueueImmediate(appContext, allowBle = false, reason = "boot_or_replace")
            }
        }
    }
}

/**
 * Reliable Android 8–17 charging-state trigger using `JobScheduler.setRequiresCharging(true/false)`
 * so plug-in/unplug updates the Battery Widget even after process death.
 */
class BatteryChargingJobService : JobService() {

    override fun onStartJob(params: JobParameters): Boolean {
        val appContext = applicationContext
        if (!BatteryWidgetCoordinator.hasActiveBatteryWidgets(appContext)) {
            cancel(appContext)
            return false
        }
        BatteryProcessMonitor.register(appContext)
        BatteryRepository.readFast(appContext, includeBluetooth = false)
        BatteryWidgetCoordinator.broadcastWidgetRedraw(appContext, "charging_job_${params.jobId}")
        schedule(appContext)
        return false
    }

    override fun onStopJob(params: JobParameters): Boolean = false

    companion object {
        private const val JOB_ID_CHARGING = 1106
        private const val JOB_ID_NOT_CHARGING = 1107

        /**
         * Pure scheduling rule (B04): `JobInfo.Builder.setRequiresCharging(false)` removes the
         * charging constraint rather than requiring unplugged, so ONLY schedule a charging-edge
         * job when currently unplugged. Unplug transitions are handled by [BatteryProcessMonitor]
         * and bounded periodic reconciliation.
         */
        internal fun shouldScheduleChargingJob(isCurrentlyCharging: Boolean): Boolean = !isCurrentlyCharging

        fun schedule(context: Context) {
            val appContext = context.applicationContext
            val scheduler = appContext.getSystemService(JobScheduler::class.java) ?: return
            // Always cancel legacy 1107 so it can never self-rearm while plugged in (B04).
            scheduler.cancel(JOB_ID_NOT_CHARGING)

            val isCurrentlyCharging = LocalBatteryProvider.read(appContext).isCharging == true
            if (!shouldScheduleChargingJob(isCurrentlyCharging)) {
                scheduler.cancel(JOB_ID_CHARGING)
                return
            }

            val component = ComponentName(appContext, BatteryChargingJobService::class.java)
            val job = JobInfo.Builder(JOB_ID_CHARGING, component)
                .setRequiresCharging(true)
                .setPersisted(true)
                .build()
            runCatching { scheduler.schedule(job) }
        }

        fun cancel(context: Context) {
            val scheduler = context.applicationContext.getSystemService(JobScheduler::class.java) ?: return
            scheduler.cancel(JOB_ID_CHARGING)
            scheduler.cancel(JOB_ID_NOT_CHARGING)
        }
    }
}

/**
 * Low-frequency WorkManager reconciliation worker (30-min periodic safety net + one-shot BT sync).
 * Skips redundant work when screen is off during periodic ticks.
 */
class BatteryReconcileWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (isStopped) return Result.success()
        if (!BatteryWidgetCoordinator.hasActiveBatteryWidgets(applicationContext)) {
            BatteryWidgetCoordinator.stopAll(applicationContext)
            return Result.success()
        }

        val isPeriodic = inputData.getBoolean(KEY_IS_PERIODIC, false)
        val allowBle = inputData.getBoolean(KEY_ALLOW_BLE, false)
        val reason = inputData.getString(KEY_REASON) ?: "reconcile"

        if (isPeriodic) {
            val pm = applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm != null && !pm.isInteractive) {
                return Result.success()
            }
        }

        BatteryProcessMonitor.register(applicationContext)
        val (_, changed) = BatteryRepository.refresh(
            context = applicationContext,
            allowBoundedBleFallback = allowBle,
            forceMarkChanged = !isPeriodic
        )
        if (changed) {
            BatteryWidgetCoordinator.broadcastWidgetRedraw(applicationContext, reason)
        }
        return Result.success()
    }

    companion object {
        private const val UNIQUE_PERIODIC = "another_widget_battery_periodic"
        private const val UNIQUE_IMMEDIATE = "another_widget_battery_immediate"
        private const val KEY_IS_PERIODIC = "is_periodic"
        private const val KEY_ALLOW_BLE = "allow_ble"
        private const val KEY_REASON = "reason"

        fun schedulePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<BatteryReconcileWorker>(30, TimeUnit.MINUTES)
                .setInputData(
                    androidx.work.Data.Builder()
                        .putBoolean(KEY_IS_PERIODIC, true)
                        .putBoolean(KEY_ALLOW_BLE, false)
                        .putString(KEY_REASON, "periodic_reconcile")
                        .build()
                )
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(UNIQUE_PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun enqueueImmediate(context: Context, allowBle: Boolean, reason: String) {
            val request = OneTimeWorkRequestBuilder<BatteryReconcileWorker>()
                .setInputData(
                    androidx.work.Data.Builder()
                        .putBoolean(KEY_IS_PERIODIC, false)
                        .putBoolean(KEY_ALLOW_BLE, allowBle)
                        .putString(KEY_REASON, reason)
                        .build()
                )
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(UNIQUE_IMMEDIATE, ExistingWorkPolicy.REPLACE, request)
        }

        fun cancel(context: Context) {
            val wm = WorkManager.getInstance(context.applicationContext)
            wm.cancelUniqueWork(UNIQUE_PERIODIC)
            wm.cancelUniqueWork(UNIQUE_IMMEDIATE)
        }
    }
}
