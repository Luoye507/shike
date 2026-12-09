package com.ddlradar.app.parser

import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.db.PlatformConfigEntity
import com.ddlradar.app.data.model.MiniProgramHost
import com.ddlradar.app.data.model.ParseSource
import com.ddlradar.app.data.model.PlatformType
import com.ddlradar.app.data.model.TaskStatus
import com.ddlradar.app.data.prefs.AppSettings
import java.time.Instant
import java.time.ZoneId

class HybridExtractionPipeline(
    private val zoneId: ZoneId = ZoneId.of("Asia/Shanghai")
) {

    suspend fun extract(
        message: IncomingMessage,
        platforms: List<PlatformConfigEntity>,
        settings: AppSettings
    ): ExtractionOutcome {
        if (message.combinedText().isBlank() ||
            Regex("""^(\[图片]\s*)+$""").matches(message.combinedText().trim())
        ) {
            return ExtractionOutcome.Failed(
                "当前仅支持本地文本识别，请复制通知或截图中的文字后粘贴解析"
            )
        }
        val matched = PlatformMatcher.match(message, platforms)
        val noise = NoiseFilter.evaluate(message, matched, settings.chatWhitelistList())
        if (!noise.passed) return ExtractionOutcome.RejectedByNoise(noise.reason)

        val locals = LocalRuleParser.parseMultiple(message, matched, platforms, zoneId)
            .filter { it.taskType != com.ddlradar.app.data.model.TaskType.OTHER || it.parsedDateTime != null }
        if (locals.isEmpty()) {
            return ExtractionOutcome.RejectedByNoise("本地规则未提取到有效任务或截止时间")
        }
        if (locals.size == 1 && locals.single().parsedDateTime == null &&
            locals.single().confidence == ParseConfidence.LOW && !message.isManualInput) {
            return ExtractionOutcome.RejectedByNoise("本地规则未提取到有效任务或截止时间")
        }
        val sourcePlatform = platforms.firstOrNull { it.packageName.equals(message.packageName, ignoreCase = true) &&
            it.packageName.isNotBlank() }
        val sourceChatName = if (!message.isManualInput && ChatNameCleaner.isChatApp(message.packageName,
                sourcePlatform?.isChatApp == true || matched.platform?.isChatApp == true)) {
            ChatNameCleaner.clean(message.title, message.appLabel)
        } else ""
        return ExtractionOutcome.Success(locals.map { local ->
            buildCandidateFromLocal(
                message = message,
                matched = local.matchedPlatformOverride ?: matched,
                local = local,
                sourceChatName = sourceChatName,
                settings = settings,
                note = if (locals.size > 1) "本地规则批量拆出 ${locals.size} 条 DDL" else "本地规则引擎提取"
            )
        })
    }

    private fun buildCandidateFromLocal(
        message: IncomingMessage,
        matched: MatchedPlatform,
        local: LocalParseResult,
        sourceChatName: String,
        settings: AppSettings,
        note: String = "本地规则引擎提取"
    ): ParsedTaskCandidate {
        val hasDeadline = local.parsedDateTime != null
        val deadlineMillis = local.parsedDateTime?.epochMillis
            ?: defaultFallbackDeadline(message.postedAtMillis)
        val confirmed = hasDeadline && local.confidence != ParseConfidence.LOW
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
            sourceChatName = sourceChatName,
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
        sourceChatName: String,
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
            sourceChatName = sourceChatName,
            sourceUrl = sourceUrl,
            rawMessage = message.combinedText(),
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

}
