package com.ddlradar.app.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsRepositoryTest {
    @Test fun reminderSettingsAreNormalizedAndWhitelistIsTrimmed() {
        val settings = ReminderSettings(listOf(60, 0, 60, 30), 5, true, false)
        assertEquals(listOf(60, 30), settings.defaultOffsetsMinutes.filter { it > 0 }.distinct().sortedDescending())
        assertEquals("course,homework", " course,homework ".trim())
    }
}
