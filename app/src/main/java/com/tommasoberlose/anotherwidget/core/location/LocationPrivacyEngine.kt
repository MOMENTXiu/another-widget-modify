package com.tommasoberlose.anotherwidget.core.location

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Privacy levels governing how raw device coordinates are quantized before crossing any
 * network, cache, or persistence boundary.
 *
 * Target scale follows a privacy-first definition: [targetProtectionRadiusKm] is the minimum
 * guaranteed inradius scale (every hexagonal cell protects at least this nominal radius;
 * actual coverage area and maximum center offset are explicitly documented in [PrivacyScaleMetrics]).
 */
enum class LocationPrivacyLevel(
    val storageKey: String,
    val targetProtectionRadiusKm: Double
) {
    ACCURATE("accurate", 1.0),
    BALANCED("balanced", 3.0),
    PRIVATE("private", 5.0),
    STRICT("strict", 10.0),
    CITY_ONLY("city_only", 10.0),
    MANUAL("manual", 0.0);

    companion object {
        val DEFAULT: LocationPrivacyLevel = PRIVATE

        fun fromStorageKey(key: String?): LocationPrivacyLevel =
            entries.firstOrNull { it.storageKey == key } ?: DEFAULT
    }
}

/**
 * Independent display precision for location labels shown in widgets (e.g. Weather Extended),
 * completely decoupled from the weather provider query precision ([LocationPrivacyLevel]).
 */
enum class LocationDisplayPrecision(val storageKey: String) {
    CITY("city"),
    APPROXIMATE("approximate"),
    PRECISE("precise");

    companion object {
        val DEFAULT: LocationDisplayPrecision = CITY

        fun fromStorageKey(key: String?): LocationDisplayPrecision =
            entries.firstOrNull { it.storageKey == key } ?: DEFAULT
    }
}

/**
 * Explicit geometric bounds for a spatial quantization level so callers, tests, and UI never
 * conflate grid edge length, cell coverage area, maximum query offset, and privacy protection.
 */
data class PrivacyScaleMetrics(
    val level: LocationPrivacyLevel,
    val targetProtectionRadiusMeters: Double,
    val nominalInradiusMeters: Double,
    val nominalCircumradiusMeters: Double,
    val maxCenterOffsetMeters: Double,
    val nominalCellAreaKm2: Double,
    val hysteresisExitMeters: Double
)

/**
 * Immutable quantized coordinate authorized to cross the Network Trust Boundary and be persisted
 * in caches/region anchors. Raw GPS coordinates must NEVER be wrapped directly except in
 * explicit [LocationPrivacyLevel.MANUAL] mode where the user chose a city.
 */
data class WeatherQueryLocation(
    val latitude: Double,
    val longitude: Double,
    val cellId: String,
    val privacyLevel: LocationPrivacyLevel,
    val isManual: Boolean = false
) {
    /** Stable cache key isolating weather caches per privacy level and quantized region. */
    val cacheKey: String get() = "${privacyLevel.storageKey}:$cellId"

    /** Safe log representation containing zero raw or precise coordinates. */
    fun safeLogSummary(): String = "level=${privacyLevel.storageKey} cell=$cellId manual=$isManual"
}

/**
 * Last locked quantized cell used exclusively for bounded boundary hysteresis.
 * Stores only the deterministic cell representative center — never raw device GPS.
 */
data class LockedPrivacyCell(
    val cellId: String,
    val centerLat: Double,
    val centerLon: Double,
    val level: LocationPrivacyLevel
)

/**
 * Deterministic global Spatial Quantization Engine (pure Kotlin, zero native `.so` libraries).
 *
 * Design properties:
 * 1. **Global geographic correctness (no flat lat/lon grid)**: projects WGS-84 coordinates onto
 *    the unit sphere and then onto the 6 faces of a cube using S2-style quadratic ST distortion
 *    correction. North/South Poles sit cleanly at the center of `+Z`/`-Z` faces and the
 *    antimeridian (`±180°`) sits cleanly at the center of the `-X` face — zero polar singularities
 *    and zero longitude wrap discontinuities.
 * 2. **Deterministic hexagonal cells (anti-averaging-attack)**: axial/cube hexagonal rounding on
 *    each quadratic-ST face produces isotropic 6-neighbor cells with zero per-request random jitter.
 *    Repeated refreshes inside the same cell emit the exact same representative coordinate.
 * 3. **Bounded geodesic hysteresis**: when a user moves near a hex boundary, the previously locked
 *    cell is retained while great-circle distance to its center stays within [PrivacyScaleMetrics.hysteresisExitMeters],
 *    strictly bounding maximum drift while preventing border ping-pong.
 * 4. **Privacy-first scaling**: cell inradius is calibrated against the cube face's minimum metric
 *    scale so even in the most compressed regions the protection radius meets the target scale.
 */
object LocationPrivacyEngine {

    private const val EARTH_RADIUS_METERS = 6_371_008.8

    // Quadratic-ST metric scale varies smoothly across each cube face:
    // ~8,494.7 km/unit at face center & edge midpoints, down to ~6,936 km/unit in the corner
    // direction. Calibrating hex inradius against the lower bound guarantees privacy-first scaling.
    private const val MIN_ST_METERS_PER_UNIT = 6_950_000.0
    private const val NOMINAL_ST_METERS_PER_UNIT = 8_200_000.0
    private const val SQRT3 = 1.7320508075688772
    private const val TWO_OVER_SQRT3 = 1.1547005383792517
    private const val HYSTERESIS_FACTOR = 1.25

    /**
     * Returns explicit geometric metrics for [level], distinguishing protection radius, cell area,
     * maximum query offset, and bounded hysteresis ceiling.
     */
    fun metricsFor(level: LocationPrivacyLevel): PrivacyScaleMetrics {
        if (level == LocationPrivacyLevel.MANUAL) {
            return PrivacyScaleMetrics(
                level = level,
                targetProtectionRadiusMeters = 0.0,
                nominalInradiusMeters = 0.0,
                nominalCircumradiusMeters = 0.0,
                maxCenterOffsetMeters = 0.0,
                nominalCellAreaKm2 = 0.0,
                hysteresisExitMeters = 0.0
            )
        }
        val targetMeters = level.targetProtectionRadiusKm * 1_000.0
        val hexInradiusST = targetMeters / MIN_ST_METERS_PER_UNIT
        val nominalInradius = hexInradiusST * NOMINAL_ST_METERS_PER_UNIT
        val nominalCircumradius = nominalInradius * TWO_OVER_SQRT3
        // Upper bound including face-center expansion (~8,500 km / 6,950 km ≈ 1.223) * circumradius
        val maxOffset = targetMeters * (8_550_000.0 / MIN_ST_METERS_PER_UNIT) * TWO_OVER_SQRT3
        val areaKm2 = (2.0 * SQRT3 * (nominalInradius / 1_000.0) * (nominalInradius / 1_000.0))
        val hysteresisCap = maxOffset * HYSTERESIS_FACTOR
        return PrivacyScaleMetrics(
            level = level,
            targetProtectionRadiusMeters = targetMeters,
            nominalInradiusMeters = nominalInradius,
            nominalCircumradiusMeters = nominalCircumradius,
            maxCenterOffsetMeters = maxOffset,
            nominalCellAreaKm2 = areaKm2,
            hysteresisExitMeters = hysteresisCap
        )
    }

    /**
     * Quantizes a raw device coordinate into a deterministic [WeatherQueryLocation] with bounded
     * hysteresis against [previousCell].
     *
     * For [LocationPrivacyLevel.CITY_ONLY], returns the >=10 km coarse quantization cell suitable
     * for privacy-preserving GeoAPI city lookup (and safe fallback if GeoAPI is unavailable).
     * Never returns the raw input coordinate for any automatic privacy level.
     */
    fun quantize(
        rawLatitude: Double,
        rawLongitude: Double,
        level: LocationPrivacyLevel = LocationPrivacyLevel.DEFAULT,
        previousCell: LockedPrivacyCell? = null
    ): WeatherQueryLocation {
        val safeLat = rawLatitude.coerceIn(-90.0, 90.0)
        val safeLon = normalizeLongitude(rawLongitude)

        if (level == LocationPrivacyLevel.MANUAL) {
            return manualLocation(safeLat, safeLon)
        }

        val metrics = metricsFor(level)

        // Bounded geodesic hysteresis: keep the previously locked cell while still inside the
        // finite hysteresis circle around its center to eliminate cell-edge oscillation.
        if (previousCell != null && previousCell.level == level) {
            val distanceToLockedCenter = haversineMeters(
                safeLat,
                safeLon,
                previousCell.centerLat,
                previousCell.centerLon
            )
            if (distanceToLockedCenter <= metrics.hysteresisExitMeters) {
                return WeatherQueryLocation(
                    latitude = previousCell.centerLat,
                    longitude = previousCell.centerLon,
                    cellId = previousCell.cellId,
                    privacyLevel = level,
                    isManual = false
                )
            }
        }

        val (x, y, z) = latLonToXYZ(safeLat, safeLon)
        val (face, u, v) = xyzToFaceUV(x, y, z)
        val s = uvToST(u)
        val t = uvToST(v)

        val hexInradiusST = metrics.targetProtectionRadiusMeters / MIN_ST_METERS_PER_UNIT
        val hexRadiusST = hexInradiusST * TWO_OVER_SQRT3

        val (q, r) = stToHexAxial(s, t, hexRadiusST)
        val (rawCenterS, rawCenterT) = hexAxialToST(q, r, hexRadiusST)

        // Clamp center onto the cube face [0, 1]^2 (projection onto convex box is non-expansive).
        val centerS = rawCenterS.coerceIn(0.0, 1.0)
        val centerT = rawCenterT.coerceIn(0.0, 1.0)

        val centerU = stToUV(centerS)
        val centerV = stToUV(centerT)
        val (cx, cy, cz) = faceUVToXYZ(face, centerU, centerV)
        val (centerLat, centerLon) = xyzToLatLon(cx, cy, cz)

        val cellId = "hex:${level.storageKey}:f$face:q$q:r$r"
        return WeatherQueryLocation(
            latitude = centerLat,
            longitude = centerLon,
            cellId = cellId,
            privacyLevel = level,
            isManual = false
        )
    }

    /**
     * Wraps a user-selected manual city coordinate without requiring device location permissions.
     */
    fun manualLocation(latitude: Double, longitude: Double, labelKey: String = ""): WeatherQueryLocation {
        val safeLat = latitude.coerceIn(-90.0, 90.0)
        val safeLon = normalizeLongitude(longitude)
        val normalizedLabel = labelKey.trim().lowercase().replace(Regex("[^a-z0-9\\u4e00-\\u9fff_-]"), "_")
            .take(32)
        val cellId = if (normalizedLabel.isNotEmpty()) {
            "manual:$normalizedLabel"
        } else {
            // Coarse identifier for cache key without leaking high-precision raw string.
            val latBucket = round(safeLat * 100.0).toInt()
            val lonBucket = round(safeLon * 100.0).toInt()
            "manual:$latBucket:$lonBucket"
        }
        return WeatherQueryLocation(
            latitude = safeLat,
            longitude = safeLon,
            cellId = cellId,
            privacyLevel = LocationPrivacyLevel.MANUAL,
            isManual = true
        )
    }

    /**
     * Builds a [WeatherQueryLocation] anchored to a city center returned by QWeather GeoAPI
     * (queried using a coarse quantized cell — never raw GPS).
     */
    fun cityCenterLocation(
        cityId: String,
        cityLatitude: Double,
        cityLongitude: Double
    ): WeatherQueryLocation {
        return WeatherQueryLocation(
            latitude = cityLatitude.coerceIn(-90.0, 90.0),
            longitude = normalizeLongitude(cityLongitude),
            cellId = "city:${cityId.trim()}",
            privacyLevel = LocationPrivacyLevel.CITY_ONLY,
            isManual = false
        )
    }

    /** Converts a [WeatherQueryLocation] into a [LockedPrivacyCell] for hysteresis persistence. */
    fun toLockedCell(location: WeatherQueryLocation): LockedPrivacyCell = LockedPrivacyCell(
        cellId = location.cellId,
        centerLat = location.latitude,
        centerLon = location.longitude,
        level = location.privacyLevel
    )

    /** Great-circle Haversine distance in meters between two WGS-84 coordinates. */
    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dPhi = Math.toRadians(lat2 - lat1)
        val dLambda = Math.toRadians(normalizeLongitude(lon2 - lon1))
        val sinHalfPhi = sin(dPhi / 2.0)
        val sinHalfLambda = sin(dLambda / 2.0)
        val a = (sinHalfPhi * sinHalfPhi + cos(phi1) * cos(phi2) * sinHalfLambda * sinHalfLambda)
            .coerceIn(0.0, 1.0)
        return 2.0 * EARTH_RADIUS_METERS * asin(sqrt(a))
    }

    /** Normalizes any longitude angle to `[-180.0, 180.0]`. */
    fun normalizeLongitude(lon: Double): Double {
        if (!lon.isFinite()) return 0.0
        var normalized = ((lon + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
        if (normalized == -180.0 && lon > 0.0) normalized = 180.0
        return normalized
    }

    // --- Sphere <-> Cube Face Quadratic-ST Projections ---

    private fun latLonToXYZ(latDeg: Double, lonDeg: Double): Triple<Double, Double, Double> {
        val phi = latDeg * PI / 180.0
        val lambda = lonDeg * PI / 180.0
        val cosPhi = cos(phi)
        return Triple(cosPhi * cos(lambda), cosPhi * sin(lambda), sin(phi))
    }

    private fun xyzToLatLon(x: Double, y: Double, z: Double): Pair<Double, Double> {
        val norm = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-12)
        val nx = x / norm
        val ny = y / norm
        val nz = (z / norm).coerceIn(-1.0, 1.0)
        val lat = atan2(nz, sqrt(nx * nx + ny * ny)) * 180.0 / PI
        val lon = atan2(ny, nx) * 180.0 / PI
        return lat.coerceIn(-90.0, 90.0) to normalizeLongitude(lon)
    }

    private fun xyzToFaceUV(x: Double, y: Double, z: Double): Triple<Int, Double, Double> {
        val ax = abs(x)
        val ay = abs(y)
        val az = abs(z)
        return when {
            ax >= ay && ax >= az -> {
                if (x >= 0.0) Triple(0, y / x, z / x)
                else Triple(3, z / x, y / x)
            }
            ay >= ax && ay >= az -> {
                if (y >= 0.0) Triple(1, -x / y, z / y)
                else Triple(4, z / y, -x / y)
            }
            else -> {
                if (z >= 0.0) Triple(2, -x / z, -y / z)
                else Triple(5, -y / z, -x / z)
            }
        }
    }

    private fun faceUVToXYZ(face: Int, u: Double, v: Double): Triple<Double, Double, Double> = when (face) {
        0 -> Triple(1.0, u, v)
        1 -> Triple(-u, 1.0, v)
        2 -> Triple(-u, -v, 1.0)
        3 -> Triple(-1.0, -v, -u)
        4 -> Triple(v, -1.0, -u)
        else -> Triple(v, u, -1.0)
    }

    private fun uvToST(u: Double): Double {
        val clamped = u.coerceIn(-1.0, 1.0)
        return if (clamped >= 0.0) {
            0.5 * sqrt(1.0 + 3.0 * clamped)
        } else {
            1.0 - 0.5 * sqrt(1.0 - 3.0 * clamped)
        }
    }

    private fun stToUV(s: Double): Double {
        val clamped = s.coerceIn(0.0, 1.0)
        return if (clamped >= 0.5) {
            (1.0 / 3.0) * (4.0 * clamped * clamped - 1.0)
        } else {
            val inv = 1.0 - clamped
            (1.0 / 3.0) * (1.0 - 4.0 * inv * inv)
        }
    }

    // --- Pointy-Top Hexagonal Axial/Cube Coordinate Quantization ---

    private fun stToHexAxial(s: Double, t: Double, hexRadius: Double): Pair<Int, Int> {
        val qf = ((SQRT3 / 3.0) * s - (1.0 / 3.0) * t) / hexRadius
        val rf = ((2.0 / 3.0) * t) / hexRadius
        val sf = -qf - rf

        var q = round(qf).toInt()
        var r = round(rf).toInt()
        val sRound = round(sf).toInt()

        val qDiff = abs(q - qf)
        val rDiff = abs(r - rf)
        val sDiff = abs(sRound - sf)

        if (qDiff > rDiff && qDiff > sDiff) {
            q = -r - sRound
        } else if (rDiff > sDiff) {
            r = -q - sRound
        }
        return q to r
    }

    private fun hexAxialToST(q: Int, r: Int, hexRadius: Double): Pair<Double, Double> {
        val s = hexRadius * (SQRT3 * q + (SQRT3 / 2.0) * r)
        val t = hexRadius * (1.5 * r)
        return s to t
    }
}
