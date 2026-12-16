package com.tommasoberlose.anotherwidget.modern

import com.tommasoberlose.anotherwidget.ui.widgets.RemoteViewsBitmapBudget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.floor

class RemoteViewsBitmapBudgetTest {

    @Test
    fun `maxBudgetBytes matches exact Android 17 6L times width times height formula`() {
        assertEquals(6L * 1080L * 2400L, RemoteViewsBitmapBudget.maxBudgetBytes(1080, 2400))
        assertEquals(6L * 1440L * 3120L, RemoteViewsBitmapBudget.maxBudgetBytes(1440, 3120))
    }

    @Test
    fun `budget enforces strict less-than maxBytes invariant`() {
        val budget = RemoteViewsBitmapBudget(boundsWidthPx = 100, boundsHeightPx = 100, maxBytes = 1000L)
        assertEquals(999L, budget.effectiveLimitBytes)

        // Exactly maxBytes (1000) must be rejected; 999 must succeed.
        assertFalse(budget.recordAllocation("exact_max", 1000L))
        assertTrue(budget.recordAllocation("strict_under", 999L))
        assertEquals(999L, budget.totalBytes())
        assertEquals(0L, budget.remainingBytes())
        assertFalse(budget.isOverBudget())
    }

    @Test
    fun `hotspot masks deduplicate by dimensions and reserve budget before body`() {
        val budget = RemoteViewsBitmapBudget(boundsWidthPx = 1080, boundsHeightPx = 2400)
        val hotspot1Bytes = RemoteViewsBitmapBudget.estimateBitmapBytes(300, 100, RemoteViewsBitmapBudget.BYTES_PER_PIXEL_ALPHA_8)
        val hotspot2Bytes = RemoteViewsBitmapBudget.estimateBitmapBytes(500, 100, RemoteViewsBitmapBudget.BYTES_PER_PIXEL_ALPHA_8)

        // Reserve hotspot masks first; duplicate (300x100) mask is deduplicated and counted once.
        assertTrue(budget.recordHotspotMask(300, 100))
        assertTrue(budget.recordHotspotMask(300, 100))
        assertTrue(budget.recordHotspotMask(500, 100))
        assertEquals(hotspot1Bytes + hotspot2Bytes, budget.totalBytes())

        // Body then fits into the remaining budget without disturbing reserved hotspots.
        val bodyBytes = RemoteViewsBitmapBudget.estimateBitmapBytes(900, 300, RemoteViewsBitmapBudget.BYTES_PER_PIXEL_ARGB_8888)
        assertTrue(budget.recordAllocation("body", bodyBytes))
        assertEquals(hotspot1Bytes + hotspot2Bytes + bodyBytes, budget.totalBytes())
        assertFalse(budget.isOverBudget())
    }

    @Test
    fun `computeScaleFactor deterministically shrinks oversized bitmap strictly within remaining budget`() {
        val width = 4000
        val height = 2000
        val bitmapBytes = RemoteViewsBitmapBudget.estimateBitmapBytes(width, height, 4) // 32 MB
        val remainingBytes = 8_000_000L // 8 MB

        val scale = RemoteViewsBitmapBudget.computeScaleFactor(bitmapBytes, remainingBytes)
        assertTrue(scale in 0.01..0.5)

        val scaledW = floor(width * scale).toInt().coerceAtLeast(1)
        val scaledH = floor(height * scale).toInt().coerceAtLeast(1)
        val scaledBytes = RemoteViewsBitmapBudget.estimateBitmapBytes(scaledW, scaledH, 4)
        assertTrue("Scaled bytes ($scaledBytes) must be <= remaining ($remainingBytes)", scaledBytes <= remainingBytes)
    }

    @Test
    fun `exhausted budget returns zero scale factor for graceful degradation`() {
        assertEquals(0.0, RemoteViewsBitmapBudget.computeScaleFactor(1_000_000L, 0L), 0.0)
        assertEquals(0.0, RemoteViewsBitmapBudget.computeScaleFactor(1_000_000L, -100L), 0.0)
        assertEquals(1.0, RemoteViewsBitmapBudget.computeScaleFactor(500_000L, 1_000_000L), 0.0)
    }
}
