package com.ddlradar.app.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ddlradar.app.DdlRadarApplication
import java.util.concurrent.TimeUnit

object WidgetRefresher {
    suspend fun refreshAll(context: Context) {
        runCatching { DdlListGlanceWidget().updateAll(context) }
        runCatching { DdlCompactGlanceWidget().updateAll(context) }
    }

    fun schedulePeriodicRefresh(context: Context) {
        val request = PeriodicWorkRequestBuilder<WidgetUpdateWorker>(
            15, TimeUnit.MINUTES
        ).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "ddl_radar_widget_refresh",
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}

class WidgetUpdateWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? DdlRadarApplication
        if (app != null) {
            runCatching { app.container.reminderScheduler.rescheduleAllActiveAlarms() }
        }
        WidgetRefresher.refreshAll(applicationContext)
        return Result.success()
    }
}
