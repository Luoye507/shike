package com.ddlradar.app.parser

import com.ddlradar.app.data.db.PlatformConfigEntity
import com.ddlradar.app.data.model.PlatformType
import com.ddlradar.app.data.model.TaskType
import java.time.ZoneId

object LocalRuleParser {

    private val GENERIC_BRACKET_TAGS = setOf(
        "作业通知", "课程通知", "系统通知", "教务通知", "重要通知", "群公告",
        "通知", "提醒", "作业提醒", "考试通知", "小程序", "学习通", "雨课堂",
        "超星", "选课通知", "班级通知", "紧急通知"
    )

    private val BOOK_TITLE_REGEX = Regex("""《([^》]{2,30})》""")
    private val BRACKET_TITLE_REGEX = Regex("""【([^】]{2,30})】""")
    private val COURSE_LABEL_REGEX = Regex("""(?:课程名?|科目|所属课程)\s*[:：]\s*([^\n，,。；;]{2,28})""")
    private val LOCATION_LABEL_REGEX = Regex("""(?:地点|教室|考场|提交平台|提交方式|提交至)\s*[:：]\s*([^\n，,。；;]{2,32})""")
    private val CLASSROOM_REGEX = Regex("""((?:[一二三四五六七八九十\d]?教|教[一二三四五六七八九\d]+|实验楼|综合楼|主楼|逸夫楼|教学楼|[A-Z]栋?)\s*[A-Za-z]?\d{2,4})""")
    private val EXTENSION_REGEX = Regex("""(延期至|延期到|推迟至|推迟到|延长至|截止时间改为|截止改为|改期至)""")
    private val LIST_ITEM_MARKER_REGEX = Regex(
        """(?:^|[\n；;])\s*(?:\d{1,2}\s*[.、)）]|[（(]\d{1,2}[)）]|[①②③④⑤⑥⑦⑧⑨⑩]|[一二三四五六七八九十]+[、.]|[-•·]\s+)"""
    )
    private val REQUIREMENT_CLAUSE_REGEX = Regex(
        """([^。\n；;]*?(?:命名|格式|pdf|word|docx|zip|rar|压缩包|学号|姓名|字数|不少于|邮箱|纸质|查重|模板|上传至|提交到|发到|发给)[^。\n；;]*)""",
        RegexOption.IGNORE_CASE
    )

    fun parseMultiple(
        message: IncomingMessage,
        matchedPlatform: MatchedPlatform,
        platforms: List<PlatformConfigEntity> = emptyList(),
        zoneId: ZoneId = ZoneId.of("Asia/Shanghai")
    ): List<LocalParseResult> {
        val content = message.content.trim()
        val (headerContext, rawItems) = splitMultiItems(content)
        if (rawItems.size < 2) {
            return listOf(parse(message, matchedPlatform, zoneId))
        }

        val sharedCourse = extractCourseName(
            message.copy(content = headerContext),
            listOf(message.title, headerContext).filter { it.isNotBlank() }.joinToString("\n")
        )

        val parsedItems = rawItems.mapNotNull { itemText ->
            val itemMessage = message.copy(content = itemText)
            val itemMatched = if (platforms.isNotEmpty() && message.forcedPlatformId == null) {
                PlatformMatcher.match(itemMessage, platforms).takeIf { it.platform != null } ?: matchedPlatform
            } else {
                matchedPlatform
            }
            val result = parse(itemMessage, itemMatched, zoneId)
            val hasSignal = result.parsedDateTime != null || result.taskType != TaskType.OTHER
            if (!hasSignal) return@mapNotNull null

            val resolvedCourse = if (result.courseName == "未分类课程" && sharedCourse != "未分类课程") {
                sharedCourse
            } else {
                result.courseName
            }
            result.copy(courseName = resolvedCourse, matchedPlatformOverride = itemMatched)
        }

        return if (parsedItems.size >= 2) {
            parsedItems
        } else {
            listOf(parse(message, matchedPlatform, zoneId))
        }
    }

    internal fun splitMultiItems(content: String): Pair<String, List<String>> {
        val matches = LIST_ITEM_MARKER_REGEX.findAll(content).toList()
        if (matches.size < 2) return "" to emptyList()

        val header = content.substring(0, matches.first().range.first).trim()
        val items = matches.mapIndexedNotNull { idx, match ->
            val start = match.range.last + 1
            val end = if (idx + 1 < matches.size) matches[idx + 1].range.first else content.length
            if (start >= end) null else content.substring(start, end).trim()
        }.filter { it.length >= 4 }

        return header to items
    }

    fun parse(
        message: IncomingMessage,
        matchedPlatform: MatchedPlatform,
        zoneId: ZoneId = ZoneId.of("Asia/Shanghai")
    ): LocalParseResult {
        val fullText = message.combinedText()
        val parsedDateTime = ChineseDateTimeParser.parse(message.content.ifBlank { fullText }, message.postedAtMillis, zoneId)
        val courseName = extractCourseName(message, fullText)
        val taskType = detectTaskType(fullText)
        val locationOrPlatform = extractLocationOrPlatform(fullText, matchedPlatform)
        val requirement = extractSubmissionRequirement(fullText)
        val title = buildCleanTitle(message, fullText, courseName, taskType)
        val isExtension = EXTENSION_REGEX.containsMatchIn(fullText)

        val platform = matchedPlatform.platform
        val isStructuredTeachingApp = platform != null &&
            platform.type == PlatformType.NATIVE_APP &&
            !platform.isChatApp

        val isLongOrMessyChat = (platform?.isChatApp == true || message.isManualInput) &&
            (fullText.length > 90 || fullText.count { it == '\n' } >= 2 || courseName == "未分类课程")

        val confidence = when {
            parsedDateTime != null &&
                parsedDateTime.isExactTime &&
                courseName != "未分类课程" &&
                isStructuredTeachingApp &&
                fullText.length <= 220 -> ParseConfidence.HIGH

            parsedDateTime != null &&
                parsedDateTime.isExactTime &&
                BOOK_TITLE_REGEX.containsMatchIn(fullText) &&
                !isLongOrMessyChat &&
                fullText.length <= 160 -> ParseConfidence.HIGH

            parsedDateTime != null || taskType != TaskType.OTHER -> ParseConfidence.MEDIUM
            else -> ParseConfidence.LOW
        }

        return LocalParseResult(
            courseName = courseName,
            title = title,
            taskType = taskType,
            parsedDateTime = parsedDateTime,
            locationOrPlatform = locationOrPlatform,
            submissionRequirement = requirement,
            extractedUrl = matchedPlatform.effectiveUrl,
            isExtensionUpdate = isExtension,
            confidence = confidence
        )
    }

    private fun extractCourseName(message: IncomingMessage, fullText: String): String {
        BOOK_TITLE_REGEX.find(fullText)?.groupValues?.getOrNull(1)?.trim()?.let {
            if (it.isNotBlank()) return it
        }

        COURSE_LABEL_REGEX.find(fullText)?.groupValues?.getOrNull(1)?.trim()?.let {
            if (it.isNotBlank()) return it
        }

        BRACKET_TITLE_REGEX.findAll(fullText)
            .map { it.groupValues[1].trim() }
            .firstOrNull { tag -> tag.isNotBlank() && tag !in GENERIC_BRACKET_TAGS }
            ?.let { return it }

        // Chat notification title often carries the course group name (e.g. "2026秋-数据结构课程群(56)")
        val titleClean = message.title
            .replace(Regex("""\(\d+\)|（\d+）|\[\d+条\]"""), "")
            .replace(Regex("""(课程群|作业群|通知群|教学群|讨论群|学习群|群聊|班群)$"""), "")
            .trim()
        if (titleClean.length in 2..20 &&
            titleClean !in GENERIC_BRACKET_TAGS &&
            !titleClean.contains("微信") &&
            !titleClean.contains("QQ") &&
            !titleClean.contains("服务通知") &&
            !titleClean.contains("学习通") &&
            !titleClean.contains("雨课堂")
        ) {
            return titleClean
        }

        return "未分类课程"
    }

    private fun detectTaskType(text: String): TaskType {
        val lower = text.lowercase()
        return when {
            listOf("考试", "期中", "期末", "补考", "测验", "小测", "随堂测", "试卷").any { lower.contains(it) } ->
                TaskType.EXAM
            listOf("实验报告", "实验", "上机", "实训").any { lower.contains(it) } ->
                TaskType.LAB
            listOf("答辩", "汇报", "展示", "演讲", "开题").any { lower.contains(it) } ||
                Regex("""(?<![a-z0-9_])(?:ppt|pre)(?![a-z0-9_])""").containsMatchIn(lower) ->
                TaskType.PRESENTATION
            listOf("签到", "考勤", "点名", "打卡", "接龙").any { lower.contains(it) } ->
                TaskType.SIGN_IN
            listOf("表单", "收集表", "问卷", "评教").any { lower.contains(it) } -> TaskType.NOTICE
            listOf("作业", "论文", "报告", "习题", "大作业", "读书笔记", "周报", "提交", "上交", "课设").any { lower.contains(it) } ->
                TaskType.HOMEWORK
            listOf("选课", "退课", "评教", "报名", "通知", "公告", "问卷").any { lower.contains(it) } ->
                TaskType.NOTICE
            else -> TaskType.OTHER
        }
    }

    private fun extractLocationOrPlatform(
        text: String,
        matchedPlatform: MatchedPlatform
    ): String {
        LOCATION_LABEL_REGEX.find(text)?.groupValues?.getOrNull(1)?.trim()?.let {
            if (it.isNotBlank()) return it
        }
        CLASSROOM_REGEX.find(text)?.groupValues?.getOrNull(1)?.trim()?.let {
            if (it.isNotBlank()) return it
        }
        return matchedPlatform.platform?.name ?: ""
    }

    private fun extractSubmissionRequirement(text: String): String {
        val matches = REQUIREMENT_CLAUSE_REGEX.findAll(text)
            .map { it.groupValues[1].trim() }
            .filter { it.length >= 4 }
            .distinct()
            .take(2)
            .toList()
        return matches.joinToString("；").take(140)
    }

    private fun buildCleanTitle(
        message: IncomingMessage,
        fullText: String,
        courseName: String,
        taskType: TaskType
    ): String {
        val base = message.content.ifBlank { fullText }
            .replace(Regex("""https?://\S+|weixin://\S+|alipays://\S+|mqqapi://\S+"""), "")
            .replace(Regex("""@所有人|@全体成员"""), "")
            .replace(Regex("""【[^】]{1,16}】"""), "")
            .replace(Regex("""\[小程序\]"""), "")
            .replace("《$courseName》", "")
            .replace(Regex("""^[^：:\n]{1,12}[:：]\s*(?=@|请|同学|大家|《)"""), "")
            .replace(Regex("""[ \t]+"""), " ")
            .trim()

        val firstClause = base.split('。', '\n', '！', '!', '；', ';')
            .map { it.trim() }
            .firstOrNull { it.length >= 4 }
            ?: base

        val withoutGreeting = firstClause.replace(
            Regex("""^(?:同学们?|各位同学|大家)(?:大家)?好?[，,：:\s]+"""), ""
        )
        val cleaned = withoutGreeting.trimStart('：', ':', '，', ',', '-', '—').trim()
        return when {
            cleaned.length in 3..42 -> cleaned
            cleaned.length > 42 -> cleaned.take(40) + "…"
            courseName != "未分类课程" -> "$courseName ${taskType.label}"
            else -> "待办${taskType.label}"
        }
    }
}
