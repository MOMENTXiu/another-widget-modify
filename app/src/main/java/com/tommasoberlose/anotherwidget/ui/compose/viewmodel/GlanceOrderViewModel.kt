package com.tommasoberlose.anotherwidget.ui.compose.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tommasoberlose.anotherwidget.core.rules.GlanceCandidateEngine
import com.tommasoberlose.anotherwidget.core.state.SettingsRepository
import com.tommasoberlose.anotherwidget.global.Constants
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Activity-layer state holder for Second Row / Glance candidate priority ordering (S18).
 *
 * Serializes rapid move mutations sequentially via [persistQueue] so older persisted snapshots
 * never clobber newer user moves (I11).
 */
class GlanceOrderViewModel(
    private val settingsRepository: SettingsRepository,
    private val isFitInstalled: Boolean = false
) : ViewModel() {

    private val _providers = MutableStateFlow(
        GlanceCandidateEngine.resolveProviderOrder(
            savedOrderCsv = settingsRepository.settings.value.enabledGlanceProviderOrder,
            isFitInstalled = isFitInstalled
        )
    )
    val providers: StateFlow<List<Constants.GlanceProviderId>> = _providers.asStateFlow()

    private val pendingWrites = AtomicInteger(0)
    private val persistQueue = Channel<List<Constants.GlanceProviderId>>(Channel.UNLIMITED)

    init {
        viewModelScope.launch {
            for (ordered in persistQueue) {
                try {
                    settingsRepository.saveGlanceProviderOrder(ordered)
                } finally {
                    pendingWrites.decrementAndGet()
                }
            }
        }
        viewModelScope.launch {
            settingsRepository.settings.collect { snap ->
                if (pendingWrites.get() == 0) {
                    _providers.value = GlanceCandidateEngine.resolveProviderOrder(
                        savedOrderCsv = snap.enabledGlanceProviderOrder,
                        isFitInstalled = isFitInstalled
                    )
                }
            }
        }
    }

    fun moveUp(provider: Constants.GlanceProviderId) {
        val list = _providers.value.toMutableList()
        val idx = list.indexOf(provider)
        if (idx > 0) {
            list.removeAt(idx)
            list.add(idx - 1, provider)
            persistOrder(list)
        }
    }

    fun moveDown(provider: Constants.GlanceProviderId) {
        val list = _providers.value.toMutableList()
        val idx = list.indexOf(provider)
        if (idx in 0 until list.size - 1) {
            list.removeAt(idx)
            list.add(idx + 1, provider)
            persistOrder(list)
        }
    }

    fun move(fromIndex: Int, toIndex: Int) {
        val list = _providers.value.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        persistOrder(list)
    }

    private fun persistOrder(updated: List<Constants.GlanceProviderId>) {
        _providers.value = updated
        pendingWrites.incrementAndGet()
        persistQueue.trySend(updated)
    }

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val isFitInstalled: Boolean
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return GlanceOrderViewModel(settingsRepository, isFitInstalled) as T
        }
    }
}
