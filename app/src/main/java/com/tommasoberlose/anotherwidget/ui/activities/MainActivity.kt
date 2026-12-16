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
import com.tommasoberlose.anotherwidget.helpers.MediaPlayerHelper
import com.tommasoberlose.anotherwidget.helpers.WeatherHelper
import com.tommasoberlose.anotherwidget.network.WeatherNetworkApi
import com.tommasoberlose.anotherwidget.receivers.LocationChangeReceiver
import com.tommasoberlose.anotherwidget.receivers.WeatherReceiver
import com.tommasoberlose.anotherwidget.ui.activities.settings.BackupRestoreActivity
import com.tommasoberlose.anotherwidget.ui.activities.tabs.ChooseApplicationActivity
import com.tommasoberlose.anotherwidget.ui.activities.tabs.CustomLocationActivity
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
        if (granted) {
            editorViewModel.setShowEvents(true)
            CalendarHelper.updateEventList(this)
        } else {
            editorViewModel.setShowEvents(false)
        }
    }

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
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

        handleLaunchIntent(intent)
        observeConfigureOutcome()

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
                subActivityLauncher.launch(Intent(this@MainActivity, CustomLocationActivity::class.java))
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

            override fun onThemeModeChanged(mode: Int) {
                AppCompatDelegate.setDefaultNightMode(mode)
            }

            override fun onWeatherCredentialsSaved() {
                WeatherHelper.requestLocationChangeCheck(this@MainActivity, trigger = "credentials_saved")
            }

            override fun onManualLocationCleared() {
                LocationChangeReceiver.setUpdates(this@MainActivity)
                WeatherReceiver.setUpdates(this@MainActivity)
                WeatherHelper.requestLocationChangeCheck(this@MainActivity, trigger = "manual_cleared")
            }

            override suspend fun verifyQWeatherCredentials(
                host: String,
                apiKey: String,
                androidRestriction: Boolean
            ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
                val res = WeatherNetworkApi(this@MainActivity).verifyCredentials(host, apiKey, androidRestriction)
                res.success to res.message
            }

            override suspend fun renderWidgetForConfirm(appWidgetId: Int): Boolean {
                triggerWidgetAddedUpdate()
                return true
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent) {
        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        val isWide = if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID && appWidgetId > 0) {
            setResult(
                Activity.RESULT_CANCELED,
                Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            )
            AppWidgetManager.getInstance(this)
                .getAppWidgetInfo(appWidgetId)
                ?.provider
                ?.className == WideWidget::class.java.name
        } else {
            false
        }
        sessionViewModel.onLaunchIntent(appWidgetId = appWidgetId, isWideWidget = isWide)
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
            Preferences.showEvents = false
            CalendarHelper.removeEventUpdatesAndroidN(this)
            editorViewModel.refreshSnapshot()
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
