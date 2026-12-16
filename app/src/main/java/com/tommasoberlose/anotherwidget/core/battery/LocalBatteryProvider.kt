package com.tommasoberlose.anotherwidget.core.battery

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.tommasoberlose.anotherwidget.R

/**
 * Pure Public SDK reader for the host device's battery status, charging state, Battery Saver,
 * and estimated charge time remaining. Zero permissions required.
 */
object LocalBatteryProvider {

    const val LOCAL_PHONE_KEY = "local_phone"

    fun read(context: Context, nowMs: Long = System.currentTimeMillis()): BatteryDeviceSnapshot {
        val appContext = context.applicationContext
        val bm = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val sticky = runCatching {
            appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val capacity = readCapacityPercent(bm, sticky)
        val status = sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            ?: bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_STATUS)
            ?: BatteryManager.BATTERY_STATUS_UNKNOWN
        val plugged = sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0

        val isCharging = (bm?.isCharging == true) ||
            status == BatteryManager.BATTERY_STATUS_CHARGING ||
            (plugged > 0 && status != BatteryManager.BATTERY_STATUS_DISCHARGING)

        val chargeTimeRemaining = if (isCharging && bm != null) {
            runCatching { bm.computeChargeTimeRemaining() }.getOrNull()?.takeIf { it > 0L }
        } else {
            null
        }

        val isPowerSave = runCatching { pm?.isPowerSaveMode == true }.getOrDefault(false)
        val deviceName = resolveHostDeviceName(appContext)

        return BatteryDeviceSnapshot(
            ephemeralDeviceKey = LOCAL_PHONE_KEY,
            isLocalPhone = true,
            deviceType = BatteryDeviceType.PHONE,
            displayName = deviceName,
            batteryLevel = capacity,
            isCharging = isCharging,
            isPowerSaveMode = isPowerSave,
            chargeTimeRemainingMs = chargeTimeRemaining,
            isConnected = true,
            source = BatteryDataSource.LOCAL_SYSTEM,
            availability = if (capacity != null) BatteryAvailability.AVAILABLE else BatteryAvailability.UNKNOWN,
            lastUpdatedEpochMs = nowMs
        )
    }

    private fun readCapacityPercent(bm: BatteryManager?, sticky: Intent?): Int? {
        val prop = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        if (prop != null && prop in 0..100) return prop

        if (sticky != null) {
            val level = sticky.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = sticky.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level >= 0 && scale > 0) {
                return ((level * 100) / scale).coerceIn(0, 100)
            }
        }
        return null
    }

    private fun resolveHostDeviceName(context: Context): String {
        // 1. User-configured Bluetooth/device name via public SDK when BLUETOOTH_CONNECT is granted.
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            val btName = runCatching {
                val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                manager?.adapter?.name?.trim()?.takeIf { it.isNotEmpty() }
            }.getOrNull()
            if (btName != null) return btName
        }

        // 2. Public Settings.Global.DEVICE_NAME (custom name on Pixel/AOSP, marketing name on OEMs).
        val globalName = runCatching {
            Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
        }.getOrNull()
        if (globalName != null) return globalName

        // 3. Hardware model fallback, then localized "This device".
        return Build.MODEL?.trim()?.takeIf { it.isNotEmpty() }
            ?: context.getString(R.string.m3_battery_this_device)
    }
}
