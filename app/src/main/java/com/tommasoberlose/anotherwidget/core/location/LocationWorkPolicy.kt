package com.tommasoberlose.anotherwidget.core.location

import com.tommasoberlose.anotherwidget.helpers.LocationChangePolicy

/**
 * Pure location & weather-trigger rules for K06/K07 fixes and target 37 background degradation.
 */
object LocationWorkPolicy {

    /** Manual location mode completely bypasses LocationService / location providers. */
    fun shouldBypassLocationService(manualLocationAdd: String): Boolean = manualLocationAdd.isNotBlank()

    /**
     * Decides whether a weather refresh should be triggered after a region check outcome.
     *
     * K07 fixes:
     * - [LocationChangePolicy.RegionOutcome.Initial]: first location fix immediately fetches
     *   weather instead of waiting for the next scheduled interval.
     * - [LocationChangePolicy.RegionOutcome.Same]: explicit manual refresh or missing forecast
     *   still fetches fresh weather.
     * - [LocationChangePolicy.RegionOutcome.Changed]: always refreshes.
     * - [LocationChangePolicy.RegionOutcome.Unresolved]: refreshes on manual refresh or distance
     *   fallback.
     */
    fun shouldRefreshWeatherForRegionOutcome(
        outcome: LocationChangePolicy.RegionOutcome,
        isManualRefresh: Boolean,
        hasCachedForecast: Boolean,
        movedBeyondThreshold: Boolean = false
    ): Boolean = when (outcome) {
        LocationChangePolicy.RegionOutcome.Changed -> true
        LocationChangePolicy.RegionOutcome.Initial -> true
        LocationChangePolicy.RegionOutcome.Same -> isManualRefresh || !hasCachedForecast
        LocationChangePolicy.RegionOutcome.Unresolved -> isManualRefresh || !hasCachedForecast || movedBeyondThreshold
    }

    /**
     * Same-region shortcut (within 10 km reuse radius): still refresh weather on manual refresh
     * or when no cached forecast exists yet.
     */
    fun shouldRefreshWeatherOnReuseShortcut(
        isManualRefresh: Boolean,
        hasCachedForecast: Boolean
    ): Boolean = isManualRefresh || !hasCachedForecast

    enum class BackgroundLocationAccess {
        CAN_QUERY_PROVIDER,
        USE_CACHED_COORDINATES_ONLY,
        UNAVAILABLE
    }

    /**
     * Target 37 degradation when background location permission is missing: never crash with
     * SecurityException or ForegroundServiceStartNotAllowedException; reuse cached coordinates
     * if available.
     */
    fun evaluateBackgroundAccess(
        hasFinePermission: Boolean,
        hasCoarsePermission: Boolean,
        hasCachedCoordinates: Boolean
    ): BackgroundLocationAccess = when {
        hasFinePermission || hasCoarsePermission -> BackgroundLocationAccess.CAN_QUERY_PROVIDER
        hasCachedCoordinates -> BackgroundLocationAccess.USE_CACHED_COORDINATES_ONLY
        else -> BackgroundLocationAccess.UNAVAILABLE
    }
}
