package com.tommasoberlose.anotherwidget.helpers

import android.content.Context
import com.tommasoberlose.anotherwidget.AWApplication
import com.tommasoberlose.anotherwidget.core.location.LocationWorkPolicy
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

    private val writeLock = Any()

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
        synchronized(writeLock) {
            Preferences.customLocationLat = latitude.toString()
            Preferences.customLocationLon = longitude.toString()
            Preferences.lastLocationTimestamp = if (fixTime > 0) fixTime else System.currentTimeMillis()
        }

        DebugLogger.d("LocationCache",
            "write lat=$latitude lon=$longitude source=$source locationTime=$fixTime" +
                if (flowId.isEmpty()) "" else " flow=$flowId")
    }

    /**
     * Atomically verifies manual mode is still off and `weatherConfigGeneration` is unchanged
     * before writing an automatic location fix so a late auto fix never clobbers a manual city (B02).
     */
    fun saveAutoLocationIfUnchanged(
        context: Context,
        latitude: Double,
        longitude: Double,
        fixTime: Long,
        capturedGeneration: Long,
        source: String = "unknown",
        flowId: String = ""
    ): Boolean {
        val writeAction: () -> Boolean = {
            if (LocationWorkPolicy.shouldBypassLocationService(Preferences.customLocationAdd) ||
                WeatherRefreshController.currentGeneration(context) != capturedGeneration
            ) {
                DebugLogger.d("LocationCache", "discard auto write reason=config_changed_or_manual flow=$flowId")
                false
            } else {
                Preferences.customLocationLat = latitude.toString()
                Preferences.customLocationLon = longitude.toString()
                Preferences.lastLocationTimestamp = if (fixTime > 0) fixTime else System.currentTimeMillis()
                true
            }
        }
        val settingsRepo = AWApplication.containerOrNull?.settingsRepository
        val saved = if (settingsRepo != null) {
            settingsRepo.runWriteLocked(writeAction)
        } else {
            synchronized(writeLock) { writeAction() }
        }
        if (saved) {
            DebugLogger.d("LocationCache",
                "write lat=$latitude lon=$longitude source=$source locationTime=$fixTime" +
                    if (flowId.isEmpty()) "" else " flow=$flowId")
        }
        return saved
    }

    /** Invalidates any in-flight weather refresh when location configuration changes. */
    fun invalidateWeatherConfig(context: Context? = null): Long =
        WeatherRefreshController.invalidateConfig(context)
}
