package com.tommasoberlose.anotherwidget.core.state

import com.chibatching.kotpref.bulk
import com.tommasoberlose.anotherwidget.global.Constants
import com.tommasoberlose.anotherwidget.global.Preferences
import com.tommasoberlose.anotherwidget.utils.isMetric
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Immutable read-only snapshot of user-facing settings backed by the 117 legacy Kotpref keys
 * in `Preferences.xml` (S02 / Ability SSOT).
 */
data class SettingsSnapshot(
    val darkThemePreference: Int = -1,
    val showPreview: Boolean = true,
    val showWallpaper: Boolean = true,
    val showXiaomiWarning: Boolean = true,
    val showClock: Boolean = false,
    val showAMPMIndicator: Boolean = true,
    val altTimezoneLabel: String = "",
    val altTimezoneId: String = "",
    val showEvents: Boolean = false,
    val calendarAllDay: Boolean = true,
    val showDeclinedEvents: Boolean = false,
    val showInvitedEvents: Boolean = false,
    val showAcceptedEvents: Boolean = true,
    val showOnlyBusyEvents: Boolean = false,
    val showDiffTime: Boolean = true,
    val showNextEvent: Boolean = true,
    val showNextEventOnMultipleLines: Boolean = false,
    val openEventDetails: Boolean = true,
    val showUntil: Int = 1,
    val showWeather: Boolean = false,
    val weatherTempUnit: String = if (Locale.getDefault().isMetric()) "C" else "F",
    val weatherRefreshPeriod: Int = 1,
    val weatherIconPack: Int = Constants.WeatherIconPack.DEFAULT.rawValue,
    val weatherProviderQWeatherHost: String = "",
    val weatherProviderQWeatherAndroidRestriction: Boolean = false,
    val hasQWeatherApiKey: Boolean = false,
    val weatherProviderError: String = "",
    val weatherProviderLocationError: String = "",
    val weatherIcon: String = "",
    val weatherTemp: Float = 0f,
    val weatherRealTempUnit: String = "C",
    val customLocationAdd: String = "",
    val customLocationLat: String = "",
    val customLocationLon: String = "",
    val widgetAlign: Int = Constants.WidgetAlign.CENTER.rawValue,
    val showDividers: Boolean = true,
    val textMainSize: Float = 26f,
    val textSecondSize: Float = 18f,
    val clockTextSize: Float = 90f,
    val clockBottomMargin: Int = Constants.ClockBottomMargin.MEDIUM.rawValue,
    val secondRowTopMargin: Int = Constants.SecondRowTopMargin.NONE.rawValue,
    val textShadow: Int = 1,
    val textShadowDark: Int = 1,
    val textGlobalColor: String = "#FFFFFF",
    val textGlobalAlpha: String = "FF",
    val textSecondaryColor: String = "#FFFFFF",
    val textSecondaryAlpha: String = "FF",
    val backgroundCardColor: String = "#000000",
    val backgroundCardAlpha: String = "00",
    val clockTextColor: String = "#FFFFFF",
    val clockTextAlpha: String = "FF",
    val textGlobalColorDark: String = "#FFFFFF",
    val textGlobalAlphaDark: String = "FF",
    val textSecondaryColorDark: String = "#FFFFFF",
    val textSecondaryAlphaDark: String = "FF",
    val backgroundCardColorDark: String = "#000000",
    val backgroundCardAlphaDark: String = "00",
    val clockTextColorDark: String = "#FFFFFF",
    val clockTextAlphaDark: String = "FF",
    val customFont: Int = Constants.CUSTOM_FONT_GOOGLE_SANS,
    val customFontName: String = "",
    val customFontFile: String = "",
    val customFontVariant: String = "regular",
    val dateFormat: String = "",
    val isDateCapitalize: Boolean = true,
    val isDateUppercase: Boolean = false,
    val enabledGlanceProviderOrder: String = "",
    val showEventsAsGlanceProvider: Boolean = false,
    val showNextAlarm: Boolean = false,
    val showBatteryCharging: Boolean = false,
    val showDailySteps: Boolean = false,
    val showGreetings: Boolean = false,
    val showNotifications: Boolean = false,
    val showMusic: Boolean = false,
    val customNotes: String = "",
    val debugMode: Boolean = false
) {
    val isManualLocation: Boolean get() = customLocationAdd.isNotEmpty()
}

/**
 * Consumer-owned storage boundary so [SettingsRepository] and ViewModels are unit-testable on the
 * JVM without initializing Android SharedPreferences / Kotpref.
 */
interface SettingsStore {
    fun readSnapshot(): SettingsSnapshot
    fun runTransaction(block: () -> Unit)
    fun setQWeatherCredentials(
        host: String,
        apiKey: String?,
        clearApiKey: Boolean = false,
        androidRestriction: Boolean
    )
    fun setManualLocation(address: String, lat: String, lon: String)
    fun clearManualLocation()
    fun setGlanceProviderOrder(orderCsv: String)
    fun setDebugMode(enabled: Boolean)
    fun applyMutation(mutation: SettingsMutation) {
        // Default no-op for legacy test doubles that override specific methods only.
    }
}

sealed class SettingsMutation {
    data class ShowClock(val enabled: Boolean) : SettingsMutation()
    data class ShowAMPMIndicator(val enabled: Boolean) : SettingsMutation()
    data class ShowEvents(val enabled: Boolean) : SettingsMutation()
    data class CalendarAllDay(val enabled: Boolean) : SettingsMutation()
    data class ShowDeclinedEvents(val enabled: Boolean) : SettingsMutation()
    data class ShowInvitedEvents(val enabled: Boolean) : SettingsMutation()
    data class ShowAcceptedEvents(val enabled: Boolean) : SettingsMutation()
    data class ShowOnlyBusyEvents(val enabled: Boolean) : SettingsMutation()
    data class ShowDiffTime(val enabled: Boolean) : SettingsMutation()
    data class ShowNextEvent(val enabled: Boolean) : SettingsMutation()
    data class ShowNextEventOnMultipleLines(val enabled: Boolean) : SettingsMutation()
    data class OpenEventDetails(val enabled: Boolean) : SettingsMutation()
    data class ShowUntil(val value: Int) : SettingsMutation()
    data class ShowEventsAsGlanceProvider(val enabled: Boolean) : SettingsMutation()
    data class ShowWeather(val enabled: Boolean) : SettingsMutation()
    data class WeatherTempUnit(val unit: String) : SettingsMutation()
    data class WeatherRefreshPeriod(val period: Int) : SettingsMutation()
    data class WeatherIconPack(val pack: Int) : SettingsMutation()
    data class WidgetAlign(val align: Int) : SettingsMutation()
    data class ShowDividers(val enabled: Boolean) : SettingsMutation()
    data class TextMainSize(val size: Float) : SettingsMutation()
    data class TextSecondSize(val size: Float) : SettingsMutation()
    data class ClockTextSize(val size: Float) : SettingsMutation()
    data class TextShadow(val level: Int, val isDark: Boolean) : SettingsMutation()
    data class CustomFont(val font: Int) : SettingsMutation()
    data class DateFormat(val pattern: String) : SettingsMutation()
    data class DateCasing(val capitalize: Boolean, val uppercase: Boolean) : SettingsMutation()
    data class ShowNextAlarm(val enabled: Boolean) : SettingsMutation()
    data class ShowBatteryCharging(val enabled: Boolean) : SettingsMutation()
    data class ShowDailySteps(val enabled: Boolean) : SettingsMutation()
    data class ShowGreetings(val enabled: Boolean) : SettingsMutation()
    data class ShowNotifications(val enabled: Boolean) : SettingsMutation()
    data class ShowMusic(val enabled: Boolean) : SettingsMutation()
    data class CustomNotes(val notes: String) : SettingsMutation()
    data class DarkThemePreference(val mode: Int) : SettingsMutation()
    data class ShowPreview(val enabled: Boolean) : SettingsMutation()
    data class ShowWallpaper(val enabled: Boolean) : SettingsMutation()
    data object DismissXiaomiWarning : SettingsMutation()
}

/**
 * Default [SettingsStore] adapter delegating directly to the 117 legacy keys in [Preferences].
 */
class KotprefSettingsStore : SettingsStore {
    override fun readSnapshot(): SettingsSnapshot = SettingsSnapshot(
        darkThemePreference = Preferences.darkThemePreference,
        showPreview = Preferences.showPreview,
        showWallpaper = Preferences.showWallpaper,
        showXiaomiWarning = Preferences.showXiaomiWarning,
        showClock = Preferences.showClock,
        showAMPMIndicator = Preferences.showAMPMIndicator,
        altTimezoneLabel = Preferences.altTimezoneLabel,
        altTimezoneId = Preferences.altTimezoneId,
        showEvents = Preferences.showEvents,
        calendarAllDay = Preferences.calendarAllDay,
        showDeclinedEvents = Preferences.showDeclinedEvents,
        showInvitedEvents = Preferences.showInvitedEvents,
        showAcceptedEvents = Preferences.showAcceptedEvents,
        showOnlyBusyEvents = Preferences.showOnlyBusyEvents,
        showDiffTime = Preferences.showDiffTime,
        showNextEvent = Preferences.showNextEvent,
        showNextEventOnMultipleLines = Preferences.showNextEventOnMultipleLines,
        openEventDetails = Preferences.openEventDetails,
        showUntil = Preferences.showUntil,
        showWeather = Preferences.showWeather,
        weatherTempUnit = Preferences.weatherTempUnit,
        weatherRefreshPeriod = Preferences.weatherRefreshPeriod,
        weatherIconPack = Preferences.weatherIconPack,
        weatherProviderQWeatherHost = Preferences.weatherProviderQWeatherHost,
        weatherProviderQWeatherAndroidRestriction = Preferences.weatherProviderQWeatherAndroidRestriction,
        hasQWeatherApiKey = Preferences.weatherProviderApiQWeather.isNotBlank(),
        weatherProviderError = Preferences.weatherProviderError,
        weatherProviderLocationError = Preferences.weatherProviderLocationError,
        weatherIcon = Preferences.weatherIcon,
        weatherTemp = Preferences.weatherTemp,
        weatherRealTempUnit = Preferences.weatherRealTempUnit,
        customLocationAdd = Preferences.customLocationAdd,
        customLocationLat = Preferences.customLocationLat,
        customLocationLon = Preferences.customLocationLon,
        widgetAlign = Preferences.widgetAlign,
        showDividers = Preferences.showDividers,
        textMainSize = Preferences.textMainSize,
        textSecondSize = Preferences.textSecondSize,
        clockTextSize = Preferences.clockTextSize,
        clockBottomMargin = Preferences.clockBottomMargin,
        secondRowTopMargin = Preferences.secondRowTopMargin,
        textShadow = Preferences.textShadow,
        textShadowDark = Preferences.textShadowDark,
        textGlobalColor = Preferences.textGlobalColor,
        textGlobalAlpha = Preferences.textGlobalAlpha,
        textSecondaryColor = Preferences.textSecondaryColor,
        textSecondaryAlpha = Preferences.textSecondaryAlpha,
        backgroundCardColor = Preferences.backgroundCardColor,
        backgroundCardAlpha = Preferences.backgroundCardAlpha,
        clockTextColor = Preferences.clockTextColor,
        clockTextAlpha = Preferences.clockTextAlpha,
        textGlobalColorDark = Preferences.textGlobalColorDark,
        textGlobalAlphaDark = Preferences.textGlobalAlphaDark,
        textSecondaryColorDark = Preferences.textSecondaryColorDark,
        textSecondaryAlphaDark = Preferences.textSecondaryAlphaDark,
        backgroundCardColorDark = Preferences.backgroundCardColorDark,
        backgroundCardAlphaDark = Preferences.backgroundCardAlphaDark,
        clockTextColorDark = Preferences.clockTextColorDark,
        clockTextAlphaDark = Preferences.clockTextAlphaDark,
        customFont = Preferences.customFont,
        customFontName = Preferences.customFontName,
        customFontFile = Preferences.customFontFile,
        customFontVariant = Preferences.customFontVariant,
        dateFormat = Preferences.dateFormat,
        isDateCapitalize = Preferences.isDateCapitalize,
        isDateUppercase = Preferences.isDateUppercase,
        enabledGlanceProviderOrder = Preferences.enabledGlanceProviderOrder,
        showEventsAsGlanceProvider = Preferences.showEventsAsGlanceProvider,
        showNextAlarm = Preferences.showNextAlarm,
        showBatteryCharging = Preferences.showBatteryCharging,
        showDailySteps = Preferences.showDailySteps,
        showGreetings = Preferences.showGreetings,
        showNotifications = Preferences.showNotifications,
        showMusic = Preferences.showMusic,
        customNotes = Preferences.customNotes,
        debugMode = Preferences.debugMode == 1
    )

    override fun runTransaction(block: () -> Unit) {
        Preferences.bulk {
            block()
        }
    }

    override fun setQWeatherCredentials(
        host: String,
        apiKey: String?,
        clearApiKey: Boolean,
        androidRestriction: Boolean
    ) {
        Preferences.bulk {
            weatherProviderQWeatherHost = host
            when {
                clearApiKey -> weatherProviderApiQWeather = ""
                apiKey != null -> weatherProviderApiQWeather = apiKey
            }
            weatherProviderQWeatherAndroidRestriction = androidRestriction
            weatherProviderError = ""
        }
    }

    override fun setManualLocation(address: String, lat: String, lon: String) {
        Preferences.bulk {
            customLocationAdd = address
            customLocationLat = lat
            customLocationLon = lon
            weatherProviderLocationError = ""
        }
    }

    override fun clearManualLocation() {
        Preferences.bulk {
            customLocationAdd = ""
            customLocationLat = ""
            customLocationLon = ""
            weatherProviderLocationError = ""
        }
    }

    override fun setGlanceProviderOrder(orderCsv: String) {
        Preferences.enabledGlanceProviderOrder = orderCsv
    }

    override fun setDebugMode(enabled: Boolean) {
        Preferences.debugMode = if (enabled) 1 else 0
    }

    override fun applyMutation(mutation: SettingsMutation) {
        Preferences.bulk {
            when (mutation) {
                is SettingsMutation.ShowClock -> showClock = mutation.enabled
                is SettingsMutation.ShowAMPMIndicator -> showAMPMIndicator = mutation.enabled
                is SettingsMutation.ShowEvents -> showEvents = mutation.enabled
                is SettingsMutation.CalendarAllDay -> calendarAllDay = mutation.enabled
                is SettingsMutation.ShowDeclinedEvents -> showDeclinedEvents = mutation.enabled
                is SettingsMutation.ShowInvitedEvents -> showInvitedEvents = mutation.enabled
                is SettingsMutation.ShowAcceptedEvents -> showAcceptedEvents = mutation.enabled
                is SettingsMutation.ShowOnlyBusyEvents -> showOnlyBusyEvents = mutation.enabled
                is SettingsMutation.ShowDiffTime -> showDiffTime = mutation.enabled
                is SettingsMutation.ShowNextEvent -> showNextEvent = mutation.enabled
                is SettingsMutation.ShowNextEventOnMultipleLines -> showNextEventOnMultipleLines = mutation.enabled
                is SettingsMutation.OpenEventDetails -> openEventDetails = mutation.enabled
                is SettingsMutation.ShowUntil -> showUntil = mutation.value.coerceIn(0, 7)
                is SettingsMutation.ShowEventsAsGlanceProvider -> showEventsAsGlanceProvider = mutation.enabled
                is SettingsMutation.ShowWeather -> showWeather = mutation.enabled
                is SettingsMutation.WeatherTempUnit -> weatherTempUnit = mutation.unit
                is SettingsMutation.WeatherRefreshPeriod -> weatherRefreshPeriod = mutation.period.coerceIn(0, 5)
                is SettingsMutation.WeatherIconPack -> weatherIconPack = mutation.pack.coerceIn(0, 3)
                is SettingsMutation.WidgetAlign -> widgetAlign = mutation.align.coerceIn(0, 2)
                is SettingsMutation.ShowDividers -> showDividers = mutation.enabled
                is SettingsMutation.TextMainSize -> textMainSize = mutation.size.coerceIn(8f, 200f)
                is SettingsMutation.TextSecondSize -> textSecondSize = mutation.size.coerceIn(8f, 200f)
                is SettingsMutation.ClockTextSize -> clockTextSize = mutation.size.coerceIn(12f, 300f)
                is SettingsMutation.TextShadow -> {
                    val clamped = mutation.level.coerceIn(0, 2)
                    if (mutation.isDark) textShadowDark = clamped else textShadow = clamped
                }
                is SettingsMutation.CustomFont -> customFont = mutation.font.coerceIn(0, Constants.CUSTOM_FONT_DOWNLOADED)
                is SettingsMutation.DateFormat -> dateFormat = mutation.pattern.trim().take(128)
                is SettingsMutation.DateCasing -> {
                    isDateCapitalize = mutation.capitalize
                    isDateUppercase = mutation.uppercase
                }
                is SettingsMutation.ShowNextAlarm -> showNextAlarm = mutation.enabled
                is SettingsMutation.ShowBatteryCharging -> showBatteryCharging = mutation.enabled
                is SettingsMutation.ShowDailySteps -> showDailySteps = mutation.enabled
                is SettingsMutation.ShowGreetings -> showGreetings = mutation.enabled
                is SettingsMutation.ShowNotifications -> showNotifications = mutation.enabled
                is SettingsMutation.ShowMusic -> showMusic = mutation.enabled
                is SettingsMutation.CustomNotes -> customNotes = mutation.notes.take(4096)
                is SettingsMutation.DarkThemePreference -> darkThemePreference = mutation.mode
                is SettingsMutation.ShowPreview -> showPreview = mutation.enabled
                is SettingsMutation.ShowWallpaper -> showWallpaper = mutation.enabled
                SettingsMutation.DismissXiaomiWarning -> showXiaomiWarning = false
            }
        }
    }
}

/**
 * Single source of truth for application settings (S02).
 *
 * All writes and snapshot refreshes are serialized through [writeLock] so suspend writers and
 * synchronous restore transactions cannot interleave. [weatherConfigGeneration] delegates to a
 * single process-wide [AtomicLong] shared with weather/location controllers (B01).
 */
class SettingsRepository(
    private val store: SettingsStore = KotprefSettingsStore(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val writeLock = sharedWriteLock
    private val _settings = MutableStateFlow(store.readSnapshot())
    val settings: StateFlow<SettingsSnapshot> = _settings.asStateFlow()

    val weatherConfigGeneration: StateFlow<Long> = generationFlow

    fun currentWeatherConfigGeneration(): Long = currentGeneration()

    fun incrementWeatherConfigGeneration(): Long = bumpGeneration()

    fun refreshSnapshot() {
        writeLock.withLock {
            _settings.value = store.readSnapshot()
        }
    }

    /**
     * Executes a synchronous write block under the same lock used by suspend writers
     * (used by crash-recoverable backup restore and auto-location writes).
     */
    fun <T> runWriteLocked(block: () -> T): T = writeLock.withLock {
        val result = block()
        _settings.value = store.readSnapshot()
        result
    }

    suspend fun apply(mutation: SettingsMutation) = withContext(ioDispatcher) {
        writeLock.withLock {
            store.applyMutation(mutation)
            _settings.value = store.readSnapshot()
        }
    }

    suspend fun update(block: () -> Unit) = withContext(ioDispatcher) {
        writeLock.withLock {
            store.runTransaction(block)
            _settings.value = store.readSnapshot()
        }
    }

    /**
     * Saves QWeather credentials atomically. Passing `apiKey = null` with `clearApiKey = false`
     * preserves the existing stored API key (B03).
     */
    suspend fun saveQWeatherCredentials(
        host: String,
        apiKey: String?,
        androidRestriction: Boolean,
        clearApiKey: Boolean = false
    ): Long = withContext(ioDispatcher) {
        writeLock.withLock {
            store.setQWeatherCredentials(
                host = host.trim(),
                apiKey = apiKey?.trim(),
                clearApiKey = clearApiKey,
                androidRestriction = androidRestriction
            )
            _settings.value = store.readSnapshot()
            bumpGeneration()
        }
    }

    suspend fun setManualLocation(address: String, lat: String, lon: String): Long =
        withContext(ioDispatcher) {
            writeLock.withLock {
                store.setManualLocation(address.trim(), lat.trim(), lon.trim())
                _settings.value = store.readSnapshot()
                bumpGeneration()
            }
        }

    suspend fun clearManualLocation(): Long = withContext(ioDispatcher) {
        writeLock.withLock {
            store.clearManualLocation()
            _settings.value = store.readSnapshot()
            bumpGeneration()
        }
    }

    suspend fun saveGlanceProviderOrder(providers: List<Constants.GlanceProviderId>) =
        withContext(ioDispatcher) {
            writeLock.withLock {
                store.setGlanceProviderOrder(providers.joinToString(separator = ",") { it.id })
                _settings.value = store.readSnapshot()
            }
        }

    suspend fun setDebugMode(enabled: Boolean) = withContext(ioDispatcher) {
        writeLock.withLock {
            store.setDebugMode(enabled)
            _settings.value = store.readSnapshot()
        }
    }

    companion object {
        private val sharedWriteLock = ReentrantLock()
        private val sharedGeneration = AtomicLong(0L)
        private val _generationFlow = MutableStateFlow(0L)
        val generationFlow: StateFlow<Long> = _generationFlow.asStateFlow()

        /**
         * Process-wide lock serializing all Kotpref `Preferences.bulk`/`blockingBulk` writes
         * so concurrent writers never clobber Kotpref's shared `beginBulkEdit()` editor state.
         */
        fun <T> withPreferencesLock(block: () -> T): T = sharedWriteLock.withLock(block)

        fun currentGeneration(): Long = sharedGeneration.get()

        fun bumpGeneration(): Long {
            val next = sharedGeneration.incrementAndGet()
            _generationFlow.value = next
            return next
        }

        internal fun resetGenerationForTest(value: Long = 0L) {
            sharedGeneration.set(value)
            _generationFlow.value = value
        }
    }
}
