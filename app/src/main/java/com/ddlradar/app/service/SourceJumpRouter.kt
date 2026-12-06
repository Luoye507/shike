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
    NATIVE_APP_LAUNCH,
    UNAVAILABLE
}

data class JumpResult(
    val success: Boolean,
    val mode: JumpMode,
    val message: String
)

object SourceJumpRouter {

    fun describeJumpCapability(
        task: DdlTaskEntity,
        platform: PlatformConfigEntity? = null
    ): String {
        if (PendingIntentRegistry.hasLiveIntent(task.sourceNotificationKey)) {
            return "直达原通知页面（实时句柄可用）"
        }
        val effectiveUrl = task.sourceUrl.ifBlank { platform?.targetUrlOrScheme.orEmpty() }
        val platformType = platform?.type ?: task.sourcePlatformType
        val miniHost = platform?.hostApp?.takeIf { it != MiniProgramHost.NONE } ?: task.sourceMiniProgramHost
        val pkg = task.sourcePackageName.ifBlank { platform?.effectiveHostPackage().orEmpty() }

        return when {
            effectiveUrl.isNotBlank() && platformType == PlatformType.WEBSITE -> "一键打开目标网页"
            effectiveUrl.isNotBlank() && platformType == PlatformType.MINI_PROGRAM -> "通过直达短链/协议唤起小程序"
            effectiveUrl.isNotBlank() -> "一键打开附带链接"
            platformType == PlatformType.MINI_PROGRAM && miniHost != MiniProgramHost.NONE ->
                "复制小程序名并打开${miniHost.label.removeSuffix("小程序")}"
            pkg.isNotBlank() -> "打开原应用（${task.sourcePlatformName}）"
            else -> "暂未绑定跳转目标（可在详情补充网址或平台）"
        }
    }

    fun jumpToTask(
        context: Context,
        task: DdlTaskEntity,
        platform: PlatformConfigEntity? = null,
        showToast: Boolean = true
    ): JumpResult {
        // Tier 1: Live PendingIntent from active notification (exact page / exact chat)
        val liveIntent = PendingIntentRegistry.get(task.sourceNotificationKey)
        if (liveIntent != null) {
            val sent = runCatching { sendPendingIntentCompat(liveIntent) }.isSuccess
            if (sent) {
                return JumpResult(true, JumpMode.LIVE_NOTIFICATION_INTENT, "已直达原通知页面")
            } else {
                PendingIntentRegistry.remove(task.sourceNotificationKey)
            }
        }

        val platformType = platform?.type ?: task.sourcePlatformType
        val platformName = platform?.name ?: task.sourcePlatformName
        val effectiveUrl = task.sourceUrl.ifBlank { platform?.targetUrlOrScheme.orEmpty() }.trim()
        val miniHost = platform?.hostApp?.takeIf { it != MiniProgramHost.NONE } ?: task.sourceMiniProgramHost
        val targetPackage = task.sourcePackageName.ifBlank { platform?.effectiveHostPackage().orEmpty() }.trim()

        val result = jumpByTarget(
            context = context,
            platformType = platformType,
            platformName = platformName,
            urlOrScheme = effectiveUrl,
            miniProgramHost = miniHost,
            packageName = targetPackage
        )
        if (showToast && result.message.isNotBlank()) {
            Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
        }
        return result
    }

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
            packageName = platform.effectiveHostPackage().trim()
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
        packageName: String
    ): JumpResult {
        // Tier 2: Direct URL / Website / Mini-Program URL Link or Scheme
        if (urlOrScheme.isNotBlank()) {
            val normalizedUri = normalizeUri(urlOrScheme, platformType)
            val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(normalizedUri)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val opened = runCatching { context.startActivity(viewIntent) }.isSuccess
            if (opened) {
                val msg = when (platformType) {
                    PlatformType.WEBSITE -> "正在打开网页：$platformName"
                    PlatformType.MINI_PROGRAM -> "正在唤起小程序：$platformName"
                    PlatformType.NATIVE_APP -> "正在通过链接跳转：$platformName"
                }
                return JumpResult(true, JumpMode.DIRECT_URL_OR_SCHEME, msg)
            }
        }

        // Tier 3A: Mini-program host fallback (copy mini-program name + open WeChat / Alipay / QQ)
        if (platformType == PlatformType.MINI_PROGRAM) {
            val hostPkg = miniProgramHost.packageName.ifBlank { packageName }
            if (hostPkg.isNotBlank()) {
                copyToClipboard(context, platformName)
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
                        message = "已复制「$platformName」，请在${hostShort}下拉搜索打开"
                    )
                }
                return JumpResult(
                    success = false,
                    mode = JumpMode.UNAVAILABLE,
                    message = "未检测到已安装的宿主应用（$hostPkg）"
                )
            }
        }

        // Tier 3B: Native App launch fallback
        if (packageName.isNotBlank()) {
            val launch = context.packageManager.getLaunchIntentForPackage(packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (launch != null && runCatching { context.startActivity(launch) }.isSuccess) {
                return JumpResult(
                    success = true,
                    mode = JumpMode.NATIVE_APP_LAUNCH,
                    message = "已为你打开 $platformName"
                )
            }
            return JumpResult(
                success = false,
                mode = JumpMode.UNAVAILABLE,
                message = "手机未安装 $platformName（$packageName）"
            )
        }

        val failMsg = when (platformType) {
            PlatformType.WEBSITE -> "「$platformName」尚未配置入口网址，请到平台管理补充 URL"
            PlatformType.MINI_PROGRAM -> "「$platformName」未配置直达短链或宿主平台"
            PlatformType.NATIVE_APP -> "该任务未关联可跳转的应用包名或链接"
        }
        return JumpResult(false, JumpMode.UNAVAILABLE, failMsg)
    }

    private fun normalizeUri(raw: String, platformType: PlatformType): String {
        if (raw.contains("://")) return raw
        return if (platformType == PlatformType.WEBSITE || raw.contains(".")) {
            "https://$raw"
        } else {
            raw
        }
    }

    private fun copyToClipboard(context: Context, text: String) {
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("拾刻小程序", text))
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
