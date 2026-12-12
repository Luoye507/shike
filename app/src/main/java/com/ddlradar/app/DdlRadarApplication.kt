package com.ddlradar.app

import android.app.Application
import android.util.Log
import com.ddlradar.app.data.prefs.CryptoKeystoreException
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
            try {
                container.settingsRepository.clearLegacyAiSettings()
            } catch (error: CryptoKeystoreException) {
                Log.w("Shike", "Legacy key cleanup failed, will retry on next launch", error)
            }
        }
        appScope.launch {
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
