package com.tommasoberlose.anotherwidget.receivers

import android.content.Context
import android.util.Log
import com.tommasoberlose.anotherwidget.helpers.DebugLogger

object CrashlyticsReceiver {
    private const val TAG = "AnotherWidget"

    fun sendCrash(@Suppress("UNUSED_PARAMETER") context: Context, exception: Exception) {
        Log.e(TAG, "Widget error: ${exception.message}", exception)
        DebugLogger.w(TAG, "Widget error: ${exception.javaClass.simpleName}: ${exception.message}")
    }
}
