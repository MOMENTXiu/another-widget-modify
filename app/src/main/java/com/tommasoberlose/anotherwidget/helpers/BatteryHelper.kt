package com.tommasoberlose.anotherwidget.helpers

import android.content.Context
import android.content.Context.BATTERY_SERVICE
import android.os.BatteryManager
import com.tommasoberlose.anotherwidget.global.Preferences

object BatteryHelper {
    private const val LOW_BATTERY_THRESHOLD = 15

    fun updateBatteryInfo(context: Context) {
        val manager = context.getSystemService(BATTERY_SERVICE) as? BatteryManager ?: return
        val level = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        Preferences.isBatteryLevelLow = level in 1..LOW_BATTERY_THRESHOLD
        Preferences.isCharging = manager.isCharging
    }

    fun getBatteryLevel(context: Context): Int {
        val manager = context.getSystemService(BATTERY_SERVICE) as? BatteryManager ?: return 0
        return manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }
}
