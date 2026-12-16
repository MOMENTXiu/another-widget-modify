package com.tommasoberlose.anotherwidget.ui.compose.navigation

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.DisposableEffect
import kotlinx.coroutines.flow.StateFlow
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.tommasoberlose.anotherwidget.core.location.LocationDisplayPrecision
import com.tommasoberlose.anotherwidget.core.location.LocationPrivacyLevel
import com.tommasoberlose.anotherwidget.core.location.PrivacySettingsSnapshot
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

data class PermissionStatus(
    val hasCalendar: Boolean = false,
    val hasLocation: Boolean = false,
    val hasNotificationAccess: Boolean = false,
    val hasActivityRecognition: Boolean = false,
    val isIgnoringBatteryOptimizations: Boolean = false
)

/**
 * Platform callback boundary injected from `MainActivity` so Compose screens never touch
 * Android `Context`, `Intent`, `AppWidgetManager`, or legacy helpers directly.
 */
interface MainHostCallbacks {
    val permissionStatus: StateFlow<PermissionStatus>
    val privacySettings: StateFlow<PrivacySettingsSnapshot>
    fun refreshPermissions()
    fun onSelectLocationPrivacyLevel(level: LocationPrivacyLevel)
    fun onSelectLocationDisplayPrecision(precision: LocationDisplayPrecision)
    fun requestCalendarPermission()
    fun requestLocationPermission()
    fun requestActivityRecognitionPermission()
    fun openNotificationAccessSettings()
    fun openBatteryOptimizationSettings()
    fun openTimeZonePicker()
    fun openLocationPicker()
    fun openCustomFontPicker()
    fun openMusicFilter()
    fun openNotificationsFilter()
    fun openMediaFormat()
    fun openBackupRestore()
    fun openAppPicker(requestCode: Int)
    fun openUrl(url: String)
    fun onRefreshNow()
    fun onClearDiagnosticLogs()
    fun onThemeModeChanged(mode: Int)
    fun onCalendarTogglePersisted(enabled: Boolean)
    fun onDailyStepsTogglePersisted(enabled: Boolean)
    fun onWeatherScheduleChanged()
    fun onGreetingsTogglePersisted()
    fun onWeatherCredentialsSaved()
    fun onManualLocationCleared()
    suspend fun verifyQWeatherCredentials(
        host: String,
        apiKey: String?,
        androidRestriction: Boolean
    ): Pair<Boolean, String>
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
    val permissionStatus by callbacks.permissionStatus.collectAsStateWithLifecycle()
    val privacySettings by callbacks.privacySettings.collectAsStateWithLifecycle()
    val credentialsSavedEvent by weatherViewModel.credentialsSavedEvent.collectAsStateWithLifecycle()
    val manualLocationClearedEvent by weatherViewModel.manualLocationClearedEvent.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                callbacks.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var lastHandledCredentialsSaved by rememberSaveable { mutableLongStateOf(0L) }
    var lastHandledManualCleared by rememberSaveable { mutableLongStateOf(0L) }

    LaunchedEffect(credentialsSavedEvent) {
        if (credentialsSavedEvent > lastHandledCredentialsSaved) {
            lastHandledCredentialsSaved = credentialsSavedEvent
            callbacks.onWeatherCredentialsSaved()
        }
    }

    LaunchedEffect(manualLocationClearedEvent) {
        if (manualLocationClearedEvent > lastHandledManualCleared) {
            lastHandledManualCleared = manualLocationClearedEvent
            callbacks.onManualLocationCleared()
        }
    }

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
                    permissionStatus = permissionStatus,
                    onToggleClock = { editorViewModel.setShowClock(it) },
                    onToggleCalendar = { enabled ->
                        if (enabled && !permissionStatus.hasCalendar) {
                            callbacks.requestCalendarPermission()
                        } else {
                            editorViewModel.setShowEvents(enabled) {
                                callbacks.onCalendarTogglePersisted(enabled)
                            }
                        }
                    },
                    onToggleWeather = { enabled ->
                        editorViewModel.setShowWeather(enabled) {
                            callbacks.onWeatherScheduleChanged()
                        }
                    },
                    onRequestCalendarPermission = callbacks::requestCalendarPermission,
                    onRequestLocationPermission = callbacks::requestLocationPermission,
                    onOpenLocationPicker = callbacks::openLocationPicker,
                    onOpenNotificationAccessSettings = callbacks::openNotificationAccessSettings,
                    onOpenBatteryOptimizationSettings = callbacks::openBatteryOptimizationSettings,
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
                    onToggleClock = { editorViewModel.setShowClock(it) },
                    onToggleAmPm = editorViewModel::setShowAMPMIndicator,
                    onClockSizeChange = editorViewModel::setClockTextSize,
                    onOpenTimeZonePicker = callbacks::openTimeZonePicker,
                    onOpenClockAppPicker = { callbacks.openAppPicker(1003) }
                )
            }

            composable(AnotherWidgetRoutes.CALENDAR) {
                CalendarScreen(
                    settings = settings,
                    hasCalendarPermission = permissionStatus.hasCalendar,
                    onBack = { navController.popBackStack() },
                    onRequestCalendarPermission = callbacks::requestCalendarPermission,
                    onToggleEvents = { enabled ->
                        if (enabled && !permissionStatus.hasCalendar) {
                            callbacks.requestCalendarPermission()
                        } else {
                            editorViewModel.setShowEvents(enabled) {
                                callbacks.onCalendarTogglePersisted(enabled)
                            }
                        }
                    },
                    onToggleAllDay = editorViewModel::setCalendarAllDay,
                    onToggleDeclined = editorViewModel::setShowDeclinedEvents,
                    onToggleInvited = editorViewModel::setShowInvitedEvents,
                    onToggleAccepted = editorViewModel::setShowAcceptedEvents,
                    onToggleOnlyBusy = editorViewModel::setShowOnlyBusyEvents,
                    onToggleDiffTime = editorViewModel::setShowDiffTime,
                    onToggleMultiLine = editorViewModel::setShowNextEventOnMultipleLines,
                    onTogglePagingArrows = editorViewModel::setShowNextEvent,
                    onToggleOpenEventDetails = editorViewModel::setOpenEventDetails,
                    onSelectShowUntil = { value ->
                        editorViewModel.setShowUntil(value) {
                            callbacks.onCalendarTogglePersisted(settings.showEvents)
                        }
                    },
                    onOpenGlance = { navController.navigate(AnotherWidgetRoutes.GLANCE) }
                )
            }

            composable(AnotherWidgetRoutes.WEATHER) {
                WeatherScreen(
                    settings = settings,
                    draft = weatherDraft,
                    hasLocationPermission = permissionStatus.hasLocation,
                    onBack = { navController.popBackStack() },
                    onToggleWeather = { enabled ->
                        editorViewModel.setShowWeather(enabled) {
                            callbacks.onWeatherScheduleChanged()
                        }
                    },
                    onRequestLocationPermission = callbacks::requestLocationPermission,
                    onOpenLocationPicker = callbacks::openLocationPicker,
                    onClearManualLocation = weatherViewModel::clearManualLocation,
                    onUpdateHost = weatherViewModel::updateHost,
                    onUpdateApiKey = weatherViewModel::updateApiKey,
                    onMarkClearApiKey = weatherViewModel::markClearStoredApiKey,
                    onUpdateAndroidRestriction = weatherViewModel::updateAndroidRestriction,
                    onTestCredentials = {
                        weatherViewModel.testCredentials(callbacks::verifyQWeatherCredentials)
                    },
                    onSaveCredentials = weatherViewModel::saveCredentials,
                    onClearDraftSecrets = weatherViewModel::clearDraftSecrets,
                    onSelectTempUnit = editorViewModel::setWeatherTempUnit,
                    onSelectRefreshPeriod = { period ->
                        editorViewModel.setWeatherRefreshPeriod(period) {
                            callbacks.onWeatherScheduleChanged()
                        }
                    },
                    onSelectIconPack = editorViewModel::setWeatherIconPack,
                    privacySettings = privacySettings,
                    onSelectPrivacyLevel = callbacks::onSelectLocationPrivacyLevel,
                    onSelectDisplayPrecision = callbacks::onSelectLocationDisplayPrecision
                )
            }

            composable(AnotherWidgetRoutes.GLANCE) {
                GlanceScreen(
                    settings = settings,
                    orderedProviders = orderedProviders,
                    hasNotificationAccess = permissionStatus.hasNotificationAccess,
                    hasActivityRecognitionPermission = permissionStatus.hasActivityRecognition,
                    onBack = { navController.popBackStack() },
                    onOpenNotificationAccessSettings = callbacks::openNotificationAccessSettings,
                    onRequestActivityRecognitionPermission = callbacks::requestActivityRecognitionPermission,
                    onMoveUp = glanceViewModel::moveUp,
                    onMoveDown = glanceViewModel::moveDown,
                    onToggleShowEventsAsGlance = editorViewModel::setShowEventsAsGlanceProvider,
                    onToggleNextAlarm = editorViewModel::setShowNextAlarm,
                    onToggleBattery = editorViewModel::setShowBatteryCharging,
                    onToggleDailySteps = { enabled ->
                        if (enabled && !permissionStatus.hasActivityRecognition) {
                            callbacks.requestActivityRecognitionPermission()
                        } else {
                            editorViewModel.setShowDailySteps(enabled) {
                                callbacks.onDailyStepsTogglePersisted(enabled)
                            }
                        }
                    },
                    onToggleGreetings = { enabled ->
                        editorViewModel.setShowGreetings(enabled) {
                            callbacks.onGreetingsTogglePersisted()
                        }
                    },
                    onToggleNotifications = { enabled ->
                        editorViewModel.setShowNotifications(enabled)
                        if (enabled && !permissionStatus.hasNotificationAccess) {
                            callbacks.openNotificationAccessSettings()
                        }
                    },
                    onToggleMusic = { enabled ->
                        editorViewModel.setShowMusic(enabled)
                        if (enabled && !permissionStatus.hasNotificationAccess) {
                            callbacks.openNotificationAccessSettings()
                        }
                    },
                    onUpdateCustomNotes = editorViewModel::setCustomNotes,
                    onOpenMusicFilter = callbacks::openMusicFilter,
                    onOpenNotificationsFilter = callbacks::openNotificationsFilter,
                    onOpenMediaFormat = callbacks::openMediaFormat
                )
            }

            composable(AnotherWidgetRoutes.APPEARANCE) {
                AppearanceScreen(
                    settings = settings,
                    onBack = { navController.popBackStack() },
                    onSelectAlign = editorViewModel::setWidgetAlign,
                    onToggleDividers = editorViewModel::setShowDividers,
                    onMainSizeChange = editorViewModel::setTextMainSize,
                    onSecondSizeChange = editorViewModel::setTextSecondSize,
                    onSelectFont = editorViewModel::setCustomFont,
                    onOpenCustomFontPicker = callbacks::openCustomFontPicker,
                    onSelectShadow = editorViewModel::setTextShadow,
                    onSaveDateFormat = editorViewModel::setDateFormat,
                    onSelectDateCasing = editorViewModel::setDateCasing,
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
                        editorViewModel.setDarkThemePreference(mode) {
                            callbacks.onThemeModeChanged(mode)
                        }
                    },
                    onToggleShowPreview = editorViewModel::setShowPreview,
                    onToggleShowWallpaper = editorViewModel::setShowWallpaper,
                    onRefreshNow = callbacks::onRefreshNow,
                    onOpenBackupRestore = callbacks::openBackupRestore,
                    onToggleDebugMode = editorViewModel::setDebugMode,
                    onClearDiagnosticLogs = callbacks::onClearDiagnosticLogs,
                    onOpenFeedback = { callbacks.openUrl("https://github.com/tommasoberlose/another-widget/issues") },
                    onOpenPrivacyPolicy = { callbacks.openUrl("https://github.com/tommasoberlose/another-widget/blob/master/privacy-policy.md") }
                )
            }
        }
    }
}
