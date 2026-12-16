package com.tommasoberlose.anotherwidget.receivers

import android.content.Context
import com.tommasoberlose.anotherwidget.helpers.DebugLogger

object CrashlyticsReceiver {
    private const val TAG = "WidgetError"

    fun sendCrash(@Suppress("UNUSED_PARAMETER") context: Context, exception: Exception) {
        // Route sanitized diagnostics exclusively through opt-in DebugLogger (off unless Debug Mode is enabled).
        DebugLogger.w(TAG, "Widget error: ${exception.javaClass.simpleName}")
    }
}
