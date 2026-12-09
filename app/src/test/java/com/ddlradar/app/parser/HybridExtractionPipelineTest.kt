package com.ddlradar.app.parser

import com.ddlradar.app.data.db.DefaultPlatformSeeder
import com.ddlradar.app.data.db.PlatformConfigEntity
import com.ddlradar.app.data.model.ParseSource
import com.ddlradar.app.data.model.TaskStatus
import com.ddlradar.app.data.model.TaskType
import com.ddlradar.app.data.prefs.AppSettings
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class HybridExtractionPipelineTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val refMillis = ZonedDateTime.of(2026, 12, 6, 14, 0, 0, 0, zone)
        .toInstant().toEpochMilli()
    private val platforms = DefaultPlatformSeeder.defaultPlatforms()
        .mapIndexed { idx, p -> p.copy(id = idx + 1L) }




    @Test
    fun offlineRuleParserSplitsMultiItemCourseAnnouncement() = runTest {
        val pipeline = HybridExtractionPipeline(zone)

        val multiMsg = IncomingMessage(
            title = "本周作业通知",
            content = """
                @所有人 本周截止事项：
                1. 《高等数学》第8章习题请于明天23:59前提交至学习通作业区；
                2. 《大学物理实验》示波器实验报告后天18:00前交PDF；
                3. 《大学英语》Unit5 在线测验本周日22:00前在 U校园 完成。
            """.trimIndent(),
            postedAtMillis = refMillis,
            isManualInput = true
        )
        val outcome = pipeline.extract(multiMsg, platforms, AppSettings())
        assertTrue(outcome is ExtractionOutcome.Success)
        val candidates = (outcome as ExtractionOutcome.Success).candidates
        assertEquals(3, candidates.size)
        assertEquals("高等数学", candidates[0].task.courseName)
        assertEquals("大学物理实验", candidates[1].task.courseName)
        assertEquals("大学英语", candidates[2].task.courseName)
        assertEquals("学习通", candidates[0].task.sourcePlatformName)
        assertEquals("U校园", candidates[2].task.sourcePlatformName)
    }


}
