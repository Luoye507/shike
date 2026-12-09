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

enum class LogDecision(val label: String) {
    CREATED("已入库"),
    UPDATED("已更新"),
    DUPLICATE("重复跳过"),
    REJECTED_NOISE("噪声拦截"),
    AI_REJECTED("AI 否决"),
    AI_ERROR("AI 异常")
}
