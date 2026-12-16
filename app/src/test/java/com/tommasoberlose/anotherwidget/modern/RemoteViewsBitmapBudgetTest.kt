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
    fun `distinct bitmaps accumulate across ARGB_8888 body and ALPHA_8 hotspots while duplicates count once`() {
        val budget = RemoteViewsBitmapBudget(boundsWidthPx = 1080, boundsHeightPx = 2400)
        val bodyBytes = RemoteViewsBitmapBudget.estimateBitmapBytes(
            widthPx = 900,
            heightPx = 300,
            bytesPerPixel = RemoteViewsBitmapBudget.BYTES_PER_PIXEL_ARGB_8888
        )
        val hotspotBytes = RemoteViewsBitmapBudget.estimateBitmapBytes(
            widthPx = 300,
            heightPx = 100,
            bytesPerPixel = RemoteViewsBitmapBudget.BYTES_PER_PIXEL_ALPHA_8
        )

        val sharedHotspotKey = Any()
        assertTrue(budget.recordAllocation("body", bodyBytes))
        assertTrue(budget.recordAllocation(sharedHotspotKey, hotspotBytes))
        // Recording the exact same distinct bitmap identity a second time must not double-count.
        assertTrue(budget.recordAllocation(sharedHotspotKey, hotspotBytes))

        assertEquals(bodyBytes + hotspotBytes, budget.totalBytes())
        assertEquals(budget.maxBytes - (bodyBytes + hotspotBytes), budget.remainingBytes())
        assertFalse(budget.isOverBudget())
    }

    @Test
    fun `computeScaleFactor deterministically shrinks oversized bitmap within remaining budget`() {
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
