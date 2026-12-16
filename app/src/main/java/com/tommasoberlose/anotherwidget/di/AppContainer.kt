package com.tommasoberlose.anotherwidget.di

import android.content.Context
import com.tommasoberlose.anotherwidget.core.state.KotprefSettingsStore
import com.tommasoberlose.anotherwidget.core.state.SettingsRepository
import com.tommasoberlose.anotherwidget.db.EventRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Manual DI composition root owned by `AWApplication` (S02 / S19-Pre1).
 *
 * Provides structured application-scoped coroutines, injectable dispatchers, and singleton
 * repositories without requiring Hilt/Dagger codegen.
 */
class AppContainer(
    appContext: Context,
    val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default
) {
    private val context: Context = appContext.applicationContext

    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + defaultDispatcher)

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(
            store = KotprefSettingsStore(),
            ioDispatcher = ioDispatcher
        )
    }

    val eventRepository: EventRepository by lazy {
        EventRepository(context)
    }
}
