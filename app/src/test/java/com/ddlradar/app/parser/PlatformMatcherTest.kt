package com.ddlradar.app.parser

import com.ddlradar.app.data.db.DefaultPlatformSeeder
import com.ddlradar.app.data.db.PlatformConfigEntity
import com.ddlradar.app.data.model.MiniProgramHost
import com.ddlradar.app.data.model.PlatformType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class PlatformMatcherTest {

    private val customPta = PlatformConfigEntity(
        id = 101L,
        name = "PTA 程序设计",
        type = PlatformType.WEBSITE,
        targetUrlOrScheme = "https://pintia.cn/problem-sets",
        matchKeywords = "PTA,pintia,拼题A"
    )

    private val customMini = PlatformConfigEntity(
        id = 102L,
        name = "校园微服务",
        type = PlatformType.MINI_PROGRAM,
        hostApp = MiniProgramHost.WECHAT,
        targetUrlOrScheme = "https://wxaurl.cn/demo123",
        matchKeywords = "校园微服务,体测预约"
    )

    private val platforms = DefaultPlatformSeeder.defaultPlatforms()
        .mapIndexed { idx, p -> p.copy(id = idx + 1L) } + listOf(customPta, customMini)

    @Test
    fun elevatesWeChatNotificationToCustomMiniProgram() {
        val msg = IncomingMessage(
            packageName = "com.tencent.mm",
            appLabel = "微信",
            title = "服务通知",
            content = "[小程序] 校园微服务提醒：体测预约将于明天18:00截止"
        )
        val matched = PlatformMatcher.match(msg, platforms)
        assertNotNull(matched.platform)
        assertEquals(PlatformType.MINI_PROGRAM, matched.platform?.type)
        assertEquals("校园微服务", matched.platform?.name)
        assertEquals("https://wxaurl.cn/demo123", matched.effectiveUrl)
    }

    @Test
    fun matchesCustomWebsiteByDomainAndKeyword() {
        val msg = IncomingMessage(
            packageName = "com.tencent.mobileqq",
            appLabel = "QQ",
            title = "C语言课程群",
            content = "@所有人 请大家本周五23:59前完成 PTA 第五章编程题 https://pintia.cn/problem-sets/9988"
        )
        val matched = PlatformMatcher.match(msg, platforms)
        assertEquals(PlatformType.WEBSITE, matched.platform?.type)
        assertEquals("PTA 程序设计", matched.platform?.name)
        assertEquals("https://pintia.cn/problem-sets/9988", matched.effectiveUrl)
    }

    @Test
    fun matchesNativeAppByPackageName() {
        val msg = IncomingMessage(
            packageName = "com.chaoxing.mobile",
            appLabel = "学习通",
            title = "作业通知",
            content = "《操作系统》实验二已发布，截止时间 2026-12-11 23:59"
        )
        val matched = PlatformMatcher.match(msg, platforms)
        assertEquals("学习通", matched.platform?.name)
        assertEquals(PlatformType.NATIVE_APP, matched.platform?.type)
    }

    @Test
    fun matchesDomainAtSubdomainBoundaryWithoutMatchingHostLookalike() {
        val subdomain = IncomingMessage(content = "提交链接 https://foo.pintia.cn/task/2")
        assertEquals("PTA 程序设计", PlatformMatcher.match(subdomain, platforms).platform?.name)

        val lookalike = IncomingMessage(content = "提交链接 https://notpintia.cn/task/2")
        assertEquals(null, PlatformMatcher.match(lookalike, platforms).platform)
    }
}
