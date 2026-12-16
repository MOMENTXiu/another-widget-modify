package com.tommasoberlose.anotherwidget.ui.compose.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Activity-layer state holder for `ACTION_APPWIDGET_CONFIGURE` sessions (S18 / I09).
 *
 * Enforces:
 * - Invalid/missing widget IDs stay in normal launcher mode (no Add CTA).
 * - Replacement intents cancel any in-flight confirmation so a stale ID can never emit `RESULT_OK`.
 * - Confirmation suspends on widget render and only emits [ConfigOutcome.Confirmed] on success.
 */
class WidgetConfigSessionViewModel : ViewModel() {

    sealed class ConfigOutcome {
        data object Idle : ConfigOutcome()
        data class Confirmed(val appWidgetId: Int) : ConfigOutcome()
        data class RenderFailed(val reason: String) : ConfigOutcome()
    }

    data class SessionState(
        val appWidgetId: Int = INVALID_WIDGET_ID,
        val isWideWidget: Boolean = false,
        val isConfirming: Boolean = false,
        val outcome: ConfigOutcome = ConfigOutcome.Idle
    ) {
        val isConfigureMode: Boolean get() = appWidgetId != INVALID_WIDGET_ID && appWidgetId > 0
        val sizeLabel: String get() = if (isWideWidget) "5×1" else "4×1"
    }

    private val _state = MutableStateFlow(SessionState())
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private var confirmJob: Job? = null

    fun onLaunchIntent(appWidgetId: Int, isWideWidget: Boolean) {
        confirmJob?.cancel()
        val validId = if (appWidgetId > 0) appWidgetId else INVALID_WIDGET_ID
        _state.value = SessionState(
            appWidgetId = validId,
            isWideWidget = isWideWidget,
            isConfirming = false,
            outcome = ConfigOutcome.Idle
        )
    }

    fun confirmAddWidget(renderWidget: suspend (Int) -> Boolean) {
        val current = _state.value
        if (!current.isConfigureMode || current.isConfirming) return
        val targetId = current.appWidgetId

        confirmJob?.cancel()
        _state.update { it.copy(isConfirming = true, outcome = ConfigOutcome.Idle) }
        confirmJob = viewModelScope.launch {
            val ok = try {
                renderWidget(targetId)
            } catch (ex: Exception) {
                false
            }
            if (_state.value.appWidgetId != targetId) return@launch
            _state.update {
                it.copy(
                    isConfirming = false,
                    outcome = if (ok) {
                        ConfigOutcome.Confirmed(targetId)
                    } else {
                        ConfigOutcome.RenderFailed("Widget render failed")
                    }
                )
            }
        }
    }

    fun consumeOutcome() {
        _state.update { it.copy(outcome = ConfigOutcome.Idle) }
    }

    companion object {
        const val INVALID_WIDGET_ID = 0
    }
}
