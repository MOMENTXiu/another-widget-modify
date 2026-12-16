package com.tommasoberlose.anotherwidget.db

import com.tommasoberlose.anotherwidget.models.Event

/**
 * Pure selection and paging rules for cached calendar events.
 *
 * Kept free of Android/Room framework calls so all edge cases (pre-sync empty DB,
 * repeating occurrences sharing the same [Event.eventID], and filter invalidation)
 * are directly verified by JVM unit tests.
 */
internal object EventSelectionEngine {
    data class Cursor(
        val instanceId: Long = EventSyncStateEntity.NO_SELECTION,
        val startDate: Long = EventSyncStateEntity.NO_SELECTION,
        val eventId: Long = EventSyncStateEntity.NO_SELECTION
    )

    data class SelectionResult(
        val event: Event?,
        val updatedCursor: Cursor?,
        val shouldResetLegacyPrefs: Boolean
    )

    fun resolveNextEvent(
        filteredEvents: List<Event>,
        hasSynced: Boolean,
        cursor: Cursor,
        legacyNextEventId: Long
    ): SelectionResult {
        if (filteredEvents.isEmpty()) {
            return SelectionResult(
                event = null,
                updatedCursor = if (hasSynced) Cursor() else null,
                shouldResetLegacyPrefs = hasSynced
            )
        }

        val currentIndex = findCurrentIndex(filteredEvents, cursor, legacyNextEventId)
        val selected = if (currentIndex >= 0) filteredEvents[currentIndex] else filteredEvents.first()
        val newCursor = Cursor(
            instanceId = selected.id,
            startDate = selected.startDate,
            eventId = selected.eventID
        )
        return SelectionResult(
            event = selected,
            updatedCursor = newCursor,
            shouldResetLegacyPrefs = false
        )
    }

    fun stepNext(
        filteredEvents: List<Event>,
        hasSynced: Boolean,
        cursor: Cursor,
        legacyNextEventId: Long
    ): SelectionResult {
        if (filteredEvents.isEmpty()) {
            return SelectionResult(
                event = null,
                updatedCursor = if (hasSynced) Cursor() else null,
                shouldResetLegacyPrefs = hasSynced
            )
        }
        val index = findCurrentIndex(filteredEvents, cursor, legacyNextEventId)
        val target = if (index in 0 until filteredEvents.size - 1) {
            filteredEvents[index + 1]
        } else {
            filteredEvents.first()
        }
        return SelectionResult(
            event = target,
            updatedCursor = Cursor(target.id, target.startDate, target.eventID),
            shouldResetLegacyPrefs = false
        )
    }

    fun stepPrevious(
        filteredEvents: List<Event>,
        hasSynced: Boolean,
        cursor: Cursor,
        legacyNextEventId: Long
    ): SelectionResult {
        if (filteredEvents.isEmpty()) {
            return SelectionResult(
                event = null,
                updatedCursor = if (hasSynced) Cursor() else null,
                shouldResetLegacyPrefs = hasSynced
            )
        }
        val index = findCurrentIndex(filteredEvents, cursor, legacyNextEventId)
        val target = if (index > 0) {
            filteredEvents[index - 1]
        } else {
            filteredEvents.last()
        }
        return SelectionResult(
            event = target,
            updatedCursor = Cursor(target.id, target.startDate, target.eventID),
            shouldResetLegacyPrefs = false
        )
    }

    internal fun findCurrentIndex(
        events: List<Event>,
        cursor: Cursor,
        legacyNextEventId: Long
    ): Int {
        // When our occurrence cursor matches the legacy preference eventID (or legacy pref is unset),
        // prefer exact (instanceId, startDate) matching so repeating occurrences sharing eventID advance cleanly.
        val cursorMatchesLegacy = cursor.instanceId != EventSyncStateEntity.NO_SELECTION &&
            (legacyNextEventId == EventSyncStateEntity.NO_SELECTION || cursor.eventId == legacyNextEventId)

        if (cursorMatchesLegacy) {
            val exact = events.indexOfFirst {
                it.id == cursor.instanceId && it.startDate == cursor.startDate
            }
            if (exact >= 0) return exact

            val byInstance = events.indexOfFirst { it.id == cursor.instanceId }
            if (byInstance >= 0) return byInstance
        }

        if (legacyNextEventId != EventSyncStateEntity.NO_SELECTION) {
            val byEventId = events.indexOfFirst { it.eventID == legacyNextEventId }
            if (byEventId >= 0) return byEventId
        }

        return -1
    }
}
