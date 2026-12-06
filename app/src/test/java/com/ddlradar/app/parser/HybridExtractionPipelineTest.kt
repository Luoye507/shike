package com.ddlradar.app.parser

import com.ddlradar.app.data.db.DefaultPlatformSeeder
import com.ddlradar.app.data.db.PlatformConfigEntity
import com.ddlradar.app.data.model.ParseRoutingMode
import com.ddlradar.app.data.model.ParseSource
import com.ddlradar.app.data.model.TaskStatus
import com.ddlradar.app.data.model.TaskType
import com.ddlradar.app.data.prefs.AiConfig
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

    private class FakeAiClient(
        private val response: Result<AiParseResult>
    ) : AiParserClient {
        var callCount: Int = 0
            private set

        override suspend fun parseMessage(
            message: IncomingMessage,
            matchedPlatform: MatchedPlatform,
            customPlatforms: List<PlatformConfigEntity>,
            aiConfig: AiConfig
        ): Result<AiParseResult> {
            callCount++
            return response
        }

        override suspend fun testConnection(aiConfig: AiConfig): Result<String> = Result.success("OK")
    }

    private fun configuredSettings(mode: ParseRoutingMode) = AppSettings(
        aiConfig = AiConfig(
            baseUrl = "https://api.deepseek.com/v1",
            apiKey = "sk-test-123456",
            modelName = "deepseek-chat",
            routingMode = mode
        )
    )

    @Test
    fun smartEcoSkipsAiForHighConfidenceStructuredChaoxingNotice() = runTest {
        val fakeAi = FakeAiClient(Result.success(AiParseResult(isDdl = true)))
        val pipeline = HybridExtractionPipeline(fakeAi, zone)

        val msg = IncomingMessage(
            packageName = "com.chaoxing.mobile",
            title = "作业通知",
            content = "【作业通知】《高等数学》第6周习题，截止时间：2026-12-09 23:59",
            postedAtMillis = refMillis
        )
        val outcome = pipeline.extract(msg, platforms, configuredSettings(ParseRoutingMode.SMART_ECO))
        assertTrue(outcome is ExtractionOutcome.Success)
        assertEquals(0, fakeAi.callCount)
        assertEquals(ParseSource.LOCAL_RULE, (outcome as ExtractionOutcome.Success).candidate.task.parseSource)
    }

    @Test
    fun smartEcoInvokesAiForMessyWeChatGroupMessage() = runTest {
        val fakeAi = FakeAiClient(
            Result.success(
                AiParseResult(
                    isDdl = true,
                    courseName = "大学物理实验",
                    title = "示波器实验报告提交",
                    taskType = TaskType.LAB,
                    deadlineIso = "2026-12-09T20:00:00+08:00",
                    locationOrPlatform = "实验楼 302 邮箱提交",
                    submissionRequirement = "PDF 格式，命名：学号_姓名_示波器实验",
                    confidence = 0.95f,
                    needsReview = false
                )
            )
        )
        val pipeline = HybridExtractionPipeline(fakeAi, zone)

        val messyChat = IncomingMessage(
            packageName = "com.tencent.mm",
            title = "物理实验通知",
            content = "同学大家好，昨天做的示波器那个报告大家别忘了写完，下周三晚八点之前打包发我邮箱，记得转PDF写上学号姓名，交晚了扣平时分，教室在实验楼302，还有什么不懂私聊助教。",
            postedAtMillis = refMillis
        )
        val outcome = pipeline.extract(messyChat, platforms, configuredSettings(ParseRoutingMode.SMART_ECO))
        assertTrue(outcome is ExtractionOutcome.Success)
        assertEquals(1, fakeAi.callCount)
        val task = (outcome as ExtractionOutcome.Success).candidate.task
        assertEquals("大学物理实验", task.courseName)
        assertEquals(TaskType.LAB, task.taskType)
        assertTrue(task.submissionRequirement.contains("PDF"))
    }

    @Test
    fun aiFailureGracefullyFallsBackToNeedsReviewTask() = runTest {
        val fakeAi = FakeAiClient(Result.failure(RuntimeException("timeout")))
        val pipeline = HybridExtractionPipeline(fakeAi, zone)

        val msg = IncomingMessage(
            packageName = "com.tencent.mm",
            title = "操作系统课程群",
            content = "下周五前把进程调度实验代码交上去，注意格式要压缩包并且带实验心得和截图说明，越详细越好，请互相转告。",
            postedAtMillis = refMillis
        )
        val outcome = pipeline.extract(msg, platforms, configuredSettings(ParseRoutingMode.SMART_ECO))
        assertTrue(outcome is ExtractionOutcome.Failed)
        val fallback = (outcome as ExtractionOutcome.Failed).fallbackCandidate
        assertTrue(fallback != null)
        assertEquals(TaskStatus.NEEDS_REVIEW, fallback?.task?.status)
    }

    @Test
    fun openAiJsonExtractorStripsThinkAndMarkdownFences() {
        val raw = """
            <think>Analyze deadline carefully...</think>
            ```json
            {"is_ddl": true, "course_name": "编译原理", "title": "词法分析实验", "task_type": "LAB"}
            ```
        """.trimIndent()
        val client = OpenAiCompatibleClient()
        val parsed = client.parseAiJson(raw)
        assertTrue(parsed.isDdl)
        assertEquals("编译原理", parsed.courseName)
        assertEquals(TaskType.LAB, parsed.taskType)
    }

    @Test
    fun openAiBatchJsonExtractsMultipleTasksFromSingleAnnouncement() {
        val raw = """
            ```json
            {
              "is_ddl": true,
              "reasoning": "包含3项本周截止安排",
              "tasks": [
                {"course_name": "高等数学", "title": "第8章习题", "task_type": "HOMEWORK", "deadline_iso": "2026-12-07T23:59:00+08:00"},
                {"course_name": "大学物理实验", "title": "示波器实验报告", "task_type": "LAB", "deadline_iso": "2026-12-08T18:00:00+08:00"},
                {"course_name": "大学英语", "title": "Unit5 在线测验", "task_type": "EXAM", "deadline_iso": "2026-12-13T22:00:00+08:00"}
              ]
            }
            ```
        """.trimIndent()
        val client = OpenAiCompatibleClient()
        val batch = client.parseAiBatchJson(raw)
        assertTrue(batch.isDdl)
        assertEquals(3, batch.tasks.size)
        assertEquals("高等数学", batch.tasks[0].courseName)
        assertEquals(TaskType.LAB, batch.tasks[1].taskType)
        assertEquals("大学英语", batch.tasks[2].courseName)
    }

    @Test
    fun offlineRuleParserSplitsMultiItemCourseAnnouncement() = runTest {
        val fakeAi = FakeAiClient(Result.success(AiParseResult(isDdl = true)))
        val pipeline = HybridExtractionPipeline(fakeAi, zone)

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

    @Test
    fun imageMessageWithoutAiKeyReturnsClearFailure() = runTest {
        val fakeAi = FakeAiClient(Result.success(AiParseResult(isDdl = true)))
        val pipeline = HybridExtractionPipeline(fakeAi, zone)

        val imgMsg = IncomingMessage(
            content = "",
            imageBase64DataUrl = "data:image/jpeg;base64,/9j/4AAQ",
            postedAtMillis = refMillis,
            isManualInput = true
        )
        val outcome = pipeline.extract(imgMsg, platforms, AppSettings())
        assertTrue(outcome is ExtractionOutcome.Failed)
        assertTrue((outcome as ExtractionOutcome.Failed).reason.contains("视觉"))
    }
}
