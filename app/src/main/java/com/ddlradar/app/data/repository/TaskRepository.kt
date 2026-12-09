package com.ddlradar.app.data.repository

import com.ddlradar.app.data.db.DdlTaskDao
import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.db.RawNotificationLogDao
import com.ddlradar.app.data.db.RawNotificationLogEntity
import com.ddlradar.app.data.db.ReminderAlarmDao
import com.ddlradar.app.data.db.ReminderAlarmEntity
import com.ddlradar.app.data.model.LogDecision
import com.ddlradar.app.data.model.TaskStatus
import kotlinx.coroutines.flow.Flow

interface TaskSideEffects {
    suspend fun syncAlarmsForTask(task: DdlTaskEntity)
    suspend fun cancelAlarmsForTask(taskId: Long)
    suspend fun refreshWidgets()
}

class TaskRepository(
    private val taskDao: DdlTaskDao,
    private val alarmDao: ReminderAlarmDao,
    private val logDao: RawNotificationLogDao
) {
    @Volatile
    private var sideEffects: TaskSideEffects? = null

    fun attachSideEffects(effects: TaskSideEffects) {
        this.sideEffects = effects
    }

    fun observeAllTasks(): Flow<List<DdlTaskEntity>> = taskDao.observeAll()

    fun observeActiveTasks(): Flow<List<DdlTaskEntity>> = taskDao.observeActive()

    fun observeTaskById(id: Long): Flow<DdlTaskEntity?> = taskDao.observeById(id)

    fun observeAlarmsForTask(taskId: Long): Flow<List<ReminderAlarmEntity>> = alarmDao.observeByTaskId(taskId)

    fun observeRecentLogs(limit: Int = 120): Flow<List<RawNotificationLogEntity>> = logDao.observeRecent(limit)

    suspend fun getTaskById(id: Long): DdlTaskEntity? = taskDao.getById(id)

    suspend fun getAllTasksSync(): List<DdlTaskEntity> = taskDao.getAllSync()

    suspend fun getActiveTasksSync(): List<DdlTaskEntity> = taskDao.getActiveSync()

    suspend fun saveTask(task: DdlTaskEntity): Long {
        val now = System.currentTimeMillis()
        val id = if (task.id == 0L) {
            taskDao.insert(task.copy(createdAt = now, updatedAt = now))
        } else {
            taskDao.update(task.copy(updatedAt = now))
            task.id
        }
        val persisted = taskDao.getById(id) ?: task.copy(id = id, updatedAt = now)
        if (persisted.status == TaskStatus.PENDING || persisted.status == TaskStatus.NEEDS_REVIEW) {
            sideEffects?.syncAlarmsForTask(persisted)
        } else {
            sideEffects?.cancelAlarmsForTask(persisted.id)
        }
        sideEffects?.refreshWidgets()
        return id
    }

    suspend fun upsertCapturedTask(
        candidate: DdlTaskEntity,
        isExtensionUpdate: Boolean
    ): Pair<Long, LogDecision> {
        val existing = candidate.dedupFingerprint
            .takeIf { it.isNotBlank() }
            ?.let { taskDao.findByDedupFingerprint(it) }

        if (existing != null) {
            val shouldUpdate = isExtensionUpdate ||
                candidate.deadlineEpochMillis != existing.deadlineEpochMillis ||
                (candidate.submissionRequirement.length > existing.submissionRequirement.length) ||
                (candidate.sourceUrl.isNotBlank() && existing.sourceUrl.isBlank()) ||
                (candidate.sourceChatName.isNotBlank() && existing.sourceChatName != candidate.sourceChatName) ||
                (candidate.sourceNotificationKey.isNotBlank() && existing.sourceNotificationKey != candidate.sourceNotificationKey)

            if (!shouldUpdate) {
                return existing.id to LogDecision.DUPLICATE
            }
            val merged = existing.copy(
                deadlineEpochMillis = if (candidate.isDeadlineConfirmed) candidate.deadlineEpochMillis else existing.deadlineEpochMillis,
                isDeadlineConfirmed = existing.isDeadlineConfirmed || candidate.isDeadlineConfirmed,
                locationOrPlatform = candidate.locationOrPlatform.ifBlank { existing.locationOrPlatform },
                submissionRequirement = candidate.submissionRequirement.ifBlank { existing.submissionRequirement },
                sourceUrl = candidate.sourceUrl.ifBlank { existing.sourceUrl },
                sourceChatName = candidate.sourceChatName.ifBlank { existing.sourceChatName },
                sourceNotificationKey = candidate.sourceNotificationKey.ifBlank { existing.sourceNotificationKey },
                rawMessage = if (candidate.rawMessage.length > existing.rawMessage.length) candidate.rawMessage else existing.rawMessage,
                updatedAt = System.currentTimeMillis()
            )
            saveTask(merged)
            return merged.id to LogDecision.UPDATED
        }

        if (isExtensionUpdate && candidate.courseName.isNotBlank()) {
            val sameCourse = taskDao.findActiveByCourse(candidate.courseName).firstOrNull()
            if (sameCourse != null && candidate.isDeadlineConfirmed) {
                val extended = sameCourse.copy(
                    deadlineEpochMillis = candidate.deadlineEpochMillis,
                    isDeadlineConfirmed = true,
                    sourceChatName = candidate.sourceChatName.ifBlank { sameCourse.sourceChatName },
                    rawMessage = "${sameCourse.rawMessage}\n[延期更新] ${candidate.rawMessage}".trim(),
                    updatedAt = System.currentTimeMillis()
                )
                saveTask(extended)
                return extended.id to LogDecision.UPDATED
            }
        }

        val newId = saveTask(candidate)
        return newId to LogDecision.CREATED
    }

    suspend fun markCompleted(taskId: Long) {
        taskDao.updateStatus(taskId, TaskStatus.COMPLETED, System.currentTimeMillis())
        sideEffects?.cancelAlarmsForTask(taskId)
        sideEffects?.refreshWidgets()
    }

    suspend fun reopenTask(taskId: Long) {
        val existing = taskDao.getById(taskId) ?: return
        val updated = existing.copy(status = TaskStatus.PENDING, updatedAt = System.currentTimeMillis())
        taskDao.update(updated)
        sideEffects?.syncAlarmsForTask(updated)
        sideEffects?.refreshWidgets()
    }

    suspend fun confirmReviewTask(taskId: Long) {
        val existing = taskDao.getById(taskId) ?: return
        val updated = existing.copy(
            status = TaskStatus.PENDING,
            isDeadlineConfirmed = true,
            updatedAt = System.currentTimeMillis()
        )
        taskDao.update(updated)
        sideEffects?.syncAlarmsForTask(updated)
        sideEffects?.refreshWidgets()
    }

    suspend fun dismissTask(taskId: Long) {
        taskDao.updateStatus(taskId, TaskStatus.DISMISSED, System.currentTimeMillis())
        sideEffects?.cancelAlarmsForTask(taskId)
        sideEffects?.refreshWidgets()
    }

    suspend fun deleteTask(taskId: Long) {
        sideEffects?.cancelAlarmsForTask(taskId)
        taskDao.deleteById(taskId)
        sideEffects?.refreshWidgets()
    }

    suspend fun clearCompletedTasks(): Int {
        val count = taskDao.deleteCompleted()
        if (count > 0) sideEffects?.refreshWidgets()
        return count
    }

    suspend fun completeOverdueTasks(nowMillis: Long = System.currentTimeMillis()): Int {
        val overdueIds = taskDao.getOverdueActiveIds(nowMillis)
        overdueIds.forEach { id ->
            taskDao.updateStatus(id, TaskStatus.COMPLETED, nowMillis)
            sideEffects?.cancelAlarmsForTask(id)
        }
        if (overdueIds.isNotEmpty()) sideEffects?.refreshWidgets()
        return overdueIds.size
    }

    suspend fun isRecentRawDuplicate(contentHash: String, windowMillis: Long = 10 * 60 * 1000L): Boolean {
        return logDao.existsRecentHash(contentHash, System.currentTimeMillis() - windowMillis)
    }

    suspend fun insertRawLog(log: RawNotificationLogEntity): Long {
        val id = logDao.insert(log)
        logDao.pruneOldLogs(150)
        return id
    }

    suspend fun updateRawLogDecision(
        logId: Long,
        decision: LogDecision,
        rejectReason: String = "",
        linkedTaskId: Long? = null
    ) {
        logDao.updateDecision(logId, decision, rejectReason, linkedTaskId)
    }

    suspend fun getRawLogById(logId: Long): RawNotificationLogEntity? = logDao.getById(logId)

    suspend fun clearRawLogs() {
        logDao.clearAll()
    }
}
