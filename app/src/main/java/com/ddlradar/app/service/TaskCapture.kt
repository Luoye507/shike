package com.ddlradar.app.service

import com.ddlradar.app.data.db.RawNotificationLogEntity
import com.ddlradar.app.data.model.LogDecision
import com.ddlradar.app.data.model.PlatformType
import com.ddlradar.app.data.prefs.SettingsRepository
import com.ddlradar.app.data.repository.PlatformRepository
import com.ddlradar.app.data.repository.TaskRepository
import com.ddlradar.app.parser.ExtractionOutcome
import com.ddlradar.app.parser.HashingUtils
import com.ddlradar.app.parser.HybridExtractionPipeline
import com.ddlradar.app.parser.IncomingMessage
import com.ddlradar.app.parser.ParsedTaskCandidate
import com.ddlradar.app.reminder.NotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class TaskCapture(
    private val platforms: PlatformRepository,
    private val settings: SettingsRepository,
    private val tasks: TaskRepository,
    private val parser: HybridExtractionPipeline,
    private val notifications: NotificationHelper
) {
    suspend fun preview(message: IncomingMessage) = withContext(Dispatchers.Default) {
        parser.extract(message, platforms.getAll(), settings.getSettingsSnapshot())
    }

    suspend fun save(candidates: List<ParsedTaskCandidate>, logId: Long? = null): CaptureResult {
        val result = CaptureResult(tasks.saveCaptured(candidates))
        if (logId != null) tasks.updateRawLogDecision(logId, result.decision, result.summary, result.firstId)
        return result
    }

    suspend fun receive(input: IncomingMessage): String = withContext(Dispatchers.IO) {
        val all = platforms.getAll()
        val source = all.firstOrNull {
            it.type == PlatformType.NATIVE_APP && it.isEnabled && it.listenNotifications &&
                it.packageName.equals(input.packageName, ignoreCase = true)
        } ?: return@withContext "该应用未开启监听"
        val hash = HashingUtils.sha256("${input.packageName}|${input.title.trim()}|${input.content.trim()}")
        if (tasks.isRecentRawDuplicate(hash)) return@withContext "近期已收到相同通知"

        val config = settings.getSettingsSnapshot()
        val outcome = parser.extract(input.copy(appLabel = source.name), all, config)
        val result = when (outcome) {
            is ExtractionOutcome.Success -> save(outcome.candidates)
            is ExtractionOutcome.Failed -> outcome.fallbackCandidates.takeIf { it.isNotEmpty() }?.let { save(it) }
            is ExtractionOutcome.RejectedByNoise -> null
        }
        val note = when (outcome) {
            is ExtractionOutcome.Success -> checkNotNull(result).summary
            is ExtractionOutcome.Failed -> outcome.reason
            is ExtractionOutcome.RejectedByNoise -> outcome.reason
        }
        tasks.insertRawLog(RawNotificationLogEntity(
            packageName = input.packageName, appLabel = source.name, title = input.title,
            content = input.content, postedAtMillis = input.postedAtMillis, contentHash = hash,
            decision = result?.decision ?: LogDecision.REJECTED_NOISE, rejectReason = note,
            linkedTaskId = result?.firstId, notificationKey = input.notificationKey
        ))
        if (config.reminderSettings.notifyOnAutoCapture && result != null) {
            for ((id, decision) in result.changes.take(3)) {
                val task = tasks.getTaskById(id) ?: continue
                notifications.showAutoCapturedNotification(task, decision == LogDecision.UPDATED)
            }
        }
        note
    }
}

class CaptureResult(rows: List<Pair<Long, LogDecision>>) {
    val changes = rows.filter { it.second != LogDecision.DUPLICATE }.distinctBy { it.first }
    val firstId = (changes.firstOrNull() ?: rows.first()).first
    val decision = when {
        changes.any { it.second == LogDecision.CREATED } -> LogDecision.CREATED
        changes.isNotEmpty() -> LogDecision.UPDATED
        else -> LogDecision.DUPLICATE
    }
    val summary = if (changes.isEmpty()) "任务已存在" else "已保存 ${changes.size} 项任务"
}
