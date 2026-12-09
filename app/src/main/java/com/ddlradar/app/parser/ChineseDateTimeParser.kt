package com.ddlradar.app.parser

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

object ChineseDateTimeParser {

    private val DEADLINE_ANCHOR_REGEX = Regex(
        """(截止时间|截止日期|截止至|截止到|截止|延期至|延期到|推迟至|推迟到|延长至|改为|请于|请在|最晚|务必于)([^\n。；！!]{0,40})"""
    )

    private val FULL_DATE_REGEX = Regex(
        """(?<!\d)(20\d{2})\s*[-/.年]\s*(\d{1,2})\s*[-/.月]\s*(\d{1,2})\s*[日号]?"""
    )

    private val MONTH_DAY_REGEX = Regex(
        """(?<![\d./-])(\d{1,2})\s*(?:月|/|\.)(\d{1,2})\s*[日号]?(?!\d)"""
    )

    private val DAY_ONLY_REGEX = Regex(
        """(?<![\d月/.-])(?:本月|这月)?(\d{1,2})\s*[号日]"""
    )

    private val RELATIVE_DAY_REGEX = Regex(
        """(大后天|后天|明天|明日|明早|明晚|今天|今日|今晚|今夜)"""
    )

    private val WEEKDAY_REGEX = Regex(
        """(下下周|下周|下星期|下礼拜|本周|这周|本星期|这星期|周|星期|礼拜)([一二三四五六日天1-7])(?:前|以前)?"""
    )

    private val CLOCK_COLON_REGEX = Regex(
        """(?<![\d:：])(凌晨|早上|早|上午|中午|下午|傍晚|晚上|晚|今晚|明晚)?\s*(\d{1,2})\s*[:：]\s*(\d{2})(?!\d)"""
    )

    private val CLOCK_CHINESE_REGEX = Regex(
        """(?<!\d)(凌晨|早上|早|上午|中午|下午|傍晚|晚上|晚|今晚|明晚)?\s*(\d{1,2}|[一二三四五六七八九十两零]{1,3})\s*(?:点|时(?!间))(半|整|一刻|三刻|(\d{1,2})\s*分?)?"""
    )

    private val DAY_SPAN_REGEX = Regex(
        """(?<!\d)(\d{1,2}|[一二三四五六七八九十两]{1,3})\s*(天|周|个星期|个礼拜)(?:之内|以内|内|后|之后|以后)"""
    )

    private val HOUR_SPAN_REGEX = Regex(
        """(?<!\d)(\d{1,2}|[一二三四五六七八九十两半]{1,3})\s*个?\s*小时(?:之内|以内|内|后|之后|以后)"""
    )

    private val NEXT_MONTH_DAY_REGEX = Regex(
        """下个?月(?:的)?\s*(\d{1,2})\s*[号日]"""
    )

    private val EVENING_PERIODS = setOf("下午", "傍晚", "晚上", "晚", "今晚", "明晚")

    fun parse(
        text: String,
        referenceTimeMillis: Long,
        zoneId: ZoneId = ZoneId.of("Asia/Shanghai")
    ): ParsedDateTime? {
        val refZdt = Instant.ofEpochMilli(referenceTimeMillis).atZone(zoneId)

        // Extensions supersede the old deadline, including dates in the same clause.
        val extension = Regex("""(?:延期至|延期到|推迟至|推迟到|延长至|截止时间改为|截止改为)([^。；;\n]+)""")
            .findAll(text).lastOrNull()
        if (extension != null) return parseFromSegment(extension.groupValues[1], refZdt, zoneId)

        // Prefer explicit deadlines over publication dates.
        for (anchor in DEADLINE_ANCHOR_REGEX.findAll(text)) {
            parseFromSegment(text.substring(anchor.range.first), refZdt, zoneId)?.let { return it }
            val preceding = text.substring(0, anchor.range.first)
                .substringAfterLast('\n').substringAfterLast('。').substringAfterLast('；')
                .substringAfterLast('，').substringAfterLast(',')
            parseFromSegment(preceding, refZdt, zoneId)?.let { return it }
        }

        // Also check clauses preceding "前" (e.g. "本周五晚上8点前提交")
        val beforePattern = Regex("""([^\n，,。；！!]{2,40})(?:之?前|以前)(?:提交|上交|交|完成|截止|发)?""")
        for (match in beforePattern.findAll(text)) {
            parseFromSegment(match.groupValues[1], refZdt, zoneId)?.let { return it }
        }

        // Fallback to scanning full text
        return parseFromSegment(text, refZdt, zoneId)
    }

    private fun parseFromSegment(
        segment: String,
        refZdt: ZonedDateTime,
        zoneId: ZoneId
    ): ParsedDateTime? {
        val refDate = refZdt.toLocalDate()
        var resolvedDate: LocalDate? = null
        var dateMatchedText = ""
        var dateConfidence = 0.0f
        var impliedPeriod: String? = null
        var dateEnd = 0

        // 1. Full YYYY-MM-DD / YYYY年M月D日
        FULL_DATE_REGEX.find(segment)?.let { m ->
            val y = m.groupValues[1].toIntOrNull()
            val mo = m.groupValues[2].toIntOrNull()
            val d = m.groupValues[3].toIntOrNull()
            if (y != null && mo in 1..12 && d in 1..31) {
                resolvedDate = runCatching { LocalDate.of(y, mo!!, d!!) }.getOrNull()
                if (resolvedDate != null) {
                    dateMatchedText = m.value
                    dateEnd = m.range.last + 1
                    dateConfidence = 0.96f
                }
            }
            if (resolvedDate == null) return null
        }

        // 2. Month-Day (12月10日 / 12/10 / 12.10)
        if (resolvedDate == null) {
            MONTH_DAY_REGEX.find(segment)?.let { m ->
                val mo = m.groupValues[1].toIntOrNull()
                val d = m.groupValues[2].toIntOrNull()
                if (mo != null && d != null && mo in 1..12 && d in 1..31) {
                    var candidate = runCatching { LocalDate.of(refDate.year, mo, d) }.getOrNull()
                    if (candidate != null && candidate.isBefore(refDate.minusDays(30))) {
                        candidate = runCatching { LocalDate.of(refDate.year + 1, mo, d) }.getOrNull()
                    }
                    if (candidate != null) {
                        resolvedDate = candidate
                        dateMatchedText = m.value
                        dateEnd = m.range.last + 1
                        dateConfidence = 0.90f
                    }
                }
                if (resolvedDate == null) return null
            }
        }

        // 3. Relative day (今天/今晚/明天/明晚/后天/大后天)
        if (resolvedDate == null) {
            RELATIVE_DAY_REGEX.find(segment)?.let { m ->
                val token = m.groupValues[1]
                val offset = when (token) {
                    "今天", "今日", "今晚", "今夜" -> 0L
                    "明天", "明日", "明早", "明晚" -> 1L
                    "后天" -> 2L
                    "大后天" -> 3L
                    else -> 0L
                }
                if (token == "今晚" || token == "今夜" || token == "明晚") impliedPeriod = "晚上"
                if (token == "明早") impliedPeriod = "早上"
                resolvedDate = refDate.plusDays(offset)
                dateMatchedText = token
                dateEnd = m.range.last + 1
                dateConfidence = 0.90f
            }
        }

        // 4. Weekday (本周五/下周三/周日)
        if (resolvedDate == null) {
            WEEKDAY_REGEX.find(segment)?.let { m ->
                val prefix = m.groupValues[1]
                val dayChar = m.groupValues[2]
                val targetDow = parseDayOfWeek(dayChar)
                if (targetDow != null) {
                    val currentDowVal = refDate.dayOfWeek.value
                    val targetDowVal = targetDow.value
                    val mondayOfThisWeek = refDate.minusDays((currentDowVal - 1).toLong())
                    resolvedDate = when {
                        prefix.startsWith("下下") -> mondayOfThisWeek.plusDays(14L + (targetDowVal - 1))
                        prefix.startsWith("下") -> mondayOfThisWeek.plusDays(7L + (targetDowVal - 1))
                        prefix.startsWith("本") || prefix.startsWith("这") ->
                            mondayOfThisWeek.plusDays((targetDowVal - 1).toLong())
                        else -> {
                            val diff = targetDowVal - currentDowVal
                            if (diff >= 0) refDate.plusDays(diff.toLong())
                            else refDate.plusDays((diff + 7).toLong())
                        }
                    }
                    dateMatchedText = m.value
                    dateEnd = m.range.last + 1
                    dateConfidence = 0.88f
                }
            }
        }

        // 5. Relative span (3天内 / 一周后 / 两个星期内)
        if (resolvedDate == null) {
            DAY_SPAN_REGEX.find(segment)?.let { m ->
                val n = parseChineseOrArabicInt(m.groupValues[1])
                if (n != null && n in 1..60) {
                    val days = if (m.groupValues[2] == "天") n.toLong() else n * 7L
                    resolvedDate = refDate.plusDays(days)
                    dateMatchedText = m.value
                    dateEnd = m.range.last + 1
                    dateConfidence = 0.82f
                }
            }
        }

        // 6. Next month day (下个月5号 / 下月15日)
        if (resolvedDate == null) {
            NEXT_MONTH_DAY_REGEX.find(segment)?.let { m ->
                val d = m.groupValues[1].toIntOrNull()
                if (d != null && d in 1..31) {
                    val nextMonth = refDate.plusMonths(1)
                    val candidate = runCatching { LocalDate.of(nextMonth.year, nextMonth.month, d) }.getOrNull()
                    if (candidate != null) {
                        resolvedDate = candidate
                        dateMatchedText = m.value
                        dateEnd = m.range.last + 1
                        dateConfidence = 0.86f
                    }
                }
            }
        }

        // 7. Day-only (本月15日 / 15号)
        if (resolvedDate == null) {
            DAY_ONLY_REGEX.find(segment)?.let { m ->
                val d = m.groupValues[1].toIntOrNull()
                if (d != null && d in 1..31) {
                    var candidate = runCatching { LocalDate.of(refDate.year, refDate.month, d) }.getOrNull()
                    if (candidate != null && candidate.isBefore(refDate) &&
                        !m.value.startsWith("本月") && !m.value.startsWith("这月")) {
                        val nextMonth = refDate.plusMonths(1)
                        candidate = runCatching { LocalDate.of(nextMonth.year, nextMonth.month, d) }.getOrNull()
                    }
                    if (candidate != null) {
                        resolvedDate = candidate
                        dateMatchedText = m.value
                        dateEnd = m.range.last + 1
                        dateConfidence = 0.80f
                    }
                }
            }
        }

        if (resolvedDate == null && segment.contains("月底")) {
            resolvedDate = refDate.withDayOfMonth(refDate.lengthOfMonth())
            dateMatchedText = "月底"
            dateConfidence = 0.84f
            dateEnd = segment.indexOf("月底") + 2
        }

        if (resolvedDate == null && segment.contains("周末")) {
            val idx = segment.indexOf("周末")
            val isNextWeek = idx > 0 && segment[idx - 1] == '下'
            val mondayOfThisWeek = refDate.minusDays((refDate.dayOfWeek.value - 1).toLong())
            resolvedDate = mondayOfThisWeek.plusDays(if (isNextWeek) 13L else 6L)
            dateMatchedText = if (isNextWeek) "下周末" else "周末"
            dateConfidence = 0.80f
            dateEnd = idx + 2
        }

        // Never attach an earlier publication clock to the selected date.
        val timeSegment = segment.substring(dateEnd).substringBefore('，').substringBefore(',')
        val parsedTime = parseClockTime(timeSegment, impliedPeriod)
        if (parsedTime == null && (CLOCK_COLON_REGEX.containsMatchIn(timeSegment) ||
                CLOCK_CHINESE_REGEX.containsMatchIn(timeSegment))) return null

        if (resolvedDate == null && parsedTime == null) {
            return parseHourSpan(segment, refZdt)
        }

        val finalDate = resolvedDate ?: run {
            val t = parsedTime!!.time
            if (parsedTime.nextDay) {
                refDate
            } else {
                val todayCandidate = ZonedDateTime.of(refDate, t, zoneId)
                if (todayCandidate.isAfter(refZdt)) refDate else refDate.plusDays(1)
            }
        }

        val (finalTime, timeText, isExact) = when {
            parsedTime != null -> Triple(parsedTime.time, parsedTime.text, true)
            impliedPeriod == "早上" -> Triple(LocalTime.of(9, 0), "", false)
            segment.contains("中午") -> Triple(LocalTime.of(12, 0), "中午", false)
            segment.contains("上午") -> Triple(LocalTime.of(12, 0), "上午", false)
            segment.contains("下午") -> Triple(LocalTime.of(18, 0), "下午", false)
            else -> Triple(LocalTime.of(23, 59), "", false)
        }

        val finalZdt = ZonedDateTime.of(
            if (parsedTime?.nextDay == true) finalDate.plusDays(1) else finalDate, finalTime, zoneId
        )
        val combinedMatch = listOf(dateMatchedText, timeText)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { segment.take(16) }

        val finalConfidence = when {
            resolvedDate != null && isExact -> (dateConfidence + 0.04f).coerceAtMost(0.98f)
            resolvedDate != null -> (dateConfidence - 0.08f).coerceAtLeast(0.72f)
            else -> 0.68f
        }

        return ParsedDateTime(
            epochMillis = finalZdt.toInstant().toEpochMilli(),
            matchedText = combinedMatch,
            isExactTime = isExact,
            confidence = finalConfidence
        )
    }

    private data class ClockTime(val time: LocalTime, val text: String, val nextDay: Boolean = false)

    private fun parseHourSpan(segment: String, refZdt: ZonedDateTime): ParsedDateTime? {
        val m = HOUR_SPAN_REGEX.find(segment) ?: return null
        val token = m.groupValues[1]
        val minutes = when (token) {
            "半" -> 30L
            else -> (parseChineseOrArabicInt(token) ?: return null).toLong() * 60L
        }
        if (minutes <= 0L || minutes > 72L * 60L) return null
        return ParsedDateTime(
            epochMillis = refZdt.plusMinutes(minutes).toInstant().toEpochMilli(),
            matchedText = m.value,
            isExactTime = true,
            confidence = 0.78f
        )
    }

    /** 晚上12点 / 今晚零点 / 晚上12:30 等表达在中文语境下均指当天午夜（次日 0 点前后）。 */
    private fun eveningMidnightOrNull(rawHour: Int, minute: Int, period: String, text: String): ClockTime? {
        if (period !in EVENING_PERIODS) return null
        if (rawHour != 12 && rawHour != 0) return null
        if (minute !in 0..59) return null
        return ClockTime(LocalTime.of(0, minute), text, nextDay = true)
    }

    private fun parseClockTime(
        segment: String,
        impliedPeriod: String?
    ): ClockTime? {
        CLOCK_COLON_REGEX.find(segment)?.let { m ->
            val period = m.groupValues[1].ifBlank { impliedPeriod.orEmpty() }
            val rawHour = m.groupValues[2].toIntOrNull() ?: return@let
            val minute = m.groupValues[3].toIntOrNull() ?: return@let
            if (rawHour == 24 && minute == 0 && period.isBlank()) {
                return ClockTime(LocalTime.MIDNIGHT, m.value.trim(), nextDay = true)
            }
            eveningMidnightOrNull(rawHour, minute, period, m.value.trim())?.let { return it }
            val hour = adjustHourForPeriod(rawHour, period)
            if (hour in 0..23 && minute in 0..59) {
                return ClockTime(LocalTime.of(hour, minute), m.value.trim())
            }
        }

        CLOCK_CHINESE_REGEX.find(segment)?.let { m ->
            val period = m.groupValues[1].ifBlank { impliedPeriod.orEmpty() }
            val rawHour = parseChineseOrArabicInt(m.groupValues[2]) ?: return@let
            val minutePart = m.groupValues[3]
            val minute = when {
                minutePart == "半" -> 30
                minutePart == "一刻" -> 15
                minutePart == "三刻" -> 45
                m.groupValues[4].isNotBlank() -> m.groupValues[4].toInt()
                else -> 0
            }
            val hour = adjustHourForPeriod(rawHour, period)
            if (rawHour == 24 && minute == 0 && period.isBlank()) {
                return ClockTime(LocalTime.MIDNIGHT, m.value.trim(), nextDay = true)
            }
            eveningMidnightOrNull(rawHour, minute, period, m.value.trim())?.let { return it }
            if (hour in 0..23 && minute in 0..59) {
                return ClockTime(LocalTime.of(hour, minute), m.value.trim())
            }
        }

        return null
    }

    private fun adjustHourForPeriod(hour: Int, period: String): Int {
        return when (period) {
            "下午", "傍晚", "晚上", "晚", "今晚", "明晚" -> if (hour in 1..11) hour + 12 else hour
            "中午" -> if (hour in 1..5) hour + 12 else hour
            "凌晨" -> if (hour == 12) 0 else hour
            else -> hour
        }
    }

    private fun parseDayOfWeek(ch: String): DayOfWeek? = when (ch) {
        "一", "1" -> DayOfWeek.MONDAY
        "二", "2" -> DayOfWeek.TUESDAY
        "三", "3" -> DayOfWeek.WEDNESDAY
        "四", "4" -> DayOfWeek.THURSDAY
        "五", "5" -> DayOfWeek.FRIDAY
        "六", "6" -> DayOfWeek.SATURDAY
        "日", "天", "7" -> DayOfWeek.SUNDAY
        else -> null
    }

    private fun parseChineseOrArabicInt(token: String): Int? {
        token.toIntOrNull()?.let { return it }
        val map = mapOf(
            '零' to 0, '一' to 1, '二' to 2, '两' to 2, '三' to 3, '四' to 4,
            '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9
        )
        return when {
            token == "十" -> 10
            token.startsWith("十") && token.length == 2 -> 10 + (map[token[1]] ?: return null)
            token.endsWith("十") && token.length == 2 -> (map[token[0]] ?: return null) * 10
            token.length == 3 && token[1] == '十' ->
                (map[token[0]] ?: return null) * 10 + (map[token[2]] ?: return null)
            token.length == 1 -> map[token[0]]
            else -> null
        }
    }
}
