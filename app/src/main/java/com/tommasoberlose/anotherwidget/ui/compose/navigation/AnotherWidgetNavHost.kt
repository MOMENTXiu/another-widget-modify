package com.tommasoberlose.anotherwidget.ui.compose.navigation

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.tommasoberlose.anotherwidget.ui.compose.screens.AppSettingsScreen
import com.tommasoberlose.anotherwidget.ui.compose.screens.AppearanceScreen
import com.tommasoberlose.anotherwidget.ui.compose.screens.CalendarScreen
import com.tommasoberlose.anotherwidget.ui.compose.screens.ClockScreen
import com.tommasoberlose.anotherwidget.ui.compose.screens.GlanceScreen
import com.tommasoberlose.anotherwidget.ui.compose.screens.HomeScreen
import com.tommasoberlose.anotherwidget.ui.compose.screens.TapActionsScreen
import com.tommasoberlose.anotherwidget.ui.compose.screens.WeatherScreen
import com.tommasoberlose.anotherwidget.ui.compose.theme.AnotherWidgetTheme
import com.tommasoberlose.anotherwidget.ui.compose.viewmodel.EditorViewModel
import com.tommasoberlose.anotherwidget.ui.compose.viewmodel.GlanceOrderViewModel
import com.tommasoberlose.anotherwidget.ui.compose.viewmodel.WeatherConfigViewModel
import com.tommasoberlose.anotherwidget.ui.compose.viewmodel.WidgetConfigSessionViewModel

object AnotherWidgetRoutes {
    const val HOME = "home"
    const val CLOCK = "clock"
    const val CALENDAR = "calendar"
    const val WEATHER = "weather"
    const val GLANCE = "glance"
    const val APPEARANCE = "appearance"
    const val TAP_ACTIONS = "tap_actions"
    const val APP_SETTINGS = "app_settings"
}

/**
 * Platform callback boundary injected from `MainActivity` so Compose screens never touch
 * Android `Context`, `Intent`, `AppWidgetManager`, or legacy helpers directly.
 */
interface MainHostCallbacks {
    fun hasCalendarPermission(): Boolean
    fun hasLocationPermission(): Boolean
    fun requestCalendarPermission()
    fun requestLocationPermission()
    fun openTimeZonePicker()
    fun openLocationPicker()
    fun openBackupRestore()
    fun openAppPicker(requestCode: Int)
    fun openUrl(url: String)
    fun onRefreshNow()
    fun onThemeModeChanged(mode: Int)
    fun onWeatherCredentialsSaved()
    fun onManualLocationCleared()
    suspend fun verifyQWeatherCredentials(host: String, apiKey: String, androidRestriction: Boolean): Pair<Boolean, String>
    suspend fun renderWidgetForConfirm(appWidgetId: Int): Boolean
}

@Composable
fun AnotherWidgetNavHost(
    editorViewModel: EditorViewModel,
    weatherViewModel: WeatherConfigViewModel,
    glanceViewModel: GlanceOrderViewModel,
    sessionViewModel: WidgetConfigSessionViewModel,
    callbacks: MainHostCallbacks
) {
    val settings by editorViewModel.settings.collectAsStateWithLifecycle()
    val weatherDraft by weatherViewModel.draft.collectAsStateWithLifecycle()
    val orderedProviders by glanceViewModel.providers.collectAsStateWithLifecycle()
    val sessionState by sessionViewModel.state.collectAsStateWithLifecycle()

    val isDark = when (settings.darkThemePreference) {
        AppCompatDelegate.MODE_NIGHT_YES -> true
        AppCompatDelegate.MODE_NIGHT_NO -> false
        else -> isSystemInDarkTheme()
    }

    AnotherWidgetTheme(darkTheme = isDark, dynamicColor = true) {
        val navController = rememberNavController()

        NavHost(
            navController = navController,
            startDestination = AnotherWidgetRoutes.HOME
        ) {
            composable(AnotherWidgetRoutes.HOME) {
                HomeScreen(
                    settings = settings,
                    sessionState = sessionState,
                    onToggleClock = editorViewModel::setShowClock,
                    onToggleCalendar = editorViewModel::setShowEvents,
                    onToggleWeather = editorViewModel::setShowWeather,
                    onOpenClock = { navController.navigate(AnotherWidgetRoutes.CLOCK) },
                    onOpenCalendar = { navController.navigate(AnotherWidgetRoutes.CALENDAR) },
                    onOpenWeather = { navController.navigate(AnotherWidgetRoutes.WEATHER) },
                    onOpenGlance = { navController.navigate(AnotherWidgetRoutes.GLANCE) },
                    onOpenAppearance = { navController.navigate(AnotherWidgetRoutes.APPEARANCE) },
                    onOpenTapActions = { navController.navigate(AnotherWidgetRoutes.TAP_ACTIONS) },
                    onOpenAppSettings = { navController.navigate(AnotherWidgetRoutes.APP_SETTINGS) },
                    onConfirmAddWidget = {
                        sessionViewModel.confirmAddWidget(callbacks::renderWidgetForConfirm)
                    },
                    onDismissXiaomiWarning = editorViewModel::dismissXiaomiWarning
                )
            }

            composable(AnotherWidgetRoutes.CLOCK) {
                ClockScreen(
                    settings = settings,
                    onBack = { navController.popBackStack() },
                    onToggleClock = editorViewModel::setShowClock,
                    onClockSizeChange = editorViewModel::setClockTextSize,
                    onOpenTimeZonePicker = callbacks::openTimeZonePicker,
                    onOpenClockAppPicker = { callbacks.openAppPicker(1003) }
                )
            }

            composable(AnotherWidgetRoutes.CALENDAR) {
                CalendarScreen(
                    settings = settings,
                    hasCalendarPermission = callbacks.hasCalendarPermission(),
                    onBack = { navController.popBackStack() },
                    onRequestCalendarPermission = callbacks::requestCalendarPermission,
                    onToggleEvents = editorViewModel::setShowEvents,
                    onOpenGlance = { navController.navigate(AnotherWidgetRoutes.GLANCE) },
                    onOpenEventAppPicker = { callbacks.openAppPicker(1001) }
                )
            }

            composable(AnotherWidgetRoutes.WEATHER) {
                WeatherScreen(
                    settings = settings,
                    draft = weatherDraft,
                    hasLocationPermission = callbacks.hasLocationPermission(),
                    onBack = { navController.popBackStack() },
                    onToggleWeather = editorViewModel::setShowWeather,
                    onRequestLocationPermission = callbacks::requestLocationPermission,
                    onOpenLocationPicker = callbacks::openLocationPicker,
                    onClearManualLocation = {
                        weatherViewModel.clearManualLocation(callbacks::onManualLocationCleared)
                    },
                    onUpdateHost = weatherViewModel::updateHost,
                    onUpdateApiKey = weatherViewModel::updateApiKey,
                    onUpdateAndroidRestriction = weatherViewModel::updateAndroidRestriction,
                    onTestCredentials = {
                        weatherViewModel.testCredentials(callbacks::verifyQWeatherCredentials)
                    },
                    onSaveCredentials = {
                        weatherViewModel.saveCredentials(callbacks::onWeatherCredentialsSaved)
                    },
                    onSelectTempUnit = editorViewModel::setWeatherTempUnit,
                    onSelectRefreshPeriod = editorViewModel::setWeatherRefreshPeriod
                )
            }

            composable(AnotherWidgetRoutes.GLANCE) {
                GlanceScreen(
                    settings = settings,
                    orderedProviders = orderedProviders,
                    onBack = { navController.popBackStack() },
                    onMoveUp = glanceViewModel::moveUp,
                    onMoveDown = glanceViewModel::moveDown,
                    onToggleShowEventsAsGlance = editorViewModel::setShowEventsAsGlanceProvider,
                    onToggleNextAlarm = editorViewModel::setShowNextAlarm,
                    onToggleBattery = editorViewModel::setShowBatteryCharging,
                    onToggleGreetings = editorViewModel::setShowGreetings,
                    onToggleNotifications = editorViewModel::setShowNotifications,
                    onToggleMusic = editorViewModel::setShowMusic,
                    onUpdateCustomNotes = editorViewModel::setCustomNotes
                )
            }

            composable(AnotherWidgetRoutes.APPEARANCE) {
                AppearanceScreen(
                    settings = settings,
                    onBack = { navController.popBackStack() },
                    onSelectAlign = editorViewModel::setWidgetAlign,
                    onMainSizeChange = editorViewModel::setTextMainSize,
                    onSecondSizeChange = editorViewModel::setTextSecondSize,
                    onSelectFont = editorViewModel::setCustomFont,
                    onSaveDateFormat = editorViewModel::setDateFormat,
                    onToggleDateCapitalize = editorViewModel::setDateCapitalize,
                    onToggleDateUppercase = editorViewModel::setDateUppercase,
                    validateDatePattern = { pattern -> editorViewModel.validateDatePattern(pattern) }
                )
            }

            composable(AnotherWidgetRoutes.TAP_ACTIONS) {
                TapActionsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenCalendarAppPicker = { callbacks.openAppPicker(1000) },
                    onOpenWeatherAppPicker = { callbacks.openAppPicker(1002) },
                    onOpenClockAppPicker = { callbacks.openAppPicker(1003) },
                    onOpenCalendarScreen = { navController.navigate(AnotherWidgetRoutes.CALENDAR) }
                )
            }

            composable(AnotherWidgetRoutes.APP_SETTINGS) {
                AppSettingsScreen(
                    settings = settings,
                    onBack = { navController.popBackStack() },
                    onSelectDarkTheme = { mode ->
                        editorViewModel.setDarkThemePreference(mode)
                        callbacks.onThemeModeChanged(mode)
                    },
                    onToggleShowPreview = editorViewModel::setShowPreview,
                    onRefreshNow = callbacks::onRefreshNow,
                    onOpenBackupRestore = callbacks::openBackupRestore,
                    onToggleDebugMode = editorViewModel::setDebugMode,
                    onOpenFeedback = { callbacks.openUrl("https://github.com/tommasoberlose/another-widget/issues") },
                    onOpenPrivacyPolicy = { callbacks.openUrl("https://github.com/tommasoberlose/another-widget/blob/master/privacy-policy.md") }
                )
            }
        }
    }
}
