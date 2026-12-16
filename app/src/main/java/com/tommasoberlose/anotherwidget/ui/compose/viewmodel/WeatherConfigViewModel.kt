package com.tommasoberlose.anotherwidget.ui.compose.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tommasoberlose.anotherwidget.core.state.SettingsRepository
import kotlinx.coroutines.CancellationException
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
 * - Tracks [DraftState.apiKeyEdited] and [DraftState.clearApiKey] so saving host or Android
 *   restriction with an untouched blank API key field NEVER erases an existing stored key (B03).
 * - Rethrows [CancellationException] during test runs and always resets `isSaving` in `finally` (B04).
 */
class WeatherConfigViewModel(
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    data class DraftState(
        val host: String = "",
        val apiKey: String = "",
        val apiKeyEdited: Boolean = false,
        val clearApiKey: Boolean = false,
        val androidRestriction: Boolean = false,
        val isTesting: Boolean = false,
        val testSuccess: Boolean? = null,
        val testMessage: String? = null,
        val isSaving: Boolean = false
    ) {
        val canSave: Boolean get() = !isTesting && !isSaving
    }

    private val _draft = MutableStateFlow(
        DraftState(
            host = settingsRepository.settings.value.weatherProviderQWeatherHost,
            apiKey = "",
            apiKeyEdited = false,
            clearApiKey = false,
            androidRestriction = settingsRepository.settings.value.weatherProviderQWeatherAndroidRestriction
        )
    )
    val draft: StateFlow<DraftState> = _draft.asStateFlow()

    private val _credentialsSavedEvent = MutableStateFlow(0L)
    val credentialsSavedEvent: StateFlow<Long> = _credentialsSavedEvent.asStateFlow()

    private val _manualLocationClearedEvent = MutableStateFlow(0L)
    val manualLocationClearedEvent: StateFlow<Long> = _manualLocationClearedEvent.asStateFlow()

    private var testJob: Job? = null

    fun loadDraftFromSettings() {
        testJob?.cancel()
        val snap = settingsRepository.settings.value
        _draft.value = DraftState(
            host = snap.weatherProviderQWeatherHost,
            apiKey = "",
            apiKeyEdited = false,
            clearApiKey = false,
            androidRestriction = snap.weatherProviderQWeatherAndroidRestriction
        )
    }

    fun clearDraftSecrets() {
        testJob?.cancel()
        _draft.update {
            it.copy(
                apiKey = "",
                apiKeyEdited = false,
                clearApiKey = false,
                isTesting = false
            )
        }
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
            it.copy(
                apiKey = apiKey,
                apiKeyEdited = true,
                clearApiKey = false,
                isTesting = false,
                testSuccess = null,
                testMessage = null
            )
        }
    }

    fun markClearStoredApiKey() {
        testJob?.cancel()
        _draft.update {
            it.copy(
                apiKey = "",
                apiKeyEdited = true,
                clearApiKey = true,
                isTesting = false,
                testSuccess = null,
                testMessage = null
            )
        }
    }

    fun updateAndroidRestriction(enabled: Boolean) {
        testJob?.cancel()
        _draft.update {
            it.copy(androidRestriction = enabled, isTesting = false, testSuccess = null, testMessage = null)
        }
    }

    fun testCredentials(
        verifier: suspend (host: String, apiKey: String?, androidRestriction: Boolean) -> Pair<Boolean, String>
    ) {
        testJob?.cancel()
        val current = _draft.value
        val keyToTest: String? = when {
            current.clearApiKey -> ""
            current.apiKeyEdited -> current.apiKey.trim()
            else -> null // null signals caller to test with existing stored key
        }
        _draft.update { it.copy(isTesting = true, testSuccess = null, testMessage = null) }
        testJob = viewModelScope.launch {
            val (ok, msg) = try {
                verifier(current.host.trim(), keyToTest, current.androidRestriction)
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                false to ex.javaClass.simpleName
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

    fun saveCredentials() {
        val current = _draft.value
        if (!current.canSave) return
        testJob?.cancel()
        _draft.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            try {
                // B03: Only overwrite stored key when user explicitly entered a non-blank replacement
                // or explicitly marked clearApiKey; typing then deleting back to blank preserves stored key.
                val trimmedKey = current.apiKey.trim()
                val apiKeyToSave: String? = if (current.apiKeyEdited && !current.clearApiKey && trimmedKey.isNotEmpty()) {
                    trimmedKey
                } else {
                    null
                }
                settingsRepository.saveQWeatherCredentials(
                    host = current.host,
                    apiKey = apiKeyToSave,
                    androidRestriction = current.androidRestriction,
                    clearApiKey = current.clearApiKey
                )
                _credentialsSavedEvent.update { it + 1L }
            } finally {
                _draft.update {
                    it.copy(
                        isSaving = false,
                        apiKey = "",
                        apiKeyEdited = false,
                        clearApiKey = false
                    )
                }
            }
        }
    }

    fun clearManualLocation() {
        viewModelScope.launch {
            settingsRepository.clearManualLocation()
            _manualLocationClearedEvent.update { it + 1L }
        }
    }

    class Factory(private val settingsRepository: SettingsRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return WeatherConfigViewModel(settingsRepository) as T
        }
    }
}
