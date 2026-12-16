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
        dao.clearAllSynced()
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
        val current = dao.getSyncState()
        dao.upsertSyncState(
            (current ?: EventSyncStateEntity()).copy(
                selectedInstanceId = event.id,
                selectedStartDate = event.startDate,
                selectedEventId = event.eventID
            )
        )
        Preferences.nextEventId = event.eventID
    }

    fun getNextEvent(): Event? {
        val state = dao.getSyncState()
        val hasSynced = state?.hasSynced ?: false
        val cursor = state.toCursor()
        val filteredEvents = getEvents()

        val result = EventSelectionEngine.resolveNextEvent(
            filteredEvents = filteredEvents,
            hasSynced = hasSynced,
            cursor = cursor,
            legacyNextEventId = Preferences.nextEventId
        )

        applySelectionResult(result, hasSynced)
        return result.event
    }

    fun getEventByEventId(id: Long): Event? {
        return dao.findFirstByEventId(id)?.toModel()
    }

    fun goToNextEvent() {
        val state = dao.getSyncState()
        val hasSynced = state?.hasSynced ?: false
        val result = EventSelectionEngine.stepNext(
            filteredEvents = getEvents(),
            hasSynced = hasSynced,
            cursor = state.toCursor(),
            legacyNextEventId = Preferences.nextEventId
        )
        applySelectionResult(result, hasSynced)
        UpdatesReceiver.setUpdates(context)
        MainWidget.updateWidget(context, "calendar_update")
    }

    fun goToPreviousEvent() {
        val state = dao.getSyncState()
        val hasSynced = state?.hasSynced ?: false
        val result = EventSelectionEngine.stepPrevious(
            filteredEvents = getEvents(),
            hasSynced = hasSynced,
            cursor = state.toCursor(),
            legacyNextEventId = Preferences.nextEventId
        )
        applySelectionResult(result, hasSynced)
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

    private fun applySelectionResult(result: EventSelectionEngine.SelectionResult, hasSynced: Boolean) {
        if (result.shouldResetLegacyPrefs) {
            resetNextEventData()
        }
        val updatedCursor = result.updatedCursor
        if (updatedCursor != null) {
            dao.upsertSyncState(
                EventSyncStateEntity(
                    hasSynced = hasSynced,
                    selectedInstanceId = updatedCursor.instanceId,
                    selectedStartDate = updatedCursor.startDate,
                    selectedEventId = updatedCursor.eventId
                )
            )
            if (result.event != null && Preferences.nextEventId != result.event.eventID) {
                Preferences.nextEventId = result.event.eventID
            }
        }
    }

    private fun EventSyncStateEntity?.toCursor(): EventSelectionEngine.Cursor {
        return if (this == null) {
            EventSelectionEngine.Cursor()
        } else {
            EventSelectionEngine.Cursor(
                instanceId = selectedInstanceId,
                startDate = selectedStartDate,
                eventId = selectedEventId
            )
        }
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
