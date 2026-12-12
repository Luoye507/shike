package com.ddlradar.app.ui.dashboard

import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.model.TaskStatus

internal enum class DashboardTabFilter(val label: String) {
    ACTIVE("待办"),
    URGENT_24H("紧急"),
    COMPLETED("已完成")
}

internal data class DashboardSummary(
    val activeCount: Int,
    val urgent24hCount: Int,
    val reviewCount: Int,
    val completedCount: Int,
    val overdueCount: Int
)

internal fun summarizeTasks(tasks: List<DdlTaskEntity>, nowMillis: Long): DashboardSummary {
    val active = tasks.filter { it.status == TaskStatus.PENDING || it.status == TaskStatus.NEEDS_REVIEW }
    return DashboardSummary(
        activeCount = active.size,
        urgent24hCount = active.count { it.deadlineEpochMillis - nowMillis <= 24 * 3_600_000L },
        reviewCount = tasks.count { it.status == TaskStatus.NEEDS_REVIEW },
        completedCount = tasks.count { it.status == TaskStatus.COMPLETED },
        overdueCount = active.count { it.deadlineEpochMillis < nowMillis }
    )
}

internal fun filterAndSortTasks(
    tasks: List<DdlTaskEntity>,
    filter: DashboardTabFilter,
    platformId: Long?,
    query: String,
    nowMillis: Long
): List<DdlTaskEntity> {
    val activeStatuses = setOf(TaskStatus.PENDING, TaskStatus.NEEDS_REVIEW)
    val filtered = tasks.asSequence().filter { task ->
        when (filter) {
            DashboardTabFilter.ACTIVE -> task.status in activeStatuses
            DashboardTabFilter.URGENT_24H -> task.status in activeStatuses &&
                task.deadlineEpochMillis - nowMillis <= 24 * 3_600_000L
            DashboardTabFilter.COMPLETED -> task.status == TaskStatus.COMPLETED
        } && (platformId == null || task.platformId == platformId) && matchesQuery(task, query)
    }.toList()
    return if (filter == DashboardTabFilter.COMPLETED) filtered.sortedByDescending { it.updatedAt }
    else filtered.sortedBy { it.deadlineEpochMillis }
}

internal fun groupTasksByCourse(tasks: List<DdlTaskEntity>): List<Pair<String, List<DdlTaskEntity>>> =
    tasks.groupBy { it.courseName.ifBlank { "未分类课程" } }
        .entries
        .sortedBy { (_, group) -> group.minOfOrNull { it.deadlineEpochMillis } ?: Long.MAX_VALUE }
        .map { it.key to it.value }

internal fun isDashboardEmpty(tasks: List<DdlTaskEntity>): Boolean = tasks.isEmpty()

private fun matchesQuery(task: DdlTaskEntity, query: String): Boolean {
    val normalized = query.trim()
    return normalized.isEmpty() || task.courseName.contains(normalized, ignoreCase = true) ||
        task.title.contains(normalized, ignoreCase = true) ||
        task.sourceChatName.contains(normalized, ignoreCase = true) ||
        task.sourcePlatformName.contains(normalized, ignoreCase = true) ||
        task.locationOrPlatform.contains(normalized, ignoreCase = true) ||
        task.submissionRequirement.contains(normalized, ignoreCase = true)
}
