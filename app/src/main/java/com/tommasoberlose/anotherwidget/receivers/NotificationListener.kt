package com.tommasoberlose.anotherwidget.receivers

import android.app.*
import android.content.Context
import android.content.Intent
import android.media.session.MediaSession
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import android.widget.Toast
import com.google.gson.Gson
import com.tommasoberlose.anotherwidget.core.scheduling.SchedulingPolicy
import com.tommasoberlose.anotherwidget.global.Actions
import com.tommasoberlose.anotherwidget.global.Constants
import com.tommasoberlose.anotherwidget.global.Preferences
import com.tommasoberlose.anotherwidget.helpers.ActiveNotificationsHelper
import com.tommasoberlose.anotherwidget.helpers.MediaPlayerHelper
import com.tommasoberlose.anotherwidget.ui.widgets.MainWidget
import java.lang.Exception
import java.util.*
import java.util.concurrent.atomic.AtomicLong


class NotificationListener : NotificationListenerService() {
    override fun onListenerConnected() {
        MediaPlayerHelper.updatePlayingMediaInfo(this)
        MainWidget.updateWidget(this, "notification_update")
        super.onListenerConnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn?.notification?.extras?.let { bundle ->
            bundle.getParcelable<MediaSession.Token>(Notification.EXTRA_MEDIA_SESSION)?.let {
                MediaPlayerHelper.updatePlayingMediaInfo(this)
            } ?: run {
                val isGroupHeader = sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0
                val isOngoing = sbn.notification.flags and Notification.FLAG_ONGOING_EVENT != 0

                if (bundle.containsKey(Notification.EXTRA_TITLE) && !isGroupHeader && !isOngoing && ActiveNotificationsHelper.isAppAccepted(sbn.packageName) && !sbn.packageName.contains("com.android.systemui")) {
                    Preferences.lastNotificationId = sbn.id
                    Preferences.lastNotificationTitle = bundle.getString(Notification.EXTRA_TITLE) ?: ""
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            Preferences.lastNotificationIcon = sbn.notification.smallIcon.resId
                        } else {
                            @Suppress("DEPRECATION")
                            Preferences.lastNotificationIcon = sbn.notification.icon
                        }
                    } catch (ex: Exception) {
                        Preferences.lastNotificationIcon = 0
                    }
                    Preferences.lastNotificationPackage = sbn.packageName
                    val generation = activeNotificationGeneration.incrementAndGet()
                    MainWidget.updateWidget(this, "notification_update")
                    setTimeout(this, generation)
                }
            }
        }

        super.onNotificationPosted(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        MediaPlayerHelper.updatePlayingMediaInfo(this)

        sbn?.let {
            if (sbn.id == Preferences.lastNotificationId && sbn.packageName == Preferences.lastNotificationPackage) {
                ActiveNotificationsHelper.clearLastNotification(this)
            }
        }

        MainWidget.updateWidget(this, "notification_update")
        super.onNotificationRemoved(sbn)
    }

    private fun setTimeout(context: Context, generation: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        SchedulingPolicy.notificationTimeoutPendingIntent(context, forCancel = true)?.let { existing ->
            alarmManager.cancel(existing)
            existing.cancel()
        }
        val timeoutPref = Constants.GlanceNotificationTimer.fromInt(Preferences.hideNotificationAfter)
        if (timeoutPref != Constants.GlanceNotificationTimer.WHEN_DISMISSED) {
            val delayMs = when (timeoutPref) {
                Constants.GlanceNotificationTimer.HALF_MINUTE -> 30 * 1000L
                Constants.GlanceNotificationTimer.ONE_MINUTE -> 60 * 1000L
                Constants.GlanceNotificationTimer.FIVE_MINUTES -> 5 * 60 * 1000L
                Constants.GlanceNotificationTimer.TEN_MINUTES -> 10 * 60 * 1000L
                Constants.GlanceNotificationTimer.FIFTEEN_MINUTES -> 15 * 60 * 1000L
                else -> 0L
            }
            val pendingIntent = SchedulingPolicy.notificationTimeoutPendingIntent(
                context = context,
                forCancel = false,
                notificationGeneration = generation
            ) ?: return
            SchedulingPolicy.scheduleGuardedAlarm(
                alarmManager = alarmManager,
                triggerAtMillis = Calendar.getInstance().timeInMillis + delayMs,
                pendingIntent = pendingIntent,
                preferExact = true
            )
        }
    }

    companion object {
        private val activeNotificationGeneration = AtomicLong(0L)

        fun currentNotificationGeneration(): Long = activeNotificationGeneration.get()

        /**
         * Returns true when [intentGeneration] matches the active notification generation, when
         * `< 0` (legacy callers), or when `current == 0L` (process restarted before timeout fired),
         * so valid pending timeouts are not dropped across process death while stale timeouts in
         * the same process cannot clear a newer notification (I15).
         */
        fun shouldClearForGeneration(intentGeneration: Long): Boolean {
            val current = activeNotificationGeneration.get()
            return intentGeneration < 0L || current == 0L || intentGeneration == current
        }
    }
}