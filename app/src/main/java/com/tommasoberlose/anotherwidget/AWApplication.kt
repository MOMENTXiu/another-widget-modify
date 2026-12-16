package com.tommasoberlose.anotherwidget

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import com.chibatching.kotpref.Kotpref
import com.tommasoberlose.anotherwidget.core.battery.BatteryWidgetCoordinator
import com.tommasoberlose.anotherwidget.core.location.LocationPrivacyStore
import com.tommasoberlose.anotherwidget.di.AppContainer
import com.tommasoberlose.anotherwidget.global.Preferences
import com.tommasoberlose.anotherwidget.helpers.BackupManager
import com.tommasoberlose.anotherwidget.helpers.DebugLogger

class AWApplication : Application() {
    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()

        // Preferences
        Kotpref.init(this)

        // Diagnostic logging (off unless the user enables Debug Mode)
        DebugLogger.init(this)

        // Hydrate Location Privacy settings state
        LocationPrivacyStore.refresh(this)

        // Manual DI composition root
        appContainer = AppContainer(this)
        containerOrNull = appContainer

        // Dark theme
        AppCompatDelegate.setDefaultNightMode(Preferences.darkThemePreference)

        sanitizeCorruptTextSizes()

        // Complete schedule/widget reconciliation if a previous backup restore was interrupted.
        BackupManager.reconcilePendingRestoreIfNeeded(this)

        // Activate event-driven battery widget monitors only when at least one BatteryWidget exists.
        BatteryWidgetCoordinator.ensureActive(this)
    }

    /**
     * K05 fix: preserve valid user-selected large text sizes across cold starts instead of
     * silently clamping them down; only repair non-finite or non-positive corrupt values.
     */
    private fun sanitizeCorruptTextSizes() {
        if (!Preferences.clockTextSize.isFinite() || Preferences.clockTextSize <= 0f) {
            Preferences.clockTextSize = 32f
        }
        if (!Preferences.textMainSize.isFinite() || Preferences.textMainSize <= 0f) {
            Preferences.textMainSize = 26f
        }
        if (!Preferences.textSecondSize.isFinite() || Preferences.textSecondSize <= 0f) {
            Preferences.textSecondSize = 18f
        }
    }

    companion object {
        @Volatile
        var containerOrNull: AppContainer? = null
            private set

        val container: AppContainer
            get() = checkNotNull(containerOrNull) { "AWApplication.onCreate() has not run yet" }
    }
}
