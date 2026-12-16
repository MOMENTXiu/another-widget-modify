package com.tommasoberlose.anotherwidget.receivers

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tommasoberlose.anotherwidget.core.scheduling.SchedulingPolicy
import com.tommasoberlose.anotherwidget.db.EventRepository
import com.tommasoberlose.anotherwidget.global.Actions
import com.tommasoberlose.anotherwidget.global.Preferences
import com.tommasoberlose.anotherwidget.helpers.*
import com.tommasoberlose.anotherwidget.models.Event
import com.tommasoberlose.anotherwidget.ui.widgets.MainWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.*


class UpdatesReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        DebugLogger.d("UpdatesReceiver", "onReceive action=${intent.action}")

        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_LOCALE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Actions.ACTION_CALENDAR_UPDATE -> {
                ActiveNotificationsHelper.clearLastNotification(context)
                MediaPlayerHelper.updatePlayingMediaInfo(context)
                CalendarHelper.updateEventList(context)
            }

            "com.sec.android.widgetapp.APPWIDGET_RESIZE",
            AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED,
            Actions.ACTION_ALARM_UPDATE,
            Actions.ACTION_TIME_UPDATE -> {
                MainWidget.updateWidget(context, "scheduled_refresh")
                if (intent.hasExtra(EVENT_ID) || intent.hasExtra(INSTANCE_ID)) {
                    setUpdatesForOccurrence(
                        context = context,
                        instanceId = intent.getLongExtra(INSTANCE_ID, -1L),
                        startDate = intent.getLongExtra(EVENT_START_DATE, -1L),
                        eventId = intent.getLongExtra(EVENT_ID, -1L)
                    )
                }
            }

            Actions.ACTION_CLEAR_NOTIFICATION -> {
                val intentGeneration = intent.getLongExtra(NOTIFICATION_GENERATION, -1L)
                if (NotificationListener.shouldClearForGeneration(intentGeneration)) {
                    ActiveNotificationsHelper.clearLastNotification(context)
                    MainWidget.updateWidget(context, "notification_update")
                }
            }
            Actions.ACTION_UPDATE_GREETINGS -> {
                MainWidget.updateWidget(context, "scheduled_refresh")
            }

            Actions.ACTION_REFRESH -> {
                val flowId = DebugLog.newFlowId()
                DebugLogger.d("UpdatesReceiver", "manual refresh requested flow=$flowId")
                val pendingResult = goAsync()
                val appContext = context.applicationContext
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        CalendarHelper.updateEventList(appContext)
                        MediaPlayerHelper.updatePlayingMediaInfo(appContext)
                        WeatherHelper.requestLocationChangeCheck(appContext, trigger = "manual_refresh", flowId = flowId)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    companion object {
        const val EVENT_ID = "EVENT_ID"
        const val INSTANCE_ID = "INSTANCE_ID"
        const val EVENT_START_DATE = "EVENT_START_DATE"
        const val NOTIFICATION_GENERATION = "NOTIFICATION_GENERATION"

        fun setUpdates(context: Context, eventId: Long? = null) {
            val eventRepository = EventRepository(context)
            try {
                if (eventId == null) {
                    removeUpdates(context)

                    eventRepository.getFutureEvents().forEach { event ->
                        setEventUpdate(context, event)
                    }
                } else {
                    val event = eventRepository.getEventByEventId(eventId)
                    if (event != null) {
                        setEventUpdate(context, event)
                    }
                }
            } finally {
                eventRepository.close()
            }
        }

        fun setUpdatesForOccurrence(context: Context, instanceId: Long, startDate: Long, eventId: Long) {
            val eventRepository = EventRepository(context)
            try {
                val event = eventRepository.getEventByOccurrence(instanceId, startDate, eventId)
                if (event != null) {
                    setEventUpdate(context, event)
                }
            } finally {
                eventRepository.close()
            }
        }

        private fun setEventUpdate(context: Context, event: Event) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val now = Calendar.getInstance().apply {
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

            val plan = SchedulingPolicy.computeEventUpdateTrigger(
                nowMillis = now,
                eventStartMillis = event.startDate,
                eventEndMillis = event.endDate,
                showUntilCode = Preferences.showUntil,
                updateFrequencyCode = Preferences.widgetUpdateFrequency
            )

            val pendingIntent = SchedulingPolicy.eventUpdatePendingIntent(
                context = context,
                instanceId = event.id,
                startDate = event.startDate,
                eventId = event.eventID,
                includeEventIdExtra = plan.includeEventIdExtra,
                forCancel = false
            ) ?: return

            SchedulingPolicy.scheduleGuardedAlarm(
                alarmManager = alarmManager,
                triggerAtMillis = plan.triggerAtMillis,
                pendingIntent = pendingIntent,
                preferExact = false
            )
        }

        fun removeUpdates(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val eventRepository = EventRepository(context)
            try {
                eventRepository.getFutureEvents().forEach { event ->
                    val existing = SchedulingPolicy.eventUpdatePendingIntent(
                        context = context,
                        instanceId = event.id,
                        startDate = event.startDate,
                        eventId = event.eventID,
                        includeEventIdExtra = false,
                        forCancel = true
                    )
                    if (existing != null) {
                        alarmManager.cancel(existing)
                        existing.cancel()
                    }
                }
            } finally {
                eventRepository.close()
            }
        }
    }
}
