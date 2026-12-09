package com.ddlradar.app.reminder

import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.model.TaskStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class DailyDigestBuilderTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val now = ZonedDateTime.of(2026, 12, 9, 8, 0, 0, 0, zone).toInstant().toEpochMilli()

    private fun at(day: Int, hour: Int, minute: Int = 0) =
        ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    private fun task(id: Long, title: String, deadline: Long, status: TaskStatus = TaskStatus.PENDING) =
        DdlTaskEntity(id = id, title = title, courseName = "数据结构", deadlineEpochMillis = deadline, status = status)

    @Test fun returnsNullWhenNothingDueSoon() {
        val tasks = listOf(
            task(1, "远期作业", at(15, 23, 59)),
            task(2, "已完成", at(9, 22), TaskStatus.COMPLETED)
        )
        assertNull(DailyDigestBuilder.build(tasks, now, zone))
    }

    @Test fun summarizesTodayTomorrowAndOverdue() {
        val tasks = listOf(
            task(1, "实验报告", at(9, 23, 59)),
            task(2, "随堂测验", at(9, 10)),
            task(3, "课程设计", at(10, 20)),
            task(4, "上周作业", at(8, 23, 59)),
            task(5, "很久以前", at(1, 12))
        )
        val digest = DailyDigestBuilder.build(tasks, now, zone)!!
        assertEquals("今天有 2 项 DDL 截止", digest.title)
        assertEquals("今天 2 项 · 明天 1 项 · 已逾期 1 项", digest.summary)
        assertEquals(4, digest.lines.size)
        assertTrue(digest.lines[0].contains("随堂测验") && digest.lines[0].contains("今天 10:00"))
        assertTrue(digest.lines[2].contains("明天 20:00"))
        assertTrue(digest.lines[3].contains("已逾期"))
    }

    @Test fun tomorrowOnlyTitleAndOverflowLine() {
        val tasks = (1..7).map { task(it.toLong(), "作业$it", at(10, 9 + it)) }
        val digest = DailyDigestBuilder.build(tasks, now, zone)!!
        assertEquals("今天无截止，明天有 7 项 DDL", digest.title)
        assertEquals(6, digest.lines.size)
        assertTrue(digest.lines.last().contains("另有 2 项"))
    }

    @Test fun initialDelayTargetsNextOccurrence() {
        val before = ZonedDateTime.of(2026, 12, 9, 7, 30, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(30L * 60_000L, DailyDigestScheduler.initialDelayMillis(before, 8, zone))
        val after = ZonedDateTime.of(2026, 12, 9, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(24L * 3_600_000L, DailyDigestScheduler.initialDelayMillis(after, 8, zone))
    }
}
