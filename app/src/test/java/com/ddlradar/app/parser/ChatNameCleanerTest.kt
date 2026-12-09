package com.ddlradar.app.parser

import org.junit.Assert.assertEquals
import org.junit.Test

class ChatNameCleanerTest {
    @Test fun stripsUnreadCountsWithoutChangingTheChatName() {
        mapOf(
            "软件工程课程群 (3条新消息)" to "软件工程课程群",
            "软件工程课程群（5条）" to "软件工程课程群",
            "软件工程课程群(12)" to "软件工程课程群",
            "[2条] 张老师" to "张老师",
            "[5条消息] 2024级计科班群" to "2024级计科班群",
            " [2条] 张老师（3条新消息） " to "张老师"
        ).forEach { (raw, expected) -> assertEquals(raw, expected, ChatNameCleaner.clean(raw)) }
    }

    @Test fun rejectsApplicationNamesAndMessageSummaries() {
        listOf("微信", "QQ", "钉钉", "企业微信", "飞书", "TIM", "新消息", "收到新消息",
            "微信 (3条新消息)", "[5条消息] QQ", "收到3条新消息", "", "   ")
            .forEach { assertEquals(it, "", ChatNameCleaner.clean(it)) }
        assertEquals("", ChatNameCleaner.clean("自定义聊天应用（3条）", "自定义聊天应用"))
    }

    @Test fun preservesCleanNamesAndMeaningfulParentheses() {
        listOf("2024级计科班群", "张老师", "软件工程（周三班）", "软件工程(2024级)")
            .forEach { assertEquals(it, ChatNameCleaner.clean(it, "微信")) }
    }
}
