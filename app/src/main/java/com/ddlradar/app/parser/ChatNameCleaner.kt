package com.ddlradar.app.parser

object ChatNameCleaner {
    private val chatPackages = setOf(
        "com.tencent.mm", "com.tencent.mobileqq", "com.tencent.tim",
        "com.alibaba.android.rimet", "com.tencent.wework", "com.ss.android.lark"
    )
    private val genericTitles = setOf(
        "微信", "wechat", "qq", "tim", "钉钉", "dingtalk", "企业微信", "wecom",
        "飞书", "lark", "新消息", "收到新消息", "你收到一条新消息", "你收到了一条新消息",
        "消息", "消息通知", "通知", "通知汇总"
    )
    private val unreadPrefix = Regex("""^\s*[\[【（(]\s*\d+\s*条(?:新消息|消息)?\s*[]】）)]\s*""")
    private val unreadSuffix = Regex("""\s*[（(\[【]\s*\d+\s*(?:条(?:新消息|消息)?|新消息|消息)?\s*[）)\]】]\s*$""")
    private val summary = Regex("""^(?:你)?(?:收到|收到了)?\s*\d+\s*条(?:新消息|消息)$""")

    fun isChatApp(packageName: String, platformIsChatApp: Boolean = false): Boolean =
        platformIsChatApp || packageName.lowercase() in chatPackages

    fun clean(rawTitle: String, appLabel: String = ""): String {
        val name = rawTitle.trim().replace(unreadPrefix, "").replace(unreadSuffix, "").trim()
        return if (name.lowercase() in genericTitles || summary.matches(name) ||
            (appLabel.isNotBlank() && name.equals(appLabel.trim(), ignoreCase = true))) "" else name
    }
}
