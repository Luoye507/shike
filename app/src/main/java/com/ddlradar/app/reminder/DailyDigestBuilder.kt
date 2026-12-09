package com.ddlradar.app.reminder

import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.model.TaskStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class DailyDigest(
    val title: String,
    val summary: String,
    val lines: List<String>,
    val todayCount: Int,
    val tomorrowCount: Int,
    val overdueCount: Int
)

/**
 * 纯本地、无副作用的「每日 DDL 早报」文案构建器。
 * 仅在今天 / 明天有截止，或存在 7 天内逾期未处理任务时才生成早报，避免无意义打扰。
 */
object DailyDigestBuilder {

    private const val MAX_LINES = 5
    private const val OVERDUE_LOOKBACK_MILLIS = 7L * 24 * 3_600_000L

    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA)

    fun build(
        tasks: List<DdlTaskEntity>,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DailyDigest? {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val tomorrow = today.plusDays(1)

        val active = tasks.filter { it.status == TaskStatus.PENDING || it.status == TaskStatus.NEEDS_REVIEW }
        fun dateOf(task: DdlTaskEntity): LocalDate =
            Instant.ofEpochMilli(task.deadlineEpochMillis).atZone(zoneId).toLocalDate()

        val overdue = active.filter {
            it.deadlineEpochMillis < nowMillis && nowMillis - it.deadlineEpochMillis <= OVERDUE_LOOKBACK_MILLIS
        }
        val dueToday = active.filter { it.deadlineEpochMillis >= nowMillis && dateOf(it) == today }
        val dueTomorrow = active.filter { it.deadlineEpochMillis >= nowMillis && dateOf(it) == tomorrow }

        if (overdue.isEmpty() && dueToday.isEmpty() && dueTomorrow.isEmpty()) return null

        val title = when {
            dueToday.isNotEmpty() -> "今天有 ${dueToday.size} 项 DDL 截止"
            dueTomorrow.isNotEmpty() -> "今天无截止，明天有 ${dueTomorrow.size} 项 DDL"
            else -> "有 ${overdue.size} 项 DDL 已逾期待处理"
        }

        val summary = buildList {
            if (dueToday.isNotEmpty()) add("今天 ${dueToday.size} 项")
            if (dueTomorrow.isNotEmpty()) add("明天 ${dueTomorrow.size} 项")
            if (overdue.isNotEmpty()) add("已逾期 ${overdue.size} 项")
        }.joinToString(" · ")

        val ordered = (dueToday + dueTomorrow).sortedBy { it.deadlineEpochMillis } +
            overdue.sortedByDescending { it.deadlineEpochMillis }
        val lines = ordered.take(MAX_LINES).map { task ->
            val time = timeFormatter.format(Instant.ofEpochMilli(task.deadlineEpochMillis).atZone(zoneId))
            val dayLabel = when {
                task.deadlineEpochMillis < nowMillis -> "已逾期"
                dateOf(task) == today -> "今天 $time"
                else -> "明天 $time"
            }
            "· 【${task.courseName.ifBlank { "未分类" }}】${task.title}（$dayLabel）"
        }.let { base ->
            val rest = ordered.size - base.size
            if (rest > 0) base + "……另有 $rest 项，打开拾刻查看全部" else base
        }

        return DailyDigest(
            title = title,
            summary = summary,
            lines = lines,
            todayCount = dueToday.size,
            tomorrowCount = dueTomorrow.size,
            overdueCount = overdue.size
        )
    }
}
