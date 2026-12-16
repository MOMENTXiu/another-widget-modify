package com.tommasoberlose.anotherwidget.ui.compose.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Activity-layer state holder for `ACTION_APPWIDGET_CONFIGURE` sessions (S18 / B01 / B02 / I09).
 *
 * - Persists active `appWidgetId` & `isWideWidget` in [SavedStateHandle] across configuration changes.
 * - Guards confirmation completion with a monotonic [sessionGeneration] so stale renders from
 *   replaced intents can never emit `Confirmed`.
 */
class WidgetConfigSessionViewModel(
    private val savedStateHandle: SavedStateHandle = SavedStateHandle()
) : ViewModel() {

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

    private val _state = MutableStateFlow(
        SessionState(
            appWidgetId = savedStateHandle[KEY_APP_WIDGET_ID] ?: INVALID_WIDGET_ID,
            isWideWidget = savedStateHandle[KEY_IS_WIDE] ?: false
        )
    )
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private val sessionGeneration = AtomicLong(0L)
    private var confirmJob: Job? = null

    fun onLaunchIntent(appWidgetId: Int, isWideWidget: Boolean) {
        confirmJob?.cancel()
        sessionGeneration.incrementAndGet()
        val validId = if (appWidgetId > 0) appWidgetId else INVALID_WIDGET_ID
        savedStateHandle[KEY_APP_WIDGET_ID] = validId
        savedStateHandle[KEY_IS_WIDE] = isWideWidget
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
        val generation = sessionGeneration.incrementAndGet()

        confirmJob?.cancel()
        _state.update { it.copy(isConfirming = true, outcome = ConfigOutcome.Idle) }
        confirmJob = viewModelScope.launch {
            val ok = try {
                renderWidget(targetId)
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                false
            }
            if (sessionGeneration.get() != generation || _state.value.appWidgetId != targetId) {
                return@launch
            }
            _state.update {
                it.copy(
                    isConfirming = false,
                    outcome = if (ok) {
                        ConfigOutcome.Confirmed(targetId)
                    } else {
                        ConfigOutcome.RenderFailed("Widget render failed. Please retry.")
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
        private const val KEY_APP_WIDGET_ID = "app_widget_id"
        private const val KEY_IS_WIDE = "is_wide_widget"
    }
}
