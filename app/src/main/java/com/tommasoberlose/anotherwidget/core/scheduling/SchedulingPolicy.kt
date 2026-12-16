package com.tommasoberlose.anotherwidget.core.scheduling

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.tommasoberlose.anotherwidget.global.Actions
import com.tommasoberlose.anotherwidget.global.Constants
import com.tommasoberlose.anotherwidget.receivers.UpdatesReceiver
import java.util.Objects

/**
 * Pure scheduling calculations and guarded target-37 AlarmManager / PendingIntent helpers.
 */
object SchedulingPolicy {

    const val MIN_ALARM_LEAD_MS = 120_000L
    const val NOTIFICATION_TIMEOUT_REQUEST_CODE = 28943

    /** Maps `Preferences.showUntil` code to window duration in milliseconds. */
    fun showUntilWindowMs(showUntilCode: Int): Long = when (showUntilCode) {
        0 -> 3L * 60 * 60 * 1000
        1 -> 6L * 60 * 60 * 1000
        2 -> 12L * 60 * 60 * 1000
        3 -> 24L * 60 * 60 * 1000
        4 -> 3L * 24 * 60 * 60 * 1000
        5 -> 7L * 24 * 60 * 60 * 1000
        6 -> 30L * 60 * 1000
        7 -> 60L * 60 * 1000
        else -> 6L * 60 * 60 * 1000
    }

    /** Maps `Preferences.weatherRefreshPeriod` code to interval in minutes (WorkManager min 15m). */
    fun weatherRefreshIntervalMinutes(periodCode: Int): Long = when (periodCode) {
        0 -> 30L
        1 -> 60L
        2 -> 180L
        3 -> 360L
        4 -> 720L
        5 -> 1440L
        else -> 60L
    }

    data class EventAlarmPlan(
        val triggerAtMillis: Long,
        val includeEventIdExtra: Boolean
    )

    /**
     * Computes the next widget refresh timestamp for a calendar event.
     *
     * K06 fix: compares `(eventStartMillis - nowMillis) <= showUntilWindowMs` instead of comparing
     * the raw epoch timestamp against the duration in milliseconds.
     */
    fun computeEventUpdateTrigger(
        nowMillis: Long,
        eventStartMillis: Long,
        eventEndMillis: Long,
        showUntilCode: Int,
        updateFrequencyCode: Int
    ): EventAlarmPlan {
        val floor = nowMillis + MIN_ALARM_LEAD_MS
        val limitMs = showUntilWindowMs(showUntilCode)
        val deltaMs = eventStartMillis - nowMillis

        return if (deltaMs <= limitMs) {
            if (eventStartMillis > nowMillis) {
                val totalMinutes = (deltaMs / 60_000L).toInt()
                val hours = totalMinutes / 60
                val minutes = totalMinutes % 60
                val target = if (hours == 0) {
                    val stepMinutes = when (updateFrequencyCode) {
                        Constants.WidgetUpdateFrequency.DEFAULT.rawValue -> when {
                            minutes > 50 -> 50
                            minutes > 30 -> 30
                            minutes > 15 -> 15
                            else -> 0
                        }
                        Constants.WidgetUpdateFrequency.HIGH.rawValue -> minutes - (minutes % 5)
                        else -> 0
                    }
                    eventStartMillis - stepMinutes * 60_000L
                } else {
                    // Refresh on the next hour boundary leading into the event.
                    val offsetMinutes = if (minutes > 30) -30L else 30L
                    eventStartMillis - hours * 3_600_000L + offsetMinutes * 60_000L
                }
                EventAlarmPlan(
                    triggerAtMillis = maxOf(target, floor),
                    includeEventIdExtra = true
                )
            } else {
                // Event already started: refresh when the event finishes.
                EventAlarmPlan(
                    triggerAtMillis = maxOf(eventEndMillis, floor),
                    includeEventIdExtra = false
                )
            }
        } else {
            // Event is outside the showUntil window: wake when it enters the window.
            EventAlarmPlan(
                triggerAtMillis = maxOf(eventStartMillis - limitMs, floor),
                includeEventIdExtra = true
            )
        }
    }

    /**
     * Target-37 guarded alarm scheduling:
     * - Defaults to inexact (`setAndAllowWhileIdle`) for periodic/non-critical refreshes.
     * - When [preferExact] is true, checks [AlarmManager.canScheduleExactAlarms] and gracefully
     *   falls back to [AlarmManager.setAndAllowWhileIdle] if exact alarm permission is denied.
     */
    fun scheduleGuardedAlarm(
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent,
        preferExact: Boolean = false
    ) {
        if (preferExact && alarmManager.canScheduleExactAlarms()) {
            try {
                alarmManager.setExact(AlarmManager.RTC, triggerAtMillis, pendingIntent)
                return
            } catch (_: SecurityException) {
                // Fall through to inexact scheduling.
            }
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, triggerAtMillis, pendingIntent)
    }

    /** Paired PendingIntent for NotificationListener timeout (create & cancel share requestCode 28943). */
    fun notificationTimeoutPendingIntent(
        context: Context,
        forCancel: Boolean,
        notificationGeneration: Long = -1L
    ): PendingIntent? {
        val intent = Intent(context, UpdatesReceiver::class.java).apply {
            action = Actions.ACTION_CLEAR_NOTIFICATION
            if (!forCancel && notificationGeneration >= 0L) {
                putExtra(UpdatesReceiver.NOTIFICATION_GENERATION, notificationGeneration)
            }
        }
        val flags = if (forCancel) {
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        }
        return PendingIntent.getBroadcast(context, NOTIFICATION_TIMEOUT_REQUEST_CODE, intent, flags)
    }

    /**
     * Occurrence-scoped URI and request code for recurring event alarms so distinct instances
     * sharing an `eventID` never collide (B08).
     */
    fun eventOccurrenceUriString(instanceId: Long, startDate: Long): String =
        "anotherwidget://event/$instanceId/$startDate"

    fun eventOccurrenceRequestCode(instanceId: Long, startDate: Long): Int =
        Objects.hash(instanceId, startDate)

    /** Paired PendingIntent for UpdatesReceiver event alarms (create & cancel share occurrence URI + ACTION_TIME_UPDATE). */
    fun eventUpdatePendingIntent(
        context: Context,
        instanceId: Long,
        startDate: Long,
        eventId: Long,
        includeEventIdExtra: Boolean,
        forCancel: Boolean
    ): PendingIntent? {
        val intent = Intent(context, UpdatesReceiver::class.java).apply {
            action = Actions.ACTION_TIME_UPDATE
            data = Uri.parse(eventOccurrenceUriString(instanceId, startDate))
            if (includeEventIdExtra && !forCancel) {
                putExtra(UpdatesReceiver.EVENT_ID, eventId)
                putExtra(UpdatesReceiver.INSTANCE_ID, instanceId)
                putExtra(UpdatesReceiver.EVENT_START_DATE, startDate)
            }
        }
        val flags = if (forCancel) {
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        }
        return PendingIntent.getBroadcast(
            context,
            eventOccurrenceRequestCode(instanceId, startDate),
            intent,
            flags
        )
    }
}
