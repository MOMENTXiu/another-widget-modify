package com.tommasoberlose.anotherwidget

import com.tommasoberlose.anotherwidget.db.EventSelectionEngine
import com.tommasoberlose.anotherwidget.db.EventSelectionEngine.Cursor
import com.tommasoberlose.anotherwidget.models.Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EventSelectionEngineTest {
    private val t1 = 1_700_000_000_000L
    private val t2 = t1 + 3_600_000L
    private val t3 = t2 + 3_600_000L

    @Test
    fun preSyncEmptyDbPreservesLegacyCursorPrefs() {
        val result = EventSelectionEngine.resolveNextEvent(
            filteredEvents = emptyList(),
            hasSynced = false,
            cursor = Cursor(),
            legacyNextEventId = 42L
        )
        assertNull(result.event)
        assertNull(result.updatedCursor)
        assertFalse("Must not wipe legacy prefs before first confirmed Room sync", result.shouldResetLegacyPrefs)
    }

    @Test
    fun confirmedEmptySyncResetsLegacyCursorPrefs() {
        val result = EventSelectionEngine.resolveNextEvent(
            filteredEvents = emptyList(),
            hasSynced = true,
            cursor = Cursor(instanceId = 1L, startDate = t1, eventId = 42L),
            legacyNextEventId = 42L
        )
        assertNull(result.event)
        assertTrue(result.shouldResetLegacyPrefs)
    }

    @Test
    fun repeatingEventsWithSameEventIdAdvanceAndWrapCleanly() {
        val occ1 = Event(id = 101L, eventID = 42L, title = "Standup", startDate = t1, endDate = t1 + 1800_000L)
        val occ2 = Event(id = 102L, eventID = 42L, title = "Standup", startDate = t2, endDate = t2 + 1800_000L)
        val occ3 = Event(id = 103L, eventID = 99L, title = "Review", startDate = t3, endDate = t3 + 1800_000L)
        val events = listOf(occ1, occ2, occ3)

        val initial = EventSelectionEngine.resolveNextEvent(events, hasSynced = true, cursor = Cursor(), legacyNextEventId = -1L)
        assertEquals(101L, initial.event?.id)

        val next1 = EventSelectionEngine.stepNext(events, hasSynced = true, cursor = initial.updatedCursor!!, legacyNextEventId = 42L)
        assertEquals("Must advance to second occurrence despite shared eventID", 102L, next1.event?.id)

        val resolvedAfterNext1 = EventSelectionEngine.resolveNextEvent(events, hasSynced = true, cursor = next1.updatedCursor!!, legacyNextEventId = 42L)
        assertEquals(102L, resolvedAfterNext1.event?.id)

        val next2 = EventSelectionEngine.stepNext(events, hasSynced = true, cursor = next1.updatedCursor!!, legacyNextEventId = 42L)
        assertEquals(103L, next2.event?.id)

        val wrapNext = EventSelectionEngine.stepNext(events, hasSynced = true, cursor = next2.updatedCursor!!, legacyNextEventId = 99L)
        assertEquals(101L, wrapNext.event?.id)

        val prevWrap = EventSelectionEngine.stepPrevious(events, hasSynced = true, cursor = wrapNext.updatedCursor!!, legacyNextEventId = 42L)
        assertEquals(103L, prevWrap.event?.id)
    }

    @Test
    fun filteredOutSavedEventFallsBackToFirstFilteredEvent() {
        val filteredIn = Event(id = 201L, eventID = 10L, title = "Visible", startDate = t1, endDate = t2)
        // Saved cursor pointed to an all-day event (id=202, eventID=20) that is no longer in filteredEvents
        val result = EventSelectionEngine.resolveNextEvent(
            filteredEvents = listOf(filteredIn),
            hasSynced = true,
            cursor = Cursor(instanceId = 202L, startDate = t2, eventId = 20L),
            legacyNextEventId = 20L
        )
        assertEquals(201L, result.event?.id)
        assertEquals(10L, result.updatedCursor?.eventId)
    }
}
