package com.tommasoberlose.anotherwidget.modern

import com.tommasoberlose.anotherwidget.core.location.LocationWorkPolicy
import com.tommasoberlose.anotherwidget.helpers.LocationChangePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationWorkPolicyTest {

    @Test
    fun `manual location bypasses location service completely`() {
        assertTrue(LocationWorkPolicy.shouldBypassLocationService("Beijing"))
        assertFalse(LocationWorkPolicy.shouldBypassLocationService(""))
        assertFalse(LocationWorkPolicy.shouldBypassLocationService("   "))
    }

    @Test
    fun `first location fix immediately triggers weather fetch`() {
        assertTrue(
            LocationWorkPolicy.shouldRefreshWeatherForRegionOutcome(
                outcome = LocationChangePolicy.RegionOutcome.Initial,
                isManualRefresh = false,
                hasCachedForecast = false
            )
        )
    }

    @Test
    fun `same-region manual refresh triggers weather fetch while scheduled with cache skips`() {
        assertTrue(
            LocationWorkPolicy.shouldRefreshWeatherForRegionOutcome(
                outcome = LocationChangePolicy.RegionOutcome.Same,
                isManualRefresh = true,
                hasCachedForecast = true
            )
        )
        assertFalse(
            LocationWorkPolicy.shouldRefreshWeatherForRegionOutcome(
                outcome = LocationChangePolicy.RegionOutcome.Same,
                isManualRefresh = false,
                hasCachedForecast = true
            )
        )
        assertTrue(
            LocationWorkPolicy.shouldRefreshWeatherOnReuseShortcut(
                isManualRefresh = true,
                hasCachedForecast = true
            )
        )
        assertFalse(
            LocationWorkPolicy.shouldRefreshWeatherOnReuseShortcut(
                isManualRefresh = false,
                hasCachedForecast = true
            )
        )
    }

    @Test
    fun `background location degrades cleanly to cached coordinates when permission denied`() {
        assertEquals(
            LocationWorkPolicy.BackgroundLocationAccess.USE_CACHED_COORDINATES_ONLY,
            LocationWorkPolicy.evaluateBackgroundAccess(
                hasFinePermission = false,
                hasCoarsePermission = false,
                hasCachedCoordinates = true
            )
        )
        assertEquals(
            LocationWorkPolicy.BackgroundLocationAccess.UNAVAILABLE,
            LocationWorkPolicy.evaluateBackgroundAccess(
                hasFinePermission = false,
                hasCoarsePermission = false,
                hasCachedCoordinates = false
            )
        )
        assertEquals(
            LocationWorkPolicy.BackgroundLocationAccess.CAN_QUERY_PROVIDER,
            LocationWorkPolicy.evaluateBackgroundAccess(
                hasFinePermission = false,
                hasCoarsePermission = true,
                hasCachedCoordinates = false
            )
        )
    }
}
