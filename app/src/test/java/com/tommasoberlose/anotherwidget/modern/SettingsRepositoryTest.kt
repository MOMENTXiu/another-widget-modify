package com.tommasoberlose.anotherwidget.modern

import com.tommasoberlose.anotherwidget.core.state.SettingsRepository
import com.tommasoberlose.anotherwidget.core.state.SettingsSnapshot
import com.tommasoberlose.anotherwidget.core.state.SettingsStore
import com.tommasoberlose.anotherwidget.global.Constants
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsRepositoryTest {
    private class FakeSettingsStore(initial: SettingsSnapshot = SettingsSnapshot()) : SettingsStore {
        var snapshot: SettingsSnapshot = initial

        override fun readSnapshot(): SettingsSnapshot = snapshot

        override fun runTransaction(block: () -> Unit) {
            block()
        }

        override fun setQWeatherCredentials(
            host: String,
            apiKey: String?,
            clearApiKey: Boolean,
            androidRestriction: Boolean
        ) {
            snapshot = snapshot.copy(
                weatherProviderQWeatherHost = host,
                hasQWeatherApiKey = when {
                    clearApiKey -> false
                    apiKey != null -> apiKey.isNotBlank()
                    else -> snapshot.hasQWeatherApiKey
                },
                weatherProviderQWeatherAndroidRestriction = androidRestriction
            )
        }

        override fun setManualLocation(address: String, lat: String, lon: String) {
            snapshot = snapshot.copy(
                customLocationAdd = address,
                customLocationLat = lat,
                customLocationLon = lon
            )
        }

        override fun clearManualLocation() {
            snapshot = snapshot.copy(
                customLocationAdd = "",
                customLocationLat = "",
                customLocationLon = ""
            )
        }

        override fun setGlanceProviderOrder(orderCsv: String) {
            snapshot = snapshot.copy(enabledGlanceProviderOrder = orderCsv)
        }

        override fun setDebugMode(enabled: Boolean) {
            snapshot = snapshot.copy(debugMode = enabled)
        }
    }

    @Test
    fun credentialsAndLocationUpdatesEmitSnapshotAndIncrementGeneration() = runTest {
        SettingsRepository.resetGenerationForTest(0L)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = FakeSettingsStore()
        val repo = SettingsRepository(store = store, ioDispatcher = dispatcher)

        assertEquals(0L, repo.currentWeatherConfigGeneration())
        assertEquals(0L, SettingsRepository.currentGeneration())
        assertFalse(repo.settings.value.isManualLocation)

        val gen1 = repo.saveQWeatherCredentials("  api.qweather.com ", " secret-key ", true)
        assertEquals(1L, gen1)
        assertEquals(1L, repo.weatherConfigGeneration.value)
        assertEquals(1L, SettingsRepository.currentGeneration())
        assertEquals("api.qweather.com", repo.settings.value.weatherProviderQWeatherHost)
        assertTrue(repo.settings.value.hasQWeatherApiKey)
        assertTrue(repo.settings.value.weatherProviderQWeatherAndroidRestriction)

        val gen2 = repo.setManualLocation(" Tokyo ", " 35.68 ", " 139.76 ")
        assertEquals(2L, gen2)
        assertEquals(2L, SettingsRepository.currentGeneration())
        assertTrue(repo.settings.value.isManualLocation)
        assertEquals("Tokyo", repo.settings.value.customLocationAdd)
        assertEquals("35.68", repo.settings.value.customLocationLat)
        assertEquals("139.76", repo.settings.value.customLocationLon)

        val gen3 = repo.clearManualLocation()
        assertEquals(3L, gen3)
        assertEquals(3L, SettingsRepository.currentGeneration())
        assertFalse(repo.settings.value.isManualLocation)
        assertEquals("", repo.settings.value.customLocationLat)
    }

    @Test
    fun glanceOrderAndDebugModeUpdateSnapshotWithoutBumpingWeatherGeneration() = runTest {
        SettingsRepository.resetGenerationForTest(0L)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = FakeSettingsStore()
        val repo = SettingsRepository(store = store, ioDispatcher = dispatcher)

        repo.saveGlanceProviderOrder(
            listOf(Constants.GlanceProviderId.GREETINGS, Constants.GlanceProviderId.NEXT_CLOCK_ALARM)
        )
        assertEquals("GREETINGS,NEXT_CLOCK_ALARM", repo.settings.value.enabledGlanceProviderOrder)
        assertEquals(0L, repo.currentWeatherConfigGeneration())

        repo.setDebugMode(true)
        assertTrue(repo.settings.value.debugMode)
        assertEquals(0L, repo.currentWeatherConfigGeneration())
    }

    @Test
    fun defaultSnapshotMatchesLegacyPreferencesDefaults() {
        val defaults = SettingsSnapshot()
        assertEquals(Constants.WidgetAlign.CENTER.rawValue, defaults.widgetAlign)
        assertEquals("regular", defaults.customFontVariant)
        assertFalse(defaults.showNextAlarm)
        assertFalse(defaults.showBatteryCharging)
        assertFalse(defaults.showNotifications)
        assertFalse(defaults.showMusic)
    }
}
