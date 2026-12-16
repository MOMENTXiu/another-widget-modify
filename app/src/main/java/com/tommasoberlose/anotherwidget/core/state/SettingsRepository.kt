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
    val showEvents: Boolean = false,
    val showWeather: Boolean = false,
    val widgetAlign: Int = Constants.WidgetAlign.CENTER.rawValue,
    val textMainSize: Float = 26f,
    val textSecondSize: Float = 18f,
    val clockTextSize: Float = 90f,
    val customFont: Int = Constants.CUSTOM_FONT_GOOGLE_SANS,
    val customFontName: String = "",
    val customFontFile: String = "",
    val customFontVariant: String = "regular",
    val dateFormat: String = "",
    val isDateCapitalize: Boolean = true,
    val isDateUppercase: Boolean = false,
    val weatherTempUnit: String = if (Locale.getDefault().isMetric()) "C" else "F",
    val weatherRefreshPeriod: Int = 1,
    val weatherProviderQWeatherHost: String = "",
    val weatherProviderQWeatherAndroidRestriction: Boolean = false,
    val hasQWeatherApiKey: Boolean = false,
    val customLocationAdd: String = "",
    val customLocationLat: String = "",
    val customLocationLon: String = "",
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
 * All writes and snapshot refreshes are serialized through [writeLock] so suspend writers and
 * synchronous restore transactions cannot interleave. [weatherConfigGeneration] delegates to a
 * single process-wide [AtomicLong] shared with weather/location controllers (B01).
 */
class SettingsRepository(
    private val store: SettingsStore = KotprefSettingsStore(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val writeLock = ReentrantLock()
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
     * (used by crash-recoverable backup restore).
     */
    fun <T> runWriteLocked(block: () -> T): T = writeLock.withLock {
        val result = block()
        _settings.value = store.readSnapshot()
        result
    }

    suspend fun update(block: () -> Unit) = withContext(ioDispatcher) {
        writeLock.withLock {
            store.runTransaction(block)
            _settings.value = store.readSnapshot()
        }
    }

    suspend fun saveQWeatherCredentials(
        host: String,
        apiKey: String,
        androidRestriction: Boolean
    ): Long = withContext(ioDispatcher) {
        writeLock.withLock {
            store.setQWeatherCredentials(host.trim(), apiKey.trim(), androidRestriction)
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
        private val sharedGeneration = AtomicLong(0L)
        private val _generationFlow = MutableStateFlow(0L)
        val generationFlow: StateFlow<Long> = _generationFlow.asStateFlow()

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
