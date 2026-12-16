package com.tommasoberlose.anotherwidget.ui.widgets

import android.content.res.Resources
import android.graphics.Bitmap
import android.widget.RemoteViews
import com.tommasoberlose.anotherwidget.helpers.DebugLogger
import java.util.IdentityHashMap
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * Enforces Android 17's per-RemoteViews bitmap memory budget:
 * `maxBytes = 6L * boundsWidthPx * boundsHeightPx` across all distinct in-memory bitmaps
 * attached to a single `RemoteViews` tree (body `ARGB_8888` + transparent `ALPHA_8` hotspots).
 */
class RemoteViewsBitmapBudget(
    val boundsWidthPx: Int,
    val boundsHeightPx: Int,
    val maxBytes: Long = maxBudgetBytes(boundsWidthPx, boundsHeightPx)
) {
    private val trackedIds = HashMap<Any, Long>()
    private val trackedBitmaps = IdentityHashMap<Bitmap, Long>()
    private var usedBytes: Long = 0L

    fun totalBytes(): Long = usedBytes

    fun remainingBytes(): Long = (maxBytes - usedBytes).coerceAtLeast(0L)

    fun isOverBudget(): Boolean = usedBytes > maxBytes

    /**
     * Pure JVM-testable allocation tracker for distinct bitmap identities.
     * Re-recording the same [identity] is a no-op (matches Android RemoteViews bitmap cache deduplication).
     */
    fun recordAllocation(identity: Any, bytes: Long): Boolean {
        val safeBytes = bytes.coerceAtLeast(0L)
        if (trackedIds.containsKey(identity)) {
            return !isOverBudget()
        }
        trackedIds[identity] = safeBytes
        usedBytes += safeBytes
        return !isOverBudget()
    }

    /**
     * Fits [bitmap] within [remainingBytes], scaling deterministically when over budget,
     * records its distinct allocation, and returns the bitmap to attach (or `null` if budget is exhausted).
     */
    fun fitAndRecord(bitmap: Bitmap, tag: String = "widget"): Bitmap? {
        if (trackedBitmaps.containsKey(bitmap)) {
            return bitmap
        }

        val currentBytes = bitmap.allocationByteCount.toLong().coerceAtLeast(0L)
        val remaining = remainingBytes()
        if (remaining <= 0L) {
            DebugLogger.w("RemoteViewsBudget", "budget exhausted tag=$tag used=$usedBytes max=$maxBytes")
            return null
        }

        val finalBitmap = if (currentBytes <= remaining) {
            bitmap
        } else {
            val scale = computeScaleFactor(currentBytes, remaining)
            val newW = floor(bitmap.width * scale).toInt().coerceAtLeast(1)
            val newH = floor(bitmap.height * scale).toInt().coerceAtLeast(1)
            DebugLogger.w(
                "RemoteViewsBudget",
                "downscaling tag=$tag from=${bitmap.width}x${bitmap.height} ($currentBytes B) " +
                    "to=${newW}x${newH} remaining=$remaining max=$maxBytes"
            )
            try {
                Bitmap.createScaledBitmap(bitmap, newW, newH, true)
            } catch (ex: Exception) {
                DebugLogger.e("RemoteViewsBudget", "scale failed tag=$tag", ex)
                null
            }
        } ?: return null

        val recordedBytes = finalBitmap.allocationByteCount.toLong().coerceAtLeast(0L)
        if (recordedBytes > remainingBytes()) {
            DebugLogger.w("RemoteViewsBudget", "scaled bitmap still exceeds budget tag=$tag bytes=$recordedBytes remaining=${remainingBytes()}")
            return null
        }
        trackedBitmaps[finalBitmap] = recordedBytes
        usedBytes += recordedBytes
        return finalBitmap
    }

    companion object {
        const val BYTES_PER_PIXEL_ARGB_8888 = 4
        const val BYTES_PER_PIXEL_ALPHA_8 = 1

        /** Exact Android 17 RemoteViews bitmap budget formula: `6L * bounds.width() * bounds.height()`. */
        fun maxBudgetBytes(boundsWidthPx: Int, boundsHeightPx: Int): Long =
            6L * boundsWidthPx.coerceAtLeast(1).toLong() * boundsHeightPx.coerceAtLeast(1).toLong()

        fun estimateBitmapBytes(widthPx: Int, heightPx: Int, bytesPerPixel: Int): Long =
            widthPx.coerceAtLeast(0).toLong() * heightPx.coerceAtLeast(0).toLong() * bytesPerPixel.coerceAtLeast(1).toLong()

        /**
         * Deterministic linear scale factor `<= 1.0` bringing a [bitmapBytes] allocation safely
         * below [remainingBytes] (with a 5% safety margin for row-stride alignment).
         */
        fun computeScaleFactor(bitmapBytes: Long, remainingBytes: Long): Double {
            if (remainingBytes <= 0L || bitmapBytes <= 0L) return 0.0
            if (bitmapBytes <= remainingBytes) return 1.0
            return (sqrt(remainingBytes.toDouble() / bitmapBytes.toDouble()) * 0.95).coerceIn(0.0, 1.0)
        }

        fun fromSystemDisplay(): RemoteViewsBitmapBudget {
            val dm = Resources.getSystem().displayMetrics
            return RemoteViewsBitmapBudget(dm.widthPixels, dm.heightPixels)
        }

        fun applyBitmap(
            views: RemoteViews,
            viewId: Int,
            bitmap: Bitmap?,
            budget: RemoteViewsBitmapBudget,
            tag: String = "widget"
        ) {
            if (bitmap == null) return
            val fitted = budget.fitAndRecord(bitmap, tag = tag) ?: return
            views.setImageViewBitmap(viewId, fitted)
        }
    }
}
