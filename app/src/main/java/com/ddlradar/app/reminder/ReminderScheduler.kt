package com.ddlradar.app.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.ddlradar.app.MainActivity
import com.ddlradar.app.data.db.DdlTaskDao
import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.db.ReminderAlarmDao
import com.ddlradar.app.data.db.ReminderAlarmEntity
import com.ddlradar.app.data.model.TaskStatus
import com.ddlradar.app.data.prefs.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface AlarmScheduleOutcome {
    data object Exact : AlarmScheduleOutcome
    data object InexactFallback : AlarmScheduleOutcome
    data object Expired : AlarmScheduleOutcome
    data class Failed(val reason: String) : AlarmScheduleOutcome
}

data class ScheduleSummary(
    val exact: Int = 0,
    val fallback: Int = 0,
    val expired: Int = 0,
    val failed: Int = 0
) {
    internal fun add(outcome: AlarmScheduleOutcome) = when (outcome) {
        AlarmScheduleOutcome.Exact -> copy(exact = exact + 1)
        AlarmScheduleOutcome.InexactFallback -> copy(fallback = fallback + 1)
        AlarmScheduleOutcome.Expired -> copy(expired = expired + 1)
        is AlarmScheduleOutcome.Failed -> copy(failed = failed + 1)
    }

    internal operator fun plus(other: ScheduleSummary) = ScheduleSummary(
        exact + other.exact, fallback + other.fallback, expired + other.expired, failed + other.failed
    )
}

internal enum class AlarmStrategy { EXACT, INEXACT, SKIP_EXPIRED }

internal fun snoozeDelayMillis(snoozeMinutes: Int): Long {
    require(snoozeMinutes > 0) { "Snooze minutes must be positive" }
    return snoozeMinutes * 60_000L
}

internal fun decideAlarmStrategy(triggerAtMillis: Long, nowMillis: Long, canScheduleExact: Boolean): AlarmStrategy = when {
    triggerAtMillis <= nowMillis -> AlarmStrategy.SKIP_EXPIRED
    canScheduleExact -> AlarmStrategy.EXACT
    else -> AlarmStrategy.INEXACT
}

internal fun executeAlarmSchedule(
    triggerAtMillis: Long,
    nowMillis: Long,
    canScheduleExact: () -> Boolean,
    scheduleExact: () -> Unit,
    scheduleInexact: () -> Unit,
    onWarning: (String, RuntimeException?) -> Unit
): AlarmScheduleOutcome {
    if (triggerAtMillis <= nowMillis) return AlarmScheduleOutcome.Expired
    return try {
        val exactAvailable = try {
            canScheduleExact()
        } catch (error: SecurityException) {
            onWarning("exact_permission_check_denied", error)
            false
        }
        if (decideAlarmStrategy(triggerAtMillis, nowMillis, exactAvailable) == AlarmStrategy.EXACT) {
            try {
                scheduleExact()
                return AlarmScheduleOutcome.Exact
            } catch (error: SecurityException) {
                onWarning("exact_denied_fallback", error)
            } catch (error: RuntimeException) {
                onWarning("exact_failed_fallback", error)
            }
        } else {
            onWarning("exact_unavailable_fallback", null)
        }
        scheduleInexact()
        AlarmScheduleOutcome.InexactFallback
    } catch (error: RuntimeException) {
        onWarning("schedule_failed", error)
        AlarmScheduleOutcome.Failed(error.toString())
    }
}

class ReminderScheduler(
    private val context: Context,
    private val alarmDao: ReminderAlarmDao,
    private val taskDao: DdlTaskDao,
    private val settingsRepository: SettingsRepository,
    private val notificationHelper: NotificationHelper
) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val mutableScheduleSummary = MutableStateFlow(ScheduleSummary())
    val scheduleSummary: StateFlow<ScheduleSummary> = mutableScheduleSummary.asStateFlow()
    val lastScheduleSummary: ScheduleSummary get() = mutableScheduleSummary.value

    suspend fun syncAlarmsForTask(task: DdlTaskEntity) {
        mutableScheduleSummary.value = syncTask(task)
    }

    private suspend fun syncTask(task: DdlTaskEntity): ScheduleSummary {
        cancelAlarmsForTask(task.id)
        if (task.status != TaskStatus.PENDING && task.status != TaskStatus.NEEDS_REVIEW) return ScheduleSummary()
        val now = System.currentTimeMillis()
        if (task.deadlineEpochMillis <= now) {
            Log.w(TAG, "alarm_schedule outcome=expired taskId=${task.id} deadline=${task.deadlineEpochMillis}")
            return ScheduleSummary(expired = 1)
        }
        val settings = settingsRepository.getSettingsSnapshot().reminderSettings
        val alarms = settings.defaultOffsetsMinutes.map { offset ->
            val trigger = task.deadlineEpochMillis - offset * 60_000L
            ReminderAlarmEntity(
                taskId = task.id,
                triggerAtMillis = trigger,
                offsetMinutes = offset,
                isStrongAlarm = settings.globalStrongReminderEnabled && task.strongReminderEnabled &&
                    offset <= settings.strongReminderThresholdMinutes
            )
        }.filter { it.triggerAtMillis > now + 10_000L }.ifEmpty {
            val trigger = minOf(task.deadlineEpochMillis - 60_000L, now + 60_000L).coerceAtLeast(now + 15_000L)
            if (trigger < task.deadlineEpochMillis) listOf(
                ReminderAlarmEntity(
                    taskId = task.id,
                    triggerAtMillis = trigger,
                    offsetMinutes = ((task.deadlineEpochMillis - trigger) / 60_000L).toInt().coerceAtLeast(1),
                    isStrongAlarm = settings.globalStrongReminderEnabled && task.strongReminderEnabled
                )
            ) else emptyList()
        }.ifEmpty {
            Log.w(TAG, "alarm_schedule outcome=expired taskId=${task.id} reason=no_future_trigger")
            return ScheduleSummary(expired = 1)
        }
        val ids = alarmDao.insertAll(alarms)
        var summary = ScheduleSummary()
        alarms.zip(ids).forEach { (alarm, id) -> summary = summary.add(scheduleOsAlarm(alarm.copy(id = id))) }
        return summary
    }

    suspend fun scheduleSnooze(taskId: Long, snoozeMinutes: Int = 15) {
        val delayMillis = snoozeDelayMillis(snoozeMinutes)
        mutableScheduleSummary.value = ScheduleSummary()
        val task = taskDao.getById(taskId) ?: return
        val alarm = ReminderAlarmEntity(
            taskId = task.id,
            triggerAtMillis = System.currentTimeMillis() + delayMillis,
            offsetMinutes = snoozeMinutes,
            isStrongAlarm = task.strongReminderEnabled,
            isFired = false
        )
        val id = alarmDao.insert(alarm)
        val outcome = scheduleOsAlarm(alarm.copy(id = id))
        mutableScheduleSummary.value = ScheduleSummary().add(outcome)
        if (outcome !is AlarmScheduleOutcome.Failed) notificationHelper.cancelTaskNotifications(taskId)
    }

    suspend fun cancelAlarmsForTask(taskId: Long) {
        alarmDao.getByTaskId(taskId).forEach { alarmManager.cancel(buildAlarmPendingIntent(it)) }
        alarmDao.deleteByTaskId(taskId)
        notificationHelper.cancelTaskNotifications(taskId)
    }

    suspend fun rescheduleAllActiveAlarms() {
        val pending = alarmDao.getAllUnfiredAfter(System.currentTimeMillis())
        if (pending.isNotEmpty()) {
            mutableScheduleSummary.value = scheduleAll(pending)
            return
        }
        rebuildAllActiveTaskAlarms()
    }

    suspend fun rebuildAllActiveTaskAlarms(): Int {
        val activeTasks = taskDao.getActiveSync()
        var summary = ScheduleSummary()
        activeTasks.forEach { summary += syncTask(it) }
        mutableScheduleSummary.value = summary
        return activeTasks.size
    }

    private fun scheduleAll(alarms: List<ReminderAlarmEntity>): ScheduleSummary =
        alarms.fold(ScheduleSummary()) { summary, alarm -> summary.add(scheduleOsAlarm(alarm)) }

    private fun scheduleOsAlarm(alarm: ReminderAlarmEntity): AlarmScheduleOutcome {
        val outcome = executeAlarmSchedule(
            triggerAtMillis = alarm.triggerAtMillis,
            nowMillis = System.currentTimeMillis(),
            canScheduleExact = {
                Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
            },
            scheduleExact = {
                val pendingIntent = buildAlarmPendingIntent(alarm)
                if (alarm.isStrongAlarm) {
                    val showIntent = PendingIntent.getActivity(
                        context, alarm.id.toInt(), Intent(context, MainActivity::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(alarm.triggerAtMillis, showIntent), pendingIntent)
                } else {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarm.triggerAtMillis, pendingIntent)
                }
            },
            scheduleInexact = {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarm.triggerAtMillis, buildAlarmPendingIntent(alarm))
            },
            onWarning = { event, error ->
                Log.w(TAG, "alarm_schedule event=$event id=${alarm.id} taskId=${alarm.taskId}", error)
            }
        )
        val message = "alarm_schedule outcome=$outcome id=${alarm.id} taskId=${alarm.taskId} triggerAt=${alarm.triggerAtMillis}"
        if (outcome is AlarmScheduleOutcome.Failed) Log.e(TAG, message) else Log.i(TAG, message)
        return outcome
    }

    private fun buildAlarmPendingIntent(alarm: ReminderAlarmEntity): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ReminderAlarmReceiver.ACTION_TRIGGER_ALARM
            putExtra(NotificationHelper.EXTRA_TASK_ID, alarm.taskId)
            putExtra(NotificationHelper.EXTRA_ALARM_ID, alarm.id)
            putExtra(NotificationHelper.EXTRA_IS_STRONG, alarm.isStrongAlarm)
        }
        return PendingIntent.getBroadcast(
            context, alarm.id.toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private companion object { const val TAG = "ReminderScheduler" }
}
