package com.tommasoberlose.anotherwidget.services

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.chibatching.kotpref.Kotpref
import com.tommasoberlose.anotherwidget.R
import com.tommasoberlose.anotherwidget.core.scheduling.CalendarSyncWorker
import com.tommasoberlose.anotherwidget.db.EventRepository
import com.tommasoberlose.anotherwidget.global.Preferences
import com.tommasoberlose.anotherwidget.helpers.CalendarHelper
import com.tommasoberlose.anotherwidget.helpers.CalendarHelper.applyFilters
import com.tommasoberlose.anotherwidget.helpers.CalendarHelper.sortEvents
import com.tommasoberlose.anotherwidget.helpers.DebugLogger
import com.tommasoberlose.anotherwidget.models.Event
import com.tommasoberlose.anotherwidget.receivers.UpdatesReceiver
import com.tommasoberlose.anotherwidget.ui.activities.MainActivity
import com.tommasoberlose.anotherwidget.ui.fragments.MainFragment
import com.tommasoberlose.anotherwidget.ui.widgets.MainWidget
import com.tommasoberlose.anotherwidget.utils.checkGrantedPermission
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import me.everything.providers.android.calendar.CalendarProvider
import org.greenrobot.eventbus.EventBus
import java.util.*
import java.util.concurrent.atomic.AtomicLong
import kotlin.collections.ArrayList

class UpdateCalendarService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    override fun onCreate() {
        super.onCreate()
        startForeground(CALENDAR_SYNC_NOTIFICATION_ID, getCalendarSyncNotification())
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        DebugLogger.d("UpdateCalendarService", "onStartCommand startId=$startId")
        startForeground(CALENDAR_SYNC_NOTIFICATION_ID, getCalendarSyncNotification())
        job?.cancel()
        job = serviceScope.launch {
            try {
                performCalendarSync(applicationContext)
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
        job = null
    }

    private fun getCalendarSyncNotification(): Notification {
        with(NotificationManagerCompat.from(this)) {
            createNotificationChannel(
                NotificationChannel(
                    getString(R.string.calendar_sync_notification_channel_id),
                    getString(R.string.calendar_sync_notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.calendar_sync_notification_channel_description)
                }
            )

            val builder = NotificationCompat.Builder(this@UpdateCalendarService, getString(R.string.calendar_sync_notification_channel_id))
                .setSmallIcon(R.drawable.ic_stat_notification)
                .setContentTitle(getString(R.string.calendar_sync_notification_title))
                .setOngoing(true)
                .setColor(ContextCompat.getColor(this@UpdateCalendarService, R.color.colorAccent))

            builder.setContentIntent(
                PendingIntent.getActivity(
                    this@UpdateCalendarService,
                    0,
                    Intent(this@UpdateCalendarService, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )

            return builder.build()
        }
    }

    companion object {
        const val CALENDAR_SYNC_NOTIFICATION_ID = 28468

        private val syncLock = Any()
        private val syncGeneration = AtomicLong(0L)

        /**
         * Target-37-safe calendar sync entry point: uses WorkManager ([CalendarSyncWorker])
         * instead of launching an unconditional background foreground service.
         */
        fun enqueueWork(context: Context) {
            CalendarSyncWorker.enqueueOneTime(context)
        }

        /**
         * Explicit revocation/disable cleanup (B09): invalidates any in-flight sync, cancels
         * calendar schedules/workers, clears Room + legacy projection immediately, and redraws.
         */
        fun clearCacheOnDisableOrRevocation(context: Context) {
            val appContext = context.applicationContext
            Kotpref.init(appContext)
            syncGeneration.incrementAndGet()
            CalendarSyncWorker.cancel(appContext)
            EventListenerJob.remove(appContext)
            UpdatesReceiver.removeUpdates(appContext)
            synchronized(syncLock) {
                val eventRepository = EventRepository(appContext)
                try {
                    eventRepository.clearEvents()
                    eventRepository.resetNextEventData()
                } finally {
                    eventRepository.close()
                }
            }
            MainWidget.updateWidget(appContext, "calendar_revoked_or_disabled")
            EventBus.getDefault().post(MainFragment.UpdateUiMessageEvent())
        }

        fun performCalendarSync(context: Context, isCancelled: () -> Boolean = { false }) {
            val appContext = context.applicationContext
            Kotpref.init(appContext)
            val capturedGeneration = syncGeneration.incrementAndGet()

            if (!Preferences.showEvents || !appContext.checkGrantedPermission(Manifest.permission.READ_CALENDAR)) {
                clearCacheOnDisableOrRevocation(appContext)
                return
            }

            val eventList = ArrayList<Event>()
            val now = Calendar.getInstance()
            val begin = Calendar.getInstance().apply {
                set(Calendar.MILLISECOND, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.HOUR_OF_DAY, 0)
            }
            val limit = Calendar.getInstance().apply {
                when (Preferences.showUntil) {
                    0 -> add(Calendar.HOUR, 3)
                    1 -> add(Calendar.HOUR, 6)
                    2 -> add(Calendar.HOUR, 12)
                    3 -> add(Calendar.DAY_OF_MONTH, 1)
                    4 -> add(Calendar.DAY_OF_MONTH, 3)
                    5 -> add(Calendar.DAY_OF_MONTH, 7)
                    6 -> add(Calendar.MINUTE, 30)
                    7 -> add(Calendar.HOUR, 1)
                    else -> add(Calendar.HOUR, 6)
                }
            }

            var querySucceeded = false
            try {
                val provider = CalendarProvider(appContext)
                val data = provider.getInstances(begin.timeInMillis, limit.timeInMillis)
                if (data != null) {
                    querySucceeded = true
                    val instances = data.list
                    for (instance in instances) {
                        if (isCancelled() || syncGeneration.get() != capturedGeneration) return
                        try {
                            val e = provider.getEvent(instance.eventId)
                            if (e != null && !e.deleted && instance.begin <= limit.timeInMillis && now.timeInMillis < instance.end && !CalendarHelper.getFilteredCalendarIdList()
                                    .contains(e.calendarId)
                            ) {
                                if (e.allDay) {
                                    val start = Calendar.getInstance()
                                    start.timeInMillis = instance.begin
                                    val end = Calendar.getInstance()
                                    end.timeInMillis = instance.end
                                    instance.begin =
                                        start.timeInMillis - start.timeZone.getOffset(start.timeInMillis)
                                    instance.end =
                                        end.timeInMillis - end.timeZone.getOffset(end.timeInMillis)
                                }

                                val startDate = Calendar.getInstance()
                                startDate.timeInMillis = instance.begin
                                val endDate = Calendar.getInstance()
                                endDate.timeInMillis = instance.end

                                val isAllDay = e.allDay || (
                                    startDate.get(Calendar.MILLISECOND) == 0 &&
                                        startDate.get(Calendar.SECOND) == 0 &&
                                        startDate.get(Calendar.MINUTE) == 0 &&
                                        startDate.get(Calendar.HOUR_OF_DAY) == 0 &&
                                        endDate.get(Calendar.MILLISECOND) == 0 &&
                                        endDate.get(Calendar.SECOND) == 0 &&
                                        endDate.get(Calendar.MINUTE) == 0 &&
                                        endDate.get(Calendar.HOUR_OF_DAY) == 0
                                    )

                                eventList.add(
                                    Event(
                                        id = instance.id,
                                        eventID = e.id,
                                        title = e.title ?: "",
                                        startDate = instance.begin,
                                        endDate = instance.end,
                                        calendarID = e.calendarId.toInt(),
                                        allDay = isAllDay,
                                        address = e.eventLocation ?: "",
                                        selfAttendeeStatus = e.selfAttendeeStatus.toInt(),
                                        availability = e.availability
                                    )
                                )
                            }
                        } catch (ignored: Exception) {
                        }
                    }
                }
            } catch (ex: Exception) {
                DebugLogger.w("UpdateCalendarService", "calendar query failed: ${ex.javaClass.simpleName}")
                return
            }

            if (!querySucceeded) return

            val sortedEvents = eventList.sortEvents()
            val filteredEventList = sortedEvents.applyFilters()

            // B05 + B06 + B09: Re-check generation, cancellation, toggle, and permission under syncLock.
            // If disabled or permission was revoked mid-query, explicitly clear cached events & cursor.
            var needsRevocationClear = false
            val committed = synchronized(syncLock) {
                if (!Preferences.showEvents || !appContext.checkGrantedPermission(Manifest.permission.READ_CALENDAR)) {
                    needsRevocationClear = true
                    false
                } else if (isCancelled() ||
                    Thread.currentThread().isInterrupted ||
                    syncGeneration.get() != capturedGeneration
                ) {
                    false
                } else {
                    val eventRepository = EventRepository(appContext)
                    try {
                        eventRepository.syncEventsPreservingSelection(sortedEvents, filteredEventList)
                    } finally {
                        eventRepository.close()
                    }
                    true
                }
            }

            if (needsRevocationClear) {
                clearCacheOnDisableOrRevocation(appContext)
                return
            }
            if (!committed) return

            UpdatesReceiver.setUpdates(appContext)
            MainWidget.updateWidget(appContext, "calendar_update")
            EventBus.getDefault().post(MainFragment.UpdateUiMessageEvent())
        }
    }
}
