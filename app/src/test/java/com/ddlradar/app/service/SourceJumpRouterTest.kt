package com.ddlradar.app.service

import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.db.DefaultPlatformSeeder
import com.ddlradar.app.data.model.PlatformType
import com.ddlradar.app.parser.IncomingMessage
import com.ddlradar.app.parser.PlatformMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceJumpRouterTest {

    @Test fun fallbackSearchPrefersExactChatNameThenValidCourseThenTitle() {
        val task = DdlTaskEntity(title = "实验报告", courseName = "软件工程", deadlineEpochMillis = 1,
            sourcePlatformName = "微信", sourcePackageName = "com.tencent.mm", sourceChatName = " 软件工程课程群 ")
        assertEquals("软件工程课程群", SourceJumpRouter.fallbackSearchHint(task))
        assertEquals("自动复制「软件工程课程群」并打开微信，粘贴搜索直达", SourceJumpRouter.describeJumpCapability(task))
        assertEquals("已复制「软件工程课程群」，请在微信中粘贴搜索直达",
            SourceJumpRouter.chatAssistMessage(SourceJumpRouter.fallbackSearchHint(task), "微信"))
        assertEquals("软件工程", SourceJumpRouter.fallbackSearchHint(task.copy(sourceChatName = "  ")))
        listOf("未分类课程", " 未分类课程 ", "", "  ").forEach { course ->
            val fallback = task.copy(sourceChatName = "", courseName = course)
            assertEquals("实验报告", SourceJumpRouter.fallbackSearchHint(fallback))
            assertEquals("自动复制「实验报告」并打开微信，粘贴搜索直达", SourceJumpRouter.describeJumpCapability(fallback))
        }
        assertEquals("进群交作业", SourceJumpRouter.shortJumpLabel(task.copy(sourcePackageName = "com.ss.android.lark")))
    }

    @Test
    fun homeworkPortalPresetsResolveKnownChineseUniversityPlatforms() {
        val chaoxing = HomeworkPortalPresets.resolve("com.chaoxing.mobile", "学习通")
        assertNotNull(chaoxing)
        assertEquals("https://i.chaoxing.com/", chaoxing?.webHomeworkUrl)

        val ykt = HomeworkPortalPresets.resolve("com.xuetangx.ykt", "雨课堂")
        assertEquals("https://www.yuketang.cn/v2/web/index", ykt?.webHomeworkUrl)

        val hetang = HomeworkPortalPresets.resolve("", "荷塘雨课堂")
        assertEquals("https://pro.yuketang.cn/v2/web/index", hetang?.webHomeworkUrl)

        val mooc = HomeworkPortalPresets.resolve("com.netease.edu.ucmooc", "中国大学MOOC")
        assertEquals("https://www.icourse163.org/home.htm", mooc?.webHomeworkUrl)
    }

    @Test
    fun resolveWebHomeworkUrlPrefersTaskDirectUrlOverPlatformPreset() {
        val taskWithDirectUrl = DdlTaskEntity(
            title = "第5次作业",
            courseName = "高等数学",
            deadlineEpochMillis = System.currentTimeMillis() + 3_600_000L,
            sourcePlatformName = "学习通",
            sourcePackageName = "com.chaoxing.mobile",
            sourceUrl = "https://mooc1.chaoxing.com/work/12345"
        )
        assertEquals(
            "https://mooc1.chaoxing.com/work/12345",
            SourceJumpRouter.resolveWebHomeworkUrl(taskWithDirectUrl)
        )

        val taskWithoutDirectUrl = taskWithDirectUrl.copy(sourceUrl = "")
        assertEquals(
            "https://i.chaoxing.com/",
            SourceJumpRouter.resolveWebHomeworkUrl(taskWithoutDirectUrl)
        )
    }

    @Test
    fun shortJumpLabelMatchesTaskTargetCapability() {
        val wechatTask = DdlTaskEntity(
            title = "实验报告",
            courseName = "数据结构",
            deadlineEpochMillis = System.currentTimeMillis() + 3_600_000L,
            sourcePlatformName = "微信",
            sourcePlatformType = PlatformType.NATIVE_APP,
            sourcePackageName = "com.tencent.mm"
        )
        assertEquals("进群交作业", SourceJumpRouter.shortJumpLabel(wechatTask))

        val directUrlTask = wechatTask.copy(sourceUrl = "https://mooc1.chaoxing.com/work/99")
        assertEquals("作业直链", SourceJumpRouter.shortJumpLabel(directUrlTask))
    }

    @Test
    fun platformMatcherPreservesExtraDeepLinkFromNotificationExtras() {
        val platforms = DefaultPlatformSeeder.defaultPlatforms().mapIndexed { idx, p -> p.copy(id = idx + 1L) }
        val msg = IncomingMessage(
            packageName = "com.chaoxing.mobile",
            title = "作业通知",
            content = "《数据结构》第4章作业明天23:59截止",
            extraDeepLink = "anso://platform/webview?url=https%3A%2F%2Fi.chaoxing.com%2Fwork"
        )
        val matched = PlatformMatcher.match(msg, platforms)
        assertEquals("学习通", matched.platform?.name)
        assertTrue(matched.effectiveUrl.startsWith("anso://platform/webview"))
    }
}
