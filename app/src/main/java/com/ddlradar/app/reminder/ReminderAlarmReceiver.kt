package com.ddlradar.app.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ddlradar.app.DdlRadarApplication
import com.ddlradar.app.data.model.TaskStatus
import com.ddlradar.app.service.SourceJumpRouter
import com.ddlradar.app.ui.common.CountdownFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderAlarmReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_TRIGGER_ALARM = "com.ddlradar.app.ACTION_TRIGGER_ALARM"
        const val ACTION_MARK_DONE = "com.ddlradar.app.ACTION_MARK_DONE"
        const val ACTION_SNOOZE_15M = "com.ddlradar.app.ACTION_SNOOZE_15M"
        const val ACTION_JUMP_SOURCE = "com.ddlradar.app.ACTION_JUMP_SOURCE"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? DdlRadarApplication ?: return
        val container = app.container
        val taskId = intent.getLongExtra(NotificationHelper.EXTRA_TASK_ID, -1L)
        if (taskId <= 0L) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_TRIGGER_ALARM -> {
                        val alarmId = intent.getLongExtra(NotificationHelper.EXTRA_ALARM_ID, -1L)
                        val isStrong = intent.getBooleanExtra(NotificationHelper.EXTRA_IS_STRONG, false)
                        if (alarmId > 0L) {
                            container.database.reminderAlarmDao().markFired(alarmId)
                        }
                        val task = container.taskRepository.getTaskById(taskId) ?: return@launch
                        if (task.status != TaskStatus.PENDING && task.status != TaskStatus.NEEDS_REVIEW) {
                            return@launch
                        }
                        val remainingText = CountdownFormatter.formatRemainingShort(task.deadlineEpochMillis)
                        if (isStrong && task.strongReminderEnabled) {
                            container.notificationHelper.showUrgentFullScreenReminder(task, remainingText)
                        } else {
                            container.notificationHelper.showStandardReminder(task, remainingText)
                        }
                    }

                    ACTION_MARK_DONE -> {
                        container.taskRepository.markCompleted(taskId)
                    }

                    ACTION_SNOOZE_15M -> {
                        container.reminderScheduler.scheduleSnooze(taskId, 15)
                    }

                    ACTION_JUMP_SOURCE -> {
                        val task = container.taskRepository.getTaskById(taskId) ?: return@launch
                        val platform = task.platformId?.let { container.platformRepository.getById(it) }
                        container.notificationHelper.cancelTaskNotifications(taskId)
                        CoroutineScope(Dispatchers.Main).launch {
                            SourceJumpRouter.jumpToTask(context, task, platform, showToast = true)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
