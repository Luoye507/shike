package com.ddlradar.app.integration

import com.ddlradar.app.data.db.DefaultPlatformSeeder
import com.ddlradar.app.data.db.DdlTaskDao
import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.db.RawNotificationLogDao
import com.ddlradar.app.data.db.ReminderAlarmDao
import com.ddlradar.app.data.model.LogDecision
import com.ddlradar.app.data.repository.TaskRepository
import com.ddlradar.app.data.repository.TaskSideEffects
import com.ddlradar.app.parser.ParsedTaskCandidate
import com.ddlradar.app.data.model.TaskStatus
import com.ddlradar.app.data.prefs.AppSettings
import com.ddlradar.app.data.backup.BackupManager
import com.ddlradar.app.parser.ExtractionOutcome
import com.ddlradar.app.parser.HybridExtractionPipeline
import com.ddlradar.app.parser.IncomingMessage
import com.ddlradar.app.reminder.AlarmScheduleOutcome
import com.ddlradar.app.reminder.executeAlarmSchedule
import com.ddlradar.app.ui.dashboard.DashboardTabFilter
import com.ddlradar.app.ui.dashboard.filterAndSortTasks
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.lang.reflect.Proxy

class LocalTaskLifecycleTest {
    @Test fun capturedChatNameSurvivesPersistenceDedupAndExtensionUpdates() = runTest {
        var stored: DdlTaskEntity? = null
        val dao = proxy<DdlTaskDao> { method, args ->
            when (method) {
                "findByDedupFingerprint" -> stored?.takeIf { it.dedupFingerprint == args[0] }
                "getById" -> stored?.takeIf { it.id == args[0] }
                "insert" -> { stored = (args[0] as DdlTaskEntity).copy(id = 1); 1L }
                "update" -> { stored = args[0] as DdlTaskEntity; Unit }
                "findActiveByCourse" -> listOfNotNull(stored?.takeIf { it.courseName == args[0] })
                else -> error("Unexpected DAO call: $method")
            }
        }
        val repository = TaskRepository(dao,
            proxy<ReminderAlarmDao> { method, _ -> error("Unexpected alarm call: $method") },
            proxy<RawNotificationLogDao> { method, _ -> error("Unexpected log call: $method") },
            object : TaskSideEffects {
                override suspend fun syncAlarmsForTask(task: DdlTaskEntity) = Unit
                override suspend fun cancelAlarmsForTask(taskId: Long) = Unit
                override suspend fun refreshWidgets() = Unit
            }) { block -> block() }
        suspend fun capture(task: DdlTaskEntity, extension: Boolean) =
            repository.saveCaptured(listOf(ParsedTaskCandidate(task, extension, "test"))).single()
        val outcome = HybridExtractionPipeline().extract(IncomingMessage(packageName = "com.tencent.mm", appLabel = "微信",
            title = "软件工程课程群 (3条新消息)", content = "《软件工程》实验报告明天23:59前提交",
            postedAtMillis = 1_797_350_400_000L), DefaultPlatformSeeder.defaultPlatforms(), AppSettings())
        assertTrue(outcome is ExtractionOutcome.Success)
        val candidate = (outcome as ExtractionOutcome.Success).candidate.task
        assertEquals(LogDecision.CREATED, capture(candidate, false).second)
        assertEquals("软件工程课程群", repository.getTaskById(1)!!.sourceChatName)

        assertEquals(LogDecision.UPDATED, capture(candidate.copy(sourceChatName = "张老师"), false).second)
        assertEquals("张老师", repository.getTaskById(1)!!.sourceChatName)
        capture(candidate.copy(sourceChatName = "", sourceNotificationKey = "new-key"), false)
        assertEquals("张老师", repository.getTaskById(1)!!.sourceChatName)

        capture(candidate.copy(dedupFingerprint = "extension", sourceChatName = "",
            deadlineEpochMillis = candidate.deadlineEpochMillis + 86_400_000), true)
        assertEquals("张老师", repository.getTaskById(1)!!.sourceChatName)
        capture(candidate.copy(dedupFingerprint = "another-extension", sourceChatName = "实验课程群"), true)
        assertEquals("实验课程群", repository.getTaskById(1)!!.sourceChatName)
    }

    private inline fun <reified T> proxy(crossinline invoke: (String, Array<out Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
            invoke(method.name, requireNotNull(args))
        } as T

    @Test fun localParseFlowsThroughDashboardBackupValidationAndReminderPolicy() = runTest {
        val platforms = DefaultPlatformSeeder.defaultPlatforms().mapIndexed { index, platform ->
            platform.copy(id = index + 1L)
        }
        val outcome = HybridExtractionPipeline(ZoneId.of("Asia/Shanghai")).extract(
            message = IncomingMessage(
                title = "assignment notice",
                content = "assignment due 2026-12-15 23:59",
                postedAtMillis = 1_797_350_400_000L,
                isManualInput = true
            ),
            platforms = platforms,
            settings = AppSettings()
        )
        assertTrue(outcome is ExtractionOutcome.Success)
        val task = (outcome as ExtractionOutcome.Success).candidate.task
        assertEquals(TaskStatus.PENDING, task.status)
        assertEquals(listOf(task.id), filterAndSortTasks(
            listOf(task), DashboardTabFilter.ACTIVE, null, "assignment", 1_797_350_400_000L
        ).map { it.id })

        BackupManager.validateBackup("""{"schemaVersion":1,"tasks":[],"platforms":[]}""")

        val alarmOutcome = executeAlarmSchedule(
            triggerAtMillis = task.deadlineEpochMillis - 30 * 60_000L,
            nowMillis = 0L,
            canScheduleExact = { false },
            scheduleExact = { error("Exact scheduling is unavailable") },
            scheduleInexact = {},
            onWarning = { _, _ -> }
        )
        assertEquals(AlarmScheduleOutcome.InexactFallback, alarmOutcome)
    }
}
