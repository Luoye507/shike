package com.ddlradar.app.reminder

import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderSchedulerTest {
    @Test fun exactAlarmAvailableUsesExactStrategy() {
        var exactCalls = 0
        var fallbackCalls = 0
        val outcome = executeAlarmSchedule(
            triggerAtMillis = 2_000L,
            nowMillis = 1_000L,
            canScheduleExact = { true },
            scheduleExact = { exactCalls++ },
            scheduleInexact = { fallbackCalls++ },
            onWarning = { _, _ -> }
        )

        assertEquals(AlarmScheduleOutcome.Exact, outcome)
        assertEquals(1, exactCalls)
        assertEquals(0, fallbackCalls)
    }

    @Test fun missingExactPermissionFallsBackToInexact() {
        var fallbackCalls = 0
        val outcome = executeAlarmSchedule(
            triggerAtMillis = 2_000L,
            nowMillis = 1_000L,
            canScheduleExact = { false },
            scheduleExact = { error("exact scheduling must not run") },
            scheduleInexact = { fallbackCalls++ },
            onWarning = { _, _ -> }
        )

        assertEquals(AlarmScheduleOutcome.InexactFallback, outcome)
        assertEquals(1, fallbackCalls)
    }

    @Test fun exactSecurityFailureUsesInexactFallback() {
        var fallbackCalls = 0
        val outcome = executeAlarmSchedule(
            triggerAtMillis = 2_000L,
            nowMillis = 1_000L,
            canScheduleExact = { true },
            scheduleExact = { throw SecurityException("permission revoked") },
            scheduleInexact = { fallbackCalls++ },
            onWarning = { _, _ -> }
        )

        assertEquals(AlarmScheduleOutcome.InexactFallback, outcome)
        assertEquals(1, fallbackCalls)
    }

    @Test fun inexactFailureIsReportedInsteadOfSwallowed() {
        val outcome = executeAlarmSchedule(
            triggerAtMillis = 2_000L,
            nowMillis = 1_000L,
            canScheduleExact = { false },
            scheduleExact = { error("exact scheduling must not run") },
            scheduleInexact = { throw IllegalStateException("alarm service unavailable") },
            onWarning = { _, _ -> }
        )

        assertEquals(AlarmScheduleOutcome.Failed("java.lang.IllegalStateException: alarm service unavailable"), outcome)
    }

    @Test fun expiredAlarmIsSkipped() {
        val outcome = executeAlarmSchedule(
            triggerAtMillis = 1_000L,
            nowMillis = 1_000L,
            canScheduleExact = { error("expired alarm must not check permission") },
            scheduleExact = { error("expired alarm must not be scheduled") },
            scheduleInexact = { error("expired alarm must not be scheduled") },
            onWarning = { _, _ -> }
        )

        assertEquals(AlarmScheduleOutcome.Expired, outcome)
    }

    @Test fun snoozeUsesPositiveMinuteCount() {
        assertEquals(60_000L, snoozeDelayMillis(1))
        assertEquals(900_000L, snoozeDelayMillis(15))
    }
}
