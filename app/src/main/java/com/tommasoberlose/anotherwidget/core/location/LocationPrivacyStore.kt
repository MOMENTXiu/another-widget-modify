package com.tommasoberlose.anotherwidget.core.location

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PrivacySettingsSnapshot(
    val privacyLevel: LocationPrivacyLevel = LocationPrivacyLevel.DEFAULT,
    val displayPrecision: LocationDisplayPrecision = LocationDisplayPrecision.DEFAULT,
    val lockedCellId: String = "",
    val cityLabel: String = "",
    val approximateLabel: String = "",
    val manualLocality: String = "",
    val manualAdminArea: String = ""
)

/**
 * Dedicated SharedPreferences store for Location Privacy settings and quantized state.
 *
 * Stored in `location_privacy_prefs.xml` (excluded from Android Auto Backup) so:
 * - Legacy `Preferences.kt` keeps its exact 117-key contract untouched.
 * - Raw GPS coordinates are NEVER persisted on disk — only quantized cell centers/IDs.
 * - Optional in-memory-only precise display label never touches disk.
 */
object LocationPrivacyStore {

    const val PREFS_NAME = "location_privacy_prefs"

    private const val KEY_PRIVACY_LEVEL = "privacy_level"
    private const val KEY_DISPLAY_PRECISION = "display_precision"
    private const val KEY_LOCKED_CELL_ID = "locked_cell_id"
    private const val KEY_LOCKED_CELL_LAT = "locked_cell_lat"
    private const val KEY_LOCKED_CELL_LON = "locked_cell_lon"
    private const val KEY_LOCKED_CELL_LEVEL = "locked_cell_level"
    private const val KEY_CITY_LABEL = "city_label"
    private const val KEY_APPROXIMATE_LABEL = "approximate_label"
    private const val KEY_MANUAL_LOCALITY = "manual_locality"
    private const val KEY_MANUAL_ADMIN_AREA = "manual_admin_area"
    private const val KEY_OFFICIAL_CITY_ID = "official_city_id"
    private const val KEY_OFFICIAL_CITY_CELL_ID = "official_city_cell_id"
    private const val KEY_OFFICIAL_CITY_LAT = "official_city_lat"
    private const val KEY_OFFICIAL_CITY_LON = "official_city_lon"

    private val lock = Any()
    private val _state = MutableStateFlow(PrivacySettingsSnapshot())
    val state: StateFlow<PrivacySettingsSnapshot> = _state.asStateFlow()

    // Ephemeral in-memory display label for users who explicitly opt into Precise widget display.
    // Never persisted to disk, never sent to weather providers, never logged.
    @Volatile
    private var inMemoryPreciseDisplayLabel: String = ""

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun refresh(context: Context): PrivacySettingsSnapshot {
        val snapshot = readSnapshot(context)
        _state.value = snapshot
        return snapshot
    }

    fun readSnapshot(context: Context): PrivacySettingsSnapshot = synchronized(lock) {
        val sp = prefs(context)
        PrivacySettingsSnapshot(
            privacyLevel = LocationPrivacyLevel.fromStorageKey(sp.getString(KEY_PRIVACY_LEVEL, null)),
            displayPrecision = LocationDisplayPrecision.fromStorageKey(sp.getString(KEY_DISPLAY_PRECISION, null)),
            lockedCellId = sp.getString(KEY_LOCKED_CELL_ID, "").orEmpty(),
            cityLabel = sp.getString(KEY_CITY_LABEL, "").orEmpty(),
            approximateLabel = sp.getString(KEY_APPROXIMATE_LABEL, "").orEmpty(),
            manualLocality = sp.getString(KEY_MANUAL_LOCALITY, "").orEmpty(),
            manualAdminArea = sp.getString(KEY_MANUAL_ADMIN_AREA, "").orEmpty()
        )
    }

    fun getPrivacyLevel(context: Context): LocationPrivacyLevel = synchronized(lock) {
        LocationPrivacyLevel.fromStorageKey(prefs(context).getString(KEY_PRIVACY_LEVEL, null))
    }

    fun setPrivacyLevel(context: Context, level: LocationPrivacyLevel) {
        synchronized(lock) {
            val sp = prefs(context)
            val previous = LocationPrivacyLevel.fromStorageKey(sp.getString(KEY_PRIVACY_LEVEL, null))
            val editor = sp.edit().putString(KEY_PRIVACY_LEVEL, level.storageKey)
            if (previous != level) {
                // Privacy level change invalidates the previously locked cell and official city anchor.
                editor
                    .remove(KEY_LOCKED_CELL_ID)
                    .remove(KEY_LOCKED_CELL_LAT)
                    .remove(KEY_LOCKED_CELL_LON)
                    .remove(KEY_LOCKED_CELL_LEVEL)
                    .remove(KEY_OFFICIAL_CITY_ID)
                    .remove(KEY_OFFICIAL_CITY_CELL_ID)
                    .remove(KEY_OFFICIAL_CITY_LAT)
                    .remove(KEY_OFFICIAL_CITY_LON)
            }
            editor.commit()
        }
        _state.value = readSnapshot(context)
    }

    fun getDisplayPrecision(context: Context): LocationDisplayPrecision = synchronized(lock) {
        LocationDisplayPrecision.fromStorageKey(prefs(context).getString(KEY_DISPLAY_PRECISION, null))
    }

    fun setDisplayPrecision(context: Context, precision: LocationDisplayPrecision) {
        synchronized(lock) {
            prefs(context).edit().putString(KEY_DISPLAY_PRECISION, precision.storageKey).commit()
            if (precision != LocationDisplayPrecision.PRECISE) {
                inMemoryPreciseDisplayLabel = ""
            }
        }
        _state.value = readSnapshot(context)
    }

    fun getLockedCell(context: Context): LockedPrivacyCell? = synchronized(lock) {
        val sp = prefs(context)
        val cellId = sp.getString(KEY_LOCKED_CELL_ID, "").orEmpty()
        val lat = sp.getString(KEY_LOCKED_CELL_LAT, "")?.toDoubleOrNull()
        val lon = sp.getString(KEY_LOCKED_CELL_LON, "")?.toDoubleOrNull()
        val levelKey = sp.getString(KEY_LOCKED_CELL_LEVEL, null)
        if (cellId.isBlank() || lat == null || lon == null || levelKey.isNullOrBlank()) {
            null
        } else {
            LockedPrivacyCell(
                cellId = cellId,
                centerLat = lat,
                centerLon = lon,
                level = LocationPrivacyLevel.fromStorageKey(levelKey)
            )
        }
    }

    fun saveLockedCell(context: Context, cell: LockedPrivacyCell) {
        synchronized(lock) {
            prefs(context).edit()
                .putString(KEY_LOCKED_CELL_ID, cell.cellId)
                .putString(KEY_LOCKED_CELL_LAT, cell.centerLat.toString())
                .putString(KEY_LOCKED_CELL_LON, cell.centerLon.toString())
                .putString(KEY_LOCKED_CELL_LEVEL, cell.level.storageKey)
                .commit()
        }
        _state.value = readSnapshot(context)
    }

    fun clearLockedCell(context: Context) {
        synchronized(lock) {
            prefs(context).edit()
                .remove(KEY_LOCKED_CELL_ID)
                .remove(KEY_LOCKED_CELL_LAT)
                .remove(KEY_LOCKED_CELL_LON)
                .remove(KEY_LOCKED_CELL_LEVEL)
                .commit()
        }
        _state.value = readSnapshot(context)
    }

    fun saveRegionDisplayLabels(context: Context, cityLabel: String, approximateLabel: String) {
        synchronized(lock) {
            prefs(context).edit()
                .putString(KEY_CITY_LABEL, cityLabel.trim())
                .putString(KEY_APPROXIMATE_LABEL, approximateLabel.trim())
                .commit()
        }
        _state.value = readSnapshot(context)
    }

    fun setInMemoryPreciseDisplayLabel(label: String) {
        inMemoryPreciseDisplayLabel = label.trim()
    }

    fun getInMemoryPreciseDisplayLabel(): String = inMemoryPreciseDisplayLabel

    fun saveManualStructuredLabels(context: Context, locality: String, adminArea: String) {
        synchronized(lock) {
            prefs(context).edit()
                .putString(KEY_MANUAL_LOCALITY, locality.trim())
                .putString(KEY_MANUAL_ADMIN_AREA, adminArea.trim())
                .commit()
        }
        _state.value = readSnapshot(context)
    }

    fun clearManualStructuredLabels(context: Context) {
        synchronized(lock) {
            prefs(context).edit()
                .remove(KEY_MANUAL_LOCALITY)
                .remove(KEY_MANUAL_ADMIN_AREA)
                .commit()
        }
        _state.value = readSnapshot(context)
    }

    fun saveOfficialCityCenter(
        context: Context,
        regionId: String,
        originCellId: String,
        cityLat: Double,
        cityLon: Double
    ) {
        if (regionId.isBlank()) return
        synchronized(lock) {
            prefs(context).edit()
                .putString(KEY_OFFICIAL_CITY_ID, regionId)
                .putString(KEY_OFFICIAL_CITY_CELL_ID, originCellId)
                .putString(KEY_OFFICIAL_CITY_LAT, cityLat.toString())
                .putString(KEY_OFFICIAL_CITY_LON, cityLon.toString())
                .commit()
        }
    }

    /**
     * Returns verified official QWeather city center coordinates ONLY if they were recorded
     * from a GeoAPI lookup for [expectedRegionId] AND (when supplied) [expectedCellId] (B02 / R2-I01).
     */
    fun getOfficialCityCenter(
        context: Context,
        expectedRegionId: String,
        expectedCellId: String = ""
    ): Pair<Double, Double>? = synchronized(lock) {
        if (expectedRegionId.isBlank()) return@synchronized null
        val sp = prefs(context)
        val storedId = sp.getString(KEY_OFFICIAL_CITY_ID, "").orEmpty()
        val storedCellId = sp.getString(KEY_OFFICIAL_CITY_CELL_ID, "").orEmpty()
        val lat = sp.getString(KEY_OFFICIAL_CITY_LAT, "")?.toDoubleOrNull()
        val lon = sp.getString(KEY_OFFICIAL_CITY_LON, "")?.toDoubleOrNull()
        val cellMatches = expectedCellId.isBlank() || storedCellId == expectedCellId
        if (storedId == expectedRegionId && cellMatches && lat != null && lon != null) lat to lon else null
    }

    fun clearOfficialCityCenter(context: Context) {
        synchronized(lock) {
            prefs(context).edit()
                .remove(KEY_OFFICIAL_CITY_ID)
                .remove(KEY_OFFICIAL_CITY_CELL_ID)
                .remove(KEY_OFFICIAL_CITY_LAT)
                .remove(KEY_OFFICIAL_CITY_LON)
                .commit()
        }
    }

    fun clearDisplayLabels(context: Context) {
        synchronized(lock) {
            inMemoryPreciseDisplayLabel = ""
            prefs(context).edit()
                .remove(KEY_CITY_LABEL)
                .remove(KEY_APPROXIMATE_LABEL)
                .commit()
        }
        _state.value = readSnapshot(context)
    }
}
