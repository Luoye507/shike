package com.ddlradar.app.integration

import com.ddlradar.app.data.db.DefaultPlatformSeeder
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

class LocalTaskLifecycleTest {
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
