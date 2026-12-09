package com.ddlradar.app.ui.dashboard

import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.model.TaskStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardScreenTest {
    private val tasks = listOf(
        task(1, "Essay", "Math", 10_000, TaskStatus.PENDING, platformId = 2),
        task(2, "Quiz", "History", 5_000, TaskStatus.NEEDS_REVIEW),
        task(3, "Old", "Math", 1_000, TaskStatus.COMPLETED, updatedAt = 30),
        task(4, "New", "Math", 20_000, TaskStatus.COMPLETED, updatedAt = 40)
    )

    @Test fun filtersSearchesAndSortsTasks() {
        assertEquals(listOf(2L, 1L), filterAndSortTasks(tasks, DashboardTabFilter.ACTIVE, null, "", 0).map { it.id })
        assertEquals(listOf(1L), filterAndSortTasks(tasks, DashboardTabFilter.URGENT_24H, 2, "essay", 0).map { it.id })
        assertEquals(listOf(4L, 3L), filterAndSortTasks(tasks, DashboardTabFilter.COMPLETED, null, "", 0).map { it.id })
    }

    @Test fun groupsAndSummarizesTasks() {
        assertEquals(listOf("Math", "History"), groupTasksByCourse(tasks).map { it.first })
        assertEquals(2, summarizeTasks(tasks, 15_000).activeCount)
        assertEquals(2, summarizeTasks(tasks, 15_000).urgent24hCount)
        assertEquals(1, summarizeTasks(tasks, 15_000).reviewCount)
        assertEquals(2, summarizeTasks(tasks, 15_000).completedCount)
        assertEquals(2, summarizeTasks(tasks, 15_000).overdueCount)
    }

    @Test fun detectsEmptyDashboardState() {
        assertTrue(isDashboardEmpty(emptyList()))
        assertFalse(isDashboardEmpty(tasks))
    }

    private fun task(
        id: Long,
        title: String,
        course: String,
        deadline: Long,
        status: TaskStatus,
        platformId: Long? = null,
        updatedAt: Long = 0
    ) = DdlTaskEntity(
        id = id,
        title = title,
        courseName = course,
        deadlineEpochMillis = deadline,
        status = status,
        platformId = platformId,
        updatedAt = updatedAt
    )
}
