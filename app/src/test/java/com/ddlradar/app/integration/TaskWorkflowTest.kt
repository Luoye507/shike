package com.ddlradar.app.integration

import com.ddlradar.app.data.db.DdlTaskDao
import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.db.PlatformConfigEntity
import com.ddlradar.app.data.model.LogDecision
import com.ddlradar.app.data.model.PlatformType
import com.ddlradar.app.data.model.TaskStatus
import com.ddlradar.app.data.repository.TaskRepository
import com.ddlradar.app.data.repository.TaskSideEffects
import com.ddlradar.app.parser.ParsedTaskCandidate
import com.ddlradar.app.parser.withCaptureFingerprint
import com.ddlradar.app.service.CaptureResult
import com.ddlradar.app.ui.dashboard.DashboardTabFilter
import com.ddlradar.app.ui.dashboard.filterAndSortTasks
import com.ddlradar.app.ui.detail.bindPlatform
import com.ddlradar.app.ui.detail.prepareForSave
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.lang.reflect.Proxy

class TaskWorkflowTest {
    private val task = DdlTaskEntity(title = "报告", courseName = "物理", deadlineEpochMillis = 1_800_000_000_000)
        .withCaptureFingerprint()
    private val rows = mutableMapOf<Long, DdlTaskEntity>()
    private val alarms = mutableSetOf<Long>()
    private var refreshes = 0
    private var commits = 0

    private inline fun <reified T> dao(crossinline call: (String, Array<out Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
            call(method.name, requireNotNull(args))
        } as T

    private val tasks = TaskRepository(
        dao<DdlTaskDao> { name, args ->
            when (name) {
                "getById" -> rows[args[0]]
                "findByDedupFingerprint" -> rows.values.find { it.dedupFingerprint == args[0] }
                "findActiveByCourse" -> rows.values.filter { it.courseName == args[0] }
                "insert" -> {
                    val id = rows.size + 1L
                    rows[id] = (args[0] as DdlTaskEntity).copy(id = id)
                    id
                }
                "update" -> (args[0] as DdlTaskEntity).let { rows[it.id] = it }
                "updateStatus" -> {
                    val id = args[0] as Long
                    rows[id] = rows.getValue(id).copy(status = args[1] as TaskStatus)
                }
                else -> error(name)
            }
        },
        dao { name, _ -> error(name) }, dao { name, _ -> error(name) },
        object : TaskSideEffects {
            override suspend fun syncAlarmsForTask(task: DdlTaskEntity) { alarms += task.id }
            override suspend fun cancelAlarmsForTask(taskId: Long) { alarms -= taskId }
            override suspend fun refreshWidgets() { refreshes++ }
        }
    ) { block -> block(); commits++ }

    private fun item(value: DdlTaskEntity, extension: Boolean = false) =
        ParsedTaskCandidate(value.withCaptureFingerprint(), extension, "local")

    @Test fun batchDeduplicatesAndRefreshesOnlyOnce() = runTest {
        val saved = tasks.saveCaptured(listOf(item(task), item(task), item(task.copy(title = "习题"))))
        assertEquals(listOf(LogDecision.CREATED, LogDecision.DUPLICATE, LogDecision.CREATED), saved.map { it.second })
        assertEquals(2, CaptureResult(saved).changes.size)
        assertEquals(1, commits)
        assertEquals(1, refreshes)
        assertEquals(setOf(1L, 2L), alarms)
        tasks.saveCaptured(listOf(item(task)))
        assertEquals(1, refreshes)
    }

    @Test fun ambiguousExtensionDoesNotOverwriteAnotherAssignment() = runTest {
        tasks.saveCaptured(listOf(item(task), item(task.copy(title = "习题"))))
        val later = task.deadlineEpochMillis + 86_400_000
        tasks.saveCaptured(listOf(item(task.copy(title = "延期通知", deadlineEpochMillis = later), true)))
        assertEquals(task.deadlineEpochMillis, rows.getValue(1).deadlineEpochMillis)
        assertEquals(task.deadlineEpochMillis, rows.getValue(2).deadlineEpochMillis)
        tasks.saveCaptured(listOf(item(task.copy(deadlineEpochMillis = later), true)))
        assertEquals(later, rows.getValue(1).deadlineEpochMillis)
        assertEquals(3, rows.size)
    }

    @Test fun confirmationDoesNotReopenCompletedTasksAndReopenPreservesUncertainty() = runTest {
        val review = task.copy(isDeadlineConfirmed = false, status = TaskStatus.NEEDS_REVIEW)
        tasks.saveCaptured(listOf(item(review), item(review.copy(title = "练习"))))
        tasks.markCompleted(1)
        tasks.confirmReviewTasks(listOf(1, 2))
        assertEquals(setOf(2L), alarms)
        assertTrue(rows.getValue(2).isDeadlineConfirmed)
        tasks.reopenTask(1)
        assertEquals(TaskStatus.NEEDS_REVIEW, rows.getValue(1).status)
        assertEquals(setOf(1L, 2L), alarms)
    }

    @Test fun staleEditorCannotUndoCompletionFromWidget() = runTest {
        tasks.saveCaptured(listOf(item(task)))
        val original = rows.getValue(1)
        tasks.markCompleted(1)
        val result = runCatching { tasks.saveEdit(original, original.copy(title = "修改")) }
        assertTrue(result.exceptionOrNull() is IllegalStateException)
        assertEquals(TaskStatus.COMPLETED, rows.getValue(1).status)
        assertTrue(alarms.isEmpty())
    }

    @Test fun editsRecomputeDedupAndClearOldJumpOnPlatformChange() {
        val old = task.copy(sourceChatName = "物理群", platformId = 2, sourceNotificationKey = "key", sourceUrl = "old")
        assertEquals(listOf(old), filterAndSortTasks(listOf(old), DashboardTabFilter.ACTIVE, null, "物理群", 0))
        val edited = old.bindPlatform(PlatformConfigEntity(3, "课程网站", PlatformType.WEBSITE))
            .copy(title = "  实验报告  ", status = TaskStatus.NEEDS_REVIEW, isDeadlineConfirmed = false).prepareForSave()
        assertEquals("实验报告", edited.title)
        assertEquals(TaskStatus.PENDING, edited.status)
        assertTrue(edited.isDeadlineConfirmed)
        assertTrue(edited.sourceChatName.isEmpty() && edited.sourceUrl.isEmpty() && edited.sourceNotificationKey.isEmpty())
        assertNotEquals(task.dedupFingerprint, edited.dedupFingerprint)
        assertEquals(edited, edited.withCaptureFingerprint())
    }

    @Test(expected = IllegalArgumentException::class)
    fun blankTitleIsRejected() { task.copy(title = " ").prepareForSave() }
}
