package com.tommasoberlose.anotherwidget.helpers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.TypedValue
import android.widget.ImageView
import androidx.core.graphics.drawable.toBitmap
import com.tommasoberlose.anotherwidget.global.Preferences
import com.tommasoberlose.anotherwidget.utils.isDarkTheme
import kotlin.math.min
import kotlin.math.roundToInt

object ImageHelper {
    fun ImageView.applyShadow(originalView: ImageView, factor: Float = 1f) {
        clearColorFilter()
        val shadowLevel = if (context.isDarkTheme()) Preferences.textShadowDark else Preferences.textShadow
        val cElevation = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            when (shadowLevel) {
                0 -> 0f * factor
                1 -> 8f * factor
                2 -> 16f * factor
                else -> 0f * factor
            },
            resources.displayMetrics
        )

        val drawable = originalView.drawable
        if (drawable != null && drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
            val sourceBitmap = drawable.toBitmap().copy(Bitmap.Config.ARGB_8888, false)
            try {
                val shadowBitmap = generateShadowBitmap(context, shadowLevel, cElevation, sourceBitmap, factor)
                if (shadowBitmap != null) {
                    setImageBitmap(shadowBitmap)
                } else {
                    setImageDrawable(null)
                }
            } finally {
                sourceBitmap.recycle()
            }
        }
    }

    private fun generateShadowBitmap(
        context: Context,
        shadowLevel: Int,
        cElevation: Float,
        sourceBitmap: Bitmap,
        factor: Float
    ): Bitmap? {
        val alphaScale = when (shadowLevel) {
            0 -> 0f * factor
            1 -> 0.8f * factor
            2 -> 1f * factor
            else -> 0f
        }.coerceIn(0f, 1f)

        val blurRadius = getBlurRadius(context, cElevation)
        if (alphaScale <= 0f || blurRadius <= 0f) {
            return null
        }

        val alphaBitmap = sourceBitmap.extractAlpha()
        return try {
            val outBitmap = Bitmap.createBitmap(
                sourceBitmap.width,
                sourceBitmap.height,
                Bitmap.Config.ARGB_8888
            )
            val canvas = Canvas(outBitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                alpha = (alphaScale * 255f).roundToInt().coerceIn(0, 255)
                maskFilter = BlurMaskFilter(blurRadius, BlurMaskFilter.Blur.NORMAL)
            }
            canvas.drawBitmap(alphaBitmap, 0f, 2f, paint)
            outBitmap
        } finally {
            alphaBitmap.recycle()
        }
    }

    private fun getBlurRadius(context: Context, customElevation: Float): Float {
        val maxElevation = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 24f, context.resources.displayMetrics)
        if (maxElevation <= 0f) return 0f
        return min(25f * (customElevation / maxElevation), 25f)
    }
}
