package com.tommasoberlose.anotherwidget.ui.compose.components

import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.tommasoberlose.anotherwidget.R
import com.tommasoberlose.anotherwidget.core.state.SettingsSnapshot
import com.tommasoberlose.anotherwidget.global.Constants
import com.tommasoberlose.anotherwidget.global.Preferences
import com.tommasoberlose.anotherwidget.helpers.BitmapHelper
import com.tommasoberlose.anotherwidget.helpers.ColorHelper
import com.tommasoberlose.anotherwidget.helpers.ColorHelper.isColorDark
import com.tommasoberlose.anotherwidget.helpers.DebugLogger
import com.tommasoberlose.anotherwidget.helpers.WidgetHelper
import com.tommasoberlose.anotherwidget.ui.widgets.MainWidget
import com.tommasoberlose.anotherwidget.utils.isDarkTheme
import com.tommasoberlose.anotherwidget.utils.toPixel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * WYSIWYG live widget preview matching legacy `MainFragment` 100%:
 * - Computes a contrast-safe backdrop from `ColorHelper.getFontColor(isDarkTheme).isColorDark()`
 *   so light widget text stays crisp on an accent backdrop and dark text stays crisp on white.
 * - Overlays the user's tinted `card_background` (`ColorHelper.getBackgroundColor`).
 * - Renders the real `StandardWidget.generateWidgetView` / `AlignedWidget.generateWidgetView`
 *   (via `MainWidget.getWidgetView`) with custom typeface, weather icon, divider, shadow, and
 *   second-row candidate, plus a real `TextClock` when `settings.showClock` is enabled.
 */
@Composable
fun RealWidgetPreview(
    settings: SettingsSnapshot,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var minuteTick by remember { mutableLongStateOf(System.currentTimeMillis() / 60_000L) }
    var renderedRoot by remember { mutableStateOf<View?>(null) }

    // 1-minute ticker so date/event countdown/clock preview stays live.
    LaunchedEffect(Unit) {
        while (true) {
            val now = System.currentTimeMillis()
            val delayMs = (60_000L - (now % 60_000L)).coerceAtLeast(1_000L)
            delay(delayMs)
            minuteTick = System.currentTimeMillis() / 60_000L
        }
    }

    val isDark = context.isDarkTheme()
    val backdropColorInt = remember(settings, isDark) {
        val fontDark = try {
            ColorHelper.getFontColor(isDark).isColorDark()
        } catch (_: Exception) {
            false
        }
        ContextCompat.getColor(
            context,
            if (fontDark) android.R.color.white else R.color.colorAccent
        )
    }

    // Re-render the real widget View whenever settings or minuteTick changes.
    // Previous coroutine is automatically cancelled by LaunchedEffect on key change or disposal.
    LaunchedEffect(settings, minuteTick, isDark) {
        try {
            val typeface = suspendCancellableCoroutine { continuation ->
                WidgetHelper.runWithCustomTypeface(context) { loadedTypeface ->
                    if (continuation.isActive) {
                        continuation.resume(loadedTypeface)
                    }
                }
            }
            // Inflate & build Android Views strictly on the main thread (P1 fix).
            val view = withContext(Dispatchers.Main.immediate) {
                MainWidget.getWidgetView(context, typeface)?.root
            }
            renderedRoot = view
        } catch (ce: CancellationException) {
            throw ce
        } catch (ex: Exception) {
            DebugLogger.w("RealWidgetPreview", "Failed to generate real widget preview: ${ex.javaClass.simpleName}")
        }
    }

    val minHeightDp = if (settings.showClock) 180.dp else 112.dp

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeightDp)
            .clip(RoundedCornerShape(16.dp)),
        color = Color(backdropColorInt),
        shape = RoundedCornerShape(16.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                modifier = Modifier.fillMaxWidth(),
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                    }
                },
                update = { host ->
                    host.removeAllViews()

                    // Optional widget card background tinted with user's configured background color + alpha
                    try {
                        val bgDrawable = BitmapHelper.getTintedDrawable(
                            context,
                            R.drawable.card_background,
                            ColorHelper.getBackgroundColor(isDark)
                        )
                        if (bgDrawable != null) {
                            val bgView = ImageView(context).apply {
                                layoutParams = FrameLayout.LayoutParams(
                                    FrameLayout.LayoutParams.MATCH_PARENT,
                                    FrameLayout.LayoutParams.MATCH_PARENT
                                )
                                scaleType = ImageView.ScaleType.FIT_XY
                                setImageDrawable(bgDrawable)
                            }
                            host.addView(bgView)
                        }
                    } catch (ex: Exception) {
                        DebugLogger.w("RealWidgetPreview", "Background tint failed: ${ex.javaClass.simpleName}")
                    }

                    val alignmentGravity = when (settings.widgetAlign) {
                        Constants.WidgetAlign.LEFT.rawValue -> Gravity.START
                        Constants.WidgetAlign.RIGHT.rawValue -> Gravity.END
                        else -> Gravity.CENTER_HORIZONTAL
                    }

                    val padH = 12.toPixel(context)
                    val padV = 16.toPixel(context)
                    val column = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = alignmentGravity
                        setPadding(padH, padV, padH, padV)
                        layoutParams = FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                            Gravity.CENTER
                        )
                    }

                    // Real TextClock when showClock is enabled
                    if (settings.showClock) {
                        val clockColor = ColorHelper.getClockFontColor(isDark)
                        val is24Hour = DateFormat.is24HourFormat(context)
                        val clockRow = LinearLayout(context).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.BOTTOM or alignmentGravity
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.WRAP_CONTENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            )
                        }
                        val timeClock = TextClock(context).apply {
                            format12Hour = "h:mm"
                            format24Hour = "H:mm"
                            setTextColor(clockColor)
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, settings.clockTextSize.coerceIn(12f, 96f))
                        }
                        clockRow.addView(timeClock)

                        if (settings.showAMPMIndicator && !is24Hour) {
                            val amPmClock = TextClock(context).apply {
                                format12Hour = " a"
                                format24Hour = ""
                                setTextColor(clockColor)
                                setTextSize(
                                    TypedValue.COMPLEX_UNIT_SP,
                                    (settings.clockTextSize / 5f * 2f).coerceIn(10f, 36f)
                                )
                            }
                            clockRow.addView(amPmClock)
                        }
                        column.addView(clockRow)

                        if (settings.altTimezoneId.isNotBlank() && settings.altTimezoneLabel.isNotBlank()) {
                            val tzRow = LinearLayout(context).apply {
                                orientation = LinearLayout.HORIZONTAL
                                gravity = Gravity.CENTER_VERTICAL or alignmentGravity
                                layoutParams = LinearLayout.LayoutParams(
                                    LinearLayout.LayoutParams.WRAP_CONTENT,
                                    LinearLayout.LayoutParams.WRAP_CONTENT
                                )
                            }
                            val tzClock = TextClock(context).apply {
                                timeZone = settings.altTimezoneId
                                format12Hour = if (settings.showAMPMIndicator) "h:mm a" else "h:mm"
                                format24Hour = "H:mm"
                                setTextColor(clockColor)
                                setTextSize(
                                    TypedValue.COMPLEX_UNIT_SP,
                                    (settings.clockTextSize / 3f).coerceIn(11f, 28f)
                                )
                            }
                            val tzLabel = TextView(context).apply {
                                text = "  ${settings.altTimezoneLabel}"
                                setTextColor(clockColor)
                                setTextSize(
                                    TypedValue.COMPLEX_UNIT_SP,
                                    (settings.clockTextSize / 3f).coerceIn(11f, 28f)
                                )
                            }
                            tzRow.addView(tzClock)
                            tzRow.addView(tzLabel)
                            column.addView(tzRow)
                        }

                        val bottomMarginDp = when (Preferences.clockBottomMargin) {
                            Constants.ClockBottomMargin.NONE.rawValue -> 0
                            Constants.ClockBottomMargin.SMALL.rawValue -> 4
                            Constants.ClockBottomMargin.LARGE.rawValue -> 16
                            else -> 8
                        }
                        if (bottomMarginDp > 0) {
                            column.addView(
                                View(context).apply {
                                    layoutParams = LinearLayout.LayoutParams(
                                        LinearLayout.LayoutParams.MATCH_PARENT,
                                        bottomMarginDp.toPixel(context)
                                    )
                                }
                            )
                        }
                    }

                    // Attach the real StandardWidget / AlignedWidget View
                    val widgetBody = renderedRoot
                    if (widgetBody != null) {
                        (widgetBody.parent as? ViewGroup)?.removeView(widgetBody)
                        val bodyContainer = LinearLayout(context).apply {
                            gravity = alignmentGravity
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            )
                        }
                        bodyContainer.addView(widgetBody)
                        column.addView(bodyContainer)
                    }

                    host.addView(column)
                }
            )
        }
    }
}
