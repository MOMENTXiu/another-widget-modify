package com.tommasoberlose.anotherwidget.helpers

import com.tommasoberlose.anotherwidget.core.weather.WeatherRefreshController
import com.tommasoberlose.anotherwidget.global.Constants
import com.tommasoberlose.anotherwidget.global.Preferences

/**
 * Cache policy for the last known coordinate.
 *
 * The timestamp is only the age of the fix: reaching the TTL means the location should be refreshed,
 * it never makes the stored coordinates unusable. An outdated coordinate is always preferable to
 * losing the weather.
 */
object LocationHelper {

    fun hasCachedLocation(): Boolean =
        Preferences.customLocationLat != "" && Preferences.customLocationLon != ""

    fun isCachedLocationFresh(): Boolean =
        hasCachedLocation() && System.currentTimeMillis() - Preferences.lastLocationTimestamp <= Constants.LOCATION_CACHE_TTL

    /** How old the stored fix is, in milliseconds; 0 when there is none. */
    fun ageMs(): Long =
        if (!hasCachedLocation()) 0L else System.currentTimeMillis() - Preferences.lastLocationTimestamp

    /** For the logs: how old the stored fix is, without leaking coordinates. */
    fun describeAge(): String {
        if (!hasCachedLocation()) return "no cached location"

        val minutes = ageMs() / 60_000
        return "age=${minutes}m"
    }

    fun saveLocation(latitude: Double, longitude: Double, fixTime: Long, source: String = "unknown", flowId: String = "") {
        Preferences.customLocationLat = latitude.toString()
        Preferences.customLocationLon = longitude.toString()
        Preferences.lastLocationTimestamp = if (fixTime > 0) fixTime else System.currentTimeMillis()

        DebugLogger.d("LocationCache",
            "write lat=$latitude lon=$longitude source=$source locationTime=$fixTime" +
                if (flowId.isEmpty()) "" else " flow=$flowId")
    }

    /** Invalidates any in-flight weather refresh when location configuration changes. */
    fun invalidateWeatherConfig(): Long = WeatherRefreshController.invalidateConfig()
}
