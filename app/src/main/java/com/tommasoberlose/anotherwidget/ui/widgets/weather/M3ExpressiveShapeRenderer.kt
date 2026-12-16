package com.tommasoberlose.anotherwidget.ui.widgets.weather

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath
import com.tommasoberlose.anotherwidget.ui.widgets.RemoteViewsBitmapBudget
import kotlin.math.min

/**
 * Renders Material 3 Expressive contours (`Scallop`, `Cookie`, `Clover`, `Pill`) using
 * `androidx.graphics.shapes.RoundedPolygon` into a compact pure-white alpha mask [Bitmap].
 *
 * The RemoteViews `ImageView` applies `@android:color/system_*` dynamic tint at Launcher render
 * time so wallpaper color and Light/Dark theme changes take effect instantaneously while keeping
 * per-widget bitmap memory tiny (~300–400 KB) and strictly bounded by [RemoteViewsBitmapBudget].
 */
object M3ExpressiveShapeRenderer {

    private const val MAX_MASK_DIMENSION_PX = 320
    private const val INSET_FRACTION = 0.02f

    /** Builds the normalized [RoundedPolygon] (pure JVM/Android Graphics Shapes math). */
    fun buildPolygon(shape: ExpressiveShape): RoundedPolygon = when (shape) {
        ExpressiveShape.SCALLOP -> RoundedPolygon.star(
            numVerticesPerRadius = 12,
            radius = 1f,
            innerRadius = 0.86f,
            rounding = CornerRounding(radius = 0.28f, smoothing = 0.65f),
            innerRounding = CornerRounding(radius = 0.28f, smoothing = 0.65f)
        )
        ExpressiveShape.COOKIE -> RoundedPolygon.star(
            numVerticesPerRadius = 6,
            radius = 1f,
            innerRadius = 0.78f,
            rounding = CornerRounding(radius = 0.36f, smoothing = 0.8f),
            innerRounding = CornerRounding(radius = 0.36f, smoothing = 0.8f)
        )
        ExpressiveShape.CLOVER -> RoundedPolygon.star(
            numVerticesPerRadius = 4,
            radius = 1f,
            innerRadius = 0.68f,
            rounding = CornerRounding(radius = 0.44f, smoothing = 0.75f),
            innerRounding = CornerRounding(radius = 0.34f, smoothing = 0.75f)
        )
        ExpressiveShape.PILL -> RoundedPolygon(
            numVertices = 4,
            radius = 1f,
            rounding = CornerRounding(radius = 0.55f, smoothing = 0.85f)
        )
    }

    /**
     * Renders an anti-aliased white silhouette mask of [shape] sized cleanly within
     * [MAX_MASK_DIMENSION_PX] and verified against [budget].
     */
    fun renderMaskBitmap(
        context: Context,
        shape: ExpressiveShape,
        widthPx: Int,
        heightPx: Int,
        budget: RemoteViewsBitmapBudget = RemoteViewsBitmapBudget.forContext(context)
    ): Bitmap? {
        val safeW = widthPx.coerceIn(96, MAX_MASK_DIMENSION_PX)
        val safeH = heightPx.coerceIn(96, MAX_MASK_DIMENSION_PX)
        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }

        val insetX = safeW * INSET_FRACTION
        val insetY = safeH * INSET_FRACTION
        val drawRect = RectF(insetX, insetY, safeW - insetX, safeH - insetY)

        if (shape == ExpressiveShape.PILL) {
            val radius = min(drawRect.width(), drawRect.height()) * 0.46f
            canvas.drawRoundRect(drawRect, radius, radius, paint)
        } else {
            val polygon = buildPolygon(shape)
            val path = Path()
            polygon.toPath(path)

            val matrix = Matrix()
            if (shape == ExpressiveShape.CLOVER) {
                matrix.postRotate(45f)
            }
            path.transform(matrix)

            val bounds = RectF()
            path.computeBounds(bounds, true)
            if (bounds.width() > 0f && bounds.height() > 0f) {
                val scale = min(drawRect.width() / bounds.width(), drawRect.height() / bounds.height())
                val fitMatrix = Matrix().apply {
                    postTranslate(-bounds.centerX(), -bounds.centerY())
                    postScale(scale, scale)
                    postTranslate(drawRect.centerX(), drawRect.centerY())
                }
                path.transform(fitMatrix)
            }
            canvas.drawPath(path, paint)
        }

        return budget.fitAndRecord(bitmap, tag = "m3_expressive_${shape.storageKey}")
    }
}
