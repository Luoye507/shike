package com.ddlradar.app.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ddlradar.app.DdlRadarApplication
import com.ddlradar.app.widget.WidgetRefresher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_TIMEZONE_CHANGED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        val app = context.applicationContext as? DdlRadarApplication ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.container.reminderScheduler.rescheduleAllActiveAlarms()
                runCatching {
                    val settings = app.container.settingsRepository.getSettingsSnapshot()
                    DailyDigestScheduler.apply(context, settings.dailyDigestEnabled, settings.dailyDigestHour)
                }
                WidgetRefresher.refreshAll(context)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
