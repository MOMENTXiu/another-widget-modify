package com.tommasoberlose.anotherwidget.ui.compose.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tommasoberlose.anotherwidget.core.rules.DateFormatRules
import com.tommasoberlose.anotherwidget.core.state.SettingsRepository
import com.tommasoberlose.anotherwidget.core.state.SettingsSnapshot
import com.tommasoberlose.anotherwidget.global.Constants
import com.tommasoberlose.anotherwidget.global.Preferences
import java.util.Locale
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Activity-layer state holder for general widget and app settings (S18).
 *
 * Strictly holds no Android `Context`, `Activity`, `View`, or `Uri`. All preference mutations are
 * dispatched through [SettingsRepository] on [viewModelScope].
 */
class EditorViewModel(
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    val settings: StateFlow<SettingsSnapshot> = settingsRepository.settings

    fun refreshSnapshot() {
        settingsRepository.refreshSnapshot()
    }

    // --- Content toggles ---

    fun setShowClock(enabled: Boolean) = updatePref { Preferences.showClock = enabled }
    fun setShowEvents(enabled: Boolean) = updatePref { Preferences.showEvents = enabled }
    fun setShowWeather(enabled: Boolean) = updatePref { Preferences.showWeather = enabled }
    fun setShowAMPMIndicator(enabled: Boolean) = updatePref { Preferences.showAMPMIndicator = enabled }

    // --- Calendar ---

    fun setCalendarAllDay(enabled: Boolean) = updatePref { Preferences.calendarAllDay = enabled }
    fun setShowDeclinedEvents(enabled: Boolean) = updatePref { Preferences.showDeclinedEvents = enabled }
    fun setShowInvitedEvents(enabled: Boolean) = updatePref { Preferences.showInvitedEvents = enabled }
    fun setShowAcceptedEvents(enabled: Boolean) = updatePref { Preferences.showAcceptedEvents = enabled }
    fun setShowOnlyBusyEvents(enabled: Boolean) = updatePref { Preferences.showOnlyBusyEvents = enabled }
    fun setShowDiffTime(enabled: Boolean) = updatePref { Preferences.showDiffTime = enabled }
    fun setShowNextEvent(enabled: Boolean) = updatePref { Preferences.showNextEvent = enabled }
    fun setShowNextEventOnMultipleLines(enabled: Boolean) = updatePref { Preferences.showNextEventOnMultipleLines = enabled }
    fun setOpenEventDetails(enabled: Boolean) = updatePref { Preferences.openEventDetails = enabled }
    fun setShowUntil(value: Int) = updatePref { Preferences.showUntil = value.coerceIn(0, 7) }
    fun setShowEventsAsGlanceProvider(enabled: Boolean) = updatePref { Preferences.showEventsAsGlanceProvider = enabled }

    // --- Weather display ---

    fun setWeatherTempUnit(unit: String) {
        if (unit != "C" && unit != "F") return
        updatePref { Preferences.weatherTempUnit = unit }
    }

    fun setWeatherRefreshPeriod(period: Int) = updatePref {
        Preferences.weatherRefreshPeriod = period.coerceIn(0, 5)
    }

    fun setWeatherIconPack(pack: Int) = updatePref {
        Preferences.weatherIconPack = pack.coerceIn(0, 3)
    }

    // --- Appearance ---

    fun setWidgetAlign(align: Int) = updatePref {
        Preferences.widgetAlign = align.coerceIn(0, 2)
    }

    fun setShowDividers(enabled: Boolean) = updatePref { Preferences.showDividers = enabled }

    fun setTextMainSize(size: Float) = updatePref {
        Preferences.textMainSize = size.coerceIn(8f, 200f)
    }

    fun setTextSecondSize(size: Float) = updatePref {
        Preferences.textSecondSize = size.coerceIn(8f, 200f)
    }

    fun setClockTextSize(size: Float) = updatePref {
        Preferences.clockTextSize = size.coerceIn(12f, 300f)
    }

    fun setTextShadow(level: Int, isDark: Boolean) = updatePref {
        val clamped = level.coerceIn(0, 2)
        if (isDark) Preferences.textShadowDark = clamped else Preferences.textShadow = clamped
    }

    fun setCustomFont(font: Int) = updatePref {
        Preferences.customFont = font.coerceIn(0, Constants.CUSTOM_FONT_DOWNLOADED)
    }

    fun setDateFormat(pattern: String) = updatePref { Preferences.dateFormat = pattern.trim() }
    fun setDateCapitalize(enabled: Boolean) = updatePref { Preferences.isDateCapitalize = enabled }
    fun setDateUppercase(enabled: Boolean) = updatePref { Preferences.isDateUppercase = enabled }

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

    fun setShowNextAlarm(enabled: Boolean) = updatePref { Preferences.showNextAlarm = enabled }
    fun setShowBatteryCharging(enabled: Boolean) = updatePref { Preferences.showBatteryCharging = enabled }
    fun setShowDailySteps(enabled: Boolean) = updatePref { Preferences.showDailySteps = enabled }
    fun setShowGreetings(enabled: Boolean) = updatePref { Preferences.showGreetings = enabled }
    fun setShowNotifications(enabled: Boolean) = updatePref { Preferences.showNotifications = enabled }
    fun setShowMusic(enabled: Boolean) = updatePref { Preferences.showMusic = enabled }
    fun setCustomNotes(notes: String) = updatePref { Preferences.customNotes = notes.take(4096) }

    // --- App Settings ---

    fun setDarkThemePreference(mode: Int) = updatePref { Preferences.darkThemePreference = mode }
    fun setShowPreview(enabled: Boolean) = updatePref { Preferences.showPreview = enabled }
    fun setShowWallpaper(enabled: Boolean) = updatePref { Preferences.showWallpaper = enabled }
    fun dismissXiaomiWarning() = updatePref { Preferences.showXiaomiWarning = false }

    fun setDebugMode(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setDebugMode(enabled)
        }
    }

    private fun updatePref(block: () -> Unit) {
        viewModelScope.launch {
            settingsRepository.update(block)
        }
    }

    class Factory(private val settingsRepository: SettingsRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return EditorViewModel(settingsRepository) as T
        }
    }
}
