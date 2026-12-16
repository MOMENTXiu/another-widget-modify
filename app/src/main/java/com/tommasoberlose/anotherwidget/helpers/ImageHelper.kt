package com.tommasoberlose.anotherwidget.helpers

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.widget.ImageView
import androidx.core.graphics.drawable.toBitmap
import com.tommasoberlose.anotherwidget.global.Preferences
import com.tommasoberlose.anotherwidget.utils.isDarkTheme
import kotlin.math.min
import kotlin.math.roundToInt

object ImageHelper {
    internal const val SHADOW_OFFSET_Y_PX = 2f
    private const val MAX_ELEVATION_DP = 24f
    private const val MAX_BLUR_RADIUS_PX = 25f

    internal data class ShadowSpec(
        val elevationPx: Float,
        val blurRadiusPx: Float,
        val alphaScale: Float
    ) {
        val isEnabled: Boolean get() = alphaScale > 0f && blurRadiusPx > 0f
        val alphaInt: Int get() = (alphaScale * 255f).roundToInt().coerceIn(0, 255)
    }

    internal fun computeShadowSpec(shadowLevel: Int, factor: Float, density: Float): ShadowSpec {
        val safeFactor = factor.coerceAtLeast(0f)
        val safeDensity = density.coerceAtLeast(0f)
        val elevationDp = when (shadowLevel) {
            1 -> 8f * safeFactor
            2 -> 16f * safeFactor
            else -> 0f
        }
        val alphaScale = when (shadowLevel) {
            1 -> 0.8f * safeFactor
            2 -> 1f * safeFactor
            else -> 0f
        }.coerceIn(0f, 1f)

        val elevationPx = elevationDp * safeDensity
        val maxElevationPx = MAX_ELEVATION_DP * safeDensity
        val blurRadiusPx = if (maxElevationPx <= 0f || elevationPx <= 0f) {
            0f
        } else {
            min(MAX_BLUR_RADIUS_PX * (elevationPx / maxElevationPx), MAX_BLUR_RADIUS_PX)
        }
        return ShadowSpec(
            elevationPx = elevationPx,
            blurRadiusPx = blurRadiusPx,
            alphaScale = alphaScale
        )
    }

    fun ImageView.applyShadow(originalView: ImageView, factor: Float = 1f) {
        clearColorFilter()
        val shadowLevel = if (context.isDarkTheme()) Preferences.textShadowDark else Preferences.textShadow
        val spec = computeShadowSpec(shadowLevel, factor, resources.displayMetrics.density)

        val drawable = originalView.drawable
        if (drawable != null && drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
            val sourceBitmap = drawable.toBitmap().copy(Bitmap.Config.ARGB_8888, false)
            try {
                val composited = generateShadowBitmap(sourceBitmap, spec)
                if (composited != null) {
                    setImageBitmap(composited)
                } else {
                    setImageDrawable(null)
                }
            } finally {
                sourceBitmap.recycle()
            }
        }
    }

    private fun generateShadowBitmap(sourceBitmap: Bitmap, spec: ShadowSpec): Bitmap? {
        if (!spec.isEnabled) {
            return null
        }

        // Compute the blurred alpha mask purely on CPU via extractAlpha(blurPaint, offset) so
        // coordinates stay aligned to sourceBitmap while matching legacy RenderScript composition
        // (sourceBitmap base + blurred black shadow offset by (0, 2px) within identical bounds).
        val blurPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            maskFilter = BlurMaskFilter(spec.blurRadiusPx, BlurMaskFilter.Blur.NORMAL)
        }
        val offset = IntArray(2)
        val blurredAlpha = sourceBitmap.extractAlpha(blurPaint, offset)
        return try {
            val outBitmap = sourceBitmap.copy(Bitmap.Config.ARGB_8888, true)
            val canvas = Canvas(outBitmap)
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                alpha = spec.alphaInt
            }
            canvas.drawBitmap(
                blurredAlpha,
                offset[0].toFloat(),
                offset[1].toFloat() + SHADOW_OFFSET_Y_PX,
                shadowPaint
            )
            outBitmap
        } finally {
            blurredAlpha.recycle()
        }
    }
}
