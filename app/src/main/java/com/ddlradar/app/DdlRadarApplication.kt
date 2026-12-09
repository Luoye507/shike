package com.ddlradar.app

import android.app.Application
import com.ddlradar.app.di.AppContainer
import com.ddlradar.app.reminder.DailyDigestScheduler
import com.ddlradar.app.widget.WidgetRefresher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class DdlRadarApplication : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notificationHelper.ensureChannelsCreated()
        WidgetRefresher.schedulePeriodicRefresh(this)
        appScope.launch {
            container.settingsRepository.clearLegacyAiSettings()
            container.platformRepository.ensureSeeded()
            container.reminderScheduler.rescheduleAllActiveAlarms()
            runCatching {
                val settings = container.settingsRepository.getSettingsSnapshot()
                DailyDigestScheduler.apply(
                    this@DdlRadarApplication,
                    settings.dailyDigestEnabled,
                    settings.dailyDigestHour
                )
            }
        }
    }
}
