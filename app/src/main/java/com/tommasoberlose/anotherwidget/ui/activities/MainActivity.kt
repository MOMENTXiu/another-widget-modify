package com.tommasoberlose.anotherwidget.ui.activities

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.tommasoberlose.anotherwidget.AWApplication
import com.tommasoberlose.anotherwidget.global.Constants
import com.tommasoberlose.anotherwidget.global.Preferences
import com.tommasoberlose.anotherwidget.helpers.ActiveNotificationsHelper
import com.tommasoberlose.anotherwidget.helpers.CalendarHelper
import com.tommasoberlose.anotherwidget.helpers.DebugLogger
import com.tommasoberlose.anotherwidget.helpers.GreetingsHelper
import com.tommasoberlose.anotherwidget.helpers.MediaPlayerHelper
import com.tommasoberlose.anotherwidget.helpers.WeatherHelper
import com.tommasoberlose.anotherwidget.network.WeatherNetworkApi
import com.tommasoberlose.anotherwidget.receivers.LocationChangeReceiver
import com.tommasoberlose.anotherwidget.receivers.WeatherReceiver
import com.tommasoberlose.anotherwidget.ui.activities.settings.BackupRestoreActivity
import com.tommasoberlose.anotherwidget.ui.activities.tabs.AppNotificationsFilterActivity
import com.tommasoberlose.anotherwidget.ui.activities.tabs.ChooseApplicationActivity
import com.tommasoberlose.anotherwidget.ui.activities.tabs.CustomFontActivity
import com.tommasoberlose.anotherwidget.ui.activities.tabs.CustomLocationActivity
import com.tommasoberlose.anotherwidget.ui.activities.tabs.MediaInfoFormatActivity
import com.tommasoberlose.anotherwidget.ui.activities.tabs.MusicPlayersFilterActivity
import com.tommasoberlose.anotherwidget.ui.activities.tabs.TimeZoneSelectorActivity
import com.tommasoberlose.anotherwidget.ui.compose.navigation.AnotherWidgetNavHost
import com.tommasoberlose.anotherwidget.ui.compose.navigation.MainHostCallbacks
import com.tommasoberlose.anotherwidget.ui.compose.viewmodel.EditorViewModel
import com.tommasoberlose.anotherwidget.ui.compose.viewmodel.GlanceOrderViewModel
import com.tommasoberlose.anotherwidget.ui.compose.viewmodel.WeatherConfigViewModel
import com.tommasoberlose.anotherwidget.ui.compose.viewmodel.WidgetConfigSessionViewModel
import com.tommasoberlose.anotherwidget.ui.widgets.MainWidget
import com.tommasoberlose.anotherwidget.ui.widgets.WideWidget
import com.tommasoberlose.anotherwidget.utils.checkGrantedPermission
import com.tommasoberlose.anotherwidget.utils.checkIfFitInstalled
import com.tommasoberlose.anotherwidget.utils.openURI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity(), SharedPreferences.OnSharedPreferenceChangeListener {

    private lateinit var editorViewModel: EditorViewModel
    private lateinit var weatherViewModel: WeatherConfigViewModel
    private lateinit var glanceViewModel: GlanceOrderViewModel
    private lateinit var sessionViewModel: WidgetConfigSessionViewModel

    private var pendingAppPickerCode: Int = -1

    private val calendarPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        editorViewModel.setShowEvents(granted) {
            reconcileCalendarSchedule(granted)
        }
    }

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            LocationChangeReceiver.setUpdates(this)
            WeatherHelper.requestLocationChangeCheck(this, trigger = "permission_granted")
        }
    }

    private val appPickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data ?: return@registerForActivityResult
            val name = data.getStringExtra(Constants.RESULT_APP_NAME) ?: return@registerForActivityResult
            val pkg = data.getStringExtra(Constants.RESULT_APP_PACKAGE) ?: return@registerForActivityResult
            when (pendingAppPickerCode) {
                1000 -> {
                    Preferences.calendarAppName = name
                    Preferences.calendarAppPackage = pkg
                }
                1001 -> {
                    Preferences.eventAppName = name
                    Preferences.eventAppPackage = pkg
                }
                1002 -> {
                    Preferences.weatherAppName = name
                    Preferences.weatherAppPackage = pkg
                }
                1003 -> {
                    Preferences.clockAppName = name
                    Preferences.clockAppPackage = pkg
                }
            }
            editorViewModel.refreshSnapshot()
        }
    }

    private val locationPickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        editorViewModel.refreshSnapshot()
        if (result.resultCode == Activity.RESULT_OK) {
            WeatherReceiver.setUpdates(this)
            LocationChangeReceiver.setUpdates(this)
            triggerImmediateWeatherRefresh("location_changed")
        }
    }

    private val subActivityLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        editorViewModel.refreshSnapshot()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        DebugLogger.d("MainActivity", "onCreate")

        val settingsRepo = AWApplication.container.settingsRepository
        editorViewModel = ViewModelProvider(
            this,
            EditorViewModel.Factory(settingsRepo)
        )[EditorViewModel::class.java]
        weatherViewModel = ViewModelProvider(
            this,
            WeatherConfigViewModel.Factory(settingsRepo)
        )[WeatherConfigViewModel::class.java]
        glanceViewModel = ViewModelProvider(
            this,
            GlanceOrderViewModel.Factory(settingsRepo, checkIfFitInstalled())
        )[GlanceOrderViewModel::class.java]
        sessionViewModel = ViewModelProvider(this)[WidgetConfigSessionViewModel::class.java]

        // B02: Only initialize configure session from launch intent on cold create (preserve SavedStateHandle across rotation).
        if (savedInstanceState == null) {
            handleLaunchIntent(intent)
        } else if (sessionViewModel.state.value.isConfigureMode) {
            setResult(
                Activity.RESULT_CANCELED,
                Intent().putExtra(
                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                    sessionViewModel.state.value.appWidgetId
                )
            )
        }
        observeConfigureOutcome()

        val appCtx = applicationContext
        val callbacks = object : MainHostCallbacks {
            override fun hasCalendarPermission(): Boolean =
                checkGrantedPermission(Manifest.permission.READ_CALENDAR)

            override fun hasLocationPermission(): Boolean =
                checkGrantedPermission(Manifest.permission.ACCESS_FINE_LOCATION)

            override fun requestCalendarPermission() {
                calendarPermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
            }

            override fun requestLocationPermission() {
                locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            }

            override fun openTimeZonePicker() {
                subActivityLauncher.launch(Intent(this@MainActivity, TimeZoneSelectorActivity::class.java))
            }

            override fun openLocationPicker() {
                locationPickerLauncher.launch(Intent(this@MainActivity, CustomLocationActivity::class.java))
            }

            override fun openCustomFontPicker() {
                subActivityLauncher.launch(Intent(this@MainActivity, CustomFontActivity::class.java))
            }

            override fun openMusicFilter() {
                subActivityLauncher.launch(Intent(this@MainActivity, MusicPlayersFilterActivity::class.java))
            }

            override fun openNotificationsFilter() {
                subActivityLauncher.launch(Intent(this@MainActivity, AppNotificationsFilterActivity::class.java))
            }

            override fun openMediaFormat() {
                subActivityLauncher.launch(Intent(this@MainActivity, MediaInfoFormatActivity::class.java))
            }

            override fun openBackupRestore() {
                subActivityLauncher.launch(Intent(this@MainActivity, BackupRestoreActivity::class.java))
            }

            override fun openAppPicker(requestCode: Int) {
                pendingAppPickerCode = requestCode
                appPickerLauncher.launch(Intent(this@MainActivity, ChooseApplicationActivity::class.java))
            }

            override fun openUrl(url: String) {
                openURI(url)
            }

            override fun onRefreshNow() {
                DebugLogger.d("MainActivity", "manual refresh triggered")
                lifecycleScope.launch(Dispatchers.IO) {
                    try {
                        WeatherHelper.requestLocationChangeCheck(this@MainActivity, trigger = "manual_refresh")
                        CalendarHelper.updateEventList(this@MainActivity)
                        MediaPlayerHelper.updatePlayingMediaInfo(this@MainActivity)
                        ActiveNotificationsHelper.clearLastNotification(this@MainActivity)
                    } catch (ex: Exception) {
                        DebugLogger.w("MainActivity", "manual refresh error: ${ex.javaClass.simpleName}")
                    }
                }
            }

            override fun onClearDiagnosticLogs() {
                DebugLogger.clear(this@MainActivity)
            }

            override fun onThemeModeChanged(mode: Int) {
                AppCompatDelegate.setDefaultNightMode(mode)
            }

            override fun onCalendarTogglePersisted(enabled: Boolean) {
                reconcileCalendarSchedule(enabled)
            }

            override fun onWeatherScheduleChanged() {
                WeatherReceiver.setUpdates(this@MainActivity)
                LocationChangeReceiver.setUpdates(this@MainActivity)
            }

            override fun onGreetingsTogglePersisted() {
                GreetingsHelper.toggleGreetings(this@MainActivity)
            }

            override fun onWeatherCredentialsSaved() {
                WeatherReceiver.setUpdates(this@MainActivity)
                triggerImmediateWeatherRefresh("credentials_saved")
            }

            override fun onManualLocationCleared() {
                LocationChangeReceiver.setUpdates(this@MainActivity)
                WeatherReceiver.setUpdates(this@MainActivity)
                triggerImmediateWeatherRefresh("manual_cleared")
            }

            override suspend fun verifyQWeatherCredentials(
                host: String,
                apiKey: String?,
                androidRestriction: Boolean
            ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
                val effectiveKey = apiKey ?: Preferences.weatherProviderApiQWeather
                val res = WeatherNetworkApi(appCtx).verifyCredentials(host, effectiveKey, androidRestriction)
                res.success to res.message
            }

            override suspend fun renderWidgetForConfirm(appWidgetId: Int): Boolean {
                val rendered = MainWidget.renderWidgetNow(this@MainActivity, appWidgetId)
                if (rendered) {
                    triggerWidgetAddedUpdate()
                }
                return rendered
            }
        }

        setContent {
            AnotherWidgetNavHost(
                editorViewModel = editorViewModel,
                weatherViewModel = weatherViewModel,
                glanceViewModel = glanceViewModel,
                sessionViewModel = sessionViewModel,
                callbacks = callbacks
            )
        }
    }

    private fun triggerWidgetAddedUpdate() {
        MainWidget.updateWidget(this, "widget_added")
    }

    private fun reconcileCalendarSchedule(enabled: Boolean) {
        if (enabled && checkGrantedPermission(Manifest.permission.READ_CALENDAR)) {
            CalendarHelper.setEventUpdatesAndroidN(this)
            CalendarHelper.updateEventList(this)
        } else {
            CalendarHelper.removeEventUpdatesAndroidN(this)
        }
    }

    private fun triggerImmediateWeatherRefresh(trigger: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                WeatherHelper.requestLocationChangeCheck(this@MainActivity, trigger = trigger)
            } catch (ex: Exception) {
                DebugLogger.w("MainActivity", "weather refresh error: ${ex.javaClass.simpleName}")
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent) {
        val isConfigureAction = intent.action == AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        val provider = if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID && appWidgetId > 0) {
            AppWidgetManager.getInstance(this).getAppWidgetInfo(appWidgetId)?.provider
        } else {
            null
        }
        val belongsToOurWidget = provider != null &&
            provider.packageName == packageName &&
            (provider.className == MainWidget::class.java.name ||
                provider.className == WideWidget::class.java.name)

        if (isConfigureAction && appWidgetId > 0 && belongsToOurWidget) {
            setResult(
                Activity.RESULT_CANCELED,
                Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            )
            sessionViewModel.onLaunchIntent(
                appWidgetId = appWidgetId,
                isWideWidget = provider?.className == WideWidget::class.java.name
            )
        } else {
            sessionViewModel.onLaunchIntent(
                appWidgetId = WidgetConfigSessionViewModel.INVALID_WIDGET_ID,
                isWideWidget = false
            )
        }
    }

    private fun observeConfigureOutcome() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                sessionViewModel.state.collect { state ->
                    val outcome = state.outcome
                    if (outcome is WidgetConfigSessionViewModel.ConfigOutcome.Confirmed) {
                        sessionViewModel.consumeOutcome()
                        val resultValue = Intent().putExtra(
                            AppWidgetManager.EXTRA_APPWIDGET_ID,
                            outcome.appWidgetId
                        )
                        setResult(Activity.RESULT_OK, resultValue)
                        finish()
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        DebugLogger.d("MainActivity", "onResume")
        editorViewModel.refreshSnapshot()

        if (Preferences.showEvents && !checkGrantedPermission(Manifest.permission.READ_CALENDAR)) {
            editorViewModel.setShowEvents(false) {
                CalendarHelper.removeEventUpdatesAndroidN(this)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        Preferences.preferences.registerOnSharedPreferenceChangeListener(this)
    }

    override fun onStop() {
        super.onStop()
        Preferences.preferences.unregisterOnSharedPreferenceChangeListener(this)
    }

    override fun onSharedPreferenceChanged(p0: SharedPreferences?, p1: String?) {
        DebugLogger.d("MainActivity", "onSharedPreferenceChanged key=$p1")
        editorViewModel.refreshSnapshot()
        MainWidget.updateWidget(this, "settings_changed")
    }
}
