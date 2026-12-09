package com.ddlradar.app.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CountdownFormatterTest {
    private val now = 1_700_000_000_000L

    @Test fun formatsDaysHoursMinutesAndSeconds() {
        assertEquals("剩 1天2小时", CountdownFormatter.formatRemainingShort(now + 93_600_000L, now))
        assertEquals("剩 2小时30分", CountdownFormatter.formatRemainingShort(now + 9_000_000L, now))
        assertEquals("剩 30分钟", CountdownFormatter.formatRemainingShort(now + 1_800_000L, now))
        assertEquals("00:00:30", CountdownFormatter.formatDetailedCountdown(now + 30_000L, now))
    }

    @Test fun formatsOverdueAndStopsRefreshingAfterDeadline() {
        assertEquals("已逾期", CountdownFormatter.formatLiveCountdown(now - 1L, now))
        assertNull(CountdownFormatter.nextRefreshDelayMillis(now, now))
    }

    @Test fun alignsLongAndUrgentRefreshes() {
        assertEquals(25_000L, CountdownFormatter.nextRefreshDelayMillis(now + 2 * 3_600_000L, now + 15_000L))
        assertEquals(985L, CountdownFormatter.nextRefreshDelayMillis(now + 30_000L, now + 15L))
        assertNull(CountdownFormatter.nextRefreshDelayMillis(now - 1L, now))
    }
}
