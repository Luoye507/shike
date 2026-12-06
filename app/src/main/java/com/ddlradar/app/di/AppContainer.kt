package com.ddlradar.app.di

import android.content.Context
import com.ddlradar.app.data.db.DdlDatabase
import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.prefs.SettingsRepository
import com.ddlradar.app.data.repository.PlatformRepository
import com.ddlradar.app.data.repository.TaskRepository
import com.ddlradar.app.data.repository.TaskSideEffects
import com.ddlradar.app.parser.AiParserClient
import com.ddlradar.app.parser.HybridExtractionPipeline
import com.ddlradar.app.parser.OpenAiCompatibleClient
import com.ddlradar.app.reminder.NotificationHelper
import com.ddlradar.app.reminder.ReminderScheduler
import com.ddlradar.app.update.AppUpdateManager
import com.ddlradar.app.widget.WidgetRefresher

class AppContainer(private val appContext: Context) {

    val database: DdlDatabase = DdlDatabase.create(appContext)
    val settingsRepository: SettingsRepository = SettingsRepository(appContext)
    val platformRepository: PlatformRepository = PlatformRepository(database.platformDao())
    val taskRepository: TaskRepository = TaskRepository(
        taskDao = database.ddlTaskDao(),
        alarmDao = database.reminderAlarmDao(),
        logDao = database.rawNotificationLogDao()
    )

    val aiParserClient: AiParserClient = OpenAiCompatibleClient()
    val extractionPipeline: HybridExtractionPipeline = HybridExtractionPipeline(aiParserClient)
    val appUpdateManager: AppUpdateManager = AppUpdateManager()

    val notificationHelper: NotificationHelper = NotificationHelper(appContext)
    val reminderScheduler: ReminderScheduler = ReminderScheduler(
        context = appContext,
        alarmDao = database.reminderAlarmDao(),
        taskDao = database.ddlTaskDao(),
        settingsRepository = settingsRepository,
        notificationHelper = notificationHelper
    )

    init {
        taskRepository.attachSideEffects(object : TaskSideEffects {
            override suspend fun syncAlarmsForTask(task: DdlTaskEntity) {
                reminderScheduler.syncAlarmsForTask(task)
            }

            override suspend fun cancelAlarmsForTask(taskId: Long) {
                reminderScheduler.cancelAlarmsForTask(taskId)
            }

            override suspend fun refreshWidgets() {
                WidgetRefresher.refreshAll(appContext)
            }
        })
    }
}
