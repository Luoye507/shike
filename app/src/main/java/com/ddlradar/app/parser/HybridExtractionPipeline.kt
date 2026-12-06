package com.ddlradar.app.parser

import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.db.PlatformConfigEntity
import com.ddlradar.app.data.model.MiniProgramHost
import com.ddlradar.app.data.model.ParseRoutingMode
import com.ddlradar.app.data.model.ParseSource
import com.ddlradar.app.data.model.PlatformType
import com.ddlradar.app.data.model.TaskStatus
import com.ddlradar.app.data.prefs.AppSettings
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class HybridExtractionPipeline(
    private val aiClient: AiParserClient,
    private val zoneId: ZoneId = ZoneId.of("Asia/Shanghai")
) {

    suspend fun extract(
        message: IncomingMessage,
        platforms: List<PlatformConfigEntity>,
        settings: AppSettings,
        forceAi: Boolean = false
    ): ExtractionOutcome {
        val matched = PlatformMatcher.match(message, platforms)
        val hasImage = !message.imageBase64DataUrl.isNullOrBlank()
        val aiReady = settings.aiConfig.isConfigured

        if (hasImage) {
            if (!aiReady) {
                return ExtractionOutcome.Failed(
                    reason = "截图识图需要配置支持视觉的多模态 AI 模型（如 Gemini 2.5 Flash、通义 Qwen-VL、GPT-4o-mini），请先在「设置」中填入 API Key。"
                )
            }
            return runAiBatchExtraction(
                message = message,
                matched = matched,
                localList = emptyList(),
                platforms = platforms,
                settings = settings
            )
        }

        // Stage 0: Fast noise gate (skipped for manual input or forced AI recheck)
        if (!forceAi) {
            val noise = NoiseFilter.evaluate(
                message = message,
                matchedPlatform = matched,
                chatWhitelistKeywords = settings.chatWhitelistList()
            )
            if (!noise.passed) {
                return ExtractionOutcome.RejectedByNoise(noise.reason)
            }
        }

        // Stage 1: Local Rule + Chinese Relative Time Parser (supports multi-item announcements)
        val localList = LocalRuleParser.parseMultiple(message, matched, platforms, zoneId)
        val primaryLocal = localList.first()
        val routingMode = settings.aiConfig.routingMode

        val shouldInvokeAi = when {
            forceAi -> aiReady
            routingMode == ParseRoutingMode.OFFLINE_ONLY -> false
            routingMode == ParseRoutingMode.AI_FIRST -> aiReady
            routingMode == ParseRoutingMode.SMART_ECO ->
                aiReady && (localList.size > 1 || primaryLocal.confidence != ParseConfidence.HIGH || primaryLocal.parsedDateTime == null)
            else -> false
        }

        if (!shouldInvokeAi) {
            if (localList.size == 1 &&
                primaryLocal.parsedDateTime == null &&
                primaryLocal.confidence == ParseConfidence.LOW &&
                !message.isManualInput
            ) {
                return ExtractionOutcome.RejectedByNoise("本地规则未提取到有效任务或截止时间")
            }
            val candidates = localList.map { localItem ->
                val itemMatched = localItem.matchedPlatformOverride ?: matched
                buildCandidateFromLocal(
                    message = message,
                    matched = itemMatched,
                    local = localItem,
                    settings = settings,
                    note = if (localList.size > 1) "本地规则批量拆出 ${localList.size} 条 DDL" else "本地规则引擎提取"
                )
            }
            return ExtractionOutcome.Success(candidates)
        }

        // Stage 2: Custom User AI API Fallback / Multi-Task Precision Extraction
        return runAiBatchExtraction(
            message = message,
            matched = matched,
            localList = localList,
            platforms = platforms,
            settings = settings
        )
    }

    private suspend fun runAiBatchExtraction(
        message: IncomingMessage,
        matched: MatchedPlatform,
        localList: List<LocalParseResult>,
        platforms: List<PlatformConfigEntity>,
        settings: AppSettings
    ): ExtractionOutcome {
        val aiResult = aiClient.parseMessageBatch(
            message = message,
            matchedPlatform = matched,
            customPlatforms = platforms,
            aiConfig = settings.aiConfig
        )

        return aiResult.fold(
            onSuccess = { batch ->
                if ((!batch.isDdl || batch.tasks.isEmpty()) && !message.isManualInput) {
                    ExtractionOutcome.RejectedByAi(batch.reasoning.ifBlank { "AI 判定非 DDL 通知" })
                } else if (batch.tasks.isEmpty()) {
                    ExtractionOutcome.RejectedByAi(batch.reasoning.ifBlank { "AI 未识别到明确作业或截止任务" })
                } else {
                    val primaryLocal = localList.firstOrNull()
                    val candidates = batch.tasks.mapIndexed { idx, aiItem ->
                        val localRef = if (batch.tasks.size == 1) primaryLocal else localList.getOrNull(idx)
                        val itemMatched = if (batch.tasks.size > 1 || message.forcedPlatformId == null) {
                            val hintMsg = message.copy(
                                content = listOf(
                                    aiItem.locationOrPlatform,
                                    aiItem.extractedUrl,
                                    aiItem.courseName,
                                    aiItem.title
                                ).filter { it.isNotBlank() }.joinToString(" ")
                            )
                            PlatformMatcher.match(hintMsg, platforms).takeIf { it.platform != null } ?: matched
                        } else {
                            matched
                        }
                        buildCandidateFromAi(
                            message = message,
                            matched = itemMatched,
                            local = localRef,
                            ai = aiItem,
                            settings = settings,
                            batchCount = batch.tasks.size
                        )
                    }
                    ExtractionOutcome.Success(candidates)
                }
            },
            onFailure = { error ->
                // Safe degradation: fall back to local extraction marked NEEDS_REVIEW so no DDL is lost
                val fallbacks = localList
                    .filter { it.parsedDateTime != null || message.isManualInput }
                    .map { local ->
                        buildCandidateFromLocal(
                            message = message,
                            matched = matched,
                            local = local,
                            settings = settings,
                            forceNeedsReview = true,
                            note = "AI 请求失败(${error.message?.take(60)})，已降级为本地规则提取"
                        )
                    }
                ExtractionOutcome.Failed(
                    reason = "AI 解析失败：${error.message ?: "未知错误"}",
                    fallbackCandidates = fallbacks
                )
            }
        )
    }

    private fun buildCandidateFromLocal(
        message: IncomingMessage,
        matched: MatchedPlatform,
        local: LocalParseResult,
        settings: AppSettings,
        forceNeedsReview: Boolean = false,
        note: String = "本地规则引擎提取"
    ): ParsedTaskCandidate {
        val hasDeadline = local.parsedDateTime != null
        val deadlineMillis = local.parsedDateTime?.epochMillis
            ?: defaultFallbackDeadline(message.postedAtMillis)
        val confirmed = hasDeadline && !forceNeedsReview && local.confidence != ParseConfidence.LOW
        val status = if (confirmed) TaskStatus.PENDING else TaskStatus.NEEDS_REVIEW

        val task = assembleEntity(
            message = message,
            matched = matched,
            courseName = local.courseName,
            title = local.title,
            taskType = local.taskType,
            deadlineMillis = deadlineMillis,
            isDeadlineConfirmed = confirmed,
            locationOrPlatform = local.locationOrPlatform,
            submissionRequirement = local.submissionRequirement,
            sourceUrl = local.extractedUrl,
            parseSource = ParseSource.LOCAL_RULE,
            confidence = local.confidence.score,
            status = status,
            strongReminderEnabled = settings.reminderSettings.globalStrongReminderEnabled
        )
        return ParsedTaskCandidate(
            task = task,
            isExtensionUpdate = local.isExtensionUpdate,
            summaryNote = note
        )
    }

    private fun buildCandidateFromAi(
        message: IncomingMessage,
        matched: MatchedPlatform,
        local: LocalParseResult?,
        ai: AiParseResult,
        settings: AppSettings,
        batchCount: Int = 1
    ): ParsedTaskCandidate {
        val aiDeadline = parseIsoDeadline(ai.deadlineIso, zoneId)
        val finalDeadline = aiDeadline ?: local?.parsedDateTime?.epochMillis
            ?: defaultFallbackDeadline(message.postedAtMillis)
        val confirmed = (aiDeadline != null || local?.parsedDateTime != null) && !ai.needsReview
        val status = if (confirmed) TaskStatus.PENDING else TaskStatus.NEEDS_REVIEW
        val mergedUrl = ai.extractedUrl.ifBlank { local?.extractedUrl.orEmpty() }.ifBlank { matched.effectiveUrl }

        val task = assembleEntity(
            message = message,
            matched = matched,
            courseName = ai.courseName.ifBlank { local?.courseName.orEmpty().ifBlank { "未分类课程" } },
            title = ai.title.ifBlank { local?.title.orEmpty().ifBlank { "未命名任务" } },
            taskType = ai.taskType,
            deadlineMillis = finalDeadline,
            isDeadlineConfirmed = confirmed,
            locationOrPlatform = ai.locationOrPlatform.ifBlank { local?.locationOrPlatform.orEmpty() },
            submissionRequirement = ai.submissionRequirement.ifBlank { local?.submissionRequirement.orEmpty() },
            sourceUrl = mergedUrl,
            parseSource = if (local?.parsedDateTime != null) ParseSource.HYBRID else ParseSource.AI_CUSTOM,
            confidence = ai.confidence,
            status = status,
            strongReminderEnabled = settings.reminderSettings.globalStrongReminderEnabled
        )
        val defaultNote = when {
            !message.imageBase64DataUrl.isNullOrBlank() -> "多模态 AI 截图识别完成"
            batchCount > 1 -> "AI 批量拆解出 $batchCount 条 DDL"
            else -> "自定义 AI 结构化解析完成"
        }
        return ParsedTaskCandidate(
            task = task,
            isExtensionUpdate = local?.isExtensionUpdate == true,
            summaryNote = ai.reasoning.ifBlank { defaultNote }
        )
    }

    private fun assembleEntity(
        message: IncomingMessage,
        matched: MatchedPlatform,
        courseName: String,
        title: String,
        taskType: com.ddlradar.app.data.model.TaskType,
        deadlineMillis: Long,
        isDeadlineConfirmed: Boolean,
        locationOrPlatform: String,
        submissionRequirement: String,
        sourceUrl: String,
        parseSource: ParseSource,
        confidence: Float,
        status: TaskStatus,
        strongReminderEnabled: Boolean
    ): DdlTaskEntity {
        val platform = matched.platform
        val platformType = platform?.type ?: PlatformType.NATIVE_APP
        val platformName = platform?.name ?: message.appLabel.ifBlank { "文本识别" }
        val hostPkg = platform?.effectiveHostPackage()?.ifBlank { message.packageName } ?: message.packageName
        val miniHost = platform?.hostApp ?: MiniProgramHost.NONE
        val dayBucket = Instant.ofEpochMilli(deadlineMillis).atZone(zoneId).toLocalDate().toString()
        val fpInput = "${HashingUtils.normalizeForFingerprint(courseName)}|${HashingUtils.normalizeForFingerprint(title)}|$dayBucket"

        return DdlTaskEntity(
            platformId = platform?.id,
            title = title,
            courseName = courseName,
            taskType = taskType,
            deadlineEpochMillis = deadlineMillis,
            isDeadlineConfirmed = isDeadlineConfirmed,
            locationOrPlatform = locationOrPlatform,
            submissionRequirement = submissionRequirement,
            sourcePlatformName = platformName,
            sourcePlatformType = platformType,
            sourcePackageName = hostPkg,
            sourceMiniProgramHost = miniHost,
            sourceNotificationKey = message.notificationKey,
            sourceUrl = sourceUrl,
            rawMessage = message.combinedText().ifBlank { if (!message.imageBase64DataUrl.isNullOrBlank()) "[截图识图导入]" else "" },
            parseSource = parseSource,
            parseConfidence = confidence,
            dedupFingerprint = HashingUtils.sha256(fpInput),
            status = status,
            strongReminderEnabled = strongReminderEnabled
        )
    }

    private fun defaultFallbackDeadline(referenceMillis: Long): Long {
        val zdt = Instant.ofEpochMilli(referenceMillis).atZone(zoneId)
        return zdt.plusDays(1).withHour(23).withMinute(59).withSecond(0).withNano(0)
            .toInstant().toEpochMilli()
    }

    internal fun parseIsoDeadline(iso: String?, zone: ZoneId): Long? {
        if (iso.isNullOrBlank()) return null
        val trimmed = iso.trim()
        return runCatching { OffsetDateTime.parse(trimmed).toInstant().toEpochMilli() }
            .recoverCatching { ZonedDateTime.parse(trimmed).toInstant().toEpochMilli() }
            .recoverCatching { Instant.parse(trimmed).toEpochMilli() }
            .recoverCatching {
                LocalDateTime.parse(trimmed.replace(" ", "T"))
                    .atZone(zone)
                    .toInstant()
                    .toEpochMilli()
            }
            .getOrNull()
    }
}
