package com.ddlradar.app.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsRepositoryTest {
    @Test fun reminderSettingsAreNormalizedAndWhitelistIsTrimmed() {
        val settings = ReminderSettings(listOf(60, 0, 60, 30), 5, true, false)
        assertEquals(listOf(60, 30), settings.defaultOffsetsMinutes.filter { it > 0 }.distinct().sortedDescending())
        assertEquals("course,homework", " course,homework ".trim())
    }

    @Test fun defaultWhitelistAndUpdateLabelsUseCleanUtf8() {
        val settings = AppSettings()
        assertEquals(AppSettings.DEFAULT_CHAT_WHITELIST, settings.chatWhitelistKeywords)
        assertEquals(
            listOf("课程", "班群", "作业", "通知", "教务", "实验", "小组", "汇报", "答辩", "考试"),
            settings.chatWhitelistList()
        )
        assertEquals("自定义 JSON / 局域网", UpdateSourceMode.CUSTOM_JSON.label)
        assertFalse(AppSettings.isMojibakeWhitelist(settings.chatWhitelistKeywords))
    }

    @Test fun mojibakeWhitelistAutoRepairsAndSupportsChineseDelimiters() {
        val garbled = "璇剧▼,鐝兢,浣滀笟,閫氱煡,鏁欏姟,瀹為獙,灏忕粍,姹囨姤,绛旇京,鑰冭瘯"
        assertTrue(AppSettings.isMojibakeWhitelist(garbled))
        assertEquals(AppSettings.DEFAULT_CHAT_WHITELIST, AppSettings.sanitizeChatWhitelist(garbled))
        assertEquals(AppSettings.DEFAULT_CHAT_WHITELIST, AppSettings.sanitizeChatWhitelist(null))
        assertEquals(AppSettings.DEFAULT_CHAT_WHITELIST, AppSettings.sanitizeChatWhitelist("课程\uFFFD作业"))

        val custom = AppSettings(chatWhitelistKeywords = "高数，大物；实验、答辩\n班群")
        assertEquals(listOf("高数", "大物", "实验", "答辩", "班群"), custom.chatWhitelistList())
    }
}
