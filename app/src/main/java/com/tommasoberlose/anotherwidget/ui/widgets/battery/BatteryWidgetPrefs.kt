package com.tommasoberlose.anotherwidget.ui.widgets.battery

import android.content.Context

enum class BatteryAccentStyle {
    PIXEL_DEFAULT,
    TERTIARY_ACCESSORIES,
    UNIFORM_PRIMARY
}

enum class BatteryLayoutStyle {
    AUTO,
    TYPE_A_GRID,
    TYPE_B_LIST
}

data class BatteryWidgetConfig(
    val showBluetoothDevices: Boolean = true,
    val showUnknownBatteryDevices: Boolean = false,
    val accentStyle: BatteryAccentStyle = BatteryAccentStyle.PIXEL_DEFAULT,
    val layoutStyle: BatteryLayoutStyle = BatteryLayoutStyle.AUTO
)

/**
 * Isolated per-instance preferences for `BatteryWidget`.
 * Stored in `m3_battery_widget_prefs.xml` (excluded from Auto Backup, never touching `Preferences.kt`).
 */
object BatteryWidgetPrefs {

    const val PREFS_FILE_NAME = "m3_battery_widget_prefs"

    private fun keyShowBt(id: Int) = "w_${id}_show_bt"
    private fun keyShowUnknown(id: Int) = "w_${id}_show_unknown"
    private fun keyAccent(id: Int) = "w_${id}_accent"
    private fun keyLayout(id: Int) = "w_${id}_layout"

    fun load(context: Context, appWidgetId: Int): BatteryWidgetConfig {
        val sp = context.applicationContext.getSharedPreferences(PREFS_FILE_NAME, Context.MODE_PRIVATE)
        val showBt = sp.getBoolean(keyShowBt(appWidgetId), true)
        val showUnknown = sp.getBoolean(keyShowUnknown(appWidgetId), false)
        val accentName = sp.getString(keyAccent(appWidgetId), BatteryAccentStyle.PIXEL_DEFAULT.name)
        val accent = runCatching {
            BatteryAccentStyle.valueOf(accentName ?: BatteryAccentStyle.PIXEL_DEFAULT.name)
        }.getOrDefault(BatteryAccentStyle.PIXEL_DEFAULT)
        val layoutName = sp.getString(keyLayout(appWidgetId), BatteryLayoutStyle.AUTO.name)
        val layout = runCatching {
            BatteryLayoutStyle.valueOf(layoutName ?: BatteryLayoutStyle.AUTO.name)
        }.getOrDefault(BatteryLayoutStyle.AUTO)
        return BatteryWidgetConfig(
            showBluetoothDevices = showBt,
            showUnknownBatteryDevices = showUnknown,
            accentStyle = accent,
            layoutStyle = layout
        )
    }

    fun save(context: Context, appWidgetId: Int, config: BatteryWidgetConfig) {
        val sp = context.applicationContext.getSharedPreferences(PREFS_FILE_NAME, Context.MODE_PRIVATE)
        sp.edit()
            .putBoolean(keyShowBt(appWidgetId), config.showBluetoothDevices)
            .putBoolean(keyShowUnknown(appWidgetId), config.showUnknownBatteryDevices)
            .putString(keyAccent(appWidgetId), config.accentStyle.name)
            .putString(keyLayout(appWidgetId), config.layoutStyle.name)
            .apply()
    }

    fun delete(context: Context, appWidgetId: Int) {
        val sp = context.applicationContext.getSharedPreferences(PREFS_FILE_NAME, Context.MODE_PRIVATE)
        sp.edit()
            .remove(keyShowBt(appWidgetId))
            .remove(keyShowUnknown(appWidgetId))
            .remove(keyAccent(appWidgetId))
            .remove(keyLayout(appWidgetId))
            .apply()
    }
}
