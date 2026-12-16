package com.tommasoberlose.anotherwidget.services

import android.Manifest
import android.app.job.JobInfo
import android.app.job.JobInfo.TriggerContentUri
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.provider.CalendarContract
import com.tommasoberlose.anotherwidget.global.Preferences
import com.tommasoberlose.anotherwidget.helpers.CalendarHelper
import com.tommasoberlose.anotherwidget.helpers.DebugLogger
import com.tommasoberlose.anotherwidget.utils.checkGrantedPermission


class EventListenerJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        DebugLogger.d("EventListenerJob", "onStartJob")
        CalendarHelper.updateEventList(this)
        schedule(
            this
        )
        return false
    }

    @Synchronized
    override fun onStopJob(params: JobParameters): Boolean {
        return false
    }

    companion object {
        private const val jobId = 1005
        fun schedule(context: Context) {
            if (!Preferences.showEvents || !context.checkGrantedPermission(Manifest.permission.READ_CALENDAR)) {
                UpdateCalendarService.clearCacheOnDisableOrRevocation(context)
                return
            }
            val componentName = ComponentName(
                context,
                EventListenerJob::class.java
            )
            with(context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler) {
                schedule(
                    JobInfo.Builder(jobId, componentName)
                        .addTriggerContentUri(
                            TriggerContentUri(
                                CalendarContract.CONTENT_URI,
                                TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS
                            )
                        )
                        .build()
                )
            }
        }

        fun remove(context: Context) {
            val js = context.getSystemService(JobScheduler::class.java)
            js?.cancel(jobId)
        }
    }
}