package com.tommasoberlose.anotherwidget.helpers

import android.content.Context
import com.tommasoberlose.anotherwidget.AWApplication
import com.tommasoberlose.anotherwidget.core.location.LocationPrivacyEngine
import com.tommasoberlose.anotherwidget.core.location.LocationPrivacyLevel
import com.tommasoberlose.anotherwidget.core.location.LocationPrivacyStore
import com.tommasoberlose.anotherwidget.core.location.LocationWorkPolicy
import com.tommasoberlose.anotherwidget.core.location.WeatherQueryLocation
import com.tommasoberlose.anotherwidget.core.state.SettingsRepository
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

        DebugLogger.d(
            "LocationCache",
            "write source=$source locationTime=$fixTime" +
                if (flowId.isEmpty()) "" else " flow=$flowId"
        )
    }

    /**
     * Atomically verifies manual mode is still off and `weatherConfigGeneration` is unchanged
     * before writing a quantized automatic location fix so a late auto fix never clobbers a
     * manual city (B02). Callers must pass only quantized coordinates from [LocationPrivacyEngine].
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
            SettingsRepository.withPreferencesLock(writeAction)
        }
        if (saved) {
            DebugLogger.d(
                "LocationCache",
                "write source=$source locationTime=$fixTime" +
                    if (flowId.isEmpty()) "" else " flow=$flowId"
            )
        }
        return saved
    }

    /**
     * Resolves the currently stored coordinates through [LocationPrivacyEngine] into a
     * network-safe [WeatherQueryLocation]. Even if legacy persisted raw coordinates exist from an
     * earlier app version, they are quantized locally before any network call.
     */
    fun resolveStoredQueryLocation(context: Context): WeatherQueryLocation? {
        val lat = Preferences.customLocationLat.toDoubleOrNull() ?: return null
        val lon = Preferences.customLocationLon.toDoubleOrNull() ?: return null
        val manualAdd = Preferences.customLocationAdd
        if (LocationWorkPolicy.shouldBypassLocationService(manualAdd)) {
            return LocationPrivacyEngine.manualLocation(lat, lon, manualAdd)
        }
        val level = LocationPrivacyStore.getPrivacyLevel(context)
        val locked = LocationPrivacyStore.getLockedCell(context)
        if (level == LocationPrivacyLevel.CITY_ONLY) {
            val storedRegion = WeatherRegionStore.load()
            val officialCenter = storedRegion?.let {
                LocationPrivacyStore.getOfficialCityCenter(
                    context = context,
                    expectedRegionId = it.id,
                    expectedCellId = locked?.cellId.orEmpty()
                )
            }
            if (storedRegion != null && officialCenter != null) {
                return LocationPrivacyEngine.cityCenterLocation(
                    cityId = storedRegion.id,
                    cityLatitude = officialCenter.first,
                    cityLongitude = officialCenter.second
                )
            }
        }
        return LocationPrivacyEngine.quantize(
            rawLatitude = lat,
            rawLongitude = lon,
            level = level,
            previousCell = locked
        )
    }

    /** Invalidates any in-flight weather refresh when location configuration changes. */
    fun invalidateWeatherConfig(context: Context? = null): Long =
        WeatherRefreshController.invalidateConfig(context)
}
