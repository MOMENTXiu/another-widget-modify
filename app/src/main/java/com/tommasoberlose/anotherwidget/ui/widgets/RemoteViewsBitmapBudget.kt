package com.tommasoberlose.anotherwidget.ui.widgets

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.view.WindowManager
import android.widget.RemoteViews
import com.tommasoberlose.anotherwidget.helpers.DebugLogger
import java.util.IdentityHashMap
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * Enforces Android 17's per-RemoteViews bitmap memory budget:
 * strictly `< 6L * boundsWidthPx * boundsHeightPx` bytes across all distinct in-memory bitmaps
 * attached to a single `RemoteViews` tree.
 *
 * Callers reserve/deduplicate transparent `ALPHA_8` hotspot masks first so the body `ARGB_8888`
 * bitmap scales coherently within the remaining budget without ever shrinking or dropping hotspots.
 */
class RemoteViewsBitmapBudget(
    val boundsWidthPx: Int,
    val boundsHeightPx: Int,
    val maxBytes: Long = maxBudgetBytes(boundsWidthPx, boundsHeightPx)
) {
    /** Strict `< maxBytes` ceiling with proactive safety margin. */
    val effectiveLimitBytes: Long = (maxBytes - 1L).coerceAtLeast(0L)

    data class HotspotKey(val width: Int, val height: Int, val configName: String)

    private val trackedIds = HashMap<Any, Long>()
    private val trackedBitmaps = IdentityHashMap<Bitmap, Long>()
    private val hotspotMaskCache = HashMap<HotspotKey, Bitmap>()
    private var usedBytes: Long = 0L

    fun totalBytes(): Long = usedBytes

    /** Remaining bytes strictly below [maxBytes]. */
    fun remainingBytes(): Long = (effectiveLimitBytes - usedBytes).coerceAtLeast(0L)

    /** Strict `< maxBytes` check: `usedBytes >= maxBytes` is over budget. */
    fun isOverBudget(): Boolean = usedBytes >= maxBytes

    /**
     * Pure JVM-testable allocation tracker for distinct bitmap identities.
     * Re-recording the same [identity] is a no-op (matches Android RemoteViews bitmap deduplication).
     */
    fun recordAllocation(identity: Any, bytes: Long): Boolean {
        val safeBytes = bytes.coerceAtLeast(0L)
        if (trackedIds.containsKey(identity)) {
            return !isOverBudget()
        }
        if (usedBytes + safeBytes > effectiveLimitBytes) {
            return false
        }
        trackedIds[identity] = safeBytes
        usedBytes += safeBytes
        return true
    }

    /**
     * Pure JVM-testable hotspot mask deduplication by `(width, height, configName)`:
     * identical transparent hotspot dimensions share one allocation and are counted once.
     */
    fun recordHotspotMask(widthPx: Int, heightPx: Int, bytesPerPixel: Int = BYTES_PER_PIXEL_ALPHA_8): Boolean {
        val key = HotspotKey(widthPx.coerceAtLeast(1), heightPx.coerceAtLeast(1), "BPP_$bytesPerPixel")
        val bytes = estimateBitmapBytes(key.width, key.height, bytesPerPixel)
        return recordAllocation(key, bytes)
    }

    /**
     * Deduplicates a transparent hotspot [bitmap] by `(width, height, config)` and reserves its
     * budget first without scaling it down.
     */
    fun reserveHotspotBitmap(bitmap: Bitmap, tag: String = "hotspot"): Bitmap? {
        val key = HotspotKey(bitmap.width, bitmap.height, bitmap.config?.name ?: "ALPHA_8")
        hotspotMaskCache[key]?.let { cached ->
            return cached
        }
        val bytes = bitmap.allocationByteCount.toLong().coerceAtLeast(0L)
        if (usedBytes + bytes > effectiveLimitBytes) {
            DebugLogger.w("RemoteViewsBudget", "hotspot exceeds budget tag=$tag bytes=$bytes remaining=${remainingBytes()}")
            return null
        }
        hotspotMaskCache[key] = bitmap
        trackedBitmaps[bitmap] = bytes
        usedBytes += bytes
        return bitmap
    }

    /**
     * Fits a body [bitmap] strictly within [remainingBytes], scaling coherently when over budget,
     * records its distinct allocation, and returns the bitmap to attach (or `null` if exhausted).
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
        if (usedBytes + recordedBytes > effectiveLimitBytes) {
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

        /**
         * Resolves active window bounds via `WindowManager.currentWindowMetrics.bounds` (B07),
         * falling back to `Resources.getSystem().displayMetrics` if unavailable.
         */
        fun resolveWindowBounds(context: Context): Pair<Int, Int> {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            val bounds = wm?.currentWindowMetrics?.bounds
            if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
                return bounds.width() to bounds.height()
            }
            val dm = Resources.getSystem().displayMetrics
            return dm.widthPixels.coerceAtLeast(1) to dm.heightPixels.coerceAtLeast(1)
        }

        fun forContext(context: Context, scaleBudgetFraction: Double = 1.0): RemoteViewsBitmapBudget {
            val (w, h) = resolveWindowBounds(context)
            val max = (maxBudgetBytes(w, h) * scaleBudgetFraction).toLong().coerceAtLeast(1L)
            return RemoteViewsBitmapBudget(w, h, maxBytes = max)
        }

        fun fromSystemDisplay(): RemoteViewsBitmapBudget {
            val dm = Resources.getSystem().displayMetrics
            return RemoteViewsBitmapBudget(dm.widthPixels, dm.heightPixels)
        }

        fun applyHotspotBitmap(
            views: RemoteViews,
            viewId: Int,
            bitmap: Bitmap?,
            budget: RemoteViewsBitmapBudget,
            tag: String = "hotspot"
        ) {
            if (bitmap == null) return
            val reserved = budget.reserveHotspotBitmap(bitmap, tag = tag) ?: return
            views.setImageViewBitmap(viewId, reserved)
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
