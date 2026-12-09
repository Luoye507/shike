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

    @Test fun chatNotificationNamesFlowIntoEveryCapturedCandidate() = runTest {
        val packages = listOf("com.tencent.mm", "com.tencent.mobileqq", "com.tencent.tim",
            "com.alibaba.android.rimet", "com.tencent.wework", "com.ss.android.lark", "custom.chat")
        packages.forEach { pkg ->
            val chat = PlatformConfigEntity(id = 99, name = "聊天应用", type = com.ddlradar.app.data.model.PlatformType.NATIVE_APP,
                packageName = pkg, isChatApp = pkg == "custom.chat")
            val outcome = HybridExtractionPipeline(zone).extract(IncomingMessage(packageName = pkg, appLabel = "聊天应用",
                title = "[2条] 软件工程课程群（5条）", content = "《软件工程》实验报告明天23:59前提交",
                postedAtMillis = refMillis), listOf(chat), AppSettings())
            assertTrue(pkg, outcome is ExtractionOutcome.Success)
            assertEquals("软件工程课程群", (outcome as ExtractionOutcome.Success).candidate.task.sourceChatName)
        }
    }

    @Test fun genericTitlesNonChatNotificationsAndManualInputHaveNoChatName() = runTest {
        val base = IncomingMessage(packageName = "com.tencent.mm", appLabel = "微信", title = "微信（5条）",
            content = "《软件工程》实验报告明天23:59前提交", postedAtMillis = refMillis)
        listOf(base, base.copy(packageName = "com.chaoxing.mobile", title = "作业通知"),
            base.copy(title = "手动解析", isManualInput = true)).forEach { message ->
            val outcome = HybridExtractionPipeline(zone).extract(message, platforms, AppSettings())
            assertTrue(outcome is ExtractionOutcome.Success)
            assertEquals("", (outcome as ExtractionOutcome.Success).candidate.task.sourceChatName)
        }
    }

    @Test fun chatNameIsRetainedWhenContentMatchesATeachingPlatform() = runTest {
        val outcome = HybridExtractionPipeline(zone).extract(IncomingMessage(packageName = "com.tencent.mm", appLabel = "微信",
            title = "软件工程课程群 (3条新消息)", content = "《软件工程》实验报告明天23:59前提交至学习通",
            postedAtMillis = refMillis), platforms, AppSettings())
        assertTrue(outcome is ExtractionOutcome.Success)
        assertEquals("软件工程课程群", (outcome as ExtractionOutcome.Success).candidate.task.sourceChatName)
    }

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
