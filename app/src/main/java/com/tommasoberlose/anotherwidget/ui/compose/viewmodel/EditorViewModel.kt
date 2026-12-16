package com.tommasoberlose.anotherwidget.ui.compose.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tommasoberlose.anotherwidget.core.rules.DateFormatRules
import com.tommasoberlose.anotherwidget.core.state.SettingsMutation
import com.tommasoberlose.anotherwidget.core.state.SettingsRepository
import com.tommasoberlose.anotherwidget.core.state.SettingsSnapshot
import java.util.Locale
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Activity-layer state holder for general widget and app settings (S18).
 *
 * Strictly holds no Android `Context`, `Activity`, `View`, `Uri`, or `global.Preferences` imports.
 * All mutations are queued sequentially in intent order through [SettingsRepository] (B11/I11).
 */
class EditorViewModel(
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private data class QueuedMutation(
        val action: suspend () -> Unit,
        val onPersisted: (() -> Unit)? = null
    )

    val settings: StateFlow<SettingsSnapshot> = settingsRepository.settings

    private val mutationQueue = Channel<QueuedMutation>(Channel.UNLIMITED)

    init {
        viewModelScope.launch {
            for (item in mutationQueue) {
                item.action()
                item.onPersisted?.invoke()
            }
        }
    }

    fun refreshSnapshot() {
        settingsRepository.refreshSnapshot()
    }

    // --- Content toggles ---

    fun setShowClock(enabled: Boolean, onPersisted: (() -> Unit)? = null) =
        enqueue(SettingsMutation.ShowClock(enabled), onPersisted)

    fun setShowAMPMIndicator(enabled: Boolean) =
        enqueue(SettingsMutation.ShowAMPMIndicator(enabled))

    fun setShowEvents(enabled: Boolean, onPersisted: (() -> Unit)? = null) =
        enqueue(SettingsMutation.ShowEvents(enabled), onPersisted)

    fun setShowWeather(enabled: Boolean, onPersisted: (() -> Unit)? = null) =
        enqueue(SettingsMutation.ShowWeather(enabled), onPersisted)

    // --- Calendar ---

    fun setCalendarAllDay(enabled: Boolean) = enqueue(SettingsMutation.CalendarAllDay(enabled))
    fun setShowDeclinedEvents(enabled: Boolean) = enqueue(SettingsMutation.ShowDeclinedEvents(enabled))
    fun setShowInvitedEvents(enabled: Boolean) = enqueue(SettingsMutation.ShowInvitedEvents(enabled))
    fun setShowAcceptedEvents(enabled: Boolean) = enqueue(SettingsMutation.ShowAcceptedEvents(enabled))
    fun setShowOnlyBusyEvents(enabled: Boolean) = enqueue(SettingsMutation.ShowOnlyBusyEvents(enabled))
    fun setShowDiffTime(enabled: Boolean) = enqueue(SettingsMutation.ShowDiffTime(enabled))
    fun setShowNextEvent(enabled: Boolean) = enqueue(SettingsMutation.ShowNextEvent(enabled))
    fun setShowNextEventOnMultipleLines(enabled: Boolean) =
        enqueue(SettingsMutation.ShowNextEventOnMultipleLines(enabled))
    fun setOpenEventDetails(enabled: Boolean) = enqueue(SettingsMutation.OpenEventDetails(enabled))
    fun setShowUntil(value: Int, onPersisted: (() -> Unit)? = null) =
        enqueue(SettingsMutation.ShowUntil(value.coerceIn(0, 7)), onPersisted)
    fun setShowEventsAsGlanceProvider(enabled: Boolean) =
        enqueue(SettingsMutation.ShowEventsAsGlanceProvider(enabled))

    // --- Weather display ---

    fun setWeatherTempUnit(unit: String) {
        if (unit != "C" && unit != "F") return
        enqueue(SettingsMutation.WeatherTempUnit(unit))
    }

    fun setWeatherRefreshPeriod(period: Int, onPersisted: (() -> Unit)? = null) =
        enqueue(SettingsMutation.WeatherRefreshPeriod(period.coerceIn(0, 5)), onPersisted)

    fun setWeatherIconPack(pack: Int) =
        enqueue(SettingsMutation.WeatherIconPack(pack.coerceIn(0, 3)))

    // --- Appearance ---

    fun setWidgetAlign(align: Int) = enqueue(SettingsMutation.WidgetAlign(align.coerceIn(0, 2)))
    fun setShowDividers(enabled: Boolean) = enqueue(SettingsMutation.ShowDividers(enabled))
    fun setTextMainSize(size: Float) = enqueue(SettingsMutation.TextMainSize(size.coerceIn(8f, 200f)))
    fun setTextSecondSize(size: Float) = enqueue(SettingsMutation.TextSecondSize(size.coerceIn(8f, 200f)))
    fun setClockTextSize(size: Float) = enqueue(SettingsMutation.ClockTextSize(size.coerceIn(12f, 300f)))
    fun setTextShadow(level: Int, isDark: Boolean) =
        enqueue(SettingsMutation.TextShadow(level.coerceIn(0, 2), isDark))

    fun setCustomFont(font: Int) {
        // I13: never allow switching to CUSTOM_FONT_DOWNLOADED (2) when no downloaded font file exists.
        if (font == 2 && settings.value.customFontFile.isBlank()) return
        enqueue(SettingsMutation.CustomFont(font.coerceIn(0, 2)))
    }

    fun setDateFormat(pattern: String) =
        enqueue(SettingsMutation.DateFormat(pattern.trim().take(128)))

    fun setDateCasing(capitalize: Boolean, uppercase: Boolean) =
        enqueue(SettingsMutation.DateCasing(capitalize = capitalize, uppercase = uppercase))

    fun validateDatePattern(
        pattern: String,
        epochMillis: Long = System.currentTimeMillis(),
        locale: Locale = Locale.getDefault()
    ): DateFormatRules.ValidationResult {
        val snap = settings.value
        return DateFormatRules.validateAndFormat(
            pattern = pattern,
            epochMillis = epochMillis,
            locale = locale,
            capitalizeWords = snap.isDateCapitalize,
            uppercase = snap.isDateUppercase
        )
    }

    // --- Second Row / Glance ---

    fun setShowNextAlarm(enabled: Boolean) = enqueue(SettingsMutation.ShowNextAlarm(enabled))
    fun setShowBatteryCharging(enabled: Boolean) = enqueue(SettingsMutation.ShowBatteryCharging(enabled))
    fun setShowDailySteps(enabled: Boolean, onPersisted: (() -> Unit)? = null) =
        enqueue(SettingsMutation.ShowDailySteps(enabled), onPersisted)
    fun setShowGreetings(enabled: Boolean, onPersisted: (() -> Unit)? = null) =
        enqueue(SettingsMutation.ShowGreetings(enabled), onPersisted)
    fun setShowNotifications(enabled: Boolean) = enqueue(SettingsMutation.ShowNotifications(enabled))
    fun setShowMusic(enabled: Boolean) = enqueue(SettingsMutation.ShowMusic(enabled))
    fun setCustomNotes(notes: String) = enqueue(SettingsMutation.CustomNotes(notes.take(4096)))

    // --- App Settings ---

    fun setDarkThemePreference(mode: Int, onPersisted: (() -> Unit)? = null) =
        enqueue(SettingsMutation.DarkThemePreference(mode), onPersisted)
    fun setShowPreview(enabled: Boolean) = enqueue(SettingsMutation.ShowPreview(enabled))
    fun setShowWallpaper(enabled: Boolean) = enqueue(SettingsMutation.ShowWallpaper(enabled))
    fun dismissXiaomiWarning() = enqueue(SettingsMutation.DismissXiaomiWarning)

    fun setDebugMode(enabled: Boolean) {
        mutationQueue.trySend(
            QueuedMutation(action = { settingsRepository.setDebugMode(enabled) })
        )
    }

    private fun enqueue(mutation: SettingsMutation, onPersisted: (() -> Unit)? = null) {
        mutationQueue.trySend(
            QueuedMutation(
                action = { settingsRepository.apply(mutation) },
                onPersisted = onPersisted
            )
        )
    }

    class Factory(private val settingsRepository: SettingsRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return EditorViewModel(settingsRepository) as T
        }
    }
}
