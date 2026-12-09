package com.ddlradar.app.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ChineseDateTimeParserTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    // Anchor: Sunday, 2026-12-06 14:00:00 +08:00
    private val refMillis = ZonedDateTime.of(2026, 12, 6, 14, 0, 0, 0, zone)
        .toInstant().toEpochMilli()

    private fun toLocal(millis: Long): LocalDateTime =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime()

    @Test
    fun parsesAbsoluteIsoDateTime() {
        val result = ChineseDateTimeParser.parse(
            "【作业通知】《数据结构》第3次作业，截止时间：2026-12-10 23:59",
            refMillis,
            zone
        )
        assertNotNull(result)
        assertEquals(LocalDateTime.of(2026, 12, 10, 23, 59), toLocal(result!!.epochMillis))
        assertTrue(result.isExactTime)
    }

    @Test
    fun prioritizesDeadlineAnchorOverPublishDate() {
        val result = ChineseDateTimeParser.parse(
            "12月6日发布，请各位同学务必于12月12日晚上8点半前提交实验报告",
            refMillis,
            zone
        )
        assertNotNull(result)
        assertEquals(LocalDateTime.of(2026, 12, 12, 20, 30), toLocal(result!!.epochMillis))
    }

    @Test
    fun parsesRelativeTonightAndTomorrow() {
        val tonight = ChineseDateTimeParser.parse("今晚22点前学习通签到", refMillis, zone)
        assertNotNull(tonight)
        assertEquals(LocalDateTime.of(2026, 12, 6, 22, 0), toLocal(tonight!!.epochMillis))

        val tomorrowEvening = ChineseDateTimeParser.parse("明晚8点提交作业", refMillis, zone)
        assertNotNull(tomorrowEvening)
        assertEquals(LocalDateTime.of(2026, 12, 7, 20, 0), toLocal(tomorrowEvening!!.epochMillis))

        val tonightDefault = ChineseDateTimeParser.parse("今晚前把问卷填完", refMillis, zone)
        assertNotNull(tonightDefault)
        assertEquals(LocalDateTime.of(2026, 12, 6, 23, 59), toLocal(tonightDefault!!.epochMillis))
    }

    @Test
    fun parsesNextWeekdayAndAfternoonChineseNumeral() {
        // Ref is Sunday 2026-12-06 -> Monday of this week is 2026-11-30, next Wednesday is 2026-12-09
        val result = ChineseDateTimeParser.parse("下周三下午三点半在教三201答辩", refMillis, zone)
        assertNotNull(result)
        assertEquals(LocalDateTime.of(2026, 12, 9, 15, 30), toLocal(result!!.epochMillis))
    }

    @Test
    fun rollsMonthDayIntoNextYearWhenFarInPast() {
        val result = ChineseDateTimeParser.parse("期末论文截止时间：1月5日 23:59", refMillis, zone)
        assertNotNull(result)
        assertEquals(LocalDateTime.of(2027, 1, 5, 23, 59), toLocal(result!!.epochMillis))
    }

    @Test
    fun parsesWeekdayBeforeAndDeadlineAfterExpression() {
        val before = ChineseDateTimeParser.parse("本周五前交实验报告", refMillis, zone)
        assertNotNull(before)
        assertEquals(LocalDateTime.of(2026, 12, 4, 23, 59), toLocal(before!!.epochMillis))

        val after = ChineseDateTimeParser.parse("12月12日截止", refMillis, zone)
        assertNotNull(after)
        assertEquals(LocalDateTime.of(2026, 12, 12, 23, 59), toLocal(after!!.epochMillis))
    }

    @Test
    fun extensionWinsAndDateDoesNotPickPublicationClock() {
        val extension = ChineseDateTimeParser.parse("原截止12月8日23:59，延期至12月12日", refMillis, zone)
        assertNotNull(extension)
        assertEquals(LocalDateTime.of(2026, 12, 12, 23, 59), toLocal(extension!!.epochMillis))

        val publication = ChineseDateTimeParser.parse("12月6日发布，请12月12日截止", refMillis, zone)
        assertNotNull(publication)
        assertEquals(LocalDateTime.of(2026, 12, 12, 23, 59), toLocal(publication!!.epochMillis))
    }

    @Test
    fun parsesEndOfMonthAndRejectsInvalidDatesAndClockFragments() {
        val end = ChineseDateTimeParser.parse("月底前提交", refMillis, zone)
        assertNotNull(end)
        assertEquals(LocalDateTime.of(2026, 12, 31, 23, 59), toLocal(end!!.epochMillis))
        assertNull(ChineseDateTimeParser.parse("2026年2月30日截止", refMillis, zone))
        assertNull(ChineseDateTimeParser.parse("课程编号2301实验", refMillis, zone))
    }

    @Test
    fun returnsNullWhenNoTemporalExpressionPresent() {
        val result = ChineseDateTimeParser.parse("大家记得带实验指导书去机房", refMillis, zone)
        assertNull(result)
    }
}
