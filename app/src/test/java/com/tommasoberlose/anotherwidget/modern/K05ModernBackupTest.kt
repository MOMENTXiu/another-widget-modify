package com.tommasoberlose.anotherwidget.modern

import com.tommasoberlose.anotherwidget.global.Constants
import com.tommasoberlose.anotherwidget.helpers.BackupManager
import com.tommasoberlose.anotherwidget.helpers.BackupSchema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class K05ModernBackupTest {
    private fun doc(vararg prefs: Pair<String, Any>): BackupManager.Document =
        BackupManager.Document(
            version = 1,
            createdAt = "2026-12-16T00:00:00Z",
            appVersion = "2.3.4-hikamod.1",
            preferences = mapOf(*prefs)
        )

    @Test
    fun parseRejectsVersionLessThanOne() {
        val zero = BackupManager.parse("""{"format":"another-widget-backup","version":0,"preferences":{"showClock":true}}""")
        assertTrue(zero is BackupManager.ParseResult.Error)
        assertEquals(BackupManager.Failure.UNSUPPORTED_VERSION, (zero as BackupManager.ParseResult.Error).reason)

        val negative = BackupManager.parse("""{"format":"another-widget-backup","version":-2,"preferences":{"showClock":true}}""")
        assertTrue(negative is BackupManager.ParseResult.Error)
        assertEquals(BackupManager.Failure.UNSUPPORTED_VERSION, (negative as BackupManager.ParseResult.Error).reason)
    }

    @Test
    fun modernSchemaAcceptsK05ClockSizesAndValidFontsWhileRejectingPickerAction() {
        val entries = BackupSchema.modernEntries.associateBy { it.name }
        val clockEntry = entries.getValue("clockTextSize")
        val fontEntry = entries.getValue("customFont")

        // K05: clock sizes 12..19 are valid in modern schema (previously rejected below 20)
        assertNotNull(clockEntry.accept(12.0))
        assertNotNull(clockEntry.accept(16.0))
        assertNotNull(clockEntry.accept(300.0))
        assertNull(clockEntry.accept(11.0))
        assertNull(clockEntry.accept(301.0))

        // K05: customFont 0 (System), 1 (Google Sans), 2 (Downloaded) are valid; 3 (picker action) is rejected
        assertEquals(0, fontEntry.accept(0.0))
        assertEquals(Constants.CUSTOM_FONT_GOOGLE_SANS, fontEntry.accept(1.0))
        assertEquals(Constants.CUSTOM_FONT_DOWNLOADED, fontEntry.accept(2.0))
        assertNull(fontEntry.accept(3.0))
        assertNull(fontEntry.accept(-1.0))
    }

    @Test
    fun validateModernAcceptsClockSixteenAndSystemFontZero() {
        val plan = BackupManager.validateModern(
            document = doc(
                "clockTextSize" to 16.0,
                "customFont" to 0.0
            ),
            hasDownloadedFontFile = { false }
        )
        assertTrue("clockTextSize" in plan.restoredNames)
        assertTrue("customFont" in plan.restoredNames)
        assertFalse("clockTextSize" in plan.skippedNames)
        assertFalse("customFont" in plan.skippedNames)
    }

    @Test
    fun validateModernSkipsCustomFontPickerActionThree() {
        val plan = BackupManager.validateModern(
            document = doc("customFont" to 3.0),
            hasDownloadedFontFile = { false }
        )
        assertFalse("customFont" in plan.restoredNames)
        assertTrue("customFont" in plan.skippedNames)
    }

    @Test
    fun parseRejectsNonIntegerAndMalformedVersionValuesWithoutThrowing() {
        listOf(
            """{"format":"another-widget-backup","version":1.5,"preferences":{"showClock":true}}""",
            """{"format":"another-widget-backup","version":4294967297,"preferences":{"showClock":true}}""",
            """{"format":"another-widget-backup","version":true,"preferences":{"showClock":true}}""",
            """{"format":"another-widget-backup","version":"bad","preferences":{"showClock":true}}"""
        ).forEach { json ->
            val result = BackupManager.parse(json)
            assertTrue("Expected Error for $json, got $result", result is BackupManager.ParseResult.Error)
            assertEquals(BackupManager.Failure.NOT_A_BACKUP, (result as BackupManager.ParseResult.Error).reason)
        }
    }

    @Test
    fun endToEndModernExportParseValidateRoundTrip() {
        val json = BackupManager.buildDocument(
            preferences = mapOf(
                "clockTextSize" to 16.0,
                "customFont" to 0.0,
                "showWeather" to true,
                "weatherProviderQWeatherHost" to "example.qweatherapi.com"
            ),
            now = 1759556400000L,
            appVersion = "2.3.4-hikamod.1"
        )
        val parsed = BackupManager.parse(json)
        assertTrue(parsed is BackupManager.ParseResult.Ok)
        val document = (parsed as BackupManager.ParseResult.Ok).document

        val plan = BackupManager.validateModern(document, hasDownloadedFontFile = { false })
        assertTrue("clockTextSize" in plan.restoredNames)
        assertTrue("customFont" in plan.restoredNames)
        assertTrue("showWeather" in plan.restoredNames)
        assertTrue("weatherProviderQWeatherHost" in plan.restoredNames)
    }
}
