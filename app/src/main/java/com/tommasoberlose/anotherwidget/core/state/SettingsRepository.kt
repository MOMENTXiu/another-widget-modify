package com.tommasoberlose.anotherwidget.core.state

import com.chibatching.kotpref.bulk
import com.tommasoberlose.anotherwidget.global.Constants
import com.tommasoberlose.anotherwidget.global.Preferences
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    val showEvents: Boolean = false,
    val showWeather: Boolean = false,
    val widgetAlign: Int = 0,
    val textMainSize: Float = 26f,
    val textSecondSize: Float = 18f,
    val clockTextSize: Float = 90f,
    val customFont: Int = Constants.CUSTOM_FONT_GOOGLE_SANS,
    val customFontName: String = "",
    val customFontFile: String = "",
    val customFontVariant: String = "",
    val dateFormat: String = "",
    val isDateCapitalize: Boolean = true,
    val isDateUppercase: Boolean = false,
    val weatherTempUnit: String = "C",
    val weatherRefreshPeriod: Int = 1,
    val weatherProviderQWeatherHost: String = "",
    val weatherProviderQWeatherAndroidRestriction: Boolean = false,
    val hasQWeatherApiKey: Boolean = false,
    val customLocationAdd: String = "",
    val customLocationLat: String = "",
    val customLocationLon: String = "",
    val enabledGlanceProviderOrder: String = "",
    val showEventsAsGlanceProvider: Boolean = false,
    val showNextAlarm: Boolean = true,
    val showBatteryCharging: Boolean = true,
    val showDailySteps: Boolean = false,
    val showGreetings: Boolean = false,
    val showNotifications: Boolean = true,
    val showMusic: Boolean = true,
    val customNotes: String = "",
    val debugMode: Boolean = false
) {
    val isManualLocation: Boolean get() = customLocationAdd.isNotEmpty()
}

/**
 * Consumer-owned storage boundary so [SettingsRepository] is unit-testable on the JVM without
 * initializing Android SharedPreferences / Kotpref.
 */
interface SettingsStore {
    fun readSnapshot(): SettingsSnapshot
    fun runTransaction(block: () -> Unit)
    fun setQWeatherCredentials(host: String, apiKey: String, androidRestriction: Boolean)
    fun setManualLocation(address: String, lat: String, lon: String)
    fun clearManualLocation()
    fun setGlanceProviderOrder(orderCsv: String)
    fun setDebugMode(enabled: Boolean)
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
        showEvents = Preferences.showEvents,
        showWeather = Preferences.showWeather,
        widgetAlign = Preferences.widgetAlign,
        textMainSize = Preferences.textMainSize,
        textSecondSize = Preferences.textSecondSize,
        clockTextSize = Preferences.clockTextSize,
        customFont = Preferences.customFont,
        customFontName = Preferences.customFontName,
        customFontFile = Preferences.customFontFile,
        customFontVariant = Preferences.customFontVariant,
        dateFormat = Preferences.dateFormat,
        isDateCapitalize = Preferences.isDateCapitalize,
        isDateUppercase = Preferences.isDateUppercase,
        weatherTempUnit = Preferences.weatherTempUnit,
        weatherRefreshPeriod = Preferences.weatherRefreshPeriod,
        weatherProviderQWeatherHost = Preferences.weatherProviderQWeatherHost,
        weatherProviderQWeatherAndroidRestriction = Preferences.weatherProviderQWeatherAndroidRestriction,
        hasQWeatherApiKey = Preferences.weatherProviderApiQWeather.isNotBlank(),
        customLocationAdd = Preferences.customLocationAdd,
        customLocationLat = Preferences.customLocationLat,
        customLocationLon = Preferences.customLocationLon,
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

    override fun setQWeatherCredentials(host: String, apiKey: String, androidRestriction: Boolean) {
        Preferences.bulk {
            weatherProviderQWeatherHost = host
            weatherProviderApiQWeather = apiKey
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
}

/**
 * Single source of truth for application settings (S02).
 *
 * All writes are serialized through [writeMutex] and executed on [ioDispatcher] (main-safe),
 * emitting updated immutable [SettingsSnapshot] values via [settings].
 */
class SettingsRepository(
    private val store: SettingsStore = KotprefSettingsStore(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val writeMutex = Mutex()
    private val _settings = MutableStateFlow(store.readSnapshot())
    val settings: StateFlow<SettingsSnapshot> = _settings.asStateFlow()

    private val _weatherConfigGeneration = MutableStateFlow(0L)
    val weatherConfigGeneration: StateFlow<Long> = _weatherConfigGeneration.asStateFlow()

    fun currentWeatherConfigGeneration(): Long = _weatherConfigGeneration.value

    fun incrementWeatherConfigGeneration(): Long {
        val next = _weatherConfigGeneration.value + 1L
        _weatherConfigGeneration.value = next
        return next
    }

    fun refreshSnapshot() {
        _settings.value = store.readSnapshot()
    }

    suspend fun update(block: () -> Unit) = withContext(ioDispatcher) {
        writeMutex.withLock {
            store.runTransaction(block)
            _settings.value = store.readSnapshot()
        }
    }

    suspend fun saveQWeatherCredentials(
        host: String,
        apiKey: String,
        androidRestriction: Boolean
    ): Long = withContext(ioDispatcher) {
        writeMutex.withLock {
            store.setQWeatherCredentials(host.trim(), apiKey.trim(), androidRestriction)
            _settings.value = store.readSnapshot()
            incrementWeatherConfigGeneration()
        }
    }

    suspend fun setManualLocation(address: String, lat: String, lon: String): Long =
        withContext(ioDispatcher) {
            writeMutex.withLock {
                store.setManualLocation(address.trim(), lat.trim(), lon.trim())
                _settings.value = store.readSnapshot()
                incrementWeatherConfigGeneration()
            }
        }

    suspend fun clearManualLocation(): Long = withContext(ioDispatcher) {
        writeMutex.withLock {
            store.clearManualLocation()
            _settings.value = store.readSnapshot()
            incrementWeatherConfigGeneration()
        }
    }

    suspend fun saveGlanceProviderOrder(providers: List<Constants.GlanceProviderId>) =
        withContext(ioDispatcher) {
            writeMutex.withLock {
                store.setGlanceProviderOrder(providers.joinToString(separator = ",") { it.id })
                _settings.value = store.readSnapshot()
            }
        }

    suspend fun setDebugMode(enabled: Boolean) = withContext(ioDispatcher) {
        writeMutex.withLock {
            store.setDebugMode(enabled)
            _settings.value = store.readSnapshot()
        }
    }
}
