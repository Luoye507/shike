package com.ddlradar.app.data.repository

import com.ddlradar.app.data.db.DdlTaskDao
import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.db.RawNotificationLogDao
import com.ddlradar.app.data.db.RawNotificationLogEntity
import com.ddlradar.app.data.db.ReminderAlarmDao
import com.ddlradar.app.data.db.ReminderAlarmEntity
import com.ddlradar.app.data.model.LogDecision
import com.ddlradar.app.data.model.TaskStatus
import com.ddlradar.app.parser.ParsedTaskCandidate
import com.ddlradar.app.parser.withCaptureFingerprint
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

interface TaskSideEffects {
    suspend fun syncAlarmsForTask(task: DdlTaskEntity)
    suspend fun cancelAlarmsForTask(taskId: Long)
    suspend fun refreshWidgets()
}

class TaskRepository(
    private val taskDao: DdlTaskDao,
    private val alarmDao: ReminderAlarmDao,
    private val logDao: RawNotificationLogDao,
    private val sideEffects: TaskSideEffects,
    private val transaction: suspend (suspend () -> Unit) -> Unit
) {
    private val writes = Mutex()

    fun observeAllTasks(): Flow<List<DdlTaskEntity>> = taskDao.observeAll()

    fun observeActiveTasks(): Flow<List<DdlTaskEntity>> = taskDao.observeActive()

    fun observeAlarmsForTask(taskId: Long): Flow<List<ReminderAlarmEntity>> = alarmDao.observeByTaskId(taskId)

    fun observeRecentLogs(limit: Int = 120): Flow<List<RawNotificationLogEntity>> = logDao.observeRecent(limit)

    suspend fun getTaskById(id: Long): DdlTaskEntity? = taskDao.getById(id)

    suspend fun getAllTasksSync(): List<DdlTaskEntity> = taskDao.getAllSync()

    suspend fun getActiveTasksSync(): List<DdlTaskEntity> = taskDao.getActiveSync()

    // Serialize the commit and reminder changes so an older edit cannot re-arm a completed task.
    private suspend fun mutate(block: suspend (MutableSet<Long>) -> Unit) = writes.withLock {
        val changed = linkedSetOf<Long>()
        transaction { block(changed) }
        if (changed.isNotEmpty()) withContext(NonCancellable) {
            for (id in changed) {
                val task = checkNotNull(taskDao.getById(id))
                if (task.status == TaskStatus.PENDING || task.status == TaskStatus.NEEDS_REVIEW) {
                    sideEffects.syncAlarmsForTask(task)
                } else {
                    sideEffects.cancelAlarmsForTask(id)
                }
            }
            sideEffects.refreshWidgets()
        }
    }

    private suspend fun persist(task: DdlTaskEntity): Long {
        require(task.title.isNotBlank()) { "请填写任务标题" }
        val now = System.currentTimeMillis()
        if (task.id == 0L) return taskDao.insert(task.copy(createdAt = now, updatedAt = now))
        taskDao.update(task.copy(updatedAt = now))
        return task.id
    }

    suspend fun saveEdit(original: DdlTaskEntity, draft: DdlTaskEntity) = mutate { changed ->
        require(draft.id == original.id)
        if (original.id != 0L) {
            check(taskDao.getById(original.id) == original) { "任务已更新，请重新打开后再编辑" }
        }
        changed += persist(draft)
    }

    suspend fun saveCaptured(candidates: List<ParsedTaskCandidate>): List<Pair<Long, LogDecision>> {
        require(candidates.isNotEmpty())
        val results = mutableListOf<Pair<Long, LogDecision>>()
        mutate { changed ->
            for (candidate in candidates) {
                val result = mergeCaptured(candidate.task, candidate.isExtensionUpdate)
                results += result
                if (result.second != LogDecision.DUPLICATE) changed += result.first
            }
        }
        return results
    }

    private suspend fun mergeCaptured(
        candidate: DdlTaskEntity,
        isExtensionUpdate: Boolean
    ): Pair<Long, LogDecision> {
        val existing = candidate.dedupFingerprint
            .takeIf { it.isNotBlank() }
            ?.let { taskDao.findByDedupFingerprint(it) }

        if (existing != null) {
            val shouldUpdate = isExtensionUpdate ||
                (candidate.isDeadlineConfirmed && (!existing.isDeadlineConfirmed ||
                    candidate.deadlineEpochMillis != existing.deadlineEpochMillis)) ||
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
                status = if (candidate.isDeadlineConfirmed && existing.status == TaskStatus.NEEDS_REVIEW)
                    TaskStatus.PENDING else existing.status,
                locationOrPlatform = candidate.locationOrPlatform.ifBlank { existing.locationOrPlatform },
                submissionRequirement = candidate.submissionRequirement.ifBlank { existing.submissionRequirement },
                sourceUrl = candidate.sourceUrl.ifBlank { existing.sourceUrl },
                sourceChatName = candidate.sourceChatName.ifBlank { existing.sourceChatName },
                sourceNotificationKey = candidate.sourceNotificationKey.ifBlank { existing.sourceNotificationKey },
                rawMessage = if (candidate.rawMessage.length > existing.rawMessage.length) candidate.rawMessage else existing.rawMessage,
                updatedAt = System.currentTimeMillis()
            )
            persist(merged)
            return merged.id to LogDecision.UPDATED
        }

        if (isExtensionUpdate && candidate.courseName.isNotBlank()) {
            val matches = taskDao.findActiveByCourse(candidate.courseName)
            val sameCourse = matches.singleOrNull { it.title == candidate.title } ?: matches.singleOrNull()
            if (sameCourse != null && candidate.isDeadlineConfirmed) {
                val extended = sameCourse.copy(
                    deadlineEpochMillis = candidate.deadlineEpochMillis,
                    isDeadlineConfirmed = true,
                    status = TaskStatus.PENDING,
                    sourceChatName = candidate.sourceChatName.ifBlank { sameCourse.sourceChatName },
                    rawMessage = "${sameCourse.rawMessage}\n[延期更新] ${candidate.rawMessage}".trim(),
                    updatedAt = System.currentTimeMillis()
                )
                persist(extended.withCaptureFingerprint())
                return extended.id to LogDecision.UPDATED
            }
        }

        val newId = persist(candidate)
        return newId to LogDecision.CREATED
    }

    suspend fun markCompleted(taskId: Long) = setStatus(taskId, TaskStatus.COMPLETED)

    suspend fun reopenTask(taskId: Long) = setStatus(taskId, TaskStatus.PENDING)

    suspend fun dismissTask(taskId: Long) = setStatus(taskId, TaskStatus.DISMISSED)

    private suspend fun setStatus(id: Long, status: TaskStatus) = mutate { changed ->
        val task = taskDao.getById(id) ?: return@mutate
        val next = if (status == TaskStatus.PENDING && !task.isDeadlineConfirmed) TaskStatus.NEEDS_REVIEW else status
        if (task.status != next) {
            taskDao.updateStatus(id, next, System.currentTimeMillis())
            changed += id
        }
    }

    suspend fun confirmReviewTasks(ids: List<Long>) = mutate { changed ->
        for (id in ids) {
            val task = taskDao.getById(id) ?: continue
            if (task.status != TaskStatus.NEEDS_REVIEW) continue
            persist(task.copy(status = TaskStatus.PENDING, isDeadlineConfirmed = true))
            changed += id
        }
    }

    suspend fun deleteTask(taskId: Long) = writes.withLock {
        withContext(NonCancellable) {
            sideEffects.cancelAlarmsForTask(taskId)
            taskDao.deleteById(taskId)
            sideEffects.refreshWidgets()
        }
    }

    suspend fun clearCompletedTasks(): Int = writes.withLock {
        val count = taskDao.deleteCompleted()
        if (count > 0) sideEffects.refreshWidgets()
        count
    }

    suspend fun completeOverdueTasks(nowMillis: Long = System.currentTimeMillis()): Int {
        var count = 0
        mutate { changed ->
            changed += taskDao.getOverdueActiveIds(nowMillis)
            for (id in changed) taskDao.updateStatus(id, TaskStatus.COMPLETED, nowMillis)
            count = changed.size
        }
        return count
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
