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
        val platform = matched.platform
        val deadline = local.parsedDateTime?.epochMillis ?: defaultFallbackDeadline(message.postedAtMillis)
        val confirmed = local.parsedDateTime != null && local.confidence != ParseConfidence.LOW
        val task = DdlTaskEntity(
            platformId = platform?.id,
            title = local.title,
            courseName = local.courseName,
            taskType = local.taskType,
            deadlineEpochMillis = deadline,
            isDeadlineConfirmed = confirmed,
            locationOrPlatform = local.locationOrPlatform,
            submissionRequirement = local.submissionRequirement,
            sourcePlatformName = platform?.name ?: message.appLabel.ifBlank { "文本识别" },
            sourcePlatformType = platform?.type ?: PlatformType.NATIVE_APP,
            sourcePackageName = platform?.effectiveHostPackage()?.takeIf(String::isNotBlank) ?: message.packageName,
            sourceMiniProgramHost = platform?.hostApp ?: MiniProgramHost.NONE,
            sourceNotificationKey = message.notificationKey,
            sourceChatName = sourceChatName,
            sourceUrl = local.extractedUrl,
            rawMessage = message.combinedText(),
            parseSource = ParseSource.LOCAL_RULE,
            parseConfidence = local.confidence.score,
            status = if (confirmed) TaskStatus.PENDING else TaskStatus.NEEDS_REVIEW,
            strongReminderEnabled = settings.reminderSettings.globalStrongReminderEnabled
        )
        return ParsedTaskCandidate(task.withCaptureFingerprint(zoneId), local.isExtensionUpdate, note)
    }

    private fun defaultFallbackDeadline(referenceMillis: Long): Long {
        val zdt = Instant.ofEpochMilli(referenceMillis).atZone(zoneId)
        return zdt.plusDays(1).withHour(23).withMinute(59).withSecond(0).withNano(0)
            .toInstant().toEpochMilli()
    }

}

internal fun DdlTaskEntity.withCaptureFingerprint(zone: ZoneId = ZoneId.of("Asia/Shanghai")): DdlTaskEntity {
    val day = Instant.ofEpochMilli(deadlineEpochMillis).atZone(zone).toLocalDate()
    val course = HashingUtils.normalizeForFingerprint(courseName)
    val name = HashingUtils.normalizeForFingerprint(title)
    return copy(dedupFingerprint = HashingUtils.sha256("$course|$name|$day"))
}
