package com.tommasoberlose.anotherwidget.modern

import com.tommasoberlose.anotherwidget.core.state.SettingsRepository
import com.tommasoberlose.anotherwidget.core.state.SettingsSnapshot
import com.tommasoberlose.anotherwidget.core.state.SettingsStore
import com.tommasoberlose.anotherwidget.global.Constants
import com.tommasoberlose.anotherwidget.ui.compose.viewmodel.GlanceOrderViewModel
import com.tommasoberlose.anotherwidget.ui.compose.viewmodel.WeatherConfigViewModel
import com.tommasoberlose.anotherwidget.ui.compose.viewmodel.WidgetConfigSessionViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ComposeViewModelsTest {
    private val mainDispatcher = StandardTestDispatcher()

    private class InMemorySettingsStore : SettingsStore {
        var snapshot = SettingsSnapshot()
        var savedCredentialsCalls = 0

        override fun readSnapshot(): SettingsSnapshot = snapshot
        override fun runTransaction(block: () -> Unit) = block()
        override fun setQWeatherCredentials(host: String, apiKey: String, androidRestriction: Boolean) {
            savedCredentialsCalls += 1
            snapshot = snapshot.copy(
                weatherProviderQWeatherHost = host,
                hasQWeatherApiKey = apiKey.isNotBlank(),
                weatherProviderQWeatherAndroidRestriction = androidRestriction
            )
        }
        override fun setManualLocation(address: String, lat: String, lon: String) {
            snapshot = snapshot.copy(customLocationAdd = address, customLocationLat = lat, customLocationLon = lon)
        }
        override fun clearManualLocation() {
            snapshot = snapshot.copy(customLocationAdd = "", customLocationLat = "", customLocationLon = "")
        }
        override fun setGlanceProviderOrder(orderCsv: String) {
            snapshot = snapshot.copy(enabledGlanceProviderOrder = orderCsv)
        }
        override fun setDebugMode(enabled: Boolean) {
            snapshot = snapshot.copy(debugMode = enabled)
        }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        SettingsRepository.resetGenerationForTest(0L)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun weatherConfigTestDoesNotPersistAndEditsClearResult() = runTest(mainDispatcher) {
        val store = InMemorySettingsStore()
        val repo = SettingsRepository(store = store, ioDispatcher = mainDispatcher)
        val vm = WeatherConfigViewModel(repo)

        vm.updateHost("api.qweather.com")
        vm.updateApiKey("in-memory-secret")
        vm.updateAndroidRestriction(true)

        vm.testCredentials { host, key, restricted ->
            assertEquals("api.qweather.com", host)
            assertEquals("in-memory-secret", key)
            assertTrue(restricted)
            true to "Connected"
        }
        advanceUntilIdle()

        assertEquals(0, store.savedCredentialsCalls)
        assertEquals(0L, SettingsRepository.currentGeneration())
        assertEquals(true, vm.draft.value.testSuccess)
        assertEquals("Connected", vm.draft.value.testMessage)

        // Editing host clears previous test result
        vm.updateHost("other.qweather.com")
        assertNull(vm.draft.value.testSuccess)
        assertNull(vm.draft.value.testMessage)

        // Explicit save persists and increments generation
        var savedCallback = false
        vm.saveCredentials { savedCallback = true }
        advanceUntilIdle()

        assertTrue(savedCallback)
        assertEquals(1, store.savedCredentialsCalls)
        assertEquals(1L, SettingsRepository.currentGeneration())
        assertEquals("other.qweather.com", repo.settings.value.weatherProviderQWeatherHost)
    }

    @Test
    fun glanceOrderViewModelMovesProvidersAndPersistsOrder() = runTest(mainDispatcher) {
        val store = InMemorySettingsStore()
        val repo = SettingsRepository(store = store, ioDispatcher = mainDispatcher)
        val vm = GlanceOrderViewModel(repo, isFitInstalled = false)
        advanceUntilIdle()

        val initialFirst = vm.providers.value[0]
        val initialSecond = vm.providers.value[1]

        vm.moveDown(initialFirst)
        advanceUntilIdle()

        assertEquals(initialSecond, vm.providers.value[0])
        assertEquals(initialFirst, vm.providers.value[1])
        assertTrue(store.snapshot.enabledGlanceProviderOrder.startsWith("${initialSecond.id},${initialFirst.id}"))
    }

    @Test
    fun widgetConfigSessionHandlesConfigureFailureSuccessAndReplacementIntent() = runTest(mainDispatcher) {
        val vm = WidgetConfigSessionViewModel()

        // Invalid widget ID stays in normal launcher mode
        vm.onLaunchIntent(appWidgetId = 0, isWideWidget = false)
        assertFalse(vm.state.value.isConfigureMode)

        // Valid widget ID enters configure mode
        vm.onLaunchIntent(appWidgetId = 17, isWideWidget = true)
        assertTrue(vm.state.value.isConfigureMode)
        assertEquals("5×1", vm.state.value.sizeLabel)

        // Failed render emits RenderFailed instead of Confirmed
        vm.confirmAddWidget { false }
        advanceUntilIdle()
        assertTrue(vm.state.value.outcome is WidgetConfigSessionViewModel.ConfigOutcome.RenderFailed)

        // Replacement intent cancels in-flight confirmation so old ID never confirms
        val slowRender = CompletableDeferred<Boolean>()
        vm.confirmAddWidget { slowRender.await() }
        vm.onLaunchIntent(appWidgetId = 29, isWideWidget = false)
        slowRender.complete(true)
        advanceUntilIdle()
        assertEquals(29, vm.state.value.appWidgetId)
        assertEquals(WidgetConfigSessionViewModel.ConfigOutcome.Idle, vm.state.value.outcome)

        // Successful render emits Confirmed(29)
        vm.confirmAddWidget { true }
        advanceUntilIdle()
        assertEquals(WidgetConfigSessionViewModel.ConfigOutcome.Confirmed(29), vm.state.value.outcome)
    }
}
