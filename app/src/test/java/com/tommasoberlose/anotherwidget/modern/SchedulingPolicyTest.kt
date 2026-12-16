package com.tommasoberlose.anotherwidget.modern

import com.tommasoberlose.anotherwidget.core.scheduling.SchedulingPolicy
import com.tommasoberlose.anotherwidget.global.Constants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SchedulingPolicyTest {

    private val now = 1_700_000_000_000L

    @Test
    fun `in-window future event schedules countdown step instead of raw epoch comparison bug`() {
        val eventStart = now + 45 * 60_000L
        val eventEnd = eventStart + 60 * 60_000L

        val plan = SchedulingPolicy.computeEventUpdateTrigger(
            nowMillis = now,
            eventStartMillis = eventStart,
            eventEndMillis = eventEnd,
            showUntilCode = 1, // 6 hours
            updateFrequencyCode = Constants.WidgetUpdateFrequency.DEFAULT.rawValue
        )

        // With 45 min remaining and DEFAULT frequency, next step is 30 min before start (now + 15m).
        assertEquals(eventStart - 30 * 60_000L, plan.triggerAtMillis)
        assertTrue(plan.includeEventIdExtra)
    }

    @Test
    fun `out-of-window future event wakes when entering showUntil window`() {
        val eventStart = now + 10 * 3_600_000L
        val eventEnd = eventStart + 3_600_000L

        val plan = SchedulingPolicy.computeEventUpdateTrigger(
            nowMillis = now,
            eventStartMillis = eventStart,
            eventEndMillis = eventEnd,
            showUntilCode = 1, // 6 hours
            updateFrequencyCode = Constants.WidgetUpdateFrequency.DEFAULT.rawValue
        )

        assertEquals(eventStart - 6 * 3_600_000L, plan.triggerAtMillis)
        assertTrue(plan.includeEventIdExtra)
    }

    @Test
    fun `ongoing event schedules refresh at event end without eventId extra`() {
        val eventStart = now - 10 * 60_000L
        val eventEnd = now + 20 * 60_000L

        val plan = SchedulingPolicy.computeEventUpdateTrigger(
            nowMillis = now,
            eventStartMillis = eventStart,
            eventEndMillis = eventEnd,
            showUntilCode = 1,
            updateFrequencyCode = Constants.WidgetUpdateFrequency.DEFAULT.rawValue
        )

        assertEquals(eventEnd, plan.triggerAtMillis)
        assertFalse(plan.includeEventIdExtra)
    }

    @Test
    fun `trigger respects minimum 2-minute floor`() {
        val eventStart = now - 10 * 60_000L
        val eventEnd = now + 30_000L

        val plan = SchedulingPolicy.computeEventUpdateTrigger(
            nowMillis = now,
            eventStartMillis = eventStart,
            eventEndMillis = eventEnd,
            showUntilCode = 1,
            updateFrequencyCode = Constants.WidgetUpdateFrequency.DEFAULT.rawValue
        )

        assertEquals(now + SchedulingPolicy.MIN_ALARM_LEAD_MS, plan.triggerAtMillis)
    }

    @Test
    fun `weather refresh period codes map to expected minutes`() {
        assertEquals(30L, SchedulingPolicy.weatherRefreshIntervalMinutes(0))
        assertEquals(60L, SchedulingPolicy.weatherRefreshIntervalMinutes(1))
        assertEquals(180L, SchedulingPolicy.weatherRefreshIntervalMinutes(2))
        assertEquals(360L, SchedulingPolicy.weatherRefreshIntervalMinutes(3))
        assertEquals(720L, SchedulingPolicy.weatherRefreshIntervalMinutes(4))
        assertEquals(1440L, SchedulingPolicy.weatherRefreshIntervalMinutes(5))
    }

    @Test
    fun `notification timeout request code is unified to 28943`() {
        assertEquals(28943, SchedulingPolicy.NOTIFICATION_TIMEOUT_REQUEST_CODE)
    }

    @Test
    fun `recurring event occurrences produce distinct URIs and request codes`() {
        val uri1 = SchedulingPolicy.eventOccurrenceUriString(instanceId = 101L, startDate = now + 3_600_000L)
        val uri2 = SchedulingPolicy.eventOccurrenceUriString(instanceId = 102L, startDate = now + 90_000_000L)
        val rc1 = SchedulingPolicy.eventOccurrenceRequestCode(instanceId = 101L, startDate = now + 3_600_000L)
        val rc2 = SchedulingPolicy.eventOccurrenceRequestCode(instanceId = 102L, startDate = now + 90_000_000L)

        assertTrue(uri1 != uri2)
        assertTrue(rc1 != rc2)
    }
}
