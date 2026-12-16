package com.tommasoberlose.anotherwidget.modern

import com.tommasoberlose.anotherwidget.core.rules.DateFormatRules
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DateFormatRulesTest {
    private val epoch = 1735689600000L // 2025-01-01 00:00:00 UTC (Wednesday)

    @Test
    fun validPatternFormatsWithCasingModes() {
        val previous = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            val plain = DateFormatRules.validateAndFormat("EEEE, MMM d", epoch, Locale.US)
            assertEquals(DateFormatRules.ValidationResult.Valid("Wednesday, Jan 1"), plain)

            val upper = DateFormatRules.validateAndFormat(
                "EEEE, MMM d",
                epoch,
                Locale.US,
                uppercase = true
            )
            assertEquals(DateFormatRules.ValidationResult.Valid("WEDNESDAY, JAN 1"), upper)

            val cap = DateFormatRules.applyCasing("wednesday, jan 1", Locale.US, capitalizeWords = true)
            assertEquals("Wednesday, Jan 1", cap)
        } finally {
            TimeZone.setDefault(previous)
        }
    }

    @Test
    fun blankAndMalformedPatternsReturnInvalid() {
        assertTrue(
            DateFormatRules.validateAndFormat("   ", epoch, Locale.US) is DateFormatRules.ValidationResult.Invalid
        )
        assertTrue(
            DateFormatRules.validateAndFormat("yyyy-'unclosed", epoch, Locale.US) is DateFormatRules.ValidationResult.Invalid
        )
    }
}
