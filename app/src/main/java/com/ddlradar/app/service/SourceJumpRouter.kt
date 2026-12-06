package com.ddlradar.app.service

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.db.PlatformConfigEntity
import com.ddlradar.app.data.model.MiniProgramHost
import com.ddlradar.app.data.model.PlatformType

enum class JumpMode {
    LIVE_NOTIFICATION_INTENT,
    DIRECT_URL_OR_SCHEME,
    MINI_PROGRAM_HOST_ASSIST,
    CHAT_APP_ASSIST,
    NATIVE_APP_LAUNCH,
    WEB_PORTAL_FALLBACK,
    UNAVAILABLE
}

data class JumpResult(
    val success: Boolean,
    val mode: JumpMode,
    val message: String
)

data class HomeworkPortalPreset(
    val label: String,
    val webHomeworkUrl: String
)

object HomeworkPortalPresets {
    private val BY_PACKAGE = mapOf(
        "com.chaoxing.mobile" to HomeworkPortalPreset("学习通作业页", "https://i.chaoxing.com/"),
        "com.xuetangx.ykt" to HomeworkPortalPreset("雨课堂网页作业", "https://www.yuketang.cn/v2/web/index"),
        "com.xuetangx.ykt.hetang" to HomeworkPortalPreset("荷塘雨课堂网页", "https://pro.yuketang.cn/v2/web/index"),
        "com.xuetangx.ykt.changjiang" to HomeworkPortalPreset("长江雨课堂网页", "https://changjiang.yuketang.cn/v2/web/index"),
        "com.netease.edu.ucmooc" to HomeworkPortalPreset("中国大学MOOC", "https://www.icourse163.org/home.htm"),
        "com.able.wisdomtree" to HomeworkPortalPreset("智慧树网页端", "https://onlineh5.zhihuishu.com/"),
        "com.unipus.ucampus" to HomeworkPortalPreset("U校园网页端", "https://u.unipus.cn/")
    )

    val QUICK_URL_PRESETS: List<HomeworkPortalPreset> = listOf(
        HomeworkPortalPreset("学习通空间", "https://i.chaoxing.com/"),
        HomeworkPortalPreset("雨课堂网页", "https://www.yuketang.cn/v2/web/index"),
        HomeworkPortalPreset("荷塘雨课堂", "https://pro.yuketang.cn/v2/web/index"),
        HomeworkPortalPreset("中国大学MOOC", "https://www.icourse163.org/home.htm"),
        HomeworkPortalPreset("智慧树", "https://onlineh5.zhihuishu.com/"),
        HomeworkPortalPreset("U校园", "https://u.unipus.cn/")
    )

    fun resolve(packageName: String, platformName: String): HomeworkPortalPreset? {
        if (packageName.isNotBlank()) {
            BY_PACKAGE[packageName.lowercase()]?.let { return it }
        }
        val lower = platformName.lowercase()
        return when {
            lower.contains("学习通") || lower.contains("超星") -> BY_PACKAGE["com.chaoxing.mobile"]
            lower.contains("荷塘") -> BY_PACKAGE["com.xuetangx.ykt.hetang"]
            lower.contains("长江") -> BY_PACKAGE["com.xuetangx.ykt.changjiang"]
            lower.contains("雨课堂") -> BY_PACKAGE["com.xuetangx.ykt"]
            lower.contains("mooc") || lower.contains("慕课") -> BY_PACKAGE["com.netease.edu.ucmooc"]
            lower.contains("智慧树") || lower.contains("知到") -> BY_PACKAGE["com.able.wisdomtree"]
            lower.contains("u校园") || lower.contains("unipus") -> BY_PACKAGE["com.unipus.ucampus"]
            else -> null
        }
    }
}

object SourceJumpRouter {

    private val CHAT_PACKAGES = setOf(
        "com.tencent.mm",
        "com.tencent.mobileqq",
        "com.tencent.tim",
        "com.alibaba.android.rimet",
        "com.tencent.wework"
    )

    fun resolveWebHomeworkUrl(
        task: DdlTaskEntity,
        platform: PlatformConfigEntity? = null
    ): String {
        val direct = task.sourceUrl.ifBlank { platform?.targetUrlOrScheme.orEmpty() }.trim()
        if (direct.startsWith("http://", ignoreCase = true) || direct.startsWith("https://", ignoreCase = true)) {
            return direct
        }
        val pkg = task.sourcePackageName.ifBlank { platform?.effectiveHostPackage().orEmpty() }
        val name = platform?.name ?: task.sourcePlatformName
        return HomeworkPortalPresets.resolve(pkg, name)?.webHomeworkUrl.orEmpty()
    }

    fun shortJumpLabel(
        task: DdlTaskEntity,
        platform: PlatformConfigEntity? = null
    ): String {
        if (PendingIntentRegistry.hasLiveIntent(task.sourceNotificationKey)) {
            return "原通知页"
        }
        val effectiveUrl = task.sourceUrl.ifBlank { platform?.targetUrlOrScheme.orEmpty() }.trim()
        val platformType = platform?.type ?: task.sourcePlatformType
        val pkg = task.sourcePackageName.ifBlank { platform?.effectiveHostPackage().orEmpty() }
        val name = platform?.name ?: task.sourcePlatformName
        val isChat = platform?.isChatApp == true || pkg.lowercase() in CHAT_PACKAGES

        return when {
            effectiveUrl.isNotBlank() && platformType == PlatformType.WEBSITE -> "直达网页"
            effectiveUrl.isNotBlank() && platformType == PlatformType.MINI_PROGRAM -> "直达小程序"
            effectiveUrl.isNotBlank() -> "作业直链"
            platformType == PlatformType.MINI_PROGRAM -> "打开小程序"
            isChat -> "进群交作业"
            pkg.isNotBlank() -> "进${name}"
            HomeworkPortalPresets.resolve(pkg, name) != null -> "网页作业页"
            else -> "查看详情"
        }
    }

    fun describeJumpCapability(
        task: DdlTaskEntity,
        platform: PlatformConfigEntity? = null
    ): String {
        if (PendingIntentRegistry.hasLiveIntent(task.sourceNotificationKey)) {
            return "直达原通知作业页面（实时句柄可用）"
        }
        val effectiveUrl = task.sourceUrl.ifBlank { platform?.targetUrlOrScheme.orEmpty() }.trim()
        val platformType = platform?.type ?: task.sourcePlatformType
        val miniHost = platform?.hostApp?.takeIf { it != MiniProgramHost.NONE } ?: task.sourceMiniProgramHost
        val pkg = task.sourcePackageName.ifBlank { platform?.effectiveHostPackage().orEmpty() }
        val name = platform?.name ?: task.sourcePlatformName
        val isChat = platform?.isChatApp == true || pkg.lowercase() in CHAT_PACKAGES
        val webPreset = HomeworkPortalPresets.resolve(pkg, name)

        return when {
            effectiveUrl.isNotBlank() && platformType == PlatformType.WEBSITE -> "一键直达网页作业入口"
            effectiveUrl.isNotBlank() && platformType == PlatformType.MINI_PROGRAM -> "通过直达短链/协议唤起小程序"
            effectiveUrl.isNotBlank() -> "一键直达作业链接（优先目标 App / 浏览器）"
            platformType == PlatformType.MINI_PROGRAM && miniHost != MiniProgramHost.NONE ->
                "复制小程序名并打开${miniHost.label.removeSuffix("小程序")}"
            isChat -> "自动复制课程名并打开${name}，粘贴搜索直达课程群"
            pkg.isNotBlank() && webPreset != null ->
                "拉起${name} App（未安装自动打开${webPreset.label}）"
            pkg.isNotBlank() -> "拉起应用（${name}）"
            webPreset != null -> "一键打开${webPreset.label}"
            else -> "暂未绑定跳转目标（可在详情补充作业网址或平台）"
        }
    }

    fun jumpToTask(
        context: Context,
        task: DdlTaskEntity,
        platform: PlatformConfigEntity? = null,
        showToast: Boolean = true
    ): JumpResult {
        // Tier 1: Live PendingIntent from active notification (exact homework page / exact chat)
        val liveIntent = PendingIntentRegistry.get(task.sourceNotificationKey)
        if (liveIntent != null) {
            val sent = runCatching { sendPendingIntentCompat(liveIntent) }.isSuccess
            if (sent) {
                if (showToast) {
                    Toast.makeText(context, "已直达原通知作业页面", Toast.LENGTH_SHORT).show()
                }
                return JumpResult(true, JumpMode.LIVE_NOTIFICATION_INTENT, "已直达原通知作业页面")
            } else {
                PendingIntentRegistry.remove(task.sourceNotificationKey)
            }
        }

        val platformType = platform?.type ?: task.sourcePlatformType
        val platformName = platform?.name ?: task.sourcePlatformName
        val effectiveUrl = task.sourceUrl.ifBlank { platform?.targetUrlOrScheme.orEmpty() }.trim()
        val miniHost = platform?.hostApp?.takeIf { it != MiniProgramHost.NONE } ?: task.sourceMiniProgramHost
        val targetPackage = task.sourcePackageName.ifBlank { platform?.effectiveHostPackage().orEmpty() }.trim()
        val isChatApp = platform?.isChatApp == true || targetPackage.lowercase() in CHAT_PACKAGES
        val searchHint = task.courseName.takeIf { it.isNotBlank() && it != "未分类课程" } ?: task.title

        val result = jumpByTarget(
            context = context,
            platformType = platformType,
            platformName = platformName,
            urlOrScheme = effectiveUrl,
            miniProgramHost = miniHost,
            packageName = targetPackage,
            isChatApp = isChatApp,
            courseHint = searchHint
        )
        if (showToast && result.message.isNotBlank()) {
            Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
        }
        return result
    }

    fun openWebHomeworkPortal(
        context: Context,
        task: DdlTaskEntity,
        platform: PlatformConfigEntity? = null,
        showToast: Boolean = true
    ): JumpResult {
        val url = resolveWebHomeworkUrl(task, platform)
        val platformName = platform?.name ?: task.sourcePlatformName
        if (url.isBlank()) {
            val msg = "「$platformName」暂无预设网页作业入口，请在详情补充网址"
            if (showToast) Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            return JumpResult(false, JumpMode.UNAVAILABLE, msg)
        }
        val opened = openUriExternally(context, url, preferredPackage = null)
        val result = if (opened) {
            JumpResult(true, JumpMode.WEB_PORTAL_FALLBACK, "正在打开${platformName}网页作业页")
        } else {
            JumpResult(false, JumpMode.UNAVAILABLE, "无法打开系统浏览器访问网页作业页")
        }
        if (showToast) Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
        return result
    }

    fun jumpToPlatformHomework(
        context: Context,
        platform: PlatformConfigEntity,
        showToast: Boolean = true
    ): JumpResult = testJumpPlatform(context, platform, showToast)

    fun testJumpPlatform(
        context: Context,
        platform: PlatformConfigEntity,
        showToast: Boolean = true
    ): JumpResult {
        val result = jumpByTarget(
            context = context,
            platformType = platform.type,
            platformName = platform.name,
            urlOrScheme = platform.targetUrlOrScheme.trim(),
            miniProgramHost = platform.hostApp,
            packageName = platform.effectiveHostPackage().trim(),
            isChatApp = platform.isChatApp,
            courseHint = ""
        )
        if (showToast && result.message.isNotBlank()) {
            Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
        }
        return result
    }

    private fun jumpByTarget(
        context: Context,
        platformType: PlatformType,
        platformName: String,
        urlOrScheme: String,
        miniProgramHost: MiniProgramHost,
        packageName: String,
        isChatApp: Boolean,
        courseHint: String
    ): JumpResult {
        // Tier 2: Direct URL / Website / Homework Deep Link / Mini-Program URL Link or Scheme
        if (urlOrScheme.isNotBlank()) {
            val normalizedUri = normalizeUri(urlOrScheme, platformType)
            val preferredPkg = if (platformType == PlatformType.NATIVE_APP && packageName.isNotBlank()) packageName else null
            if (openUriExternally(context, normalizedUri, preferredPackage = preferredPkg)) {
                val msg = when (platformType) {
                    PlatformType.WEBSITE -> "正在打开网页作业页：$platformName"
                    PlatformType.MINI_PROGRAM -> "正在唤起小程序：$platformName"
                    PlatformType.NATIVE_APP -> "正在直达${platformName}作业链接"
                }
                return JumpResult(true, JumpMode.DIRECT_URL_OR_SCHEME, msg)
            }
        }

        // Tier 3A: Mini-program host fallback (copy mini-program name + open WeChat / Alipay / QQ)
        if (platformType == PlatformType.MINI_PROGRAM) {
            val hostPkg = miniProgramHost.packageName.ifBlank { packageName }
            if (hostPkg.isNotBlank()) {
                copyToClipboard(context, "拾刻小程序", platformName)
                val launch = context.packageManager.getLaunchIntentForPackage(hostPkg)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (launch != null && runCatching { context.startActivity(launch) }.isSuccess) {
                    val hostShort = when (miniProgramHost) {
                        MiniProgramHost.WECHAT -> "微信"
                        MiniProgramHost.ALIPAY -> "支付宝"
                        MiniProgramHost.QQ -> "QQ"
                        MiniProgramHost.NONE -> "宿主应用"
                    }
                    return JumpResult(
                        success = true,
                        mode = JumpMode.MINI_PROGRAM_HOST_ASSIST,
                        message = "已复制「$platformName」，请在${hostShort}下拉搜索直达作业"
                    )
                }
                return JumpResult(
                    success = false,
                    mode = JumpMode.UNAVAILABLE,
                    message = "未检测到已安装的宿主应用（$hostPkg）"
                )
            }
        }

        // Tier 3B: Chat App Course-Group Assist (copy course name + launch WeChat/QQ/DingTalk)
        if (isChatApp && packageName.isNotBlank()) {
            val launch = context.packageManager.getLaunchIntentForPackage(packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (launch != null && runCatching { context.startActivity(launch) }.isSuccess) {
                val msg = if (courseHint.isNotBlank()) {
                    copyToClipboard(context, "拾刻课程群", courseHint)
                    "已复制「$courseHint」并打开${platformName}，粘贴搜索直达课程群"
                } else {
                    "已为你打开 $platformName"
                }
                return JumpResult(true, JumpMode.CHAT_APP_ASSIST, msg)
            }
        }

        // Tier 3C: Installed Native App launch
        if (packageName.isNotBlank()) {
            val launch = context.packageManager.getLaunchIntentForPackage(packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (launch != null && runCatching { context.startActivity(launch) }.isSuccess) {
                val msg = if (courseHint.isNotBlank()) {
                    "已打开${platformName}，请前往作业区处理「$courseHint」"
                } else {
                    "已为你打开 $platformName"
                }
                return JumpResult(true, JumpMode.NATIVE_APP_LAUNCH, msg)
            }
        }

        // Tier 4: Smart Web Homework Portal Fallback when Native App is not installed
        val webPreset = HomeworkPortalPresets.resolve(packageName, platformName)
        if (webPreset != null) {
            if (openUriExternally(context, webPreset.webHomeworkUrl, preferredPackage = null)) {
                return JumpResult(
                    success = true,
                    mode = JumpMode.WEB_PORTAL_FALLBACK,
                    message = "未安装${platformName} App，已自动打开${webPreset.label}"
                )
            }
        }

        val failMsg = when (platformType) {
            PlatformType.WEBSITE -> "「$platformName」尚未配置入口网址，请到平台管理补充 URL"
            PlatformType.MINI_PROGRAM -> "「$platformName」未配置直达短链或宿主平台"
            PlatformType.NATIVE_APP -> if (packageName.isNotBlank()) {
                "手机未安装 $platformName（$packageName）"
            } else {
                "该任务未关联可跳转的应用包名或作业链接"
            }
        }
        return JumpResult(false, JumpMode.UNAVAILABLE, failMsg)
    }

    @Suppress("DEPRECATION")
    private fun openUriExternally(
        context: Context,
        uriString: String,
        preferredPackage: String?
    ): Boolean {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return false
        if (!preferredPackage.isNullOrBlank()) {
            val targeted = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(preferredPackage)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val canHandle = runCatching {
                context.packageManager.queryIntentActivities(targeted, 0).isNotEmpty()
            }.getOrDefault(false)
            if (canHandle && runCatching { context.startActivity(targeted) }.isSuccess) {
                return true
            }
        }
        val generic = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(generic) }.isSuccess
    }

    private fun normalizeUri(raw: String, platformType: PlatformType): String {
        if (raw.contains("://")) return raw
        return if (platformType == PlatformType.WEBSITE || raw.contains(".")) {
            "https://$raw"
        } else {
            raw
        }
    }

    private fun copyToClipboard(context: Context, label: String, text: String) {
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        }
    }

    private fun sendPendingIntentCompat(pendingIntent: PendingIntent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val options = ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                )
            pendingIntent.send(options.toBundle())
        } else {
            pendingIntent.send()
        }
    }
}
