package com.tommasoberlose.anotherwidget.modern

import com.tommasoberlose.anotherwidget.core.rules.GlanceCandidateEngine
import com.tommasoberlose.anotherwidget.core.rules.GlanceCandidateEngine.GlanceInput
import com.tommasoberlose.anotherwidget.core.rules.GlanceCandidateEngine.GreetingBucket
import com.tommasoberlose.anotherwidget.global.Constants.GlanceProviderId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GlanceCandidateEngineTest {
    @Test
    fun nightGreetingWindowCoversLateNightAndEarlyMorning() {
        assertEquals(GreetingBucket.NIGHT, GlanceCandidateEngine.greetingBucket(22))
        assertEquals(GreetingBucket.NIGHT, GlanceCandidateEngine.greetingBucket(23))
        assertEquals(GreetingBucket.NIGHT, GlanceCandidateEngine.greetingBucket(0))
        assertEquals(GreetingBucket.NIGHT, GlanceCandidateEngine.greetingBucket(4))
        assertTrue(GlanceCandidateEngine.isGreetingWindowActive(23))
        assertTrue(GlanceCandidateEngine.isGreetingWindowActive(2))

        assertEquals(GreetingBucket.MORNING, GlanceCandidateEngine.greetingBucket(5))
        assertEquals(GreetingBucket.MORNING, GlanceCandidateEngine.greetingBucket(8))
        assertEquals(GreetingBucket.NONE, GlanceCandidateEngine.greetingBucket(9))
        assertEquals(GreetingBucket.NONE, GlanceCandidateEngine.greetingBucket(18))
        assertEquals(GreetingBucket.EVENING, GlanceCandidateEngine.greetingBucket(19))
        assertEquals(GreetingBucket.EVENING, GlanceCandidateEngine.greetingBucket(21))
    }

    @Test
    fun batteryToggleRespectsParenthesesPrecedence() {
        val disabledWithLowBattery = GlanceInput(
            showBatteryCharging = false,
            isCharging = false,
            isBatteryLevelLow = true
        )
        assertFalse(
            "Low battery must NOT show when showBatteryCharging toggle is false",
            GlanceCandidateEngine.isProviderActive(GlanceProviderId.BATTERY_LEVEL_LOW, disabledWithLowBattery)
        )
        assertFalse(GlanceCandidateEngine.shouldShowGlance(disabledWithLowBattery))

        val enabledWithLowBattery = disabledWithLowBattery.copy(showBatteryCharging = true)
        assertTrue(
            GlanceCandidateEngine.isProviderActive(GlanceProviderId.BATTERY_LEVEL_LOW, enabledWithLowBattery)
        )
        assertEquals(GlanceProviderId.BATTERY_LEVEL_LOW, GlanceCandidateEngine.selectActiveProvider(enabledWithLowBattery))
    }

    @Test
    fun fitProviderRequiresFitInstalledAndPositiveSteps() {
        val fitNotInstalled = GlanceInput(
            isFitInstalled = false,
            showDailySteps = true,
            googleFitSteps = 5000L
        )
        assertFalse(GlanceCandidateEngine.resolveProviderOrder("", isFitInstalled = false).contains(GlanceProviderId.GOOGLE_FIT_STEPS))
        assertNull(GlanceCandidateEngine.selectActiveProvider(fitNotInstalled))

        val fitInstalled = fitNotInstalled.copy(isFitInstalled = true)
        assertTrue(GlanceCandidateEngine.resolveProviderOrder("", isFitInstalled = true).contains(GlanceProviderId.GOOGLE_FIT_STEPS))
        assertEquals(GlanceProviderId.GOOGLE_FIT_STEPS, GlanceCandidateEngine.selectActiveProvider(fitInstalled))
    }

    @Test
    fun dedicatedEventPrecedenceChecksActualActiveEventAvailability() {
        val withActiveEvent = GlanceInput(
            showEvents = true,
            showEventsAsGlanceProvider = false,
            hasCalendarPermission = true,
            hasActiveEvent = true,
            customNotes = "Buy milk"
        )
        assertTrue(GlanceCandidateEngine.isDedicatedEventActive(withActiveEvent))
        assertNull(GlanceCandidateEngine.selectActiveProvider(withActiveEvent))
        assertFalse(GlanceCandidateEngine.shouldShowGlance(withActiveEvent))

        // When no active event exists, Glance falls through to active candidates
        val noActiveEvent = withActiveEvent.copy(hasActiveEvent = false)
        assertFalse(GlanceCandidateEngine.isDedicatedEventActive(noActiveEvent))
        assertEquals(GlanceProviderId.CUSTOM_INFO, GlanceCandidateEngine.selectActiveProvider(noActiveEvent))

        // When showEventsAsGlanceProvider is enabled, Glance order governs
        val eventAsGlance = withActiveEvent.copy(
            showEventsAsGlanceProvider = true,
            savedOrderCsv = "EVENTS,CUSTOM_INFO"
        )
        assertEquals(GlanceProviderId.EVENTS, GlanceCandidateEngine.selectActiveProvider(eventAsGlance))
    }

    @Test
    fun providerOrderPreservesSavedOrderAndAppendsMissingDefaults() {
        val order = GlanceCandidateEngine.resolveProviderOrder(
            savedOrderCsv = "GREETINGS,UNKNOWN_ID,GREETINGS,CUSTOM_INFO",
            isFitInstalled = false
        )
        assertEquals(GlanceProviderId.GREETINGS, order[0])
        assertEquals(GlanceProviderId.CUSTOM_INFO, order[1])
        assertEquals(7, order.size)
        assertFalse(order.contains(GlanceProviderId.GOOGLE_FIT_STEPS))
    }

    @Test
    fun packageFilterUsesExactTokenMatchingNotSubstrings() {
        assertTrue(GlanceCandidateEngine.isPackageAccepted("", "com.spotify.music"))
        assertFalse(
            "Substring must not match a longer package name",
            GlanceCandidateEngine.isPackageAccepted("com.spotify.music.beta", "com.spotify.music")
        )
        assertTrue(
            GlanceCandidateEngine.isPackageAccepted("com.spotify.music.beta, com.spotify.music", "com.spotify.music")
        )

        val added = GlanceCandidateEngine.togglePackageInFilter("com.spotify.music.beta", "com.spotify.music")
        assertEquals("com.spotify.music.beta,com.spotify.music", added)

        val removed = GlanceCandidateEngine.togglePackageInFilter(added, "com.spotify.music")
        assertEquals("com.spotify.music.beta", removed)
    }
}
