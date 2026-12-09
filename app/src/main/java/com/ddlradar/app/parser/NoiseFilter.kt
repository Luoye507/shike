package com.ddlradar.app.parser

import com.ddlradar.app.data.model.PlatformType

object NoiseFilter {

    private val HARD_REJECT_PATTERNS = listOf(
        Regex("""^\s*(\[(图片|语音|动画表情|视频|表情|文件|位置|语音通话|视频通话|链接|转发消息)\]\s*)+$"""),
        Regex("""(验证码|动态密码|校验码|登录验证|安全码).{0,12}\d{4,6}"""),
        Regex("""\d{4,6}.{0,12}(验证码|动态密码|校验码)"""),
        Regex("""^(收到|好的|谢谢|谢谢老师|老师辛苦了|ok|好的老师|嗯嗯|哈哈+|1|收到啦|明白了)[！!。.~～\s]*$""", RegexOption.IGNORE_CASE),
        Regex("""(扫码登录|异地登录|新设备登录|微信红包|QQ红包|向你转账|已领取你的红包)""")
    )

    private val TASK_KEYWORDS = listOf(
        "作业", "实验", "实验报告", "报告", "论文", "签到", "考勤", "测验", "小测",
        "考试", "期中", "期末", "补考", "缓考", "答辩", "选课", "退课", "评教",
        "提交", "上交", "补交", "汇报", "展示", "ppt", "pre", "问卷", "打卡", "填写", "表单", "收集表",
        "接龙", "预习", "复习", "ddl", "截止", "期限", "到期", "实训", "课设",
        "课程设计", "开题", "结课", "查重", "报名", "抢课", "竞赛", "大作业",
        "习题", "周报", "读书笔记", "讨论题", "章节测验", "互评", "慕课", "刷课"
    )

    private val TIME_PATTERNS = listOf(
        Regex("""(截止|之前|以前|前交|前提交|前完成|到期|延期|推迟|延长至|改到)"""),
        Regex("""(今天|今日|今晚|今夜|明天|明日|明早|明晚|后天|大后天|月底)"""),
        Regex("""(本周|这周|下周|周|星期|礼拜)[一二三四五六日天]"""),
        Regex("""\d{1,2}\s*月\s*\d{1,2}\s*[日号]"""),
        Regex("""\d{4}[-/.年]\d{1,2}[-/.月]\d{1,2}"""),
        Regex("""\d{1,2}[:：]\d{2}"""),
        Regex("""([上下]午|晚上|晚|凌晨|中午|早上)?\s*([012]?\d|[一二三四五六七八九十两]{1,3})\s*点(半|\d{1,2}分?)?前?""")
    )

    fun evaluate(
        message: IncomingMessage,
        matchedPlatform: MatchedPlatform,
        chatWhitelistKeywords: List<String>
    ): NoiseFilterResult {
        val rawCombined = message.combinedText().trim()
        if (rawCombined.length < 4) {
            return NoiseFilterResult(false, 0, "文本过短，跳过")
        }

        if (message.isManualInput) {
            return NoiseFilterResult(true, 10, "手动输入放行")
        }

        val contentOnly = message.content.trim()
        if (HARD_REJECT_PATTERNS.any { it.containsMatchIn(contentOnly) || it.containsMatchIn(rawCombined) }) {
            return NoiseFilterResult(false, -5, "命中验证码/媒体占位/闲聊黑名单")
        }

        if (Regex("""(无需|不用|不必|不要|取消)(?:再)?(?:提交|上交|填写|签到|打卡|作业|考试|测验)""")
                .containsMatchIn(contentOnly)) {
            return NoiseFilterResult(false, -3, "通知明确取消或无需执行任务，请人工核对已有任务")
        }

        val lower = rawCombined.lowercase()
        val matchedTasks = TASK_KEYWORDS.filter { keyword ->
            if (keyword.all { it.code < 128 }) {
                Regex("(?<![a-z0-9_])${Regex.escape(keyword)}(?![a-z0-9_])").containsMatchIn(lower)
            } else lower.contains(keyword)
        }.distinct()
        val matchedTimes = TIME_PATTERNS
            .mapNotNull { it.find(rawCombined)?.value }
            .distinct()

        val platform = matchedPlatform.platform
        val isElevatedCustom = platform != null &&
            (platform.type == PlatformType.MINI_PROGRAM || platform.type == PlatformType.WEBSITE)
        val isTeachingNativeApp = platform != null &&
            platform.type == PlatformType.NATIVE_APP &&
            !platform.isChatApp
        val isChatApp = platform?.isChatApp == true

        val whitelistHit = chatWhitelistKeywords.any { kw ->
            kw.isNotBlank() && rawCombined.contains(kw, ignoreCase = true)
        }

        var score = matchedTasks.size * 2 + matchedTimes.size * 2
        if (isElevatedCustom) score += 3
        if (isTeachingNativeApp) score += 2
        if (whitelistHit) score += 2

        val passed = when {
            isElevatedCustom -> matchedTasks.isNotEmpty() || matchedTimes.isNotEmpty()
            isTeachingNativeApp -> matchedTasks.isNotEmpty() || matchedTimes.isNotEmpty()
            isChatApp -> (matchedTasks.isNotEmpty() && matchedTimes.isNotEmpty()) ||
                (whitelistHit && (matchedTasks.isNotEmpty() || matchedTimes.isNotEmpty())) ||
                matchedTasks.size >= 2
            else -> matchedTasks.isNotEmpty() && matchedTimes.isNotEmpty()
        }

        val reason = if (passed) {
            buildString {
                append("通过预筛(分值=").append(score)
                if (matchedTasks.isNotEmpty()) append(", 任务词=").append(matchedTasks.take(3).joinToString("/"))
                if (matchedTimes.isNotEmpty()) append(", 时间词=").append(matchedTimes.take(2).joinToString("/"))
                if (isElevatedCustom) append(", 命中自定义平台=${platform?.name}")
                append(")")
            }
        } else {
            if (isChatApp) {
                "聊天消息未同时命中任务与时间特征，且未触发课程群白名单"
            } else {
                "未检测到明显作业/截止时间特征"
            }
        }

        return NoiseFilterResult(
            passed = passed,
            score = score,
            reason = reason,
            matchedTaskKeywords = matchedTasks,
            matchedTimeKeywords = matchedTimes
        )
    }
}
