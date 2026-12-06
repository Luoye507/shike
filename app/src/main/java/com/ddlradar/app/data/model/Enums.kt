package com.ddlradar.app.data.model

enum class PlatformType(val label: String) {
    NATIVE_APP("原生 App"),
    WEBSITE("网页"),
    MINI_PROGRAM("小程序")
}

enum class MiniProgramHost(val label: String, val packageName: String) {
    NONE("无", ""),
    WECHAT("微信小程序", "com.tencent.mm"),
    ALIPAY("支付宝小程序", "com.eg.android.AlipayGphone"),
    QQ("QQ 小程序", "com.tencent.mobileqq")
}

enum class TaskType(val label: String) {
    HOMEWORK("作业"),
    EXAM("考试"),
    LAB("实验"),
    PRESENTATION("汇报"),
    SIGN_IN("签到"),
    NOTICE("通知"),
    OTHER("其他")
}

enum class TaskStatus(val label: String) {
    PENDING("进行中"),
    NEEDS_REVIEW("待确认"),
    COMPLETED("已完成"),
    DISMISSED("已忽略")
}

enum class ParseSource(val label: String) {
    LOCAL_RULE("本地规则"),
    AI_CUSTOM("AI 解析"),
    HYBRID("规则+AI"),
    MANUAL("手动录入")
}

enum class ParseRoutingMode(val label: String, val description: String) {
    SMART_ECO("智能省流", "常规结构化通知本地秒提，杂乱群消息再调 AI 兜底"),
    AI_FIRST("AI 精准优先", "通过噪声过滤后直接交由自定义 AI 深度结构化提取"),
    OFFLINE_ONLY("纯离线规则", "仅使用本地规则与相对时间引擎，不消耗 API 额度")
}

enum class LogDecision(val label: String) {
    CREATED("已入库"),
    UPDATED("已更新"),
    DUPLICATE("重复跳过"),
    REJECTED_NOISE("噪声拦截"),
    AI_REJECTED("AI 否决"),
    AI_ERROR("AI 异常")
}
