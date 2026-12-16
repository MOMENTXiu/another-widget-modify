package com.tommasoberlose.anotherwidget.ui.compose.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tommasoberlose.anotherwidget.core.state.SettingsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Activity-layer state holder for QWeather credentials and location mode (S18).
 *
 * - Keeps API key draft strictly in memory (never written to `SavedStateHandle`, logs, or backup).
 * - Testing credentials never persists preferences and clears its "Tested input" result on any edit.
 * - Saving commits atomically via [SettingsRepository.saveQWeatherCredentials] (bumping generation).
 */
class WeatherConfigViewModel(
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    data class DraftState(
        val host: String = "",
        val apiKey: String = "",
        val androidRestriction: Boolean = false,
        val isTesting: Boolean = false,
        val testSuccess: Boolean? = null,
        val testMessage: String? = null,
        val isSaving: Boolean = false
    )

    private val _draft = MutableStateFlow(
        DraftState(
            host = settingsRepository.settings.value.weatherProviderQWeatherHost,
            apiKey = "",
            androidRestriction = settingsRepository.settings.value.weatherProviderQWeatherAndroidRestriction
        )
    )
    val draft: StateFlow<DraftState> = _draft.asStateFlow()

    private var testJob: Job? = null

    fun loadDraftFromSettings(initialApiKey: String = "") {
        testJob?.cancel()
        val snap = settingsRepository.settings.value
        _draft.value = DraftState(
            host = snap.weatherProviderQWeatherHost,
            apiKey = initialApiKey,
            androidRestriction = snap.weatherProviderQWeatherAndroidRestriction
        )
    }

    fun updateHost(host: String) {
        testJob?.cancel()
        _draft.update {
            it.copy(host = host, isTesting = false, testSuccess = null, testMessage = null)
        }
    }

    fun updateApiKey(apiKey: String) {
        testJob?.cancel()
        _draft.update {
            it.copy(apiKey = apiKey, isTesting = false, testSuccess = null, testMessage = null)
        }
    }

    fun updateAndroidRestriction(enabled: Boolean) {
        testJob?.cancel()
        _draft.update {
            it.copy(androidRestriction = enabled, isTesting = false, testSuccess = null, testMessage = null)
        }
    }

    fun testCredentials(
        verifier: suspend (host: String, apiKey: String, androidRestriction: Boolean) -> Pair<Boolean, String>
    ) {
        testJob?.cancel()
        val current = _draft.value
        _draft.update { it.copy(isTesting = true, testSuccess = null, testMessage = null) }
        testJob = viewModelScope.launch {
            val (ok, msg) = try {
                verifier(current.host.trim(), current.apiKey.trim(), current.androidRestriction)
            } catch (ex: Exception) {
                false to (ex.javaClass.simpleName)
            }
            _draft.update {
                it.copy(
                    isTesting = false,
                    testSuccess = ok,
                    testMessage = msg
                )
            }
        }
    }

    fun saveCredentials(onSaved: () -> Unit = {}) {
        testJob?.cancel()
        val current = _draft.value
        _draft.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            settingsRepository.saveQWeatherCredentials(
                host = current.host,
                apiKey = current.apiKey,
                androidRestriction = current.androidRestriction
            )
            _draft.update { it.copy(isSaving = false) }
            onSaved()
        }
    }

    fun clearManualLocation(onCleared: () -> Unit = {}) {
        viewModelScope.launch {
            settingsRepository.clearManualLocation()
            onCleared()
        }
    }

    class Factory(private val settingsRepository: SettingsRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return WeatherConfigViewModel(settingsRepository) as T
        }
    }
}
