package com.ddlradar.app.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.ddlradar.app.MainActivity
import com.ddlradar.app.data.db.DdlTaskDao
import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.db.ReminderAlarmDao
import com.ddlradar.app.data.db.ReminderAlarmEntity
import com.ddlradar.app.data.model.TaskStatus
import com.ddlradar.app.data.prefs.SettingsRepository

class ReminderScheduler(
    private val context: Context,
    private val alarmDao: ReminderAlarmDao,
    private val taskDao: DdlTaskDao,
    private val settingsRepository: SettingsRepository,
    private val notificationHelper: NotificationHelper
) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    suspend fun syncAlarmsForTask(task: DdlTaskEntity) {
        cancelAlarmsForTask(task.id)
        if (task.status != TaskStatus.PENDING && task.status != TaskStatus.NEEDS_REVIEW) return

        val now = System.currentTimeMillis()
        if (task.deadlineEpochMillis <= now) return

        val settings = settingsRepository.getSettingsSnapshot().reminderSettings
        val alarmsToInsert = settings.defaultOffsetsMinutes
            .map { offsetMin ->
                val triggerAt = task.deadlineEpochMillis - offsetMin * 60_000L
                val isStrong = settings.globalStrongReminderEnabled &&
                    task.strongReminderEnabled &&
                    offsetMin <= settings.strongReminderThresholdMinutes
                ReminderAlarmEntity(
                    taskId = task.id,
                    triggerAtMillis = triggerAt,
                    offsetMinutes = offsetMin,
                    isStrongAlarm = isStrong,
                    isFired = false
                )
            }
            .filter { it.triggerAtMillis > now + 10_000L }

        if (alarmsToInsert.isEmpty()) {
            // If deadline is imminent (<30m), schedule a near-immediate reminder in 60s
            val immediateTrigger = minOf(task.deadlineEpochMillis - 60_000L, now + 60_000L)
                .coerceAtLeast(now + 15_000L)
            if (immediateTrigger < task.deadlineEpochMillis) {
                val alarm = ReminderAlarmEntity(
                    taskId = task.id,
                    triggerAtMillis = immediateTrigger,
                    offsetMinutes = ((task.deadlineEpochMillis - immediateTrigger) / 60_000L).toInt().coerceAtLeast(1),
                    isStrongAlarm = settings.globalStrongReminderEnabled && task.strongReminderEnabled,
                    isFired = false
                )
                val id = alarmDao.insert(alarm)
                scheduleOsAlarm(alarm.copy(id = id))
            }
            return
        }

        val ids = alarmDao.insertAll(alarmsToInsert)
        alarmsToInsert.zip(ids).forEach { (alarm, id) ->
            scheduleOsAlarm(alarm.copy(id = id))
        }
    }

    suspend fun scheduleSnooze(taskId: Long, snoozeMinutes: Int = 15) {
        val task = taskDao.getById(taskId) ?: return
        val triggerAt = System.currentTimeMillis() + snoozeMinutes * 60_000L
        val alarm = ReminderAlarmEntity(
            taskId = task.id,
            triggerAtMillis = triggerAt,
            offsetMinutes = snoozeMinutes,
            isStrongAlarm = task.strongReminderEnabled,
            isFired = false
        )
        val id = alarmDao.insert(alarm)
        scheduleOsAlarm(alarm.copy(id = id))
        notificationHelper.cancelTaskNotifications(taskId)
    }

    suspend fun cancelAlarmsForTask(taskId: Long) {
        val existing = alarmDao.getByTaskId(taskId)
        existing.forEach { alarm ->
            alarmManager.cancel(buildAlarmPendingIntent(alarm))
        }
        alarmDao.deleteByTaskId(taskId)
        notificationHelper.cancelTaskNotifications(taskId)
    }

    suspend fun rescheduleAllActiveAlarms() {
        val now = System.currentTimeMillis()
        val pendingAlarms = alarmDao.getAllUnfiredAfter(now)
        if (pendingAlarms.isNotEmpty()) {
            pendingAlarms.forEach { scheduleOsAlarm(it) }
            return
        }
        // Fallback rebuild from active tasks if alarm table was empty
        taskDao.getActiveSync().forEach { task ->
            syncAlarmsForTask(task)
        }
    }

    /**
     * Force-recalculate and reschedule alarms for all active tasks after reminder settings change.
     */
    suspend fun rebuildAllActiveTaskAlarms(): Int {
        val activeTasks = taskDao.getActiveSync()
        activeTasks.forEach { task ->
            syncAlarmsForTask(task)
        }
        return activeTasks.size
    }

    private fun scheduleOsAlarm(alarm: ReminderAlarmEntity) {
        val pendingIntent = buildAlarmPendingIntent(alarm)
        val canExact = PermissionHelper.canScheduleExactAlarms(context)

        runCatching {
            when {
                alarm.isStrongAlarm && canExact -> {
                    val showIntent = PendingIntent.getActivity(
                        context,
                        alarm.id.toInt(),
                        Intent(context, MainActivity::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    val info = AlarmManager.AlarmClockInfo(alarm.triggerAtMillis, showIntent)
                    alarmManager.setAlarmClock(info, pendingIntent)
                }
                canExact -> {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        alarm.triggerAtMillis,
                        pendingIntent
                    )
                }
                else -> {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        alarm.triggerAtMillis,
                        pendingIntent
                    )
                }
            }
        }
    }

    private fun buildAlarmPendingIntent(alarm: ReminderAlarmEntity): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ReminderAlarmReceiver.ACTION_TRIGGER_ALARM
            putExtra(NotificationHelper.EXTRA_TASK_ID, alarm.taskId)
            putExtra(NotificationHelper.EXTRA_ALARM_ID, alarm.id)
            putExtra(NotificationHelper.EXTRA_IS_STRONG, alarm.isStrongAlarm)
        }
        return PendingIntent.getBroadcast(
            context,
            alarm.id.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
