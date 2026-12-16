package com.tommasoberlose.anotherwidget.modern

import androidx.lifecycle.SavedStateHandle
import com.tommasoberlose.anotherwidget.core.state.SettingsMutation
import com.tommasoberlose.anotherwidget.core.state.SettingsRepository
import com.tommasoberlose.anotherwidget.core.state.SettingsSnapshot
import com.tommasoberlose.anotherwidget.core.state.SettingsStore
import com.tommasoberlose.anotherwidget.ui.compose.viewmodel.EditorViewModel
import com.tommasoberlose.anotherwidget.ui.compose.viewmodel.GlanceOrderViewModel
import com.tommasoberlose.anotherwidget.ui.compose.viewmodel.WeatherConfigViewModel
import com.tommasoberlose.anotherwidget.ui.compose.viewmodel.WidgetConfigSessionViewModel
import kotlinx.coroutines.CancellationException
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

    private class InMemorySettingsStore(initialApiKey: String = "") : SettingsStore {
        var storedApiKey: String = initialApiKey
        var snapshot = SettingsSnapshot(hasQWeatherApiKey = initialApiKey.isNotBlank())
        var savedCredentialsCalls = 0

        override fun readSnapshot(): SettingsSnapshot = snapshot
        override fun runTransaction(block: () -> Unit) = block()
        override fun setQWeatherCredentials(
            host: String,
            apiKey: String?,
            clearApiKey: Boolean,
            androidRestriction: Boolean
        ) {
            savedCredentialsCalls += 1
            when {
                clearApiKey -> storedApiKey = ""
                apiKey != null -> storedApiKey = apiKey
            }
            snapshot = snapshot.copy(
                weatherProviderQWeatherHost = host,
                hasQWeatherApiKey = storedApiKey.isNotBlank(),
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
        override fun applyMutation(mutation: SettingsMutation) {
            snapshot = when (mutation) {
                is SettingsMutation.ShowEvents -> snapshot.copy(showEvents = mutation.enabled)
                is SettingsMutation.OpenEventDetails -> snapshot.copy(openEventDetails = mutation.enabled)
                else -> snapshot
            }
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
    fun hostOnlySavePreservesStoredApiKeyAndClearsInMemorySecret() = runTest(mainDispatcher) {
        val store = InMemorySettingsStore(initialApiKey = "existing-secret-key")
        val repo = SettingsRepository(store = store, ioDispatcher = mainDispatcher)
        val vm = WeatherConfigViewModel(repo)

        // Edit only host (leave apiKey blank/untouched) -> existing stored key MUST be preserved!
        vm.updateHost("new-host.qweatherapi.com")
        vm.saveCredentials()
        advanceUntilIdle()

        assertEquals("new-host.qweatherapi.com", repo.settings.value.weatherProviderQWeatherHost)
        assertEquals("existing-secret-key", store.storedApiKey)
        assertTrue(repo.settings.value.hasQWeatherApiKey)
        assertEquals(1L, vm.credentialsSavedEvent.value)
        assertEquals(1L, SettingsRepository.currentGeneration())

        // Typing then deleting back to blank without explicit clearApiKey MUST also preserve stored key
        vm.updateApiKey("temp")
        vm.updateApiKey("")
        vm.saveCredentials()
        advanceUntilIdle()
        assertEquals("existing-secret-key", store.storedApiKey)
        assertTrue(repo.settings.value.hasQWeatherApiKey)

        // Explicit clear removes the stored key
        vm.markClearStoredApiKey()
        vm.saveCredentials()
        advanceUntilIdle()

        assertEquals("", store.storedApiKey)
        assertFalse(repo.settings.value.hasQWeatherApiKey)
    }

    @Test
    fun weatherConfigTestRethrowsCancellationWithoutWritingError() = runTest(mainDispatcher) {
        val store = InMemorySettingsStore()
        val repo = SettingsRepository(store = store, ioDispatcher = mainDispatcher)
        val vm = WeatherConfigViewModel(repo)

        val gate = CompletableDeferred<Pair<Boolean, String>>()
        vm.updateHost("api.qweather.com")
        vm.updateApiKey("in-memory-secret")
        vm.testCredentials { _, _, _ -> gate.await() }
        // Advance so test job starts and suspends on gate
        mainDispatcher.scheduler.runCurrent()
        assertTrue(vm.draft.value.isTesting)
        assertFalse("Save must be disabled while test is running", vm.draft.value.canSave)

        // Editing cancels the active test (CancellationException must NOT write an error message)
        vm.updateHost("other.qweather.com")
        gate.cancel(CancellationException("cancelled"))
        advanceUntilIdle()

        assertFalse(vm.draft.value.isTesting)
        assertNull(vm.draft.value.testSuccess)
        assertNull(vm.draft.value.testMessage)
        assertEquals(0, store.savedCredentialsCalls)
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
    fun widgetConfigSessionPersistsInSavedStateAndAwaitsRenderBeforeConfirm() = runTest(mainDispatcher) {
        val handle = SavedStateHandle()
        val vm = WidgetConfigSessionViewModel(handle)

        // Invalid widget ID stays in normal launcher mode
        vm.onLaunchIntent(appWidgetId = 0, isWideWidget = false)
        assertFalse(vm.state.value.isConfigureMode)

        // Valid widget ID enters configure mode and persists in SavedStateHandle
        vm.onLaunchIntent(appWidgetId = 17, isWideWidget = true)
        val recreatedVm = WidgetConfigSessionViewModel(handle)
        assertTrue(recreatedVm.state.value.isConfigureMode)
        assertEquals(17, recreatedVm.state.value.appWidgetId)
        assertEquals("5×1", recreatedVm.state.value.sizeLabel)

        // Failed render emits RenderFailed instead of Confirmed
        recreatedVm.confirmAddWidget { false }
        advanceUntilIdle()
        assertTrue(recreatedVm.state.value.outcome is WidgetConfigSessionViewModel.ConfigOutcome.RenderFailed)

        // Replacement intent cancels in-flight confirmation so old ID never confirms
        val slowRender = CompletableDeferred<Boolean>()
        recreatedVm.confirmAddWidget { slowRender.await() }
        recreatedVm.onLaunchIntent(appWidgetId = 29, isWideWidget = false)
        slowRender.complete(true)
        advanceUntilIdle()
        assertEquals(29, recreatedVm.state.value.appWidgetId)
        assertEquals(WidgetConfigSessionViewModel.ConfigOutcome.Idle, recreatedVm.state.value.outcome)

        // Successful render emits Confirmed(29) only after render completes
        val renderGate = CompletableDeferred<Boolean>()
        recreatedVm.confirmAddWidget { renderGate.await() }
        mainDispatcher.scheduler.runCurrent()
        assertTrue(recreatedVm.state.value.isConfirming)
        assertEquals(WidgetConfigSessionViewModel.ConfigOutcome.Idle, recreatedVm.state.value.outcome)
        renderGate.complete(true)
        advanceUntilIdle()
        assertEquals(WidgetConfigSessionViewModel.ConfigOutcome.Confirmed(29), recreatedVm.state.value.outcome)
    }

    @Test
    fun editorViewModelPersistsMutationBeforeInvokingSideEffectCallback() = runTest(mainDispatcher) {
        val store = InMemorySettingsStore()
        val repo = SettingsRepository(store = store, ioDispatcher = mainDispatcher)
        val vm = EditorViewModel(repo)

        var seenPersistedValue = false
        vm.setShowEvents(true) {
            seenPersistedValue = repo.settings.value.showEvents
        }
        advanceUntilIdle()
        assertTrue(seenPersistedValue)
    }
}
