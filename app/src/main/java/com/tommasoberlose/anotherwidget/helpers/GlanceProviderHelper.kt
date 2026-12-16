package com.tommasoberlose.anotherwidget.helpers

import android.Manifest
import android.content.Context
import com.tommasoberlose.anotherwidget.R
import com.tommasoberlose.anotherwidget.core.rules.GlanceCandidateEngine
import com.tommasoberlose.anotherwidget.db.EventRepository
import com.tommasoberlose.anotherwidget.global.Constants
import com.tommasoberlose.anotherwidget.global.Preferences
import com.tommasoberlose.anotherwidget.models.GlanceProvider
import com.tommasoberlose.anotherwidget.utils.checkGrantedPermission
import com.tommasoberlose.anotherwidget.utils.checkIfFitInstalled
import java.util.ArrayList
import java.util.Calendar

object GlanceProviderHelper {
    fun getGlanceProviders(context: Context): ArrayList<Constants.GlanceProviderId> {
        return ArrayList(
            GlanceCandidateEngine.resolveProviderOrder(
                savedOrderCsv = Preferences.enabledGlanceProviderOrder,
                isFitInstalled = context.checkIfFitInstalled()
            )
        )
    }

    fun getGlanceProviderById(context: Context, providerId: Constants.GlanceProviderId): GlanceProvider? {
        return when(providerId) {
            Constants.GlanceProviderId.NEXT_CLOCK_ALARM -> {
               GlanceProvider(providerId.id,
                   context.getString(R.string.settings_show_next_alarm_title),
                   R.drawable.round_access_alarm_24
               )
            }
            Constants.GlanceProviderId.PLAYING_SONG -> {
               GlanceProvider(providerId.id,
                   context.getString(R.string.settings_show_music_title),
                   R.drawable.round_music_note_24
               )
            }
            Constants.GlanceProviderId.CUSTOM_INFO -> {
               GlanceProvider(providerId.id,
                   context.getString(R.string.settings_custom_notes_title),
                   R.drawable.round_sticky_note_2_24
               )
            }
            Constants.GlanceProviderId.BATTERY_LEVEL_LOW -> {
               GlanceProvider(providerId.id,
                   context.getString(R.string.settings_low_battery_level_title),
                   R.drawable.round_battery_charging_full_24
               )
            }
            Constants.GlanceProviderId.GOOGLE_FIT_STEPS -> {
               GlanceProvider(providerId.id,
                   context.getString(R.string.settings_daily_steps_title),
                   R.drawable.round_favorite_border_24
               )
            }
            Constants.GlanceProviderId.NOTIFICATIONS -> {
                GlanceProvider(providerId.id,
                    context.getString(R.string.settings_show_notifications_title),
                    R.drawable.round_notifications_24
                )
            }
            Constants.GlanceProviderId.GREETINGS -> {
                GlanceProvider(providerId.id,
                    context.getString(R.string.settings_show_greetings_title),
                    R.drawable.round_history_edu_24
                )
            }
            Constants.GlanceProviderId.EVENTS -> {
                GlanceProvider(providerId.id,
                    context.getString(R.string.settings_show_events_as_glance_provider_title),
                    R.drawable.round_event_note_24
                )
            }
        }
    }

    fun saveGlanceProviderOrder(list: List<Constants.GlanceProviderId>) {
        Preferences.enabledGlanceProviderOrder = list.joinToString(separator = ",")
    }

    fun showGlanceProviders(context: Context): Boolean {
        val eventRepository = EventRepository(context)
        try {
            BatteryHelper.updateBatteryInfo(context)
            val hasCalendarPermission = context.checkGrantedPermission(Manifest.permission.READ_CALENDAR)
            val hasActiveEvent = hasCalendarPermission && eventRepository.getNextEvent() != null
            val input = GlanceCandidateEngine.GlanceInput(
                showEvents = Preferences.showEvents,
                showEventsAsGlanceProvider = Preferences.showEventsAsGlanceProvider,
                hasCalendarPermission = hasCalendarPermission,
                hasActiveEvent = hasActiveEvent,
                showNotifications = Preferences.showNotifications,
                hasActiveNotification = ActiveNotificationsHelper.showLastNotification(),
                showNextAlarm = Preferences.showNextAlarm,
                nextAlarmText = AlarmHelper.getNextAlarm(context),
                isSomeonePlaying = MediaPlayerHelper.isSomeonePlaying(context),
                showBatteryCharging = Preferences.showBatteryCharging,
                isCharging = Preferences.isCharging,
                isBatteryLevelLow = Preferences.isBatteryLevelLow,
                customNotes = Preferences.customNotes,
                isFitInstalled = context.checkIfFitInstalled(),
                showDailySteps = Preferences.showDailySteps,
                googleFitSteps = Preferences.googleFitSteps,
                showGreetings = Preferences.showGreetings,
                hourOfDay = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
                savedOrderCsv = Preferences.enabledGlanceProviderOrder
            )
            return GlanceCandidateEngine.shouldShowGlance(input)
        } finally {
            eventRepository.close()
        }
    }
}