package com.tommasoberlose.anotherwidget.ui.widgets.weather

import android.content.Context
import android.content.SharedPreferences
import com.tommasoberlose.anotherwidget.core.location.LocationDisplayPrecision

enum class M3WeatherWidgetKind(val storageKey: String) {
    EXPRESSIVE("expressive"),
    COMPACT("compact"),
    EXTENDED("extended")
}

enum class ExpressiveShape(val storageKey: String) {
    SCALLOP("scallop"),
    COOKIE("cookie"),
    CLOVER("clover"),
    PILL("pill");

    companion object {
        val DEFAULT: ExpressiveShape = SCALLOP
        fun fromStorageKey(key: String?): ExpressiveShape =
            entries.firstOrNull { it.storageKey == key } ?: DEFAULT
    }
}

enum class M3ColorRole(val storageKey: String) {
    PRIMARY("primary"),
    SECONDARY("secondary"),
    SURFACE("surface");

    companion object {
        fun defaultFor(kind: M3WeatherWidgetKind): M3ColorRole = when (kind) {
            M3WeatherWidgetKind.EXPRESSIVE -> PRIMARY
            M3WeatherWidgetKind.COMPACT -> SURFACE
            M3WeatherWidgetKind.EXTENDED -> SURFACE
        }

        fun fromStorageKey(key: String?, kind: M3WeatherWidgetKind): M3ColorRole =
            entries.firstOrNull { it.storageKey == key } ?: defaultFor(kind)
    }
}

data class M3WidgetInstanceConfig(
    val appWidgetId: Int,
    val kind: M3WeatherWidgetKind,
    val shape: ExpressiveShape = ExpressiveShape.DEFAULT,
    val colorRole: M3ColorRole = M3ColorRole.defaultFor(kind),
    val displayPrecisionOverride: LocationDisplayPrecision? = null
)

/**
 * Per-instance configuration store for standalone Material 3 weather widgets.
 * Uses a dedicated SharedPreferences file (`m3_weather_widgets_prefs.xml`) so legacy
 * `Preferences.kt` keeps its exact 117-key contract untouched.
 */
object M3WeatherWidgetPrefs {

    const val PREFS_NAME = "m3_weather_widgets_prefs"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun shapeKey(id: Int) = "w_${id}_shape"
    private fun colorKey(id: Int) = "w_${id}_color"
    private fun displayPrecisionKey(id: Int) = "w_${id}_display_precision"

    fun load(context: Context, appWidgetId: Int, kind: M3WeatherWidgetKind): M3WidgetInstanceConfig {
        val sp = prefs(context)
        val shape = ExpressiveShape.fromStorageKey(sp.getString(shapeKey(appWidgetId), null))
        val color = M3ColorRole.fromStorageKey(sp.getString(colorKey(appWidgetId), null), kind)
        val overrideKey = sp.getString(displayPrecisionKey(appWidgetId), null)
        val displayOverride = overrideKey?.let { LocationDisplayPrecision.fromStorageKey(it) }
        return M3WidgetInstanceConfig(
            appWidgetId = appWidgetId,
            kind = kind,
            shape = shape,
            colorRole = color,
            displayPrecisionOverride = displayOverride
        )
    }

    fun save(context: Context, config: M3WidgetInstanceConfig) {
        val editor = prefs(context).edit()
            .putString(shapeKey(config.appWidgetId), config.shape.storageKey)
            .putString(colorKey(config.appWidgetId), config.colorRole.storageKey)
        if (config.displayPrecisionOverride != null) {
            editor.putString(displayPrecisionKey(config.appWidgetId), config.displayPrecisionOverride.storageKey)
        } else {
            editor.remove(displayPrecisionKey(config.appWidgetId))
        }
        editor.commit()
    }

    fun delete(context: Context, appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        val editor = prefs(context).edit()
        appWidgetIds.forEach { id ->
            editor.remove(shapeKey(id))
            editor.remove(colorKey(id))
            editor.remove(displayPrecisionKey(id))
        }
        editor.commit()
    }
}
