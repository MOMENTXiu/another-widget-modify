package com.tommasoberlose.anotherwidget.db

import android.content.Context
import com.chibatching.kotpref.bulk
import com.tommasoberlose.anotherwidget.global.Preferences
import com.tommasoberlose.anotherwidget.helpers.CalendarHelper.applyFilters
import com.tommasoberlose.anotherwidget.models.Event
import com.tommasoberlose.anotherwidget.receivers.UpdatesReceiver
import com.tommasoberlose.anotherwidget.ui.widgets.MainWidget
import java.util.Calendar

class EventRepository(val context: Context) {
    private val dao: EventDao by lazy { EventDatabase.getInstance(context).eventDao() }

    fun saveEvents(eventList: List<Event>) {
        dao.replaceAll(eventList.map(EventEntity::fromModel))
    }

    fun clearEvents() {
        dao.deleteAll()
    }

    fun resetNextEventData() {
        Preferences.bulk {
            remove(Preferences::nextEventId)
            remove(Preferences::nextEventName)
            remove(Preferences::nextEventStartDate)
            remove(Preferences::nextEventAllDay)
            remove(Preferences::nextEventLocation)
            remove(Preferences::nextEventEndDate)
            remove(Preferences::nextEventCalendarId)
        }
    }

    fun saveNextEventData(event: Event) {
        Preferences.nextEventId = event.eventID
    }

    fun getNextEvent(): Event? {
        val nextEvent = getEventByEventId(Preferences.nextEventId)
        val now = Calendar.getInstance().timeInMillis
        val limit = computeLimitMillis(now)
        return if (nextEvent != null && nextEvent.endDate > now && nextEvent.startDate < limit) {
            nextEvent
        } else {
            val events = getEvents()
            if (events.isNotEmpty()) {
                val newNextEvent = events.first()
                Preferences.nextEventId = newNextEvent.eventID
                newNextEvent
            } else {
                resetNextEventData()
                null
            }
        }
    }

    fun getEventByEventId(id: Long): Event? {
        return dao.findFirstByEventId(id)?.toModel()
    }

    fun goToNextEvent() {
        val eventList = getEvents()
        if (eventList.isNotEmpty()) {
            val index = eventList.indexOfFirst { it.eventID == Preferences.nextEventId }
            if (index > -1 && index < eventList.size - 1) {
                Preferences.nextEventId = eventList[index + 1].eventID
            } else {
                Preferences.nextEventId = eventList.first().eventID
            }
        } else {
            resetNextEventData()
        }
        UpdatesReceiver.setUpdates(context)
        MainWidget.updateWidget(context, "calendar_update")
    }

    fun goToPreviousEvent() {
        val eventList = getEvents()
        if (eventList.isNotEmpty()) {
            val index = eventList.indexOfFirst { it.eventID == Preferences.nextEventId }
            if (index > 0) {
                Preferences.nextEventId = eventList[index - 1].eventID
            } else {
                Preferences.nextEventId = eventList.last().eventID
            }
        } else {
            resetNextEventData()
        }
        UpdatesReceiver.setUpdates(context)
        MainWidget.updateWidget(context, "calendar_update")
    }

    fun getFutureEvents(): List<Event> {
        val now = Calendar.getInstance().timeInMillis
        return dao.getFutureEvents(now)
            .map(EventEntity::toModel)
            .applyFilters()
    }

    private fun getEvents(): List<Event> {
        val now = Calendar.getInstance().timeInMillis
        val limit = computeLimitMillis(now)
        return dao.getEventsWithinLimit(now, limit)
            .map(EventEntity::toModel)
            .applyFilters()
    }

    private fun computeLimitMillis(now: Long): Long {
        return Calendar.getInstance().apply {
            timeInMillis = now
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
        }.timeInMillis
    }

    fun getEventsCount(): Int = getEvents().size

    fun close() {
        // Room EventDatabase is a process-wide singleton; kept as a no-op for caller compatibility.
    }
}
