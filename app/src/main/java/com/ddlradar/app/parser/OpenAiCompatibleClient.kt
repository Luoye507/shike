package com.ddlradar.app.parser

import com.ddlradar.app.data.db.PlatformConfigEntity
import com.ddlradar.app.data.model.TaskType
import com.ddlradar.app.data.prefs.AiConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

interface AiParserClient {
    suspend fun parseMessage(
        message: IncomingMessage,
        matchedPlatform: MatchedPlatform,
        customPlatforms: List<PlatformConfigEntity>,
        aiConfig: AiConfig
    ): Result<AiParseResult>

    suspend fun parseMessageBatch(
        message: IncomingMessage,
        matchedPlatform: MatchedPlatform,
        customPlatforms: List<PlatformConfigEntity>,
        aiConfig: AiConfig
    ): Result<AiBatchParseResult> {
        return parseMessage(message, matchedPlatform, customPlatforms, aiConfig).map { single ->
            AiBatchParseResult(
                isDdl = single.isDdl,
                tasks = if (single.isDdl) listOf(single) else emptyList(),
                reasoning = single.reasoning
            )
        }
    }

    suspend fun testConnection(aiConfig: AiConfig): Result<String>
}

class OpenAiCompatibleClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()
) : AiParserClient {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    override suspend fun parseMessage(
        message: IncomingMessage,
        matchedPlatform: MatchedPlatform,
        customPlatforms: List<PlatformConfigEntity>,
        aiConfig: AiConfig
    ): Result<AiParseResult> {
        return parseMessageBatch(message, matchedPlatform, customPlatforms, aiConfig).map { batch ->
            batch.tasks.firstOrNull() ?: AiParseResult(
                isDdl = false,
                reasoning = batch.reasoning
            )
        }
    }

    override suspend fun parseMessageBatch(
        message: IncomingMessage,
        matchedPlatform: MatchedPlatform,
        customPlatforms: List<PlatformConfigEntity>,
        aiConfig: AiConfig
    ): Result<AiBatchParseResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(aiConfig.isConfigured) { "AI API 未配置完整的 Base URL、API Key 和模型名" }

            val zone = ZoneId.of("Asia/Shanghai")
            val refZdt = Instant.ofEpochMilli(message.postedAtMillis).atZone(zone)
            val refTimeStr = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm (EEEE)", Locale.CHINA).format(refZdt)
            val platformHints = customPlatforms
                .filter { it.isEnabled }
                .joinToString("、") { "${it.name}(${it.type.label})" }
                .take(260)

            val hasImage = !message.imageBase64DataUrl.isNullOrBlank()
            val sourceHint = if (hasImage) "群聊截图、作业表图片、教务通知截图及附带文本" else "杂乱的课程群消息、教务通知或系统通知"

            val systemPrompt = """
                你是中国高校 DDL（截止任务）结构化解析专家。
                请从${sourceHint}中精准识别所有作业、实验、考试、签到、汇报、选课、评教等有时效要求的任务，并仅返回严格 JSON（不要任何解释或 Markdown 围栏）。
                当前参考时间：$refTimeStr（时区 +08:00）
                用户已配置平台列表：$platformHints

                输出 JSON 字段规范（如果消息或图片中包含多项任务，全部拆入 tasks 数组）：
                {
                  "is_ddl": true/false,
                  "reasoning": "一句话说明判断依据",
                  "tasks": [
                    {
                      "course_name": "课程名称，若无法判断填\"未分类课程\"",
                      "title": "简明任务标题（20字以内）",
                      "task_type": "HOMEWORK|EXAM|LAB|PRESENTATION|SIGN_IN|NOTICE|OTHER",
                      "deadline_iso": "ISO-8601 带时区字符串如 2026-12-10T23:59:00+08:00；若确实未给出时间填 null",
                      "location_or_platform": "提交平台或地点，如 学习通作业区 / 教三201 / 教务系统 / 班级小管家",
                      "submission_requirement": "格式、文件命名、字数、邮箱等提交要求，无则空字符串",
                      "extracted_url": "消息中的相关链接或协议，无则空字符串",
                      "confidence": 0.0到1.0,
                      "needs_review": true/false
                    }
                  ]
                }

                规则：
                1. 相对时间（如今晚、明天、本周五、下周三）必须严格以当前参考时间换算；若仅给日期未给时刻，默认 23:59:00+08:00。
                2. 普通闲聊、无行动要求的纯问候或广告请将 is_ddl 设为 false，tasks 返回空数组 []。
                3. 一条长公告或一张作业表截图里如果列出多项作业/实验/考试，必须逐条拆分为 tasks 数组中的独立对象，不要合并成一条。
                4. 若有任务但截止时间含糊（如“近期”“下周抽查”），设 needs_review 为 true，deadline_iso 设为最合理的估计值或 null。
            """.trimIndent()

            val userPrompt = buildString {
                appendLine("来源应用：${matchedPlatform.platform?.name ?: message.appLabel.ifBlank { if (hasImage) "截图识图" else "未知来源" }}")
                if (message.title.isNotBlank()) appendLine("通知标题：${message.title}")
                if (message.content.isNotBlank()) {
                    appendLine("补充文字：")
                    append(message.content)
                } else if (hasImage) {
                    append("请仔细识别图片中的所有作业、考试、实验、打卡或通知 DDL，按 JSON 规范提取。")
                }
            }

            val userContent: JsonElement = if (hasImage) {
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("type", "text")
                            put("text", userPrompt)
                        }
                    )
                    add(
                        buildJsonObject {
                            put("type", "image_url")
                            put(
                                "image_url",
                                buildJsonObject {
                                    put("url", message.imageBase64DataUrl!!)
                                }
                            )
                        }
                    )
                }
            } else {
                JsonPrimitive(userPrompt)
            }

            val reqPayload = ChatCompletionRequest(
                model = aiConfig.modelName.trim(),
                temperature = 0.1,
                responseFormat = if (aiConfig.useJsonResponseFormat) ResponseFormat("json_object") else null,
                messages = listOf(
                    ChatMessage(role = "system", content = JsonPrimitive(systemPrompt)),
                    ChatMessage(role = "user", content = userContent)
                )
            )

            val rawResponse = executeChatRequest(aiConfig, reqPayload)
            parseAiBatchJson(rawResponse)
        }
    }

    override suspend fun testConnection(aiConfig: AiConfig): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(aiConfig.isConfigured) { "请先填写 Base URL、API Key 和模型名称" }
            val reqPayload = ChatCompletionRequest(
                model = aiConfig.modelName.trim(),
                temperature = 0.0,
                maxTokens = 32,
                messages = listOf(
                    ChatMessage(role = "user", content = JsonPrimitive("Reply with OK only."))
                )
            )
            val content = executeChatRequest(aiConfig, reqPayload).trim()
            "连接成功（模型响应：${content.take(40)}）"
        }
    }

    private fun executeChatRequest(
        aiConfig: AiConfig,
        payload: ChatCompletionRequest
    ): String {
        val endpoint = normalizeChatEndpoint(aiConfig.baseUrl)
        val bodyStr = json.encodeToString(ChatCompletionRequest.serializer(), payload)
        val request = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer ${aiConfig.apiKey.trim()}")
            .addHeader("Content-Type", "application/json")
            .post(bodyStr.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val respBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code}: ${respBody.take(240)}")
            }
            val parsed = json.decodeFromString(ChatCompletionResponse.serializer(), respBody)
            val content = parsed.choices.firstOrNull()?.message?.content
            require(!content.isNullOrBlank()) { "AI 返回内容为空" }
            return content
        }
    }

    internal fun parseAiJson(rawContent: String): AiParseResult {
        val batch = parseAiBatchJson(rawContent)
        return batch.tasks.firstOrNull() ?: AiParseResult(
            isDdl = batch.isDdl,
            reasoning = batch.reasoning
        )
    }

    internal fun parseAiBatchJson(rawContent: String): AiBatchParseResult {
        val cleaned = extractJsonObject(rawContent)
        val envelope = json.decodeFromString(AiDdlEnvelopeDto.serializer(), cleaned)
        val rawTasks = if (envelope.tasks.isNotEmpty()) {
            envelope.tasks
        } else if (envelope.title.isNotBlank() || envelope.courseName.isNotBlank() || envelope.deadlineIso != null) {
            // Backward compatibility when a model returns flat single-task JSON
            listOf(
                AiDdlJsonDto(
                    isDdl = envelope.isDdl,
                    courseName = envelope.courseName,
                    title = envelope.title,
                    taskType = envelope.taskType,
                    deadlineIso = envelope.deadlineIso,
                    locationOrPlatform = envelope.locationOrPlatform,
                    submissionRequirement = envelope.submissionRequirement,
                    extractedUrl = envelope.extractedUrl,
                    confidence = envelope.confidence,
                    needsReview = envelope.needsReview,
                    reasoning = envelope.reasoning
                )
            )
        } else {
            emptyList()
        }

        val mapped = rawTasks
            .filter { it.isDdl }
            .map { dto ->
                val taskType = runCatching { TaskType.valueOf(dto.taskType.uppercase()) }
                    .getOrDefault(TaskType.OTHER)
                AiParseResult(
                    isDdl = true,
                    courseName = dto.courseName.ifBlank { "未分类课程" },
                    title = dto.title.ifBlank { "未命名任务" },
                    taskType = taskType,
                    deadlineIso = dto.deadlineIso?.takeIf { it.isNotBlank() && !it.equals("null", true) },
                    locationOrPlatform = dto.locationOrPlatform,
                    submissionRequirement = dto.submissionRequirement,
                    extractedUrl = dto.extractedUrl,
                    confidence = dto.confidence.coerceIn(0f, 1f),
                    needsReview = dto.needsReview,
                    reasoning = dto.reasoning.ifBlank { envelope.reasoning }
                )
            }

        val hasValidDdl = envelope.isDdl && mapped.isNotEmpty()
        return AiBatchParseResult(
            isDdl = hasValidDdl,
            tasks = mapped,
            reasoning = envelope.reasoning
        )
    }

    companion object {
        fun normalizeChatEndpoint(baseUrl: String): String {
            val trimmed = baseUrl.trim().trimEnd('/')
            return if (trimmed.endsWith("/chat/completions", ignoreCase = true)) {
                trimmed
            } else {
                "$trimmed/chat/completions"
            }
        }

        fun extractJsonObject(raw: String): String {
            val withoutThink = raw
                .replace(Regex("""<think>[\s\S]*?</think>""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""```json\s*""", RegexOption.IGNORE_CASE), "")
                .replace("```", "")
                .trim()
            val start = withoutThink.indexOf('{')
            val end = withoutThink.lastIndexOf('}')
            if (start >= 0 && end > start) {
                return withoutThink.substring(start, end + 1)
            }
            return withoutThink
        }
    }

    @Serializable
    private data class ChatCompletionRequest(
        val model: String,
        val messages: List<ChatMessage>,
        val temperature: Double = 0.1,
        @SerialName("max_tokens") val maxTokens: Int? = null,
        @SerialName("response_format") val responseFormat: ResponseFormat? = null
    )

    @Serializable
    private data class ResponseFormat(val type: String)

    @Serializable
    private data class ChatMessage(
        val role: String,
        val content: JsonElement
    )

    @Serializable
    private data class ChatCompletionResponse(
        val choices: List<Choice> = emptyList()
    ) {
        @Serializable
        data class Choice(val message: Message? = null)

        @Serializable
        data class Message(val content: String? = null)
    }

    @Serializable
    private data class AiDdlEnvelopeDto(
        @SerialName("is_ddl") val isDdl: Boolean = true,
        val reasoning: String = "",
        val tasks: List<AiDdlJsonDto> = emptyList(),
        // Flat fallback fields if model omits "tasks" array
        @SerialName("course_name") val courseName: String = "",
        val title: String = "",
        @SerialName("task_type") val taskType: String = "OTHER",
        @SerialName("deadline_iso") val deadlineIso: String? = null,
        @SerialName("location_or_platform") val locationOrPlatform: String = "",
        @SerialName("submission_requirement") val submissionRequirement: String = "",
        @SerialName("extracted_url") val extractedUrl: String = "",
        val confidence: Float = 0.85f,
        @SerialName("needs_review") val needsReview: Boolean = false
    )

    @Serializable
    private data class AiDdlJsonDto(
        @SerialName("is_ddl") val isDdl: Boolean = true,
        @SerialName("course_name") val courseName: String = "",
        val title: String = "",
        @SerialName("task_type") val taskType: String = "OTHER",
        @SerialName("deadline_iso") val deadlineIso: String? = null,
        @SerialName("location_or_platform") val locationOrPlatform: String = "",
        @SerialName("submission_requirement") val submissionRequirement: String = "",
        @SerialName("extracted_url") val extractedUrl: String = "",
        val confidence: Float = 0.85f,
        @SerialName("needs_review") val needsReview: Boolean = false,
        val reasoning: String = ""
    )
}
