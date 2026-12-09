package com.ddlradar.app.parser

import com.ddlradar.app.data.db.DefaultPlatformSeeder
import com.ddlradar.app.data.model.TaskType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class LocalRuleParserTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val refMillis = ZonedDateTime.of(2026, 12, 6, 14, 0, 0, 0, zone)
        .toInstant().toEpochMilli()
    private val platforms = DefaultPlatformSeeder.defaultPlatforms()
        .mapIndexed { idx, p -> p.copy(id = idx + 1L) }

    @Test
    fun parsesChaoxingStructuredHomeworkWithHighConfidence() {
        val msg = IncomingMessage(
            packageName = "com.chaoxing.mobile",
            appLabel = "学习通",
            title = "作业通知",
            content = "【作业通知】《计算机网络》第4次章节作业已发布，截止时间：2026-12-10 23:59，请按时提交。",
            postedAtMillis = refMillis
        )
        val matched = PlatformMatcher.match(msg, platforms)
        val noise = NoiseFilter.evaluate(msg, matched, listOf("课程", "作业"))
        assertTrue(noise.passed)

        val local = LocalRuleParser.parse(msg, matched, zone)
        assertEquals("计算机网络", local.courseName)
        assertEquals(TaskType.HOMEWORK, local.taskType)
        assertEquals(ParseConfidence.HIGH, local.confidence)
        assertNotNull(local.parsedDateTime)
    }

    @Test
    fun rejectsOtpAndCasualWeChatReplies() {
        val otp = IncomingMessage(
            packageName = "com.tencent.mm",
            title = "安全中心",
            content = "您的登录验证码为 849201，5分钟内有效",
            postedAtMillis = refMillis
        )
        val casual = IncomingMessage(
            packageName = "com.tencent.mm",
            title = "数据结构课程群",
            content = "收到老师，谢谢老师！",
            postedAtMillis = refMillis
        )
        assertFalse(NoiseFilter.evaluate(otp, PlatformMatcher.match(otp, platforms), listOf("课程")).passed)
        assertFalse(NoiseFilter.evaluate(casual, PlatformMatcher.match(casual, platforms), listOf("课程")).passed)
    }

    @Test
    fun detectsExtensionUpdateAndSubmissionRequirement() {
        val msg = IncomingMessage(
            packageName = "com.tencent.mm",
            title = "软件工程课程群(82)",
            content = "@所有人 《软件工程》需求规格说明书延期至12月14日 22:00提交，文件格式要求PDF并按学号-姓名命名。",
            postedAtMillis = refMillis
        )
        val matched = PlatformMatcher.match(msg, platforms)
        val local = LocalRuleParser.parse(msg, matched, zone)
        assertTrue(local.isExtensionUpdate)
        assertEquals("软件工程", local.courseName)
        assertTrue(local.submissionRequirement.contains("PDF"))
    }

    @Test
    fun recognizesQuestionnaireAndCleansGreetingAndRequirement() {
        val msg = IncomingMessage(
            title = "数据结构课程群(56)",
            content = "同学们好，请填写课程反馈表单，今晚23:59前提交，格式为PDF。",
            postedAtMillis = refMillis,
            isManualInput = true
        )
        val result = LocalRuleParser.parse(msg, PlatformMatcher.match(msg, platforms), zone)
        assertEquals(TaskType.NOTICE, result.taskType)
        assertEquals("数据结构", result.courseName)
        assertTrue(result.submissionRequirement.contains("PDF"))
    }
}
